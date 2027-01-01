package com.trtr.fluid;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 活塞泵：转一圈推出一份，所以流量只看转速，不看对面多高；要使多大劲看它得把水顶到多高，加上管子里一路的损失。
 * 管子细了长了，泵不会少出水，只会更沉，把轴拖慢。进口的水靠大气压托上来：泵离水面太高、吸水管太长、水太热，
 * 缸里的水就化成汽，咔咔响，出水变少（汽蚀），再高就一点也吸不上来。把泵放低最便宜。
 *
 * <p>它是机械网络（docs/018）的节点：进、出液两面以外的四面都能接轴，每秒结算时网络把转速比额定转速交给 {@link #supplied}。
 */
public class PumpBlockEntity extends com.trtr.power.MechanicalBlockEntity implements PowerConsumer, com.trtr.measure.Measured {
    private static final int SUPPLY_TIMEOUT_TICKS = 40;

    private double ratio;
    private long suppliedAt = Long.MIN_VALUE;
    /** 上次干活时把水顶高了几格（连管路损失）、过了多少水、吸上来几成。 */
    private double head;
    private double inlet;
    private double flow;
    private double sucking = 1;
    private long workedAt = Long.MIN_VALUE / 2;

    public PumpBlockEntity(BlockPos pos, BlockState state) {
        super(FluidModule.PUMP_ENTITY.get(), pos, state);
    }

    /** 额定转速下要的功率：把满排量顶到 {@link #head()} 那么高；吸不满的时候缸里是空的，轻一些。没有活干只剩摩擦。 */
    @Override
    public double requestedWatts() {
        return level != null && level.getGameTime() - workedAt > SUPPLY_TIMEOUT_TICKS ? com.trtr.process.MechanicalPower.PUMP_FRICTION_WATTS
                : com.trtr.process.MechanicalPower.PUMP_FRICTION_WATTS
                        + sucking * com.trtr.process.WaterScale.watts(FluidTransport.PUMP_MB, head) / com.trtr.process.MechanicalPower.PUMP_EFFICIENCY;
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

    /** 旧存档里从天然水里抽进泵、还没送出去的水。 */
    private com.trtr.chem.Solution primed = com.trtr.chem.Solution.EMPTY;

    /** 进水口（背面）直接贴着水：那片水就是源头，经过自己送进管道。要从更低的地方吸，接管子和管口（{@link PipeMouthBlockEntity}）。 */
    private void drawFromWorld() {
        if (!(level instanceof net.minecraft.server.level.ServerLevel server) || activeRatio() <= 0) return;
        net.minecraft.core.Direction facing = getBlockState().getValue(PumpBlock.FACING);
        BlockPos intake = worldPosition.relative(facing.getOpposite());
        if (!level.isLoaded(intake) || !level.getFluidState(intake).is(net.minecraft.tags.FluidTags.WATER)) return;
        if (!primed.isEmpty()) {
            com.trtr.water.Waters.discharge(server, intake, primed);
            primed = com.trtr.chem.Solution.EMPTY;
            setChanged();
        }
        FluidTransport.push(new OpenWater(server, intake, worldPosition), facing);
    }

    @Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!primed.isEmpty()) tag.put("held", VesselBlockEntity.write(primed));
        tag.putDouble("head", head);
    }

    @Override
    protected void loadAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        head = tag.getDouble("head");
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

    /** 上次干活时把水顶高了几格，连管路损失。 */
    public double head() {
        return head;
    }

    /** 管路告诉它：这一秒从进口到出口顶高了 head 格，进口的水头比泵高 inlet 格（吸着是负的），过了 milliBuckets，缸吸上来 share 成。 */
    void worked(double head, double inlet, double milliBuckets, double share) {
        this.inlet = inlet;
        if (share > 0) this.head = Math.max(0, head);
        flow = milliBuckets;
        sucking = share;
        workedAt = level == null ? 0 : level.getGameTime();
        setChanged();
        if (share < 0.95 && level instanceof net.minecraft.server.level.ServerLevel server) {
            // Steam bubbles collapsing in the cylinder: a rattle like gravel.
            server.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.GRAVEL_HIT, net.minecraft.sounds.SoundSource.BLOCKS, 0.7F, 0.6F);
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.BUBBLE_POP, worldPosition.getX() + 0.5, worldPosition.getY() + 0.9,
                    worldPosition.getZ() + 0.5, 4, 0.3, 0.1, 0.3, 0.02);
        }
    }

    private boolean idle() {
        return level == null || level.getGameTime() - workedAt > SUPPLY_TIMEOUT_TICKS;
    }

    @Override
    public void useEmpty(net.minecraft.world.entity.player.Player player) {
        String how = activeRatio() <= 0 ? "still" : sucking <= 0 && !idle() ? "no_suction" : idle() ? "nothing" : sucking < 0.95 ? "cavitating" : "pumping";
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable("sense.trtr.pump." + how).append(" · ").append(status()), true);
    }

    // ---- 测点：流量，和出水口、进水口各自的压力。进口在吸，表上就是零

    @Override
    public java.util.Set<com.trtr.measure.Quantity> quantities(net.minecraft.core.Direction side) {
        return java.util.Set.of(com.trtr.measure.Quantity.FLOW, com.trtr.measure.Quantity.PRESSURE);
    }

    @Override
    public double measure(com.trtr.measure.Quantity quantity, net.minecraft.core.Direction side) {
        return switch (quantity) {
            case FLOW -> idle() ? 0 : com.trtr.process.WaterScale.litresPerSecond(flow);
            case PRESSURE -> {
                boolean suction = side == getBlockState().getValue(PumpBlock.FACING).getOpposite();
                yield idle() ? 0 : com.trtr.process.WaterScale.WEIGHT * Math.max(0, suction ? inlet : inlet + head) / 1000;
            }
            default -> Double.NaN;
        };
    }
}
