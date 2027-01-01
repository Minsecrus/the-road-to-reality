package com.trtr.chemworks;

import com.trtr.chem.Heat;
import com.trtr.chem.LeadSilverSubstances;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.component.MixtureNbt;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidItems;
import com.trtr.leadsilver.LeadSilverModule;
import com.trtr.lime.FurnaceStation;
import com.trtr.process.AcidRules;
import com.trtr.process.FurnaceParams;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 硫磺炉、焙烧炉（docs/014 M4b「原料气」）：烧硫磺或焙烧黄铁矿，SO2 沿气路送往铅室或转化器。
 * 黄铁矿的炉气带砷尘（接触法的中毒源），铁红留在炉底。
 * 木炭只管引火：硫和黄铁矿一烧起来自己放的热就够保持炉温，料不断，火不灭。
 */
public class SulfurBurnerBlockEntity extends com.trtr.multiblock.FurnaceBlockEntity
        implements FurnaceStation, com.trtr.fluid.ItemPort.Device {
    public static final FurnaceParams PARAMS = FurnaceParams.builder().build();
    public static final double CAPACITY_MOL = 40;

    private Mixture charge = Mixture.empty(Heat.AMBIENT_K);

    public SulfurBurnerBlockEntity(BlockPos pos, BlockState state) {
        super(ChemWorksModule.SULFUR_BURNER_ENTITY.get(), pos, state);
    }

    @Override
    public FurnaceParams params() {
        return PARAMS;
    }

    public Mixture charge() {
        return charge;
    }

    /** 还烧得出炉气的料。 */
    public static boolean burnable(Mixture mixture) {
        return mixture.contains(LeadSilverSubstances.SULFUR) || mixture.contains(LeadSilverSubstances.PYRITE);
    }

    @Override
    public boolean accepts(ItemStack stack) {
        return burnable(Compositions.of(stack));
    }

    @Override
    public boolean useItem(ItemStack stack, Player player, InteractionHand hand) {
        Mixture added = Compositions.of(stack);
        if (!burnable(added) || charge.totalMoles() + added.totalMoles() > CAPACITY_MOL + 1e-9) {
            return false;
        }
        charge = charge.plusAll(added);
        stack.consume(1, player);
        setChanged();
        return true;
    }

    /** 漏斗口：燃料进火膛（装满为止），硫磺、黄铁矿进料床；与手投同一套限制。 */
    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        com.trtr.process.FurnaceFuel fuel = fuelOf(one);
        if (fuel != null) {
            return simulate ? fuelCount() < params().fuelCapacity() : addFuel(fuel);
        }
        Mixture added = Compositions.of(one);
        if (!burnable(added) || charge.totalMoles() + added.totalMoles() > CAPACITY_MOL + 1e-9) {
            return false;
        }
        if (!simulate) {
            charge = charge.plusAll(added);
            setChanged();
        }
        return true;
    }

    /** 漏斗口：烧完的残渣（铁红）整份取走；还有没烧完的料时不给。 */
    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        if (charge.isEmpty() || burnable(charge)) {
            return ItemStack.EMPTY;
        }
        ItemStack residue = FluidItems.crystals(charge);
        if (!simulate) {
            charge = Mixture.empty(Heat.AMBIENT_K);
            setChanged();
        }
        return residue;
    }

    @Override
    protected com.trtr.chem.Mixture ware() {
        return charge;
    }

    /** 硫自己烧着。 */
    private boolean selfBurning;

    @Override
    public boolean isLit() {
        return super.isLit() || selfBurning;
    }

    @Override
    protected void process() {
        AcidRules.Burn burn = AcidRules.burnStep(charge, temperature());
        double sulfur = charge.amountOf(LeadSilverSubstances.SULFUR) - burn.residue().amountOf(LeadSilverSubstances.SULFUR);
        double pyrite = charge.amountOf(LeadSilverSubstances.PYRITE) - burn.residue().amountOf(LeadSilverSubstances.PYRITE);
        selfBurning = sulfur + pyrite > 0;
        if (!selfBurning) {
            // Out of sulfur but still hot: the charcoal that has come in meanwhile takes fire and keeps the hearth.
            if (!furnace.isLit() && fuelCount() > 0 && temperature() > AcidRules.PYRITE_ROASTING_K) furnace.ignite();
            return;
        }
        double ambient = ambientK();
        double air = Math.max(0, sulfur * AcidRules.SULFUR_AIR_MOL + pyrite * AcidRules.PYRITE_AIR_MOL - PARAMS.draughtMol());
        double gained = sulfur * AcidRules.SULFUR_JOULES + pyrite * AcidRules.PYRITE_JOULES
                - air * com.trtr.process.Combustion.AIR_J_PER_K * (temperature() - ambient);
        if (gained > 0) furnace.heat(gained); else furnace.draw(-gained, ambient);
        charge = burn.residue();
        if (!burn.gas().isEmpty() && level instanceof ServerLevel server) {
            Atmosphere.release(server, worldPosition, burn.gas());
        }
    }

    /** 空手取出烧完的残渣（铁红）；没烧完时什么也不给。 */
    @Override
    public void useEmpty(Player player) {
        if (charge.isEmpty() || burnable(charge)) {
            return;
        }
        KnappingMenu.give(player, FluidItems.crystals(charge));
        charge = Mixture.empty(Heat.AMBIENT_K);
        setChanged();
    }

    @Override
    public Component status() {
        return Component.translatable("message.trtr.sulfur_burner.status", fireColorText(), fuelCount(),
                String.format(java.util.Locale.ROOT, "%.1f", charge.amountOf(LeadSilverSubstances.SULFUR)),
                String.format(java.util.Locale.ROOT, "%.1f", charge.amountOf(LeadSilverSubstances.PYRITE)),
                String.format(java.util.Locale.ROOT, "%.1f", charge.amountOf(com.trtr.chem.TRTRSubstances.HEMATITE)));
    }

    @Override
    public void dropContents() {
        if (!charge.isEmpty()) {
            int sulfur = (int) Math.floor(charge.amountOf(LeadSilverSubstances.SULFUR) / LeadSilverModule.SULFUR_MOL + 1e-9);
            if (sulfur > 0) {
                drop(new ItemStack(LeadSilverModule.SULFUR.get(), sulfur));
                charge = charge.plus(LeadSilverSubstances.SULFUR, -sulfur * LeadSilverModule.SULFUR_MOL);
            }
            if (!charge.isEmpty()) {
                drop(FluidItems.crystals(charge));
            }
            charge = Mixture.empty(Heat.AMBIENT_K);
        }
        dropFuel();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("charge", MixtureNbt.write(charge));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        charge = MixtureNbt.read(tag.getCompound("charge"));
    }
}
