package com.trtr.engine;

import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.LiquidPort;
import com.trtr.ironworks.IronworksModule;
import com.trtr.network.TorqueCurve;
import com.trtr.power.FlywheelBlockEntity;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.EngineGoverning;
import com.trtr.process.EngineRules;
import com.trtr.process.EngineRules.Cycle;
import com.trtr.process.EngineRules.Motor;
import com.trtr.process.Shafting;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 固定式内燃机（docs/040）：机械网络的动力源，转速就是它那根轴的转速。空手右键盘车，装了起动机和电瓶就自己转起来，红石信号也能叫它起停；
 * 调速和蒸汽机一样（{@link EngineGoverning}）：装了离心调速器油门跟着负荷走，没装就是手定的油门。
 * 废气只从头顶走，要接烟囱、烟道；水、油从管子来，煤气从气管来（{@link Gas}）。
 */
public class EngineBlockEntity extends MechanicalBlockEntity implements LiquidPort, com.trtr.measure.Heated, com.trtr.control.Throttled {
    private final Motor motor;
    /** 每个冲程吸进的油气就那么多，慢转也挤不出多大劲：带不动重载起步，要先空转起来再合上离合。 */
    private static final double STALL_TORQUE = 1.15;
    /** 慢到额定转速的这个比例就憋熄；刚着火的头几秒靠飞轮和半接的离合带着，不算。 */
    private static final double DIES_BELOW = 0.25;
    private static final int CATCH_SECONDS = 10;

    private final EngineGoverning.Trip trip = new EngineGoverning.Trip();
    private int firing;
    private boolean governor;
    private double throttle = 1;
    private boolean powered;
    private boolean proved;
    private long pulled;

    public EngineBlockEntity(BlockPos pos, BlockState state) {
        this(EngineModule.ENGINE_ENTITY.get(), pos, state);
    }

    protected EngineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        motor = new Motor(EngineModule.modelOf(state.getBlock()));
    }

    /** 煤气机：气管接到它身上，气先进气囊。 */
    public static final class Gas extends EngineBlockEntity implements com.trtr.fluid.GasReceiver {
        public Gas(BlockPos pos, BlockState state) {
            super(EngineModule.GAS_ENGINE_ENTITY.get(), pos, state);
        }

        @Override
        public Mixture receiveGas(Mixture gas) {
            if (com.trtr.process.Combustion.joules(gas) <= 0) return gas;
            Mixture left = motor().takeGas(gas);
            setChanged();
            return left;
        }
    }

    public Motor motor() {
        return motor;
    }

    /** 轴承泡在油底壳里，和活塞环用同一份机油。 */
    @Override
    protected double sump() {
        return motor.oil() > 0 ? 1 : 0;
    }

    /** 上一秒在轴上做的功，W。 */
    public double output() {
        return motor.running() ? Math.max(0, lastResult().watts()) : 0;
    }

    @Override
    public double inertia() {
        return Shafting.rotor(motor.model.watts, ratedSpeed(), 0.5);
    }

    public boolean governed() {
        return governor;
    }

    public boolean fitGovernor() {
        if (governor) return false;
        governor = true;
        setChanged();
        return true;
    }

    @Override
    public boolean connects(Direction side, MechanicalBlockEntity other) {
        return super.connects(side, other) && !other.isReciprocating();
    }

    private boolean hasFlywheel() {
        var component = networkComponent();
        if (component == null || level == null) return false;
        return component.cached("trtr:flywheel", () -> {
            for (BlockPos pos : component.nodes()) {
                if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof FlywheelBlockEntity) return true;
            }
            return false;
        });
    }

    // ---- 起动

    /** 盘一把车；着了返回 true。 */
    public boolean pull(double joules) {
        if (!ready() || !motor.crank(joules)) return false;
        started();
        return true;
    }

    /** 按一下起动钮。 */
    public boolean electricStart() {
        if (!ready() || motor.running() || !motor.electricStart()) return false;
        started();
        return true;
    }

    /** 有蓄电池就按钮，没有就盘一把；着了返回 true。 */
    public boolean crank() {
        if (electricStart() || pull(Servicing.PULL_JOULES)) return true;
        level.playSound(null, worldPosition, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 0.4F, 0.7F);
        setChanged();
        return false;
    }

    /** 关车。 */
    public void switchOff() {
        motor.stop("switched_off");
        setChanged();
    }

    private boolean ready() {
        motor.setBore(cylinderForm());
        if (motor.model.needsFlywheel && !hasFlywheel()) {
            motor.stop("no_flywheel");
            return false;
        }
        trip.reset();
        return true;
    }

    private void started() {
        firing = 0;
        level.playSound(null, worldPosition, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.BLOCKS, 0.6F, 0.6F);
        com.trtr.block.RunningState.show(this, true);
        setChanged();
    }

    // ---- 每秒

    @Override
    public TorqueCurve drive() {
        motor.setBore(cylinderForm());
        boolean signal = level.hasNeighborSignal(worldPosition);
        if (signal != powered) {
            powered = signal;
            if (signal) electricStart();
            else if (motor.running() && motor.canStartItself()) motor.stop("switched_off");
        }
        if (motor.running() && motor.model.needsFlywheel && !hasFlywheel()) motor.stop("no_flywheel");
        if (!motor.running()) return null;
        double rated = ratedSpeed(), torque = motor.model.watts * motor.strength() / rated, open = throttle;
        boolean governed = governor;
        return speed -> torque * EngineGoverning.torque(governed, open, speed / rated, STALL_TORQUE);
    }

    /** 缸套水凉到这个温度就不再往外送热，机器要热着才好用。 */
    private static final double JACKET_WARM_K = 340;

    @Override
    protected void work(double ratio) {
        if (!(level instanceof ServerLevel server)) return;
        boolean turning = motor.running();
        double strength = motor.strength();
        double torque = strength <= 0 ? 0 : lastResult().torque() * ratedSpeed() / (motor.model.watts * strength);
        double load = EngineGoverning.steamFraction(governor, throttle, ratio(), torque) * strength / motor.compression(); // what blows by is burnt for nothing
        Mixture exhaust = motor.step(load, Atmosphere.ambientK(level, worldPosition));
        // A tank of water against the cylinder takes the jacket's heat before it boils the jacket dry.
        motor.cooledBy(com.trtr.heat.WasteHeat.offer(server, worldPosition, com.trtr.heat.Fires.SIDE_W_PER_K * Math.max(0, motor.kelvin() - JACKET_WARM_K), motor.kelvin()));
        if (!turning) return;
        Atmosphere.releaseUp(server, worldPosition, exhaust);
        if (!motor.running()) {
            level.playSound(null, worldPosition, motor.stopped().equals("seized") ? SoundEvents.ANVIL_LAND : SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.8F, 0.6F);
        } else if (trip.step(ratio())) {
            motor.stop("tripped");
        } else if (++firing > CATCH_SECONDS && ratio() < DIES_BELOW) {
            motor.stop("stalled");
        } else {
            run(server);
        }
        if (motor.running() && lastResult().line().loadWatts() > 0) prove(server);
        strainCylinder(motor.model.cycle.pressureAtm());
        setChanged();
    }

    private void run(ServerLevel server) {
        boolean diesel = motor.model.cycle == Cycle.DIESEL;
        level.playSound(null, worldPosition, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, motor.knocking() || motor.oil() <= 0 ? 0.6F : 0.25F, diesel ? 0.55F : motor.knocking() ? 1.7F : 0.9F);
        server.sendParticles(diesel || motor.knocking() ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE,
                worldPosition.getX() + 0.5, worldPosition.getY() + 1.15, worldPosition.getZ() + 0.5, 2, 0.1, 0.05, 0.1, 0.01);
        if (motor.smokesBlue()) server.sendParticles(Servicing.BLUE_SMOKE, worldPosition.getX() + 0.5, worldPosition.getY() + 1.2, worldPosition.getZ() + 0.5, 4, 0.12, 0.15, 0.12, 0);
        if (motor.kelvin() > EngineRules.BOIL_K - 1) {
            server.sendParticles(ParticleTypes.CLOUD, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5, 3, 0.3, 0.1, 0.3, 0.01);
        }
    }

    /** 大单缸机两转才推一下；四只小缸的一转推两下。 */
    @Override
    public double[] pulses() {
        return motor.model.needsFlywheel ? com.trtr.process.Torsion.FOUR_STROKE : com.trtr.process.Torsion.DOUBLE_ACTING;
    }

    /** 单缸、双缸机的活塞来回甩，机座上配了平衡块也抖。 */
    @Override
    protected double beat() {
        return motor.running() ? 0.2 : 0;
    }

    @Override
    @org.jetbrains.annotations.Nullable
    protected com.trtr.upkeep.Fault ailment() {
        return Servicing.due(getBlockPos(), getBlockState().getBlock().getName(), motor, (who, part) -> who.click(getBlockPos(), part));
    }

    private void prove(ServerLevel server) {
        if (proved) return;
        proved = true;
        EngineModule.prove(server, worldPosition, motor.model);
    }

    @Override
    protected boolean showsRunning(double ratio) {
        return motor.running();
    }

    // ---- 油门，执行机构拨得动

    @Override
    public double opening() {
        return throttle;
    }

    @Override
    public void setOpening(double opening) {
        throttle = Math.clamp(opening, 0, 1);
        setChanged();
    }

    @Override
    public boolean free() {
        return !governor;
    }

    // ---- 液口：水、燃料、润滑油

    @Override
    public double freeMb() {
        return Math.max(motor.freeWaterMb(), Math.max(motor.freeFuelMb(), motor.freeOilMb()));
    }

    @Override
    public double fill(Solution incoming) {
        double taken = Servicing.pour(motor, incoming);
        if (taken > 0) setChanged();
        return taken;
    }

    // ---- 玩家

    @Override
    public boolean wants(ItemStack held) {
        return Servicing.wants(held) || held.is(EngineModule.STARTING_HANDLE.get()) || held.is(IronworksModule.CENTRIFUGAL_GOVERNOR.get()) && !governor;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (held.is(IronworksModule.CENTRIFUGAL_GOVERNOR.get())) {
            if (fitGovernor()) held.consume(1, player);
            player.displayClientMessage(status(), true);
        } else if (held.is(EngineModule.STARTING_HANDLE.get())) {
            useEmpty(player);
        } else {
            player.displayClientMessage(Servicing.apply(motor, player, hand, held), true);
            setChanged();
        }
    }

    /** 停着：起动；转着：看状态，潜行空手换一档油门，最后一档是关车。 */
    @Override
    public void useEmpty(Player player) {
        if (motor.running()) {
            if (player.isShiftKeyDown()) {
                boolean last = governor || throttle <= 0.25;
                throttle = last ? 1 : EngineGoverning.nextThrottle(throttle);
                if (last) motor.stop("switched_off");
                setChanged();
            }
        } else if (!player.isShiftKeyDown() && !electricStart() && level.getGameTime() - pulled >= Servicing.PULL_TICKS) {
            pulled = level.getGameTime();
            player.causeFoodExhaustion(Servicing.PULL_EXHAUSTION);
            level.playSound(null, worldPosition, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 0.4F, 0.7F);
            pull(Servicing.PULL_JOULES);
            setChanged();
        }
        player.displayClientMessage(status(), true);
    }

    @Override
    public Component status() {
        if (networkRefused()) return super.status();
        MutableComponent line = Servicing.status(motor);
        if (motor.running()) {
            line.append(" · ").append(governor ? Component.translatable("message.trtr.engine.governed")
                    : Component.translatable("message.trtr.engine.hand_throttle", percent(throttle)))
                    .append(" · ").append(com.trtr.knowledge.Senses.turning(this, measuredRpm(), measuredTorque()));
        }
        if (motor.running() && motor.compression() < 0.9) line.append(" · ").append(Component.translatable("message.trtr.engine.blows_by"));
        return line.append(bearingNote());
    }

    private static String percent(double fraction) {
        return String.format(Locale.ROOT, "%.0f", fraction * 100);
    }

    @Override
    public void dropContents() {
        if (governor) drop(new ItemStack(IronworksModule.CENTRIFUGAL_GOVERNOR.get()));
        governor = false;
        if (level != null) Servicing.dropFittings(motor, level, worldPosition);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("motor", MotorTag.write(motor));
        tag.putBoolean("governor", governor);
        tag.putDouble("throttle", throttle);
        tag.putInt("racing", trip.racingSeconds());
        tag.putInt("firing", firing);
        tag.putBoolean("powered", powered);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        MotorTag.read(motor, tag.getCompound("motor"));
        governor = tag.getBoolean("governor");
        throttle = tag.contains("throttle") ? Math.clamp(tag.getDouble("throttle"), 0, 1) : 1;
        trip.restore(tag.getInt("racing"), false);
        firing = tag.getInt("firing");
        powered = tag.getBoolean("powered");
    }

    /** 测点：冷却水的温度。 */
    @Override
    public double measuredK() {
        return motor.kelvin();
    }
}
