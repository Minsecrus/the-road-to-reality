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
import com.trtr.block.CrucibleFurnaceBlock;
import com.trtr.chem.MaterialProperties;
import com.trtr.crafting.KilnRecipes;
import com.trtr.electric.CellBlockEntity;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.geology.GeoOres;
import com.trtr.process.OreDressing;
import com.trtr.process.Ores;
import com.trtr.process.Plating;
import com.trtr.process.geo.OreType;
import com.trtr.synthesis.PlatinumGauzeRecipe;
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

    /**
     * 铜矿里的贵金属痕量一路跟到阳极泥（docs/030「铂的来源」）：地质掉的黄铜矿块和原版粗铜，敲碎、淘洗、入窑焙烧、
     * 坩埚熔炼吹净、浇锭、挂进精炼槽，阳极泥进电阻炉，得到一粒铂。每一步用上一步真正给出的物品。
     */
    @GameTest(template = "empty")
    public static void copperOreTraceReachesTheAnodeSlime(GameTestHelper helper) {
        FakePlayer player = player(helper);
        // Four chunks of chalcopyrite as geology drops them and four of vanilla raw copper (medium chalcocite, no component).
        List<ItemStack> mined = new java.util.ArrayList<>();
        for (int i = 0; i < 4; i++) {
            mined.add(GeoOres.drop(OreType.CHALCOPYRITE, Ores.Grade.MEDIUM));
            mined.add(GeoOres.drop(OreType.CHALCOCITE, Ores.Grade.MEDIUM));
        }
        helper.assertTrue(mined.get(1).is(Items.RAW_COPPER) && !mined.get(1).has(TRTRComponents.COMPOSITION.get()), "Plain raw copper");
        double minedPlatinum = 0;
        BlockPos furnacePos = new BlockPos(1, 2, 1);
        helper.setBlock(furnacePos, TRTRBlocks.CRUCIBLE_FURNACE.get());
        CrucibleFurnaceBlockEntity furnace = helper.getBlockEntity(furnacePos);
        for (ItemStack chunk : mined) {
            Mixture ore = Compositions.of(chunk);
            helper.assertTrue(near(ore.amountOf(ElectricSubstances.PLATINUM), 0.002, 1e-9) && ore.amountOf(ElectricSubstances.GOLD) >= 0.002
                    && ore.amountOf(ElectricSubstances.SILVER) >= 0.02, "The ore carries its trace: " + ore.asMap());
            minedPlatinum += ore.amountOf(ElectricSubstances.PLATINUM);
            // Hammer (HammerItem), sieve (SieveItem), kiln (KilnRecipes): the three steps of M2's dressing by hand.
            ItemStack crushed = Compositions.with(TRTRItems.CRUSHED_ORE.get(), ore);
            ItemStack concentrate = Compositions.with(TRTRItems.ORE_CONCENTRATE.get(), OreDressing.wash(Compositions.of(crushed)));
            helper.assertTrue(KilnRecipes.accepts(concentrate), "Concentrate goes into the kiln");
            ItemStack calcine = KilnRecipes.result(concentrate, 1100);
            helper.assertTrue(calcine != null && !Compositions.of(calcine).contains(TRTRSubstances.CHALCOCITE)
                    && Compositions.of(calcine).amountOf(TRTRSubstances.COPPER_OXIDE) > 5, "Roasted dead: " + Compositions.of(calcine).asMap());
            helper.assertTrue(near(Compositions.of(calcine).amountOf(ElectricSubstances.PLATINUM), 0.002, 1e-9),
                    "Washing and roasting leave the platinum with the copper: " + Compositions.of(calcine).asMap());
            helper.assertTrue(CrucibleFurnaceBlockEntity.chargeable(calcine) && furnace.charge(calcine), "Calcine is charged");
        }
        double chargedCopper = furnace.crucible().contents().amountOf(TRTRSubstances.COPPER_OXIDE);
        for (int i = 0; i < 3; i++) helper.assertTrue(furnace.charge(new ItemStack(Items.CHARCOAL)), "Charcoal as the reductant");
        for (int i = 0; i < 8; i++) furnace.addFuel(Heat.Fuel.CHARCOAL);
        furnace.ignite();
        for (int second = 0; second < 400 && !(furnace.crucible().molten(furnace.temperature())
                && furnace.crucible().contents().amountOf(TRTRSubstances.COPPER_OXIDE) < 1e-6); second++) {
            if (second % 4 == 0) furnace.pump();
            if (furnace.fuelCount() < 4) furnace.addFuel(Heat.Fuel.CHARCOAL);
            furnace.stepSecond();
        }
        Mixture melt = furnace.crucible().metal();
        helper.assertTrue(furnace.crucible().molten(furnace.temperature()) && melt.amountOf(TRTRSubstances.COPPER) > 0.9 * chargedCopper,
                "The copper is reduced and molten: " + furnace.crucible().contents().asMap());
        helper.assertTrue(near(melt.amountOf(ElectricSubstances.PLATINUM), minedPlatinum, 1e-9)
                && melt.amountOf(ElectricSubstances.GOLD) > 0.018 && melt.amountOf(ElectricSubstances.SILVER) > 0.18,
                "Silver, gold and platinum are in the metal, not the slag: " + melt.asMap());
        // Blow the iron out with the lid open until the melt is ingot grade; the noble metals do not burn.
        helper.getLevel().setBlock(helper.absolutePos(furnacePos), helper.getBlockState(furnacePos).setValue(CrucibleFurnaceBlock.OPEN, true), 3);
        for (int second = 0; second < 600 && !MaterialProperties.isIngotGrade(furnace.crucible().metal()); second++) {
            if (second % 4 == 0) furnace.pump();
            if (furnace.fuelCount() < 4) furnace.addFuel(Heat.Fuel.CHARCOAL);
            furnace.stepSecond();
        }
        melt = furnace.crucible().metal();
        helper.assertTrue(MaterialProperties.isIngotGrade(melt) && near(melt.amountOf(ElectricSubstances.PLATINUM), minedPlatinum, 1e-9),
                "Blown clean, platinum still there: " + melt.asMap());
        List<ItemStack> ingots = new java.util.ArrayList<>();
        for (int i = 0; i < 20; i++) {
            if (!furnace.crucible().molten(furnace.temperature())) {
                for (int second = 0; second < 20; second++) {
                    if (second % 4 == 0) furnace.pump();
                    furnace.stepSecond();
                }
            }
            if (!furnace.canCast(TRTRItems.CastShape.INGOT)) break;
            ingots.add(furnace.cast(TRTRItems.CastShape.INGOT));
        }
        double castPlatinum = 0;
        for (ItemStack ingot : ingots) {
            helper.assertTrue(ingot.is(Items.COPPER_INGOT) && ingot.has(TRTRComponents.COMPOSITION.get()),
                    "Ingot-grade copper with a noble trace keeps its composition: " + ingot);
            helper.assertTrue(CrucibleFurnaceBlockEntity.chargeable(ingot) && ConductorRecipe.isConductorStock(ingot), "and is a copper ingot still");
            castPlatinum += Compositions.of(ingot).amountOf(ElectricSubstances.PLATINUM);
        }
        helper.assertTrue(ingots.size() >= 4 && castPlatinum >= 0.75 * minedPlatinum,
                ingots.size() + " ingots carry " + castPlatinum + " of " + minedPlatinum + " mol platinum");
        // Copper without a trace still casts the plain, stackable ingot.
        furnace.crucible().dump();
        for (int i = 0; i < 3; i++) furnace.charge(new ItemStack(Items.COPPER_INGOT));
        for (int second = 0; second < 60 && !furnace.canCast(TRTRItems.CastShape.INGOT); second++) {
            if (second % 4 == 0) furnace.pump();
            furnace.stepSecond();
        }
        helper.assertTrue(ItemStack.isSameItemSameComponents(furnace.cast(TRTRItems.CastShape.INGOT), new ItemStack(Items.COPPER_INGOT)),
                "Plain copper casts a plain ingot");

        // The refining cell: every ingot hangs as the anode; what is nobler than copper falls as slime.
        BlockPos tankPos = new BlockPos(4, 2, 1);
        BlockPos cellPos = tankPos.above();
        helper.setBlock(tankPos, FluidModule.block(VesselKind.LEAD_TANK));
        VesselBlockEntity tank = helper.getBlockEntity(tankPos);
        // A strong bath: the iron left in crucible copper uses up the bath's copper as it dissolves.
        tank.setSolution(Solution.of(800, IntegrationGameTests.mix(FluidSubstances.COPPER_SULFATE, 1.5, FluidSubstances.SULFURIC_ACID, 0.5), K));
        helper.setBlock(cellPos, ElectricModule.COPPER_REFINING_CELL.get());
        CellBlockEntity cell = helper.getBlockEntity(cellPos);
        double anodeMol = 0;
        for (ItemStack ingot : ingots) {
            anodeMol += Compositions.of(ingot).totalMoles();
            helper.assertTrue(cell.wants(ingot) && use(helper, player, ingot, cellPos).isEmpty(), "An ingot hangs as the anode");
        }
        helper.assertTrue(near(cell.anode().totalMoles(), anodeMol, 1e-6) && cell.ready(), "Anode and electrolyte: ready");
        for (int i = 0; i < 3000 && cell.anode().totalMoles() > 1e-6; i++) cell.electrolyse(1000, 1);
        helper.assertTrue(cell.anode().totalMoles() <= 1e-6, "The anode is eaten: " + cell.anode().asMap());
        helper.assertTrue(near(cell.slime().amountOf(ElectricSubstances.PLATINUM), castPlatinum, 1e-6)
                && cell.slime().amountOf(TRTRSubstances.COPPER) < 1e-9, "All the platinum is in the slime: " + cell.slime().asMap());
        use(helper, player, ItemStack.EMPTY, cellPos);
        ItemStack slime = ItemStack.EMPTY;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(ElectricModule.ANODE_SLIME.get())) slime = player.getInventory().removeItemNoUpdate(slot);
        }
        helper.assertTrue(!slime.isEmpty() && near(Compositions.of(slime).amountOf(ElectricSubstances.PLATINUM), castPlatinum, 6e-4),
                "Anode slime with the platinum in it: " + slime.getComponentsPatch());

        // The resistance furnace parts it: a button of silver, one of gold, one of platinum.
        BlockPos partingPos = new BlockPos(6, 2, 1);
        helper.setBlock(partingPos, ElectricModule.RESISTANCE_FURNACE.get());
        ElectricFurnaceBlockEntity parting = helper.getBlockEntity(partingPos);
        helper.assertTrue(parting.insert(slime), "Slime into the furnace");
        parting.setOn(true);
        for (int i = 0; i < 400 && !parting.inputs().isEmpty(); i++) {
            parting.supply(1.0);
            parting.stepSecond();
        }
        List<ItemStack> buttons = parting.tap();
        double platinum = buttons.stream().filter(PlatinumGauzeRecipe::isPlatinum)
                .mapToDouble(button -> Compositions.of(button).amountOf(ElectricSubstances.PLATINUM)).sum();
        helper.assertTrue(near(platinum, castPlatinum * Plating.PLATINUM_RECOVERY, 1.5e-3) && platinum >= 0.009,
                "A platinum button from ore that was only ever copper ore: " + platinum + " mol of " + minedPlatinum + " mined");
        helper.assertTrue(buttons.stream().anyMatch(button -> Compositions.of(button).amountOf(ElectricSubstances.GOLD) > 0.01)
                && buttons.stream().anyMatch(button -> Compositions.of(button).amountOf(ElectricSubstances.SILVER) > 0.1), "and gold and silver beside it");
        helper.succeed();
    }
}
