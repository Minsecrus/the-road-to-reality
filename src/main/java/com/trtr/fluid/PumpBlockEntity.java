package com.trtr.fluid;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 泵的方块实体：机械负载。扬程取最近一次泵送的高差。
 * 它是机械网络（docs/018）的节点：进、出液两面以外的四面都能接轴，每秒结算时网络把转速比额定转速交给 {@link #supplied}。
 */
public class PumpBlockEntity extends com.trtr.power.MechanicalBlockEntity implements PowerConsumer {
    public static final double WATTS_PER_STAGE = 200;
    public static final int BLOCKS_PER_STAGE = 8;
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

    /** 液体走前后两面，轴接在其余四面；往复式负载的凸轮轴不带泵。 */
    @Override
    public boolean connects(net.minecraft.core.Direction side, com.trtr.power.MechanicalBlockEntity other) {
        net.minecraft.core.Direction facing = getBlockState().getValue(PumpBlock.FACING);
        return side.getAxis() != facing.getAxis() && !other.isCamshaft();
    }

    /** 活塞泵的曲柄，人手、水轮直接带得动。 */
    @Override
    public double ratedSpeed() {
        return com.trtr.process.Shafting.MILL;
    }

    @Override
    public double demandWatts() {
        return requestedWatts();
    }

    /** 机械网络每秒结算一次。没接任何轴的泵没有动力。 */
    @Override
    protected void work(double ratio) {
        var component = networkComponent();
        if (component != null && component.size() > 1) {
            supplied(ratio);
        }
        com.trtr.block.RunningState.show(this, activeRatio() > 0);
        drawFromWorld();
    }

    /** 以给定的比例转一秒，不经机械网络（测试用）。 */
    public void turn(double ratio) {
        supplied(ratio);
        drawFromWorld();
    }

    /** 从天然水里抽进泵、还没送出去的水，mB。 */
    private double primed;

    /**
     * 进水口（背面）贴着原版水源：每次整格抽走一个水源方块，得 1000 mB，再按流量送进出水口那边的管道。
     * 那格水补不补得回来由原版决定——旁边有两格水源就马上续上，孤零零一格抽了就没了。岩浆和流动的水抽不了。
     */
    private void drawFromWorld() {
        if (level == null || activeRatio() <= 0) return;
        BlockPos intake = worldPosition.relative(getBlockState().getValue(PumpBlock.FACING).getOpposite());
        if (primed < WaterPails.BUCKET_MB * 0.1 && level.isLoaded(intake)) {
            net.minecraft.world.level.material.FluidState fluid = level.getFluidState(intake);
            BlockState there = level.getBlockState(intake);
            if (fluid.is(net.minecraft.tags.FluidTags.WATER) && fluid.isSource()
                    && there.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock && FluidTransport.accepts(this, natural(1))) {
                level.setBlock(intake, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                salt = VesselBlockItem.salty(level, intake);
                primed += WaterPails.BUCKET_MB;
                setChanged();
            }
        }
        if (primed > 1e-6) {
            double sent = FluidTransport.pushFrom(this, natural(primed));
            if (sent > 0) {
                primed = Math.max(0, primed - sent);
                setChanged();
            }
        }
    }

    /** 抽上来的是不是海水。 */
    private boolean salt;

    private com.trtr.chem.Solution natural(double milliBuckets) {
        return salt ? com.trtr.process.Brines.seaWater(milliBuckets) : com.trtr.chem.Solution.water(milliBuckets);
    }

    @Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("primed", primed);
        tag.putBoolean("salt", salt);
    }

    @Override
    protected void loadAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        primed = tag.getDouble("primed");
        salt = tag.getBoolean("salt");
    }

    @Override
    public void supplied(double ratio) {
        this.ratio = Math.max(0, ratio);
        this.suppliedAt = level == null ? 0 : level.getGameTime();
    }

    /** 当前转速比额定转速：只认轴，红石信号带不动泵。 */
    public double activeRatio() {
        if (level == null) {
            return 0;
        }
        boolean fresh = suppliedAt != Long.MIN_VALUE && level.getGameTime() - suppliedAt <= SUPPLY_TIMEOUT_TICKS;
        return fresh ? ratio : 0;
    }

    public int head() {
        return head;
    }

    void noteHead(int head) {
        this.head = Math.max(0, head);
    }
}
