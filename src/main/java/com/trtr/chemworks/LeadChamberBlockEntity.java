package com.trtr.chemworks;

import com.trtr.chem.ChemWorksSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.civ.Civilization;
import com.trtr.civ.Milestone;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.Atmosphere;
import com.trtr.lime.FurnaceStation;
import com.trtr.process.AcidRules;
import com.trtr.process.NitreRules;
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
 * 铅室（docs/014 M4b 铅室法）：收下炉气里的 SO2，靠硝石供的氮氧化物在水雾里氧化成室酸（至多 65%）。
 * 旁边砌了格洛弗塔和盖吕萨克塔才回收 NOx：硝耗从 0.1 降到 0.01 mol/mol，棕烟也几乎没有了。
 * 第一桶室酸把文明等级抬到 {@link Milestone#SULFURIC_ACID}。
 */
public class LeadChamberBlockEntity extends BlockEntity
        implements FurnaceStation, DeviceBlock.Steppable, com.trtr.fluid.GasReceiver,
        com.trtr.fluid.LiquidPort, com.trtr.fluid.ItemPort.Device {
    public static final double CAPACITY_MB = 4000;
    public static final double SO2_CAP_MOL = 80;
    /** 室酸到这个浓度（质量分数）才沿管道放出去；进水把它冲稀了就先留着接着做。 */
    public static final double DISCHARGE_FRACTION = 0.6;
    /** 漏斗往里添硝石，存到这么多 mol 为止。 */
    public static final double NITRE_HOPPER_MOL = 4;

    private Solution acid = Solution.EMPTY;
    private double so2;
    private double nitre;

    public LeadChamberBlockEntity(BlockPos pos, BlockState state) {
        super(ChemWorksModule.LEAD_CHAMBER_ENTITY.get(), pos, state);
    }

    public Solution acid() {
        return acid;
    }

    public double so2() {
        return so2;
    }

    public double nitre() {
        return nitre;
    }

    /** 带着两座回收塔累计产酸的秒数（进度树"闭环"）；缺塔产酸时清零。 */
    private int recoveredSeconds;

    public int recoveredSeconds() {
        return recoveredSeconds;
    }

    @Override
    public Mixture receiveGas(Mixture gas) {
        double taken = Math.min(gas.amountOf(TRTRSubstances.SULFUR_DIOXIDE), Math.max(0, SO2_CAP_MOL - so2));
        if (taken <= 0) {
            return gas;
        }
        so2 += taken;
        setChanged();
        return gas.plus(TRTRSubstances.SULFUR_DIOXIDE, -taken);
    }

    private boolean towerBeside(net.minecraft.world.level.block.Block tower) {
        if (level == null) {
            return false;
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (level.getBlockState(worldPosition.relative(direction)).is(tower)) {
                return true;
            }
        }
        return false;
    }

    public boolean hasGlover() {
        return towerBeside(ChemWorksModule.GLOVER_TOWER.get());
    }

    public boolean hasGayLussac() {
        return towerBeside(ChemWorksModule.GAY_LUSSAC_TOWER.get());
    }

    // —— 液口（docs/027 LiquidPort）：进水（或稀酸），放出够浓的室酸 ——

    @Override
    public double freeMb() {
        return Math.max(0, CAPACITY_MB - acid.volumeMb());
    }

    @Override
    public double fill(Solution incoming) {
        double free = freeMb();
        if (incoming.isEmpty() || free <= 1e-6) {
            return 0;
        }
        double volume = incoming.volumeMb();
        acid = acid.plus(volume <= free ? incoming : incoming.portion(free));
        setChanged();
        return Math.min(volume, free);
    }

    @Override
    public double outflowMb() {
        return acid.massFraction(FluidSubstances.SULFURIC_ACID) >= DISCHARGE_FRACTION - 1e-9 ? acid.volumeMb() : 0;
    }

    @Override
    public Solution peek(double milliBuckets) {
        return acid.portion(milliBuckets);
    }

    @Override
    public Solution drain(double milliBuckets) {
        Solution taken = acid.portion(milliBuckets);
        double volume = acid.volumeMb();
        acid = volume <= 1e-6 || taken.volumeMb() >= volume - 1e-6
                ? Solution.EMPTY.atTemperature(acid.temperatureK()) : acid.scaled(1 - taken.volumeMb() / volume);
        setChanged();
        return taken;
    }

    /** 漏斗口：只收硝石。 */
    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        if (!one.is(ChemWorksModule.SALTPETER.get()) || nitre + NitreRules.SALTPETER_MOL > NITRE_HOPPER_MOL + 1e-9) {
            return false;
        }
        if (!simulate) {
            nitre += NitreRules.SALTPETER_MOL;
            setChanged();
        }
        return true;
    }

    @Override
    public void stepSecond() {
        com.trtr.fluid.FluidTransport.push(this);
        if (so2 <= 1e-9) {
            return;
        }
        AcidRules.Chamber step = AcidRules.chamberStep(acid, so2, nitre, hasGlover(), hasGayLussac());
        if (step.acidMadeMol() <= 0) {
            return;
        }
        acid = step.acid();
        so2 -= step.acidMadeMol();
        nitre -= step.nitreUsedMol();
        boolean recovered = hasGlover() && hasGayLussac();
        recoveredSeconds = recovered ? recoveredSeconds + 1 : 0;
        com.trtr.integration.ProgressLinks.chamberAcidMade(level, worldPosition, recovered, recoveredSeconds);
        if (level instanceof ServerLevel server) {
            if (step.noxLostMol() > 1e-9) {
                Atmosphere.release(server, worldPosition, ChemWorksSubstances.NITROGEN_DIOXIDE, step.noxLostMol());
            }
            Civilization.reach(server, Milestone.SULFURIC_ACID);
        }
        setChanged();
    }

    @Override
    public boolean accepts(ItemStack stack) {
        return stack.is(ChemWorksModule.SALTPETER.get()) || ChemFluids.isFluidItem(stack);
    }

    @Override
    public boolean useItem(ItemStack stack, Player player, InteractionHand hand) {
        if (stack.is(ChemWorksModule.SALTPETER.get())) {
            nitre += NitreRules.SALTPETER_MOL;
            stack.consume(1, player);
            setChanged();
            return true;
        }
        boolean moved = ChemFluids.useFluidItem(stack, player, CAPACITY_MB, () -> acid, next -> acid = next);
        if (moved) {
            setChanged();
        }
        return moved;
    }

    @Override
    public void useEmpty(Player player) {
        // 室酸用容器舀，没有固体成品。
    }

    @Override
    public Component status() {
        return Component.translatable("message.trtr.lead_chamber.status",
                Math.round(acid.volumeMb()), Math.round(CAPACITY_MB),
                Math.round(acid.massFraction(FluidSubstances.SULFURIC_ACID) * 100),
                String.format(java.util.Locale.ROOT, "%.1f", so2),
                String.format(java.util.Locale.ROOT, "%.2f", nitre),
                Component.translatable(hasGlover() && hasGayLussac()
                        ? "message.trtr.lead_chamber.towers" : "message.trtr.lead_chamber.bare"));
    }

    @Override
    public void dropContents() {
        if (level == null) {
            return;
        }
        int saltpeter = (int) Math.floor(nitre / NitreRules.SALTPETER_MOL + 1e-9);
        if (saltpeter > 0) {
            net.minecraft.world.level.block.Block.popResource(level, worldPosition,
                    new ItemStack(ChemWorksModule.SALTPETER.get(), saltpeter));
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("water", acid.waterMb());
        tag.putDouble("temperature", acid.temperatureK());
        tag.put("solutes", MixtureNbt.write(acid.solutes()));
        tag.put("suspended", MixtureNbt.write(acid.suspended()));
        tag.putDouble("so2", so2);
        tag.putDouble("nitre", nitre);
        tag.putInt("recovered_seconds", recoveredSeconds);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        acid = Solution.of(tag.getDouble("water"), MixtureNbt.read(tag.getCompound("solutes")),
                MixtureNbt.read(tag.getCompound("suspended")),
                tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K);
        so2 = tag.getDouble("so2");
        nitre = tag.getDouble("nitre");
        recoveredSeconds = tag.getInt("recovered_seconds");
    }
}
