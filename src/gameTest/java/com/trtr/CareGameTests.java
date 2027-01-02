package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.PetroleumSubstances;
import com.trtr.component.Weights;
import com.trtr.control.ControlBlock;
import com.trtr.control.ControlModule;
import com.trtr.control.MountedBlock;
import com.trtr.control.RecorderBlockEntity;
import com.trtr.control.SenderBlockEntity;
import com.trtr.fit.Assembly;
import com.trtr.fit.FitModule;
import com.trtr.fit.Parts;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.ToolKind;
import com.trtr.ironworks.IronworksModule;
import com.trtr.life.LifeModule;
import com.trtr.measure.Quantity;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.PowerSettlement;
import com.trtr.power.DripOilerBlock;
import com.trtr.power.DripOilerBlockEntity;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.PowerModule;
import com.trtr.power.ShaftBlock;
import com.trtr.process.Fits;
import com.trtr.process.MachineTools;
import com.trtr.process.Oiling;
import com.trtr.process.Shafting;
import com.trtr.process.Size;
import com.trtr.process.Vibration;
import com.trtr.upkeep.Fault;
import com.trtr.upkeep.Mender;
import com.trtr.upkeep.Upkeep;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 看管一厂子的机器（docs/018 磨损与检修）：高处一桶油喂一整排轴承；振动画在纸上，该修什么问得到，照着做完就好；用旧了拆开翻新。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class CareGameTests {
    @SuppressWarnings("unchecked")
    private static <T> T place(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.getLevel().setBlockAndUpdate(helper.absolutePos(pos), state);
        T placed = (T) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
        if (placed instanceof MechanicalBlockEntity machine) machine.ensureJoined();
        return placed;
    }

    private static BlockState shaft() {
        return PowerModule.IRON_SHAFT.get().defaultBlockState().setValue(ShaftBlock.AXIS, Direction.Axis.X);
    }

    /** 让它以 speed 带着活转 seconds 秒。 */
    private static void run(MechanicalBlockEntity machine, double speed, int seconds) {
        for (int second = 0; second < seconds; second++) {
            machine.spin(speed, 0);
            machine.settled(PowerSettlement.Result.turning(speed / Shafting.LINE));
        }
    }

    private static void oil(GameTestHelper helper, MechanicalBlockEntity machine, double mb) {
        var registries = helper.getLevel().registryAccess();
        CompoundTag tag = machine.saveWithoutMetadata(registries), own = tag.getCompound("oiling");
        own.putDouble("oil", mb);
        tag.put("oiling", own);
        machine.loadWithComponents(tag, registries);
    }

    private static void click(GameTestHelper helper, ServerPlayer player, BlockPos pos, ItemStack held) {
        BlockPos at = helper.absolutePos(pos);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.gameMode.useItemOn(player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
    }

    /** 一个带着家伙的人：要什么从 kit 里拿，每一下都是真的右键；换下来、剩下来的都放进 tray。 */
    private record Fitter(ServerPlayer player, List<ItemStack> kit, List<ItemStack> tray) implements Mender {
        @Override
        public boolean click(BlockPos at, Direction face, Predicate<ItemStack> held, Predicate<ItemStack> offhand, boolean sneaking) {
            return with(held, offhand, sneaking, () -> player.gameMode.useItemOn(player, player.serverLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(at), face, at, false)).consumesAction());
        }

        @Override
        public boolean click(net.minecraft.world.entity.Entity vehicle, Predicate<ItemStack> held) {
            return with(held, null, false, () -> player.interactOn(vehicle, InteractionHand.MAIN_HAND).consumesAction());
        }

        private ItemStack take(Predicate<ItemStack> what) {
            ItemStack found = what == null ? ItemStack.EMPTY : kit.stream().filter(what).findFirst().orElse(ItemStack.EMPTY);
            if (!found.isEmpty()) kit.removeIf(stack -> stack == found);
            return found;
        }

        private boolean with(Predicate<ItemStack> held, Predicate<ItemStack> offhand, boolean sneaking, java.util.function.BooleanSupplier act) {
            player.getInventory().clearContent();
            ItemStack main = take(held), other = take(offhand);
            if (held != null && main.isEmpty()) return false;
            player.setItemInHand(InteractionHand.MAIN_HAND, main);
            player.setItemInHand(InteractionHand.OFF_HAND, other);
            player.setShiftKeyDown(sneaking);
            boolean done = act.getAsBoolean();
            player.setShiftKeyDown(false);
            for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                ItemStack stack = player.getInventory().getItem(slot);
                if (!stack.isEmpty()) (stack == main || stack == other ? kit : tray).add(stack.copy());
            }
            player.getInventory().clearContent();
            return done;
        }
    }

    private static Fitter fitter(ServerPlayer player, ItemStack... kit) {
        return new Fitter(player, new ArrayList<>(java.util.Arrays.stream(kit).map(ItemStack::copy).toList()), new ArrayList<>());
    }

    /** 问一处修一处，直到说好了。返回做了哪几样活。要的东西带不齐就是测试没备好。 */
    private static List<String> mend(GameTestHelper helper, Fitter who, BlockEntity machine) {
        List<String> done = new ArrayList<>();
        for (Fault due = Upkeep.due(machine); due != null && done.size() < 8; due = Upkeep.due(machine)) {
            if (due.first() == Fault.First.STOP && machine instanceof MechanicalBlockEntity turning) turning.spin(0, 0);
            else helper.assertTrue(due.first() == Fault.First.NOTHING, due.kind() + " can be got at: " + due.first());
            for (Fault.Spare spare : due.spares()) {
                helper.assertTrue(who.kit.stream().filter(spare.part()).mapToInt(ItemStack::getCount).sum() >= spare.count(), due.kind() + " wants " + spare.sample() + " × " + spare.count());
            }
            helper.assertTrue(due.repair() != null, "It can be mended: " + due.kind());
            due.repair().by(who);
            done.add(due.job());
        }
        return done;
    }

    /** 一桶润滑油架在上面，一根管子，一只滴油杯管着三格轴；旁边一格没人管的转干了。桶空了，杯子也空，看得见。 */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void oneTankOilsTheWholeLine(GameTestHelper helper) {
        List<MechanicalBlockEntity> line = new ArrayList<>();
        for (int x = 1; x <= 5; x++) line.add(place(helper, new BlockPos(x, 1, 3), shaft()));
        BlockPos cup = new BlockPos(2, 2, 3);
        DripOilerBlockEntity oiler = place(helper, cup, PowerModule.DRIP_OILER.get().defaultBlockState());
        helper.assertTrue(Upkeep.due(oiler) != null, "Empty over three shafts, it asks to be filled");
        place(helper, cup.above(), FluidModule.CERAMIC_PIPE.get().defaultBlockState());
        VesselBlockEntity barrel = place(helper, cup.above(2), FluidModule.block(com.trtr.fluid.VesselKind.LARGE_BARREL).defaultBlockState());
        barrel.setSolution(com.trtr.chem.Solution.water(500));
        helper.startSequence().thenIdle(60).thenExecute(() -> {
            helper.assertTrue(oiler.oilMb() == 0, "It takes no water");
            barrel.setSolution(Oils.of(Mixture.of(Heat.AMBIENT_K, PetroleumSubstances.ICOSANE, 2)));
        }).thenWaitUntil(() -> helper.assertTrue(helper.getBlockState(cup).getValue(DripOilerBlock.OIL) == 3, "Oil runs down the pipe into the glass: " + oiler.oilMb() + " from " + barrel.solution() + ", on the bottom " + barrel.sediment() + ", through " + helper.getBlockState(cup.above())))
                .thenExecute(() -> {
                    double there = Oils.volumeMb(Oils.layer(barrel.solution())) + oiler.oilMb(), dripped = 0;
                    for (MechanicalBlockEntity part : line) oil(helper, part, 5);
                    helper.assertTrue(Upkeep.due(line.getFirst()).urgency() == Fault.Urgency.BAD, "Nearly dry, they call for oil");
                    oiler.second();
                    for (int x = 0; x < 3; x++) {
                        helper.assertTrue(line.get(x).journal().oiling().oilMb() == Oiling.OIL_MB && line.get(x).journal().oiling().mineral() && Upkeep.due(line.get(x)) == null, "The three it reaches are full of good oil");
                        dripped += Oiling.OIL_MB - 5;
                    }
                    helper.assertTrue(line.get(3).journal().oiling().oilMb() == 5 && line.get(4).journal().oiling().dryness() > 0, "the two beyond are not");
                    helper.assertTrue(Math.abs(Oils.volumeMb(Oils.layer(barrel.solution())) + oiler.oilMb() + dripped - there) < 0.5, "What the bearings have is gone from bottle and barrel");
                    barrel.setSolution(com.trtr.chem.Solution.EMPTY);
                })
                .thenExecute(() -> {
                    for (int round = 0; round < 3; round++) {
                        for (MechanicalBlockEntity part : line) oil(helper, part, 0);
                        oiler.second();
                    }
                    helper.assertTrue(oiler.oilMb() == 0 && helper.getBlockState(cup).getValue(DripOilerBlock.OIL) == 0, "With the barrel empty the glass runs empty, for all to see");
                    ServerPlayer player = TestPlayers.survivor(helper, "care-oiler");
                    Vec3 stand = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 2, 5)));
                    player.moveTo(stand.x, stand.y, stand.z);
                    click(helper, player, cup, new ItemStack(LifeModule.TALLOW.get()));
                    helper.assertTrue(oiler.oilMb() == DripOilerBlockEntity.BOTTLE_MB && !oiler.mineral() && player.getMainHandItem().isEmpty(), "Tallow goes in by hand");
                    ItemStack dug = net.minecraft.world.level.block.Block.getDrops(helper.getBlockState(cup), helper.getLevel(), helper.absolutePos(cup), oiler).getFirst();
                    helper.assertTrue(dug.get(PowerModule.BOTTLED_OIL.get()) != null && dug.get(PowerModule.BOTTLED_OIL.get()).mb() == 250, "and stays in it when it is taken down: " + dug);
                }).thenSucceed();
    }

    /**
     * 一台高压机，装着铜瓦，隔壁一格轴。变送器抵在机座上，振动画在远处的纸上，一点点往上爬。换瓦照它自己说的做。
     * 换了几回瓦，轴也磨细了，新瓦装上去不再合适；拆开，轴上磨床光一光，重拼起来：屑和零件加起来还是原来那么重。
     */
    @GameTest(template = "empty")
    public static void anOldEngineIsHeardMendedAndMadeGood(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = TestPlayers.survivor(helper, "care-fitter");
        Vec3 stand = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 6)));
        player.moveTo(stand.x, stand.y, stand.z);
        Item bush = IronworksModule.TURNED_BUSHING.get();
        ItemStack brass = Parts.sized(new ItemStack(bush), new Size(0, 30));
        List<ItemStack> made = List.of(Parts.sized(new ItemStack(IronworksModule.STEEL_SHAFT.get()), new Size(0, 20)), new ItemStack(IronworksModule.CUT_GEAR.get()),
                new ItemStack(IronworksModule.BORED_CYLINDER.get()), new ItemStack(IronworksModule.MACHINED_FRAME.get()));
        ItemStack built = MatterGameTests.craft(level, 2, 2, made);
        BlockPos at = new BlockPos(2, 2, 2);
        BlockState state = ((net.minecraft.world.item.BlockItem) built.getItem()).getBlock().defaultBlockState();
        MechanicalBlockEntity engine = place(helper, at, state);
        engine.applyComponentsFromItemStack(built);
        MechanicalBlockEntity next = place(helper, at.east(), shaft());

        // The head on its bed, a wire, and a strip chart.
        SenderBlockEntity head = place(helper, at.above(), ControlModule.TRANSMITTER.get().defaultBlockState().setValue(MountedBlock.FACING, Direction.DOWN));
        head.dial(Quantity.VIBRATION, 0);
        BlockPos wire = at.above(2), cabinet = wire.west();
        place(helper, wire, com.trtr.signal.SignalModule.SIGNAL_WIRE.get().defaultBlockState());
        RecorderBlockEntity chart = place(helper, cabinet, ControlModule.CHART_RECORDER.get().defaultBlockState().setValue(ControlBlock.FACING, Direction.WEST));
        for (Direction face : Direction.Plane.HORIZONTAL) { // its back to the wire, whichever way the test lies
            chart = place(helper, cabinet, ControlModule.CHART_RECORDER.get().defaultBlockState().setValue(ControlBlock.FACING, face));
            if (helper.absolutePos(cabinet).relative(face.getOpposite()).equals(helper.absolutePos(wire))) break;
        }
        chart.settings(Quantity.VIBRATION, 0, RecorderBlockEntity.Feed.LEVEL, 1);

        // First a brass of our own, the way it asks for none yet: a new machine is silent.
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        helper.assertTrue(Upkeep.due(engine) == null, "Nothing is due on a new engine");
        engine.refit(new Fits.Bearing(new Fits.Running(Fits.WORN_OUT, 0), 0, 1, 293)); // the bare frame has had its day
        ItemStack maul = new ItemStack(ToolKind.HAMMER.tool()), tallow = new ItemStack(LifeModule.TALLOW.get(), 8), file = new ItemStack(ToolKind.FILE.tool());
        List<String> steps = mend(helper, fitter(player, brass, maul, tallow, file), engine);
        helper.assertTrue(steps.equals(List.of("shell")) && engine.journal().oiling().dryness() == 0 && Upkeep.due(engine) == null && Assembly.parts(engine).stream().anyMatch(part -> part.is(bush)), "A brass, trued and oiled in one visit: " + steps);
        double weight = 0;
        for (ItemStack part : Assembly.parts(engine)) weight += Weights.kg(part);

        double first = engine.bearing().fit().play();
        List<Double> trace = new ArrayList<>();
        int warned = -1, knocked = -1;
        oil(helper, engine, 6);
        for (int point = 0; point < 300 && knocked < 0; point++) {
            run(engine, Shafting.LINE, 20);
            next.spin(Shafting.LINE, 0);
            head.second();
            chart.settled(LIVE, 1, 0);
            trace.add(chart.reading());
            Fault due = Upkeep.due(engine);
            if (warned < 0 && engine.vibration().level(Vibration.Sound.KNOCK) > Vibration.AUDIBLE) warned = point;
            if (engine.bearingFeel().equals("knocking")) knocked = point;
            helper.assertTrue(due != null && due.first() == Fault.First.NOTHING && due.job().equals(Upkeep.OILING), "Above all it wants oil: " + due);
        }
        helper.assertTrue(warned > 2 && knocked > warned + 2 && trace.get(warned) > trace.getFirst() + 0.08 && trace.getLast() > 1.15 * trace.getFirst(), "The chart climbs, the rod hears it at " + warned + ", anybody at " + knocked + ": " + trace);
        helper.assertTrue(Math.abs(next.heard().level(Vibration.Sound.KNOCK) - engine.vibration().level(Vibration.Sound.KNOCK) / 2) < 0.05, "Next door it sounds half as loud: " + next.heard().total());
        helper.assertTrue(next.vibration().level(Vibration.Sound.KNOCK) == 0 && engine.heard().level(Vibration.Sound.KNOCK) > next.heard().level(Vibration.Sound.KNOCK), "so the loudest is the one to open");

        Fitter who = fitter(player, brass, maul, tallow, file);
        List<ItemStack> tray = who.tray;
        steps = mend(helper, who, engine);
        helper.assertTrue(steps.getFirst().equals(Upkeep.OILING) && steps.get(1).startsWith("shell") && Upkeep.due(engine) == null, "Oil as it turns; then it stands for a brass: " + steps);
        double second = engine.bearing().fit().play();
        helper.assertTrue(second > first + 20, "The same brass is slacker now, for the shaft has worn: " + first + " and " + second);

        // Taken down, everything is there.
        ItemStack hammer = new ItemStack(ToolKind.HAMMER.tool());
        engine.spin(0, 0);
        player.setShiftKeyDown(true);
        click(helper, player, at, hammer);
        player.setShiftKeyDown(false);
        helper.assertBlockPresent(Blocks.AIR, at);
        List<ItemStack> apart = level.getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(at)).inflate(2)).stream().map(ItemEntity::getItem).toList();
        ItemStack worn = apart.stream().filter(stack -> stack.is(IronworksModule.STEEL_SHAFT.get())).findFirst().orElse(ItemStack.EMPTY);
        helper.assertTrue(Parts.size(worn).spare() < -20, "The shaft comes out thin: " + Parts.size(worn));
        double metal = -Weights.kg(brass); // one brass more went in than it was first weighed with
        for (ItemStack stack : apart) if (Parts.feature(stack) != null || stack.is(ForgeModule.IRON_SCRAP.get()) || stack.is(TRTRItems.CRUDE_COPPER.get())) metal += Weights.kg(stack);
        for (ItemStack stack : tray) if (stack.is(bush) || stack.is(ForgeModule.IRON_SCRAP.get()) || stack.is(TRTRItems.CRUDE_COPPER.get())) metal += Weights.kg(stack);
        helper.assertTrue(Math.abs(metal - weight) < 2e-3, "Parts and filings weigh what went in: " + metal + " of " + weight);

        // Ground true it is thinner still: a standard brass is slack on it, one left full and filed is not. So one tells a rebuilt engine from a new one.
        MachineTools.Setup grinder = new MachineTools.Setup(MachineTools.Tool.GRINDER, 20, 0.8, Fits.CLEARANCE);
        ItemStack ground = IronworksModule.machining(MachineTools.Tool.GRINDER, worn, IronworksModule.STEEL_SHAFT.get(), MachineTools.cut(grinder, MachineTools.Measuring.MICROMETER, Parts.size(worn).spare(), Double.NaN, 0)).part();
        helper.assertTrue(Parts.size(ground).form() < 20 && Parts.size(ground).spare() < Parts.size(worn).spare() && Assembly.thinShaft(List.of(ground), 0) > MachineTools.TOLERANCE / 2, "Ground: " + Parts.size(ground));
        double slack = Assembly.fresh(List.of(ground, brass), 293).fit().play(), full = Assembly.fresh(List.of(ground, Parts.sized(new ItemStack(bush), new Size(-Parts.size(ground).spare(), 30))), 293).fit().play();
        helper.assertTrue(slack > full + 20 && full < 2 * Fits.CLEARANCE, "slack " + slack + ", made for it " + full);
        helper.succeed();
    }

    private static final ElectricSettlement.Result LIVE = new ElectricSettlement.Result(4000, 25, 0, 0, 1);

    /** 直流发电机的铜刷子磨到头就没了电，换上石墨的又发；感应电动机没有刷子。 */
    @GameTest(template = "empty")
    public static void brushesWearDownAndCutTheCurrent(GameTestHelper helper) {
        ServerPlayer player = TestPlayers.survivor(helper, "care-brushes");
        BlockPos at = new BlockPos(2, 2, 2);
        Vec3 stand = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(2, 2, 4)));
        player.moveTo(stand.x, stand.y, stand.z);
        com.trtr.electric.DynamoBlockEntity dynamo = place(helper, at, com.trtr.electric.ElectricModule.DYNAMO.get().defaultBlockState());
        dynamo.setBrushes(new com.trtr.electric.WoundMachineBlockEntity.Brushes(0.998, false));
        int seconds = 0;
        for (; !dynamo.brushesSpent() && seconds < 600; seconds++) run(dynamo, dynamo.ratedSpeed(), 1);
        helper.assertTrue(seconds > 10 && dynamo.brushesSpent() && dynamo.demandWatts() == 0, "After " + seconds + " s they are gone, and no current comes");
        Fault due = Upkeep.due(dynamo);
        helper.assertTrue(due != null && due.urgency() == Fault.Urgency.STOPPED && due.spares().getFirst().part().test(new ItemStack(com.trtr.electric.ElectricModule.GRAPHITE_ELECTRODE.get())), "It asks for brushes");
        dynamo.spin(0, 0);
        click(helper, player, at, new ItemStack(com.trtr.electric.ElectricModule.GRAPHITE_ELECTRODE.get()));
        helper.assertTrue(dynamo.brushes().carbon() && dynamo.brushes().worn() == 0 && player.getMainHandItem().isEmpty(), "Graphite goes in");
        run(dynamo, dynamo.ratedSpeed(), 600);
        helper.assertTrue(dynamo.brushes().worn() < 0.01 && Upkeep.due(dynamo) == null, "and hardly wears: " + dynamo.brushes());
        com.trtr.electric.InductionMotorBlockEntity motor = place(helper, at.east(3), com.trtr.electric.ElectricModule.INDUCTION_MOTOR.get().defaultBlockState());
        run(motor, motor.ratedSpeed(), 600);
        helper.assertTrue(motor.brushes().worn() == 0 && !motor.wants(new ItemStack(com.trtr.electric.ElectricModule.GRAPHITE_ELECTRODE.get())), "An induction motor has none");
        helper.succeed();
    }

    /** 改一处存档里的数，当作用了很久。 */
    private static void worn(GameTestHelper helper, BlockEntity machine, java.util.function.Consumer<CompoundTag> change) {
        var registries = helper.getLevel().registryAccess();
        CompoundTag tag = machine.saveWithoutMetadata(registries);
        change.accept(tag);
        machine.loadWithComponents(tag, registries);
    }

    /** 颚板、钢球、车刀、剪切销、两种炉衬、罐壁：各自说得出毛病和要的东西，拿着要的东西右键就好，用完再问就没有了。 */
    @GameTest(template = "empty")
    public static void whateverWearsAsksForWhatItNeeds(GameTestHelper helper) {
        ServerPlayer player = TestPlayers.survivor(helper, "care-rounds");
        Vec3 stand = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 2, 4)));
        player.moveTo(stand.x, stand.y, stand.z);
        ItemStack maul = new ItemStack(ToolKind.HAMMER.tool()), plate = new ItemStack(IronworksModule.JAW_PLATE.get()), balls = new ItemStack(com.trtr.dressing.DressingModule.GRINDING_BALLS.get()),
                nails = new ItemStack(ForgeModule.IRON_NAILS.get(), 8), keen = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "iron_chisel_head"))), silica = new ItemStack(IronworksModule.SILICA_BRICK.get(), 64), bricks = new ItemStack(net.minecraft.world.item.Items.BRICKS, 16);

        com.trtr.dressing.DressingMachineBlockEntity crusher = place(helper, new BlockPos(1, 2, 1), com.trtr.dressing.DressingModule.JAW_CRUSHER.get().defaultBlockState());
        helper.assertTrue(Upkeep.due(crusher) == null, "Never fitted with plates, it wants none");
        ItemStack smooth = plate.copy();
        smooth.setDamageValue(smooth.getMaxDamage() - 1);
        crusher.fitPlate(smooth);
        helper.assertTrue(Upkeep.due(crusher).kind().equals("jaws.worn") && Upkeep.due(crusher).urgency() == Fault.Urgency.SOON, "Nearly smooth");
        ItemStack ore = com.trtr.component.Compositions.with(TRTRItems.MALACHITE_CHUNK.get(), Mixture.of(293, com.trtr.chem.TRTRSubstances.MALACHITE, 4));
        crusher.insert(ore.copyWithCount(8));
        run(crusher, Shafting.MILL, 30);
        helper.assertTrue(Upkeep.due(crusher).kind().equals("jaws.gone"), "then gone: " + Upkeep.due(crusher));
        helper.assertTrue(mend(helper, fitter(player, plate), crusher).equals(List.of("jaws")), "A new pair");

        com.trtr.dressing.DressingMachineBlockEntity mill = place(helper, new BlockPos(3, 2, 1), com.trtr.dressing.DressingModule.BALL_MILL.get().defaultBlockState());
        mill.insert(com.trtr.dressing.Grains.crushed(ore, com.trtr.process.GrainSize.COARSE).copyWithCount(4));
        helper.assertTrue(Upkeep.due(mill) != null && Upkeep.due(mill).urgency() == Fault.Urgency.STOPPED && mend(helper, fitter(player, balls), mill).equals(List.of("balls")) && mill.balls() > 0, "Balls for the mill");

        com.trtr.ironworks.MachineToolBlockEntity lathe = place(helper, new BlockPos(5, 2, 1), IronworksModule.SCREW_LATHE.get().defaultBlockState());
        ItemStack blunt = keen.copy();
        com.trtr.forge.Workpieces.setWear(blunt, 1);
        lathe.installCutter(blunt);
        Fitter turner = fitter(player, keen);
        helper.assertTrue(mend(helper, turner, lathe).equals(List.of("cutter")) && lathe.dullness() == 0 && turner.tray.size() == 1 && com.trtr.forge.Workpieces.wear(turner.tray.getFirst()) == 1, "A keen one in, the blunt one out to be ground");

        com.trtr.power.TransmissionBlockEntity flange = place(helper, new BlockPos(7, 2, 1), shaft());
        for (int nail = 0; nail < 2; nail++) click(helper, player, new BlockPos(7, 2, 1), nails.copyWithCount(1));
        worn(helper, flange, tag -> tag.putBoolean("sheared", true));
        Fitter smith = fitter(player, nails);
        helper.assertTrue(mend(helper, smith, flange).equals(List.of("pins")) && flange.pins() == 2 && !flange.sheared(), "As many new nails as there were");
        flange.spin(Shafting.LINE, 0);
        flange.settled(new PowerSettlement.Result(PowerSettlement.Line.REST, 1, Shafting.LINE, 1, 9000, 9000));
        helper.assertTrue(flange.sheared() && Upkeep.due(flange).kind().equals("pins.again") && Upkeep.due(flange).repair() == null, "Gone again at once: that is for the owner to look into: " + Upkeep.due(flange));

        com.trtr.ironworks.ConverterBlockEntity converter = place(helper, new BlockPos(1, 2, 4), IronworksModule.ACID_CONVERTER.get().defaultBlockState());
        worn(helper, converter, tag -> tag.putDouble("lining_wear", 0.7 * com.trtr.process.Steelmaking.CONVERTER_LINING_MOL));
        helper.assertTrue(Upkeep.due(converter).first() == Fault.First.NOTHING && mend(helper, fitter(player, silica), converter).equals(List.of("line")) && converter.liningLeft() > 0.5, "Silica brick for the converter: " + converter.liningLeft());

        BlockPos hearth = new BlockPos(6, 2, 5);
        helper.setBlock(hearth, com.trtr.lime.LimeModule.KILN_HEARTH.get());
        for (int y = 1; y <= 3; y++) for (Direction side : Direction.Plane.HORIZONTAL) helper.setBlock(hearth.above(y).relative(side), Blocks.BRICKS);
        com.trtr.lime.KilnHearthBlockEntity kiln = helper.getBlockEntity(hearth);
        helper.assertTrue(kiln.structureValid() && Upkeep.due(kiln) == null, "A sound kiln: " + kiln.structureStatus().getString());
        worn(helper, kiln, tag -> tag.getCompound("furnace").putDouble("lining_lost", 0.7 * kiln.params().liningCapacity()));
        helper.assertTrue(mend(helper, fitter(player, bricks), kiln).equals(List.of("line")) && kiln.structureStatus().getString().contains("100%"), "and brick for the kiln, before it falls in: " + kiln.structureStatus().getString());

        VesselBlockEntity tank = place(helper, new BlockPos(1, 2, 6), FluidModule.block(com.trtr.fluid.VesselKind.IRON_TANK).defaultBlockState());
        worn(helper, tank, tag -> tag.putInt("integrity", 20));
        helper.assertTrue(mend(helper, fitter(player, maul, new ItemStack(ForgeModule.IRON_PLATE.get(), 4)), tank).stream().allMatch("patch"::equals) && tank.integrity() > 50, "A patch on the tank: " + tank.integrity());
        helper.succeed();
    }
}
