package com.trtr.fluid;

import com.trtr.chem.Solution;
import com.trtr.water.Waters;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/** 敞着的水当管路的一头（{@link Waters}）：河、池塘、矿坑。at 是取水或放水的那一格，who 是替它记账的设备。 */
record OpenWater(ServerLevel level, BlockPos at, BlockPos who) implements LiquidPort {
    @Override
    public Level getLevel() {
        return level;
    }

    @Override
    public BlockPos getBlockPos() {
        return at;
    }

    /** 水面；{@link FluidTransport} 会再加上这一带的海拔，所以这里只要方块坐标。 */
    @Override
    public double headY() {
        return Waters.surface(level, at) - Waters.datum(level, at);
    }

    @Override
    public double freeMb() {
        return 0;
    }

    @Override
    public double fill(Solution incoming) {
        return 0;
    }

    @Override
    public double outflowMb() {
        return Waters.frozen(level, at) ? 0 : Waters.available(level, at, who);
    }

    @Override
    public Solution peek(double milliBuckets) {
        return Waters.sample(level, at).scaled(milliBuckets / 1000);
    }

    @Override
    public Solution drain(double milliBuckets) {
        return Waters.draw(level, at, milliBuckets, who);
    }
}
