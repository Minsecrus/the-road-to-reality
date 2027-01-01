package com.trtr.ironworks;

import com.trtr.civ.Civilization;
import com.trtr.civ.Milestone;
import com.trtr.knowledge.Milestones;
import com.trtr.electric.DynamoBlockEntity;
import com.trtr.network.PowerSettlement;
import com.trtr.power.FlywheelBlockEntity;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.EngineGoverning;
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
 * 蒸汽机（docs/014 蒸汽、018 动力源）：机械网络的动力源。挨着一口够档次、有汽的锅炉就出额定功率，
 * 每秒按实际负荷从锅炉取 功率 ÷ 效率 的汽。瓦特机及以上要网络里有飞轮；汽轮机只带发电机。
 */
public class SteamEngineBlockEntity extends MechanicalBlockEntity implements com.trtr.power.Paced, com.trtr.measure.Turning {
    private double output;
    /** 上一秒真正送到轴上的，W。 */
    private double delivered;
    private boolean milestone;
    private String stopped = "no_boiler";
    /** 调速（docs/014 蒸汽）：装了离心调速器汽门跟着负荷走；没装就按手定的开度进汽。规则在 process.EngineGoverning。 */
    private boolean governor;
    private double throttle = 1.0;
    private final EngineGoverning.Speed speed = new EngineGoverning.Speed();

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
        throttle = Math.max(0.25, Math.min(1, value));
        setChanged();
    }

    /** 装上调速器。 */
    public boolean fitGovernor() {
        if (governor || !EngineGoverning.needsGovernor(engine())) return false;
        governor = true;
        setChanged();
        return true;
    }

    /** 上次结算时的输出功率，W。 */
    public double output() {
        return output;
    }

    /** 测点：轴上真正带走的功率，不是铭牌上的。 */
    @Override
    public double measuredShaftWatts() {
        return delivered;
    }

    @Override
    public double pace() {
        return output <= 0 ? 0 : governed() ? 1 : speed.speed();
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
        return output > 0 && networkHas(DynamoBlockEntity.class, "trtr:generator");
    }

    @Override
    public boolean connects(Direction side, MechanicalBlockEntity other) {
        return super.connects(side, other) && !other.isReciprocating();
    }

    @Override
    public double supplyWatts() {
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
        } else if (speed.tripped()) {
            stopped = "tripped";
        } else {
            stopped = "running";
        }
        output = stopped.equals("running") ? engine.watts() * EngineGoverning.powerFraction(governed(), throttle) : 0;
        return output;
    }

    @Override
    protected void work(double ratio) {
        delivered = 0;
        if (output <= 0) {
            speed.stop();
            return;
        }
        BoilerBlockEntity boiler = boiler();
        if (boiler == null) return;
        PowerSettlement.Result result = lastResult();
        double load = result.supply() <= 0 ? 0
                : Math.min(1, (result.grossDemand() * result.ratio() + Math.max(0, result.bufferWatts())) / result.supply());
        delivered = output * load;
        // this engine's share of the load, as a fraction of its rated power; the hand throttle admits steam regardless of it
        double share = EngineGoverning.powerFraction(governed(), throttle);
        double admitted = EngineGoverning.steamFraction(governed(), throttle, load * share);
        double steam = boiler.boiler().draw(engine(), admitted) * engine().steamWatts() * admitted;
        boiler.setChanged();
        // All the heat that did not become work leaves with the exhaust, or with the jet water of the condenser.
        double spent = steam - output * load;
        if (spent > 0 && level instanceof ServerLevel server) {
            com.trtr.heat.WasteHeat.shed(server, worldPosition, spent, engine().condensateReturn() > 0 ? SteamRules.CONDENSATE_K : com.trtr.process.Solutions.BOILING_K);
        }
        double asked = result.supply() <= 0 ? 0 : (result.grossDemand() + Math.max(0, result.bufferWatts())) / result.supply();
        if (speed.step(governed(), throttle, asked * share)) {
            setChanged();
        }
        if (load > 0 && result.ratedDemand() > 0 && ratio > 0 && !milestone && level instanceof ServerLevel server) {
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

    /** 空手：脱扣的机器复位；没装调速器的潜行右键换一档汽门；否则看状态。 */
    @Override
    public void useEmpty(Player player) {
        if (speed.tripped()) {
            speed.reset();
            stopped = "no_steam";
            setChanged();
        } else if (player.isShiftKeyDown() && !governed()) {
            setThrottle(EngineGoverning.nextThrottle(throttle));
            player.displayClientMessage(governing(), true);
            return;
        }
        player.displayClientMessage(Component.translatable("message.trtr.steam_engine.status",
                Component.translatable("message.trtr.steam_engine." + stopped), watts(output),
                Component.empty().append(governing()).append(" · ").append(status())), true);
    }

    /** 调速那一段状态：调速器或手定汽门，转速。 */
    public Component governing() {
        String percent = String.format(java.util.Locale.ROOT, "%.0f", speed.speed() * 100);
        if (!EngineGoverning.needsGovernor(engine())) {
            return Component.translatable("message.trtr.steam_engine.self_acting");
        }
        return governor ? Component.translatable("message.trtr.steam_engine.governed", percent)
                : Component.translatable("message.trtr.steam_engine.hand_throttle",
                        String.format(java.util.Locale.ROOT, "%.0f", throttle * 100), percent);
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
        tag.putDouble("speed", speed.speed());
        tag.putInt("racing", speed.racingSeconds());
        tag.putBoolean("tripped", speed.tripped());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        governor = tag.getBoolean("governor");
        throttle = tag.contains("throttle") ? Math.max(0.25, Math.min(1, tag.getDouble("throttle"))) : 1.0;
        speed.restore(tag.getDouble("speed"), tag.getInt("racing"), tag.getBoolean("tripped"));
    }
}
