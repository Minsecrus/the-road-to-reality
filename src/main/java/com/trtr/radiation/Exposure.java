package com.trtr.radiation;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.haulage.Carried;
import com.trtr.life.Protection;
import com.trtr.mineworks.MineAtmosphere;
import com.trtr.process.ProtectionRules.Hazard;
import com.trtr.process.RadiationRules;
import com.trtr.process.RadiationRules.Stage;
import com.trtr.settler.SettlerModule;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 一个人受了多少（玩家和居民同一套）。身上记四个数：还没修好的剂量，一共受过的外照射，今天受的，身上沾着的。
 * 受照按 {@link RadiationRules} 的时间尺折算；过了界线先提醒、再难受，不致死，离开就慢慢好，医馆里好得快。
 */
public final class Exposure {
    /** @param body 还没修好的剂量；external 胶片看得见的累计外照射；today 这个游戏日受的；day 哪一天；skin 沾染，MBq；warned 提醒到哪一档 */
    public record State(double body, double external, double today, long day, double skin, int warned) {
        public static final State NONE = new State(0, 0, 0, 0, 0, 0);
        public static final Codec<State> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.optionalFieldOf("body", 0.0).forGetter(State::body),
                Codec.DOUBLE.optionalFieldOf("external", 0.0).forGetter(State::external),
                Codec.DOUBLE.optionalFieldOf("today", 0.0).forGetter(State::today),
                Codec.LONG.optionalFieldOf("day", 0L).forGetter(State::day),
                Codec.DOUBLE.optionalFieldOf("skin", 0.0).forGetter(State::skin),
                Codec.INT.optionalFieldOf("warned", 0).forGetter(State::warned)).apply(instance, State::new));

        State skin(double value) {
            return new State(body, external, today, day, value < 1e-4 ? 0 : value, warned);
        }

        public Stage stage() {
            return RadiationRules.stage(body);
        }
    }

    /** 强到嘴里发金属味，mSv/h：没有仪器的人也知道该走了。 */
    private static final double METAL_TASTE = 100;
    private static final int INFIRMARY_RANGE = 6;

    public static boolean enabled(ServerLevel level) {
        return level.getGameRules().getBoolean(RadiationModule.RULE_RADIATION);
    }

    public static State of(LivingEntity body) {
        return body.getData(RadiationModule.EXPOSURE);
    }

    private static boolean immune(LivingEntity body) {
        return body instanceof Player player && (player.isCreative() || player.isSpectator());
    }

    /** 一次吃进、照到的剂量，mSv。 */
    public static void dose(LivingEntity body, double milliSieverts, boolean external) {
        if (!(body.level() instanceof ServerLevel level) || milliSieverts <= 0 || !enabled(level) || immune(body)) return;
        State state = of(body);
        long day = level.getDayTime() / 24000;
        body.setData(RadiationModule.EXPOSURE, new State(Math.min(RadiationRules.BODY_LIMIT, state.body + milliSieverts),
                state.external + (external ? milliSieverts : 0), (state.day == day ? state.today : 0) + milliSieverts, day, state.skin, state.warned));
    }

    /** 沾上脏东西，MBq；口罩和手套各挡一半。 */
    public static void soil(LivingEntity body, double megaBecquerels) {
        if (!(body.level() instanceof ServerLevel level) || megaBecquerels <= 0 || !enabled(level) || immune(body)) return;
        double kept = megaBecquerels * (1 - Protection.reduces(body, Hazard.DUST)) * (1 - 0.5 * Protection.reduces(body, Hazard.HOT_ITEM));
        State state = of(body);
        body.setData(RadiationModule.EXPOSURE, state.skin(state.skin + kept));
    }

    /** 此刻周围的外照射，mSv/h（不含自己身上带的）。 */
    public static double around(ServerLevel level, LivingEntity body) {
        RadiationField.survey(level, body.blockPosition());
        return RadiationField.at(level, body.position().add(0, body.getBbHeight() * 0.6, 0)) + RadiationField.dropped(level, body.position());
    }

    /** 自己背着、拿着的东西，mSv/h。 */
    public static double carried(LivingEntity body) {
        double total = 0;
        if (body instanceof Player player) {
            Container carried = Carried.of(player);
            for (int slot = 0; slot < carried.getContainerSize(); slot++) total += Radioactivity.of(carried.getItem(slot));
        } else {
            for (ItemStack held : body.getHandSlots()) total += Radioactivity.of(held);
        }
        return RadiationRules.inverseSquare(total, RadiationRules.POCKET);
    }

    /** 一秒。返回这一刻处在哪一档。测试直接调用。 */
    public static Stage second(ServerLevel level, LivingEntity body) {
        if (!enabled(level) || immune(body)) {
            if (!enabled(level) && !of(body).equals(State.NONE)) body.setData(RadiationModule.EXPOSURE, State.NONE);
            return Stage.NONE;
        }
        double field = around(level, body) + carried(body);
        double breathed = MineAtmosphere.radonAt(level, BlockPos.containing(body.getEyePosition())) * RadiationRules.RADON_DOSE;
        State state = skinSecond(level, body, of(body));
        if (field < RadiationRules.BACKGROUND && breathed <= 0 && state.skin <= 0 && state.body <= 0) {
            if (!state.equals(of(body))) body.setData(RadiationModule.EXPOSURE, state);
            return Stage.NONE;
        }
        body.setData(RadiationModule.EXPOSURE, state);
        dose(body, field * RadiationRules.HOURS_PER_SECOND, true);
        dose(body, (breathed + state.skin * RadiationRules.BODY_DOSE_PER_MBQ) * RadiationRules.HOURS_PER_SECOND, false);
        state = of(body);
        double left = RadiationRules.repaired(state.body, nursed(level, body));
        Stage stage = RadiationRules.stage(left);
        state = new State(left, state.external, state.today, state.day, state.skin, warn(body, state, stage, field));
        body.setData(RadiationModule.EXPOSURE, state);
        suffer(body, stage);
        return stage;
    }

    /** 沾染：踩过去沾上，走到哪带到哪，下水洗掉，时间久了自己蹭掉、衰掉。 */
    private static State skinSecond(ServerLevel level, LivingEntity body, State state) {
        double skin = state.skin;
        BlockPos ground = body.getOnPos();
        double here = Contamination.at(level, ground);
        if (here > 0 && body.onGround()) {
            double taken = here * RadiationRules.PICK_UP;
            Contamination.add(level, ground, -taken);
            skin += taken * (1 - 0.5 * Protection.reduces(body, Hazard.HOT_GROUND));
        }
        if (skin <= 0) return state;
        if (body.isInWaterOrRain()) {
            skin *= 1 - RadiationRules.WASH_PER_SECOND * (body.isInWater() ? 1 : 0.3);
        } else {
            double shed = skin * 0.001;
            skin -= shed;
            if (shed > 0.0005 && body.onGround()) Contamination.add(level, ground, shed);
        }
        return state.skin(skin);
    }

    private static int warn(LivingEntity body, State state, Stage stage, double field) {
        int warned = Math.min(state.warned, stage.ordinal() + 1);
        if (!(body instanceof ServerPlayer player)) return warned;
        if (field >= METAL_TASTE && player.tickCount % 100 < 20) {
            player.displayClientMessage(Component.translatable("message.trtr.radiation.metal_taste"), true);
        } else if (stage.ordinal() > state.warned && stage != Stage.NONE) {
            player.displayClientMessage(Component.translatable("message.trtr.radiation." + stage.key()), false);
            return stage.ordinal();
        }
        return stage == Stage.NONE ? 0 : warned;
    }

    private static void suffer(LivingEntity body, Stage stage) {
        if (stage.ordinal() < Stage.TIRED.ordinal()) return;
        if (body instanceof Player player && player.tickCount % 200 < 20) player.causeFoodExhaustion(stage.ordinal());
        body.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 60, 0, true, false));
        if (stage.ordinal() >= Stage.SICK.ordinal()) {
            body.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0, true, false));
            if (body.tickCount % 1200 < 20) body.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 200, 0, true, false));
        }
        if (stage == Stage.SEVERE) body.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1, true, false));
    }

    /** 在医馆里：头上有顶，旁边的医馆牌算数（有顶、亮着，和夜里治病同一条规矩）。 */
    public static boolean nursed(ServerLevel level, LivingEntity body) {
        return !level.canSeeSky(body.blockPosition().above()) && sign(level, body, true).isPresent();
    }

    private static java.util.Optional<BlockPos> sign(ServerLevel level, LivingEntity body, boolean works) {
        return BlockPos.findClosestMatch(body.blockPosition(), INFIRMARY_RANGE, 3, pos -> level.isLoaded(pos) && level.getBlockState(pos).is(SettlerModule.INFIRMARY_SIGN.get())
                && (!works || com.trtr.settler.Facilities.lacking(level, pos).isEmpty()));
    }

    /** {@link #nursed} 为假时说给用药的人听：他在露天，旁边没有医馆牌，还是牌子缺什么。 */
    public static Component notNursed(ServerLevel level, LivingEntity body) {
        Component why = sign(level, body, true).isPresent() ? Component.translatable("message.trtr.infirmary.outdoors")
                : sign(level, body, false).map(pos -> com.trtr.settler.Facilities.explain(level, pos)).orElseGet(() -> Component.translatable("message.trtr.infirmary.none"));
        return Component.translatable("message.trtr.infirmary.cannot", body.getName(), why);
    }

    // ---- 剂量限值（剂量员发的徽章）

    private static final String BADGE = "trtr_badge_day";

    /** 今天领了徽章。 */
    public static boolean badged(LivingEntity settler) {
        return settler.getPersistentData().getLong(BADGE) == settler.level().getDayTime() / 24000 + 1;
    }

    public static void badge(LivingEntity settler) {
        settler.getPersistentData().putLong(BADGE, settler.level().getDayTime() / 24000 + 1);
    }

    /** 戴着徽章，今天的限值用完了：下工，明天再来。 */
    public static boolean stoodDown(LivingEntity settler) {
        State state = of(settler);
        return state.today >= RadiationRules.DAILY_LIMIT && state.day == settler.level().getDayTime() / 24000 && badged(settler);
    }

    /** 居民的一秒（SettlerEntity.hazardSecond 调）：今天是不是照病了。 */
    public static boolean settlerSecond(ServerLevel level, LivingEntity settler) {
        return second(level, settler).ordinal() >= Stage.TIRED.ordinal();
    }

    private Exposure() {}
}
