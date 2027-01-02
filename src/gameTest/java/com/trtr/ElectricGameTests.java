package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Composition;
import com.trtr.electric.ApplianceBlockEntity;
import com.trtr.electric.BatteryBlockEntity;
import com.trtr.electric.CellBlockEntity;
import com.trtr.process.CellTrial;
import com.trtr.scene.CellMenu;
import com.trtr.scene.CellState;
import com.trtr.scene.ScenePayloads;
import net.minecraft.server.level.ServerPlayer;
import com.trtr.electric.ConductorBlockEntity;
import com.trtr.electric.ElectricEndpoint;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.electric.ElectricModule;
import com.trtr.electric.ElectricNetwork;
import com.trtr.electric.LampBlock;
import com.trtr.electric.MotorBlockEntity;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.GasHolderBlockEntity;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.PowerSettlement;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.MechanicalNetwork;
import com.trtr.power.PowerModule;
import com.trtr.power.ProcessorBlockEntity;
import com.trtr.power.ShaftBlock;
import com.trtr.power.SourceBlockEntity;
import com.trtr.power.WheelBlock;
import com.trtr.process.ElectricHeat;
import com.trtr.process.ElectricSources;
import com.trtr.process.Electrolysis;
import com.trtr.process.MechanicalPower;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 电与电解模块的接线测试（docs/014 M4c，docs/018 电）。数值规则由 JUnit 覆盖（ElectricRulesTest、
 * ElectricSettlementTest），这里验证方块、电网、流体容器、气体收集与规则的连接。
 * 用 ElectricNetwork.settle / MechanicalNetwork.settle 直接推进一秒；要跑很多库仑的地方直接调用电解槽的
 * electrolyse，不等真实时间。服务器自己的每秒结算可能在测试中途多推一步，累计量的断言都留了余地。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class ElectricGameTests {
    private static final double K = Heat.AMBIENT_K;
    /** One mol of electrons a second through a single-tank cell. */
    private static final double FARADAY_AMPERES = Electrolysis.COULOMBS_PER_MOL;

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "electric-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8;
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(new BlockPos(4, 1, 7)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    /** Use the main-hand item (or an empty hand) on the block at pos, the way a click would. */
    private static void use(GameTestHelper helper, FakePlayer player, BlockPos relative, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos pos = helper.absolutePos(relative);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        BlockState state = helper.getBlockState(relative);
        var result = state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        if (result == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            state.useWithoutItem(helper.getLevel(), player, hit);
        }
    }

    /** Place a block and make its node join its networks at once (onLoad would only come next tick). */
    @SuppressWarnings("unchecked")
    private static <T> T place(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.setBlock(pos, state);
        Object entity = helper.getBlockEntity(pos);
        if (entity instanceof MechanicalBlockEntity mechanical) {
            helper.assertTrue(mechanical.ensureJoined(), "Mechanical node joins at " + pos);
        }
        if (entity instanceof ElectricEndpoint endpoint) {
            helper.assertTrue(endpoint.ensureElectricJoined(), "Electric node joins at " + pos);
        }
        return (T) entity;
    }

    private static <T> T place(GameTestHelper helper, BlockPos pos, Block block) {
        return place(helper, pos, block.defaultBlockState());
    }

    /** Neighbours placed later change a node's links; make every electric block in the template look again. */
    private static void rewire(GameTestHelper helper) {
        for (int x = 0; x < 9; x++) {
            for (int y = 1; y < 6; y++) {
                for (int z = 0; z < 9; z++) {
                    if (helper.getLevel().getBlockEntity(helper.absolutePos(new BlockPos(x, y, z))) instanceof ElectricEndpoint endpoint) {
                        endpoint.refreshElectricLinks();
                    }
                }
            }
        }
    }

    private static ElectricSettlement.Result settle(GameTestHelper helper, BlockPos pos) {
        ElectricSettlement.Result result = ElectricNetwork.settle(helper.getLevel(), helper.absolutePos(pos));
        helper.assertTrue(result != null, "There is an electric network at " + pos);
        return result;
    }

    private static PowerSettlement.Result spin(GameTestHelper helper, BlockPos pos) {
        return MechanicalNetwork.settle(helper.getLevel(), helper.absolutePos(pos));
    }

    private static Mixture mix(Object... parts) {
        Mixture mixture = Mixture.empty(K);
        for (int i = 0; i < parts.length; i += 2) {
            mixture = mixture.plus((Substance) parts[i], ((Number) parts[i + 1]).doubleValue());
        }
        return mixture;
    }

    private static boolean near(double actual, double expected, double tolerance) {
        return Math.abs(actual - expected) <= tolerance;
    }

    private static ConductorBlockEntity wire(GameTestHelper helper, BlockPos pos, Mixture metal) {
        ConductorBlockEntity wire = place(helper, pos, ElectricModule.OVERHEAD_WIRE.get());
        wire.setComposition(Composition.of(metal));
        return wire;
    }

    private static Mixture pureCopper() {
        return mix(TRTRSubstances.COPPER, 1.25);
    }

    /** Crucible copper: 1% iron by mass. */
    private static Mixture crucibleCopper() {
        return mix(TRTRSubstances.COPPER, 99 / 63.546, TRTRSubstances.IRON, 1 / 55.845);
    }

    private static BatteryBlockEntity chargedBattery(GameTestHelper helper, BlockPos pos, double joules) {
        BatteryBlockEntity battery = place(helper, pos, ElectricModule.LEAD_ACID_BATTERY.get());
        battery.fill();
        battery.setStoredJoules(joules);
        return battery;
    }

    private static VesselBlockEntity vessel(GameTestHelper helper, BlockPos pos, VesselKind kind, Solution solution) {
        helper.setBlock(pos, FluidModule.block(kind));
        VesselBlockEntity vessel = (VesselBlockEntity) helper.getBlockEntity(pos);
        vessel.setSolution(solution);
        return vessel;
    }

    private static GasHolderBlockEntity holder(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos, FluidModule.GAS_HOLDER.get());
        return (GasHolderBlockEntity) helper.getBlockEntity(pos);
    }

    /**
     * An overshot wheel four blocks tall at (1, 1..4, 1) with eight sources on top (1600 W), a shaft at (1,1,2)
     * and a dynamo at (1,1,3). Returns the water positions, to be drained before the test ends.
     */
    private static List<BlockPos> wheelAndDynamo(GameTestHelper helper) {
        BlockPos base = new BlockPos(1, 1, 1);
        for (int i = 0; i < 4; i++) {
            place(helper, base.above(i), PowerModule.OVERSHOT_WHEEL.get().defaultBlockState().setValue(WheelBlock.AXIS, Direction.Axis.Z));
        }
        List<BlockPos> water = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            BlockPos pos = base.above(4).east(i);
            helper.setBlock(pos, Blocks.WATER);
            water.add(pos);
        }
        com.trtr.water.Waters.openSpring(helper.getLevel(), helper.absolutePos(water.getFirst()), 400_000);
        // the wheel turns slowly and a dynamo wants to be quick: a five-to-one pair of gears between them
        place(helper, new BlockPos(1, 1, 2), PowerModule.GEARBOX.get().defaultBlockState().setValue(com.trtr.power.GearboxBlock.AXIS, Direction.Axis.Z)
                .setValue(com.trtr.power.GearboxBlock.RATIO, 5));
        place(helper, DYNAMO, ElectricModule.DYNAMO.get());
        return water;
    }

    private static final BlockPos DYNAMO = new BlockPos(2, 1, 2);

    private static void drain(GameTestHelper helper, List<BlockPos> water) {
        for (BlockPos pos : water) helper.setBlock(pos, Blocks.AIR);
        for (int i = 0; i < 4; i++) {
            if (helper.getBlockEntity(new BlockPos(1, 1 + i, 1)) instanceof SourceBlockEntity wheel) wheel.recheckWater();
        }
    }

    // ---- conductors

    /** Six charged cells in a stack: one alone cannot push hundreds of amperes, its plates will not let it. */
    private static void bank(GameTestHelper helper, BlockPos corner) {
        for (BlockPos pos : BlockPos.betweenClosed(corner.offset(-1, 0, 0), corner.offset(0, 2, 0))) {
            chargedBattery(helper, pos.immutable(), ElectricSources.LEAD_ACID_JOULES);
        }
    }

    @GameTest(template = "empty")
    public static void overloadBlowsTheFuseOrBurnsTheWire(GameTestHelper helper) {
        FakePlayer player = player(helper);
        // With a fuse: battery - wire - fuse - wire - arc furnace asking for 60 kW (545 A).
        bank(helper, new BlockPos(1, 1, 1));
        wire(helper, new BlockPos(2, 1, 1), pureCopper());
        BlockPos fusePos = new BlockPos(3, 1, 1);
        ConductorBlockEntity fuse = place(helper, fusePos, ElectricModule.FUSE_BOX.get());
        wire(helper, new BlockPos(4, 1, 1), pureCopper());
        BlockPos furnacePos = new BlockPos(5, 1, 1);
        ElectricFurnaceBlockEntity furnace = place(helper, furnacePos, ElectricModule.ARC_FURNACE.get());
        rewire(helper);
        helper.assertTrue(furnace.electricNode().demandWatts() == 0, "No electrodes, no arc");
        helper.assertTrue(furnace.insert(new ItemStack(ElectricModule.GRAPHITE_ELECTRODE.get())), "An electrode goes in");
        furnace.setSetpoint(ElectricHeat.ARC_K);
        furnace.setOn(true);
        ElectricSettlement.Result surge = settle(helper, furnacePos);
        helper.assertTrue(near(surge.demand(), 60_000, 1e-6) && surge.ratio() > 0.5, "The furnace pulls hundreds of amperes: " + surge);
        helper.assertTrue(fuse.isOpen(), "The fuse blows");
        helper.assertBlockPresent(ElectricModule.OVERHEAD_WIRE.get(), new BlockPos(2, 1, 1));
        helper.assertBlockPresent(ElectricModule.OVERHEAD_WIRE.get(), new BlockPos(4, 1, 1));
        ElectricSettlement.Result dead = settle(helper, furnacePos);
        helper.assertTrue(dead.ratio() == 0 && dead.generation() == 0, "Past the blown fuse the line is dead");
        // A new link closes it again.
        use(helper, player, fusePos, new ItemStack(ElectricModule.FUSE_LINK.get()));
        helper.assertTrue(!fuse.isOpen() && player.getMainHandItem().isEmpty(), "A new fuse link is fitted");
        furnace.setOn(false);
        helper.assertTrue(settle(helper, furnacePos).demand() == 0 && !fuse.isOpen(), "With the furnace off nothing trips");

        // Without a fuse: the wire itself burns through in one place, and sets the planks beside it alight.
        bank(helper, new BlockPos(1, 1, 5));
        List<BlockPos> line = List.of(new BlockPos(2, 1, 5), new BlockPos(3, 1, 5));
        for (BlockPos span : line) {
            wire(helper, span, pureCopper());
            helper.setBlock(span.south(), Blocks.OAK_PLANKS);
        }
        ElectricFurnaceBlockEntity second = place(helper, new BlockPos(4, 1, 5), ElectricModule.ARC_FURNACE.get());
        rewire(helper);
        second.insert(new ItemStack(ElectricModule.GRAPHITE_ELECTRODE.get()));
        second.setSetpoint(ElectricHeat.ARC_K);
        second.setOn(true);
        settle(helper, new BlockPos(4, 1, 5));
        BlockPos burnt = line.stream().filter(span -> helper.getBlockState(span).is(Blocks.FIRE)).findFirst().orElse(null);
        helper.assertTrue(burnt != null, "The wire next to wood burns and lights it");
        helper.assertTrue(line.stream().filter(span -> helper.getBlockState(span).is(ElectricModule.OVERHEAD_WIRE.get())).count() == 1, "Once it has parted there is no current left to burn the other");
        helper.assertTrue(settle(helper, new BlockPos(4, 1, 5)).ratio() == 0, "And the furnace is cut off");
        for (BlockPos span : line) {
            helper.setBlock(span, Blocks.AIR);
            helper.setBlock(span.south(), Blocks.AIR);
        }

        // A switch is a fuse you work by hand; meters read what passes.
        chargedBattery(helper, new BlockPos(6, 3, 1), ElectricSources.LEAD_ACID_JOULES);
        BlockPos switchPos = new BlockPos(6, 3, 2);
        ConductorBlockEntity knife = place(helper, switchPos, ElectricModule.KNIFE_SWITCH.get());
        ConductorBlockEntity ammeter = place(helper, new BlockPos(6, 3, 3), ElectricModule.AMMETER.get());
        ConductorBlockEntity voltmeter = place(helper, new BlockPos(6, 4, 3), ElectricModule.VOLTMETER.get());
        BlockPos lampPos = new BlockPos(6, 3, 4);
        place(helper, lampPos, ElectricModule.ARC_LAMP.get());
        rewire(helper);
        settle(helper, lampPos);
        helper.assertTrue(near(ammeter.amperes(), 500.0 / 110, 1e-6) && near(voltmeter.volts(), 110, 1e-9), "Ammeter and voltmeter read the lamp circuit");
        helper.assertTrue(ammeter.analogSignal() == 1 && voltmeter.analogSignal() == 15, "And say so to a comparator");
        use(helper, player, switchPos, ItemStack.EMPTY);
        helper.assertTrue(knife.isOpen() && settle(helper, lampPos).ratio() == 0 && voltmeter.volts() == 0, "The open switch cuts the lamp off");
        use(helper, player, switchPos, ItemStack.EMPTY);
        helper.assertTrue(!knife.isOpen() && settle(helper, lampPos).ratio() == 1.0, "Closed again, it lights");
        helper.succeed();
    }

    // ---- sources

    @GameTest(template = "empty")
    public static void dynamoChargesBatteryWhichThenLightsALamp(GameTestHelper helper) {
        FakePlayer player = player(helper);
        List<BlockPos> water = wheelAndDynamo(helper);
        wire(helper, new BlockPos(2, 1, 3), pureCopper());
        BlockPos batteryPos = new BlockPos(3, 1, 3);
        BatteryBlockEntity battery = place(helper, batteryPos, ElectricModule.LEAD_ACID_BATTERY.get());
        BlockPos switchPos = new BlockPos(4, 1, 3);
        ConductorBlockEntity knife = place(helper, switchPos, ElectricModule.KNIFE_SWITCH.get());
        BlockPos lampPos = new BlockPos(5, 1, 3);
        ApplianceBlockEntity lamp = place(helper, lampPos, ElectricModule.INCANDESCENT_LAMP.get());
        rewire(helper);
        use(helper, player, switchPos, ItemStack.EMPTY);
        helper.assertTrue(knife.isOpen(), "The lamp is switched off");

        // A dry battery is only a box of lead: it has to be filled with acid.
        spin(helper, DYNAMO);
        settle(helper, batteryPos);
        helper.assertTrue(battery.battery() == null && battery.storedJoules() == 0, "No acid, no storage");
        ItemStack weak = new ItemStack(FluidModule.item(VesselKind.WOODEN_BUCKET));
        FluidItems.setContent(weak, Solution.of(900, FluidSubstances.SULFURIC_ACID, 1));
        use(helper, player, batteryPos, weak);
        helper.assertTrue(!battery.isFilled(), "Acid under 30% will not do");
        ItemStack acid = new ItemStack(FluidModule.item(VesselKind.WOODEN_BUCKET));
        FluidItems.setContent(acid, Solution.of(600, FluidSubstances.SULFURIC_ACID, 3.6));
        double before = FluidItems.content(acid).volumeMb();
        use(helper, player, batteryPos, acid);
        helper.assertTrue(battery.isFilled() && near(before - FluidItems.content(player.getMainHandItem()).volumeMb(),
                ElectricSources.LEAD_ACID_FILL_MB, 1), "250 mB of 37% acid fills it");

        double absorbed = 0;
        for (int i = 0; i < 40; i++) {
            spin(helper, DYNAMO);
            absorbed += Math.max(0, -settle(helper, batteryPos).battery());
        }
        helper.assertTrue(absorbed > 5000, "The dynamo charges the battery: " + absorbed + " J taken");
        helper.assertTrue(battery.storedJoules() >= absorbed * 0.75 - 1e-6 && battery.storedJoules() <= absorbed * 0.75 + 1500,
                "Three quarters of what went in is stored: " + battery.storedJoules() + " of " + absorbed);
        helper.assertTrue(lamp.light() == 0, "The lamp is still off");

        // The river stops, the wheel and the dynamo run down; the battery carries the lamp.
        drain(helper, water);
        for (int i = 0; i < 60; i++) spin(helper, DYNAMO);
        use(helper, player, switchPos, ItemStack.EMPTY);
        double stored = battery.storedJoules();
        ElectricSettlement.Result night = settle(helper, lampPos);
        helper.assertTrue(night.generation() == 0 && near(night.battery(), 60, 1e-6) && night.ratio() == 1.0, "The battery feeds 60 W: " + night);
        helper.assertTrue(lamp.light() == 15, "The lamp is lit");
        helper.assertBlockProperty(lampPos, LampBlock.LEVEL, 15);
        helper.assertTrue(battery.storedJoules() < stored && battery.storedJoules() > stored - 200, "And runs down a little");
        battery.setStoredJoules(0);
        settle(helper, lampPos);
        helper.assertTrue(lamp.light() == 0, "A flat battery: darkness");
        helper.succeed();
    }

    /** One second of a dynamo on a shaft that has this much to give. */
    private static double turn(com.trtr.electric.DynamoBlockEntity dynamo, double shaft) {
        double asked = dynamo.demandWatts();
        dynamo.settled(PowerSettlement.Result.turning(1, Math.min(shaft, asked), shaft));
        return dynamo.shaftWatts();
    }

    /** 弱的一台先到顶，差的由强的补上；没人用电，轴上就不收功；蓄电池拆下来搬走，电和酸都还在。 */
    @GameTest(template = "empty")
    public static void theStrongDynamoMakesUpForTheWeakAndTheBatteryKeepsItsCharge(GameTestHelper helper) {
        com.trtr.electric.DynamoBlockEntity weak = place(helper, new BlockPos(1, 1, 1), ElectricModule.DYNAMO.get());
        com.trtr.electric.DynamoBlockEntity strong = place(helper, new BlockPos(1, 1, 4), ElectricModule.DYNAMO.get());
        for (int z = 1; z <= 4; z++) wire(helper, new BlockPos(2, 1, z), pureCopper());
        for (int z = 0; z < 6; z++) place(helper, new BlockPos(3, 1, z), ElectricModule.BUSBAR.get());
        for (int z = 0; z < 6; z++) place(helper, new BlockPos(4, 1, z), ElectricModule.ARC_LAMP.get());
        rewire(helper);
        BlockPos line = new BlockPos(2, 1, 2);
        double shaft = 0, sent = 0;
        ElectricSettlement.Result result = null;
        for (int second = 0; second < 30; second++) {
            shaft += turn(weak, 1000) * weak.efficiency() + turn(strong, 50_000) * strong.efficiency();
            result = settle(helper, line);
            sent += weak.sentWatts() + strong.sentWatts();
        }
        helper.assertTrue(result.demand() == 3000 && result.ratio() == 1.0, "Six arc lamps burn at full: " + result);
        helper.assertTrue(weak.sentWatts() > 20 && weak.sentWatts() < 1000 * weak.efficiency() && strong.sentWatts() > 2000,
                "Each gives by what it can: " + weak.sentWatts() + " W and " + strong.sentWatts() + " W");
        helper.assertTrue(shaft >= sent - 1e-6 && shaft - sent < 0.2 * 3000, "What the shafts gave went out on the line: " + shaft + " J in, " + sent + " J out");
        for (int z = 0; z < 6; z++) helper.setBlock(new BlockPos(4, 1, z), Blocks.AIR);
        for (int second = 0; second < 3; second++) {
            turn(weak, 1000);
            turn(strong, 50_000);
            settle(helper, line);
        }
        helper.assertTrue(turn(weak, 1000) == 0 && turn(strong, 50_000) == 0 && settle(helper, line).live(), "Nobody draws: the shafts turn free, the line stays live");

        BlockPos at = new BlockPos(6, 1, 6);
        BatteryBlockEntity battery = chargedBattery(helper, at, 123_400);
        List<ItemStack> drops = net.minecraft.world.level.block.Block.getDrops(helper.getBlockState(at), helper.getLevel(), helper.absolutePos(at), battery);
        helper.assertTrue(drops.size() == 1, "One battery comes up: " + drops);
        helper.setBlock(at, Blocks.AIR);
        helper.setBlock(at, ElectricModule.LEAD_ACID_BATTERY.get());
        BatteryBlockEntity again = helper.getBlockEntity(at);
        again.applyComponentsFromItemStack(drops.getFirst());
        helper.assertTrue(again.isFilled() && near(again.storedJoules(), 123_400, 100) && near(again.acidDensity(), ElectricSources.leadAcidDensity(0.617), 1e-3),
                "Set down elsewhere it has its acid and its charge: " + again.storedJoules() + " J, " + again.acidDensity());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void motorTurnsElectricityBackIntoShaftPower(GameTestHelper helper) {
        chargedBattery(helper, new BlockPos(1, 1, 1), ElectricSources.LEAD_ACID_JOULES);
        BlockPos motorPos = new BlockPos(2, 1, 1);
        MotorBlockEntity motor = place(helper, motorPos, ElectricModule.ELECTRIC_MOTOR.get());
        ProcessorBlockEntity saw = place(helper, new BlockPos(3, 1, 1), PowerModule.SAW.get());
        rewire(helper);
        helper.assertTrue(saw.insert(new ItemStack(Items.OAK_LOG, 2)) == 2, "Logs on the saw");
        helper.assertTrue(spin(helper, motorPos).ratio() == 0, "Nothing turns before the motor has current");
        for (int i = 0; i < 10; i++) {
            settle(helper, motorPos);
            spin(helper, motorPos);
        }
        PowerSettlement.Result shaft = motor.lastResult();
        helper.assertTrue(shaft.ratio() > 1 && shaft.ratio() < 1.05 && saw.output().getCount() > 0, "It comes up to speed and saws: " + shaft);
        helper.assertTrue(shaft.watts() > MechanicalPower.SAW_WATTS && shaft.watts() <= motor.electricWatts() * 0.85 + 1e-6,
                "The shaft gets 85% of the current's power and no more: " + shaft.watts() + " W of " + motor.electricWatts());
        helper.succeed();
    }

    // ---- electrolysis

    @GameTest(template = "empty")
    public static void hydrogenAndOxygenInOneHolderDetonate(GameTestHelper helper) {
        BlockPos cellPos = new BlockPos(4, 2, 4);
        vessel(helper, new BlockPos(4, 1, 4), VesselKind.STONEWARE_VAT, Solution.of(3000, FluidSubstances.POTASSIUM_HYDROXIDE, 3));
        CellBlockEntity cell = place(helper, cellPos, ElectricModule.WATER_ELECTROLYSER.get());
        BlockPos holderPos = cellPos.east();
        GasHolderBlockEntity holder = holder(helper, holderPos);
        // The oxygen side is piped up and over into the same holder.
        BlockPos anode = cellPos.west();
        for (BlockPos pipe : List.of(anode, anode.above(), cellPos.above(), holderPos.above())) {
            helper.setBlock(pipe, FluidModule.GAS_PIPE.get());
        }
        helper.assertTrue(!CellBlockEntity.explosive(holder.gas()), "An empty holder is safe");
        cell.electrolyse(2 * FARADAY_AMPERES, 1);
        helper.assertTrue(!helper.getBlockState(holderPos).is(FluidModule.GAS_HOLDER.get()),
                "Hydrogen and oxygen in one holder: it goes off, got " + helper.getBlockState(holderPos));
        helper.succeed();
    }

    private static void touch(ServerPlayer player, int part, int arg, ItemStack carried) {
        CellMenu menu = (CellMenu) player.containerMenu;
        menu.setCarried(carried);
        menu.act(player, new ScenePayloads.Act(menu.containerId, part, 0, false, arg, new byte[0]));
        menu.broadcastChanges();
    }

    /** 两只隔膜槽：推子一推整排换档；说多久以后盐水用完、到时候几度，照着真通电都兑现。挂阳极、倒桶、取产物都在界面里。 */
    @GameTest(template = "empty")
    public static void aCellIsSetAndForetoldOnItsScreen(GameTestHelper helper) {
        BlockPos first = new BlockPos(3, 2, 4), second = first.east();
        VesselBlockEntity vat = vessel(helper, first.below(), VesselKind.STONEWARE_VAT, Solution.of(3000, FluidSubstances.SODIUM_CHLORIDE, 15));
        vessel(helper, second.below(), VesselKind.STONEWARE_VAT, Solution.of(3000, FluidSubstances.SODIUM_CHLORIDE, 15));
        CellBlockEntity cell = place(helper, first, ElectricModule.DIAPHRAGM_CELL.get()), other = place(helper, second, ElectricModule.DIAPHRAGM_CELL.get());
        ServerPlayer player = TestPlayers.survivor(helper, "cell-screen");
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 1, 2))));
        cell.useEmpty(player);
        helper.assertTrue(player.containerMenu instanceof CellMenu, "An empty hand opens the cell");
        CellMenu menu = (CellMenu) player.containerMenu;
        touch(player, CellState.CURRENT, 4, ItemStack.EMPTY);
        helper.assertTrue(cell.ratedAmperes() == 1000 && other.ratedAmperes() == 1000, "The whole row changes over: " + cell.ratedAmperes() + ", " + other.ratedAmperes());

        var registries = helper.getLevel().registryAccess();
        CellState state = CellState.read(menu.cell().write(registries), registries);
        helper.assertTrue(state.cells() == 2 && state.ideal() > 20, "Two in the row, and room for many more: " + state.cells() + "/" + state.ideal());
        helper.assertTrue(state.tried(CellState.STRENGTH, 0.1).ideal() < state.ideal() / 2, "Weaker brine, fewer cells: " + state.tried(CellState.STRENGTH, 0.1).ideal());
        helper.assertTrue(near(state.cell().strength(cell.electrolyte()), state.cell().strength(state.liquor()), 1e-9), "and trying it changes nothing");
        CellTrial.Plan plan = state.trial();
        helper.assertTrue(plan.end() == CellTrial.End.SPENT && plan.seconds() > 60, "The brine will be spent: " + plan.end() + " in " + plan.seconds());
        int seconds = 0;
        for (; cell.ready() && seconds < 3600; seconds++) {
            cell.electrolyse(1000, 1);
            vat.stepSecond();
        }
        helper.assertTrue(Math.abs(seconds - plan.seconds()) <= 1, "Spent when it was said to be: " + seconds + ", " + plan.seconds());
        helper.assertTrue(Math.abs(vat.solution().temperatureK() - plan.last().kelvin()) < 1, "and as hot: " + vat.solution().temperatureK() + ", " + plan.last().kelvin());
        player.closeContainer();

        // Copper: the anode is hung and the sheets are taken off through the screen.
        helper.setBlock(first.above(2), FluidModule.block(VesselKind.LEAD_TANK));
        VesselBlockEntity tank = helper.getBlockEntity(first.above(2));
        tank.setSolution(Solution.of(3000, IntegrationGameTests.mix(FluidSubstances.COPPER_SULFATE, 3, FluidSubstances.SULFURIC_ACID, 3), 293));
        CellBlockEntity refinery = place(helper, first.above(3), ElectricModule.COPPER_REFINING_CELL.get());
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 4, 2))));
        refinery.useEmpty(player);
        ItemStack copper = new ItemStack(Items.COPPER_INGOT);
        menu = (CellMenu) player.containerMenu;
        CellState bare = menu.cell();
        helper.assertTrue(bare.with(copper) != bare && refinery.anode().isEmpty(), "Held over it, it is only tried");
        touch(player, CellMenu.TANK, 0, copper);
        helper.assertTrue(refinery.anode().totalMoles() > 9, "An ingot hangs as the anode: " + refinery.anode());
        refinery.electrolyse(1000, 1);
        for (int i = 0; i < 3000 && refinery.ready(); i++) refinery.electrolyse(1000, 1);
        touch(player, CellMenu.TANK, 0, ItemStack.EMPTY);
        helper.assertTrue(refinery.slime().isEmpty() && refinery.deposit().totalMoles() < 10, "Taken off: " + refinery.deposit().totalMoles());
        player.closeContainer();
        helper.succeed();
    }

    // ---- telegraph

    @GameTest(template = "empty")
    public static void telegraphCarriesASignalDownTheLine(GameTestHelper helper) {
        BlockPos keyPos = new BlockPos(0, 2, 1);
        BlockPos sounderPos = new BlockPos(7, 2, 1);
        BlockPos cellPos = new BlockPos(1, 2, 1);
        ApplianceBlockEntity key = place(helper, keyPos, ElectricModule.TELEGRAPH.get());
        BatteryBlockEntity daniell = place(helper, cellPos, ElectricModule.DANIELL_CELL.get());
        for (int x = 2; x <= 6; x++) wire(helper, new BlockPos(x, 2, 1), crucibleCopper());
        ApplianceBlockEntity sounder = place(helper, sounderPos, ElectricModule.TELEGRAPH.get());
        rewire(helper);

        // A dead line carries nothing.
        key.setKey(true);
        settle(helper, keyPos);
        helper.assertTrue(!sounder.isReceiving(), "No battery, no signal");
        key.setKey(false);
        daniell.addZinc(5);
        daniell.pour(Solution.of(500, FluidSubstances.COPPER_SULFATE, 0.5));
        ElectricSettlement.Result line = settle(helper, keyPos);
        helper.assertTrue(line.ratio() == 1.0 && near(line.demand(), 10, 1e-9), "A Daniell cell runs two instruments");
        helper.assertTrue(!sounder.isReceiving() && !key.isReceiving(), "Key up: silence");

        // A redstone block under the key instrument closes the key; the far one answers at once.
        helper.setBlock(keyPos.below(), Blocks.REDSTONE_BLOCK);
        helper.assertTrue(sounder.isReceiving() && sounder.signal() == 15, "The far instrument sounds");
        helper.assertTrue(!key.isReceiving(), "The sender does not hear itself");
        BlockPos far = helper.absolutePos(sounderPos);
        helper.assertTrue(helper.getLevel().getSignal(far, Direction.EAST) == 15 && helper.getLevel().getSignal(far, Direction.UP) == 0,
                "It gives a full redstone signal to the sides, none downwards");
        settle(helper, keyPos);
        helper.assertTrue(sounder.isReceiving(), "And holds it while the key is down");
        helper.setBlock(keyPos.below(), Blocks.AIR);
        helper.assertTrue(!sounder.isReceiving() && sounder.signal() == 0, "Key up: the signal ends");

        // A float switch or a monitor beside the stone under the key does not press it; one redstone dust between them does (the guide says so).
        BlockPos stone = keyPos.below();
        BlockState wet = com.trtr.fluid.FluidModule.FLOAT_SWITCH.get().defaultBlockState().setValue(com.trtr.fluid.SensorBlock.POWER, 7);
        for (int z = 1; z <= 2; z++) helper.setBlock(stone.offset(0, -1, z), Blocks.STONE);
        helper.setBlock(stone, Blocks.STONE);
        helper.setBlock(stone.south(), wet);
        settle(helper, keyPos);
        helper.assertTrue(!sounder.isReceiving(), "A switch does not power the stone it stands beside");
        helper.setBlock(stone.south(2), wet);
        helper.setBlock(stone.south(), Blocks.REDSTONE_WIRE);
        settle(helper, keyPos);
        helper.assertTrue(sounder.isReceiving(), "Dust pointing at the stone does");
        for (int z = 0; z <= 2; z++) helper.setBlock(stone.south(z), Blocks.AIR);
        settle(helper, keyPos);
        helper.assertTrue(!sounder.isReceiving(), "Key up again");

        // It works both ways, by hand too.
        sounder.setKey(true);
        helper.assertTrue(key.isReceiving() && !sounder.isReceiving(), "The other end can send as well");
        sounder.setKey(false);
        // Cut the line while the chunk of the sounder is away: the redstone beside it is still as it was saved.
        BlockPos dust = sounderPos.north();
        helper.setBlock(dust.below(), Blocks.STONE);
        helper.setBlock(dust, Blocks.REDSTONE_WIRE);
        key.setKey(true);
        helper.assertTrue(helper.getBlockState(dust).getValue(net.minecraft.world.level.block.RedStoneWireBlock.POWER) == 15, "The key is held down");
        var saved = sounder.saveWithFullMetadata(helper.getLevel().registryAccess());
        helper.getLevel().removeBlockEntity(far);
        helper.getLevel().setBlockEntity(net.minecraft.world.level.block.entity.BlockEntity.loadStatic(far, helper.getLevel().getBlockState(far), saved, helper.getLevel().registryAccess()));
        helper.setBlock(new BlockPos(4, 2, 1), Blocks.AIR);
        settle(helper, sounderPos);
        helper.assertTrue(helper.getBlockState(dust).getValue(net.minecraft.world.level.block.RedStoneWireBlock.POWER) == 0, "A cut wire carries nothing, and the redstone hears of it");
        helper.succeed();
    }
}
