package com.trtr.cold;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.GasReceiver;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.Refrigeration;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 氨压缩机组（docs/051）：回路里唯一出力的那一台，接机械网络的轴——电动机带轴，所以接电也一样。
 *
 * <p>每秒做三件事：顺着制冷管把回路走一遍（{@link Circuit}）；按冷凝温度和膨胀阀的挡位算出这一秒的制冷系数；
 * 把轴上得到的功乘上它，分给各台蒸发器。回路缺一样、或者次序不对就不吃功率，右键说哪里不通。
 *
 * <p>装冷媒：接一根气管把氨（或二氧化硫、二氧化碳）送进来，回路闭合时才收。
 * 回路装着冷媒却被拆开，整装冷媒从机组喷出来——氨和二氧化硫在模组里都是有毒气体，照 {@link Atmosphere} 结算。
 */
public class CompressionSetBlockEntity extends MechanicalBlockEntity implements GasReceiver, com.trtr.measure.Heated {
    /** 冷凝器通不通风十秒看一次就够了。 */
    private static final int SEAL_CHECK_TICKS = 200;

    private Refrigeration.Refrigerant refrigerant;
    private double charge;
    private boolean closed;
    private double lastDemand;
    private double lastDuty;
    private double movedJoules;
    private Circuit.Trace trace = new Circuit.Trace(Circuit.Fault.NO_CONDENSER, null, null, List.of());
    private double condenserMildK = Refrigeration.AIR_COOLED_K;
    private double condenserK = Refrigeration.AIR_COOLED_K;
    private long condenserChecked = Long.MIN_VALUE;

    public CompressionSetBlockEntity(BlockPos pos, BlockState state) {
        super(ColdModule.COMPRESSOR_ENTITY.get(), pos, state);
    }

    public Refrigeration.Refrigerant refrigerant() {
        return refrigerant;
    }

    public double charge() {
        return charge;
    }

    /** 累计搬走的热，J。 */
    public double movedJoules() {
        return movedJoules;
    }

    public Circuit.Trace trace() {
        return trace;
    }

    public double condenserK() {
        return condenserK;
    }

    /** 测点：排气那一头（FACING）烫手，吸气那一头结霜。停着时两头都是气温。 */
    @Override
    public double measuredK() {
        return running() ? condenserK : Atmosphere.ambientK(level, worldPosition);
    }

    @Override
    public double measuredK(Direction side) {
        boolean suction = side != null && side == getBlockState().getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING).getOpposite();
        return suction && running() ? evaporatingK() : measuredK();
    }

    /** 这一秒在往回路里出力。 */
    public boolean running() {
        return lastDuty > 0;
    }

    // —— 装冷媒 ——

    @Override
    public Mixture receiveGas(Mixture gas) {
        double total = gas.totalMoles();
        if (level == null || total <= 1e-9 || charge >= Refrigeration.CHARGE_MOL - 1e-9) {
            return gas;
        }
        Refrigeration.Refrigerant kind = null;
        for (Substance substance : gas.components()) {
            Refrigeration.Refrigerant match = Refrigeration.Refrigerant.byId(substance.id());
            if (match != null && gas.amountOf(substance) >= total * Refrigeration.CHARGE_PURITY) kind = match;
        }
        if (kind == null || (refrigerant != null && refrigerant != kind) || !Circuit.trace(level, worldPosition).ok()) {
            return gas;
        }
        Substance substance = TRTRSubstances.byId(kind.substanceId());
        double taken = Math.min(gas.amountOf(substance), Refrigeration.CHARGE_MOL - charge);
        if (taken <= 1e-9) {
            return gas;
        }
        refrigerant = kind;
        charge += taken;
        closed = true;
        setChanged();
        return gas.plus(substance, -taken);
    }

    /**
     * 冷凝温度随当地的水温、冷却塔湿球温度或气温走（{@link Refrigeration#condensingK}）：贴着水或湿冷却塔最低；
     * 露天靠空气，封在不通风的屋里热排不出去，更高。
     */
    private double condenserTemperature(BlockPos condenser) {
        if (!(level instanceof ServerLevel server)) {
            return Refrigeration.AIR_COOLED_K;
        }
        boolean towerGone = condenserTower != null && (condenserTower.isRemoved() || !condenserTower.wet());
        // 比较写成"到时间了没有"，不写成减法：没查过时的哨兵值一减就溢出，那样它永远不会再查。
        if (towerGone || level.getGameTime() >= condenserChecked + SEAL_CHECK_TICKS) {
            condenserChecked = level.getGameTime();
            condenserMildK = surroundings(server, condenser);
        }
        double coolantK = condenserMildK == Refrigeration.WATER_COOLED_K
                ? condenserTower != null ? condenserTower.sinkK()
                        : condenserWater != null ? com.trtr.water.Waters.temperatureK(server, condenserWater) : Atmosphere.naturalK(level, condenser)
                : Atmosphere.naturalK(level, condenser);
        condenserK = Refrigeration.condensingK(condenserMildK, coolantK);
        return condenserK;
    }

    /** 冷凝器挨着的水或冷却塔：搬出来的热进到那里。 */
    private BlockPos condenserWater;
    private com.trtr.heat.CoolingTower condenserTower;

    /** 冷凝器靠什么散热：湿冷却塔、水、流动的空气、还是闷在屋里。 */
    private double surroundings(ServerLevel server, BlockPos condenser) {
        BlockPos vent = null;
        condenserTower = com.trtr.heat.CoolingTower.beside(level, condenser);
        if (condenserTower != null) {
            condenserWater = null;
            return Refrigeration.WATER_COOLED_K;
        }
        condenserWater = com.trtr.water.Waters.beside(level, condenser);
        if (condenserWater != null) {
            return Refrigeration.WATER_COOLED_K;
        }
        for (Direction side : Direction.values()) {
            BlockPos next = condenser.relative(side);
            if (!level.isLoaded(next)) {
                continue;
            }
            if (vent == null && Atmosphere.passable(server, next)) vent = next;
        }
        return vent == null || Atmosphere.isEnclosed(server, vent) ? Refrigeration.SEALED_K : Refrigeration.AIR_COOLED_K;
    }

    private List<EvaporatorBlockEntity> coils() {
        List<EvaporatorBlockEntity> found = new ArrayList<>();
        for (BlockPos pos : trace.evaporators()) {
            if (level != null && level.getBlockEntity(pos) instanceof EvaporatorBlockEntity coil) found.add(coil);
        }
        return found;
    }

    private double evaporatingK() {
        return level == null || trace.valve() == null ? Heat.AMBIENT_K
                : ExpansionValveBlock.setting(level.getBlockState(trace.valve())).evaporatingK();
    }

    @Override
    public double demandWatts() {
        if (level == null) {
            return 0;
        }
        trace = Circuit.trace(level, worldPosition);
        if (!trace.ok() || refrigerant == null || charge <= 1e-9) {
            lastDemand = 0;
            return 0;
        }
        double cold = evaporatingK();
        double hot = condenserTemperature(trace.condenser());
        double wanted = 0;
        for (EvaporatorBlockEntity coil : coils()) {
            wanted += coil.wantedWatts(cold);
        }
        lastDemand = wanted <= 0 ? 0
                : Math.min(Refrigeration.COMPRESSOR_WATTS, Refrigeration.workWatts(refrigerant, wanted, cold, hot));
        return lastDemand;
    }

    @Override
    protected boolean showsRunning(double ratio) {
        return ratio > 0 && lastDemand > 0;
    }

    /** 冷媒压到八九个大气压，满负荷每秒半摩尔上下。 */
    private static final com.trtr.process.Packing.Duty PISTON = new com.trtr.process.Packing.Duty(com.trtr.process.Packing.airFlux(8, 360), 0.5, 360, 0, com.trtr.process.Packing.RINGS);

    /** 压缩机一会儿压、一会儿吸，都自带一只飞轮，不然一转里忽快忽慢；大小照蒸汽机的比例。 */
    @Override
    public double inertia() {
        return com.trtr.process.Shafting.rotor(Refrigeration.COMPRESSOR_WATTS, ratedSpeed(), 0.5);
    }

    @Override
    protected com.trtr.process.Packing.Duty piston() {
        return PISTON;
    }

    @Override
    public double[] pulses() {
        return com.trtr.process.Torsion.DOUBLE_ACTING;
    }

    /** 活塞和缸、叶轮和壳之间的缝跟着轴瓦一起松。 */
    @Override
    protected boolean leaks() {
        return true;
    }

    @Override
    protected void work(double ratio) {
        if (level == null) {
            return;
        }
        if (!trace.ok()) {
            if (closed && charge > 1e-9) {
                blowOut();
            }
            lastDuty = 0;
            return;
        }
        closed = true;
        if (ratio <= 0 || lastDemand <= 0) {
            lastDuty = 0;
            return;
        }
        double cold = evaporatingK();
        double hot = condenserTemperature(trace.condenser());
        double joules = Refrigeration.dutyJoules(refrigerant, lastDemand * ratio, cold, hot, charge);
        List<EvaporatorBlockEntity> coils = coils();
        double wanted = 0;
        for (EvaporatorBlockEntity coil : coils) {
            wanted += coil.wantedWatts(cold);
        }
        lastDuty = Math.min(joules, wanted);
        if (wanted <= 0 || lastDuty <= 0) {
            lastDuty = 0;
            return;
        }
        for (EvaporatorBlockEntity coil : coils) {
            coil.accept(cold, lastDuty * coil.wantedWatts(cold) / wanted);
        }
        movedJoules += lastDuty;
        // What it took out of the cold side and what the shaft put in both leave by the condenser.
        if (level instanceof ServerLevel server) com.trtr.heat.WasteHeat.shed(server, trace.condenser(), lastDuty + lastDemand * ratio, hot);
        // 进度树（页七"搬运热"）：一条真的闭合回路，真的在搬热。
        com.trtr.integration.ProgressLinks.near(level, worldPosition, "electric/cold_cycle");
        setChanged();
    }

    /**
     * 潜行空手右键：抽空。冷媒沿气路送回去——气管那头有储气柜就收得回来，末端敞着就散到空气里，
     * 这正是"拆机器之前先把冷媒收回罐里"这件事。
     */
    @Override
    public void useEmpty(Player player) {
        if (!player.isShiftKeyDown() || refrigerant == null || charge <= 1e-9 || !(level instanceof ServerLevel server)) {
            super.useEmpty(player);
            return;
        }
        Substance substance = TRTRSubstances.byId(refrigerant.substanceId());
        Mixture left = Atmosphere.offer(server, worldPosition, Mixture.of(Heat.AMBIENT_K, substance, charge));
        double lost = left.totalMoles();
        if (lost > 1e-9) {
            Atmosphere.release(server, worldPosition, left);
        }
        player.displayClientMessage(Component.translatable("message.trtr.cold_pumped_down",
                Component.translatable("message.trtr.refrigerant." + refrigerant.key()),
                String.format(Locale.ROOT, "%.1f", charge - lost), String.format(Locale.ROOT, "%.1f", lost)), true);
        charge = 0;
        refrigerant = null;
        closed = false;
        setChanged();
    }

    /** 回路破了：整装冷媒喷出来。 */
    private void blowOut() {
        Substance substance = refrigerant == null ? null : TRTRSubstances.byId(refrigerant.substanceId());
        if (level instanceof ServerLevel server && substance != null && charge > 1e-9) {
            Atmosphere.release(server, worldPosition, substance, charge);
            server.players().stream()
                    .filter(player -> player.blockPosition().closerThan(worldPosition, 16))
                    .forEach(player -> player.displayClientMessage(Component.translatable("message.trtr.cold_blow_out",
                            Component.translatable("message.trtr.refrigerant." + refrigerant.key())), true));
        }
        charge = 0;
        refrigerant = null;
        closed = false;
        setChanged();
    }

    @Override
    public void dropContents() {
        blowOut();
    }

    @Override
    public Component status() {
        Component charged = refrigerant == null
                ? Component.translatable("message.trtr.cold_uncharged")
                : Component.translatable("message.trtr.refrigerant." + refrigerant.key());
        if (!trace.ok()) {
            return Component.translatable("message.trtr.cold_circuit." + trace.fault().key()).append(" · ").append(charged);
        }
        double cold = evaporatingK();
        double cop = Refrigeration.cop(refrigerant, cold, condenserK);
        return Component.translatable("message.trtr.ammonia_compressor", charged,
                        String.format(Locale.ROOT, "%.1f", charge), com.trtr.knowledge.Senses.dial(this, com.trtr.measure.Quantity.TEMPERATURE, cold, 200), com.trtr.knowledge.Senses.dial(this, com.trtr.measure.Quantity.TEMPERATURE, condenserK, 200),
                        String.format(Locale.ROOT, "%.2f", cop), String.format(Locale.ROOT, "%.1f", lastDuty / 1000))
                .append(" · ").append(super.status());
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (refrigerant != null) tag.putString("refrigerant", refrigerant.name());
        tag.putDouble("charge", charge);
        tag.putBoolean("closed", closed);
        tag.putDouble("moved", movedJoules);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        refrigerant = tag.contains("refrigerant")
                ? java.util.Arrays.stream(Refrigeration.Refrigerant.values())
                        .filter(each -> each.name().equals(tag.getString("refrigerant"))).findFirst().orElse(null)
                : null;
        charge = tag.getDouble("charge");
        closed = tag.getBoolean("closed");
        movedJoules = tag.getDouble("moved");
    }
}
