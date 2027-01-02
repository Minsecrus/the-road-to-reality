package com.trtr.pharma;

import java.util.List;
import java.util.Locale;

import com.trtr.process.MedicineRules;
import com.trtr.radiation.Exposure;
import com.trtr.settler.SettlerEntity;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 一味药（docs/050）。自己吃：右键。给居民用：对着他右键，要在医馆里（{@link Exposure#nursed}），一人一天一次。
 *
 * <p>三味药各治各的，不是同一样东西的三个档次：
 * <ul>
 * <li>阿司匹林只管症状——酸软、发昏、挖不动、走不快，一按就下去；病根（烟、铅、射线）还在那里，走开才算数。</li>
 * <li>磺胺管伤口：撒上去不让它烂，伤慢慢长好。</li>
 * <li>青霉素管真要命的那一回：人快撑不住时才用得上，用了就是救命。聚落的医馆靠它真把人治好，而不是只能等。</li>
 * </ul>
 */
public class DrugItem extends Item {
    /** 阿司匹林按下去的那几样"酸软"：本模组的射线、慢性中毒、缺氧、肺水肿都用它们表示难受。 */
    private static final List<Holder<MobEffect>> ACHES = List.of(MobEffects.MOVEMENT_SLOWDOWN,
            MobEffects.DIG_SLOWDOWN, MobEffects.WEAKNESS, MobEffects.CONFUSION);

    public enum Kind {
        ASPIRIN(MedicineRules.ASPIRIN_SECONDS),
        SULFANILAMIDE(MedicineRules.SULFANILAMIDE_SECONDS),
        PENICILLIN(MedicineRules.PENICILLIN_SECONDS);

        /** 一剂管几秒（真实的给药间隔折成游戏秒）。 */
        public final int seconds;

        Kind(int seconds) {
            this.seconds = seconds;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Kind of(String id) {
            return valueOf(id.toUpperCase(Locale.ROOT));
        }
    }

    private final Kind kind;

    public DrugItem(Properties properties, Kind kind) {
        super(properties);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (level.isClientSide()) {
            return InteractionResultHolder.sidedSuccess(held, true);
        }
        if (com.trtr.life.Perishables.spoiled(held, level)) {
            player.displayClientMessage(Component.translatable("message.trtr.drug_expired"), true);
            return InteractionResultHolder.pass(held);
        }
        String outcome = take(player);
        player.displayClientMessage(Component.translatable("message.trtr." + kind.key() + "." + outcome), true);
        if (!outcome.equals("done") && !outcome.equals("gastric")) {
            return InteractionResultHolder.pass(held); // 这会儿用不上，药留着
        }
        held.consume(1, player);
        player.getCooldowns().addCooldown(this, kind.seconds * 20);
        level.playSound(null, player.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 0.5F, 1.4F);
        return InteractionResultHolder.sidedSuccess(held, false);
    }

    /** 自己吃一剂。返回译文键的后缀：done、well（这会儿用不上）。测试直接调用。 */
    public String take(Player player) {
        return switch (kind) {
            case ASPIRIN -> {
                if (ACHES.stream().noneMatch(player::hasEffect) && !player.hasEffect(MobEffects.HUNGER)) yield "eased";
                ACHES.forEach(player::removeEffect);
                player.removeEffect(MobEffects.HUNGER);
                if (player.getFoodData().getFoodLevel() < MedicineRules.EMPTY_STOMACH) {
                    // 空腹吃水杨酸盐烧胃，这是它一百年来最常见的副作用。
                    player.addEffect(new MobEffectInstance(MobEffects.HUNGER, MedicineRules.GASTRIC_SECONDS * 20, 0));
                    yield "gastric";
                }
                yield "done";
            }
            case SULFANILAMIDE -> {
                if (!wounded(player, 1.0)) yield "well";
                player.removeEffect(MobEffects.POISON);
                player.removeEffect(MobEffects.WITHER);
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION,
                        MedicineRules.SULFANILAMIDE_MEND_SECONDS * 20, 0));
                yield "done";
            }
            case PENICILLIN -> {
                if (!wounded(player, MedicineRules.PENICILLIN_WOUNDED)) yield "well";
                player.removeEffect(MobEffects.POISON);
                player.removeEffect(MobEffects.WITHER);
                player.removeEffect(MobEffects.HUNGER);
                player.removeEffect(MobEffects.WEAKNESS);
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION,
                        MedicineRules.PENICILLIN_MEND_SECONDS * 20, 1));
                yield "done";
            }
        };
    }

    /** 身上有伤：血掉到这个比例以下，或者中着毒、烂着。 */
    private static boolean wounded(Player player, double share) {
        return player.getHealth() < player.getMaxHealth() * share
                || player.hasEffect(MobEffects.POISON) || player.hasEffect(MobEffects.WITHER);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (!(target instanceof SettlerEntity settler)) {
            return InteractionResult.PASS;
        }
        if (player.level() instanceof ServerLevel level) {
            if (com.trtr.life.Perishables.spoiled(stack, level)) {
                player.displayClientMessage(Component.translatable("message.trtr.drug_expired"), true);
                return InteractionResult.sidedSuccess(false);
            }
            String outcome = dose(level, settler);
            player.displayClientMessage(outcome.equals("not_infirmary") ? Exposure.notNursed(level, settler)
                    : Component.translatable("message.trtr." + kind.key() + ".settler." + outcome, settler.getName()), true);
            if (outcome.equals("done")) {
                stack.consume(1, player);
                level.playSound(null, settler.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 0.5F, 1.4F);
            }
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide());
    }

    /**
     * 给一个病倒的居民用一剂；返回译文键的后缀。要在医馆里（{@link Exposure#nursed}），一人一天一次。
     * 阿司匹林让他好受些，但一天也少躺不了（{@code symptoms}）。
     */
    public String dose(ServerLevel level, SettlerEntity settler) {
        if (settler.offWorkDays() <= 0) return "healthy";
        if (!Exposure.nursed(level, settler)) return "not_infirmary";
        if (kind == Kind.ASPIRIN) return "symptoms";
        String marker = "trtr_drug_day_" + kind.key();
        long day = level.getDayTime() / 24000;
        if (settler.getPersistentData().getLong(marker) == day + 1) return "again";
        settler.getPersistentData().putLong(marker, day + 1);
        // 亲手打的一针不看划不划算：青霉素一支下去全好，磺胺一包少躺一天。
        settler.setOffWorkDays(kind == Kind.PENICILLIN ? 0
                : settler.offWorkDays() - MedicineRules.SULFANILAMIDE_DAYS);
        return "done";
    }
}
