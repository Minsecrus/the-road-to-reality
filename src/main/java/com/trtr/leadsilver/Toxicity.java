package com.trtr.leadsilver;

import java.util.EnumSet;
import java.util.Set;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTR;
import com.trtr.civ.CivModule;
import com.trtr.process.ChronicLoad;
import com.trtr.process.ChronicLoad.Kind;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 慢性负荷（docs/013 铅中毒、汞）：玩家身上的附加数据，随存档保存。铅负荷到阈值后移动和挖掘变慢，
 * 汞负荷到阈值后手抖（准星晃动），砷负荷到阈值后虚弱。受游戏规则 trtrChronicPoison 控制，不致死。
 * 别的模块（砷、汞齐）用 {@link #add} 累加。
 */
public final class Toxicity {
    /** 三种负荷。不可变。 */
    public record Loads(double lead, double mercury, double arsenic) {
        public static final Loads NONE = new Loads(0, 0, 0);
        public static final Codec<Loads> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.optionalFieldOf("lead", 0.0).forGetter(Loads::lead),
                Codec.DOUBLE.optionalFieldOf("mercury", 0.0).forGetter(Loads::mercury),
                Codec.DOUBLE.optionalFieldOf("arsenic", 0.0).forGetter(Loads::arsenic)).apply(instance, Loads::new));

        public double of(Kind kind) {
            return switch (kind) {
                case LEAD -> lead;
                case MERCURY -> mercury;
                case ARSENIC -> arsenic;
            };
        }

        public Loads with(Kind kind, double value) {
            return switch (kind) {
                case LEAD -> new Loads(value, mercury, arsenic);
                case MERCURY -> new Loads(lead, value, arsenic);
                case ARSENIC -> new Loads(lead, mercury, value);
            };
        }
    }

    public static final float TREMOR_DEGREES = 2.5F;
    private static final int SYMPTOM_TICKS = 60;

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, TRTR.MODID);
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Loads>> LOADS = ATTACHMENTS.register("toxicity",
            () -> AttachmentType.builder(() -> Loads.NONE).serialize(Loads.CODEC).build());

    static void register(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, event -> {
            if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 20 == 0) {
                second(player);
            }
        });
    }

    public static boolean enabled(Player player) {
        var rule = CivModule.chronicPoisonRule();
        return rule == null || player.level().getGameRules().getBoolean(rule);
    }

    public static double load(Player player, Kind kind) {
        return player.getData(LOADS).of(kind);
    }

    /** 给玩家累加一种负荷（可为负）。规则关闭、创造与旁观模式下不累积。 */
    public static void add(Player player, Kind kind, double amount) {
        if (player.level().isClientSide() || !enabled(player) || player.isCreative() || player.isSpectator()) {
            return;
        }
        Loads loads = player.getData(LOADS);
        player.setData(LOADS, loads.with(kind, ChronicLoad.add(kind, loads.of(kind), amount)));
    }

    public static boolean symptomatic(Player player, Kind kind) {
        return ChronicLoad.symptomatic(kind, load(player, kind));
    }

    /** 一秒：先按周围冒烟的设备累加，出症状，然后消退。返回这一秒出了症状的负荷。规则关闭时负荷清零。 */
    public static Set<Kind> second(ServerPlayer player) {
        Set<Kind> shown = EnumSet.noneOf(Kind.class);
        if (!enabled(player)) {
            if (!player.getData(LOADS).equals(Loads.NONE)) player.setData(LOADS, Loads.NONE);
            return shown;
        }
        for (Kind kind : Kind.values()) {
            double exposure = Fumes.exposure(player.level(), player.blockPosition(), kind);
            if (exposure > 0) add(player, kind, exposure);
        }
        Loads loads = player.getData(LOADS);
        if (loads.equals(Loads.NONE)) {
            return shown;
        }
        for (Kind kind : Kind.values()) {
            if (ChronicLoad.symptomatic(kind, loads.of(kind))) {
                shown.add(kind);
            }
            loads = loads.with(kind, ChronicLoad.decay(kind, loads.of(kind)));
        }
        player.setData(LOADS, loads);
        if (shown.contains(Kind.LEAD)) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SYMPTOM_TICKS, 0, true, false, true));
            player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, SYMPTOM_TICKS, 0, true, false, true));
        }
        if (shown.contains(Kind.ARSENIC)) {
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, SYMPTOM_TICKS, 0, true, false, true));
        }
        if (shown.contains(Kind.MERCURY)) {
            tremor(player);
        }
        return shown;
    }

    /** 手抖：把视角往随机方向拨一下。位置用相对量传，不会把玩家拉回去。 */
    private static void tremor(ServerPlayer player) {
        if (player instanceof FakePlayer || player.connection == null) {
            return;
        }
        float yaw = (player.getRandom().nextFloat() - 0.5F) * 2 * TREMOR_DEGREES;
        float pitch = (player.getRandom().nextFloat() - 0.5F) * 2 * TREMOR_DEGREES;
        player.connection.teleport(player.getX(), player.getY(), player.getZ(), player.getYRot() + yaw,
                net.minecraft.util.Mth.clamp(player.getXRot() + pitch, -90F, 90F), EnumSet.allOf(RelativeMovement.class));
    }

    private Toxicity() {}
}
