package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.electric.ElectricModule;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.process.Plating;
import com.trtr.synthesis.PlatinumGauzeRecipe;
import com.trtr.synthesis.SynthesisModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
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
 * 跨模块接线测试。每条测试证明一处交接：上一个模块的产物，下一个模块真的收。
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

    // ---- wiring

    /** 流体泵是机械网络的负载：中间减速三倍，泵转得慢，抽得也少；液体顶得越高越沉；没人摇就停。 */
    @GameTest(template = "empty")
    public static void theFluidPumpRunsOffTheMechanicalNetwork(GameTestHelper helper) {
        BlockPos pumpPos = new BlockPos(2, 2, 2);
        BlockPos gearsPos = new BlockPos(3, 2, 2);
        BlockPos crankPos = new BlockPos(3, 2, 3);
        helper.setBlock(pumpPos.below(), FluidModule.block(VesselKind.WOODEN_BUCKET));
        helper.setBlock(pumpPos, FluidModule.PUMP.get().defaultBlockState().setValue(com.trtr.fluid.PumpBlock.FACING, Direction.UP));
        helper.setBlock(pumpPos.above(), FluidModule.block(VesselKind.STONEWARE_VAT));
        helper.setBlock(crankPos.below(), Blocks.STONE);
        helper.setBlock(crankPos, com.trtr.power.PowerModule.HAND_CRANK.get());
        helper.setBlock(gearsPos, com.trtr.power.PowerModule.GEARBOX.get().defaultBlockState().setValue(com.trtr.power.GearboxBlock.AXIS, Direction.Axis.X));
        VesselBlockEntity low = helper.getBlockEntity(pumpPos.below());
        VesselBlockEntity high = helper.getBlockEntity(pumpPos.above());
        com.trtr.fluid.PumpBlockEntity pump = helper.getBlockEntity(pumpPos);
        com.trtr.power.SourceBlockEntity crank = helper.getBlockEntity(crankPos);
        com.trtr.power.TransmissionBlockEntity gears = helper.getBlockEntity(gearsPos);
        helper.assertTrue(crank.ensureJoined() && pump.ensureJoined() && gears.ensureJoined(), "All join the mechanical network");
        gears.rejoinNetwork();
        helper.assertTrue(pump.networkComponent().size() == 3, "Crank, gears and pump are one network: " + pump.networkComponent().size());
        low.fill(com.trtr.chem.Solution.water(1000));
        FakePlayer player = player(helper);

        var idle = com.trtr.power.MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(pumpPos));
        helper.assertTrue(near(pump.demandWatts(), com.trtr.process.MechanicalPower.PUMP_FRICTION_WATTS, 1e-9) && idle.speed() == 0 && !idle.stalled(), "An idle pump would only want its friction, nobody gives it any");
        low.stepSecond();
        helper.assertTrue(high.volumeMb() == 0, "Nobody at the crank: nothing is pumped");

        use(helper, player, ItemStack.EMPTY, crankPos);
        gears.setRatio(3);
        var turning = com.trtr.power.MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(pumpPos), 5);
        helper.assertTrue(turning.ratio() > 0.2 && turning.ratio() < 1 && near(crank.speed(), 3 * pump.speed(), 1e-9),
                "Geared down three times it turns a third as fast as the crank: " + turning.ratio());
        helper.assertTrue(near(pump.activeRatio(), turning.ratio(), 1e-9), "The pump runs at the shaft's speed");
        low.stepSecond();
        helper.assertTrue(near(high.volumeMb(), 100 * turning.ratio(), 1e-6), "A second's worth lifted: " + high.volumeMb());
        helper.assertTrue(near(low.volumeMb() + high.volumeMb(), 1000, 1e-6), "Liquid is conserved");
        helper.assertTrue(pump.head() > 1.99 && pump.head() < 3 && pump.demandWatts() > 60, "Two blocks up and a little lost on the way, now it has to work: " + pump.head() + ", " + pump.demandWatts());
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

    /**
     * 文明等级里跨模块的两级：淬硬的钢工具加上转着的水轮 = 5；吸收塔把三氧化硫吸成硫酸 = 7。
     * 其余各级由本模块触发（陶、铜、青铜 → civ；熟铁 → 块炼；蒸汽 → 蒸汽机；电解 → 电解槽），这里逐个核对有人调用。
     */
    @GameTest(template = "empty")
    public static void everyCivilisationLevelHasItsMilestoneWired(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        int saved = com.trtr.civ.Civilization.level(helper.getLevel());
        net.minecraft.server.level.ServerPlayer smith = TestPlayers.mock(helper);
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

    /** 从 (x, z) 起向东找一处：这里和东边 600 格的河砂里都没有天然的砂矿。下面的测试只在这两处淘。 */
    private static BlockPos quietGround(com.trtr.process.geo.DepositField field, int x, int z) {
        for (int step = 0; step < 200; step++, x += 700) {
            if (field.placerSources(x + 20, z).isEmpty() && field.placerSources(x + 30, z).isEmpty() && field.placerSources(x + 600, z).isEmpty()) return new BlockPos(x, 0, z);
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
        drains(level, tinLode, tinLode.east(30));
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
        int uphill = 0;
        for (int pan = 0; pan < 2000; pan++) {
            if (!sampler.pan(level, new BlockPos(tinLode.getX() - 30, 70, tinLode.getZ()), random).isEmpty()) uphill++;
        }
        helper.assertTrue(uphill < 0.6 * tin, "Above the lode the river carries little of it: " + uphill + " against " + tin);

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
        drains(level, goldLode, goldLode.east(20));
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
        drains(level, chromiteLode, chromiteLode.east(20));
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

    /** A river from the lode past the place where the pan is dipped. */
    private static void drains(net.minecraft.server.level.ServerLevel level, BlockPos lode, BlockPos sample) {
        com.trtr.water.Waters.layRiver(level, net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(lode, sample),
                new net.minecraft.world.level.ChunkPos(sample),
                java.util.stream.IntStream.rangeClosed(lode.getX() >> 4, sample.getX() >> 4)
                        .mapToObj(x -> new net.minecraft.world.level.ChunkPos(x, lode.getZ() >> 4)).toList(), 1e6, 0);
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

    /** 主线从燧石走到铝：每一处交接，上一个模块的产物下一个模块真的收。步骤见 ProgressionSmoke。 */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void theMainLineRunsFromFlintToAluminium(GameTestHelper helper) {
        ProgressionSmoke.run(helper);
    }
}
