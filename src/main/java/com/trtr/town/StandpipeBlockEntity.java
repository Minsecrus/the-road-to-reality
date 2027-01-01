package com.trtr.town;

import com.trtr.chem.Solution;
import com.trtr.fluid.LiquidPort;
import com.trtr.fluid.VesselBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 公用水龙头：接在管路末端的一小箱水。水塔、高处的水池靠水头把它灌满（{@link com.trtr.fluid.FluidTransport}），
 * 塔空了、管子堵了、停了泵，它就滴不出水来，提水的人在边上等。混进了别的东西的水不能喝。
 */
public class StandpipeBlockEntity extends BlockEntity implements LiquidPort {
    /** 一只箱子装一桶，够五十个人各打一回。 */
    public static final double CAPACITY_MB = 1000;
    /** 溶着、浮着的东西超过这个比例就看得出来、尝得出来了。 */
    private static final double DRINKABLE = 0.002;

    private Solution water = Solution.EMPTY;

    public StandpipeBlockEntity(BlockPos pos, BlockState state) {
        super(TownModule.STANDPIPE_ENTITY.get(), pos, state);
    }

    public double volume() {
        return water.volumeMb();
    }

    public boolean clean() {
        return water.isEmpty() || (water.solutes().totalMass() + water.suspended().totalMass()) / Math.max(1, water.massG()) <= DRINKABLE;
    }

    @Override
    public double freeMb() {
        return Math.max(0, CAPACITY_MB - volume());
    }

    @Override
    public double fill(Solution incoming) {
        double taken = Math.min(freeMb(), incoming.volumeMb());
        if (taken <= 1e-6 || incoming.waterMb() < 0.5 * incoming.volumeMb()) return 0;
        water = water.plus(incoming.portion(taken));
        changed();
        return taken;
    }

    /** 接走至多 milliBuckets，返回接到多少。 */
    public double take(double milliBuckets) {
        double taken = Math.min(milliBuckets, volume());
        if (taken <= 1e-6) return 0;
        water = water.portion(volume() - taken);
        changed();
        return taken;
    }

    private void changed() {
        setChanged();
        boolean wet = volume() >= 1;
        if (level != null && getBlockState().getValue(StandpipeBlock.WET) != wet) level.setBlock(worldPosition, getBlockState().setValue(StandpipeBlock.WET, wet), 3);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("water", VesselBlockEntity.write(water));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        water = tag.contains("water") ? VesselBlockEntity.read(tag.getCompound("water")) : Solution.EMPTY;
    }
}
