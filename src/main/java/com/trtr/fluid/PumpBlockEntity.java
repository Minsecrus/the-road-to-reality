package com.trtr.fluid;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 泵的方块实体：机械负载。扬程取最近一次泵送的高差。 */
public class PumpBlockEntity extends BlockEntity implements PowerConsumer {
    public static final double WATTS_PER_STAGE = 200;
    public static final int BLOCKS_PER_STAGE = 8;
    /** 低于这个比例停转（docs/018 机械动力）。 */
    public static final double STALL_RATIO = 0.3;
    private static final int SUPPLY_TIMEOUT_TICKS = 40;

    private double ratio;
    private long suppliedAt = Long.MIN_VALUE;
    private int head;

    public PumpBlockEntity(BlockPos pos, BlockState state) {
        super(FluidModule.PUMP_ENTITY.get(), pos, state);
    }

    /** 扬程 head 格所需的功率：每 8 格 200 W，不足 8 格按 8 格。 */
    public static double wattsFor(int head) {
        return WATTS_PER_STAGE * Math.max(1, Math.ceil(Math.max(0, head) / (double) BLOCKS_PER_STAGE));
    }

    @Override
    public double requestedWatts() {
        return wattsFor(head);
    }

    @Override
    public void supplied(double ratio) {
        this.ratio = Math.max(0, Math.min(1, ratio));
        this.suppliedAt = level == null ? 0 : level.getGameTime();
    }

    /** 当前转速比例 0～1。红石信号视为满速（没有机械网络时的替代驱动）。 */
    public double activeRatio() {
        if (level == null) {
            return 0;
        }
        if (level.hasNeighborSignal(worldPosition)) {
            return 1;
        }
        boolean fresh = suppliedAt != Long.MIN_VALUE && level.getGameTime() - suppliedAt <= SUPPLY_TIMEOUT_TICKS;
        return fresh && ratio >= STALL_RATIO ? ratio : 0;
    }

    public int head() {
        return head;
    }

    void noteHead(int head) {
        this.head = Math.max(0, head);
    }
}
