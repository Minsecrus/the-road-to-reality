package com.trtr.petroleum;

import java.util.Locale;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidTransport;
import com.trtr.fluid.LiquidPort;
import com.trtr.heat.Fires;
import com.trtr.process.Distillation;
import com.trtr.process.FractionatingTower;
import com.trtr.process.Solutions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 分馏塔（docs/039）：底下一只烧火的再沸器，上面摞 1～8 节塔板。甑一次只出一种东西，还要人换接收罐；
 * 塔一次把进料切成几段，各从自己那节的侧口下来，塔顶走气，釜底剩渣。规则在 {@link FractionatingTower}，
 * 按沸点对任何混合物成立——煤焦油、石油都走这一座。再沸器和塔板共用这个方块实体，相由方块区分。
 */
public final class ColumnBlockEntity extends BlockEntity implements LiquidPort, PetroleumBlocks.Device, com.trtr.measure.Heated, com.trtr.heat.Away.Cools {
    public static final double REBOILER_CAPACITY_MB = 2000;
    public static final double TRAY_CAPACITY_MB = 1000;

    /** 再沸器的釜液。 */
    private Solution pot = Solution.EMPTY;
    /** 塔板上冷凝下来的馏分（水以 mol 计）。 */
    private Mixture holdup = Mixture.empty(Heat.AMBIENT_K);
    /** 上一秒再沸器底下的火有多热；没有火是 NaN。塔身各层的温度由它定。 */
    private double fireK = Double.NaN;

    public ColumnBlockEntity(BlockPos pos, BlockState state) {
        super(PetroleumModule.COLUMN_ENTITY.get(), pos, state);
    }

    public boolean isReboiler() {
        return getBlockState().is(PetroleumModule.COLUMN_REBOILER.get());
    }

    public Solution pot() {
        return pot;
    }

    public Mixture holdup() {
        return holdup;
    }

    /** 这节再沸器上面连着几节塔板。 */
    public int trays() {
        int count = 0;
        while (count < FractionatingTower.MAX_TRAYS
                && level.getBlockState(worldPosition.above(count + 1)).is(PetroleumModule.COLUMN_TRAY.get())) {
            count++;
        }
        return count;
    }

    private ColumnBlockEntity tray(int index) {
        return level.getBlockEntity(worldPosition.above(index + 1)) instanceof ColumnBlockEntity tray && !tray.isReboiler()
                ? tray : null;
    }

    @Override
    public void stepSecond() {
        if (!(level instanceof ServerLevel server)) return;
        if (!isReboiler()) {
            if (!holdup.isEmpty()) FluidTransport.push(this);
            return;
        }
        com.trtr.process.Flame flame = Fires.under(level, worldPosition);
        fireK = flame == null ? Double.NaN : flame.kelvin();
        if (flame == null) {
            pot = pot.atTemperature(Fires.warm(level, worldPosition, pot.temperatureK(), pot.solutes(), Fires.BODY_J_PER_K + Solutions.SPECIFIC_HEAT * pot.waterMb(), Double.POSITIVE_INFINITY));
            setChanged();
            if (outflowMb() > 1e-6) FluidTransport.push(this);
            return;
        }
        int trays = trays();
        if (trays == 0) {
            pot = pot.atTemperature(Fires.warm(level, worldPosition, pot.temperatureK(), pot.solutes(), Fires.BODY_J_PER_K + Solutions.SPECIFIC_HEAT * pot.waterMb(), Double.POSITIVE_INFINITY));
            setChanged();
            return;
        }
        double fire = flame.kelvin();
        double joules = flame.give(Math.max(0, FractionatingTower.REBOILER_W_PER_K * (fire - pot.temperatureK())));
        FractionatingTower.Split split = FractionatingTower.step(pot, fire, trays, joules, Fires.BODY_J_PER_K);
        pot = split.bottoms();
        for (int index = 0; index < trays; index++) {
            Mixture cut = split.trays().get(index);
            if (cut.isEmpty()) continue;
            ColumnBlockEntity tray = tray(index);
            if (tray != null && tray.holdupMb() < TRAY_CAPACITY_MB) {
                tray.holdup = tray.holdup.plusAll(cut);
                tray.setChanged();
                if (trays >= 4) com.trtr.integration.ProgressLinks.near(server, worldPosition, "oil/cuts_apart");
            } else {
                // 没有塔板实体（刚放上还没加载）或板上积满：蒸气回流到釜里
                for (var entry : cut.asMap().entrySet()) {
                    if (entry.getKey().equals(TRTRSubstances.WATER)) {
                        pot = pot.withWater(pot.waterMb() + entry.getValue() * Solution.WATER_MOLAR_MASS);
                    } else {
                        pot = pot.plusSolute(entry.getKey(), entry.getValue());
                    }
                }
            }
        }
        Mixture overhead = split.overhead();
        // 塔还冷时什么都凝在底板上；塔热起来，板上比自己板温更轻的馏分重新汽化、爬到该去的那块板
        // ——这就是塔内回流干的事，不另算每一板的气液平衡。
        double bottom = fire; // 与 FractionatingTower 同一稳态剖面
        for (int index = 0; index < trays; index++) {
            ColumnBlockEntity tray = tray(index);
            if (tray == null) continue;
            double here = FractionatingTower.trayK(bottom, trays, index + 1);
            Mixture risen = tray.holdup.filter(substance ->
                    !Double.isNaN(substance.boilK()) && substance.boilK() < here);
            if (risen.isEmpty()) continue;
            for (var entry : risen.asMap().entrySet()) {
                int target = FractionatingTower.trayFor(entry.getKey().boilK(), bottom, trays);
                if (target < 0) {
                    tray.holdup = tray.holdup.plus(entry.getKey(), -entry.getValue());
                    overhead = overhead.plus(entry.getKey(), entry.getValue());
                } else if (target > index && tray(target) != null) {
                    tray.holdup = tray.holdup.plus(entry.getKey(), -entry.getValue());
                    ColumnBlockEntity above = tray(target);
                    above.holdup = above.holdup.plus(entry.getKey(), entry.getValue());
                    above.setChanged();
                }
            }
            tray.setChanged();
        }
        if (!overhead.isEmpty()) {
            Atmosphere.release(server, worldPosition.above(trays), overhead); // 塔顶那节是放气的设备
        }
        if (outflowMb() > 1e-6) FluidTransport.push(this);
        setChanged();
    }

    private double holdupMb() {
        return Distillation.condense(holdup, holdup.temperatureK()).volumeMb();
    }

    // ---- LiquidPort：再沸器进料、放渣；塔板放馏分

    @Override
    public double freeMb() {
        return isReboiler() ? Math.max(0, REBOILER_CAPACITY_MB - pot.volumeMb()) : 0;
    }

    @Override
    public double fill(Solution incoming) {
        if (!isReboiler() || incoming.isEmpty()) return 0;
        double taken = Math.min(incoming.volumeMb(), freeMb());
        if (taken <= 0) return 0;
        pot = pot.plus(incoming.portion(taken));
        setChanged();
        return taken;
    }

    @Override
    public double outflowMb() {
        if (!isReboiler()) {
            return holdupMb();
        }
        // 釜底只放这个火温烧不动的渣：挥发的还没蒸完，放了就是把进料偷走
        double fire = Fires.underK(level, worldPosition);
        if (Double.isNaN(fire)) return pot.volumeMb();
        Mixture residue = pot.solutes().filter(substance -> {
            double boil = Distillation.boilingPoint(substance);
            return Double.isNaN(boil) || boil > fire;
        });
        return Solution.of(0, residue, pot.temperatureK()).volumeMb();
    }

    @Override
    public Solution peek(double milliBuckets) {
        if (!isReboiler()) {
            Solution cut = Distillation.condense(holdup, Heat.AMBIENT_K);
            double volume = cut.volumeMb();
            if (volume <= 1e-9) return Solution.EMPTY;
            return cut.portion(Math.min(milliBuckets, volume));
        }
        double fire = Fires.underK(level, worldPosition);
        if (Double.isNaN(fire)) {
            return pot.portion(Math.min(milliBuckets, pot.volumeMb()));
        }
        Mixture residue = pot.solutes().filter(substance -> {
            double boil = Distillation.boilingPoint(substance);
            return Double.isNaN(boil) || boil > fire;
        });
        Solution bottoms = Solution.of(0, residue, pot.temperatureK());
        double volume = bottoms.volumeMb();
        if (volume <= 1e-9) return Solution.EMPTY;
        return bottoms.scaled(Math.min(1, milliBuckets / volume));
    }

    @Override
    public Solution drain(double milliBuckets) {
        Solution out = peek(milliBuckets);
        if (!isReboiler()) {
            for (var entry : out.solutes().asMap().entrySet()) {
                holdup = holdup.plus(entry.getKey(), -entry.getValue());
            }
            double water = out.waterMb() / Solution.WATER_MOLAR_MASS;
            if (water > 0) holdup = holdup.plus(TRTRSubstances.WATER, -water);
        } else {
            pot = pot.withWater(Math.max(0, pot.waterMb() - out.waterMb()));
            for (var entry : out.solutes().asMap().entrySet()) {
                pot = pot.plusSolute(entry.getKey(), -entry.getValue());
            }
        }
        setChanged();
        return out;
    }

    @Override
    public void useEmpty(Player player) {
        if (isReboiler()) {
            player.displayClientMessage(Component.translatable("message.trtr.column_reboiler",
                    String.format(Locale.ROOT, "%.0f", pot.volumeMb()),
                    com.trtr.knowledge.Senses.heat(this, pot.temperatureK()), trays()), true);
        } else {
            player.displayClientMessage(Component.translatable("message.trtr.column_tray",
                    String.format(Locale.ROOT, "%.0f", holdupMb()), describeCut()), true);
        }
    }

    private Component describeCut() {
        if (holdup.isEmpty()) return Component.translatable("message.trtr.column_tray_empty");
        var most = holdup.asMap().entrySet().stream().max(java.util.Map.Entry.comparingByValue()).orElseThrow().getKey();
        return Component.translatable("substance.trtr." + most.id());
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("water", pot.waterMb());
        tag.put("solutes", MixtureNbt.write(pot.solutes()));
        tag.put("suspended", MixtureNbt.write(pot.suspended()));
        tag.putDouble("temperature", pot.temperatureK());
        tag.put("holdup", MixtureNbt.write(holdup));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        pot = Solution.of(tag.getDouble("water"), MixtureNbt.read(tag.getCompound("solutes")),
                MixtureNbt.read(tag.getCompound("suspended")),
                tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K);
        holdup = MixtureNbt.read(tag.getCompound("holdup"));
    }

    /** 测点：再沸器量釜液，塔板量这一层的温度：越往上越凉，哪种馏分落在哪一层看它。 */
    @Override
    public double measuredK() {
        if (isReboiler()) return pot.isEmpty() ? Double.NaN : pot.temperatureK();
        if (level == null) return Double.NaN;
        BlockPos below = worldPosition;
        for (int index = 1; index <= FractionatingTower.MAX_TRAYS; index++) {
            below = below.below();
            if (!(level.getBlockEntity(below) instanceof ColumnBlockEntity column)) return Double.NaN;
            if (!column.isReboiler()) continue;
            return Double.isNaN(column.fireK) ? Atmosphere.ambientK(level, worldPosition) : FractionatingTower.trayK(column.fireK, column.trays(), index);
        }
        return Double.NaN;
    }

    // ---- 走远以后（heat.Away）

    @Override
    public double heldK() {
        return pot.temperatureK();
    }

    @Override
    public void holdK(double kelvin) {
        pot = pot.atTemperature(kelvin);
    }
}
