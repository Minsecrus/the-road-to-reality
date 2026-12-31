package com.trtr.compat.recipes;

import java.util.List;

import com.trtr.arms.ArmsModule;
import com.trtr.arms.ChainsawItem;
import com.trtr.arms.SteelStock;
import com.trtr.chem.ArmsChemistry;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.fluid.FluidItems;
import com.trtr.forge.ForgeComponents;
import com.trtr.forge.ToolKind;
import com.trtr.process.ArmsRules;
import com.trtr.process.ForgeHeat;
import com.trtr.process.Forging;
import net.minecraft.world.item.ItemStack;

/** 兵器盔甲那几道配方书里看不出来的活：渗碳、烧结、重锻、给油锯加油（docs/047）。锻件的打法由锻造的条目按成品表列出。 */
public final class ArmsProcesses {
    public static List<ProcessEntry> all() {
        ItemStack worn = SteelStock.treated(ToolKind.SWORD.tool(), "steel", 2 * Forging.BAR_MOL);
        worn.setDamageValue(300);
        ItemStack loose = SteelStock.treated(ToolKind.SWORD.head(), "steel", 2 * Forging.BAR_MOL);
        loose.set(ForgeComponents.WEAR.get(), 0.5F);
        ItemStack saw = new ItemStack(ArmsModule.CHAINSAW.get()), full = saw.copy();
        Mixture petrol = Mixture.of(Heat.AMBIENT_K, Oils.OCTANE, ArmsRules.SAW_TANK_MB * Oils.OCTANE.density() / Oils.OCTANE.molarMass());
        ChainsawItem.setFuel(full, petrol);
        return List.of(
                ProcessEntry.of(ProcessCategory.SYNTHESIS, "tungsten_carbide")
                        .in(Stacks.slot(FluidItems.crystals(Mixture.of(Heat.AMBIENT_K, SynthesisSubstances.TUNGSTEN, 5)))).in("trtr:carbon_black", 1)
                        .out(Stacks.slot(FluidItems.crystals(Mixture.of(Heat.AMBIENT_K, ArmsChemistry.TUNGSTEN_CARBIDE, 5))))
                        .temperature(ArmsChemistry.CARBURISATION_K).cond("carbide_powder", Arg.num(ArmsChemistry.CARBURISATION_K)).reaction(ArmsChemistry.TUNGSTEN_CARBURISATION.id()).build(),
                ProcessEntry.of(ProcessCategory.VACUUM, "carbide_tip").in("trtr:carbide_blank", 1).out("trtr:carbide_tip", 1)
                        .cond("carbide_sinter", Arg.num(ArmsModule.CARBIDE_SINTER_K)).build(),
                ProcessEntry.of(ProcessCategory.ELECTRIC_HEAT, "ceramic_plate").in("trtr:green_ceramic_plate", 1).out("trtr:ceramic_plate", 1)
                        .cond("ceramic_fire", Arg.num(ArmsModule.CERAMIC_FIRING_K)).build(),
                ProcessEntry.of(ProcessCategory.FORGING, "reforge").in(Stacks.slot(worn)).in("trtr:forging_hammer", 1).out(Stacks.slot(loose))
                        .temperature(ForgeHeat.HIGH_CARBON_STEEL.forgeFromK()).cond("reforge").build(),
                ProcessEntry.of(ProcessCategory.ENGINES, "chainsaw").in(Stacks.slot(saw)).in(Slot.of(StackRef.liquid(Oils.of(petrol)))).out(Stacks.slot(full))
                        .cond("saw_fuel", Arg.num(ArmsRules.SAW_MB_PER_LOG), Arg.num(ArmsRules.SAW_TANK_MB)).build());
    }

    private ArmsProcesses() {}
}
