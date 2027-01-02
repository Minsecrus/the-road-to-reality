package com.trtr;

import java.util.ArrayList;
import java.util.List;

import com.trtr.component.Compositions;
import com.trtr.component.Weights;
import com.trtr.fit.Assembly;
import com.trtr.fit.FitModule;
import com.trtr.fit.Parts;
import com.trtr.fit.TrialBenchBlock;
import com.trtr.forge.ForgeModule;
import com.trtr.process.Carburising.Profile;
import com.trtr.forge.ToolKind;
import com.trtr.forge.Workpieces;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.MachineToolBlockEntity;
import com.trtr.ironworks.SteamEngineBlockEntity;
import com.trtr.network.PowerSettlement;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.MechanicalNetwork;
import com.trtr.power.PowerModule;
import com.trtr.power.ShaftBlock;
import com.trtr.process.Fits;
import com.trtr.process.MachineTools;
import com.trtr.process.Shafting;
import com.trtr.process.Size;
import com.trtr.process.SteamRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 尺寸和配合（docs/014 机床）：零件在机床上做出尺寸，在工作台上配成机器，装到轴上见出后果，拆开还是那几件。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public final class FitGameTests {
    /** 像玩家那样把手里的机器放到 pos，返回它的方块实体。 */
    private static MechanicalBlockEntity put(GameTestHelper helper, ServerPlayer player, ItemStack machine, BlockPos pos) {
        helper.setBlock(pos.below(), Blocks.STONE);
        BlockPos on = helper.absolutePos(pos);
        player.setItemInHand(InteractionHand.MAIN_HAND, machine);
        player.gameMode.useItemOn(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(on).subtract(0, 0.5, 0), Direction.UP, on.below(), false));
        if (!(helper.getLevel().getBlockEntity(on) instanceof MechanicalBlockEntity placed)) throw new IllegalStateException("Not placed: " + machine);
        placed.ensureJoined();
        return placed;
    }

    private static void click(GameTestHelper helper, ServerPlayer player, BlockPos pos, ItemStack held) {
        BlockPos at = helper.absolutePos(pos);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.gameMode.useItemOn(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
    }

    private static ItemStack sized(Item part, int spare, int form) {
        return Parts.sized(new ItemStack(part), new Size(spare, form));
    }

    private static ServerPlayer fitter(GameTestHelper helper, String name) {
        ServerPlayer player = TestPlayers.survivor(helper, name);
        Vec3 stand = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 6)));
        player.moveTo(stand.x, stand.y, stand.z);
        return player;
    }

    /** 同一口锅炉、同样的瓦特机，差别只在气缸：铸出来就用的，汽全漏光；镗过的才有劲。 */
    @GameTest(template = "empty")
    public static void wattsEngineWaitsForTheBoringMill(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = fitter(helper, "fit-watt");
        double[] speed = new double[2];
        Item[] cylinders = {IronworksModule.ROUGH_CYLINDER.get(), IronworksModule.BORED_CYLINDER.get()};
        for (int run = 0; run < 2; run++) {
            ItemStack built = MatterGameTests.craft(level, 2, 2, List.of(new ItemStack(Items.OAK_PLANKS), new ItemStack(com.trtr.fluid.FluidModule.CONDENSER.get()),
                    new ItemStack(cylinders[run]), new ItemStack(IronworksModule.MACHINE_FRAME.get())));
            helper.assertTrue(built.is(IronworksModule.WATT_ENGINE.get().asItem()) && Assembly.parts(built).size() == 4, "It can be built with either: " + built);
            BlockPos at = new BlockPos(2, 2, 2 + 2 * run);
            helper.setBlock(at.west(), IronworksModule.COPPER_BOILER.get());
            BoilerBlockEntity boiler = helper.getBlockEntity(at.west());
            SteamEngineBlockEntity engine = (SteamEngineBlockEntity) put(helper, player, built, at);
            helper.setBlock(at, engine.getBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
            engine = helper.getBlockEntity(at);
            helper.setBlock(at.east(), PowerModule.FLYWHEEL.get().defaultBlockState().setValue(ShaftBlock.AXIS, Direction.Axis.X));
            ((MechanicalBlockEntity) helper.getBlockEntity(at.east())).ensureJoined();
            for (int second = 0; second < 4; second++) {
                boiler.boiler().restore(3000, SteamRules.BoilerTier.COPPER.maxFireWatts() * 5, 1e8, 0, 0, false, true, true, 0);
                MechanicalNetwork.settle(level, helper.absolutePos(at));
            }
            helper.assertTrue(engine.stopped().equals("running"), "Steam is on: " + engine.stopped());
            speed[run] = engine.speed();
            boiler.boiler().extinguish();
            helper.setBlock(at.west(), Blocks.AIR);
        }
        helper.assertTrue(speed[1] > 5 * speed[0] && speed[1] > Shafting.LINE / 2, "Cast, all the steam goes past the piston; bored, it drives: " + speed[0] + " and " + speed[1]);
        helper.succeed();
    }

    /** 各做各的轴和机架配不上，要锉；锉好了能转，越转越松；存读、挖起来、拆开，松紧和用料都还在。 */
    @GameTest(template = "empty")
    public static void whatDoesNotFitIsFiledAndWhatIsGaugedGoesStraightIn(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = fitter(helper, "fit-filer");
        ItemStack shaft = sized(IronworksModule.STEEL_SHAFT.get(), 300, 80), frame = sized(IronworksModule.MACHINED_FRAME.get(), 250, 80);
        ItemStack gear = new ItemStack(IronworksModule.CUT_GEAR.get()), cylinder = new ItemStack(IronworksModule.BORED_CYLINDER.get());
        ItemStack built = MatterGameTests.craft(level, 2, 2, List.of(shaft, gear, cylinder, frame));
        double weight = Weights.kg(shaft) + Weights.kg(frame) + Weights.kg(gear) + Weights.kg(cylinder);
        helper.assertTrue(built.is(IronworksModule.HIGH_PRESSURE_ENGINE.get().asItem()) && Math.abs(Weights.kg(built) - weight) < 1e-6, "The engine weighs its parts");

        BlockPos at = new BlockPos(3, 2, 3);
        MechanicalBlockEntity engine = put(helper, player, built, at);
        helper.assertTrue(engine.bearingStuck() && engine.bearingFeel().equals("stuck") && engine.drag() > 1e5, "Turned by eye, shaft and frame will not go together");
        ItemStack file = new ItemStack(ToolKind.FILE.tool());
        int strokes = 0;
        for (; strokes < 60 && !player.getMainHandItem().isEmpty() | strokes == 0 && engine.bearing().fit().tight() < Fits.EASY - 1e-6; strokes++) click(helper, player, at, file);
        helper.assertTrue(strokes >= 8 && strokes < 30 && !engine.bearingStuck() && file.getDamageValue() == strokes, "A dozen strokes of the file: " + strokes);
        double fitted = engine.bearing().fit().gap();
        click(helper, player, at, file);
        helper.assertTrue(engine.bearing().fit().gap() == fitted, "and not one more, or it would be loose");

        for (int second = 0; second < 3600; second++) engine.settled(turning(engine, 0.5));
        double worn = engine.bearing().fit().gap();
        helper.assertTrue(worn > fitted + 1 && !engine.bearingStuck(), "It wears as it runs: " + fitted + " to " + worn);
        engine.loadWithComponents(engine.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
        helper.assertTrue(Math.abs(engine.bearing().fit().gap() - worn) < 1e-6 && Assembly.parts(engine).size() == 4, "Saved and loaded");

        // Dug up, it is the same worn engine; put down and knocked apart, the same parts.
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_PICKAXE));
        engine.spin(0, 0);
        player.gameMode.destroyBlock(helper.absolutePos(at));
        ItemStack dug = lying(helper, at).stream().filter(stack -> stack.is(IronworksModule.HIGH_PRESSURE_ENGINE.asItem())).findFirst().orElse(ItemStack.EMPTY);
        helper.assertTrue(dug.has(FitModule.BUILT_OF.get()) && dug.has(FitModule.WORN.get()), "The item keeps its parts and its wear: " + dug.getComponentsPatch());
        clear(helper, at);
        engine = put(helper, player, dug.copy(), at);
        helper.assertTrue(Math.abs(engine.bearing().fit().gap() - worn) < 1e-6, "as worn as it was");

        // Worn out, it takes a bearing in the bored-out seat.
        engine.refit(new Fits.Bearing(new Fits.Running(Fits.WORN_OUT, 0), engine.bearing().journal(), 1, 293));
        helper.assertTrue(engine.bearingFeel().equals("worn_out") && engine.bearingStuck(), "Worn right through it stops");
        ItemStack gauged = sized(IronworksModule.BEARING.get(), 0, 5), hammer = new ItemStack(ToolKind.HAMMER.tool());
        click(helper, player, at, gauged.copy());
        helper.assertTrue(engine.bearingStuck() && !player.getMainHandItem().isEmpty(), "The cap has to come off first");
        click(helper, player, at, hammer);
        click(helper, player, at, gauged.copy());
        // The shaft in it is the one turned 0.3 mm full, so even a true bearing wants the file here; to a true shaft it goes straight in.
        helper.assertTrue(!player.getMainHandItem().is(gauged.getItem()) && Math.abs(engine.bearing().fit().gap() - (Fits.CLEARANCE - 300)) < 1e-6, "A new bearing meets the old shaft: " + engine.bearing().fit());
        double filings = player.getInventory().items.stream().filter(stack -> stack.is(ForgeModule.IRON_SCRAP.get())).mapToDouble(Weights::kg).sum();
        player.setShiftKeyDown(true);
        click(helper, player, at, new ItemStack(ToolKind.HAMMER.tool()));
        player.setShiftKeyDown(false);
        helper.assertBlockPresent(Blocks.AIR, at);
        List<ItemStack> apart = lying(helper, at);
        for (Item part : new Item[] {shaft.getItem(), frame.getItem(), gear.getItem(), cylinder.getItem()}) {
            helper.assertTrue(apart.stream().filter(stack -> stack.is(part)).mapToInt(ItemStack::getCount).sum() == 1, part + " comes back: " + apart);
        }
        double metal = apart.stream().filter(stack -> Parts.feature(stack) != null && !stack.is(gauged.getItem())).mapToDouble(Weights::kg).sum() + filings;
        helper.assertTrue(Math.abs(metal - weight) < 1e-3, "and with what was filed and worn off weighs what went in: " + metal + " of " + weight);
        helper.assertTrue(apart.stream().anyMatch(stack -> ItemStack.isSameItemSameComponents(stack, gauged)), "and so does the new bearing: " + apart);
        helper.succeed();
    }

    private static PowerSettlement.Result turning(MechanicalBlockEntity machine, double ratio) {
        machine.spin(ratio * Shafting.LINE, 0);
        return PowerSettlement.Result.turning(ratio);
    }

    private static List<ItemStack> lying(GameTestHelper helper, BlockPos at) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(at)).inflate(2)).stream().map(ItemEntity::getItem).toList();
    }

    private static void clear(GameTestHelper helper, BlockPos at) {
        helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(at)).inflate(2)).forEach(ItemEntity::discard);
    }

    /** 同一台车床：手量着车，轴粗细不一，叠不起来，配上要锉；挂上量规，件件一样，拿哪根都配得上。 */
    @GameTest(template = "empty")
    public static void aGaugeMakesPartsAlike(GameTestHelper helper) {
        BlockPos at = new BlockPos(2, 2, 2);
        helper.setBlock(at, IronworksModule.SCREW_LATHE.get());
        MachineToolBlockEntity lathe = helper.getBlockEntity(at);
        ItemStack steel = new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get(), 24);
        Workpieces.setComposition(steel, Compositions.of(new ItemStack(IronworksModule.STEEL_SHAFT.get())).scaled(1 / MachineTools.SHAFT_KEPT));
        Workpieces.setCarbon(steel, Profile.uniform(0.45));
        Workpieces.setSlag(steel, 0);
        lathe.choose(IronworksModule.STEEL_SHAFT.get());
        helper.assertTrue(lathe.insert(steel.copyWithCount(12)) == 12 && lathe.demandWatts() == 0, "No screw, no feed");
        lathe.installScrew(new ItemStack(IronworksModule.PRECISION_LEAD_SCREW.get()));
        List<ItemStack> byEye = turnAll(lathe);
        helper.assertTrue(byEye.size() > 1 && byEye.stream().allMatch(stack -> Parts.size(stack).spare() >= 0), "By eye no two lots are alike, and metal is left on every one: " + byEye);
        lathe.installMeasure(new ItemStack(FitModule.LIMIT_GAUGE.get()));
        lathe.insert(steel.copyWithCount(12));
        var registries = helper.getLevel().registryAccess();
        lathe.loadWithComponents(lathe.saveWithFullMetadata(registries), registries);
        List<ItemStack> gauged = turnAll(lathe);
        helper.assertTrue(gauged.size() == 1 && gauged.getFirst().getCount() == 12 && FitModule.verdict(Parts.size(gauged.getFirst())).equals("passes"), "To the gauge they are one pile: " + gauged);
        Fits.Running any = Assembly.fresh(List.of(gauged.getFirst(), sized(IronworksModule.BEARING.get(), 0, 32)), 293).fit();
        helper.assertTrue(any.tight() > Fits.EASY, "Any of them runs in any bearing: " + any);
        helper.assertTrue(byEye.stream().anyMatch(stack -> Assembly.fresh(List.of(stack, sized(IronworksModule.BEARING.get(), 0, 32)), 293).fit().tight() < 0), "The others want the file: " + byEye);
        // The first screw lathe, built on hand-held turning, shakes in its bushings; truer ones of the same shop mend it, two at a time.
        ServerPlayer player = fitter(helper, "fit-turner");
        ItemStack crude = sized(IronworksModule.TURNED_BUSHING.get(), 300, 250), better = sized(IronworksModule.TURNED_BUSHING.get(), 300, 50);
        ItemStack built = MatterGameTests.craft(helper.getLevel(), 3, 2, List.of(crude, new ItemStack(IronworksModule.GEAR_BLANK.get()), crude,
                ItemStack.EMPTY, new ItemStack(IronworksModule.MACHINE_FRAME.get()), ItemStack.EMPTY));
        BlockPos second = new BlockPos(5, 2, 2);
        MachineToolBlockEntity first = (MachineToolBlockEntity) put(helper, player, built, second);
        first.installScrew(new ItemStack(IronworksModule.PRECISION_LEAD_SCREW.get()));
        double shaken = first.setup(1).form();
        helper.assertTrue(first.setup(1).worst() == MachineTools.Cause.SPINDLE, "Its spindle is the trouble: " + first.setup(1));
        click(helper, player, second, better.copy());
        helper.assertTrue(first.setup(1).form() == shaken && player.getMainHandItem().getCount() == 1, "One bushing does not do for two");
        click(helper, player, second, sized(IronworksModule.TURNED_BUSHING.get(), 0, 50).copyWithCount(2));
        helper.assertTrue(first.setup(1).form() == shaken && player.getMainHandItem().getCount() == 2, "Standard ones are too wide for a shaft turned down to odd ones");
        click(helper, player, second, new ItemStack(ToolKind.HAMMER.tool()));
        click(helper, player, second, better.copyWithCount(2));
        helper.assertTrue(first.setup(1).form() < 0.8 * shaken && player.getInventory().countItem(IronworksModule.TURNED_BUSHING.get()) == 2
                && player.getInventory().items.stream().anyMatch(stack -> Parts.size(stack).equals(Parts.size(crude)) && stack.is(crude.getItem())), "The better pair goes in and the old pair comes out: " + shaken + " to " + first.setup(1).form());
        // Fast, the tool chatters; slow, it cuts truer.
        helper.assertTrue(lathe.setup(1.25).form() > lathe.setup(0.5).form() * 1.3, "Speed costs truth: " + lathe.setup(1.25).form() + " against " + lathe.setup(0.5).form());
        helper.succeed();
    }

    /** 两座厂各锉各的量规，各做一半，混着装不上；照同一副母规锉过，随手抽都装得上。夹具照首件做，头一件停下来等人看。 */
    @GameTest(template = "empty")
    public static void twoShopsNeedOneMasterGauge(GameTestHelper helper) {
        var level = helper.getLevel();
        ItemStack ours = Parts.sized(new ItemStack(FitModule.LIMIT_GAUGE.get()), new com.trtr.process.Size(60, 20)), theirs = Parts.sized(new ItemStack(FitModule.LIMIT_GAUGE.get()), new com.trtr.process.Size(-40, 20));
        ItemStack plate = Workpieces.convert(Workpieces.barOf(com.trtr.process.Steelmaking.pig(10, 0.6, 0.2, 0.5, 0)), ForgeModule.IRON_PLATE.get(), 1), file = new ItemStack(ToolKind.FILE.tool());
        ItemStack copied = MatterGameTests.craft(level, 3, 1, List.of(file, plate, ours));
        helper.assertTrue(copied.is(FitModule.LIMIT_GAUGE.get()) && Math.abs(Parts.deviation(copied) - 60) <= 10, "Filed to a master it is as far out as the master: " + Parts.size(copied));
        helper.assertTrue(MatterGameTests.craft(level, 2, 1, List.of(file, plate)).is(FitModule.LIMIT_GAUGE.get()), "Without one, by callipers");

        // Shafts from one shop, bearings from the other.
        BlockPos bench = new BlockPos(2, 2, 6);
        helper.setBlock(bench, FitModule.TRIAL_BENCH.get());
        helper.setBlock(bench.east(), Blocks.CHEST);
        helper.setBlock(bench.west(), Blocks.CHEST);
        net.minecraft.world.Container left = helper.getBlockEntity(bench.west()), right = helper.getBlockEntity(bench.east());
        BlockPos at = new BlockPos(2, 2, 2);
        helper.setBlock(at, IronworksModule.SCREW_LATHE.get());
        MachineToolBlockEntity lathe = helper.getBlockEntity(at);
        lathe.installScrew(new ItemStack(IronworksModule.PRECISION_LEAD_SCREW.get()));
        lathe.installMeasure(ours.copy());
        lathe.choose(IronworksModule.STEEL_SHAFT.get());
        lathe.insert(Workpieces.barOf(com.trtr.process.Steelmaking.pig(10, 0.45, 0.2, 0.6, 0)).copyWithCount(8));
        ItemStack shafts = turnAll(lathe).getFirst();
        helper.assertTrue(shafts.getCount() == 8 && Parts.size(shafts).spare() == 60, "Every shaft as thick as the gauge is wide: " + shafts);
        left.setItem(0, shafts);
        right.setItem(0, sized(IronworksModule.BEARING.get(), (int) Parts.spareOf(Parts.Feature.SEAT, Parts.deviation(theirs)), 5).copyWithCount(8));
        var strangers = TrialBenchBlock.trial(level, helper.absolutePos(bench), level.getRandom());
        right.setItem(0, sized(IronworksModule.BEARING.get(), (int) Parts.spareOf(Parts.Feature.SEAT, Parts.deviation(copied)), 5).copyWithCount(8));
        var kin = TrialBenchBlock.trial(level, helper.absolutePos(bench), level.getRandom());
        helper.assertTrue(strangers.of("stuck") == TrialBenchBlock.PAIRS && strangers.strokes() > 0 && kin.of("right") == TrialBenchBlock.PAIRS && kin.strokes() == 0, "Two standards: " + strangers + "; one: " + kin);
        ItemStack micrometer = new ItemStack(com.trtr.knowledge.KnowledgeModule.MICROMETER.get());
        micrometer.set(com.trtr.knowledge.KnowledgeModule.INSTRUMENT_ZERO.get(), -Parts.deviation(ours));
        helper.assertTrue(Parts.deviation(micrometer) == 60, "A micrometer set on our gauge works to our standard");

        // On the planer the work has to be held true: by eye it is not good enough for a gauge, in a fixture it is, and quicker.
        BlockPos cut = new BlockPos(6, 2, 2);
        helper.setBlock(cut, IronworksModule.PLANER.get());
        MachineToolBlockEntity planer = helper.getBlockEntity(cut);
        planer.installScrew(new ItemStack(IronworksModule.PRECISION_LEAD_SCREW.get()));
        ItemStack blank = new ItemStack(IronworksModule.GEAR_BLANK.get());
        planer.insert(blank.copy());
        helper.assertTrue(planer.setup(1).worst() == MachineTools.Cause.HOLD && !MachineTools.passes(planer.setup(1).form(), 20), "By eye: " + planer.setup(1));
        planer.installMeasure(new ItemStack(com.trtr.knowledge.KnowledgeModule.MICROMETER.get()));
        ItemStack first = turnAll(planer).getFirst();
        ItemStack fixture = MatterGameTests.craft(level, 3, 2, List.of(plate, first, plate, ItemStack.EMPTY, new ItemStack(ForgeModule.IRON_NAILS.get()), ItemStack.EMPTY));
        helper.assertTrue(fixture.is(FitModule.FIXTURE.get()) && FitModule.held(fixture) == IronworksModule.CUT_GEAR.get(), "A fixture round the first good piece: " + fixture);
        planer.installFixture(fixture);
        planer.installMeasure(new ItemStack(FitModule.LIMIT_GAUGE.get()));
        helper.setBlock(cut.above(), Blocks.REDSTONE_BLOCK);
        planer.insert(blank.copyWithCount(4));
        helper.assertTrue(planer.jigged() && MachineTools.passes(planer.setup(1).form(), 20), "Held in it: " + planer.setup(1));
        for (int second = 0; second < 100; second++) planer.settled(PowerSettlement.Result.turning(1));
        var registries = level.registryAccess();
        planer.loadWithComponents(planer.saveWithFullMetadata(registries), registries);
        helper.assertTrue(planer.awaitingInspection() && planer.input().getCount() == 3 && planer.demandWatts() == 0 && planer.jigged(), "It stops at the first piece: " + planer.input());
        planer.release();
        helper.assertTrue(turnAll(planer).stream().mapToInt(ItemStack::getCount).sum() == 4, "Passed, the rest follow");
        helper.succeed();
    }

    private static List<ItemStack> turnAll(MachineToolBlockEntity tool) {
        for (int second = 0; second < 200 && !tool.input().isEmpty(); second++) tool.settled(PowerSettlement.Result.turning(1));
        List<ItemStack> made = new ArrayList<>();
        while (!tool.output().isEmpty()) made.add(tool.takeOutput());
        return made;
    }

    private FitGameTests() {}
}
