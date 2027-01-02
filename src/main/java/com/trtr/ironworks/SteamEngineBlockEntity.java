package com.trtr.ironworks;

import com.trtr.civ.Civilization;
import com.trtr.civ.Milestone;
import com.trtr.knowledge.Milestones;
import com.trtr.electric.DynamoBlockEntity;
import com.trtr.network.TorqueCurve;
import com.trtr.power.FlywheelBlockEntity;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.EngineGoverning;
import com.trtr.process.Shafting;
import com.trtr.process.SteamRules;
import com.trtr.process.SteamRules.Engine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 蒸汽机（docs/014 蒸汽、018 动力源）：机械网络的动力源。挨着一口够档次、有汽的锅炉就有劲，
 * 每秒按轴上真正出的功从锅炉取 功 ÷ 效率 的汽。转速就是它那根轴的转速。瓦特机及以上要网络里有飞轮；汽轮机只带发电机。
 */
public class SteamEngineBlockEntity extends MechanicalBlockEntity implements com.trtr.control.Throttled {
    /** 漏得比这多，活塞四周就看得见喷汽。 */
    private static final double LEAKS = 0.9;

    private boolean milestone;
    private String stopped = "no_boiler";
    /** 调速（docs/014 蒸汽）：装了离心调速器汽门跟着负荷走；没装就按手定的开度进汽。规则在 process.EngineGoverning。 */
    private boolean governor;
    private double throttle = 1.0;
    private final EngineGoverning.Trip trip = new EngineGoverning.Trip();

    public SteamEngineBlockEntity(BlockPos pos, BlockState state) {
        super(IronworksModule.STEAM_ENGINE_ENTITY.get(), pos, state);
    }

    public Engine engine() {
        return IronworksModule.engineOf(getBlockState().getBlock());
    }

    public BoilerBlockEntity boiler() {
        if (level == null) return null;
        for (Direction side : Direction.values()) {
            BlockPos next = worldPosition.relative(side);
            if (level.isLoaded(next) && level.getBlockEntity(next) instanceof BoilerBlockEntity boiler) return boiler;
        }
        return null;
    }

    /** 汽门是不是自己跟着负荷走：装了调速器，或者是用不着调速器的大气式。 */
    public boolean governed() {
        return governor || !EngineGoverning.needsGovernor(engine());
    }

    public void setThrottle(double value) {
        throttle = Math.clamp(value, 0, 1);
        setChanged();
    }

    /** 汽门，执行机构拨得动：开多少就进多少汽（{@link EngineGoverning#steamFraction}）。装了调速器的归调速器。 */
    @Override
    public double opening() {
        return throttle;
    }

    @Override
    public void setOpening(double opening) {
        setThrottle(opening);
    }

    @Override
    public boolean free() {
        return !governed();
    }

    /** 装上调速器。 */
    public boolean fitGovernor() {
        if (governor || !EngineGoverning.needsGovernor(engine())) return false;
        governor = true;
        setChanged();
        return true;
    }

    /** 上一秒在轴上做的功，W。 */
    public double output() {
        return stopped.equals("running") ? Math.max(0, lastResult().watts()) : 0;
    }

    /** 不转的原因（语言键后缀）；在转时为 running。 */
    public String stopped() {
        return stopped;
    }

    private boolean networkHas(Class<?> type, String key) {
        var component = networkComponent();
        if (component == null || level == null) return false;
        return component.cached(key, () -> {
            for (BlockPos pos : component.nodes()) {
                if (level.isLoaded(pos) && type.isInstance(level.getBlockEntity(pos))) return true;
            }
            return false;
        });
    }

    /** 正在转，轴上带着发电机。 */
    public boolean drivesGenerator() {
        return output() > 0 && networkHas(DynamoBlockEntity.class, "trtr:generator");
    }

    @Override
    public boolean connects(Direction side, MechanicalBlockEntity other) {
        return super.connects(side, other) && !other.isReciprocating();
    }

    /** 进缸的汽有几成在推活塞；气缸不圆就从活塞边上漏掉。 */
    public double kept() {
        return engine().kept(cylinderForm());
    }

    /** 汽轮机的叶片离机壳只有零点几毫米，轴瓦旷过了就擦上。 */
    @Override
    public double wornOut() {
        return engine() == Engine.TURBINE ? SteamRules.TURBINE_RUBS : super.wornOut();
    }

    /** 连杆、曲轴、活塞：额定转速时存着半秒的额定功。 */
    @Override
    public double inertia() {
        return Shafting.rotor(engine().watts(), ratedSpeed(), 0.5);
    }

    /** 一只大活塞来回，配重也抵不干净。 */
    @Override
    protected double beat() {
        return ratio() > 0 ? 0.5 : 0;
    }

    @Override
    public TorqueCurve drive() {
        Engine engine = engine();
        BoilerBlockEntity boiler = boiler();
        if (boiler == null) {
            stopped = "no_boiler";
        } else if (!SteamRules.boilerServes(boiler.boiler().tier(), engine)) {
            stopped = "weak_boiler";
        } else if (!boiler.boiler().canDrive(engine)) {
            stopped = boiler.boiler().waterMb() <= 1e-6 ? "no_water" : "no_steam";
        } else if (engine.needsFlywheel() && !networkHas(FlywheelBlockEntity.class, "trtr:flywheel")) {
            stopped = "no_flywheel";
        } else if (engine.generatorOnly() && !networkHas(DynamoBlockEntity.class, "trtr:generator")) {
            stopped = "no_generator";
        } else if (trip.tripped()) {
            stopped = "tripped";
        } else {
            stopped = "running";
        }
        if (!stopped.equals("running")) return null;
        double torque = engine.watts() * kept() / ratedSpeed(), rated = ratedSpeed();
        boolean governed = governed() && throttle > 0; // shut at the stop valve, the governor has nothing to govern
        return speed -> torque * EngineGoverning.torque(governed, throttle, speed / rated, EngineGoverning.STEAM_STALL);
    }

    @Override
    protected void work(double ratio) {
        BoilerBlockEntity boiler = boiler();
        if (!stopped.equals("running") || boiler == null) return;
        double torque = lastResult().torque() * ratedSpeed() / (engine().watts() * kept()); // what leaks past the piston is boiled all the same
        double admitted = EngineGoverning.steamFraction(governed() && throttle > 0, throttle, ratio(), torque);
        double steam = boiler.boiler().draw(engine(), admitted) * engine().steamWatts() * Math.min(1, admitted);
        if (kept() < LEAKS && ratio() > 0 && level instanceof ServerLevel server) {
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5,
                    (int) Math.ceil(8 * (1 - kept())), 0.25, 0.1, 0.25, 0.03);
            level.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.FIRE_EXTINGUISH, net.minecraft.sounds.SoundSource.BLOCKS, (float) (0.5 * (1 - kept())), 1.6F);
        }
        boiler.setChanged();
        if (ratio() > 0) strainCylinder(engine().gaugeAtm());
        // All the heat that did not become work leaves with the exhaust, or with the jet water of the condenser.
        double spent = steam - output();
        if (spent > 0 && level instanceof ServerLevel server) {
            com.trtr.heat.WasteHeat.shed(server, worldPosition, spent, engine().condensateReturn() > 0 ? SteamRules.CONDENSATE_K : com.trtr.process.Solutions.BOILING_K);
        }
        if (trip.step(ratio())) {
            setChanged();
        }
        if (lastResult().line().loadWatts() > 0 && !milestone && level instanceof ServerLevel server) {
            milestone = true;
            Civilization.reach(server, Milestone.STEAM);
            Milestones.awardNear(server, worldPosition, 16, "steam/boiling_water");
            if (engine().ordinal() >= Engine.WATT.ordinal()) {
                Milestones.awardNear(server, worldPosition, 16, "steam/separate_condenser");
            }
        }
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(IronworksModule.CENTRIFUGAL_GOVERNOR.get()) && !governor && EngineGoverning.needsGovernor(engine());
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (held.is(IronworksModule.CENTRIFUGAL_GOVERNOR.get()) && fitGovernor()) {
            held.consume(1, player);
        }
        player.displayClientMessage(governing(), true);
    }

    /** 空手：脱扣的机器复位；潜行右键换一档汽门，装了调速器的只有开和关；否则看状态。 */
    @Override
    public void useEmpty(Player player) {
        if (trip.tripped()) {
            trip.reset();
            stopped = "no_steam";
            setChanged();
        } else if (player.isShiftKeyDown()) {
            setThrottle(!governed() ? EngineGoverning.nextThrottle(throttle) : throttle > 0 ? 0 : 1);
            player.displayClientMessage(governing(), true);
            return;
        }
        player.displayClientMessage(Component.translatable("message.trtr.steam_engine.status",
                Component.translatable("message.trtr.steam_engine." + stopped),
                Component.empty().append(governing()).append(" · ").append(status())
                        .append(kept() < LEAKS ? Component.translatable("message.trtr.steam_engine.leaks", Component.translatable(
                                "message.trtr.steam_engine.leaks." + (kept() < 0.2 ? "all" : kept() < 0.6 ? "much" : "some"))) : Component.empty())), true);
    }

    /** 调速那一段状态：调速器或手定汽门。 */
    public Component governing() {
        if (throttle <= 0) return Component.translatable("message.trtr.steam_engine.shut");
        if (!EngineGoverning.needsGovernor(engine())) {
            return Component.translatable("message.trtr.steam_engine.self_acting");
        }
        return governor ? Component.translatable("message.trtr.steam_engine.governed")
                : Component.translatable("message.trtr.steam_engine.hand_throttle",
                        String.format(java.util.Locale.ROOT, "%.0f", throttle * 100));
    }

    @Override
    public void dropContents() {
        if (governor) drop(new ItemStack(IronworksModule.CENTRIFUGAL_GOVERNOR.get()));
        governor = false;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("governor", governor);
        tag.putDouble("throttle", throttle);
        tag.putInt("racing", trip.racingSeconds());
        tag.putBoolean("tripped", trip.tripped());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        governor = tag.getBoolean("governor");
        throttle = tag.contains("throttle") ? Math.clamp(tag.getDouble("throttle"), 0, 1) : 1.0;
        trip.restore(tag.getInt("racing"), tag.getBoolean("tripped"));
    }
}
