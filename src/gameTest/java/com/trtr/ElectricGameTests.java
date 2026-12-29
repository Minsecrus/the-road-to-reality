package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.civ.Civilization;
import com.trtr.civ.Milestone;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.dressing.DressingModule;
import com.trtr.dressing.Grains;
import com.trtr.process.GrainSize;
import com.trtr.dressing.MagneticSeparatorBlockEntity;
import com.trtr.electric.ApplianceBlockEntity;
import com.trtr.electric.BatteryBlockEntity;
import com.trtr.electric.CellBlockEntity;
import com.trtr.electric.ConductorBlockEntity;
import com.trtr.electric.ConductorRecipe;
import com.trtr.electric.DynamoBlockEntity;
import com.trtr.electric.ElectricEndpoint;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.electric.ElectricModule;
import com.trtr.electric.ElectricNetwork;
import com.trtr.electric.LampBlock;
import com.trtr.electric.MotorBlockEntity;
import com.trtr.electric.TurbineBlockEntity;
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
import com.trtr.process.CivLedger;
import com.trtr.process.Conductors;
import com.trtr.process.ElectricHeat;
import com.trtr.process.ElectricSources;
import com.trtr.process.Electrolysis;
import com.trtr.process.MechanicalPower;
import com.trtr.process.Plating;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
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

    private static ItemStack find(FakePlayer player, Item item) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(item)) return player.getInventory().getItem(slot);
        }
        return ItemStack.EMPTY;
    }

    private static List<ItemStack> findAll(FakePlayer player, Item item) {
        List<ItemStack> found = new ArrayList<>();
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(item)) found.add(player.getInventory().getItem(slot));
        }
        return found;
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
        place(helper, new BlockPos(1, 1, 2), PowerModule.WOODEN_SHAFT.get().defaultBlockState().setValue(ShaftBlock.AXIS, Direction.Axis.Z));
        place(helper, DYNAMO, ElectricModule.DYNAMO.get());
        return water;
    }

    private static final BlockPos DYNAMO = new BlockPos(1, 1, 3);

    private static void drain(GameTestHelper helper, List<BlockPos> water) {
        for (BlockPos pos : water) helper.setBlock(pos, Blocks.AIR);
        for (int i = 0; i < 4; i++) {
            if (helper.getBlockEntity(new BlockPos(1, 1 + i, 1)) instanceof SourceBlockEntity wheel) wheel.recheckWater();
        }
    }

    // ---- the chain: wheel, shaft, dynamo, wire, refining cell

    @GameTest(template = "empty")
    public static void wheelDrivesDynamoWhichRefinesCopper(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        int levelBefore = Civilization.level(server);
        Civilization.set(server, CivLedger.SERVER, 0);
        FakePlayer player = player(helper);
        List<BlockPos> water = wheelAndDynamo(helper);
        wire(helper, new BlockPos(1, 2, 3), pureCopper());
        wire(helper, new BlockPos(2, 2, 3), pureCopper());
        wire(helper, new BlockPos(3, 2, 3), pureCopper());
        BlockPos tankPos = new BlockPos(4, 1, 3);
        BlockPos cellPos = new BlockPos(4, 2, 3);
        VesselBlockEntity tank = vessel(helper, tankPos, VesselKind.LEAD_TANK,
                Solution.of(800, mix(FluidSubstances.COPPER_SULFATE, 0.6, FluidSubstances.SULFURIC_ACID, 0.5), K));
        CellBlockEntity cell = place(helper, cellPos, ElectricModule.COPPER_REFINING_CELL.get());
        rewire(helper);
        DynamoBlockEntity dynamo = (DynamoBlockEntity) helper.getBlockEntity(DYNAMO);

        helper.assertTrue(!cell.ready(), "No anode yet: the cell passes no current");
        Mixture blister = mix(TRTRSubstances.COPPER, 98, TRTRSubstances.IRON, 1, ElectricSubstances.SILVER, 0.15,
                ElectricSubstances.GOLD, 0.02, ElectricSubstances.PLATINUM, 0.002, TRTRSubstances.CHALCOCITE, 0.03);
        use(helper, player, cellPos, Compositions.with(TRTRItems.CRUDE_COPPER.get(), blister));
        helper.assertTrue(player.getMainHandItem().isEmpty() && near(cell.anode().totalMoles(), blister.totalMoles(), 1e-6),
                "Crude copper hangs in the cell as the anode");
        helper.assertTrue(cell.ready(), "Anode and electrolyte: ready");
        cell.setRating(2); // 100 A: 11 kW at the bus, far more than one wheel gives

        // The dynamo learns what the grid wants, then takes what the shaft can give.
        ElectricSettlement.Result result = null;
        for (int i = 0; i < 12; i++) {
            spin(helper, DYNAMO);
            result = settle(helper, cellPos);
        }
        PowerSettlement.Result shaft = spin(helper, DYNAMO);
        helper.assertTrue(near(shaft.supply(), 1600, 1e-6), "Four blocks of head at full flow: 1600 W, got " + shaft.supply());
        helper.assertTrue(shaft.ratio() == 1.0, "The dynamo asks for no more than the shaft has: ratio " + shaft.ratio());
        helper.assertTrue(dynamo.shaftWatts() > 1400 && dynamo.shaftWatts() <= 1600, "Shaft power into the dynamo: " + dynamo.shaftWatts());
        helper.assertTrue(near(result.generation(), dynamo.shaftWatts() * 0.85, 60), "85% of it comes out as electricity: " + result.generation());
        helper.assertTrue(near(result.demand(), 110 * 100, 1e-6), "The group draws its rated current at 110 V");
        helper.assertTrue(result.ratio() > 0.1 && result.ratio() < 0.13, "One wheel serves about an eighth of it: " + result.ratio());
        helper.assertTrue(near(cell.cellAmperes(), 100 * result.ratio(), 1e-6), "The cell current falls in proportion");
        // Cell voltage follows the current density (process.CellVoltage): 6 V a block is the 1000 A design point; at 100 A less.
        double blockVolts = 20 * com.trtr.process.CellVoltage.volts(Electrolysis.Process.COPPER_REFINING, cell.anode(), tank.solution(), 100);
        helper.assertTrue(cell.groupSize() == 1 && near(cell.groupCells().usefulFraction(), blockVolts / 110, 1e-4)
                && blockVolts > 1.0 && blockVolts < 6.0,
                "One block is twenty tanks in series, " + blockVolts + " V of the 110 at 100 A");
        helper.assertTrue(cell.deposit().amountOf(TRTRSubstances.COPPER) > 0.005, "Copper is plating: " + cell.deposit());
        helper.assertTrue(Civilization.level(server) == Milestone.ELECTROLYSIS.level(),
                "A dynamo-fed cell making product reaches the electrolysis milestone");

        // Skip ahead: a hundred seconds at 1000 A through the twenty tanks.
        for (int i = 0; i < 100; i++) cell.electrolyse(1000, 1);
        helper.assertTrue(cell.deposit().totalMoles() >= 10, "More than an ingot on the cathode: " + cell.deposit().totalMoles());
        double copperNow = cell.anode().amountOf(TRTRSubstances.COPPER) + cell.deposit().amountOf(TRTRSubstances.COPPER)
                + tank.solution().solutes().amountOf(FluidSubstances.COPPER_SULFATE);
        helper.assertTrue(near(copperNow, 98 + 0.6, 1e-6), "Copper is neither made nor lost: " + copperNow);
        helper.assertTrue(tank.solution().solutes().amountOf(FluidSubstances.FERROUS_SULFATE) > 0, "The iron stays in the electrolyte");

        use(helper, player, cellPos, ItemStack.EMPTY);
        ItemStack ingot = find(player, Items.COPPER_INGOT);
        helper.assertTrue(ingot.getCount() == 1, "One ingot of cathode copper comes off");
        Mixture cathode = Compositions.of(ingot);
        helper.assertTrue(near(cathode.totalMoles(), 10, 1e-6) && cathode.purityOf(TRTRSubstances.COPPER) >= 0.9994,
                "99.95% copper: " + cathode);
        helper.assertTrue(Conductors.relativeResistance(cathode) == 1.0, "Electrolytic copper conducts like pure copper");
        ItemStack slime = find(player, ElectricModule.ANODE_SLIME.get());
        Mixture mud = Compositions.of(slime);
        helper.assertTrue(!slime.isEmpty() && mud.contains(ElectricSubstances.SILVER) && mud.contains(ElectricSubstances.GOLD)
                && !mud.contains(TRTRSubstances.COPPER) && !mud.contains(TRTRSubstances.IRON), "Anode slime holds the noble metals: " + mud);
        helper.assertTrue(cell.deposit().totalMoles() < 10 && cell.slime().isEmpty(), "What is short of an ingot stays on the cathode");

        drain(helper, water);
        Civilization.set(server, CivLedger.SERVER, levelBefore);
        helper.succeed();
    }

    // ---- conductors

    @GameTest(template = "empty")
    public static void crucibleCopperWireLosesSevenTimesWhatElectrolyticDoes(GameTestHelper helper) {
        // Two identical circuits, battery - five wires - arc lamp, one of each copper.
        double[] loss = new double[2];
        ConductorBlockEntity[] sample = new ConductorBlockEntity[2];
        for (int row = 0; row < 2; row++) {
            int z = 1 + row * 4;
            chargedBattery(helper, new BlockPos(1, 1, z), ElectricSources.LEAD_ACID_JOULES);
            for (int x = 2; x <= 6; x++) sample[row] = wire(helper, new BlockPos(x, 1, z), row == 0 ? crucibleCopper() : pureCopper());
            place(helper, new BlockPos(7, 1, z), ElectricModule.ARC_LAMP.get());
            rewire(helper);
            ElectricSettlement.Result result = settle(helper, new BlockPos(7, 1, z));
            helper.assertTrue(result.ratio() == 1.0 && near(result.demand(), 500, 1e-9), "The lamp is served");
            helper.assertTrue(near(sample[row].amperes(), 500.0 / 110, 1e-6), "500 W at 110 V flows through every span");
            loss[row] = result.lineLoss();
        }
        helper.assertTrue(near(sample[0].relativeResistance(), 7, 0.05) && sample[1].relativeResistance() == 1.0,
                "Crucible copper 7, electrolytic 1: " + sample[0].relativeResistance());
        double amperes = 500.0 / 110;
        helper.assertTrue(near(loss[1], 5 * amperes * amperes * Conductors.wireOhm(1), 1e-6), "I²R over five spans: " + loss[1]);
        helper.assertTrue(near(loss[0] / loss[1], 7, 0.05), "Seven times the loss in crucible copper: " + loss[0] / loss[1]);

        // A busbar of the same crucible copper loses a twentieth; aluminium 1.6, iron 6.
        ConductorBlockEntity bar = place(helper, new BlockPos(1, 3, 1), ElectricModule.BUSBAR.get());
        bar.setComposition(Composition.of(crucibleCopper()));
        helper.assertTrue(near(bar.resistanceOhm(), sample[0].resistanceOhm() / 20, 1e-12), "Busbar: a twentieth of the wire");
        ConductorBlockEntity aluminium = wire(helper, new BlockPos(3, 3, 1), mix(ElectricSubstances.ALUMINUM, 1.25));
        ConductorBlockEntity iron = wire(helper, new BlockPos(5, 3, 1), mix(TRTRSubstances.IRON, 1.25));
        helper.assertTrue(aluminium.relativeResistance() == 1.6 && iron.relativeResistance() == 6.0, "Aluminium 1.6, iron 6");

        // The wire is drawn from the metal and keeps its composition through placing and breaking.
        ItemStack crude = Compositions.with(Items.COPPER_INGOT, crucibleCopper().scaled(6.3));
        ItemStack wires = ConductorRecipe.wires(crude);
        helper.assertTrue(wires.getCount() == 8 && near(Conductors.relativeResistance(Compositions.of(wires)), 7, 0.1),
                "Eight wires from an ingot, as resistive as the copper they came from");
        CraftingInput input = CraftingInput.of(3, 1, List.of(crude, new ItemStack(ElectricModule.DRAW_PLATE.get()),
                new ItemStack(ElectricModule.PORCELAIN_INSULATOR.get())));
        var matches = helper.getLevel().getRecipeManager().getRecipesFor(RecipeType.CRAFTING, input, helper.getLevel());
        helper.assertTrue(matches.size() == 1, "Exactly one recipe draws wire");
        ItemStack drawn = matches.getFirst().value().assemble(input, helper.getLevel().registryAccess());
        helper.assertTrue(ItemStack.isSameItemSameComponents(drawn, wires) && drawn.getCount() == 8, "The crafting table draws the same wire");
        helper.assertTrue(matches.getFirst().value().getRemainingItems(input).get(1).is(ElectricModule.DRAW_PLATE.get()), "The draw plate stays");
        ItemStack bars = ConductorRecipe.busbars(new ItemStack(Items.COPPER_INGOT));
        helper.assertTrue(bars.getCount() == 2 && near(Compositions.of(bars).totalMoles(), 15, 1e-6), "Three ingots make two busbars");
        helper.assertTrue(!ConductorRecipe.isConductorStock(new ItemStack(Items.RAW_COPPER))
                && !ConductorRecipe.isConductorStock(wires), "Ore is not wire stock, and wire is not drawn again");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void overloadBlowsTheFuseOrBurnsTheWire(GameTestHelper helper) {
        FakePlayer player = player(helper);
        // With a fuse: battery - wire - fuse - wire - arc furnace asking for 60 kW (545 A).
        chargedBattery(helper, new BlockPos(1, 1, 1), ElectricSources.LEAD_ACID_JOULES);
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

        // Without a fuse: the wire itself burns, and sets the planks beside it alight.
        chargedBattery(helper, new BlockPos(1, 1, 5), ElectricSources.LEAD_ACID_JOULES);
        BlockPos burnt = new BlockPos(2, 1, 5);
        wire(helper, burnt, pureCopper());
        wire(helper, new BlockPos(3, 1, 5), pureCopper());
        helper.setBlock(new BlockPos(2, 1, 6), Blocks.OAK_PLANKS);
        ElectricFurnaceBlockEntity second = place(helper, new BlockPos(4, 1, 5), ElectricModule.ARC_FURNACE.get());
        rewire(helper);
        second.insert(new ItemStack(ElectricModule.GRAPHITE_ELECTRODE.get()));
        second.setSetpoint(ElectricHeat.ARC_K);
        second.setOn(true);
        settle(helper, new BlockPos(4, 1, 5));
        helper.assertTrue(helper.getBlockState(burnt).is(Blocks.FIRE), "The wire next to wood burns and lights it: " + helper.getBlockState(burnt));
        helper.assertTrue(helper.getBlockState(new BlockPos(3, 1, 5)).isAir(), "The other span melts away");
        helper.assertTrue(settle(helper, new BlockPos(4, 1, 5)).ratio() == 0, "And the furnace is cut off");
        helper.setBlock(burnt, Blocks.AIR);
        helper.setBlock(new BlockPos(2, 1, 6), Blocks.AIR);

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

    @GameTest(template = "empty")
    public static void bareLiveWireShocks(GameTestHelper helper) {
        chargedBattery(helper, new BlockPos(1, 1, 1), ElectricSources.LEAD_ACID_JOULES);
        BlockPos wirePos = new BlockPos(2, 1, 1);
        ConductorBlockEntity wire = wire(helper, wirePos, pureCopper());
        place(helper, new BlockPos(3, 1, 1), ElectricModule.INCANDESCENT_LAMP.get());
        rewire(helper);
        Pig pig = helper.spawn(EntityType.PIG, new BlockPos(2, 2, 1));
        float before = pig.getHealth();
        wire.shock(pig);
        helper.assertTrue(pig.getHealth() == before, "A dead wire is harmless");
        settle(helper, wirePos);
        helper.assertTrue(wire.energised(), "The battery makes the wire live");
        wire.shock(pig);
        helper.assertTrue(pig.getHealth() < before, "A live bare wire shocks whatever touches it");
        pig.discard();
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
        for (int i = 0; i < 12; i++) {
            spin(helper, DYNAMO);
            absorbed += Math.max(0, -settle(helper, batteryPos).battery());
        }
        helper.assertTrue(absorbed > 5000, "The dynamo charges the battery: " + absorbed + " J taken");
        helper.assertTrue(battery.storedJoules() >= absorbed * 0.75 - 1e-6 && battery.storedJoules() <= absorbed * 0.75 + 1500,
                "Three quarters of what went in is stored: " + battery.storedJoules() + " of " + absorbed);
        helper.assertTrue(lamp.light() == 0, "The lamp is still off");

        // The river stops; the battery carries the lamp.
        drain(helper, water);
        spin(helper, DYNAMO);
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

    @GameTest(template = "empty")
    public static void voltaicPilePolarisesAndDaniellCellHoldsSteady(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos pilePos = new BlockPos(1, 1, 1);
        BatteryBlockEntity pile = place(helper, pilePos, ElectricModule.VOLTAIC_PILE.get());
        place(helper, new BlockPos(2, 1, 1), ElectricModule.INCANDESCENT_LAMP.get());
        rewire(helper);
        helper.assertTrue(settle(helper, pilePos).generation() == 0, "A pile without zinc is dead");
        use(helper, player, pilePos, ElectricModule.metal(mix(ElectricSubstances.ZINC, 4)));
        helper.assertTrue(near(pile.zincMol(), 4, 1e-9) && player.getMainHandItem().isEmpty(), "Zinc goes into the pile");
        ElectricSettlement.Result first = settle(helper, pilePos);
        helper.assertTrue(near(first.generation(), ElectricSources.PILE_WATTS, 1e-9), "A fresh pile gives 10 W");
        for (int i = 0; i < 9; i++) settle(helper, pilePos);
        ElectricSettlement.Result tenth = settle(helper, pilePos);
        helper.assertTrue(tenth.generation() < 5.5 && tenth.generation() > 4, "After ten seconds under load it gives half: " + tenth.generation());
        helper.assertTrue(pile.zincMol() < 4 && pile.zincMol() > 3.99, "And has eaten a little zinc: " + pile.zincMol());

        BlockPos cellPos = new BlockPos(1, 1, 5);
        BatteryBlockEntity daniell = place(helper, cellPos, ElectricModule.DANIELL_CELL.get());
        place(helper, new BlockPos(2, 1, 5), ElectricModule.INCANDESCENT_LAMP.get());
        rewire(helper);
        use(helper, player, cellPos, ElectricModule.metal(mix(ElectricSubstances.ZINC, 5)));
        ItemStack jar = new ItemStack(FluidModule.item(VesselKind.WOODEN_BUCKET));
        FluidItems.setContent(jar, Solution.of(500, FluidSubstances.COPPER_SULFATE, 0.5));
        use(helper, player, cellPos, jar);
        helper.assertTrue(near(daniell.solution().solutes().amountOf(FluidSubstances.COPPER_SULFATE), 0.5, 1e-6)
                && FluidItems.content(player.getMainHandItem()).isEmpty(), "Copper sulfate solution is poured in");
        double watts = 0;
        for (int i = 0; i < 30; i++) watts = settle(helper, cellPos).generation();
        helper.assertTrue(near(watts, ElectricSources.DANIELL_WATTS, 1e-9), "Thirty seconds on, still 30 W");
        double used = 5 - daniell.zincMol();
        helper.assertTrue(used > 0 && near(used, ElectricSources.zincFor(30 * 30, ElectricSources.DANIELL_VOLTS), 1e-4),
                "Zinc goes by Faraday's law: " + used);
        helper.assertTrue(near(daniell.copperMol(), used, 1e-9)
                && near(daniell.solution().solutes().amountOf(ElectricSubstances.ZINC_SULFATE), used, 1e-9)
                && near(daniell.solution().solutes().amountOf(FluidSubstances.COPPER_SULFATE), 0.5 - used, 1e-9),
                "As much copper plates out as zinc dissolves");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void turbineUnderAPenstockGivesTwentyFiveKilowatts(GameTestHelper helper) {
        // A glass block with a four-high water column over the turbine and a pool of eight sources on top.
        for (int x = 2; x <= 7; x++) {
            for (int y = 2; y <= 5; y++) {
                for (int z = 3; z <= 6; z++) helper.setBlock(new BlockPos(x, y, z), Blocks.GLASS);
            }
        }
        List<BlockPos> water = new ArrayList<>();
        for (int y = 2; y <= 5; y++) water.add(new BlockPos(4, y, 4));
        for (int x = 3; x <= 6; x++) {
            for (int z = 4; z <= 5; z++) if (x != 4 || z != 4) water.add(new BlockPos(x, 5, z));
        }
        for (BlockPos pos : water) helper.setBlock(pos, Blocks.WATER);
        BlockPos turbinePos = new BlockPos(4, 1, 4);
        TurbineBlockEntity turbine = place(helper, turbinePos, ElectricModule.WATER_TURBINE.get());
        place(helper, new BlockPos(4, 1, 3), PowerModule.IRON_SHAFT.get().defaultBlockState().setValue(ShaftBlock.AXIS, Direction.Axis.Z));
        BlockPos dynamoPos = new BlockPos(4, 1, 2);
        DynamoBlockEntity dynamo = place(helper, dynamoPos, ElectricModule.DYNAMO.get());
        // Ten empty batteries want 20 kW of charge.
        for (int i = 0; i < 5; i++) {
            chargedBattery(helper, new BlockPos(3 + i, 1, 1), 0);
            chargedBattery(helper, new BlockPos(3 + i, 2, 1), 0);
        }
        rewire(helper);
        PowerSettlement.Result shaft = spin(helper, turbinePos);
        helper.assertTrue(turbine.head() == 4 && turbine.flow() == 8, "Head 4, flow 8: " + turbine.head() + ", " + turbine.flow());
        helper.assertTrue(near(shaft.supply(), 25_000, 1e-6), "4 x 8 x 781 W = 25 kW, got " + shaft.supply());
        ElectricSettlement.Result grid = null;
        for (int i = 0; i < 4; i++) {
            spin(helper, turbinePos);
            grid = settle(helper, dynamoPos);
        }
        helper.assertTrue(dynamo.shaftWatts() > 20_000 && near(grid.generation(), dynamo.shaftWatts() * 0.85, 1e-6),
                "Tens of kilowatts into the batteries: " + grid.generation());
        // Drain the pool: one source is not enough to turn the runner.
        for (BlockPos pos : water) if (pos.getY() == 5 && !pos.equals(new BlockPos(4, 5, 4))) helper.setBlock(pos, Blocks.GLASS);
        turbine.recheckWater();
        helper.assertTrue(spin(helper, turbinePos).supply() == 0 && turbine.flow() == 1, "Too little water: nothing");
        for (int x = 2; x <= 7; x++) {
            for (int y = 2; y <= 5; y++) {
                for (int z = 3; z <= 6; z++) helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
            }
        }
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
        ElectricSettlement.Result grid = settle(helper, motorPos);
        helper.assertTrue(near(grid.demand(), MechanicalPower.SAW_WATTS / 0.85, 1e-6), "The motor asks the grid for load / 85%: " + grid.demand());
        PowerSettlement.Result shaft = spin(helper, motorPos);
        helper.assertTrue(near(shaft.supply(), MechanicalPower.SAW_WATTS, 1e-6) && shaft.ratio() > 0.999, "And turns the saw at full speed: " + shaft);
        helper.assertTrue(near(motor.electricWatts(), MechanicalPower.SAW_WATTS / 0.85, 1e-6), "Electric power in");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void magneticSeparatorRunsOffTheGrid(GameTestHelper helper) {
        BlockPos separatorPos = new BlockPos(3, 1, 1);
        helper.setBlock(separatorPos, DressingModule.MAGNETIC_SEPARATOR.get());
        MagneticSeparatorBlockEntity separator = (MagneticSeparatorBlockEntity) helper.getBlockEntity(separatorPos);
        ItemStack ore = Grains.product(TRTRItems.CRUSHED_ORE.get(), mix(TRTRSubstances.MAGNETITE, 4, TRTRSubstances.SILICA, 12), GrainSize.FINE);
        helper.assertTrue(separator.insertItem(0, ore, false).isEmpty(), "Magnetite ore on the belt");
        helper.assertTrue(separator.power() == 0, "No current, no magnet");
        chargedBattery(helper, new BlockPos(1, 1, 1), ElectricSources.LEAD_ACID_JOULES);
        wire(helper, new BlockPos(2, 1, 1), pureCopper());
        rewire(helper);
        var graph = ElectricNetwork.TYPE.graph(helper.getLevel());
        helper.assertTrue(graph.contains(helper.absolutePos(separatorPos)), "The wire takes the separator into its network");
        ElectricSettlement.Result grid = settle(helper, new BlockPos(2, 1, 1));
        helper.assertTrue(near(grid.demand(), MagneticSeparatorBlockEntity.WATTS, 1e-9), "It asks the grid for 500 W");
        helper.assertTrue(separator.power() == 1.0, "The electromagnet is excited from the grid: " + separator.power());
        helper.setBlock(separatorPos, Blocks.AIR);
        settle(helper, new BlockPos(2, 1, 1));
        helper.assertTrue(!graph.contains(helper.absolutePos(separatorPos)), "A separator that is gone drops out of the network");
        helper.succeed();
    }

    // ---- electrolysis

    @GameTest(template = "empty")
    public static void waterElectrolysisFillsTwoGasHolders(GameTestHelper helper) {
        BlockPos cellPos = new BlockPos(4, 2, 4);
        VesselBlockEntity vat = vessel(helper, new BlockPos(4, 1, 4), VesselKind.STONEWARE_VAT,
                Solution.of(3000, FluidSubstances.POTASSIUM_HYDROXIDE, 3));
        CellBlockEntity cell = place(helper, cellPos, ElectricModule.WATER_ELECTROLYSER.get());
        helper.assertTrue(cell.cathodeOutlet().equals(helper.absolutePos(cellPos.east()))
                && cell.anodeOutlet().equals(helper.absolutePos(cellPos.west())), "Facing north: cathode gas to the east, anode gas to the west");
        GasHolderBlockEntity hydrogen = holder(helper, cellPos.east());
        GasHolderBlockEntity oxygen = holder(helper, cellPos.west());
        chargedBattery(helper, new BlockPos(4, 2, 5), ElectricSources.LEAD_ACID_JOULES);
        rewire(helper);

        ElectricSettlement.Result result = settle(helper, cellPos);
        helper.assertTrue(near(result.demand(), 1100, 1e-9) && result.ratio() == 1.0, "One cell at 10 A draws 1100 W from the bus");
        // 1.6 V to decompose water plus the IR drop of 10 A in one-molar lye (process.CellVoltage); 2.0 V is the 1000 A design point.
        double waterVolts = com.trtr.process.CellVoltage.volts(Electrolysis.Process.WATER_SPLITTING, Mixture.empty(K), vat.solution(), 10);
        helper.assertTrue(near(waterVolts, 1.62, 2e-3) && near(cell.groupCells().usefulFraction(), waterVolts / 110, 1e-6),
                "Of which 1.62 V in 110 does the work: 67 cells would fill the bus");
        double made = hydrogen.gas().amountOf(TRTRSubstances.HYDROGEN);
        helper.assertTrue(near(made, Electrolysis.electronMol(10, 1) / 2, 1e-9), "10 A for a second, by Faraday: " + made);
        helper.assertTrue(near(oxygen.gas().amountOf(TRTRSubstances.OXYGEN), made / 2, 1e-9), "Half as much oxygen on the other side");

        double waterBefore = vat.solution().waterMb();
        for (int i = 0; i < 100; i++) cell.electrolyse(2 * FARADAY_AMPERES, 1);
        helper.assertTrue(near(hydrogen.gas().totalMoles(), 40, 1e-6) && near(hydrogen.gas().amountOf(TRTRSubstances.HYDROGEN), 40, 1e-6),
                "The hydrogen holder is full of hydrogen and nothing else: " + hydrogen.gas());
        helper.assertTrue(near(oxygen.gas().totalMoles(), 40, 1e-6) && near(oxygen.gas().amountOf(TRTRSubstances.OXYGEN), 40, 1e-6),
                "The oxygen holder is full of oxygen: " + oxygen.gas());
        helper.assertTrue(near(waterBefore - vat.solution().waterMb(), 100 * Solution.WATER_MOLAR_MASS, 1e-3)
                && near(vat.solution().solutes().amountOf(FluidSubstances.POTASSIUM_HYDROXIDE), 3, 1e-9),
                "Two hundred mol of electrons split a hundred mol of water; the potash stays");
        helper.assertBlockPresent(FluidModule.GAS_HOLDER.get(), cellPos.east());

        // Plain water does not conduct.
        vat.setSolution(Solution.water(2000));
        helper.assertTrue(!cell.ready() && settle(helper, cellPos).demand() == 0, "Without lye the cell is out of circuit");
        helper.succeed();
    }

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

    @GameTest(template = "empty")
    public static void chlorAlkaliCellsGiveCausticChlorineAndHydrogen(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos cellPos = new BlockPos(2, 2, 2);
        VesselBlockEntity vat = vessel(helper, new BlockPos(2, 1, 2), VesselKind.STONEWARE_VAT,
                Solution.of(1000, FluidSubstances.SODIUM_CHLORIDE, 5));
        CellBlockEntity cell = place(helper, cellPos, ElectricModule.DIAPHRAGM_CELL.get());
        GasHolderBlockEntity hydrogen = holder(helper, cellPos.east());
        GasHolderBlockEntity chlorine = holder(helper, cellPos.west());
        chargedBattery(helper, new BlockPos(2, 2, 3), ElectricSources.LEAD_ACID_JOULES);
        rewire(helper);
        settle(helper, cellPos);
        helper.assertTrue(near(cell.cellAmperes(), 10, 1e-9) && vat.solution().solutes().amountOf(FluidSubstances.SODIUM_HYDROXIDE) > 0,
                "The grid drives the cell: caustic appears in the brine");
        for (int i = 0; i < 5; i++) cell.electrolyse(FARADAY_AMPERES, 1);
        Mixture liquor = vat.solution().solutes();
        helper.assertTrue(near(liquor.amountOf(FluidSubstances.SODIUM_HYDROXIDE), 2.5, 1e-6)
                && near(liquor.amountOf(FluidSubstances.SODIUM_CHLORIDE), 2.5, 1e-6),
                "The diaphragm cell stops at half conversion: the liquor keeps its salt: " + liquor);
        helper.assertTrue(near(chlorine.gas().amountOf(FluidSubstances.CHLORINE), 1.25, 1e-6) && chlorine.gas().components().size() == 1,
                "Chlorine at the anode: " + chlorine.gas());
        helper.assertTrue(near(hydrogen.gas().amountOf(TRTRSubstances.HYDROGEN), 1.25, 1e-6) && hydrogen.gas().components().size() == 1,
                "Hydrogen at the cathode: " + hydrogen.gas());
        helper.assertTrue(!cell.ready(), "Spent liquor takes the cell out of circuit");

        // The mercury cell: pure caustic, and the mercury slowly goes.
        BlockPos mercuryPos = new BlockPos(6, 2, 6);
        VesselBlockEntity brine = vessel(helper, new BlockPos(6, 1, 6), VesselKind.STONEWARE_VAT,
                Solution.of(1000, FluidSubstances.SODIUM_CHLORIDE, 5));
        CellBlockEntity mercury = place(helper, mercuryPos, ElectricModule.MERCURY_CELL.get());
        helper.assertTrue(!mercury.ready(), "No mercury, no cathode");
        use(helper, player, mercuryPos, ElectricModule.metal(mix(ElectricSubstances.MERCURY, 1)));
        helper.assertTrue(near(mercury.mercuryMol(), 1, 1e-9) && mercury.ready(), "Mercury is poured in");
        for (int i = 0; i < 3; i++) mercury.electrolyse(FARADAY_AMPERES, 1);
        helper.assertTrue(near(mercury.causticMol(), 3, 1e-6) && !brine.solution().solutes().contains(FluidSubstances.SODIUM_HYDROXIDE)
                && near(brine.solution().solutes().amountOf(FluidSubstances.SODIUM_CHLORIDE), 2, 1e-6),
                "Three mol of caustic, none of it in the brine");
        helper.assertTrue(near(mercury.mercuryMol(), 1 - 3 * Electrolysis.MERCURY_LOSS_PER_MOL, 1e-9), "A little mercury is lost with it");
        use(helper, player, mercuryPos, ItemStack.EMPTY);
        Mixture caustic = Compositions.of(find(player, FluidModule.CRYSTALS.get()));
        helper.assertTrue(near(caustic.amountOf(FluidSubstances.SODIUM_HYDROXIDE), 3, 1e-3) && caustic.components().size() == 1,
                "Pure caustic soda comes out: " + caustic);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void aluminiumPotMakesMetalAndStarvesIntoAnodeEffect(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos potPos = new BlockPos(4, 1, 4);
        CellBlockEntity pot = place(helper, potPos, ElectricModule.HALL_HEROULT_CELL.get());
        GasHolderBlockEntity flue = holder(helper, potPos.west());
        chargedBattery(helper, new BlockPos(4, 1, 5), ElectricSources.LEAD_ACID_JOULES);
        rewire(helper);
        use(helper, player, potPos, FluidItems.crystals(mix(ElectricSubstances.CRYOLITE, 10, ElectricSubstances.ALUMINA, 6)));
        helper.assertTrue(near(pot.bath().totalMoles(), 16, 1e-6) && !pot.ready(), "Cryolite and alumina are charged; no anode yet");
        use(helper, player, potPos, new ItemStack(Items.CHARCOAL, 2));
        use(helper, player, potPos, player.getMainHandItem());
        helper.assertTrue(near(pot.anode().amountOf(TRTRSubstances.CARBON), 20, 1e-6) && pot.ready(), "Two carbon blocks hang as the anode");

        // Its own current melts the bath: nothing comes out while it is cold.
        settle(helper, potPos);
        helper.assertTrue(pot.temperature() > K && pot.temperature() < 1230 && pot.deposit().isEmpty(), "Cold pot: " + pot.temperature());
        for (int i = 0; i < 90; i++) settle(helper, potPos);
        helper.assertTrue(pot.temperature() >= 1230, "A minute and a half of current brings it to 1230 K: " + pot.temperature());
        helper.assertTrue(pot.deposit().amountOf(ElectricSubstances.ALUMINUM) > 0, "And aluminium begins to collect");

        double before = pot.deposit().amountOf(ElectricSubstances.ALUMINUM);
        double carbonBefore = pot.anode().amountOf(TRTRSubstances.CARBON);
        for (int i = 0; i < 9; i++) pot.electrolyse(3 * FARADAY_AMPERES, 1);
        double made = pot.deposit().amountOf(ElectricSubstances.ALUMINUM) - before;
        helper.assertTrue(near(made, 9, 1e-6), "Three electrons a mol: nine mol of aluminium, got " + made);
        helper.assertTrue(near(carbonBefore - pot.anode().amountOf(TRTRSubstances.CARBON), 9 * Electrolysis.CARBON_PER_ALUMINUM, 1e-6),
                "The anode burns away, 0.75 mol of carbon a mol");
        helper.assertTrue(flue.gas().amountOf(TRTRSubstances.CARBON_DIOXIDE) > 6.7, "As carbon dioxide: " + flue.gas());
        helper.assertTrue(!pot.anodeEffect(), "Enough alumina so far");

        // Nobody feeds it: the alumina runs down to the limit and the pot goes into anode effect.
        for (int i = 0; i < 6; i++) pot.electrolyse(3 * FARADAY_AMPERES, 1);
        double starved = pot.deposit().amountOf(ElectricSubstances.ALUMINUM);
        helper.assertTrue(pot.anodeEffect() && starved < 11.3, "Starved of alumina: anode effect, " + starved + " mol made in all");
        helper.assertTrue(near(pot.blockVolts(), Electrolysis.ANODE_EFFECT_VOLTS, 1e-9), "The pot voltage jumps to 30 V");
        ElectricSettlement.Result effect = settle(helper, potPos);
        helper.assertTrue(effect.demand() > 0 && pot.deposit().amountOf(ElectricSubstances.ALUMINUM) == starved,
                "Current still flows, but no metal comes");
        helper.assertTrue(pot.analogSignal() == 15, "A comparator sees the alarm");
        // Break the crust and feed it.
        use(helper, player, potPos, FluidItems.crystals(mix(ElectricSubstances.ALUMINA, 3)));
        pot.electrolyse(3 * FARADAY_AMPERES, 1);
        helper.assertTrue(!pot.anodeEffect() && pot.deposit().amountOf(ElectricSubstances.ALUMINUM) > starved + 0.99,
                "Fed again, it makes metal again");
        use(helper, player, potPos, ItemStack.EMPTY);
        Mixture metal = Compositions.of(find(player, ElectricModule.METAL_BUTTON.get()));
        helper.assertTrue(metal.amountOf(ElectricSubstances.ALUMINUM) > 11 && metal.components().size() == 1, "Aluminium is tapped: " + metal);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void zincSodiumAndMagnesiumCells(GameTestHelper helper) {
        // Electrowinning zinc: a clean solution plates, a dirty one only gasses.
        BlockPos zincPos = new BlockPos(1, 2, 1);
        VesselBlockEntity clean = vessel(helper, new BlockPos(1, 1, 1), VesselKind.LEAD_TANK, Solution.of(800, ElectricSubstances.ZINC_SULFATE, 2));
        CellBlockEntity zinc = place(helper, zincPos, ElectricModule.ZINC_ELECTROWINNING_CELL.get());
        zinc.electrolyse(2 * FARADAY_AMPERES, 1);
        helper.assertTrue(near(zinc.deposit().amountOf(ElectricSubstances.ZINC), 1, 1e-6)
                && near(clean.solution().solutes().amountOf(FluidSubstances.SULFURIC_ACID), 1, 1e-6),
                "Two mol of electrons: one of zinc, one of acid regenerated");
        clean.setSolution(clean.solution().plusSolute(FluidSubstances.COPPER_SULFATE, 0.05));
        zinc.electrolyse(2 * FARADAY_AMPERES, 1);
        helper.assertTrue(near(zinc.deposit().amountOf(ElectricSubstances.ZINC), 1, 1e-6)
                && near(clean.solution().solutes().amountOf(ElectricSubstances.ZINC_SULFATE), 1, 1e-6),
                "Copper in the solution: the current is spent and no zinc comes");

        // Three zinc cells side by side are one series group.
        for (int x = 3; x <= 5; x++) {
            vessel(helper, new BlockPos(x, 1, 1), VesselKind.LEAD_TANK, Solution.of(800, ElectricSubstances.ZINC_SULFATE, 2));
            place(helper, new BlockPos(x, 2, 1), ElectricModule.ZINC_ELECTROWINNING_CELL.get());
        }
        chargedBattery(helper, new BlockPos(3, 3, 1), ElectricSources.LEAD_ACID_JOULES);
        rewire(helper);
        ElectricSettlement.Result group = settle(helper, new BlockPos(3, 2, 1));
        CellBlockEntity middle = (CellBlockEntity) helper.getBlockEntity(new BlockPos(4, 2, 1));
        // 2.6 V to win zinc plus 9 mV of IR drop at 10 A each (process.CellVoltage); 3.5 V is the 1000 A design point.
        helper.assertTrue(middle.groupSize() == 3 && near(middle.groupCells().stackVolts(), 3 * 2.609, 1e-9), "Three cells at 2.609 V in series");
        helper.assertTrue(near(group.demand(), 1100, 1e-9), "The group, not each cell, draws the rated current: " + group.demand());
        for (int x = 3; x <= 5; x++) {
            CellBlockEntity each = (CellBlockEntity) helper.getBlockEntity(new BlockPos(x, 2, 1));
            helper.assertTrue(near(each.deposit().amountOf(ElectricSubstances.ZINC), Electrolysis.electronMol(10, 1) / 2, 1e-9),
                    "The same current plates the same zinc in every cell");
        }

        // Molten salts.
        CellBlockEntity downs = place(helper, new BlockPos(1, 1, 5), ElectricModule.DOWNS_CELL.get());
        helper.assertTrue(downs.charge(mix(FluidSubstances.SODIUM_CHLORIDE, 6, FluidSubstances.CALCIUM_CHLORIDE, 4)), "Salt and flux are charged");
        for (int i = 0; i < 80; i++) downs.electrolyse(0, 1);
        helper.assertTrue(downs.temperature() >= 870 && downs.deposit().isEmpty(), "Hot, but no charge passed: " + downs.temperature());
        downs.electrolyse(2 * FARADAY_AMPERES, 1);
        helper.assertTrue(near(downs.deposit().amountOf(ElectricSubstances.SODIUM), 2, 1e-6)
                && near(downs.bath().amountOf(FluidSubstances.SODIUM_CHLORIDE), 4, 1e-6), "Two mol of sodium from two of electrons");
        CellBlockEntity magnesium = place(helper, new BlockPos(5, 1, 5), ElectricModule.MAGNESIUM_CELL.get());
        magnesium.charge(mix(FluidSubstances.MAGNESIUM_CHLORIDE, 5));
        magnesium.electrolyse(2 * FARADAY_AMPERES, 1);
        helper.assertTrue(magnesium.deposit().isEmpty(), "A cold bath gives nothing");
        for (int i = 0; i < 80; i++) magnesium.electrolyse(0, 1);
        magnesium.electrolyse(2 * FARADAY_AMPERES, 1);
        helper.assertTrue(near(magnesium.deposit().amountOf(ElectricSubstances.MAGNESIUM), 1, 1e-6), "One mol of magnesium from two of electrons");
        for (int i = 0; i < 400; i++) magnesium.electrolyse(0, 0);
        helper.assertTrue(magnesium.temperature() < 1000, "With the current off the pot freezes: " + magnesium.temperature());
        helper.succeed();
    }

    // ---- plating, slime, electric heat

    @GameTest(template = "empty")
    public static void platingBathCoatsAWorkpiece(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos bathPos = new BlockPos(2, 2, 2);
        VesselBlockEntity vat = vessel(helper, new BlockPos(2, 1, 2), VesselKind.STONEWARE_VAT, Solution.of(1000, ElectricSubstances.ZINC_SULFATE, 1));
        CellBlockEntity bath = place(helper, bathPos, ElectricModule.PLATING_BATH.get());
        chargedBattery(helper, new BlockPos(2, 2, 3), ElectricSources.LEAD_ACID_JOULES);
        rewire(helper);
        helper.assertTrue(!bath.ready(), "Nothing to plate");
        use(helper, player, bathPos, new ItemStack(Items.IRON_SHOVEL));
        helper.assertTrue(player.getMainHandItem().isEmpty() && bath.workpiece().is(Items.IRON_SHOVEL) && bath.ready(), "The shovel hangs in the bath");
        settle(helper, bathPos);
        helper.assertTrue(bath.platedMol() > 0 && ElectricModule.plating(bath.workpiece()) == null, "Plating has begun, the coat is still thin");
        bath.electrolyse(FARADAY_AMPERES, 1);
        helper.assertTrue(near(bath.platedMol(), Plating.COAT_MOL, 1e-9), "It stops when the coat is full: " + bath.platedMol());
        helper.assertTrue(near(vat.solution().solutes().amountOf(ElectricSubstances.ZINC_SULFATE), 1 - Plating.COAT_MOL, 1e-6),
                "The zinc came out of the bath");
        helper.assertTrue(!bath.ready(), "A finished piece passes no more current");
        use(helper, player, bathPos, ItemStack.EMPTY);
        ItemStack shovel = find(player, Items.IRON_SHOVEL);
        helper.assertTrue("zinc".equals(shovel.get(ElectricModule.PLATING.get())) && ElectricModule.plating(shovel) == Plating.Metal.ZINC,
                "The shovel comes out galvanised");
        // The bath decides the metal: gold from chloroauric acid.
        vat.setSolution(Solution.of(1000, ElectricSubstances.CHLOROAURIC_ACID, 1));
        helper.assertTrue(bath.setWorkpiece(new ItemStack(Items.IRON_SWORD)), "Another piece");
        for (int i = 0; i < 3; i++) bath.electrolyse(FARADAY_AMPERES, 1);
        helper.assertTrue(ElectricModule.plating(bath.workpiece()) == Plating.Metal.GOLD, "Gilded");
        helper.assertTrue(!bath.wants(shovel), "A plated piece is not plated twice");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void resistanceFurnaceHoldsItsTemperatureAndPartsAnodeSlime(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos furnacePos = new BlockPos(2, 1, 2);
        ElectricFurnaceBlockEntity furnace = place(helper, furnacePos, ElectricModule.RESISTANCE_FURNACE.get());
        chargedBattery(helper, new BlockPos(3, 1, 2), ElectricSources.LEAD_ACID_JOULES);
        rewire(helper);
        Mixture slime = mix(ElectricSubstances.SILVER, 1.5, ElectricSubstances.GOLD, 0.2, ElectricSubstances.PLATINUM, 0.02,
                TRTRSubstances.CHALCOCITE, 0.3);
        use(helper, player, furnacePos, Compositions.with(ElectricModule.ANODE_SLIME.get(), slime));
        helper.assertTrue(furnace.inputs().size() == 1 && player.getMainHandItem().isEmpty(), "Slime goes into the furnace");
        helper.assertTrue(settle(helper, furnacePos).demand() == 0, "Switched off it draws nothing");
        use(helper, player, furnacePos, ItemStack.EMPTY);
        helper.assertTrue(furnace.isOn() && near(furnace.setpoint(), ElectricHeat.SLIME_HOLD_K, 1e-9), "Switched on at 1350 K");
        ElectricSettlement.Result grid = settle(helper, furnacePos);
        helper.assertTrue(near(grid.demand(), ElectricHeat.resistanceWatts(1350), 1e-6) && grid.ratio() == 1.0, "It draws 2.6 kW: " + grid.demand());
        for (int i = 0; i < 20; i++) furnace.stepSecond();
        helper.assertTrue(furnace.temperature() < Plating.SLIME_ROAST_K && furnace.outputs().isEmpty(), "Still heating: " + furnace.temperature());
        for (int i = 0; i < 300; i++) furnace.stepSecond();
        helper.assertTrue(near(furnace.temperature(), 1350, 0.5), "It holds exactly what it was set to: " + furnace.temperature());
        use(helper, player, furnacePos, ItemStack.EMPTY);
        double silver = 0, gold = 0, platinum = 0;
        for (ItemStack button : findAll(player, ElectricModule.METAL_BUTTON.get())) {
            Mixture metal = Compositions.of(button);
            helper.assertTrue(metal.components().size() == 1, "Each metal comes out by itself: " + metal);
            silver += metal.amountOf(ElectricSubstances.SILVER);
            gold += metal.amountOf(ElectricSubstances.GOLD);
            platinum += metal.amountOf(ElectricSubstances.PLATINUM);
        }
        helper.assertTrue(near(silver, 1.425, 1e-3) && near(gold, 0.196, 1e-3) && near(platinum, 0.018, 1e-3),
                "Silver, gold and a trace of platinum: " + silver + ", " + gold + ", " + platinum);
        Mixture slag = Compositions.of(find(player, TRTRItems.SLAG.get()));
        helper.assertTrue(near(slag.totalMoles() + silver + gold + platinum, slime.totalMoles(), 2e-3), "The rest is slag; nothing is made");
        helper.assertTrue(furnace.isOn(), "Taking the product does not switch it off");

        // Turn it down: it settles at the new temperature. Half the supply: half the rise.
        furnace.setSetpoint(800);
        furnace.supply(1);
        for (int i = 0; i < 400; i++) furnace.stepSecond();
        helper.assertTrue(near(furnace.temperature(), 800, 0.5), "Set to 800 K, it holds 800 K: " + furnace.temperature());
        furnace.supply(0.5);
        for (int i = 0; i < 400; i++) furnace.stepSecond();
        helper.assertTrue(near(furnace.temperature(), K + (800 - K) / 2, 0.5), "On half power it reaches half the rise: " + furnace.temperature());

        // Green electrodes turn it into a graphitising furnace.
        ElectricFurnaceBlockEntity acheson = place(helper, new BlockPos(6, 1, 6), ElectricModule.RESISTANCE_FURNACE.get());
        helper.assertTrue(acheson.insert(new ItemStack(ElectricModule.GREEN_ELECTRODE.get())) && acheson.insert(new ItemStack(ElectricModule.GREEN_ELECTRODE.get())),
                "Two green electrodes");
        acheson.setOn(true);
        helper.assertTrue(acheson.graphitising() && near(acheson.electricNode().demandWatts(), ElectricHeat.GRAPHITISING_WATTS, 1e-9),
                "The charge is its own resistor: 20 kW");
        acheson.supply(1);
        for (int i = 0; i < 60; i++) acheson.stepSecond();
        helper.assertTrue(acheson.outputs().isEmpty(), "Not yet graphite at " + acheson.temperature());
        for (int i = 0; i < 80; i++) acheson.stepSecond();
        helper.assertTrue(acheson.outputs().size() == 1
                && acheson.outputs().getFirst().is(ElectricModule.GRAPHITE_ELECTRODE.get()) && acheson.outputs().getFirst().getCount() == 2,
                "A minute at 2800 K makes two graphite electrodes: " + acheson.temperature());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void arcFurnaceReducesChromiteAndCondensesPhosphorus(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos furnacePos = new BlockPos(2, 1, 2);
        ElectricFurnaceBlockEntity arc = place(helper, furnacePos, ElectricModule.ARC_FURNACE.get());
        use(helper, player, furnacePos, new ItemStack(ElectricModule.GRAPHITE_ELECTRODE.get()));
        helper.assertTrue(arc.electrodeSeconds() == ElectricHeat.ELECTRODE_SECONDS, "One electrode: ten minutes of arc");
        use(helper, player, furnacePos, FluidItems.crystals(mix(ElectricSubstances.CHROMITE, 5, TRTRSubstances.CARBON, 20)));
        helper.assertTrue(near(arc.furnace().contents().totalMoles(), 25, 1e-6), "Chromite and carbon are charged");
        arc.setSetpoint(2000);
        arc.setOn(true);
        helper.assertTrue(near(arc.electricNode().demandWatts(), ElectricHeat.arcWatts(2000), 1e-6), "At 2000 K it asks for 34 kW");
        arc.supply(1);
        for (int i = 0; i < 200; i++) arc.stepSecond();
        helper.assertTrue(near(arc.temperature(), 2000, 1), "It sits at 2000 K: " + arc.temperature());
        helper.assertTrue(arc.electrodeSeconds() == ElectricHeat.ELECTRODE_SECONDS - 200, "The electrode burns down");
        Mixture bath = arc.furnace().contents();
        helper.assertTrue(near(bath.amountOf(ElectricSubstances.CHROMIUM), 10, 1e-6) && near(bath.amountOf(TRTRSubstances.IRON), 5, 1e-6)
                && !bath.contains(ElectricSubstances.CHROMITE), "Ferrochrome: " + bath);
        arc.setOn(false);
        use(helper, player, furnacePos, ItemStack.EMPTY);
        Mixture alloy = Compositions.of(find(player, ElectricModule.METAL_BUTTON.get()));
        helper.assertTrue(near(alloy.amountOf(ElectricSubstances.CHROMIUM), 10, 1e-3) && near(alloy.amountOf(TRTRSubstances.IRON), 5, 1e-3),
                "Tapped as one button of alloy: " + alloy);
        helper.assertTrue(arc.furnace().contents().isEmpty(), "The hearth is empty");

        // Phosphorus leaves as vapour and condenses under water in the vat next to the furnace.
        VesselBlockEntity vat = vessel(helper, new BlockPos(3, 1, 2), VesselKind.STONEWARE_VAT, Solution.water(1000));
        helper.assertTrue(arc.insert(FluidItems.crystals(mix(ElectricSubstances.TRICALCIUM_PHOSPHATE, 2, TRTRSubstances.SILICA, 6,
                TRTRSubstances.CARBON, 10))), "Apatite, quartz and coke");
        arc.setOn(true);
        for (int i = 0; i < 100; i++) arc.stepSecond();
        helper.assertTrue(near(vat.sediment().amountOf(ElectricSubstances.PHOSPHORUS), 1, 1e-6), "One mol of P4 under the water: " + vat.sediment());
        helper.assertTrue(near(arc.furnace().contents().amountOf(TRTRSubstances.CALCIUM_SILICATE), 6, 1e-6), "And slag in the hearth");
        // With the electrode gone the arc goes out.
        for (int i = 0; i < ElectricHeat.ELECTRODE_SECONDS; i++) arc.stepSecond();
        helper.assertTrue(arc.electrodeSeconds() == 0 && arc.electricNode().demandWatts() == 0 && arc.temperature() < 400,
                "No electrode: no arc, and the furnace cools: " + arc.temperature());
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

        // It works both ways, by hand too.
        sounder.setKey(true);
        helper.assertTrue(key.isReceiving() && !sounder.isReceiving(), "The other end can send as well");
        sounder.setKey(false);
        // Cut the line.
        helper.setBlock(new BlockPos(4, 2, 1), Blocks.AIR);
        key.setKey(true);
        settle(helper, sounderPos);
        helper.assertTrue(!sounder.isReceiving(), "A cut wire carries nothing");
        helper.succeed();
    }

    // ---- recipes

    @GameTest(template = "empty")
    public static void electricRecipesAreUnique(GameTestHelper helper) {
        List<String> names = List.of("porcelain_insulator", "draw_plate", "fuse_link", "knife_switch", "fuse_box", "ammeter",
                "voltmeter", "voltaic_pile", "daniell_cell", "lead_acid_battery", "dynamo", "electric_motor", "water_turbine",
                "copper_refining_cell", "zinc_electrowinning_cell", "water_electrolyser", "diaphragm_cell", "mercury_cell",
                "downs_cell", "magnesium_cell", "hall_heroult_cell", "plating_bath", "resistance_furnace", "arc_furnace",
                "telegraph", "incandescent_lamp", "arc_lamp");
        var manager = helper.getLevel().getRecipeManager();
        int checked = 0;
        for (String name : names) {
            RecipeHolder<?> holder = manager.byKey(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(TRTR.MODID, name)).orElse(null);
            helper.assertTrue(holder != null && holder.value() instanceof ShapedRecipe, "Recipe trtr:" + name + " is loaded");
            ShapedRecipe recipe = (ShapedRecipe) holder.value();
            helper.assertTrue(recipe.getWidth() == 3 || recipe.getHeight() == 3, name + " does not fit the 2x2 grid");
            List<ItemStack> grid = new ArrayList<>();
            boolean craftable = true;
            for (Ingredient ingredient : recipe.getIngredients()) {
                if (ingredient.isEmpty()) {
                    grid.add(ItemStack.EMPTY);
                } else if (ingredient.getItems().length == 0) {
                    craftable = false; // a tag another module will fill (lead ingots)
                } else {
                    grid.add(ingredient.getItems()[0].copy());
                }
            }
            if (!craftable) continue;
            CraftingInput input = CraftingInput.of(recipe.getWidth(), recipe.getHeight(), grid);
            List<RecipeHolder<CraftingRecipe>> matches = manager.getRecipesFor(RecipeType.CRAFTING, input, helper.getLevel());
            helper.assertTrue(matches.size() == 1 && matches.getFirst().id().getPath().equals(name),
                    name + " must be the only recipe for its grid, got " + matches.stream().map(match -> match.id().toString()).toList());
            ItemStack made = matches.getFirst().value().assemble(input, helper.getLevel().registryAccess());
            helper.assertTrue(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(made.getItem()).getPath().equals(name), name + " makes itself");
            checked++;
        }
        helper.assertTrue(checked >= 25, "Nearly all recipes can be laid out today: " + checked);
        // The dynamo wants a precision-4 part.
        CraftingInput bare = CraftingInput.of(3, 3, List.of(new ItemStack(Items.IRON_INGOT), new ItemStack(ElectricModule.OVERHEAD_WIRE.get()),
                new ItemStack(Items.IRON_INGOT), new ItemStack(ElectricModule.OVERHEAD_WIRE.get()), new ItemStack(Items.IRON_INGOT),
                new ItemStack(ElectricModule.OVERHEAD_WIRE.get()), new ItemStack(Items.IRON_INGOT), new ItemStack(Items.COPPER_INGOT),
                new ItemStack(Items.IRON_INGOT)));
        var motor = manager.getRecipesFor(RecipeType.CRAFTING, bare, helper.getLevel());
        helper.assertTrue(motor.size() == 1 && motor.getFirst().id().getPath().equals("electric_motor"),
                "Without the precision part the same frame is only a motor");
        ItemStack pitch = Ingredient.of(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "materials/pitch"))).getItems()[0].copy();
        ItemStack green = manager.getRecipesFor(RecipeType.CRAFTING, CraftingInput.of(3, 1, List.of(new ItemStack(Items.CHARCOAL),
                new ItemStack(Items.COAL), pitch)), helper.getLevel()).getFirst().value()
                .assemble(CraftingInput.EMPTY, helper.getLevel().registryAccess());
        helper.assertTrue(green.is(ElectricModule.GREEN_ELECTRODE.get()), "Carbon filler and pitch make a green electrode");
        helper.succeed();
    }
}
