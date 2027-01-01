package com.trtr.knowledge;

import com.trtr.process.SensoryCues;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/**
 * 感官提示（docs/022 二）：按"含义"放烟、出声，各模块不必各自挑粒子。数值表在 process.SensoryCues。
 *
 * <pre>
 * Cues.smoke(level, pos, SensoryCues.Smoke.YELLOW);       // 焙烧硫化矿
 * Cues.sound(level, pos, SensoryCues.Sound.HISS);         // 水碰到热物
 * int light = Cues.fireLight(temperatureK);               // 火色对应的光照等级
 * </pre>
 */
public final class Cues {
    /** 烟从封住的设备上方冒出来：最多往上找这么多格的空处。 */
    public static final int VENT_SEARCH = 4;

    public static int fireLight(double temperatureK) {
        return SensoryCues.fireLight(temperatureK);
    }

    /** 这种烟用的粒子：白、灰、黑用原版的烟，其余用染色粒子；贴地的烟用会下沉的尘。 */
    public static ParticleOptions particle(SensoryCues.Smoke smoke) {
        Vec3 colour = Vec3.fromRGB24(smoke.rgb());
        return switch (smoke) {
            case WHITE_LIGHT -> ParticleTypes.CAMPFIRE_COSY_SMOKE;
            case GREY -> ParticleTypes.SMOKE;
            case BLACK_DENSE -> ParticleTypes.LARGE_SMOKE;
            case BLUE_FLAME -> ParticleTypes.SOUL_FIRE_FLAME;
            default -> smoke.heavy() ? new DustParticleOptions(colour.toVector3f(), 1.6F)
                    : ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, (float) colour.x, (float) colour.y, (float) colour.z);
        };
    }

    /** 在一点放一次烟；每秒调用一次即可形成持续的烟柱。 */
    public static void smoke(ServerLevel level, double x, double y, double z, SensoryCues.Smoke smoke) {
        double spread = smoke.heavy() ? 0.6 : 0.2;
        level.sendParticles(particle(smoke), x, y, z, smoke.density(), spread, smoke.heavy() ? 0.05 : 0.15, spread,
                smoke.heavy() ? 0.0 : 0.01);
    }

    /** 在一个方块上方放烟：往上找到第一格空处，贴地的烟则放在方块脚边。 */
    public static void smoke(ServerLevel level, BlockPos source, SensoryCues.Smoke smoke) {
        if (smoke.heavy()) {
            smoke(level, source.getX() + 0.5, source.getY() + 0.1, source.getZ() + 0.5, smoke);
            return;
        }
        BlockPos vent = vent(level, source);
        smoke(level, vent.getX() + 0.5, vent.getY() + 0.1, vent.getZ() + 0.5, smoke);
    }

    /** source 正上方第一格不挡烟的位置；找不到就是紧挨着的上一格。 */
    public static BlockPos vent(ServerLevel level, BlockPos source) {
        BlockPos.MutableBlockPos cursor = source.mutable();
        for (int step = 0; step < VENT_SEARCH; step++) {
            cursor.move(0, 1, 0);
            if (!level.getBlockState(cursor).isSolidRender(level, cursor)) {
                return cursor.immutable();
            }
        }
        return source.above();
    }

    public static SoundEvent event(SensoryCues.Sound sound) {
        return switch (sound) {
            case CRACKLE -> SoundEvents.CAMPFIRE_CRACKLE;
            case ROAR -> SoundEvents.BLASTFURNACE_FIRE_CRACKLE;
            case HISS, LEAK -> SoundEvents.FIRE_EXTINGUISH;
            case BOIL -> SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT;
            case RING_CLEAR -> SoundEvents.AMETHYST_BLOCK_CHIME;
            case RING_DULL -> SoundEvents.DECORATED_POT_HIT;
            case CREAK -> SoundEvents.WOODEN_DOOR_OPEN;
            case HAMMER -> SoundEvents.COPPER_GRATE_HIT;
        };
    }

    public static void sound(ServerLevel level, BlockPos pos, SensoryCues.Sound sound) {
        float pitch = switch (sound) {
            case LEAK -> 0.5F;
            case CREAK, HAMMER -> 0.6F;
            case RING_DULL -> 0.7F;
            default -> 1.0F;
        };
        level.playSound(null, pos, event(sound), SoundSource.BLOCKS, sound == SensoryCues.Sound.LEAK ? 0.3F : 0.7F, pitch);
    }

    private Cues() {}
}
