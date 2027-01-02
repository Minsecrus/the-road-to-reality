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
public class SteamEngineBlockEntity extends MechanicalBlockEntity implements com.trtr.control.Throttled, com.trtr.heat.SteamPort, com.trtr.fluid.LiquidPort {
    /** 漏得比这多，活塞四周就看得见喷汽。 */
    private static final double LEAKS = 0.9;

    private boolean milestone;
    private String stopped = "no_boiler";
    /** 调速（docs/014 蒸汽）：装了离心调速器汽门跟着负荷走；没装就按手定的开度进汽。规则在 process.EngineGoverning。 */
    private boolean governor;
    private double throttle = 1.0;
    private final EngineGoverning.Trip trip = new EngineGoverning.Trip();
    /** 从汽管进来、还没用掉的汽，J，和它的压力；挨着锅炉的用不着。 */
    private double inlet, inletAtm;
    /** 做完功等着送进乏汽管的汽，J；上一秒送出去多少，那边几个大气压，这一秒一共进了多少汽。 */
    private double exhaust, extracted, exhaustAtm, steamed;
    /** 这一秒按几成劲算的，见 {@link #strength}。 */
    private double might = 1;
    /** 冷凝器里凝下来、等着送回锅炉的水，mB。 */
    private double hotwell;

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

    @Override
    protected com.trtr.upkeep.Fault ailment() {
        return com.trtr.upkeep.Serviced.worse(super.ailment(), com.trtr.heat.SteamMains.flooded(this));
    }

    // ---- 汽管（heat.SteamMains）：细管进生汽，粗管收乏汽

    /** 热井装得下这么多，mB；再多从溢流口淌走。 */
    private static final double HOTWELL_MB = 2000;

    private boolean piped() {
        return beside(true);
    }

    private boolean exhausts() {
        return exhaustTo() > 0 && beside(false);
    }

    private boolean beside(boolean live) {
        for (Direction side : Direction.values()) {
            BlockPos next = worldPosition.relative(side);
            if (level.isLoaded(next) && level.getBlockState(next).getBlock() instanceof com.trtr.heat.SteamPipeBlock pipe && pipe.live() == live) return true;
        }
        return false;
    }

    /** 乏汽能顶着多大的压力出去，atm；大气式的汽进来时就只有一个大气压，没有余力，是 0。 */
    private double exhaustTo() {
        double most = Math.min(com.trtr.heat.SteamMains.SPENT_ATM, 1 + 0.8 * engine().gaugeAtm());
        return most > 1.05 ? most : 0;
    }

    private double supplyAtm() {
        BoilerBlockEntity boiler = boiler();
        return boiler != null ? 1 + boiler.boiler().gaugeAtm() : inletAtm;
    }

    /**
     * 这会儿的汽使得出额定的几成劲。汽压低了没劲；汽抽去供热的那一份，只膨胀到乏汽管的压力就走了，少做冷凝器那一截的功，
     * 没抽走的照样做足。抽得越多、乏汽管压力越高，轴上越没劲：发电还是供热，就在这里换。
     */
    public double strength() {
        Engine engine = engine();
        double atm = supplyAtm(), full = engine.worth(atm, condenserK());
        if (extracted <= 0 || steamed <= 0) return engine.admits(atm) * full;
        double share = Math.min(1, extracted / steamed);
        return engine.admits(atm) * (full * (1 - share) + share * engine.worth(atm, Math.max(condenserK(), com.trtr.process.Steam.saturationK(exhaustAtm))));
    }

    /** 上一秒送进乏汽管供热的汽，W。 */
    public double heating() {
        return extracted;
    }

    @Override
    public boolean joins(boolean live, Direction side) {
        return live || exhaustTo() > 0;
    }

    @Override
    public Demand demands(boolean live) {
        return !live || boiler() != null ? null : new Demand(1 + engine().gaugeAtm() * SteamRules.MIN_STEAM_FRACTION, Math.max(0, 2 * engine().steamWatts() - inlet), 0, 0);
    }

    @Override
    public void delivered(boolean live, double joules, double atm) {
        inlet += joules;
        inletAtm = atm;
    }

    @Override
    public Supply supplies(boolean live) {
        return live ? null : new Supply(exhaustTo(), exhaust);
    }

    @Override
    public void supplied(boolean live, double joules, double atm) {
        exhaust = Math.max(0, exhaust - joules);
        extracted = joules;
        exhaustAtm = atm;
    }

    /** 没人要的乏汽：有冷凝器的让冷却水带走，没有的排进空气。 */
    private void vent(ServerLevel server) {
        if (exhaust > 0) {
            double used = com.trtr.heat.WasteHeat.shed(server, worldPosition, exhaust, condenserK());
            if (engine().condensateReturn() > 0) condense(server, used >= 0.98 * exhaust);
        }
        exhaust = 0;
    }

    /** 冷凝器里的汽多热，K。乏汽凝得掉它就往下凉，凝不掉汽就积起来，又热回去；凉到哪里停，看接热的那一头多凉。 */
    private double condenser = SteamRules.CONDENSATE_K;

    /** 冷凝器再好，里外也要差这么多度，热才过得去。 */
    private static final double APPROACH_K = 8;

    private double condenserK() {
        return engine().condensateReturn() > 0 ? condenser : engine().exhaustK();
    }

    private void condense(ServerLevel server, boolean swallowed) {
        if (!swallowed) {
            BlockPos water = com.trtr.water.Waters.beside(server, worldPosition);
            swallowed = water != null && com.trtr.water.Waters.temperatureK(server, water) + APPROACH_K < condenser;
        }
        // With nothing to carry it off the engine is no worse than it was built: a fan of its own, and sixty degrees.
        condenser = Math.clamp(condenser + (swallowed ? -0.5 : 1), SteamRules.COLDEST_CONDENSER_K, SteamRules.CONDENSATE_K);
    }

    /** 测点：冷凝器的真空，用排汽的温度说。 */
    public double exhaustK() {
        return condenserK();
    }

    /** 离锅炉远的机器，冷凝器里的水从水管送回去。 */
    private void returnWater() {
        if (hotwell > 1) com.trtr.fluid.FluidTransport.push(this);
    }

    @Override
    public double freeMb() {
        return 0;
    }

    @Override
    public double fill(com.trtr.chem.Solution incoming) {
        return 0;
    }

    @Override
    public double outflowMb() {
        return hotwell;
    }

    /** 冷凝器带着自己的凝水泵，送得到和机器同高的水箱。 */
    @Override
    public boolean feedsLevel() {
        return true;
    }

    @Override
    public com.trtr.chem.Solution peek(double milliBuckets) {
        return com.trtr.chem.Solution.water(Math.min(milliBuckets, hotwell)).atTemperature(SteamRules.CONDENSATE_K);
    }

    @Override
    public com.trtr.chem.Solution drain(double milliBuckets) {
        com.trtr.chem.Solution out = peek(milliBuckets);
        hotwell -= out.waterMb();
        return out;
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
        if (boiler == null && !piped()) {
            stopped = "no_boiler";
        } else if (boiler == null && (inletAtm < 1 + engine.gaugeAtm() * SteamRules.MIN_STEAM_FRACTION || inlet < engine.steamWatts() * SteamRules.MIN_STEAM_FRACTION)) {
            stopped = "no_steam";
        } else if (boiler != null && !SteamRules.boilerServes(boiler.boiler().tier(), engine)) {
            stopped = "weak_boiler";
        } else if (boiler != null && !boiler.boiler().canDrive(engine)) {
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
        might = strength();
        double torque = engine.watts() * kept() * might / ratedSpeed(), rated = ratedSpeed();
        boolean governed = governed() && throttle > 0; // shut at the stop valve, the governor has nothing to govern
        return speed -> torque * EngineGoverning.torque(governed, throttle, speed / rated, EngineGoverning.STEAM_STALL);
    }

    @Override
    protected void work(double ratio) {
        if (level instanceof ServerLevel server) {
            com.trtr.heat.SteamMains.second(server, this);
            vent(server); // what nobody on the low-pressure main wanted of the last second
            returnWater();
        }
        BoilerBlockEntity boiler = boiler();
        if (!stopped.equals("running") || boiler == null && !piped()) {
            steamed = extracted = 0;
            return;
        }
        double torque = lastResult().torque() * ratedSpeed() / (engine().watts() * kept() * Math.max(1e-6, might)); // what leaks past the piston is boiled all the same
        double admitted = EngineGoverning.steamFraction(governed() && throttle > 0, throttle, ratio(), torque) * engine().admits(supplyAtm());
        double steam;
        if (boiler != null) {
            steam = boiler.boiler().draw(engine(), admitted, extracted) * engine().steamWatts() * Math.min(1, admitted);
        } else {
            steam = Math.min(inlet, engine().steamWatts() * Math.min(1, admitted));
            inlet -= steam;
            hotwell = Math.min(HOTWELL_MB, hotwell + Math.max(0, steam - extracted) / com.trtr.process.Solutions.VAPORISATION_J_PER_MB * engine().condensateReturn());
        }
        if (kept() < LEAKS && ratio() > 0 && level instanceof ServerLevel server) {
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5,
                    (int) Math.ceil(8 * (1 - kept())), 0.25, 0.1, 0.25, 0.03);
            level.playSound(null, worldPosition, net.minecraft.sounds.SoundEvents.FIRE_EXTINGUISH, net.minecraft.sounds.SoundSource.BLOCKS, (float) (0.5 * (1 - kept())), 1.6F);
        }
        if (boiler != null) boiler.setChanged();
        setChanged();
        if (ratio() > 0) strainCylinder(engine().gaugeAtm());
        // All the heat that did not become work leaves with the exhaust, or with the jet water of the condenser.
        steamed = steam;
        exhaust = Math.max(0, steam - output());
        if (!exhausts() && level instanceof ServerLevel server) {
            extracted = 0;
            vent(server);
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
                        .append(engine().condensateReturn() > 0 && condenser < SteamRules.CONDENSATE_K - 5 ? Component.translatable("message.trtr.steam_engine.vacuum",
                                Math.round(100 * (engine().worth(1 + engine().gaugeAtm(), condenser) - 1))) : Component.empty())
                        .append(extracted > 1 ? Component.translatable("message.trtr.steam_engine.heating", Math.round(extracted / 1000)) : Component.empty())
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
        tag.putDouble("inlet", inlet);
        tag.putDouble("inlet_atm", inletAtm);
        tag.putDouble("exhaust", exhaust);
        tag.putDouble("hotwell", hotwell);
        tag.putDouble("condenser", condenser);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        governor = tag.getBoolean("governor");
        throttle = tag.contains("throttle") ? Math.clamp(tag.getDouble("throttle"), 0, 1) : 1.0;
        trip.restore(tag.getInt("racing"), tag.getBoolean("tripped"));
        inlet = tag.getDouble("inlet");
        inletAtm = tag.getDouble("inlet_atm");
        exhaust = tag.getDouble("exhaust");
        hotwell = tag.getDouble("hotwell");
        if (tag.contains("condenser")) condenser = tag.getDouble("condenser");
    }
}
