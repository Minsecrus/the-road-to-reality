package com.trtr.fluid;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 泵的方块实体：机械负载。扬程取最近一次泵送的高差。
 * 它是机械网络（docs/018）的节点：进、出液两面以外的四面都能接轴，每秒结算时网络把转速比额定转速交给 {@link #supplied}。
 */
public class PumpBlockEntity extends com.trtr.power.MechanicalBlockEntity implements PowerConsumer, com.trtr.measure.Measured {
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

    /** 从天然水里抽进泵、还没送出去的水，带着那里的成分和冷热。 */
    private com.trtr.chem.Solution primed = com.trtr.chem.Solution.EMPTY;

    /** 进水口（背面）贴着水：出水口那边收得下多少就从 {@link com.trtr.water.Waters} 取多少，按流量送进管道。岩浆抽不了。 */
    private void drawFromWorld() {
        if (!(level instanceof net.minecraft.server.level.ServerLevel server) || activeRatio() <= 0) return;
        BlockPos intake = worldPosition.relative(getBlockState().getValue(PumpBlock.FACING).getOpposite());
        double wanted = FluidTransport.PUMP_MB * activeRatio() - primed.volumeMb();
        if (wanted > 1e-6 && FluidTransport.accepts(this, com.trtr.chem.Solution.water(1)) && !com.trtr.water.Waters.frozen(level, intake)) {
            com.trtr.chem.Solution drawn = com.trtr.water.Waters.draw(server, intake, wanted, worldPosition);
            if (!drawn.isEmpty()) {
                primed = primed.isEmpty() ? drawn : primed.plus(drawn);
                setChanged();
            }
        }
        if (primed.volumeMb() > 1e-6) {
            double sent = FluidTransport.pushFrom(this, primed);
            if (sent > 0) {
                primed = primed.scaled(Math.max(0, 1 - sent / primed.volumeMb()));
                setChanged();
            }
        }
    }

    @Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!primed.isEmpty()) tag.put("held", VesselBlockEntity.write(primed));
    }

    @Override
    protected void loadAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // Older saves kept only how much, and whether it came out of the sea.
        primed = tag.contains("held") ? VesselBlockEntity.read(tag.getCompound("held"))
                : tag.getBoolean("salt") ? com.trtr.process.Brines.seaWater(tag.getDouble("primed")) : com.trtr.chem.Solution.water(tag.getDouble("primed"));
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

    /** 测点：出水口的压力就是它顶着的那柱水，一格一米；进水口没有压力。 */
    @Override
    public java.util.Set<com.trtr.measure.Quantity> quantities(net.minecraft.core.Direction side) {
        return java.util.Set.of(com.trtr.measure.Quantity.PRESSURE);
    }

    @Override
    public double measure(com.trtr.measure.Quantity quantity, net.minecraft.core.Direction side) {
        if (quantity != com.trtr.measure.Quantity.PRESSURE) return Double.NaN;
        boolean outlet = side == null || side == getBlockState().getValue(PumpBlock.FACING);
        return outlet && activeRatio() > 0 ? 9.80665 * head : 0;
    }
}
