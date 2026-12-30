package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.Heat;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.LimeChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.electric.ElectricModule;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.ironworks.CokeOvenBlockEntity;
import com.trtr.ironworks.IronworksModule;
import com.trtr.lime.LimeModule;
import com.trtr.multiblock.MasonryTags;
import com.trtr.process.Coking;
import com.trtr.process.Plating;
import com.trtr.synthesis.AmmoniaBurnerBlockEntity;
import com.trtr.synthesis.PlatinumGauzeRecipe;
import com.trtr.synthesis.SynthesisModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 跨模块接线测试（docs/030 集成待办）。每条测试证明一处交接：上一个模块的产物，下一个模块真的收。
 * 只用各模块的公共接口和真实方块；炉窑用 stepSecond 推进。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class IntegrationGameTests {
    private static final double K = Heat.AMBIENT_K;

    static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "integration-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8;
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(new BlockPos(4, 1, 0)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    static void use(GameTestHelper helper, FakePlayer player, ItemStack held, BlockPos relative) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos pos = helper.absolutePos(relative);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        BlockState state = helper.getBlockState(relative);
        var result = state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        if (result == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            state.useWithoutItem(helper.getLevel(), player, hit);
        }
    }

    static int count(FakePlayer player, Item item) {
        int total = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(item)) total += stack.getCount();
        }
        return total;
    }

    static List<ItemStack> findAll(FakePlayer player, Item item) {
        List<ItemStack> found = new ArrayList<>();
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(item)) found.add(player.getInventory().getItem(slot));
        }
        return found;
    }

    static Mixture mix(Object... parts) {
        Mixture mixture = Mixture.empty(K);
        for (int i = 0; i < parts.length; i += 2) {
            mixture = mixture.plus((Substance) parts[i], ((Number) parts[i + 1]).doubleValue());
        }
        return mixture;
    }

    static boolean near(double actual, double expected, double tolerance) {
        return Math.abs(actual - expected) <= tolerance;
    }

    /** The one crafting recipe a grid matches; fails the test when none or several do. */
    static RecipeHolder<CraftingRecipe> craft(GameTestHelper helper, CraftingInput input, String what) {
        List<RecipeHolder<CraftingRecipe>> matches = helper.getLevel().getRecipeManager()
                .getAllRecipesFor(RecipeType.CRAFTING).stream().filter(recipe -> recipe.value().matches(input, helper.getLevel())).toList();
        helper.assertTrue(matches.size() == 1, what + ": exactly one recipe, got " + matches.stream().map(r -> r.id().toString()).toList());
        return matches.getFirst();
    }

    static ItemStack crafted(GameTestHelper helper, CraftingInput input, String what) {
        return craft(helper, input, what).value().assemble(input, helper.getLevel().registryAccess());
    }

    static boolean registered(String id) {
        return BuiltInRegistries.ITEM.containsKey(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, id));
    }

    static void clearAbove(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 5, 0), new BlockPos(8, 15, 8))) {
            if (!helper.getBlockState(pos).isAir()) helper.setBlock(pos, Blocks.AIR);
        }
    }

    // ---- wiring

    /** 皮风箱只认 BlastTarget：坩埚炉、锻炉、石灰窑、水煤气发生炉都由风箱方块自己鼓风，没有模块再拦截事件。 */
    @GameTest(template = "empty")
    public static void oneBellowsBlowsEveryBlastTarget(GameTestHelper helper) {
        FakePlayer player = player(helper);
        List<net.minecraft.world.level.block.Block> targets = List.of(TRTRBlocks.CRUCIBLE_FURNACE.get(), com.trtr.forge.ForgeModule.FORGE_HEARTH.get(),
                LimeModule.KILN_HEARTH.get(), SynthesisModule.GAS_PRODUCER.get(), com.trtr.bloomery.BloomeryModule.TUYERE.get(),
                com.trtr.leadsilver.LeadSilverModule.CUPELLATION_HEARTH.get());
        int x = 0;
        for (net.minecraft.world.level.block.Block block : targets) {
            BlockPos target = x <= 8 ? new BlockPos(x, 1, 3) : new BlockPos(x - 10, 1, 6);
            BlockPos bellows = target.south();
            x += 2;
            helper.setBlock(target, block);
            helper.setBlock(bellows, TRTRBlocks.BELLOWS.get().defaultBlockState()
                    .setValue(com.trtr.block.BellowsBlock.FACING, Direction.NORTH));
            helper.assertTrue(helper.getBlockEntity(target) instanceof com.trtr.forge.BlastTarget, block + " is a blast target");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            BlockPos absolute = helper.absolutePos(bellows);
            BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absolute), Direction.UP, absolute, false);
            var event = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, absolute, hit);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
            helper.assertTrue(!event.isCanceled(), "Nothing intercepts the bellows at " + block);
            helper.getBlockState(bellows).useWithoutItem(helper.getLevel(), player, hit);
        }
        com.trtr.block.entity.CrucibleFurnaceBlockEntity crucible = helper.getBlockEntity(new BlockPos(0, 1, 3));
        com.trtr.forge.ForgeHearthBlockEntity hearth = helper.getBlockEntity(new BlockPos(2, 1, 3));
        com.trtr.lime.KilnHearthBlockEntity kiln = helper.getBlockEntity(new BlockPos(4, 1, 3));
        helper.assertTrue(crucible.blastSeconds() == 5, "Crucible furnace: five seconds of blast");
        helper.assertTrue(hearth.blastSeconds() == 5, "Forge hearth: five seconds of blast");
        com.trtr.leadsilver.CupellationHearthBlockEntity cupel = helper.getBlockEntity(new BlockPos(0, 1, 6));
        helper.assertTrue(cupel.furnace().blastSeconds() == 5, "Cupellation hearth (generic furnace model): five seconds of blast");
        helper.assertTrue(kiln.furnace().blastSeconds() == 0, "A kiln hearth with no kiln built round it refuses the blast");
        helper.succeed();
    }

    /** 流体泵是机械网络的负载：手摇曲柄接在泵侧面，泵就按网络给的比例抽液；没人摇就停。 */
    @GameTest(template = "empty")
    public static void theFluidPumpRunsOffTheMechanicalNetwork(GameTestHelper helper) {
        BlockPos pumpPos = new BlockPos(2, 2, 2);
        BlockPos crankPos = new BlockPos(3, 2, 2);
        helper.setBlock(pumpPos.below(), FluidModule.block(VesselKind.WOODEN_BUCKET));
        helper.setBlock(pumpPos, FluidModule.PUMP.get().defaultBlockState().setValue(com.trtr.fluid.PumpBlock.FACING, Direction.UP));
        helper.setBlock(pumpPos.above(), FluidModule.block(VesselKind.STONEWARE_VAT));
        helper.setBlock(crankPos.below(), Blocks.STONE);
        helper.setBlock(crankPos, com.trtr.power.PowerModule.HAND_CRANK.get());
        VesselBlockEntity low = helper.getBlockEntity(pumpPos.below());
        VesselBlockEntity high = helper.getBlockEntity(pumpPos.above());
        com.trtr.fluid.PumpBlockEntity pump = helper.getBlockEntity(pumpPos);
        com.trtr.power.SourceBlockEntity crank = helper.getBlockEntity(crankPos);
        helper.assertTrue(crank.ensureJoined() && pump.ensureJoined(), "Both join the mechanical network");
        crank.rejoinNetwork();
        helper.assertTrue(pump.networkComponent().size() == 2, "Crank and pump are one network: " + pump.networkComponent().size());
        low.fill(com.trtr.chem.Solution.water(1000));
        FakePlayer player = player(helper);

        var idle = com.trtr.power.MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(pumpPos));
        helper.assertTrue(near(idle.ratedDemand(), 200, 1e-9) && idle.supply() == 0, "The pump asks the network for 200 W");
        low.stepSecond();
        helper.assertTrue(high.volumeMb() == 0, "Nobody at the crank: nothing is pumped");

        use(helper, player, ItemStack.EMPTY, crankPos);
        var turning = com.trtr.power.MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(pumpPos));
        helper.assertTrue(near(turning.supply(), com.trtr.process.MechanicalPower.CRANK_WATTS, 1e-9) && near(turning.ratio(), 75.0 / 200, 1e-9),
                "75 W against 200 W: " + turning.ratio());
        helper.assertTrue(near(pump.activeRatio(), turning.ratio(), 1e-9), "The pump runs at the network's ratio");
        low.stepSecond();
        helper.assertTrue(near(high.volumeMb(), 100 * turning.ratio(), 1e-6), "37.5 mB lifted in a second: " + high.volumeMb());
        helper.assertTrue(near(low.volumeMb() + high.volumeMb(), 1000, 1e-6), "Liquid is conserved");
        helper.succeed();
    }

    /** 湿法选矿设备要水：没水不转也不占功率；旁边的容器每份料用掉 50 mB；挨着水方块不计量。（磁选机接电网见 ElectricGameTests.magneticSeparatorRunsOffTheGrid。） */
    @GameTest(template = "empty")
    public static void wetDressingMachinesNeedWater(GameTestHelper helper) {
        BlockPos buddlePos = new BlockPos(2, 1, 2);
        helper.setBlock(buddlePos, com.trtr.dressing.DressingModule.BUDDLE.get());
        com.trtr.dressing.DressingMachineBlockEntity buddle = helper.getBlockEntity(buddlePos);
        ItemStack ore = com.trtr.dressing.Grains.product(TRTRItems.CRUSHED_ORE.get(), mix(com.trtr.chem.BronzeSubstances.CASSITERITE, 2, TRTRSubstances.SILICA, 12),
                com.trtr.process.GrainSize.MEDIUM);
        ore.setCount(2);
        helper.assertTrue(buddle.wet() && buddle.insert(ore.copy()) == 2, "The buddle takes crushed ore");
        helper.assertTrue(!buddle.hasWater() && buddle.demandWatts() == 0, "Dry: it does not turn and takes no power");
        PowerSettlementFeed.run(buddle, 8);
        helper.assertTrue(buddle.output().isEmpty() && buddle.input().getCount() == 2, "Nothing is washed without water");

        BlockPos tubPos = buddlePos.east();
        helper.setBlock(tubPos, FluidModule.block(VesselKind.LARGE_BARREL));
        VesselBlockEntity tub = helper.getBlockEntity(tubPos);
        tub.fill(com.trtr.chem.Solution.water(120));
        helper.assertTrue(buddle.hasWater() && buddle.demandWatts() == 200, "A tub of water beside it: 200 W");
        PowerSettlementFeed.run(buddle, 4);
        helper.assertTrue(buddle.input().getCount() == 1 && !buddle.output().isEmpty(), "One portion washed");
        helper.assertTrue(near(tub.volumeMb(), 120 - com.trtr.dressing.DressingMachineBlockEntity.WET_WATER_MB, 1e-6), "It took 50 mB from the tub");
        PowerSettlementFeed.run(buddle, 4);
        helper.assertTrue(buddle.input().isEmpty() && near(tub.volumeMb(), 20, 1e-6), "The second portion takes the next 50 mB");
        helper.assertTrue(!buddle.hasWater(), "20 mB is not enough for another");

        // Standing beside open water it never runs short. Crushers are dry and never ask.
        helper.setBlock(tubPos, Blocks.AIR);
        helper.setBlock(buddlePos.west(), Blocks.WATER);
        helper.assertTrue(buddle.hasWater(), "Open water beside the machine");
        BlockPos crusherPos = new BlockPos(6, 1, 6);
        helper.setBlock(crusherPos, com.trtr.dressing.DressingModule.EDGE_RUNNER_MILL.get());
        com.trtr.dressing.DressingMachineBlockEntity runner = helper.getBlockEntity(crusherPos);
        helper.assertTrue(!runner.wet() && runner.hasWater(), "Crushing is dry work");
        helper.setBlock(buddlePos.west(), Blocks.AIR);

        helper.succeed();
    }

    /** Feeds a mechanical load full power for a number of seconds, as its network would. */
    static final class PowerSettlementFeed {
        static void run(com.trtr.power.MechanicalBlockEntity machine, int seconds) {
            for (int i = 0; i < seconds; i++) machine.settled(new com.trtr.network.PowerSettlement.Result(10_000, 3_000, 3_000, 0, 1));
        }
    }

    /**
     * 合金钢锭 → 锻炉里成条料（成分带着）→ 工具头 → 组装：硬度有合金项，铬钢油淬就淬透。
     * 高速钢的凿头装进机床当刀，切削快三倍。
     */
    @GameTest(template = "empty")
    public static void alloySteelIngotsForgeIntoToolsAndCutters(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos hearthPos = new BlockPos(2, 1, 2);
        helper.setBlock(hearthPos, com.trtr.forge.ForgeModule.FORGE_HEARTH.get());
        com.trtr.forge.ForgeHearthBlockEntity hearth = helper.getBlockEntity(hearthPos);
        Mixture chrome = com.trtr.chem.IronProperties.withCarbonPercent(mix(TRTRSubstances.IRON, 9.8, ElectricSubstances.CHROMIUM, 0.2), 0.8);
        Mixture plain = com.trtr.chem.IronProperties.withCarbonPercent(mix(TRTRSubstances.IRON, 10), 0.8);
        helper.assertTrue(com.trtr.chem.AlloySteel.isAlloySteel(chrome) && !com.trtr.chem.AlloySteel.isAlloySteel(plain), "2% chromium is an alloy steel");
        use(helper, player, Compositions.with(SynthesisModule.ALLOY_STEEL_INGOT.get(), chrome), hearthPos);
        helper.assertTrue(player.getMainHandItem().isEmpty() && !hearth.isEmpty(), "The forge hearth takes the alloy steel ingot");
        ItemStack bar = hearth.take(hearth.hottestSlot());
        helper.assertTrue(com.trtr.forge.Workpieces.isBar(bar), "In the hearth it is a bar like any other");
        helper.assertTrue(near(com.trtr.chem.AlloySteel.chromium(Compositions.of(bar)), com.trtr.chem.AlloySteel.chromium(chrome), 0.05),
                "The chromium is still in it: " + Compositions.of(bar).asMap());
        helper.assertTrue(near(com.trtr.forge.Workpieces.carbon(bar).surface(), 0.8, 0.02), "And the carbon: " + com.trtr.forge.Workpieces.carbon(bar).surface());

        // Forged to a pickaxe head and oil-quenched: chromium steel hardens through in oil, plain steel does not.
        ItemStack head = com.trtr.forge.Workpieces.convert(bar, com.trtr.forge.ToolKind.PICKAXE.head(), 1);
        ItemStack plainHead = com.trtr.forge.Workpieces.convert(com.trtr.forge.Workpieces.barOf(plain), com.trtr.forge.ToolKind.PICKAXE.head(), 1);
        var oil = new com.trtr.chem.IronProperties.Treatment(com.trtr.chem.IronProperties.Quench.OIL, 500);
        var water = new com.trtr.chem.IronProperties.Treatment(com.trtr.chem.IronProperties.Quench.WATER, 500);
        com.trtr.forge.Workpieces.setTreatment(head, oil);
        com.trtr.forge.Workpieces.setTreatment(plainHead, oil);
        double alloyHard = com.trtr.forge.Workpieces.hardness(head);
        double plainHard = com.trtr.forge.Workpieces.hardness(plainHead);
        com.trtr.forge.Workpieces.setTreatment(plainHead, water);
        double plainWater = com.trtr.forge.Workpieces.hardness(plainHead);
        helper.assertTrue(near(alloyHard, plainWater + com.trtr.chem.AlloySteel.CR_HARDNESS, 0.05) && alloyHard > plainHard + 0.3,
                "Oil-quenched chromium steel is as hard as water-quenched plain steel, plus 0.3: " + alloyHard + " / " + plainWater + " / " + plainHard);
        helper.assertTrue(near(alloyHard, com.trtr.chem.AlloySteel.hardness(Compositions.of(head), oil, 0), 0.05), "The forge agrees with chem.AlloySteel");
        // Assembled: the tool carries the alloy, and its hardness is what the mining rules read.
        ItemStack pick = com.trtr.forge.IronToolAssemblyRecipe.finish(new ItemStack(com.trtr.forge.ToolKind.PICKAXE.tool()), head);
        helper.assertTrue(near(com.trtr.forge.Workpieces.hardness(pick), alloyHard, 1e-9) && pick.getMaxDamage() > 0,
                "The assembled pickaxe keeps the alloy's hardness");
        helper.assertTrue(near(com.trtr.mining.RockHardness.ofTool(pick), alloyHard, 1e-9), "Mining reads the same hardness");

        // A high-speed steel chisel head is the lathe's cutter: three times the cutting speed.
        Mixture highSpeed = com.trtr.chem.IronProperties.withCarbonPercent(mix(TRTRSubstances.IRON, 8.0, com.trtr.chem.SynthesisSubstances.TUNGSTEN, 2.0), 0.7);
        helper.assertTrue(com.trtr.chem.AlloySteel.isHighSpeed(highSpeed), "18% tungsten");
        use(helper, player, Compositions.with(SynthesisModule.ALLOY_STEEL_INGOT.get(), highSpeed), hearthPos);
        ItemStack bit = com.trtr.forge.Workpieces.convert(hearth.take(hearth.hottestSlot()), com.trtr.forge.ToolKind.CHISEL.head(), 1);
        BlockPos fast = new BlockPos(5, 1, 2);
        BlockPos slow = new BlockPos(5, 1, 5);
        helper.setBlock(fast, IronworksModule.BORING_MILL.get());
        helper.setBlock(slow, IronworksModule.BORING_MILL.get());
        com.trtr.ironworks.MachineToolBlockEntity fastMill = helper.getBlockEntity(fast);
        com.trtr.ironworks.MachineToolBlockEntity slowMill = helper.getBlockEntity(slow);
        ItemStack plainBit = com.trtr.forge.Workpieces.convert(com.trtr.forge.Workpieces.barOf(plain), com.trtr.forge.ToolKind.CHISEL.head(), 1);
        use(helper, player, bit, fast);
        use(helper, player, plainBit, slow);
        helper.assertTrue(near(fastMill.cuttingSpeed(), 3, 1e-9) && near(slowMill.cuttingSpeed(), 1, 1e-9), "×3 with the high-speed cutter, ×1 with a plain one");
        ItemStack casting = Compositions.with(IronworksModule.ROUGH_CYLINDER.get(), com.trtr.process.Steelmaking.pig(20, 3.5, 2.5, 0, 0.1).atTemperature(K));
        helper.assertTrue(fastMill.insert(casting.copyWithCount(3)) == 3 && slowMill.insert(casting.copyWithCount(3)) == 3, "Three castings each: " + fastMill.result());
        PowerSettlementFeed.run(fastMill, 8);
        PowerSettlementFeed.run(slowMill, 8);
        helper.assertTrue(fastMill.output().getCount() == 3 && slowMill.output().getCount() == 1,
                "In eight seconds: three cylinders bored against one, got " + fastMill.output().getCount() + " and " + slowMill.output().getCount());
        helper.assertTrue(fastMill.output().is(IronworksModule.BORED_CYLINDER.get()), "Bored cylinders");
        helper.succeed();
    }

    /** 电镀过的铁槽：镀层挡得住的内容物不腐蚀槽壁；挡不住的先吃掉镀层。镀层跟着槽子拆装。 */
    @GameTest(template = "empty")
    public static void platedTanksResistWhatTheCoatResists(GameTestHelper helper) {
        BlockPos bathPos = new BlockPos(6, 1, 6);
        helper.setBlock(bathPos, ElectricModule.PLATING_BATH.get());
        com.trtr.electric.CellBlockEntity bath = helper.getBlockEntity(bathPos);
        ItemStack tankItem = new ItemStack(FluidModule.item(VesselKind.IRON_TANK));
        helper.assertTrue(bath.wants(tankItem), "The plating bath takes an iron tank as its workpiece");
        ItemStack galvanised = tankItem.copy();
        galvanised.set(ElectricModule.PLATING.get(), Plating.Metal.ZINC.id()); // what the bath writes when the coat is full

        BlockPos platedPos = new BlockPos(2, 1, 2);
        BlockPos barePos = new BlockPos(4, 1, 2);
        helper.setBlock(platedPos, FluidModule.block(VesselKind.IRON_TANK));
        helper.setBlock(barePos, FluidModule.block(VesselKind.IRON_TANK));
        VesselBlockEntity plated = helper.getBlockEntity(platedPos);
        VesselBlockEntity bare = helper.getBlockEntity(barePos);
        plated.applyComponentsFromItemStack(galvanised);
        helper.assertTrue(plated.plating() == Plating.Metal.ZINC && bare.plating() == null, "The coat goes down with the tank");

        com.trtr.chem.Solution brine = com.trtr.chem.Solution.of(4000, mix(com.trtr.chem.FluidSubstances.SODIUM_CHLORIDE, 8), K);
        plated.setSolution(brine);
        bare.setSolution(brine);
        helper.assertTrue(bare.rating() != com.trtr.process.MaterialCompatibility.Rating.OK
                && plated.rating() == com.trtr.process.MaterialCompatibility.Rating.OK, "Brine rusts bare iron; zinc keeps it off");
        for (int minute = 0; minute < 10; minute++) {
            plated.corrodeMinute();
            bare.corrodeMinute();
        }
        helper.assertTrue(plated.integrity() == com.trtr.process.Corrosion.FULL_INTEGRITY && bare.integrity() < com.trtr.process.Corrosion.FULL_INTEGRITY,
                "Ten minutes of brine: galvanised " + plated.integrity() + ", bare " + bare.integrity());
        helper.assertTrue(plated.solution().suspended().isEmpty() && plated.solution().solutes().amountOf(TRTRSubstances.IRON) == 0,
                "No rust in the galvanised tank's brine");

        // Taken up and put down again the coat is still there.
        var drops = net.minecraft.world.level.block.Block.getDrops(helper.getBlockState(platedPos), helper.getLevel(), helper.absolutePos(platedPos), plated);
        helper.assertTrue(drops.size() == 1 && ElectricModule.plating(drops.getFirst()) == Plating.Metal.ZINC, "The tank drops with its coat: " + drops);

        // Acid goes through zinc: the coat is lost first, then the iron goes.
        com.trtr.chem.Solution acid = com.trtr.chem.Solution.of(4000, mix(com.trtr.chem.FluidSubstances.SULFURIC_ACID, 4), K);
        plated.setSolution(acid);
        helper.assertTrue(!plated.coatHolds(), "Zinc does not stand up to sulfuric acid");
        plated.corrodeMinute();
        helper.assertTrue(plated.plating() == null && plated.integrity() < com.trtr.process.Corrosion.FULL_INTEGRITY, "The coat is eaten and the wall attacked");
        helper.succeed();
    }

    /** 铁刀（钢刀是同一件物品）也是刮刀：刮皮、给原木去皮。 */
    @GameTest(template = "empty")
    public static void ironAndSteelKnivesAreKnives(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ItemStack head = com.trtr.forge.Workpieces.convert(com.trtr.forge.Workpieces.barOf(
                com.trtr.chem.IronProperties.withCarbonPercent(mix(TRTRSubstances.IRON, 10), 0.8)), com.trtr.forge.ToolKind.KNIFE.head(), 1);
        com.trtr.forge.Workpieces.setTreatment(head, new com.trtr.chem.IronProperties.Treatment(com.trtr.chem.IronProperties.Quench.WATER, 500));
        ItemStack steelKnife = com.trtr.forge.IronToolAssemblyRecipe.finish(new ItemStack(com.trtr.forge.ToolKind.KNIFE.tool()), head);
        ItemStack ironKnife = new ItemStack(com.trtr.forge.ToolKind.KNIFE.tool());
        helper.assertTrue(TRTRItems.isKnife(ironKnife) && TRTRItems.isKnife(steelKnife), "Iron and steel knives count as knives");
        helper.assertTrue(!TRTRItems.isKnife(new ItemStack(com.trtr.forge.ToolKind.CHISEL.tool())), "A chisel does not");

        // Scraping a hide: knife in one hand, hide in the other.
        player.setItemInHand(InteractionHand.MAIN_HAND, steelKnife);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(TRTRItems.HIDE.get()));
        var scrape = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(scrape);
        helper.assertTrue(scrape.isCanceled() && count(player, TRTRItems.SCRAPED_HIDE.get()) == 1 && player.getOffhandItem().isEmpty(),
                "The steel knife scrapes a hide");
        player.getCooldowns().removeCooldown(steelKnife.getItem());

        // Peeling a log: two sticks and a stripped log.
        BlockPos logPos = new BlockPos(3, 1, 3);
        helper.setBlock(logPos, Blocks.OAK_LOG);
        BlockPos absolute = helper.absolutePos(logPos);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absolute), Direction.NORTH, absolute, false);
        player.setItemInHand(InteractionHand.MAIN_HAND, ironKnife);
        var peel = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, absolute, hit);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(peel);
        helper.assertTrue(peel.isCanceled() && count(player, Items.STICK) == 2, "The iron knife peels a log into sticks");
        helper.assertBlockPresent(Blocks.STRIPPED_OAK_LOG, logPos);
        helper.succeed();
    }

    /** 坩埚炉的炉况：青铜按含锡量说颜色，铅、锡说是哪种金属的熔液，不再一律是"铜液……亮红"。 */
    @GameTest(template = "empty")
    public static void furnaceStatusNamesTheMeltThatIsInIt(GameTestHelper helper) {
        var copper = com.trtr.block.entity.CrucibleFurnaceBlockEntity.moltenText(mix(TRTRSubstances.COPPER, 20), 2);
        var bronze = com.trtr.block.entity.CrucibleFurnaceBlockEntity.moltenText(mix(TRTRSubstances.COPPER, 18, TRTRSubstances.TIN, 2), 2);
        var lead = com.trtr.block.entity.CrucibleFurnaceBlockEntity.moltenText(mix(com.trtr.chem.FluidSubstances.LEAD, 20), 2);
        var tin = com.trtr.block.entity.CrucibleFurnaceBlockEntity.moltenText(mix(TRTRSubstances.TIN, 20), 2);
        helper.assertTrue(describes(copper, "message.trtr.crucible_molten", "tooltip.trtr.copper.bright"), "Copper: bright red");
        helper.assertTrue(describes(bronze, "message.trtr.crucible_molten", "tooltip.trtr.copper.bronze_golden"), "10% tin bronze: golden, got " + bronze);
        helper.assertTrue(describes(lead, "message.trtr.crucible_molten_other", "substance.trtr.lead"), "Lead is called lead: " + lead);
        helper.assertTrue(describes(tin, "message.trtr.crucible_molten_other", "substance.trtr.tin"), "Tin is called tin: " + tin);

        // In the furnace itself: a crucible of lead reports lead.
        BlockPos pos = new BlockPos(3, 1, 3);
        helper.setBlock(pos, TRTRBlocks.CRUCIBLE_FURNACE.get());
        com.trtr.block.entity.CrucibleFurnaceBlockEntity furnace = helper.getBlockEntity(pos);
        for (int i = 0; i < 8; i++) furnace.addFuel(Heat.Fuel.CHARCOAL);
        furnace.charge(Compositions.with(com.trtr.leadsilver.LeadSilverModule.LEAD_INGOT.get(), mix(com.trtr.chem.FluidSubstances.LEAD, 10)));
        helper.assertTrue(furnace.ignite(), "Lit");
        for (int second = 0; second < 120 && !furnace.crucible().molten(furnace.temperature()); second++) {
            if (second % 4 == 0) furnace.pump();
            furnace.stepSecond();
        }
        helper.assertTrue(furnace.crucible().molten(furnace.temperature()), "Lead melts at " + furnace.temperature());
        String text = furnace.status().toString();
        helper.assertTrue(text.contains("crucible_molten_other") && text.contains("substance.trtr.lead") && !text.contains("tooltip.trtr.copper"),
                "The furnace says molten lead: " + text);
        helper.succeed();
    }

    private static boolean describes(net.minecraft.network.chat.Component text, String key, String argumentKey) {
        if (!(text.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents contents) || !contents.getKey().equals(key)) return false;
        for (Object argument : contents.getArgs()) {
            if (argument instanceof net.minecraft.network.chat.Component component
                    && component.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents inner
                    && inner.getKey().equals(argumentKey)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 文明等级里跨模块的两级：淬硬的钢工具加上转着的水轮 = 5；吸收塔把三氧化硫吸成硫酸 = 7。
     * 其余各级由本模块触发（陶、铜、青铜 → civ；熟铁 → 块炼；蒸汽 → 蒸汽机；电解 → 电解槽），这里逐个核对有人调用。
     */
    @GameTest(template = "empty")
    public static void everyCivilisationLevelHasItsMilestoneWired(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        int saved = com.trtr.civ.Civilization.level(helper.getLevel());
        net.minecraft.server.level.ServerPlayer smith = helper.makeMockServerPlayerInLevel();
        try {
            smith.setGameMode(GameType.SURVIVAL);
            com.trtr.civ.Civilization.set(server, com.trtr.process.CivLedger.SERVER, 4);
            BlockPos wheelPos = new BlockPos(4, 2, 4);
            Vec3 at = Vec3.atCenterOf(helper.absolutePos(wheelPos.offset(2, 0, 0)));
            smith.setPos(at.x, at.y, at.z);
            // A turning wheel alone is not level 5, nor is a soft iron tool.
            smith.getInventory().add(new ItemStack(com.trtr.forge.ToolKind.PICKAXE.tool()));
            helper.assertTrue(!com.trtr.integration.ProgressLinks.carriesHardenedSteel(smith), "Wrought iron is not hardened steel");
            com.trtr.integration.ProgressLinks.checkSteelAndWater(helper.getLevel(), helper.absolutePos(wheelPos));
            helper.assertTrue(com.trtr.civ.Civilization.level(smith) == 4, "A wheel and a wrought-iron pick: still level 4");
            ItemStack head = com.trtr.forge.Workpieces.convert(com.trtr.forge.Workpieces.barOf(
                    com.trtr.chem.IronProperties.withCarbonPercent(mix(TRTRSubstances.IRON, 10), 0.8)), com.trtr.forge.ToolKind.AXE.head(), 1);
            helper.assertTrue(!com.trtr.integration.ProgressLinks.isHardenedSteelTool(head), "Steel that was never quenched does not count");
            com.trtr.forge.Workpieces.setTreatment(head, new com.trtr.chem.IronProperties.Treatment(com.trtr.chem.IronProperties.Quench.WATER, 500));
            smith.getInventory().add(com.trtr.forge.IronToolAssemblyRecipe.finish(new ItemStack(com.trtr.forge.ToolKind.AXE.tool()), head));
            helper.assertTrue(com.trtr.integration.ProgressLinks.carriesHardenedSteel(smith), "A quenched steel axe");
            helper.assertTrue(com.trtr.civ.Civilization.level(smith) == 4, "Steel without water power is still level 4");
            // A real overshot wheel under falling water: its per-second work makes the check (on the five-second beat).
            helper.setBlock(wheelPos, com.trtr.power.PowerModule.OVERSHOT_WHEEL.get());
            com.trtr.power.SourceBlockEntity wheel = helper.getBlockEntity(wheelPos);
            helper.assertTrue(wheel.kind() == com.trtr.power.SourceBlockEntity.Kind.OVERSHOT, "An overshot wheel");
            com.trtr.integration.ProgressLinks.checkSteelAndWater(helper.getLevel(), helper.absolutePos(wheelPos));
            helper.assertTrue(com.trtr.civ.Civilization.level(smith) == 5, "Quenched steel beside a turning wheel: level 5");

            // Level 7: an absorption tower takes sulfur trioxide into its spray.
            com.trtr.civ.Civilization.set(server, com.trtr.process.CivLedger.SERVER, 6);
            BlockPos towerPos = new BlockPos(2, 1, 2);
            helper.setBlock(towerPos, FluidModule.block(VesselKind.ABSORPTION_TOWER));
            VesselBlockEntity tower = helper.getBlockEntity(towerPos);
            tower.fill(com.trtr.chem.Solution.water(800));
            tower.acceptGas(mix(com.trtr.chem.FluidSubstances.NITROGEN, 2));
            tower.stepSecond();
            helper.assertTrue(com.trtr.civ.Civilization.level(helper.getLevel()) == 6, "Nitrogen through the tower proves nothing");
            tower.acceptGas(mix(com.trtr.chem.FluidSubstances.SULFUR_TRIOXIDE, 1));
            tower.stepSecond();
            helper.assertTrue(tower.solution().solutes().amountOf(com.trtr.chem.FluidSubstances.SULFURIC_ACID) > 0.15, "SO3 + H2O → H2SO4 in the spray (half of it mist, in plain water)");
            helper.assertTrue(com.trtr.civ.Civilization.level(helper.getLevel()) == 7, "Sulfuric acid from the tower: level 7");
            helper.assertTrue(com.trtr.knowledge.Milestones.has(smith, "acid/contact") || smith.position().distanceTo(Vec3.atCenterOf(helper.absolutePos(towerPos))) > 16,
                    "The contact node goes to whoever stands by");
        } finally {
            com.trtr.civ.Civilization.set(server, com.trtr.process.CivLedger.SERVER, saved);
            server.getPlayerList().remove(smith);
        }
        helper.succeed();
    }

    /** 进度树页五～八：手里有东西就点亮的节点（背包判据），和设备在场点亮的节点。 */
    @GameTest(template = "empty")
    public static void advancementPagesFiveToEightAreAwarded(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        try {
            player.setGameMode(GameType.SURVIVAL);
            Vec3 at = Vec3.atCenterOf(helper.absolutePos(new BlockPos(4, 2, 4)));
            player.setPos(at.x, at.y, at.z);
            String[] byItem = {"iron/slaking", "iron/refractory", "iron/glass", "iron/cupellation", "iron/zinc", "acid/fertiliser",
                    "electric/anode_mud", "electric/electro_copper", "electric/aluminium", "electric/stainless",
                    "acid/vitriol_oil", "acid/hydrochloric", "acid/nitric", "acid/caustic_soda"};
            for (String id : byItem) helper.assertTrue(!com.trtr.knowledge.Milestones.has(player, id), "Not yet: " + id);
            var inventory = player.getInventory();
            inventory.add(new ItemStack(LimeModule.SLAKED_LIME.get()));
            inventory.add(new ItemStack(LimeModule.REFRACTORY_BRICK.get()));
            inventory.add(new ItemStack(LimeModule.GLASS_FLASK.get()));
            inventory.add(new ItemStack(com.trtr.leadsilver.LeadSilverModule.SILVER_BUTTON.get()));
            inventory.add(new ItemStack(com.trtr.leadsilver.LeadSilverModule.ZINC_INGOT.get()));
            inventory.add(new ItemStack(com.trtr.life.LifeModule.SUPERPHOSPHATE.get()));
            inventory.add(Compositions.with(ElectricModule.ANODE_SLIME.get(), mix(ElectricSubstances.SILVER, 1)));
            inventory.add(ElectricModule.metal(mix(TRTRSubstances.COPPER, 9.9999, TRTRSubstances.IRON, 0.0001)));
            inventory.add(ElectricModule.metal(mix(ElectricSubstances.ALUMINUM, 5)));
            inventory.add(Compositions.with(SynthesisModule.ALLOY_STEEL_INGOT.get(), mix(TRTRSubstances.IRON, 8.5, ElectricSubstances.CHROMIUM, 1.5)));
            com.trtr.integration.ProgressLinks.scan(player);
            for (int i = 0; i < 10; i++) helper.assertTrue(com.trtr.knowledge.Milestones.has(player, byItem[i]), "Held in hand: " + byItem[i]);
            helper.assertTrue(com.trtr.knowledge.Milestones.has(player, "iron/root") && com.trtr.knowledge.Milestones.has(player, "electric/root"),
                    "The pages light up");
            helper.assertTrue(!com.trtr.knowledge.Milestones.has(player, "acid/vitriol_oil"), "No acid in hand yet");
            // A bucket of mixed acid and a jar of lye.
            ItemStack bucket = new ItemStack(FluidModule.item(VesselKind.GLAZED_JAR));
            com.trtr.fluid.FluidItems.setContent(bucket, com.trtr.chem.Solution.of(200, mix(com.trtr.chem.FluidSubstances.SULFURIC_ACID, 0.2,
                    com.trtr.chem.FluidSubstances.HYDROCHLORIC_ACID, 0.2, com.trtr.chem.FluidSubstances.NITRIC_ACID, 0.2), K));
            ItemStack lye = new ItemStack(FluidModule.item(VesselKind.GLAZED_JAR));
            com.trtr.fluid.FluidItems.setContent(lye, com.trtr.chem.Solution.of(200, mix(com.trtr.chem.FluidSubstances.SODIUM_HYDROXIDE, 0.2), K));
            inventory.add(bucket);
            inventory.add(lye);
            com.trtr.integration.ProgressLinks.scan(player);
            for (int i = 10; i < byItem.length; i++) helper.assertTrue(com.trtr.knowledge.Milestones.has(player, byItem[i]), "In the jar: " + byItem[i]);

            // Devices: whoever stands by when it happens.
            helper.assertTrue(!com.trtr.knowledge.Milestones.has(player, "electric/water_two_gases"), "Not before the cell runs");
            BlockPos cellPos = new BlockPos(4, 2, 2);
            helper.setBlock(cellPos.below(), FluidModule.block(VesselKind.STONEWARE_VAT));
            ((VesselBlockEntity) helper.getBlockEntity(cellPos.below())).setSolution(
                    com.trtr.chem.Solution.of(3000, mix(com.trtr.chem.FluidSubstances.POTASSIUM_HYDROXIDE, 3), K));
            helper.setBlock(cellPos, ElectricModule.WATER_ELECTROLYSER.get());
            com.trtr.electric.CellBlockEntity cell = helper.getBlockEntity(cellPos);
            cell.electrolyse(100, 1);
            helper.assertTrue(com.trtr.knowledge.Milestones.has(player, "electric/water_two_gases"), "Water split beside the player");

            BlockPos wall = new BlockPos(6, 1, 6);
            helper.setBlock(wall, LimeModule.MORTARED_BRICKS.get().defaultBlockState().setValue(MasonryTags.CURED, false));
            for (int i = 0; i < 4000 && !helper.getBlockState(wall).getValue(MasonryTags.CURED); i++) {
                helper.getBlockState(wall).randomTick(helper.getLevel(), helper.absolutePos(wall), helper.getLevel().getRandom());
            }
            helper.assertTrue(helper.getBlockState(wall).getValue(MasonryTags.CURED) && com.trtr.knowledge.Milestones.has(player, "iron/mortar"),
                    "Mortar that cured beside the player");
        } finally {
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
        helper.succeed();
    }

    /** 笔记本记下的矿点同时成为地图标记（compat.api.Sites）：新记的才标，重复的不标。 */
    @GameTest(template = "empty")
    public static void notebookSitesBecomeMapMarkers(GameTestHelper helper) {
        net.minecraft.server.level.ServerPlayer player = helper.makeMockServerPlayerInLevel();
        var before = com.trtr.compat.api.MapMarkers.get();
        List<String> marked = new ArrayList<>();
        try {
            com.trtr.compat.api.MapMarkers.set((who, pos, label, kind) -> marked.add(kind + "@" + pos.toShortString() + "/" + who.getUUID()));
            BlockPos site = helper.absolutePos(new BlockPos(3, 1, 3));
            helper.assertTrue(com.trtr.knowledge.Notebook.markSite(player, "malachite_float", site), "A new site goes into the notebook");
            helper.assertTrue(marked.equals(List.of("ore_site@" + site.toShortString() + "/" + player.getUUID())), "and onto the map as an ore site: " + marked);
            helper.assertTrue(!com.trtr.knowledge.Notebook.markSite(player, "malachite_float", site.above(2)), "The same outcrop is not recorded twice");
            helper.assertTrue(marked.size() == 1, "nor marked twice");
            com.trtr.knowledge.Notebook.markSite(player, com.trtr.compat.api.Sites.FURNACE, site.offset(40, 0, 0));
            helper.assertTrue(marked.size() == 2 && marked.get(1).startsWith("furnace@"), "A site of a known kind keeps its kind: " + marked);
        } finally {
            com.trtr.compat.api.MapMarkers.set(before);
            helper.getLevel().getServer().getPlayerList().remove(player);
        }
        helper.succeed();
    }

    /** 护具：生活模块的护具在 trtr:protective/* 标签里；Protection 查的是防护接缝给出的全部穿戴（含饰品栏）。 */
    @GameTest(template = "empty")
    public static void protectiveGearIsReadThroughTheSlotSeam(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ItemStack apron = new ItemStack(com.trtr.life.LifeModule.LEATHER_APRON.get());
        ItemStack gloves = new ItemStack(com.trtr.life.LifeModule.LEATHER_GLOVES.get());
        ItemStack mask = new ItemStack(com.trtr.life.LifeModule.CLOTH_MASK.get());
        helper.assertTrue(apron.is(com.trtr.compat.api.ProtectiveSlots.APRON) && gloves.is(com.trtr.compat.api.ProtectiveSlots.GLOVES)
                && mask.is(com.trtr.compat.api.ProtectiveSlots.MASK), "The life module's gear is in the protective tags");
        var sparks = com.trtr.process.ProtectionRules.Hazard.SPARKS;
        helper.assertTrue(com.trtr.life.Protection.reduces(player, sparks) == 0, "Bare: no protection");
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, apron.copy());
        helper.assertTrue(com.trtr.life.Protection.reduces(player, sparks) == 0.8, "An apron in the armour slot");
        player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, ItemStack.EMPTY);
        // A trinket-slot mod supplies more worn slots through the seam: gear worn there protects just the same.
        var before = com.trtr.compat.api.ProtectiveSlots.get();
        try {
            com.trtr.compat.api.ProtectiveSlots.set(who -> List.of(apron, gloves));
            helper.assertTrue(com.trtr.life.Protection.reduces(player, sparks) == 0.8, "An apron in a trinket slot");
            helper.assertTrue(com.trtr.life.Protection.canHandle(player, 500), "Gloves in a trinket slot handle a 500 K piece");
            helper.assertTrue(com.trtr.compat.api.ProtectiveSlots.wearing(player, com.trtr.compat.api.ProtectiveSlots.APRON), "The seam sees it by tag too");
        } finally {
            com.trtr.compat.api.ProtectiveSlots.set(before);
        }
        helper.assertTrue(!com.trtr.life.Protection.canHandle(player, 500), "Without the trinket slots the gloves are gone again");
        helper.succeed();
    }

    /** 从 (x, z) 起向东找一处周围 700 格内没有天然砂矿来源的地方。 */
    private static BlockPos quietGround(com.trtr.process.geo.DepositField field, int x, int z) {
        for (int step = 0; step < 200; step++, x += 700) {
            boolean quiet = true;
            for (int dx = -600; dx <= 600 && quiet; dx += 100) {
                for (int dz = -600; dz <= 600 && quiet; dz += 100) {
                    quiet = field.placerSources(x + dx, z + dz).isEmpty();
                }
            }
            if (quiet) return new BlockPos(x, 0, z);
        }
        throw new IllegalStateException("no ground without placer sources");
    }

    /**
     * 淘砂的产出由地质决定：锡矿下游的河砂淘得出砂锡，没有矿床的河段淘不出。
     * 用的是筛子真正调用的那一条规则（青铜模块的 placerSampler，由集成层接到 Prospecting.panSample）。
     */
    @GameTest(template = "empty")
    public static void panningFollowsTheDepositsUpstream(GameTestHelper helper) {
        var level = helper.getLevel();
        var sampler = com.trtr.bronze.BronzeInteractions.placerSampler();
        helper.assertTrue(sampler != null, "Panning is wired to geology");
        // Lodes far from the test ground, registered in memory only: tin at one place, gold at another.
        // The spots are picked where the world's own deposits shed nothing into the sand, so the pans below only
        // see the lodes this test registers.
        var field = com.trtr.geology.GeologyWorld.of(level).field();
        BlockPos tinLode = quietGround(field, 61_000, -53_000);
        BlockPos goldLode = quietGround(field, -58_000, 44_000);
        field.addForced(com.trtr.process.geo.DepositInstance.create(com.trtr.geology.DepositLoader.type("trtr:greisen_tin"), 9, tinLode.getX(), 80, tinLode.getZ()));
        var random = net.minecraft.util.RandomSource.create(7);
        int tin = 0;
        for (int pan = 0; pan < 2000; pan++) {
            ItemStack found = sampler.pan(level, new BlockPos(tinLode.getX() + 30, 70, tinLode.getZ()), random);
            if (found.is(com.trtr.bronze.BronzeModule.TIN_CONCENTRATE.get())) tin++;
        }
        // Near the lode a pan holds about 0.1 mol of cassiterite on average; a lot of placer tin is 5 mol.
        helper.assertTrue(tin >= 10 && tin <= 120, "Placer tin below the lode, a few in a hundred pans: " + tin + " in 2000");
        int barren = 0;
        for (int pan = 0; pan < 2000; pan++) {
            if (!sampler.pan(level, new BlockPos(tinLode.getX() + 600, 70, tinLode.getZ()), random).isEmpty()) barren++;
        }
        helper.assertTrue(barren == 0, "No lode upstream, nothing in the pan: " + barren);

        // Any deposit type that sheds a placer mineral other than tin gives that mineral as a concentrate.
        com.trtr.process.geo.DepositType other = null;
        for (var type : com.trtr.geology.DepositLoader.types()) {
            if (type.placerMineral() != null && !type.placerMineral().equals("cassiterite")) {
                other = type;
                break;
            }
        }
        helper.assertTrue(other != null, "Some deposit sheds another heavy mineral");
        field.addForced(com.trtr.process.geo.DepositInstance.create(other, 5, goldLode.getX(), 80, goldLode.getZ()));
        Substance mineral = com.trtr.process.geo.GeoSubstances.get(other.placerMineral());
        ItemStack heavy = ItemStack.EMPTY;
        for (int pan = 0; pan < 4000 && heavy.isEmpty(); pan++) {
            heavy = sampler.pan(level, new BlockPos(goldLode.getX() + 20, 70, goldLode.getZ()), random);
        }
        helper.assertTrue(heavy.is(TRTRItems.ORE_CONCENTRATE.get()) && near(Compositions.of(heavy).amountOf(mineral),
                com.trtr.integration.CrossModuleLinks.PLACER_LOT_MOL, 1e-9), other.placerMineral() + " comes out as a concentrate: " + heavy);
        helper.assertTrue(com.trtr.dressing.Grains.isMaterial(heavy), "which the dressing chain takes on");

        // Placer platinum: rare grains in the chromite sand below chromite pods; five of them weave a gauze.
        BlockPos chromiteLode = quietGround(field, 57_000, 49_000);
        field.addForced(com.trtr.process.geo.DepositInstance.create(com.trtr.geology.DepositLoader.type("trtr:chromite_pods"), 3,
                chromiteLode.getX(), 80, chromiteLode.getZ()));
        List<ItemStack> grains = new ArrayList<>();
        int pans = 0;
        for (; pans < 60_000 && grains.size() < 5; pans++) {
            ItemStack found = sampler.pan(level, new BlockPos(chromiteLode.getX() + 20, 70, chromiteLode.getZ()), random);
            if (PlatinumGauzeRecipe.isPlatinum(found)) grains.add(found);
        }
        helper.assertTrue(grains.size() == 5 && pans > 200, "Five grains of platinum, and not quickly: " + grains.size() + " in " + pans + " pans");
        List<ItemStack> table = new ArrayList<>(grains);
        table.add(ItemStack.EMPTY);
        ItemStack gauze = crafted(helper, CraftingInput.of(3, 2, table), "placer platinum");
        helper.assertTrue(gauze.is(SynthesisModule.PLATINUM_GAUZE.get()), "Five grains weave a gauze");
        for (int pan = 0; pan < 3000; pan++) {
            helper.assertTrue(!PlatinumGauzeRecipe.isPlatinum(sampler.pan(level, new BlockPos(tinLode.getX() + 30, 70, tinLode.getZ()), random)),
                    "No platinum in tin sand");
        }
        helper.succeed();
    }

    /**
     * 地质的矿块进选矿链：通用矿块在 trtr:ore_chunks 里，颚式破碎机收；石锤不潜行敲成粗粒碎矿，
     * 潜行仍是敲样看断口（不消耗）。煤层在 trtr:firedamp_source 里。
     */
    @GameTest(template = "empty")
    public static void geologyOreChunksEnterTheDressingChainAndSneakStillAssays(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ItemStack chunk = com.trtr.geology.GeoOres.chunk(com.trtr.process.geo.OreType.MAGNETITE, com.trtr.process.Ores.Grade.RICH);
        helper.assertTrue(chunk.is(com.trtr.dressing.DressingModule.ORE_CHUNKS) && new ItemStack(Items.RAW_IRON).is(com.trtr.dressing.DressingModule.ORE_CHUNKS)
                && com.trtr.dressing.Grains.isChunk(chunk), "The geology ore chunk is an ore chunk for dressing");

        // Sneaking: assay. The chunk is not used up and nothing is crushed.
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TRTRItems.STONE_HAMMER.get()));
        player.setItemInHand(InteractionHand.OFF_HAND, chunk.copyWithCount(2));
        player.setShiftKeyDown(true);
        var assay = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(assay);
        helper.assertTrue(assay.isCanceled() && player.getOffhandItem().getCount() == 2 && count(player, TRTRItems.CRUSHED_ORE.get()) == 0,
                "Sneak-use looks at the break and leaves the chunk whole");
        helper.assertTrue(com.trtr.geology.GeologyEvents.assayMessage(chunk).toString().contains("substance.trtr.magnetite"), "and names the mineral");
        player.setShiftKeyDown(false);
        player.getCooldowns().removeCooldown(TRTRItems.STONE_HAMMER.get());

        // Not sneaking: crushed to coarse ore with the same composition.
        var crush = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(crush);
        ItemStack crushed = findAll(player, TRTRItems.CRUSHED_ORE.get()).stream().findFirst().orElse(ItemStack.EMPTY);
        helper.assertTrue(crush.isCanceled() && player.getOffhandItem().getCount() == 1 && !crushed.isEmpty(), "The hammer crushes it");
        helper.assertTrue(com.trtr.dressing.Grains.of(crushed) == com.trtr.process.GrainSize.COARSE
                && near(Compositions.of(crushed).amountOf(TRTRSubstances.MAGNETITE), Compositions.of(chunk).amountOf(TRTRSubstances.MAGNETITE), 1e-6),
                "Coarse crushed ore, nothing lost");

        // The jaw crusher takes the chunk too.
        BlockPos crusherPos = new BlockPos(4, 1, 4);
        helper.setBlock(crusherPos, com.trtr.dressing.DressingModule.JAW_CRUSHER.get());
        com.trtr.dressing.DressingMachineBlockEntity crusher = helper.getBlockEntity(crusherPos);
        helper.assertTrue(crusher.insert(chunk.copy()) == 1, "The jaw crusher takes a geology ore chunk");
        PowerSettlementFeed.run(crusher, 2);
        helper.assertTrue(crusher.output().is(TRTRItems.CRUSHED_ORE.get()), "and breaks it");

        for (var seam : List.of(com.trtr.geology.GeologyModule.LIGNITE_SEAM, com.trtr.geology.GeologyModule.BITUMINOUS_COAL_SEAM,
                com.trtr.geology.GeologyModule.ANTHRACITE_SEAM)) {
            helper.assertTrue(seam.get().defaultBlockState().is(com.trtr.mineworks.MineWorksModule.FIREDAMP_SOURCE), seam.getId() + " gives off firedamp");
        }
        helper.succeed();
    }

    /**
     * 居民受污染和毒害：聚落所在区块污染超标，当天满意度 −20；一氧化碳对居民和对玩家一样先发暗再掉血；
     * 站在没有烟囱的铅锅旁，铅负荷累积到阈值就迟缓，当天也按污染扣。
     */
    @GameTest(template = "empty")
    public static void settlersSufferPollutionGasAndLeadFumes(GameTestHelper helper) {
        var level = helper.getLevel();
        var server = level.getServer();
        int savedCiv = com.trtr.civ.Civilization.level(level);
        BlockPos centre = helper.absolutePos(new BlockPos(4, 1, 4));
        var chunk = new net.minecraft.world.level.ChunkPos(centre);
        com.trtr.settler.Settlement settlement = com.trtr.settler.Settlements.found(level, centre, UUID.randomUUID());
        settlement.setRadius(4);
        com.trtr.settler.SettlerEntity settler = com.trtr.settler.Settlements.spawnSettler(level, settlement, centre);
        try {
            com.trtr.civ.Civilization.set(server, com.trtr.process.CivLedger.SERVER, 1);
            com.trtr.environment.Pollution.clear(level, chunk);
            // A roofed bed and bread in the store: fed and housed, so the numbers below are not clamped at zero.
            var bed = Blocks.RED_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, Direction.EAST);
            helper.setBlock(new BlockPos(1, 1, 7), bed.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT));
            helper.setBlock(new BlockPos(2, 1, 7), bed.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD));
            helper.setBlock(new BlockPos(2, 3, 7), Blocks.OAK_PLANKS);
            helper.setBlock(new BlockPos(0, 1, 0), Blocks.CHEST);
            helper.setBlock(new BlockPos(1, 1, 0), com.trtr.settler.SettlerModule.STORAGE_FLAG.get());
            ((net.minecraft.world.level.block.entity.ChestBlockEntity) helper.getBlockEntity(new BlockPos(0, 1, 0))).setItem(0, new ItemStack(Items.BREAD, 16));
            // ---- pollution in the settlement's chunk
            com.trtr.settler.Settlements.dailyUpdate(level, settlement);
            int clean = settler.satisfaction();
            helper.assertTrue(clean >= 40, "Fed and housed: " + clean);
            com.trtr.environment.Pollution.addAirborne(level, centre, 4000, 400, 0, 0);
            helper.assertTrue(!com.trtr.environment.Pollution.at(level, centre).clean(), "The chunk is polluted: " + com.trtr.environment.Pollution.at(level, centre));
            com.trtr.settler.Settlements.dailyUpdate(level, settlement);
            helper.assertTrue(settler.satisfaction() == clean - 20, "Pollution costs 20 points of satisfaction: " + clean + " → " + settler.satisfaction());
            com.trtr.environment.Pollution.clear(level, chunk);
            for (int dx = -6; dx <= 6; dx++) {
                for (int dz = -6; dz <= 6; dz++) com.trtr.environment.Pollution.clear(level, new net.minecraft.world.level.ChunkPos(chunk.x + dx, chunk.z + dz));
            }

            // ---- carbon monoxide in a closed room
            BlockPos room = new BlockPos(2, 1, 2);
            for (BlockPos pos : BlockPos.betweenClosed(room.offset(-1, -1, -1), room.offset(1, 2, 1))) {
                boolean inside = pos.getX() == room.getX() && pos.getZ() == room.getZ() && (pos.getY() == room.getY() || pos.getY() == room.getY() + 1);
                helper.setBlock(pos, inside ? Blocks.AIR : Blocks.STONE);
            }
            Vec3 in = Vec3.atBottomCenterOf(helper.absolutePos(room));
            settler.setPos(in.x, in.y, in.z);
            float health = settler.getHealth();
            settler.hazardSecond(level);
            helper.assertTrue(settler.getHealth() == health && !settler.poisonedToday(), "Clean air does no harm");
            com.trtr.fluid.Atmosphere.release(level, helper.absolutePos(room), TRTRSubstances.CARBON_MONOXIDE, 1.0);
            double co = com.trtr.fluid.Atmosphere.concentration(level, BlockPos.containing(settler.getEyePosition()), TRTRSubstances.CARBON_MONOXIDE);
            helper.assertTrue(co >= 0.08, "Carbon monoxide fills the room: " + co);
            settler.invulnerableTime = 0;
            settler.hazardSecond(level);
            helper.assertTrue(settler.getHealth() < health && settler.hasEffect(net.minecraft.world.effect.MobEffects.DARKNESS) && settler.poisonedToday(),
                    "The settler is poisoned like a player would be: " + settler.getHealth() + " of " + health);
            com.trtr.fluid.Atmosphere.clear(level);
            for (BlockPos pos : BlockPos.betweenClosed(room.offset(-1, 0, -1), room.offset(1, 2, 1))) helper.setBlock(pos, Blocks.AIR);

            // ---- lead fumes from an unvented pan of molten lead
            com.trtr.settler.Settlements.dailyUpdate(level, settlement);
            helper.assertTrue(!settler.poisonedToday(), "A new day");
            BlockPos fire = new BlockPos(6, 1, 6);
            helper.setBlock(fire, Blocks.CAMPFIRE);
            helper.setBlock(fire.above(), com.trtr.leadsilver.LeadSilverModule.LEAD_PAN.get());
            com.trtr.leadsilver.LeadPanBlockEntity pan = helper.getBlockEntity(fire.above());
            FakePlayer smelter = player(helper);
            use(helper, smelter, new ItemStack(com.trtr.leadsilver.LeadSilverModule.LEAD_INGOT.get()), fire.above());
            for (int i = 0; i < 60; i++) pan.stepSecond();
            helper.assertTrue(pan.molten(), "Molten lead in the pan");
            Vec3 beside = Vec3.atBottomCenterOf(helper.absolutePos(fire.offset(-1, 0, 0)));
            settler.setPos(beside.x, beside.y, beside.z);
            int seconds = 0;
            while (!settler.poisonedToday() && seconds < 200) {
                pan.stepSecond();
                settler.hazardSecond(level);
                seconds++;
            }
            helper.assertTrue(seconds > 30 && seconds < 200 && settler.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN),
                    "Lead builds up to the threshold and slows the settler, after " + seconds + " s (load " + settler.leadLoad() + ")");
            com.trtr.settler.Settlements.dailyUpdate(level, settlement);
            helper.assertTrue(settler.satisfaction() == clean - 20, "A day in the fumes counts as pollution: " + settler.satisfaction());
        } finally {
            com.trtr.settler.Settlements.residents(level, settlement).forEach(com.trtr.settler.SettlerEntity::discard);
            settler.discard();
            com.trtr.settler.SettlementData.get(level).remove(settlement);
            com.trtr.civ.Civilization.set(server, com.trtr.process.CivLedger.SERVER, savedCiv);
            com.trtr.fluid.Atmosphere.clear(level);
        }
        helper.succeed();
    }

    /** 脚本的反应不只进坩埚：陶窑、石灰窑、柴堆的反应表各有登记口，设备的求解真的用上。 */
    @GameTest(template = "empty")
    public static void scriptReactionsReachKilnLimeKilnAndHeap(GameTestHelper helper) {
        var api = com.trtr.compat.kubejs.ScriptApi.INSTANCE;
        // Substances of this test only, so nothing else in the run is touched.
        api.substance("trtr:integration_magnesite", "MgCO3");
        api.substance("trtr:integration_magnesia", "MgO");
        api.substance("trtr:integration_rhodochrosite", "MnCO3");
        api.substance("trtr:integration_manganosite", "MnO");
        api.substance("trtr:integration_tinder", "C2H4");
        Substance magnesite = com.trtr.chem.ScriptChemistry.require("integration_magnesite");
        Substance magnesia = com.trtr.chem.ScriptChemistry.require("integration_magnesia");
        Substance rhodochrosite = com.trtr.chem.ScriptChemistry.require("integration_rhodochrosite");
        Substance manganosite = com.trtr.chem.ScriptChemistry.require("integration_manganosite");
        Substance tinder = com.trtr.chem.ScriptChemistry.require("integration_tinder");

        // Kiln: the reaction joins the table, the kiln's solver uses it, and so does the ore-roasting path.
        Mixture kilnCharge = mix(magnesite, 2, TRTRSubstances.SILICA, 1);
        helper.assertTrue(com.trtr.process.KilnRules.fire(kilnCharge, 1100).amountOf(magnesite) == 2, "Before the script the kiln leaves it alone");
        int kilnBefore = com.trtr.process.KilnRules.reactions().size();
        var calcination = api.kilnReaction("integration_magnesite_calcination", java.util.Map.of("trtr:integration_magnesite", 1),
                java.util.Map.of("trtr:integration_magnesia", 1, "trtr:carbon_dioxide", 1), 900, 0);
        helper.assertTrue(com.trtr.process.KilnRules.reactions().size() == kilnBefore + 1
                && com.trtr.process.KilnRules.reactions().getLast() == calcination, "Appended to the kiln's table");
        helper.assertTrue(com.trtr.process.KilnRules.fire(kilnCharge, 800).amountOf(magnesite) == 2, "Too cool: nothing");
        helper.assertTrue(near(com.trtr.process.KilnRules.fire(kilnCharge, 1100).amountOf(magnesia), 2, 1e-9), "At heat the kiln calcines it");
        helper.assertTrue(near(com.trtr.process.BronzeSmelting.roast(kilnCharge, 1100).amountOf(magnesia), 2, 1e-9), "Ore roasting in the kiln uses it too");
        helper.assertTrue(com.trtr.compat.recipes.PureProcesses.reactionSites().get("kiln").contains(calcination), "The viewer lists the kiln as its site");

        // Lime kiln.
        Mixture stone = mix(rhodochrosite, 3);
        helper.assertTrue(com.trtr.process.LimeRules.calcine(stone, 1300).amountOf(rhodochrosite) == 3, "Not before the script");
        var limeReaction = api.limeKilnReaction("integration_rhodochrosite_calcination", java.util.Map.of("trtr:integration_rhodochrosite", 1),
                java.util.Map.of("trtr:integration_manganosite", 1, "trtr:carbon_dioxide", 1), 1000, 0);
        helper.assertTrue(near(com.trtr.process.LimeRules.calcine(stone, 1300).amountOf(manganosite), 3, 1e-9), "The lime kiln burns it");
        helper.assertTrue(near(com.trtr.process.LimeRules.calcine(com.trtr.process.LimeRules.limestone(), 1300).amountOf(TRTRSubstances.CALCIUM_OXIDE),
                com.trtr.process.LimeRules.quicklime().amountOf(TRTRSubstances.CALCIUM_OXIDE), 1e-9), "Limestone burns as before");
        helper.assertTrue(com.trtr.compat.recipes.PureProcesses.reactionSites().get("lime_kiln").contains(limeReaction), "Listed at the lime kiln");

        // Charcoal heap: a scripted fuel burns in the air that leaks in, after wood and charcoal.
        var burn = api.heapReaction("integration_tinder_burning", java.util.Map.of("trtr:integration_tinder", 1, "trtr:oxygen", 3),
                java.util.Map.of("trtr:carbon_dioxide", 2, "trtr:water", 2), 500, 0);
        helper.assertTrue(com.trtr.process.CharcoalHeap.reactions().getLast() == burn, "Appended to the heap's table");
        Mixture smouldered = com.trtr.process.CharcoalHeap.burnStep(mix(tinder, 5), 0);
        helper.assertTrue(near(smouldered.amountOf(tinder), 5 - com.trtr.process.CharcoalHeap.oxygenPerStep(0) / 3, 1e-9),
                "The leak of air burns a third of its moles of tinder: " + smouldered.amountOf(tinder));
        Mixture wood = com.trtr.process.CharcoalHeap.burnStep(com.trtr.process.CharcoalHeap.fresh(), 0);
        helper.assertTrue(wood.amountOf(TRTRSubstances.CELLULOSE) < com.trtr.process.CharcoalHeap.CELLULOSE_MOL, "A wood heap smoulders as before");
        helper.succeed();
    }

    // ---- stand-ins retired

    /** 副产焦炉的焦油 → 煤沥青 → 生阳极 → 碳阳极；焦炭是炼铁模块的焦炭。替身物品不再登记。 */
    @GameTest(template = "empty")
    public static void cokeOvenTarBecomesThePitchThatBindsTheAnode(GameTestHelper helper) {
        clearAbove(helper);
        helper.assertTrue(!registered("coke_standin") && !registered("pitch_standin") && !registered("ground_bearing")
                && !registered("hearth_ash"), "The stand-ins are gone");
        BlockPos core = new BlockPos(4, 2, 4);
        BlockPos condenser = core.east();
        helper.setBlock(core, IronworksModule.BYPRODUCT_OVEN.get());
        BlockState wall = LimeModule.MORTARED_REFRACTORY_BRICKS.get().defaultBlockState().setValue(MasonryTags.CURED, true);
        for (Direction side : Direction.Plane.HORIZONTAL) helper.setBlock(core.above().relative(side), wall);
        helper.setBlock(core.above(2), wall);
        helper.setBlock(condenser, FluidModule.CONDENSER.get());
        helper.setBlock(condenser.below(), FluidModule.block(VesselKind.LARGE_BARREL));
        CokeOvenBlockEntity oven = helper.getBlockEntity(core);
        VesselBlockEntity barrel = helper.getBlockEntity(condenser.below());
        helper.assertTrue(oven.structureValid(), "Oven chamber: " + oven.scan().failure());
        FakePlayer player = player(helper);
        // Two charges of ten coal: 14 coke and 3.6 mol of tar.
        for (int charge = 0; charge < 2; charge++) {
            for (int i = 0; i < 10; i++) helper.assertTrue(oven.chargeCoal(), "Coal " + i);
            helper.assertTrue(oven.ignite(), "Lit");
            for (int second = 0; second < Coking.COKING_SECONDS; second++) oven.stepSecond();
        }
        use(helper, player, ItemStack.EMPTY, core);
        helper.assertTrue(count(player, IronworksModule.COKE.get()) == 14, "Fourteen coke drawn");
        double tar = 20 * Coking.tarMolPerCoal();
        // The tar does not dissolve: it goes to the bottom of the barrel under the ammonia liquor.
        for (int i = 0; i < 120 && barrel.sediment().amountOf(IronworksChemistry.COAL_TAR) < tar - 0.01; i++) barrel.stepSecond();
        helper.assertTrue(near(barrel.sediment().amountOf(IronworksChemistry.COAL_TAR), tar, 0.01),
                "The tar settles out: " + barrel.sediment() + " / " + barrel.solution().solutes() + " / " + barrel.solution().suspended());
        use(helper, player, ItemStack.EMPTY, condenser.below());
        int pitch = (int) Math.floor(tar / IronworksModule.PITCH_TAR_MOL);
        helper.assertTrue(pitch >= 1 && count(player, IronworksModule.COAL_TAR_PITCH.get()) == pitch, "Whole lumps of pitch: " + pitch);
        helper.assertTrue(near(barrel.sediment().amountOf(IronworksChemistry.COAL_TAR), tar - pitch * IronworksModule.PITCH_TAR_MOL, 0.01),
                "The odd tar stays in the barrel");

        // Eight coke round one pitch: the green anode, baked to a carbon anode in the kiln.
        ItemStack coke = new ItemStack(IronworksModule.COKE.get());
        ItemStack lump = new ItemStack(IronworksModule.COAL_TAR_PITCH.get());
        helper.assertTrue(coke.is(SynthesisModule.COKE) && lump.is(SynthesisModule.PITCH), "Both are in the material tags");
        List<ItemStack> grid = new ArrayList<>();
        for (int i = 0; i < 9; i++) grid.add(i == 4 ? lump.copy() : coke.copy());
        ItemStack green = crafted(helper, CraftingInput.of(3, 3, grid), "green anode");
        helper.assertTrue(green.is(SynthesisModule.GREEN_ANODE.get()), "Coke and pitch press into a green anode");
        ItemStack anode = KilnRecipes.result(green, SynthesisModule.ANODE_BAKING_K + 10);
        helper.assertTrue(anode != null && anode.is(SynthesisModule.CARBON_ANODE.get()), "Baked to a carbon anode");
        // The same pitch binds the electric module's green electrode.
        ItemStack electrode = crafted(helper, CraftingInput.of(3, 1, List.of(coke.copy(), new ItemStack(Items.CHARCOAL), lump.copy())), "green electrode");
        helper.assertTrue(electrode.is(ElectricModule.GREEN_ELECTRODE.get()), "Carbon filler and pitch make a green electrode");
        clearAbove(helper);
        helper.succeed();
    }

    /** 阳极泥 → 电阻炉 → 铂粒 → 按量织成铂网 → 氨氧化炉收下。 */
    @GameTest(template = "empty")
    public static void anodeSlimePlatinumIsWovenIntoTheBurnerGauze(GameTestHelper helper) {
        BlockPos furnacePos = new BlockPos(2, 1, 2);
        BlockPos burnerPos = new BlockPos(5, 1, 2);
        helper.setBlock(furnacePos, ElectricModule.RESISTANCE_FURNACE.get());
        helper.setBlock(burnerPos, SynthesisModule.AMMONIA_BURNER.get());
        ElectricFurnaceBlockEntity furnace = helper.getBlockEntity(furnacePos);
        AmmoniaBurnerBlockEntity burner = helper.getBlockEntity(burnerPos);
        FakePlayer player = player(helper);
        // Three lots of slime, each with a little platinum: no one lot is enough for a gauze.
        for (int lot = 0; lot < 3; lot++) {
            Mixture slime = mix(ElectricSubstances.SILVER, 1.0, ElectricSubstances.PLATINUM, 0.02 + 0.005 * lot, TRTRSubstances.CHALCOCITE, 0.2);
            helper.assertTrue(furnace.insert(Compositions.with(ElectricModule.ANODE_SLIME.get(), slime)), "Slime lot " + lot);
        }
        furnace.setOn(true);
        furnace.supply(1.0);
        for (int i = 0; i < 400 && !furnace.inputs().isEmpty(); i++) {
            furnace.supply(1.0);
            furnace.stepSecond();
        }
        helper.assertTrue(furnace.inputs().isEmpty() && furnace.temperature() >= Plating.SLIME_ROAST_K, "All parted at " + furnace.temperature());
        List<ItemStack> grains = furnace.tap().stream().filter(PlatinumGauzeRecipe::isPlatinum).toList();
        helper.assertTrue(grains.size() == 3, "A platinum button from each lot: " + grains.size());
        double platinum = grains.stream().mapToDouble(grain -> Compositions.of(grain).amountOf(ElectricSubstances.PLATINUM)).sum();
        helper.assertTrue(near(platinum, 0.075 * Plating.PLATINUM_RECOVERY, 2e-3), "0.0675 mol of platinum in all: " + platinum);

        // Two buttons are short of a gauze: they only melt together.
        CraftingInput two = CraftingInput.of(2, 1, List.of(grains.get(0).copy(), grains.get(1).copy()));
        ItemStack merged = crafted(helper, two, "two buttons");
        helper.assertTrue(PlatinumGauzeRecipe.isPlatinum(merged) && near(Compositions.of(merged).totalMoles(),
                (0.02 + 0.025) * Plating.PLATINUM_RECOVERY, 2e-3), "Short of a gauze they become one button: " + Compositions.of(merged));
        // With the third there is enough; what is over stays on the table.
        CraftingInput enough = CraftingInput.of(2, 1, List.of(merged.copy(), grains.get(2).copy()));
        RecipeHolder<CraftingRecipe> weaving = craft(helper, enough, "gauze");
        ItemStack gauze = weaving.value().assemble(enough, helper.getLevel().registryAccess());
        helper.assertTrue(gauze.is(SynthesisModule.PLATINUM_GAUZE.get()), "Woven into a gauze");
        double left = weaving.value().getRemainingItems(enough).stream()
                .mapToDouble(stack -> Compositions.of(stack).amountOf(ElectricSubstances.PLATINUM)).sum();
        helper.assertTrue(near(left, platinum - PlatinumGauzeRecipe.GAUZE_PLATINUM_MOL, 1.5e-3), "Platinum is conserved: " + left);
        // Silver is not platinum.
        ItemStack silver = ElectricModule.metal(mix(ElectricSubstances.SILVER, 1));
        helper.assertTrue(helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .noneMatch(recipe -> recipe.value() instanceof PlatinumGauzeRecipe
                        && recipe.value().matches(CraftingInput.of(2, 1, List.of(silver.copy(), silver.copy())), helper.getLevel())),
                "Silver buttons do not weave");
        use(helper, player, gauze, burnerPos);
        helper.assertTrue(burner.gauzeOk(), "The burner takes the gauze");
        helper.succeed();
    }

    /** 草木灰只有一种：营火烧出来的、窑里攒下的都是 wood_ash，淋洗、施肥、上釉、配触媒都认它。 */
    @GameTest(template = "empty")
    public static void thereIsOneWoodAsh(GameTestHelper helper) {
        helper.assertTrue(FluidModule.HEARTH_ASH.get() == LimeModule.WOOD_ASH.get(), "One item");
        var campfire = helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CAMPFIRE_COOKING).stream()
                .filter(recipe -> recipe.value().getResultItem(helper.getLevel().registryAccess()).is(LimeModule.WOOD_ASH.get())).toList();
        helper.assertTrue(campfire.size() == 1, "A log on the campfire leaves wood ash");
        ItemStack ash = new ItemStack(LimeModule.WOOD_ASH.get());
        Mixture content = Compositions.of(ash);
        helper.assertTrue(near(content.amountOf(LimeChemistry.POTASSIUM_CARBONATE), 0.3, 1e-9)
                && near(content.amountOf(TRTRSubstances.CALCIUM_CARBONATE), 1.2, 1e-9), "One composition: " + content);
        // Leaching it in a vessel takes the potash into solution (fluids), three ashes and water give potash (lime).
        BlockPos tankPos = new BlockPos(2, 1, 2);
        helper.setBlock(tankPos, FluidModule.block(VesselKind.LEACHING_TANK));
        VesselBlockEntity tank = helper.getBlockEntity(tankPos);
        tank.fill(com.trtr.chem.Solution.water(1000));
        FakePlayer player = player(helper);
        for (int i = 0; i < 4; i++) use(helper, player, ash.copy(), tankPos);
        for (int i = 0; i < 5; i++) tank.stepSecond();
        helper.assertTrue(near(tank.solution().solutes().amountOf(LimeChemistry.POTASSIUM_CARBONATE), 1.2, 1e-6),
                "Potash leaches out: " + tank.solution().solutes().asMap());
        ItemStack potash = crafted(helper, CraftingInput.of(2, 2, List.of(ash.copy(), ash.copy(), ash.copy(), new ItemStack(Items.WATER_BUCKET))), "potash");
        helper.assertTrue(potash.is(LimeModule.POTASH.get()), "Three ashes and water");
        ItemStack glazed = crafted(helper, CraftingInput.of(2, 1, List.of(new ItemStack(com.trtr.bronze.BronzeModule.JAR.get()), ash.copy())), "glazed jar");
        helper.assertTrue(glazed.is(FluidModule.UNFIRED_GLAZED_JAR.get()), "Ash glaze on a jar");
        helper.assertTrue(com.trtr.life.Soils.fertilizerOf(ash) != null, "Ash is a fertiliser");
        helper.succeed();
    }

    /** 消化只有一条反应：水溶液注册表里的就是石灰模块那一条。 */
    @GameTest(template = "empty")
    public static void limeSlakingIsOneReaction(GameTestHelper helper) {
        helper.assertTrue(FluidReactions.LIME_SLAKING == LimeChemistry.LIME_SLAKING, "The same object");
        long same = FluidReactions.AQUEOUS.all().stream().filter(reaction -> reaction.id().equals("lime_slaking")).count();
        helper.assertTrue(same == 1, "Registered once among the aqueous reactions: " + same);
        // Quicklime thrown into a vessel of water still slakes.
        BlockPos tankPos = new BlockPos(2, 1, 2);
        helper.setBlock(tankPos, FluidModule.block(VesselKind.LARGE_BARREL));
        VesselBlockEntity tank = helper.getBlockEntity(tankPos);
        tank.fill(com.trtr.chem.Solution.water(1000));
        tank.addSolids(mix(TRTRSubstances.CALCIUM_OXIDE, 1));
        for (int i = 0; i < 5; i++) tank.stepSecond();
        double slaked = tank.solution().solutes().amountOf(TRTRSubstances.CALCIUM_HYDROXIDE)
                + tank.solution().suspended().amountOf(TRTRSubstances.CALCIUM_HYDROXIDE) + tank.sediment().amountOf(TRTRSubstances.CALCIUM_HYDROXIDE);
        helper.assertTrue(near(slaked, 1, 1e-6), "CaO + H2O → Ca(OH)2 in the vessel: " + slaked);
        helper.succeed();
    }

    /** 发电机要的精度 4 零件就是炼铁模块磨床磨出的轴承。 */
    @GameTest(template = "empty")
    public static void theDynamoTakesTheGroundBearing(GameTestHelper helper) {
        ItemStack iron = new ItemStack(Items.IRON_INGOT);
        ItemStack wire = new ItemStack(ElectricModule.OVERHEAD_WIRE.get());
        ItemStack bearing = IronworksModule.machined(com.trtr.process.MachineTools.Tool.GRINDER, new ItemStack(IronworksModule.STEEL_SHAFT.get()), 0);
        helper.assertTrue(bearing.is(IronworksModule.BEARING.get()) && bearing.is(IronworksModule.precisionTag(4)), "The grinder makes a precision-4 bearing");
        ItemStack dynamo = crafted(helper, CraftingInput.of(3, 3, List.of(iron.copy(), wire.copy(), iron.copy(), wire.copy(), bearing,
                wire.copy(), iron.copy(), new ItemStack(Items.COPPER_INGOT), iron.copy())), "dynamo");
        helper.assertTrue(dynamo.is(ElectricModule.DYNAMO.asItem()), "Frame, windings and the bearing make a dynamo");
        helper.succeed();
    }

    /** 主线从燧石走到铝：每一处交接，上一个模块的产物下一个模块真的收。步骤见 ProgressionSmoke。 */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void theMainLineRunsFromFlintToAluminium(GameTestHelper helper) {
        ProgressionSmoke.run(helper);
    }
}
