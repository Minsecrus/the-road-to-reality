package com.trtr.lime;

import com.trtr.process.LimeRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/** 生石灰消化放热（docs/013、016 危险物）：蒸汽、嘶嘶声，周围 2 格内的生物烫伤。 */
public final class Scald {
    static final float DAMAGE = 2.0F;

    public static void at(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        server.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 12, 0.3, 0.2, 0.3, 0.02);
        server.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.7F, 1.2F);
        AABB area = new AABB(pos).inflate(LimeRules.SCALD_RADIUS);
        for (LivingEntity entity : server.getEntitiesOfClass(LivingEntity.class, area)) {
            entity.hurt(server.damageSources().hotFloor(), DAMAGE);
        }
    }

    private Scald() {}
}
