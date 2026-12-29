package com.trtr;

import java.util.List;

import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.chem.Element;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Solution;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.common.util.FakePlayer;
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

    private static FakePlayer player(GameTestHelper helper) {
        return IntegrationGameTests.player(helper);
    }

    /** 右键一个方块，返回之后手里的东西。 */
    private static ItemStack use(GameTestHelper helper, FakePlayer player, ItemStack held, BlockPos relative) {
        IntegrationGameTests.use(helper, player, held, relative);
        return player.getItemInHand(InteractionHand.MAIN_HAND);
    }

    /** 满满一桶浆液倒进同样大的空滤布架：倒得干干净净，桶是空桶，下一次右键是舀（docs/030 的 0.01 mB 残液）。 */
    @GameTest(template = "empty")
    public static void aPouredOutBucketIsEmpty(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos vatPos = new BlockPos(1, 2, 1);
        BlockPos rackPos = new BlockPos(3, 3, 1);
        helper.setBlock(vatPos, FluidModule.block(VesselKind.LARGE_BARREL));
        helper.setBlock(rackPos.below(), FluidModule.block(VesselKind.LARGE_BARREL));
        helper.setBlock(rackPos, FluidModule.block(VesselKind.FILTER_RACK));
        VesselBlockEntity vat = helper.getBlockEntity(vatPos);
        VesselBlockEntity rack = helper.getBlockEntity(rackPos);
        // Awkward amounts on purpose: rounded to the nearest step each, a 1000 mB scoop of this came out as 1000.02 mB.
        vat.fill(Solution.of(3000, Mixture.of(K, FluidSubstances.SODIUM_HYDROXIDE, 7.0 / 3)
                .plus(SynthesisSubstances.SODIUM_ALUMINATE, 0.0123456), Mixture.of(K, SynthesisSubstances.GIBBSITE, 20.0 / 7), K));
        use(helper, player, new ItemStack(FluidModule.FILTER_CLOTH.get()), rackPos);
        ItemStack bucket = new ItemStack(FluidModule.item(VesselKind.WOODEN_BUCKET));
        for (int trip = 0; trip < 3; trip++) {
            double before = vat.solution().volumeMb();
            bucket = use(helper, player, bucket, vatPos);
            double scooped = FluidItems.content(bucket).volumeMb();
            helper.assertTrue(scooped > 990 && scooped <= 1000 + 1e-9, "Trip " + trip + ": one click scoops a bucketful, got " + scooped);
            helper.assertTrue(near(before - vat.solution().volumeMb(), 1000, 1e-6), "The vat gave a thousand");
            bucket = use(helper, player, bucket, rackPos);
            helper.assertTrue(FluidItems.content(bucket).isEmpty() && !bucket.has(FluidModule.FLUID.get()),
                    "Trip " + trip + ": poured into the empty rack the bucket is empty: " + bucket.getComponentsPatch());
            helper.assertTrue(bucket.getMaxStackSize() == bucket.getItem().getDefaultMaxStackSize(), "and stacks like an empty bucket");
            for (int i = 0; i < 60 && rack.solution().volumeMb() >= 1e-6; i++) rack.stepSecond();
            helper.assertTrue(rack.solution().volumeMb() < 1e-6, "The rack drains: " + rack.solution().volumeMb());
        }
        helper.assertTrue(vat.solution().volumeMb() < 1100, "Three clicks, three buckets");
        helper.succeed();
    }
}
