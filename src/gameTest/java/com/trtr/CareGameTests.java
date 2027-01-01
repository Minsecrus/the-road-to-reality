package com.trtr;

import java.util.ArrayList;
import java.util.List;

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
import com.trtr.fit.Serviced;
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

    /** 按 due() 说的做：要什么给什么，一步接一步，直到它说好了。换下来的收在 tray 里。返回做了哪几步。 */
    private static List<String> mend(GameTestHelper helper, ServerPlayer hands, MechanicalBlockEntity machine, ItemStack shells, List<ItemStack> tray) {
        List<String> done = new ArrayList<>();
        for (Serviced.Repair due = Serviced.due(machine); due != null && done.size() < 8; due = Serviced.due(machine)) {
            ItemStack file = new ItemStack(ToolKind.FILE.tool()), grease = new ItemStack(LifeModule.TALLOW.get());
            ItemStack part = due.count() == 0 ? ItemStack.EMPTY : due.part().test(file) ? file : due.part().test(grease) ? grease : shells;
            helper.assertTrue(due.count() == 0 || due.part().test(part), "It asks for something it can take: " + due.job().getString() + " with " + part);
            if (due.first() == Serviced.First.STOP) machine.spin(0, 0);
            hands.setItemInHand(InteractionHand.MAIN_HAND, part);
            boolean worked = due.work().by(hands);
            hands.getInventory().items.stream().filter(stack -> !stack.isEmpty() && !stack.is(file.getItem())).map(ItemStack::copy).forEach(tray::add);
            hands.getInventory().clearContent();
            helper.assertTrue(worked, "The work gets done: " + due.sign().getString() + ", " + due.job().getString());
            done.add(due.job().getString());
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
        helper.assertTrue(Serviced.due(oiler) != null, "Empty over three shafts, it asks to be filled");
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
                    helper.assertTrue(Serviced.due(line.getFirst()).urgency() == Serviced.Urgency.BAD, "Nearly dry, they call for oil");
                    oiler.second();
                    for (int x = 0; x < 3; x++) {
                        helper.assertTrue(line.get(x).journal().oiling().oilMb() == Oiling.OIL_MB && line.get(x).journal().oiling().mineral() && Serviced.due(line.get(x)) == null, "The three it reaches are full of good oil");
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
        helper.assertTrue(Serviced.due(engine) == null, "Nothing is due on a new engine");
        click(helper, player, at, new ItemStack(ToolKind.HAMMER.tool()));
        engine.refit(new Fits.Bearing(new Fits.Running(Fits.WORN_OUT, 0), 0, 1, 293)); // the bare frame has had its day
        List<ItemStack> tray = new ArrayList<>();
        List<String> steps = mend(helper, player, engine, brass.copy(), new ArrayList<>());
        helper.assertTrue(steps.size() == 2 && Serviced.due(engine) == null && Assembly.parts(engine).stream().anyMatch(part -> part.is(bush)), "A brass, trued, and oiled: " + steps);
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
            Serviced.Repair due = Serviced.due(engine);
            if (warned < 0 && engine.vibration().level(Vibration.Sound.KNOCK) > Vibration.AUDIBLE) warned = point;
            if (engine.bearingFeel().equals("knocking")) knocked = point;
            helper.assertTrue(due != null && due.first() == Serviced.First.NOTHING, "Above all it wants oil: " + (due == null ? "nothing" : due.job().getString()));
        }
        helper.assertTrue(warned > 2 && knocked > warned + 2 && trace.get(warned) > trace.getFirst() + 0.08 && trace.getLast() > 1.15 * trace.getFirst(), "The chart climbs, the rod hears it at " + warned + ", anybody at " + knocked + ": " + trace);
        helper.assertTrue(Math.abs(next.heard().level(Vibration.Sound.KNOCK) - engine.vibration().level(Vibration.Sound.KNOCK) / 2) < 0.05, "Next door it sounds half as loud: " + next.heard().total());
        helper.assertTrue(next.vibration().level(Vibration.Sound.KNOCK) == 0 && engine.heard().level(Vibration.Sound.KNOCK) > next.heard().level(Vibration.Sound.KNOCK), "so the loudest is the one to open");

        steps = mend(helper, player, engine, brass.copy(), tray);
        helper.assertTrue(steps.size() == 3 && Serviced.due(engine) == null, "Oil, a brass, oil again: " + steps);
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
        Serviced.Repair due = Serviced.due(dynamo);
        helper.assertTrue(due != null && due.urgency() == Serviced.Urgency.STOPPED && due.part().test(new ItemStack(com.trtr.electric.ElectricModule.GRAPHITE_ELECTRODE.get())), "It asks for brushes");
        dynamo.spin(0, 0);
        click(helper, player, at, new ItemStack(com.trtr.electric.ElectricModule.GRAPHITE_ELECTRODE.get()));
        helper.assertTrue(dynamo.brushes().carbon() && dynamo.brushes().worn() == 0 && player.getMainHandItem().isEmpty(), "Graphite goes in");
        run(dynamo, dynamo.ratedSpeed(), 600);
        helper.assertTrue(dynamo.brushes().worn() < 0.01 && Serviced.due(dynamo) == null, "and hardly wears: " + dynamo.brushes());
        com.trtr.electric.InductionMotorBlockEntity motor = place(helper, at.east(3), com.trtr.electric.ElectricModule.INDUCTION_MOTOR.get().defaultBlockState());
        run(motor, motor.ratedSpeed(), 600);
        helper.assertTrue(motor.brushes().worn() == 0 && !motor.wants(new ItemStack(com.trtr.electric.ElectricModule.GRAPHITE_ELECTRODE.get())), "An induction motor has none");
        helper.succeed();
    }
}
