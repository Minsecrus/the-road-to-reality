package com.trtr.fluid;

import com.trtr.chem.Solution;
import com.trtr.water.Waters;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 管路和外面的水（{@link Waters}）相接的地方。自己这一格或者敞着的那一面有水，就是取水口：水面比另一头高，水自己流过去；
 * 低的要泵来吸。水也从这里放出去：放进水里，或者淌在它面前。两头水面一样高就不流。
 */
public class PipeMouthBlockEntity extends BlockEntity implements LiquidPort {
    public PipeMouthBlockEntity(BlockPos pos, BlockState state) {
        super(FluidModule.PIPE_MOUTH_ENTITY.get(), pos, state);
    }

    /** 敞口对着的那一格。 */
    private BlockPos front() {
        return worldPosition.relative(getBlockState().getValue(PipeMouthBlock.FACING));
    }

    /** 浸着它的那格水；没有返回 null。 */
    private BlockPos water() {
        if (level.getFluidState(worldPosition).is(FluidTags.WATER)) return worldPosition;
        BlockPos front = front();
        return level.isLoaded(front) && level.getFluidState(front).is(FluidTags.WATER) ? front : null;
    }

    /** 水放到哪一格。 */
    private BlockPos outlet() {
        BlockPos water = water();
        return water == null ? front() : water;
    }

    void stepSecond() {
        if (water() != null) FluidTransport.push(this);
    }

    /** 水面，按方块坐标（{@link FluidTransport} 会再加上这一带的海拔）。 */
    private double surface(BlockPos water) {
        ServerLevel server = (ServerLevel) level;
        return Waters.surface(server, water) - Waters.datum(server, water);
    }

    @Override
    public double headY() {
        BlockPos water = water();
        return water == null ? worldPosition.getY() + 0.5 : surface(water);
    }

    @Override
    public double inletY() {
        BlockPos water = water();
        double mouth = worldPosition.getY() + 0.5;
        return water == null ? mouth : Math.max(mouth, surface(water));
    }

    @Override
    public double freeMb() {
        return Math.min(MOST, Waters.room((ServerLevel) level, outlet()));
    }

    /** 收得下多少都行。 */
    private static final double MOST = 1e9;

    @Override
    public double fill(Solution incoming) {
        if (incoming.isEmpty() || !(level instanceof ServerLevel server)) return 0;
        BlockPos outlet = outlet();
        double accepted = incoming.volumeMb();
        if (incoming.waterMb() > 1e-9) {
            accepted *= Waters.release(server, outlet, incoming, worldPosition) / incoming.waterMb();
        } else {
            Waters.discharge(server, outlet, incoming);
        }
        if (accepted > 0 && !outlet.equals(worldPosition)) {
            server.sendParticles(ParticleTypes.SPLASH, outlet.getX() + 0.5, outlet.getY() + 0.6, outlet.getZ() + 0.5, 6, 0.25, 0.1, 0.25, 0.02);
        }
        return accepted;
    }

    @Override
    public double outflowMb() {
        BlockPos water = level instanceof ServerLevel ? water() : null;
        return water == null || Waters.frozen(level, water) ? 0 : Waters.available((ServerLevel) level, water, worldPosition);
    }

    @Override
    public Solution peek(double milliBuckets) {
        BlockPos water = water();
        return water == null ? Solution.EMPTY : Waters.sample((ServerLevel) level, water).scaled(milliBuckets / 1000);
    }

    @Override
    public Solution drain(double milliBuckets) {
        BlockPos water = water();
        return water == null ? Solution.EMPTY : Waters.draw((ServerLevel) level, water, milliBuckets, worldPosition);
    }
}
