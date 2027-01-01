package com.trtr.fluid;

import java.util.Set;

import com.trtr.control.Throttled;
import com.trtr.measure.Measured;
import com.trtr.measure.Quantity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 手轮阀开到几成，和这一秒从里面过了多少。方块状态只记开没开：手轮的样子，和管路通不通。 */
public class ValveBlockEntity extends BlockEntity implements Throttled, Measured {
    private double opening;
    /** 正在过的这一秒，和刚过完的那一秒，mB。 */
    private long second;
    private double passing, passed;

    public ValveBlockEntity(BlockPos pos, BlockState state) {
        super(FluidModule.VALVE_ENTITY.get(), pos, state);
        opening = state.getValue(ValveBlock.OPEN) ? 1 : 0; // an old save only knows open and shut
    }

    @Override
    public double opening() {
        return opening;
    }

    @Override
    public void setOpening(double opening) {
        this.opening = Math.clamp(opening, 0, 1);
        setChanged();
        boolean open = this.opening > 0;
        if (level != null && getBlockState().getValue(ValveBlock.OPEN) != open) level.setBlock(worldPosition, getBlockState().setValue(ValveBlock.OPEN, open), 3);
    }

    /** 从阀里过了这么多。{@link FluidTransport} 每送一份记一次。 */
    void passed(double milliBuckets) {
        roll();
        passing += milliBuckets;
    }

    private void roll() {
        long now = level == null ? 0 : level.getGameTime() / 20;
        if (now == second) return;
        passed = now == second + 1 ? passing : 0;
        passing = 0;
        second = now;
    }

    /** 测点：流量。阀体里的节流口两边有压差，压差就是流量，流量计都是这样装在阀旁边的。 */
    @Override
    public Set<Quantity> quantities(Direction side) {
        return Set.of(Quantity.FLOW);
    }

    @Override
    public double measure(Quantity quantity, Direction side) {
        if (quantity != Quantity.FLOW) return Double.NaN;
        roll();
        return passed / 1000;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("opening", opening);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        opening = tag.contains("opening") ? Math.clamp(tag.getDouble("opening"), 0, 1) : getBlockState().getValue(ValveBlock.OPEN) ? 1 : 0;
    }
}
