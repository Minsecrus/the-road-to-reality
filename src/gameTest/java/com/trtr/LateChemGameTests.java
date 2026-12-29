package com.trtr;

import java.util.List;

import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.chem.Element;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.IronChemistry;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.electric.ConductorRecipe;
import com.trtr.electric.ElectricModule;
import com.trtr.forge.ForgeComponents;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.Workpieces;
import com.trtr.ironworks.BlastFurnaceBlockEntity;
import com.trtr.latechem.IngotTrimRecipe;
import com.trtr.process.Conductors;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 后期化学补缺模块（com.trtr.latechem）的接线测试。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class LateChemGameTests {
    private static final double K = Heat.AMBIENT_K;

    private static boolean near(double actual, double expected, double tolerance) {
        return Math.abs(actual - expected) <= tolerance;
    }

    /** 没有成分组件的原版铁锭、金锭有了默认成分；铁锭拉得成铁线，别的按成分收料的设备各按各的规矩收或不收。 */
    @GameTest(template = "empty")
    public static void vanillaIngotsHaveCompositions(GameTestHelper helper) {
        ItemStack iron = new ItemStack(Items.IRON_INGOT);
        ItemStack gold = new ItemStack(Items.GOLD_INGOT);
        Mixture ironMix = Compositions.of(iron);
        helper.assertTrue(near(IronProperties.ironMol(ironMix), 10, 1e-6)
                && near(IronProperties.carbonPercent(ironMix), Workpieces.WROUGHT_CARBON_PERCENT, 1e-3),
                "A plain iron ingot is ten moles of wrought iron: " + ironMix.asMap());
        helper.assertTrue(near(Compositions.of(gold).amountOf(ElectricSubstances.GOLD), 10, 1e-9)
                && near(Compositions.of(gold).totalMoles(), 10, 1e-9), "A gold ingot is ten moles of gold");
        helper.assertTrue(near(Compositions.of(new ItemStack(Items.COPPER_INGOT)).amountOf(TRTRSubstances.COPPER), 10, 1e-9),
                "The copper ingot keeps its ten moles");
        helper.assertTrue(Compositions.of(new ItemStack(Items.IRON_NUGGET)).isEmpty()
                && Compositions.of(new ItemStack(Items.IRON_BLOCK)).isEmpty(), "Only the ingots got a composition");

        // Iron wire: the ingot is conductor stock now, and the wire is iron (six times copper's resistance).
        helper.assertTrue(ConductorRecipe.isConductorStock(iron), "An iron ingot draws into wire");
        ItemStack wires = IntegrationGameTests.crafted(helper, CraftingInput.of(3, 1, List.of(iron.copy(),
                new ItemStack(ElectricModule.DRAW_PLATE.get()), new ItemStack(ElectricModule.PORCELAIN_INSULATOR.get()))), "iron wire");
        helper.assertTrue(wires.is(ElectricModule.OVERHEAD_WIRE.asItem()) && wires.getCount() == ConductorRecipe.WIRES,
                "Eight spans of wire: " + wires);
        helper.assertTrue(near(Compositions.of(wires).totalMoles() * ConductorRecipe.WIRES, ironMix.totalMoles(), 0.01),
                "Wire drawing neither makes nor loses metal");
        double ohm = Conductors.relativeResistance(Compositions.of(wires));
        helper.assertTrue(ohm > 5 && ohm < 8, "Iron wire is about six times worse than copper: " + ohm);
        // Gold is no conductor stock (the rule asks for copper, aluminium or iron), so no gold wire appears.
        helper.assertFalse(ConductorRecipe.isConductorStock(gold), "Gold does not draw into line wire");

        // Devices that take by composition: the ones gated on their own items still refuse the ingots.
        helper.assertFalse(CrucibleFurnaceBlockEntity.chargeable(iron) || CrucibleFurnaceBlockEntity.chargeable(gold),
                "The copper crucible does not take iron or gold ingots");
        helper.assertTrue(com.trtr.ironworks.IronworksModule.ironCharge(iron) == null,
                "Steel furnaces take pig and forge pieces, not ingots");
        helper.assertFalse(com.trtr.leadsilver.LeadPanBlockEntity.accepts(iron), "The lead pan has no use for iron");
        // The ones that take anything with iron in it treat the ingot as the bar it was cut from.
        ItemStack bar = new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get());
        helper.assertTrue(BlastFurnaceBlockEntity.chargeKind(iron) == BlastFurnaceBlockEntity.chargeKind(bar),
                "The blast furnace sees an ingot as it sees a bar");
        helper.assertTrue(com.trtr.bloomery.BloomeryModule.chargeKind(iron) == com.trtr.bloomery.BloomeryModule.chargeKind(bar),
                "So does the bloomery");
        helper.succeed();
    }

    /** 铁条修成铁锭带着成分走：磷、硫、渣一点不少，所以修一刀洗不干净；叠成的坯料出相应块数。 */
    @GameTest(template = "empty")
    public static void trimmingABarLaundersNothing(GameTestHelper helper) {
        ItemStack bar = new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get());
        Mixture dirty = IronProperties.withCarbonPercent(Mixture.of(K, TRTRSubstances.IRON, 10), 0.4)
                .plus(IronChemistry.PHOSPHORUS, 0.02).plus(IronChemistry.FAYALITE, 0.3);
        Workpieces.setComposition(bar, dirty);
        ItemStack ingot = IntegrationGameTests.crafted(helper, CraftingInput.of(1, 1, List.of(bar.copy())), "trim");
        helper.assertTrue(ingot.is(Items.IRON_INGOT) && ingot.getCount() == 1, "One bar, one ingot: " + ingot);
        Mixture kept = Compositions.of(ingot);
        Mixture was = Compositions.of(bar);
        for (var entry : was.asMap().entrySet()) {
            helper.assertTrue(near(kept.amountOf(entry.getKey()), entry.getValue(), 1e-9), "The ingot keeps its " + entry.getKey().id());
        }
        helper.assertTrue(near(kept.totalMoles(), was.totalMoles(), 1e-9), "Nothing is added either");
        helper.assertTrue(near(IronProperties.metalAtomPercent(kept, Element.P), IronProperties.metalAtomPercent(was, Element.P), 1e-9)
                && IronProperties.metalAtomPercent(kept, Element.P) > 0.5, "The phosphorus is still in the ingot");
        helper.assertTrue(near(IronProperties.slagPercent(kept), IronProperties.slagPercent(was), 1e-9)
                && IronProperties.slagPercent(kept) > 1, "And so is the slag");
        // The wire drawn from it is that same dirty iron.
        ItemStack wire = ConductorRecipe.wires(ingot);
        helper.assertTrue(Compositions.of(wire).amountOf(IronChemistry.FAYALITE) > 0, "Slaggy iron draws into slaggy wire");

        // A billet of three welded bars gives three ingots, a third of the metal each.
        ItemStack billet = bar.copy();
        Workpieces.setComposition(billet, dirty.scaled(3));
        Workpieces.setStock(billet, new ForgeComponents.Stock(3, false));
        ItemStack three = IngotTrimRecipe.ingots(billet);
        helper.assertTrue(three.getCount() == 3 && near(Compositions.of(three).totalMoles(), dirty.totalMoles(), 0.01),
                "Three bars, three ingots");
        // A bar without a record trims to a plain ingot, which stacks with the ones from chests.
        ItemStack plain = IngotTrimRecipe.ingots(new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get()));
        helper.assertTrue(ItemStack.isSameItemSameComponents(plain, new ItemStack(Items.IRON_INGOT)), "A plain bar gives a plain ingot");
        helper.assertTrue(near(Compositions.of(plain).totalMoles(),
                Compositions.of(new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get())).totalMoles(), 1e-9), "Mole for mole");
        helper.succeed();
    }
}
