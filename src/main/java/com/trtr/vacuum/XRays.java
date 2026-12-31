package com.trtr.vacuum;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.trtr.settler.SettlerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * X 射线出管子以后：沿朝向走一条直线，碰到整格的方块为止；路上的活物和荧光屏前挂的东西照出影子。
 *
 * <p><b>剂量的接口</b>：{@link #registerBeamListener}。机器每出一秒束就报一次 {@link Beam}。
 * 荧光屏挡不住束，屏后面的人也在里面。有人登记，剂量就归他算；没人登记时这里自己按皮肤红斑的门槛烫伤照久了的人。
 */
public final class XRays {
    /** 光束能走多远，格。 */
    public static final int RANGE = 6;

    /**
     * 一段束。
     *
     * @param source       靶所在的方块
     * @param direction    束的方向
     * @param seconds      这次出束多少秒（玩家的秒）
     * @param grayPerSecond 离靶一米处每秒的剂量，Gy；随距离的平方减
     */
    public record Beam(BlockPos source, Direction direction, double seconds, double kilovolts, double grayPerSecond) {}

    @FunctionalInterface
    public interface BeamListener {
        void beam(ServerLevel level, Beam beam);
    }

    private static final List<BeamListener> LISTENERS = new CopyOnWriteArrayList<>();

    /** 扩展点：接管剂量。 */
    public static void registerBeamListener(BeamListener listener) {
        LISTENERS.add(listener);
    }

    /** 束穿得过的最后一格：整格的石头、砖、金属挡死，荧光屏本身是终点。 */
    private static int reach(ServerLevel level, BlockPos source, Direction direction) {
        for (int step = 1; step <= RANGE; step++) {
            BlockPos pos = source.relative(direction, step);
            BlockState state = level.getBlockState(pos);
            if (level.getBlockEntity(pos) instanceof FluoroscopeBlockEntity || state.isCollisionShapeFullBlock(level, pos)) return step;
        }
        return RANGE;
    }

    static void fire(ServerLevel level, Beam beam) {
        int reach = reach(level, beam.source(), beam.direction());
        BlockPos end = beam.source().relative(beam.direction(), reach);
        AABB path = AABB.encapsulatingFullBlocks(beam.source().relative(beam.direction()), end).deflate(0.2);
        List<LivingEntity> hit = new ArrayList<>(level.getEntitiesOfClass(LivingEntity.class, path));
        if (level.getBlockEntity(end) instanceof FluoroscopeBlockEntity screen && screen.faces(beam.direction().getOpposite())) {
            screen.image(level, beam, hit.isEmpty() ? null : hit.get(0));
        }
        for (BeamListener listener : LISTENERS) listener.beam(level, beam);
        if (!LISTENERS.isEmpty()) return;
        // The screen does not stop the beam: whoever looks at it from straight behind is in it too.
        if (level.getBlockEntity(end) instanceof FluoroscopeBlockEntity) {
            AABB behind = AABB.encapsulatingFullBlocks(end.relative(beam.direction()), end.relative(beam.direction(), 3)).deflate(0.2);
            hit.addAll(level.getEntitiesOfClass(LivingEntity.class, behind));
        }
        hit.forEach(living -> redden(living, beam));
    }

    private static final String SKIN = "trtr_xray_skin", SKIN_AT = "trtr_xray_skin_at", SEEN = "trtr_xray_seen";
    /** 皮肤自己慢慢缓过来，每个游戏日去掉一半。 */
    private static final double HALF_LIFE_TICKS = 24_000;

    /** 没有剂量系统时的后果：当时什么也不觉得，攒够了才起泡溃烂。 */
    private static void redden(LivingEntity living, Beam beam) {
        if (living instanceof Player player && (player.isCreative() || player.isSpectator())) return;
        double metres = Math.max(0.5, Math.sqrt(living.distanceToSqr(beam.source().getCenter())));
        CompoundTag memory = living.getPersistentData();
        long now = living.level().getGameTime();
        double dose = memory.getDouble(SKIN) * Math.pow(0.5, (now - memory.getLong(SKIN_AT)) / HALF_LIFE_TICKS);
        dose += beam.grayPerSecond() * beam.seconds() * XRayRules.WORLD_CLOCK / (metres * metres);
        if (dose >= XRayRules.SKIN_BURN_GRAY) {
            living.hurt(living.damageSources().onFire(), 6);
            living.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 6000));
            if (living instanceof Player player) player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.trtr.xray.burn"), false);
            dose = XRayRules.SKIN_BURN_GRAY / 2;
        }
        memory.putDouble(SKIN, dose);
        memory.putLong(SKIN_AT, now);
    }

    /** 医生看着片子把断骨对正：停工的日子去掉一半。同一次伤只管一回。返回有没有用上。 */
    static boolean setBones(SettlerEntity patient) {
        CompoundTag memory = patient.getPersistentData();
        long now = patient.level().getGameTime();
        if (patient.offWorkDays() < 2 || memory.contains(SEEN) && now < memory.getLong(SEEN)) return false;
        memory.putLong(SEEN, now + 24_000L * patient.offWorkDays());
        patient.setOffWorkDays(patient.offWorkDays() / 2);
        return true;
    }

    private XRays() {}
}
