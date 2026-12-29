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
import com.trtr.chem.BronzeSubstances;
import com.trtr.chem.LateChemSubstances;
import com.trtr.chemworks.ChemWorksModule;
import com.trtr.fluid.Atmosphere;
import com.trtr.process.PlatinumRecovery;
import com.trtr.synthesis.SynthesisModule;
import net.minecraft.world.level.block.Blocks;
import com.trtr.latechem.DeaconReactorBlockEntity;
import com.trtr.latechem.LateChemModule;
import com.trtr.process.CellVoltage;
import com.trtr.process.Electrolysis;
import com.trtr.latechem.HazardEvents;
import com.trtr.process.LateHazards;
import net.minecraft.world.phys.Vec3;
import com.trtr.process.Deacon;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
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

    private static ItemStack take(FakePlayer player, net.minecraft.world.item.Item item) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(item)) return player.getInventory().removeItemNoUpdate(slot);
        }
        return ItemStack.EMPTY;
    }

    /**
     * 王水回收铂：被砷毒死的接触法铂网投进王水，冷的不动，烧热了铂进溶液、砷霜留在槽底；加氯化铵沉出氯铂酸铵，
     * 过滤、入窑灼烧得一粒铂，过拉丝板又是一张新铂网。磨损的氨氧化铂网同样按剩下的铂回收。
     */
    @GameTest(template = "empty")
    public static void spentPlatinumCatalystIsRecoveredThroughAquaRegia(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos vatPos = new BlockPos(1, 3, 1);
        helper.setBlock(vatPos, FluidModule.block(VesselKind.STONEWARE_VAT));
        VesselBlockEntity vat = helper.getBlockEntity(vatPos);
        // Three parts muriatic acid to one of aqua fortis.
        vat.fill(Solution.of(1000, IntegrationGameTests.mix(FluidSubstances.HYDROCHLORIC_ACID, 3.0, FluidSubstances.NITRIC_ACID, 1.0), K));
        helper.assertTrue(vat.rating() == com.trtr.process.MaterialCompatibility.Rating.OK, "Glazed stoneware holds aqua regia");

        // A platinum net the contact converter has killed with arsenic, as the converter hands it back.
        ItemStack dead = Compositions.with(ChemWorksModule.PLATINUM_NET.get(),
                Compositions.of(new ItemStack(ChemWorksModule.PLATINUM_NET.get())).plus(BronzeSubstances.ARSENIC_TRIOXIDE, 0.4));
        double platinum = Compositions.of(dead).amountOf(LateChemSubstances.PLATINUM);
        helper.assertTrue(near(platinum, PlatinumRecovery.NET_PLATINUM_MOL, 1e-9), "A net is a tenth of a mole of platinum");
        helper.assertTrue(use(helper, player, dead, vatPos).isEmpty(), "The dead net goes into the vat");
        for (int i = 0; i < 20; i++) vat.stepSecond();
        helper.assertTrue(near(vat.sediment().amountOf(LateChemSubstances.PLATINUM), platinum, 1e-9)
                && vat.solution().solutes().amountOf(LateChemSubstances.CHLOROPLATINIC_ACID) < 1e-9,
                "Cold aqua regia leaves platinum alone: " + vat.sediment().asMap());
        // A worn ammonia-burner gauze joins it: sixty per cent left of its twentieth of a mole.
        ItemStack worn = new ItemStack(SynthesisModule.PLATINUM_GAUZE.get());
        SynthesisModule.setActivity(worn, 0.6);
        helper.assertTrue(near(Compositions.of(worn).amountOf(LateChemSubstances.PLATINUM), 0.03, 1e-9)
                && near(Compositions.of(new ItemStack(SynthesisModule.PLATINUM_GAUZE.get())).amountOf(LateChemSubstances.PLATINUM),
                        PlatinumGauzeRecipe.GAUZE_PLATINUM_MOL, 1e-9), "A worn gauze holds what is left of its platinum");
        helper.assertTrue(use(helper, player, worn, vatPos).isEmpty(), "The worn gauze goes in too");
        platinum += 0.03;

        // A fire under the vat: at 330 K the platinum goes into solution and brown fumes come off.
        helper.setBlock(vatPos.below(), Blocks.CAMPFIRE);
        for (int i = 0; i < 600 && vat.sediment().amountOf(LateChemSubstances.PLATINUM) > 1e-9; i++) vat.stepSecond();
        helper.assertTrue(vat.solution().temperatureK() >= PlatinumRecovery.DISSOLVE_MIN_K, "The liquor is hot: " + vat.solution().temperatureK());
        helper.assertTrue(near(vat.solution().solutes().amountOf(LateChemSubstances.CHLOROPLATINIC_ACID), platinum, 1e-6)
                && vat.sediment().amountOf(LateChemSubstances.PLATINUM) < 1e-9,
                "Hot aqua regia takes all the platinum: " + vat.solution().solutes().asMap() + " over " + vat.sediment().asMap());
        helper.assertTrue(near(vat.sediment().amountOf(BronzeSubstances.ARSENIC_TRIOXIDE), 0.4, 1e-6), "The white arsenic stays on the bottom");
        helper.setBlock(vatPos.below(), Blocks.AIR);
        use(helper, player, ItemStack.EMPTY, vatPos);
        ItemStack arsenic = take(player, FluidModule.CRYSTALS.get());
        helper.assertTrue(near(Compositions.of(arsenic).amountOf(BronzeSubstances.ARSENIC_TRIOXIDE), 0.4, 1e-3)
                && !Compositions.of(arsenic).contains(LateChemSubstances.PLATINUM), "Scraped out, it is arsenic and no platinum: " + Compositions.of(arsenic).asMap());

        // Sal ammoniac brings the platinum down as the yellow chloroplatinate.
        for (int i = 0; i < 300 && vat.solution().temperatureK() > 372; i++) vat.stepSecond();
        helper.assertTrue(use(helper, player, FluidItems.crystals(IntegrationGameTests.mix(LateChemSubstances.AMMONIUM_CHLORIDE, 0.4)), vatPos).isEmpty(),
                "Sal ammoniac into the liquor");
        for (int i = 0; i < 30; i++) vat.stepSecond();
        double yellow = vat.solution().suspended().amountOf(LateChemSubstances.AMMONIUM_CHLOROPLATINATE)
                + vat.sediment().amountOf(LateChemSubstances.AMMONIUM_CHLOROPLATINATE);
        helper.assertTrue(near(yellow, platinum, 1e-6) && vat.solution().solutes().amountOf(LateChemSubstances.CHLOROPLATINIC_ACID) < 1e-9,
                "The platinum is precipitated: " + yellow + " mol, " + vat.solution().solutes().asMap());

        // Bucket by bucket through the filter cloth; the precipitate is scraped off the cloth (and off the vat's bottom).
        BlockPos rackPos = new BlockPos(4, 3, 1);
        helper.setBlock(rackPos.below(), FluidModule.block(VesselKind.STONEWARE_VAT));
        helper.setBlock(rackPos, FluidModule.block(VesselKind.FILTER_RACK));
        VesselBlockEntity rack = helper.getBlockEntity(rackPos);
        use(helper, player, new ItemStack(FluidModule.FILTER_CLOTH.get()), rackPos);
        ItemStack bucket = new ItemStack(FluidModule.item(VesselKind.GLAZED_JAR));
        for (int trip = 0; trip < 12 && vat.solution().volumeMb() >= 1; trip++) {
            bucket = use(helper, player, bucket, vatPos);
            bucket = use(helper, player, bucket, rackPos);
            for (int i = 0; i < 60 && rack.solution().volumeMb() >= 1e-6; i++) rack.stepSecond();
        }
        helper.assertTrue(vat.solution().volumeMb() < 1, "The vat is emptied: " + vat.solution().volumeMb());
        Mixture cake = Mixture.empty(K);
        for (BlockPos pos : List.of(rackPos, vatPos)) {
            use(helper, player, ItemStack.EMPTY, pos);
            for (ItemStack crystals = take(player, FluidModule.CRYSTALS.get()); !crystals.isEmpty(); crystals = take(player, FluidModule.CRYSTALS.get())) {
                cake = cake.plusAll(Compositions.of(crystals).scaled(crystals.getCount()));
            }
        }
        // Four jarfuls, each recorded to the nearest 0.001 mol: the sum may be a step or two off.
        helper.assertTrue(near(cake.amountOf(LateChemSubstances.AMMONIUM_CHLOROPLATINATE), platinum, 4e-3),
                "The yellow cake comes off the cloth: " + cake.asMap());

        // The kiln: below 700 K nothing, above it platinum sponge and a white fume of sal ammoniac and muriatic gas.
        ItemStack crystals = FluidItems.crystals(cake);
        helper.assertTrue(KilnRecipes.accepts(crystals) && KilnRecipes.result(crystals, 600) == null, "Too cool a kiln does nothing");
        ItemStack sponge = KilnRecipes.result(crystals, 1000);
        helper.assertTrue(sponge != null && PlatinumGauzeRecipe.isPlatinum(sponge)
                && near(Compositions.of(sponge).amountOf(LateChemSubstances.PLATINUM), platinum, 4e-3),
                "Ignited, it is a platinum button: " + (sponge == null ? null : Compositions.of(sponge).asMap()));
        BlockPos kilnPos = new BlockPos(6, 2, 4);
        helper.setBlock(kilnPos, Blocks.BRICKS);
        KilnRecipes.notifyFired(helper.getLevel(), helper.absolutePos(kilnPos.above()), crystals, sponge);
        helper.assertTrue(Atmosphere.concentration(helper.getLevel(), helper.absolutePos(kilnPos.above()), FluidSubstances.HYDROCHLORIC_ACID) > 0,
                "and the kiln gave off muriatic gas");

        // 0.13 mol: a contact net (0.1 mol) through the draw plate, and a button of what is over.
        CraftingInput grid = CraftingInput.of(2, 1, List.of(sponge.copy(), new ItemStack(ElectricModule.DRAW_PLATE.get())));
        var drawing = IntegrationGameTests.craft(helper, grid, "platinum net");
        ItemStack net = drawing.value().assemble(grid, helper.getLevel().registryAccess());
        helper.assertTrue(ItemStack.isSameItemSameComponents(net, new ItemStack(ChemWorksModule.PLATINUM_NET.get())), "A fresh platinum net: " + net);
        var left = drawing.value().getRemainingItems(grid);
        helper.assertTrue(left.stream().anyMatch(stack -> stack.is(ElectricModule.DRAW_PLATE.get()))
                && near(left.stream().mapToDouble(stack -> Compositions.of(stack).amountOf(LateChemSubstances.PLATINUM)).sum(),
                        platinum - PlatinumRecovery.NET_PLATINUM_MOL, 4e-3), "The plate stays and so does the platinum over: " + left);
        // Without the plate the same button weaves the burner's gauze, as before.
        ItemStack gauze = IntegrationGameTests.crafted(helper, CraftingInput.of(1, 1, List.of(sponge.copy())), "gauze");
        helper.assertTrue(gauze.is(SynthesisModule.PLATINUM_GAUZE.get()), "Platinum alone still weaves a gauze");
        // And the new net works in the converter at full activity.
        helper.assertTrue(com.trtr.process.AcidRules.platinumActivity(Compositions.of(net).amountOf(BronzeSubstances.ARSENIC_TRIOXIDE)) == 1.0,
                "The recovered net has no arsenic history");
        helper.succeed();
    }

    /** 金锭投进王水就溶：进度树的"王水"节点认的氯金酸有了来路。 */
    @GameTest(template = "empty")
    public static void goldDissolvesInAquaRegia(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos vatPos = new BlockPos(1, 2, 1);
        helper.setBlock(vatPos, FluidModule.block(VesselKind.STONEWARE_VAT));
        VesselBlockEntity vat = helper.getBlockEntity(vatPos);
        vat.fill(Solution.of(2000, IntegrationGameTests.mix(FluidSubstances.HYDROCHLORIC_ACID, 12.0, FluidSubstances.NITRIC_ACID, 3.0), K));
        ItemStack button = ElectricModule.metal(IntegrationGameTests.mix(ElectricSubstances.GOLD, 2.0));
        helper.assertTrue(use(helper, player, button, vatPos).isEmpty(), "Gold into the acid");
        for (int i = 0; i < 10; i++) vat.stepSecond();
        helper.assertTrue(near(vat.solution().solutes().amountOf(ElectricSubstances.CHLOROAURIC_ACID), 2.0, 1e-6)
                && vat.sediment().amountOf(ElectricSubstances.GOLD) < 1e-9, "Two moles of gold, two of chloroauric acid: " + vat.solution().solutes().asMap());
        helper.assertTrue(near(vat.solution().solutes().amountOf(FluidSubstances.HYDROCHLORIC_ACID), 4.0, 1e-6)
                && near(vat.solution().solutes().amountOf(FluidSubstances.NITRIC_ACID), 1.0, 1e-6), "Four of muriatic and one of nitric acid for each");
        // Either acid alone does nothing.
        vat.setSolution(Solution.of(2000, IntegrationGameTests.mix(FluidSubstances.HYDROCHLORIC_ACID, 12.0), K));
        use(helper, player, new ItemStack(Items.GOLD_INGOT), vatPos);
        for (int i = 0; i < 10; i++) vat.stepSecond();
        helper.assertTrue(near(vat.sediment().amountOf(ElectricSubstances.GOLD), 10, 1e-9), "Muriatic acid alone leaves the ingot whole");
        vat.setSolution(Solution.of(2000, IntegrationGameTests.mix(FluidSubstances.NITRIC_ACID, 3.0), K));
        for (int i = 0; i < 10; i++) vat.stepSecond();
        helper.assertTrue(near(vat.sediment().amountOf(ElectricSubstances.GOLD), 10, 1e-9), "So does aqua fortis: it parts silver from gold");
        helper.succeed();
    }

    /**
     * 迪肯炉：氧化铜投进盐酸得氯化铜，蒸干装进炉里；下面架篝火，氯化氢沿气管进来，出口的气里有氯也有没反应的氯化氢——
     * 转化率就是那个床温下的平衡值。没有催化剂、床太冷时气体原样穿过；垫炉子太热，氯化铜挥发。
     */
    @GameTest(template = "empty")
    public static void deaconReactorMakesChlorineUpToEquilibrium(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ServerLevel level = helper.getLevel();
        // The catalyst: roasted copper ore in muriatic acid, boiled dry.
        BlockPos vatPos = new BlockPos(6, 2, 6);
        helper.setBlock(vatPos, FluidModule.block(VesselKind.STONEWARE_VAT));
        VesselBlockEntity vat = helper.getBlockEntity(vatPos);
        vat.fill(Solution.of(1000, IntegrationGameTests.mix(FluidSubstances.HYDROCHLORIC_ACID, 3.0), K));
        use(helper, player, FluidItems.crystals(IntegrationGameTests.mix(TRTRSubstances.COPPER_OXIDE, 1.2)), vatPos);
        for (int i = 0; i < 10; i++) vat.stepSecond();
        helper.assertTrue(near(vat.solution().solutes().amountOf(FluidSubstances.CUPRIC_CHLORIDE), 1.2, 1e-6)
                && vat.sediment().amountOf(TRTRSubstances.COPPER_OXIDE) < 1e-9, "Copper oxide dissolves to the green chloride: " + vat.solution().solutes().asMap());
        ItemStack salt = FluidItems.crystals(IntegrationGameTests.mix(FluidSubstances.CUPRIC_CHLORIDE, 1.2));

        // Reactor over a campfire; hydrogen chloride comes in by the pipe at its side, the product leaves by the pipe on top into a gas holder.
        BlockPos reactorPos = new BlockPos(2, 3, 2);
        BlockPos inlet = reactorPos.west();
        BlockPos source = inlet.west();
        BlockPos holderPos = reactorPos.above(2);
        helper.setBlock(reactorPos.below(), Blocks.CAMPFIRE);
        helper.setBlock(reactorPos, LateChemModule.DEACON_REACTOR.get());
        helper.setBlock(inlet, FluidModule.GAS_PIPE.get());
        helper.setBlock(reactorPos.above(), FluidModule.GAS_PIPE.get());
        helper.setBlock(holderPos, FluidModule.GAS_HOLDER.get());
        DeaconReactorBlockEntity reactor = helper.getBlockEntity(reactorPos);
        com.trtr.fluid.GasHolderBlockEntity holder = helper.getBlockEntity(holderPos);
        helper.assertTrue(reactor instanceof com.trtr.fluid.GasReceiver, "The reactor takes gas from the gas line");

        // Cold and empty: the acid gas goes straight through to the holder.
        Atmosphere.release(level, helper.absolutePos(source), FluidSubstances.HYDROCHLORIC_ACID, 4);
        helper.assertTrue(near(reactor.hclMol(), 4, 1e-9), "Hydrogen chloride arrives by the pipe: " + reactor.hclMol());
        reactor.stepSecond();
        helper.assertTrue(near(holder.gas().amountOf(FluidSubstances.HYDROCHLORIC_ACID), 4, 1e-9)
                && holder.gas().amountOf(FluidSubstances.CHLORINE) < 1e-12 && reactor.chlorineMade() == 0,
                "No catalyst and no heat: it passes unchanged: " + holder.gas().asMap());

        // Charge the catalyst and let the campfire bring the bed to 700 K.
        helper.assertTrue(use(helper, player, salt, reactorPos).isEmpty() && near(reactor.catalystMol(), 1.2, 1e-9), "Cupric chloride is charged");
        helper.assertFalse(reactor.accepts(new ItemStack(Items.COPPER_INGOT)) || reactor.accepts(FluidItems.crystals(IntegrationGameTests.mix(FluidSubstances.SODIUM_CHLORIDE, 1))),
                "Copper or salt is no catalyst");
        for (int i = 0; i < 400; i++) reactor.stepSecond();
        helper.assertTrue(near(reactor.temperature(), 700, 1) && near(reactor.catalystMol(), 1.2, 1e-9),
                "Over a campfire the bed sits at 700 K: " + reactor.temperature());
        double chlorineBefore = holder.gas().amountOf(FluidSubstances.CHLORINE);
        double acidBefore = holder.gas().amountOf(FluidSubstances.HYDROCHLORIC_ACID);
        double bed = reactor.temperature();
        Atmosphere.release(level, helper.absolutePos(source), FluidSubstances.HYDROCHLORIC_ACID, 4);
        reactor.stepSecond();
        double expected = Deacon.step(Mixture.of(bed, FluidSubstances.HYDROCHLORIC_ACID, 4).plusAll(Deacon.airFor(4, 0)), bed, 1).convertedHcl();
        double chlorine = holder.gas().amountOf(FluidSubstances.CHLORINE) - chlorineBefore;
        double slipped = holder.gas().amountOf(FluidSubstances.HYDROCHLORIC_ACID) - acidBefore;
        helper.assertTrue(near(chlorine, expected / 2, 1e-6) && near(expected / 4, 0.711, 0.005),
                "Seventy-one per cent at 700 K: " + chlorine + " mol of chlorine from 4 of HCl");
        helper.assertTrue(near(slipped, 4 - expected, 1e-6) && slipped > 1, "and the rest of the acid gas comes through: " + slipped);
        helper.assertTrue(near(chlorine * 2 + slipped, 4, 1e-6), "Every chlorine atom is accounted for");
        helper.assertTrue(holder.gas().amountOf(FluidSubstances.NITROGEN) > 3.5 && !holder.gas().contains(TRTRSubstances.WATER),
                "It drew air for the oxygen; the steam stays behind: " + holder.gas().asMap());
        helper.assertTrue(reactor.temperature() > bed, "The reaction warms the bed");

        // Oxygen from the gas line is used before air: less nitrogen, a little more chlorine.
        reactor.setTemperature(700);
        double nitrogenBefore = holder.gas().amountOf(FluidSubstances.NITROGEN);
        chlorineBefore = holder.gas().amountOf(FluidSubstances.CHLORINE);
        Atmosphere.release(level, helper.absolutePos(source), Mixture.of(K, FluidSubstances.HYDROCHLORIC_ACID, 4).plus(TRTRSubstances.OXYGEN, 1));
        helper.assertTrue(near(reactor.oxygenMol(), 1, 1e-9), "Oxygen is taken from the pipe too");
        reactor.stepSecond();
        helper.assertTrue(near(holder.gas().amountOf(FluidSubstances.NITROGEN), nitrogenBefore, 1e-9)
                && holder.gas().amountOf(FluidSubstances.CHLORINE) - chlorineBefore > chlorine + 0.03,
                "Pure oxygen: no nitrogen drawn, better conversion: " + (holder.gas().amountOf(FluidSubstances.CHLORINE) - chlorineBefore));

        // A furnace-hot bed is outside the window: the catalyst boils off and the conversion falls.
        reactor.setTemperature(900);
        chlorineBefore = holder.gas().amountOf(FluidSubstances.CHLORINE);
        Atmosphere.release(level, helper.absolutePos(source), FluidSubstances.HYDROCHLORIC_ACID, 4);
        reactor.stepSecond();
        helper.assertTrue(reactor.catalystMol() < 1.2 - 0.01 && holder.gas().amountOf(FluidSubstances.CHLORINE) - chlorineBefore < 0.55 * 2,
                "At 900 K: catalyst " + reactor.catalystMol() + ", chlorine " + (holder.gas().amountOf(FluidSubstances.CHLORINE) - chlorineBefore));
        // The catalyst comes back out by hand.
        use(helper, player, ItemStack.EMPTY, reactorPos);
        ItemStack back = take(player, FluidModule.CRYSTALS.get());
        helper.assertTrue(Compositions.of(back).amountOf(FluidSubstances.CUPRIC_CHLORIDE) > 1.1 && reactor.catalystMol() == 0, "The catalyst is taken out: " + back);

        // The recipe is its own.
        ItemStack brick = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "refractory_brick")));
        ItemStack pipe = new ItemStack(FluidModule.GAS_PIPE.get());
        ItemStack crafted = IntegrationGameTests.crafted(helper, CraftingInput.of(3, 3, List.of(brick.copy(), brick.copy(), brick.copy(),
                brick.copy(), pipe, brick.copy(), brick.copy(), new ItemStack(Items.IRON_INGOT), brick.copy())), "deacon reactor");
        helper.assertTrue(crafted.is(LateChemModule.DEACON_REACTOR.asItem()), "Bricks, a gas pipe and an iron ingot make the reactor");
        helper.succeed();
    }

    private static void resettle(GameTestHelper helper, BlockPos from, BlockPos to, BlockPos at) {
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            if (helper.getLevel().getBlockEntity(helper.absolutePos(pos)) instanceof com.trtr.electric.ElectricEndpoint endpoint) {
                endpoint.ensureElectricJoined();
                endpoint.refreshElectricLinks();
            }
        }
        helper.assertTrue(com.trtr.electric.ElectricNetwork.settle(helper.getLevel(), helper.absolutePos(at)) != null, "An electric network at " + at);
    }

    /**
     * 槽压 = 分解电压 + 溶液电阻上的压降：六只电解水槽串成一组，小电流时每只 1.6 V 出头，调到 1000 A 是表里的 2.0 V；
     * 碱液稀了压降大到母线带不动，降一档电流又转起来。压降变成电解液的热：浓碱液满电流高出 40 K，稀的烧开。
     */
    @GameTest(template = "empty")
    public static void cellVoltageFollowsCurrentDensityAndElectrolyteStrength(GameTestHelper helper) {
        Electrolysis.Process water = Electrolysis.Process.WATER_SPLITTING;
        List<CellBlockEntity> cells = new java.util.ArrayList<>();
        List<VesselBlockEntity> vats = new java.util.ArrayList<>();
        Solution strong = Solution.of(1000, FluidSubstances.POTASSIUM_HYDROXIDE, 6.5);
        helper.assertTrue(CellVoltage.carrier(water, strong) >= 5, "Lye of reference strength");
        for (int x = 1; x <= 6; x++) {
            helper.setBlock(new BlockPos(x, 2, 2), FluidModule.block(VesselKind.STONEWARE_VAT));
            VesselBlockEntity vat = helper.getBlockEntity(new BlockPos(x, 2, 2));
            vat.setSolution(strong);
            vats.add(vat);
            helper.setBlock(new BlockPos(x, 3, 2), ElectricModule.WATER_ELECTROLYSER.get());
            cells.add(helper.getBlockEntity(new BlockPos(x, 3, 2)));
        }
        BlockPos batteryPos = new BlockPos(1, 3, 3);
        helper.setBlock(batteryPos, ElectricModule.LEAD_ACID_BATTERY.get());
        com.trtr.electric.BatteryBlockEntity battery = helper.getBlockEntity(batteryPos);
        battery.fill();
        battery.setStoredJoules(com.trtr.process.ElectricSources.LEAD_ACID_JOULES);
        BlockPos from = new BlockPos(0, 1, 0);
        BlockPos to = new BlockPos(8, 5, 8);
        BlockPos at = new BlockPos(1, 3, 2);
        CellBlockEntity cell = cells.getFirst();

        resettle(helper, from, to, at);
        helper.assertTrue(cell.groupSize() == 6 && near(cell.groupCells().stackVolts(), 6 * 1.604, 1e-6) && cell.groupCells().runs(),
                "Six cells at 10 A: 1.604 V each, " + cell.groupCells().stackVolts() + " V in all");
        helper.assertTrue(near(cell.cellAmperes(), 10, 1e-6), "The battery drives them at the rated 10 A: " + cell.cellAmperes());
        for (CellBlockEntity each : cells) each.setRating(4);
        resettle(helper, from, to, at);
        helper.assertTrue(near(cell.blockVolts(), water.cellVolts(), 1e-6) && near(cell.groupCells().stackVolts(), 12.0, 1e-6),
                "At 1000 A in strong lye the cell voltage is the table's 2.0 V: " + cell.blockVolts());

        // Weak lye: the same six cells at 1000 A would need more than the bus has.
        Solution weak = Solution.of(3000, FluidSubstances.POTASSIUM_HYDROXIDE, 0.31);
        for (VesselBlockEntity vat : vats) vat.setSolution(weak);
        double molar = CellVoltage.carrier(water, weak);
        helper.assertTrue(molar >= Electrolysis.MIN_LYE && molar < 0.11, "Barely lye at all: " + molar + " mol/L");
        resettle(helper, from, to, at);
        double each1000 = CellVoltage.volts(water, 1000, molar);
        helper.assertTrue(near(cell.blockVolts(), each1000, 1e-6) && each1000 > 19 && !cell.groupCells().runs() && cell.cellAmperes() == 0,
                "In weak lye each cell wants " + each1000 + " V at 1000 A: six do not run on 110 V");
        for (CellBlockEntity each : cells) each.setRating(2);
        resettle(helper, from, to, at);
        helper.assertTrue(cell.groupCells().runs() && near(cell.blockVolts(), CellVoltage.volts(water, 100, molar), 1e-3) && cell.blockVolts() < 4,
                "Turned down to 100 A the drop is a tenth and they run again: " + cell.blockVolts() + " V each, expected "
                        + CellVoltage.volts(water, 100, molar) + ", stack " + cell.groupCells().stackVolts() + " of " + cell.groupSize());

        // Heat. One cell on strong lye at its full 1000 A settles forty kelvin above the room.
        VesselBlockEntity vat = vats.getFirst();
        vat.setSolution(strong);
        cell.setRating(4);
        for (int i = 0; i < 600; i++) {
            cell.electrolyse(1000, 1);
            vat.stepSecond();
        }
        helper.assertTrue(near(vat.solution().temperatureK(), K + CellVoltage.DESIGN_RISE_K, 1.5),
                "Strong lye at 1000 A runs warm: " + vat.solution().temperatureK() + " K");
        double waterLeft = vat.solution().waterMb();
        helper.assertTrue(waterLeft > 940, "and only electrolysis uses its water: " + waterLeft);
        // Lye a tenth as strong: ten times the heat. It boils, and the water goes far faster than the current splits it.
        vat.setSolution(Solution.of(1000, FluidSubstances.POTASSIUM_HYDROXIDE, 0.55));
        for (int i = 0; i < 300; i++) {
            cell.electrolyse(1000, 1);
            vat.stepSecond();
        }
        double split = 300 * Electrolysis.electronMol(1000, 1) / 2 * Electrolysis.WATER_MB_PER_MOL;
        helper.assertTrue(near(vat.solution().temperatureK(), com.trtr.process.Solutions.BOILING_K, 0.5 + 12)
                && 1000 - vat.solution().waterMb() > 10 * split,
                "Weak lye at 1000 A boils: " + vat.solution().temperatureK() + " K, " + (1000 - vat.solution().waterMb()) + " mB gone against " + split + " split");
        helper.assertTrue(near(vat.solution().solutes().amountOf(FluidSubstances.POTASSIUM_HYDROXIDE), 0.55, 1e-9), "The potash stays in the vat");
        // At the lowest rating the same weak lye stays cold.
        vat.setSolution(Solution.of(1000, FluidSubstances.POTASSIUM_HYDROXIDE, 0.55));
        cell.setRating(0);
        for (int i = 0; i < 300; i++) {
            cell.electrolyse(10, 1);
            vat.stepSecond();
        }
        helper.assertTrue(vat.solution().temperatureK() < K + 0.1, "Ten amperes do not warm it: " + vat.solution().temperatureK());
        helper.succeed();
    }

    /** An obsidian box with a hollow of size^3 whose lowest inner corner is at corner. */
    private static void obsidianRoom(GameTestHelper helper, BlockPos corner, int size) {
        for (BlockPos pos : BlockPos.betweenClosed(corner.offset(-1, -1, -1), corner.offset(size, size, size))) {
            boolean inside = pos.getX() >= corner.getX() && pos.getX() < corner.getX() + size && pos.getY() >= corner.getY()
                    && pos.getY() < corner.getY() + size && pos.getZ() >= corner.getZ() && pos.getZ() < corner.getZ() + size;
            helper.setBlock(pos, inside ? Blocks.AIR : Blocks.OBSIDIAN);
        }
    }

    /** 密闭的屋里氢气积到 4% 以上遇明火就炸；不到下限、太浓（75% 以上）或没有火都不炸。 */
    @GameTest(template = "empty")
    public static void hydrogenAndAirExplodeInAnEnclosedRoom(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos corner = new BlockPos(2, 3, 2);
        obsidianRoom(helper, corner, 3);
        BlockPos middle = corner.offset(1, 1, 1);
        BlockPos seed = helper.absolutePos(middle);
        int cells = 27;
        // Sixty moles in twenty-seven blocks of air: 5.6%, inside the limits, but nothing to light it.
        Atmosphere.release(level, seed, TRTRSubstances.HYDROGEN, 60);
        helper.assertTrue(Atmosphere.inSealedPocket(level, seed) && near(Atmosphere.amountIn(level, seed, TRTRSubstances.HYDROGEN), 60, 1e-9),
                "The room holds the hydrogen");
        helper.assertTrue(LateHazards.hydrogenExplosive(LateHazards.hydrogenFraction(60, cells)), "5.6% is explosive");
        helper.assertTrue(HazardEvents.igniteHydrogen(level) == 0 && near(Atmosphere.amountIn(level, seed, TRTRSubstances.HYDROGEN), 60, 1e-9),
                "No flame, no explosion");
        // A torch, but too little gas (take all but ten moles out: under 1%).
        Atmosphere.take(level, seed, TRTRSubstances.HYDROGEN, 50);
        helper.setBlock(corner, Blocks.TORCH);
        helper.assertTrue(HazardEvents.igniteHydrogen(level) == 0 && helper.getBlockState(corner).is(Blocks.TORCH),
                "Below four per cent a torch does nothing");
        // Too rich: 80% hydrogen has not the air to burn.
        Atmosphere.release(level, seed, TRTRSubstances.HYDROGEN, 0.8 * 40 * 26 - 10);
        Atmosphere.rescan(level);
        int torchRoom = 26; // the torch stands in one of the cells, which stays a cell (torches do not stop gas)
        helper.assertTrue(HazardEvents.igniteHydrogen(level) == 0, "Above seventy-five per cent it does not explode either");
        // Back inside the limits with the torch burning: it goes.
        double all = Atmosphere.amountIn(level, seed, TRTRSubstances.HYDROGEN);
        Atmosphere.take(level, seed, TRTRSubstances.HYDROGEN, all - 100);
        var pig = helper.spawn(net.minecraft.world.entity.EntityType.PIG, middle);
        float health = pig.getHealth();
        helper.assertTrue(HazardEvents.igniteHydrogen(level) == 1, "Nine per cent and a torch: explosion (cells " + torchRoom + ")");
        helper.assertTrue(Atmosphere.amountIn(level, seed, TRTRSubstances.HYDROGEN) < 1e-6, "The hydrogen is burnt");
        helper.assertTrue(!helper.getBlockState(corner).is(Blocks.TORCH), "The blast took the torch");
        helper.assertTrue(pig.getHealth() < health || !pig.isAlive(), "and what was in the room was hurt: " + pig.getHealth());
        helper.assertTrue(helper.getBlockState(corner.offset(-1, 0, 0)).is(Blocks.OBSIDIAN), "Obsidian walls hold");
        helper.assertTrue(HazardEvents.igniteHydrogen(level) == 0, "Once");
        pig.discard();
        helper.succeed();
    }

    /** 钠掉进水里就炸，放出氢；干地上的钠没事。投进盛水的容器同样炸，烧碱留在容器里。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void sodiumExplodesOnWater(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer player = player(helper);
        // A pool one block deep in an obsidian basin, and a dry obsidian slab beside it.
        BlockPos pool = new BlockPos(2, 2, 2);
        for (BlockPos pos : BlockPos.betweenClosed(pool.offset(-1, -1, -1), pool.offset(1, 0, 1))) helper.setBlock(pos, Blocks.OBSIDIAN);
        helper.setBlock(pool, Blocks.WATER);
        // The dry piece lies in an obsidian cell (walls and roof), out of sight of the blasts.
        BlockPos dry = new BlockPos(6, 2, 6);
        for (BlockPos pos : BlockPos.betweenClosed(dry.offset(-1, -1, -1), dry.offset(1, 1, 1))) helper.setBlock(pos, Blocks.OBSIDIAN);
        helper.setBlock(dry, Blocks.AIR);
        ItemStack sodium = ElectricModule.metal(IntegrationGameTests.mix(ElectricSubstances.SODIUM, 4.0));
        helper.assertTrue(near(HazardEvents.sodiumIn(sodium), 4, 1e-9) && HazardEvents.sodiumIn(new ItemStack(Items.IRON_INGOT)) == 0, "Four moles of sodium");
        var wet = new net.minecraft.world.entity.item.ItemEntity(level, helper.absoluteVec(Vec3.atCenterOf(pool)).x, helper.absoluteVec(Vec3.atCenterOf(pool)).y,
                helper.absoluteVec(Vec3.atCenterOf(pool)).z, sodium.copy());
        wet.setDeltaMovement(Vec3.ZERO);
        level.addFreshEntity(wet);
        var kept = new net.minecraft.world.entity.item.ItemEntity(level, helper.absoluteVec(Vec3.atCenterOf(dry)).x, helper.absoluteVec(Vec3.atCenterOf(dry)).y,
                helper.absoluteVec(Vec3.atCenterOf(dry)).z, sodium.copy());
        kept.setDeltaMovement(Vec3.ZERO);
        level.addFreshEntity(kept);

        // The vat: sodium by hand into two litres of water.
        BlockPos vatPos = new BlockPos(6, 2, 2);
        helper.setBlock(vatPos.below(), Blocks.OBSIDIAN);
        helper.setBlock(vatPos, FluidModule.block(VesselKind.STONEWARE_VAT));
        VesselBlockEntity vat = helper.getBlockEntity(vatPos);
        vat.fill(Solution.water(2000));
        ItemStack held = sodium.copy();
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos vatAbs = helper.absolutePos(vatPos);
        var click = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, vatAbs,
                new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(vatAbs), net.minecraft.core.Direction.UP, vatAbs, false));
        HazardEvents.onUseOnVessel(click);
        helper.assertTrue(click.isCanceled() && player.getMainHandItem().isEmpty(), "The sodium went in and the vat's own handling was skipped");
        if (helper.getLevel().getBlockEntity(vatAbs) instanceof VesselBlockEntity after) {
            helper.assertTrue(near(after.solution().solutes().amountOf(FluidSubstances.SODIUM_HYDROXIDE), 4, 1e-6)
                    && near(after.solution().waterMb(), 2000 - 4 * Solution.WATER_MOLAR_MASS, 1e-6), "Lye is left in what is left of the vat");
        }
        helper.assertTrue(Atmosphere.concentration(level, vatAbs.above(), TRTRSubstances.HYDROGEN) > 0, "Hydrogen came off the vat");
        // A sealed wax jar of plain iron does nothing.
        ItemStack iron = new ItemStack(Items.IRON_INGOT);
        var harmless = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, vatAbs,
                new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(vatAbs), net.minecraft.core.Direction.UP, vatAbs, false));
        player.setItemInHand(InteractionHand.MAIN_HAND, iron);
        HazardEvents.onUseOnVessel(harmless);
        helper.assertTrue(!harmless.isCanceled(), "Other things are left to the vat");

        helper.succeedWhen(() -> {
            helper.assertTrue(!wet.isAlive(), "The sodium in the pool is gone");
            helper.assertTrue(kept.isAlive() && near(HazardEvents.sodiumIn(kept.getItem()), 4, 1e-9), "The sodium on dry stone is still there");
            helper.assertTrue(Atmosphere.concentration(level, helper.absolutePos(pool.above()), TRTRSubstances.HYDROGEN) > 0, "Hydrogen over the pool");
        });
    }

    /** 二氧化氮：吸的时候不疼，六个游戏小时后才发作，按吸进去的剂量一点点结算。 */
    @GameTest(template = "empty")
    public static void nitrogenDioxideDamageComesHoursLater(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer player = player(helper);
        BlockPos corner = new BlockPos(2, 3, 2);
        obsidianRoom(helper, corner, 3);
        BlockPos floor = helper.absolutePos(corner.offset(1, 0, 1));
        // Brown fumes from a nitric still gone wrong: two moles in a small closed room.
        Atmosphere.release(level, floor, LateChemSubstances.NITROGEN_DIOXIDE, 2);
        player.setPos(floor.getX() + 0.5, floor.getY(), floor.getZ() + 0.5);
        double breathed = Atmosphere.concentration(level, BlockPos.containing(player.getEyePosition()), LateChemSubstances.NITROGEN_DIOXIDE);
        helper.assertTrue(breathed >= LateHazards.NO2_NOTICE, "The air at head height is brown: " + breathed + " mol per block");
        double rate = LateHazards.nitrousDose(breathed, 0);
        long start = 100_000;
        float felt = 0;
        for (int second = 0; second < 30; second++) felt += HazardEvents.breathe(level, player, start + second * 20L);
        helper.assertTrue(felt == 0, "Half a minute in the fumes and nothing is felt");
        LateHazards.Lungs lungs = HazardEvents.lungs(player);
        helper.assertTrue(near(lungs.latent(), 30 * rate, 1e-6) && lungs.dueTick() == start + LateHazards.NO2_LATENCY_TICKS && lungs.active() == 0,
                "The dose is on record: " + lungs);
        // Out into clean air: still nothing, for hours.
        player.setPos(floor.getX() + 0.5, floor.getY() + 20, floor.getZ() + 0.5);
        for (long tick = start + 600; tick < start + LateHazards.NO2_LATENCY_TICKS; tick += 600) felt += HazardEvents.breathe(level, player, tick);
        helper.assertTrue(felt == 0 && near(HazardEvents.lungs(player).latent(), 30 * rate, 1e-6), "Nothing for six hours");
        // Then the lungs fill.
        float damage = 0;
        int seconds = 0;
        for (long tick = start + LateHazards.NO2_LATENCY_TICKS; !HazardEvents.lungs(player).clear() && seconds < 4000; tick += 20, seconds++) {
            damage += HazardEvents.breathe(level, player, tick);
        }
        helper.assertTrue(near(damage, 30 * rate * LateHazards.NO2_DAMAGE_PER_DOSE, 1e-3) && damage >= 1.5,
                "Then it comes, " + damage + " in all over " + seconds + " s");
        helper.assertTrue(HazardEvents.lungs(player).clear() && HazardEvents.breathe(level, player, start + 20_000) == 0, "and it is over");
        helper.succeed();
    }

    /** 吸收塔：同样的三氧化硫，淋 98% 的浓酸全收下，淋清水一半成酸雾从塔顶跑掉。 */
    @GameTest(template = "empty")
    public static void sulfurTrioxideInWaterIsLostAsAcidMist(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos waterPos = new BlockPos(2, 2, 2);
        BlockPos acidPos = new BlockPos(6, 2, 6);
        helper.setBlock(waterPos, FluidModule.block(VesselKind.ABSORPTION_TOWER));
        helper.setBlock(acidPos, FluidModule.block(VesselKind.ABSORPTION_TOWER));
        VesselBlockEntity water = helper.getBlockEntity(waterPos);
        VesselBlockEntity acid = helper.getBlockEntity(acidPos);
        water.fill(Solution.water(800));
        acid.setSolution(Solution.of(36, FluidSubstances.SULFURIC_ACID, 18));
        helper.assertTrue(near(acid.solution().massFraction(FluidSubstances.SULFURIC_ACID), 0.98, 1e-3), "Oil of vitriol, 98%");
        double reach = com.trtr.process.Absorption.fraction(1);
        water.acceptGas(IntegrationGameTests.mix(FluidSubstances.SULFUR_TRIOXIDE, 1.0));
        acid.acceptGas(IntegrationGameTests.mix(FluidSubstances.SULFUR_TRIOXIDE, 1.0));
        water.stepSecond();
        acid.stepSecond();
        double inWater = water.solution().solutes().amountOf(FluidSubstances.SULFURIC_ACID);
        double inAcid = acid.solution().solutes().amountOf(FluidSubstances.SULFURIC_ACID) - 18;
        helper.assertTrue(near(inWater, reach * (1 - LateHazards.MIST_IN_WATER), 1e-6), "Water keeps half of what one segment reaches: " + inWater);
        helper.assertTrue(near(inAcid, reach, 0.002) && inAcid > 1.9 * inWater, "Strong acid keeps it all: " + inAcid);
        double overWater = Atmosphere.concentration(level, helper.absolutePos(waterPos.above()), FluidSubstances.SULFUR_TRIOXIDE);
        double overAcid = Atmosphere.concentration(level, helper.absolutePos(acidPos.above()), FluidSubstances.SULFUR_TRIOXIDE);
        helper.assertTrue(overWater > overAcid * 1.25 && overAcid > 0, "More goes up from the water tower: " + overWater + " against " + overAcid);
        helper.succeed();
    }
}
