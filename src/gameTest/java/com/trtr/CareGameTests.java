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
    private static List<String> mend(GameTestHelper helper, Fitter who, Object machine) {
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

    /** 锻模、电极、皮带、丝杠、木齿、活塞环和法兰里的软圈：坏了都上同一本账，换上要的就好；不合用的填料塞不进去，换下来的还是旧的。 */
    @GameTest(template = "empty")
    public static void diesElectrodesBeltsCogsAndPackingToo(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = TestPlayers.survivor(helper, "care-shop");
        Vec3 stand = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 2, 4)));
        player.moveTo(stand.x, stand.y, stand.z);
        ItemStack maul = new ItemStack(ToolKind.HAMMER.tool()), tallow = new ItemStack(LifeModule.TALLOW.get(), 8);

        com.trtr.steel.DropHammerBlockEntity hammer = place(helper, new BlockPos(1, 2, 1), com.trtr.steel.SteelModule.DROP_HAMMER.get().defaultBlockState());
        ItemStack die = new ItemStack(com.trtr.steel.SteelModule.FORGING_DIE.get()), other = die.copy();
        die.set(com.trtr.steel.SteelModule.DIE.get(), "gear_blank");
        other.set(com.trtr.steel.SteelModule.DIE.get(), "nails");
        ItemStack smooth = die.copy();
        smooth.setDamageValue(com.trtr.process.DieForging.DIE_LIFE - 10);
        helper.assertTrue(Upkeep.due(hammer) == null, "Never given a die, it wants none");
        hammer.fit(smooth);
        Fault due = Upkeep.due(hammer);
        helper.assertTrue(due.kind().equals("die.worn") && due.spares().getFirst().part().test(die) && !due.spares().getFirst().part().test(other), "Another of the same shape: " + due);
        helper.assertTrue(mend(helper, fitter(player, die), hammer).equals(List.of("die")) && hammer.die().getDamageValue() == 0, "A sharp die");

        com.trtr.electric.ElectricFurnaceBlockEntity arc = place(helper, new BlockPos(3, 2, 1), com.trtr.electric.ElectricModule.ARC_FURNACE.get().defaultBlockState());
        helper.assertTrue(Upkeep.due(arc) == null, "A cold empty furnace wants nothing");
        arc.setOn(true);
        helper.assertTrue(Upkeep.due(arc).urgency() == Fault.Urgency.STOPPED && mend(helper, fitter(player, new ItemStack(com.trtr.electric.ElectricModule.GRAPHITE_ELECTRODE.get())), arc).equals(List.of("electrode")), "Switched on, it wants an electrode");
        arc.setOn(false);

        com.trtr.ironworks.MachineToolBlockEntity lathe = place(helper, new BlockPos(5, 2, 1), IronworksModule.SCREW_LATHE.get().defaultBlockState());
        ItemStack screw = Parts.sized(new ItemStack(IronworksModule.LEAD_SCREW.get()), new Size(0, 60));
        lathe.installScrew(screw.copy());
        helper.assertTrue(Upkeep.due(lathe) == null, "A rough screw is as it was made");
        worn(helper, lathe, tag -> tag.putDouble("screw_worn", 120));
        Fitter turner = fitter(player, screw);
        helper.assertTrue(mend(helper, turner, lathe).equals(List.of("screw")) && lathe.screwForm() == 60 && Parts.size(turner.tray.getFirst()).form() > 150, "The old one comes out as slack as it was: " + lathe.screwForm() + " " + Parts.size(turner.tray.getFirst()));

        com.trtr.power.PulleyBlockEntity near = place(helper, new BlockPos(7, 2, 1), PowerModule.PULLEY.get().defaultBlockState()), far = place(helper, new BlockPos(7, 2, 4), PowerModule.PULLEY.get().defaultBlockState());
        ItemStack belt = new ItemStack(PowerModule.DRIVE_BELT.get());
        helper.assertTrue(near.linkTo(far) && Upkeep.due(near) == null, "A new belt");
        near.beltRan(0.1, 9e9, false);
        helper.assertTrue(near.beltWorn() > 0.3 && near.beltWorn() == far.beltWorn() && near.beltPull() < 0.7 * Shafting.LEATHER_BELT_PULL, "Worn thin it pulls less: " + near.beltWorn());
        while (near.beltWorn() < 0.5) near.beltRan(0.1, 1e9, false);
        Fitter strapper = fitter(player, belt);
        helper.assertTrue(mend(helper, strapper, near).equals(List.of("belt")) && near.beltWorn() == 0 && com.trtr.forge.Workpieces.wear(strapper.tray.getFirst()) >= 0.5F, "A new one, and the thin one is as thin as it was: " + strapper.tray);
        near.beltRan(1, 1e11, true);
        near.settled(PowerSettlement.Result.turning(1));
        helper.assertTrue(near.partner() == null && Upkeep.due(near).urgency() == Fault.Urgency.STOPPED && mend(helper, fitter(player, belt), near).equals(List.of("belt")) && near.partner() != null, "Parted, another is hung");

        com.trtr.power.TransmissionBlockEntity box = place(helper, new BlockPos(1, 2, 4), PowerModule.GEARBOX.get().defaultBlockState());
        double loss = box.loss(), sound = box.vibration().total();
        worn(helper, box, tag -> tag.putDouble("teeth", 0.5));
        box.ensureJoined();
        box.spin(Shafting.MILL, 0);
        helper.assertTrue(box.loss() > 1.3 * loss && box.vibration().level(Vibration.Sound.RATTLE) > Vibration.AUDIBLE, "Thin cogs rattle and waste: " + box.loss());
        box.settled(new PowerSettlement.Result(PowerSettlement.Line.REST, 1, Shafting.MILL, 1, 0, 0.5 * Shafting.GEARBOX_TORQUE));
        helper.assertTrue(box.apart(), "and half as thick they strip at half what new ones bear");
        box = place(helper, new BlockPos(3, 2, 4), PowerModule.GEARBOX.get().defaultBlockState());
        worn(helper, box, tag -> tag.putDouble("teeth", 0.5));
        box.ensureJoined();
        List<String> cogs = mend(helper, fitter(player, maul, tallow, new ItemStack(PowerModule.WOODEN_GEAR.get())), box);
        helper.assertTrue(cogs.equals(List.of("gears")) && box.teeth() == 0 && !box.apart() && box.journal().oiling().dryness() == 0, "A fresh gear, trued and greased: " + cogs + " " + box.teeth());

        // ---- windings answer by what the insulation says of itself; a flywheel near bursting is for its owner
        com.trtr.dressing.MagneticSeparatorBlockEntity magnet = place(helper, new BlockPos(1, 2, 6), com.trtr.dressing.DressingModule.MAGNETIC_SEPARATOR.get().defaultBlockState());
        com.trtr.electric.MotorBlockEntity motor = place(helper, new BlockPos(3, 2, 6), com.trtr.electric.ElectricModule.ELECTRIC_MOTOR.get().defaultBlockState());
        helper.assertTrue(Upkeep.due(magnet) == null && Upkeep.due(motor) == null, "Dry and new");
        magnet.skin().rules().breakDown(false);
        ((com.trtr.electric.Insulated) motor.electricNode()).skin().rules().breakDown(true);
        helper.assertTrue(Upkeep.due(motor).kind().equals("winding.punctured") && Upkeep.due(motor).repair() == null, "A motor is rewound at a bench: " + Upkeep.due(motor));
        helper.assertTrue(mend(helper, fitter(player, new ItemStack(com.trtr.electric.ElectricModule.OVERHEAD_WIRE.asItem(), 2)), magnet).equals(List.of("rewind")) && magnet.skin().sound(), "A magnet where it stands");
        com.trtr.power.FlywheelBlockEntity wheel = place(helper, new BlockPos(7, 2, 6), PowerModule.FLYWHEEL.get().defaultBlockState());
        wheel.spin(0.5 * Shafting.FLYWHEEL_HUMS, 0);
        helper.assertTrue(Upkeep.due(wheel) == null, "Quick, but well within its strength");
        wheel.swayed(0.6 * Shafting.FLYWHEEL_HUMS, 100);
        helper.assertTrue(Upkeep.due(wheel).kind().equals("flywheel") && Upkeep.due(wheel).repair() == null, "Swaying on top of that its rim is strained: " + Upkeep.due(wheel));
        wheel.spin(0, 0);

        com.trtr.ironworks.SteamEngineBlockEntity engine = place(helper, new BlockPos(5, 2, 4), IronworksModule.HIGH_PRESSURE_ENGINE.get().defaultBlockState());
        helper.assertTrue(engine.kept() == 1 && Upkeep.due(engine) == null, "New rings");
        worn(helper, engine, tag -> tag.putDouble("packing_worn", 1));
        helper.assertTrue(engine.kept() < 0.7 && engine.status().getString().contains("piston") && Upkeep.due(engine).kind().equals("packing.steam"), "Worn rings let the steam by: " + engine.kept() + " " + engine.status().getString());
        Fitter hemp = fitter(player, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "hemp_fiber")), 2));
        hemp.click(helper.absolutePos(new BlockPos(5, 2, 4)), held -> true);
        helper.assertTrue(hemp.kit.getFirst().getCount() == 2 && engine.packing() == com.trtr.process.Packing.RINGS, "Hemp would scorch in it: " + hemp.kit);
        Fitter fireman = fitter(player, new ItemStack(com.trtr.engine.EngineModule.PISTON.get()));
        helper.assertTrue(mend(helper, fireman, engine).equals(List.of("piston")) && engine.kept() == 1 && fireman.tray.getFirst().is(ForgeModule.IRON_SCRAP.get()), "A piston with new rings, the old one is scrap: " + fireman.tray);
        worn(helper, engine, tag -> tag.putDouble("packing_worn", 0.7));
        ItemStack dug = net.minecraft.world.level.block.Block.getDrops(engine.getBlockState(), level, engine.getBlockPos(), engine).getFirst();
        helper.setBlock(new BlockPos(5, 2, 4), Blocks.AIR);
        {
            BlockPos at = helper.absolutePos(new BlockPos(5, 2, 4));
            level.setBlockAndUpdate(at, ((net.minecraft.world.item.BlockItem) dug.getItem()).getBlock().defaultBlockState());
            MechanicalBlockEntity again = (MechanicalBlockEntity) level.getBlockEntity(at);
            again.applyComponentsFromItemStack(dug);
            net.minecraft.world.item.BlockItem.updateCustomBlockEntityTag(level, null, at, dug);
            level.getBlockState(at).getBlock().setPlacedBy(level, at, level.getBlockState(at), null, dug);
            helper.assertTrue(Math.abs(again.packingWorn() - 0.7) < 0.06, "Dug up and set down it is no newer: " + again.packingWorn() + " " + dug.getComponents());
        }
        helper.succeed();
    }

    /** 汽车和内燃机车：缺机油、活塞环磨薄、胎快跑穿，问一处修一处，右键就好；缸压表量得出环还剩多少；换下来的旧胎装回去还是旧的。 */
    @GameTest(template = "empty")
    public static void lorriesAndLocomotivesAreMendedLikeAnyMachine(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = TestPlayers.survivor(helper, "care-garage");
        Vec3 stand = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 2, 5)));
        player.moveTo(stand.x, stand.y, stand.z);
        ItemStack tyres = new ItemStack(com.trtr.engine.EngineModule.LEATHER_TYRE.get(), 4), piston = new ItemStack(com.trtr.engine.EngineModule.PISTON.get()), tallow = new ItemStack(LifeModule.TALLOW.get(), 8);
        com.trtr.engine.Lorry lorry = new com.trtr.engine.Lorry(com.trtr.engine.EngineModule.LORRY.get(), level);
        Vec3 at = helper.absoluteVec(new Vec3(4.5, 2, 2.5));
        lorry.moveTo(at.x, at.y, at.z, 180, 0);
        level.addFreshEntity(lorry);
        lorry.fitTyres(tyres);
        com.trtr.process.EngineRules.Motor motor = lorry.motor();
        motor.addOil(1000);
        helper.assertTrue(Upkeep.due(lorry) == null, "Nothing is due on a new lorry: " + Upkeep.due(lorry));
        double fresh = motor.compression();

        var state = motor.state();
        motor.restore(new com.trtr.process.EngineRules.State(state.fuel(), state.water(), state.kelvin(), 50, 0.6, -1, false, state.radiator(), false, "cold"));
        CompoundTag tag = lorry.saveWithoutId(new CompoundTag());
        tag.putDouble("Travelled", 0.9 * com.trtr.engine.Tyres.of(tyres).lifeMetres());
        lorry.load(tag);
        helper.assertTrue(motor.compression() < 0.85 && motor.compression() < fresh && motor.compression() > 0.3, "Thin rings squeeze less: " + motor.compression());
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(IronworksModule.PRESSURE_GAUGE.get()));
        helper.assertTrue(player.interactOn(lorry, InteractionHand.MAIN_HAND).consumesAction() && player.getMainHandItem().getCount() == 1, "The gauge is screwed in and taken out again");
        Fitter mechanic = fitter(player, tyres, piston, tallow);
        List<String> done = mend(helper, mechanic, lorry);
        helper.assertTrue(done.containsAll(List.of("piston", "engine_oil", "tyres")) && Upkeep.due(lorry) == null && motor.wear() == 0 && motor.compression() == fresh, "A piston, oil and tyres: " + done);
        ItemStack old = mechanic.tray.stream().filter(stack -> stack.is(tyres.getItem())).findFirst().orElseThrow();
        helper.assertTrue(old.getCount() == 4 && com.trtr.forge.Workpieces.wear(old) >= 0.9F && mechanic.tray.stream().anyMatch(stack -> stack.is(ForgeModule.IRON_SCRAP.get())), "The bald ones and the old piston are handed back as they are: " + mechanic.tray);
        lorry.fitTyres(old);
        helper.assertTrue(Upkeep.due(lorry).job().equals("tyres") && com.trtr.forge.Workpieces.wear(lorry.tyres()) == 0, "Put back they are no newer");
        lorry.discard();

        com.trtr.engine.MotorLocomotive loco = new com.trtr.engine.MotorLocomotive(com.trtr.engine.EngineModule.MOTOR_LOCOMOTIVE.get(), level);
        helper.setBlock(new BlockPos(4, 2, 2), Blocks.RAIL);
        loco.moveTo(at.x, at.y, at.z, 0, 0);
        level.addFreshEntity(loco);
        var cold = loco.motor().state();
        loco.motor().restore(new com.trtr.process.EngineRules.State(cold.fuel(), cold.water(), cold.kelvin(), 900, 1, -1, false, cold.radiator(), false, "seized"));
        helper.assertTrue(Upkeep.due(loco).urgency() == Fault.Urgency.STOPPED && mend(helper, fitter(player, piston, tallow), loco).contains("piston") && loco.motor().wear() == 0 && !loco.motor().stopped().equals("seized"), "A seized locomotive gets a piston: " + loco.motor().stopped());
        loco.discard();
        helper.succeed();
    }

    /** 蒸汽机、飞轮、两格铁轴、又一只飞轮和一台吃力的机器：停着敲一锤就听得出临界转速，开起来果然在那儿哆嗦；法兰里垫上橡胶，再开就稳了。 */
    @GameTest(template = "empty")
    public static void aLineAtItsCriticalSpeedShuddersUntilSoftened(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = TestPlayers.survivor(helper, "care-critical");
        Vec3 stand = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 2, 4)));
        player.moveTo(stand.x, stand.y, stand.z);
        BlockPos at = new BlockPos(1, 2, 2);
        place(helper, at.west(), IronworksModule.STEEL_BOILER.get().defaultBlockState());
        com.trtr.ironworks.BoilerBlockEntity boiler = helper.getBlockEntity(at.west());
        com.trtr.ironworks.SteamEngineBlockEntity engine = place(helper, at, IronworksModule.HIGH_PRESSURE_ENGINE.get().defaultBlockState().setValue(com.trtr.power.MachineBlock.FACING, Direction.NORTH));
        BlockState wheel = PowerModule.FLYWHEEL.get().defaultBlockState().setValue(ShaftBlock.AXIS, Direction.Axis.X), rod = PowerModule.IRON_SHAFT.get().defaultBlockState().setValue(ShaftBlock.AXIS, Direction.Axis.X);
        List<MechanicalBlockEntity> line = new ArrayList<>(List.<MechanicalBlockEntity>of(engine, place(helper, at.east(1), wheel), place(helper, at.east(2), rod), place(helper, at.east(3), rod), place(helper, at.east(4), wheel),
                place(helper, at.east(5), com.trtr.latechem.LateChemModule.AIR_LIQUEFIER.get().defaultBlockState().setValue(com.trtr.power.MachineBlock.FACING, Direction.NORTH))));
        engine.fitGovernor();
        // What one needs to reckon it beforehand is on the items; and no part of a shaft line is too odd to be read.
        java.util.function.Function<net.minecraft.world.level.ItemLike, String> tells = item -> new ItemStack(item).getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(level), player, net.minecraft.world.item.TooltipFlag.NORMAL).toString();
        helper.assertTrue(tells.apply(PowerModule.FLYWHEEL.get()).contains("shaft_numbers', args=[1472, 160]") && tells.apply(PowerModule.IRON_SHAFT.get()).contains("args=[245, 0.1]") && tells.apply(IronworksModule.HIGH_PRESSURE_ENGINE.get()).contains("pulses', args=[2]"), "Stiffness, inertia and pushes: " + tells.apply(PowerModule.IRON_SHAFT.get()) + tells.apply(IronworksModule.HIGH_PRESSURE_ENGINE.get()));
        for (net.minecraft.world.level.block.Block block : net.minecraft.core.registries.BuiltInRegistries.BLOCK) if (block instanceof com.trtr.power.MechBlock) tells.apply(block);
        double own = Shafting.toRpm(engine.ring(Shafting.rpm(2000)).getFirst()) / 2;
        helper.assertTrue(own > 120 && own < 200, "Struck, it tells where the engine will shake it: " + own + " r/min");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(PowerModule.LISTENING_ROD.get()));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ToolKind.HAMMER.tool()));
        BlockPos shaftAt = helper.absolutePos(at.east(2));
        helper.assertTrue(player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(shaftAt), Direction.UP, shaftAt, false)).consumesAction(), "With the rod and a hammer");
        player.getInventory().clearContent();

        int warned = -1, wrung = -1;
        double shaking = 0;
        for (int second = 0; second < 300 && wrung < 0; second++) {
            steam(level, boiler, engine);
            if (level.getBlockState(shaftAt).isAir() || level.getBlockState(shaftAt.east()).isAir()) wrung = second;
            Fault due = line.stream().map(Upkeep::due).filter(java.util.Objects::nonNull).findFirst().orElse(null);
            if (warned >= 0 || wrung >= 0 || due == null) continue;
            warned = second;
            shaking = shudder(line);
            helper.assertTrue(due.job().equals(MechanicalBlockEntity.RETUNE) && due.repair() == null && line.stream().anyMatch(part -> part.status().getString().contains("critical")), "It shudders, and that is for its owner: " + due);
        }
        helper.assertTrue(warned >= 0 && shaking >= 4.5 && wrung > warned + 3, "It shudders a good while before it wrings the shaft off: warned at " + warned + " s with " + shaking + " mm/s, gone at " + wrung + " s, critical " + own);
        for (int second = 0; second < 5; second++) steam(level, boiler, engine);
        helper.assertTrue(shudder(List.of(engine)) < 1, "What is left of the line is still: " + shudder(List.of(engine)) + " mm/s; warned at " + warned + " s, gone at " + wrung);

        engine.spin(0, 0);
        for (int x = 2; x <= 3; x++) line.set(x, place(helper, at.east(x), rod));
        line.forEach(part -> part.spin(0, 0));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(com.trtr.polymer.PolymerModule.VULCANISED_RUBBER.get()));
        player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(shaftAt), Direction.UP, shaftAt, false));
        helper.assertTrue(level.getBlockState(shaftAt).getValue(com.trtr.power.FlangedShaftBlock.FLANGE) == com.trtr.power.FlangedShaftBlock.Flange.RUBBER && player.getMainHandItem().isEmpty(), "Rubber in the flange");
        helper.assertTrue(Shafting.toRpm(engine.ring(Shafting.rpm(2000)).getFirst()) / 2 < 0.6 * own, "and the critical speed lies far below");
        double worst = 0;
        for (int second = 0; second < 120; second++) {
            steam(level, boiler, engine);
            if (second > 60) worst = Math.max(worst, shudder(line));
        }
        double speed = Shafting.toRpm(line.getLast().speed());
        helper.assertTrue(speed > 120 && worst < 2 && level.getBlockState(shaftAt).getValue(com.trtr.power.FlangedShaftBlock.FLANGE) == com.trtr.power.FlangedShaftBlock.Flange.RUBBER, "At the same speed it runs quietly: " + worst + " mm/s at " + speed + " " + level.getBlockState(shaftAt));
        helper.succeed();
    }

    private static void steam(ServerLevel level, com.trtr.ironworks.BoilerBlockEntity boiler, MechanicalBlockEntity engine) {
        boiler.boiler().restore(3000, 1e8, 1e8, 0, 0, false, true, true, 0);
        com.trtr.power.MechanicalNetwork.settle(level, engine.getBlockPos());
    }

    private static double shudder(List<MechanicalBlockEntity> line) {
        return line.stream().mapToDouble(part -> part.vibration().level(Vibration.Sound.SHUDDER)).max().orElse(0);
    }
}
