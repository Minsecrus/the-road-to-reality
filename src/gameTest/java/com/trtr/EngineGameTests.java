package com.trtr;

import net.minecraft.world.level.ChunkPos;
import java.util.List;
import java.util.ArrayList;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.civ.Civilization;
import com.trtr.civ.Milestone;
import com.trtr.electric.AlternatorBlockEntity;
import com.trtr.electric.ElectricModule;
import com.trtr.engine.EngineBlockEntity;
import com.trtr.engine.EngineModule;
import com.trtr.engine.Lorry;
import com.trtr.engine.Tractor;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.GasHolderBlockEntity;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.WaterPails;
import com.trtr.ironworks.IronworksModule;
import com.trtr.life.LifeModule;
import com.trtr.power.MechanicalNetwork;
import com.trtr.power.PowerModule;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 内燃机和它带的车（docs/040）：一套发电机组，一辆车夫开的载货汽车，一台拖拉机。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class EngineGameTests {
    private static Solution litres(Substance oil, double litres) {
        return Oils.of(Mixture.of(293, oil, litres * 1000 * oil.density() / oil.molarMass()));
    }

    private static ItemStack jar(Solution content) {
        ItemStack jar = new ItemStack(FluidModule.item(com.trtr.fluid.VesselKind.GLAZED_JAR));
        com.trtr.fluid.FluidItems.setContent(jar, content);
        return jar;
    }

    private static void click(EngineBlockEntity engine, ServerPlayer player, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        if (held.isEmpty()) engine.useEmpty(player);
        else engine.use(player, InteractionHand.MAIN_HAND, held);
    }

    /**
     * 汽油机带交流发电机点一盏灯：柴油倒进去起不来，抽出来换汽油就行；手摇起动，装上起动机和灌了酸的电池以后红石一通自己起动；
     * 汽油从高处的桶里经管子来。装了调速器频率才稳。关在屋里一氧化碳积起来，接上烟囱就散了。旁边煤气机从储气柜烧煤气。
     */
    @GameTest(template = "empty", batch = "engine_set", timeoutTicks = 400)
    public static void aPetrolEngineRunsAGeneratingSet(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        int before = Civilization.level(level);
        ServerPlayer player = TestPlayers.mock(helper);
        BlockPos at = new BlockPos(2, 1, 2);
        helper.setBlock(at, EngineModule.PETROL_ENGINE.get());
        helper.setBlock(at.east(), ElectricModule.ALTERNATOR.get());
        helper.setBlock(at.east(2), ElectricModule.INCANDESCENT_LAMP.get());
        EngineBlockEntity engine = helper.getBlockEntity(at);
        AlternatorBlockEntity alternator = helper.getBlockEntity(at.east());

        click(engine, player, new ItemStack(LifeModule.PLANT_OIL.get(), 4));
        click(engine, player, WaterPails.fullWooden());
        click(engine, player, jar(litres(Oils.HEXADECANE, 0.5)));
        helper.assertTrue(!engine.pull(2000) && engine.motor().stopped().equals("heavy_fuel"), "diesel oil will not fire: " + engine.status().getString());
        while (!engine.motor().fuel().isEmpty()) {
            double had = engine.motor().fuelFraction();
            click(engine, player, new ItemStack(FluidModule.item(com.trtr.fluid.VesselKind.GLAZED_JAR)));
            helper.assertTrue(engine.motor().fuelFraction() < had, "an empty jar draws the tank off");
        }
        BlockPos barrel = at.above(2).west();
        helper.setBlock(barrel, FluidModule.block(com.trtr.fluid.VesselKind.LARGE_BARREL));
        helper.<VesselBlockEntity>getBlockEntity(barrel).setSolution(litres(Oils.OCTANE, 4));
        helper.setBlock(barrel.below(), FluidModule.CERAMIC_PIPE.get());
        helper.setBlock(at.west(), FluidModule.CERAMIC_PIPE.get());

        BlockPos gas = new BlockPos(2, 1, 6);
        helper.setBlock(gas, EngineModule.GAS_ENGINE.get());
        helper.setBlock(gas.east(), PowerModule.FLYWHEEL.get().defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, Direction.Axis.X));
        helper.setBlock(gas.west(), FluidModule.GAS_PIPE.get());
        helper.setBlock(gas.west().north(), FluidModule.GAS_HOLDER.get());
        helper.<GasHolderBlockEntity>getBlockEntity(gas.west().north()).accept(Mixture.of(293, TRTRSubstances.CARBON_MONOXIDE, 20).plus(TRTRSubstances.HYDROGEN, 20));
        helper.setBlock(gas.west().north(2), Blocks.REDSTONE_BLOCK);
        EngineBlockEntity burner = helper.getBlockEntity(gas);

        helper.startSequence().thenWaitUntil(() -> {
            helper.assertTrue(engine.motor().fuelFraction() > 0.2, "petrol runs down the pipe into the tank");
            helper.assertTrue(burner.motor().fuelFraction() > 0.5, "the gas bag fills from the holder");
        }).thenExecute(() -> {
            helper.assertTrue(engine.pull(150) || engine.pull(150), "two pulls at the flywheel start it: " + engine.status().getString());
            helper.assertTrue(burner.pull(500), "the gas engine fires: " + burner.status().getString());
        }).thenWaitUntil(() -> {
            helper.assertTrue(alternator.shaftWatts() > 10 && engine.motor().running(), "the lamp loads the set: " + engine.status().getString());
            helper.assertTrue(Civilization.level(level) >= Milestone.PETROLEUM.level(), "an engine on refined oil drives a load");
        }).thenExecute(() -> {
            Civilization.set(level.getServer(), com.trtr.process.CivLedger.SERVER, before);
            for (int second = 0; second < 30; second++) MechanicalNetwork.TYPE.settle(level, engine.getBlockPos());
            helper.assertTrue(alternator.hertz() > 55, "one lamp is no load for twenty kilowatts: without a governor it races, " + alternator.hertz() + " Hz");
            click(engine, player, new ItemStack(IronworksModule.CENTRIFUGAL_GOVERNOR.get()));
            for (int second = 0; second < 60; second++) MechanicalNetwork.TYPE.settle(level, engine.getBlockPos());
            helper.assertTrue(Math.abs(alternator.hertz() - 50) < 0.5, "the governor holds " + alternator.hertz() + " Hz");

            // Shut in a glass box the carbon monoxide gathers; a stack through the roof carries it off.
            box(helper, at.offset(-1, -1, -1), at.offset(3, 2, 1), at);
            Atmosphere.clear(level);
            for (int second = 0; second < 60; second++) MechanicalNetwork.TYPE.settle(level, engine.getBlockPos());
            double shut = Atmosphere.concentration(level, engine.getBlockPos().above(), TRTRSubstances.CARBON_MONOXIDE);
            helper.assertTrue(shut > 0.02, "a minute indoors and the air is foul: " + shut);
            for (int y = 1; y <= 3; y++) helper.setBlock(at.above(y), FluidModule.FLUE.get());
            Atmosphere.clear(level);
            for (int second = 0; second < 60; second++) MechanicalNetwork.TYPE.settle(level, engine.getBlockPos());
            double vented = Atmosphere.concentration(level, engine.getBlockPos().south().above(), TRTRSubstances.CARBON_MONOXIDE);
            helper.assertTrue(vented < shut / 10, "the flue takes it out: " + vented);

            // Battery and starter: dry at first, filled from a vessel of acid, charged by the engine; then a signal starts it.
            BlockPos vat = new BlockPos(6, 1, 1);
            helper.setBlock(vat, FluidModule.block(com.trtr.fluid.VesselKind.STONEWARE_VAT));
            VesselBlockEntity acid = helper.getBlockEntity(vat);
            acid.setSolution(Solution.of(700, FluidSubstances.SULFURIC_ACID, 5));
            ItemStack battery = new ItemStack(EngineModule.STARTER_BATTERY.get());
            player.setItemInHand(InteractionHand.MAIN_HAND, battery);
            BlockPos vatAt = helper.absolutePos(vat);
            player.gameMode.useItemOn(player, level, battery, InteractionHand.MAIN_HAND,
                    new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(vatAt), Direction.UP, vatAt, false));
            click(engine, player, battery);
            click(engine, player, new ItemStack(EngineModule.STARTER_MOTOR.get()));
            for (int second = 0; second < 120; second++) MechanicalNetwork.TYPE.settle(level, engine.getBlockPos());
            helper.assertTrue(engine.motor().canStartItself(), "two minutes' running charge the battery: " + engine.status().getString());
            engine.motor().stop("switched_off");
            CompoundTag saved = engine.saveWithoutMetadata(level.registryAccess());
            helper.setBlock(at, Blocks.AIR);
            helper.setBlock(at, EngineModule.PETROL_ENGINE.get());
            EngineBlockEntity again = helper.getBlockEntity(at);
            again.loadWithComponents(saved, level.registryAccess());
            again.ensureJoined();
            helper.assertTrue(!again.motor().running() && again.governed() && again.motor().starter(), "what was fitted stays fitted");
            helper.setBlock(at.north(), Blocks.REDSTONE_BLOCK);
            MechanicalNetwork.TYPE.settle(level, again.getBlockPos());
            helper.assertTrue(again.motor().running(), "a redstone signal starts it: " + again.status().getString());
            Atmosphere.clear(level);
            player.getServer().getPlayerList().remove(player);
        }).thenSucceed();
    }

    private static void box(GameTestHelper helper, BlockPos from, BlockPos to, BlockPos engine) {
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            boolean wall = pos.getX() == from.getX() || pos.getX() == to.getX() || pos.getY() == from.getY() || pos.getY() == to.getY()
                    || pos.getZ() == from.getZ() || pos.getZ() == to.getZ();
            if (wall && helper.getBlockState(pos).isAir()) helper.setBlock(pos, Blocks.GLASS);
        }
    }

    /**
     * 人走了，厂房要卸得掉。区块停下以后设备还在网络上留一阵；结算去看它们的方块，就会把区块拉回来。二十几张网错开着每刻都有一张在看，
     * 区块便永远进进出出，慢机器上连新区块都生成不出来。
     */
    @GameTest(template = "empty", batch = "engine_left", timeoutTicks = 1500)
    public static void anEngineHouseLeftAloneIsUnloaded(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos chunk = new ChunkPos(helper.absolutePos(new BlockPos(3200, 1, 0)));
        level.setChunkForced(chunk.x, chunk.z, true);
        List<BlockPos> engines = new ArrayList<>();
        for (int i = 0; i < 28; i++) {
            BlockPos pos = chunk.getBlockAt(3 + i % 4 * 4, helper.absolutePos(BlockPos.ZERO).getY() + 1, 1 + i / 4 * 2);
            level.setBlockAndUpdate(pos, EngineModule.PETROL_ENGINE.get().defaultBlockState());
            engines.add(pos);
        }
        var graph = MechanicalNetwork.TYPE.graph(level);
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(engines.stream().allMatch(graph::contains), "The engines are on their networks");
            level.setChunkForced(chunk.x, chunk.z, false);
            helper.succeedWhen(() -> helper.assertTrue(engines.stream().noneMatch(graph::contains), "Their chunk goes away"));
        });
    }

    /** 车夫用旗边的桶给汽车加满油，摇着，装上三叠石头，穿过两格宽的门洞、翻过两格高的坎开到仓库，卸空开回来。没有牛。 */
    @GameTest(template = "plant", batch = "engine_lorry", timeoutTicks = 1800)
    public static void theCarterDrivesTheLorry(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        level.setDayTime(1000);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) helper.setBlock(new BlockPos(x, 1, z), SettlerModule.PACKED_EARTH_ROAD.get());
            for (int z = 5; z <= 8; z++) {
                for (int y = 2; y <= (z == 6 || z == 7 ? 3 : 2); y++) helper.setBlock(new BlockPos(x, y, z), SettlerModule.PACKED_EARTH_ROAD.get());
            }
            for (int y = 2; y <= 4 && x != 11 && x != 12; y++) helper.setBlock(new BlockPos(x, y, 9), Blocks.STONE_BRICKS);
        }
        Settlement settlement = SettlerGameTests.settlement(helper, SettlerGameTests.player(helper, "lorry-owner"));
        settlement.setRadius(16);
        BlockPos depot = new BlockPos(14, 2, 14);
        BlockPos home = SettlerGameTests.STORE_FLAG.offset(1, 0, 1);
        for (BlockPos flag : new BlockPos[] {depot, home}) helper.setBlock(flag, SettlerModule.ROUTE_FLAG.get());
        settlement.link(helper.absolutePos(depot), helper.absolutePos(home));
        helper.setBlock(depot.east(), Blocks.BARREL);
        BarrelBlockEntity goods = helper.getBlockEntity(depot.east());
        for (int slot = 0; slot < 3; slot++) goods.setItem(slot, new ItemStack(Items.COBBLESTONE, 64)); // a few minutes of handling for twenty
        BlockPos pump = new BlockPos(8, 2, 15);
        helper.setBlock(pump, FluidModule.block(com.trtr.fluid.VesselKind.LARGE_BARREL));
        helper.<VesselBlockEntity>getBlockEntity(pump).setSolution(litres(Oils.OCTANE, 4));

        Lorry lorry = new Lorry(EngineModule.LORRY.get(), level);
        Vec3 at = helper.absoluteVec(new Vec3(10, 2, 12.5));
        lorry.moveTo(at.x, at.y, at.z, 180, 0);
        lorry.motor().addWater(2000);
        lorry.motor().addOil(1000);
        lorry.fitTyres(new ItemStack(EngineModule.LEATHER_TYRE.get(), 4));
        level.addFreshEntity(lorry);
        SettlerEntity carter = SettlerGameTests.settler(helper, settlement);
        carter.setPos(Vec3.atBottomCenterOf(helper.absolutePos(depot.west())));
        carter.assign(Professions.CARTER, helper.absolutePos(depot));

        boolean[] seen = {false, false};
        helper.onEachTick(() -> {
            seen[0] |= helper.relativeVec(lorry.position()).y > 2.9;
            seen[1] |= carter.getVehicle() == lorry;
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(SettlerGameTests.stored(helper, Items.COBBLESTONE) == 3 * 64, "All three stacks are in the store: "
                    + SettlerGameTests.stored(helper, Items.COBBLESTONE) + "; lorry " + helper.relativeVec(lorry.position()) + " " + lorry.status().getString() + ", carter "
                    + helper.relativeVec(carter.position()) + (carter.getVehicle() == lorry ? " aboard" : " on foot"));
            helper.assertTrue(seen[0] && seen[1] && lorry.isEmpty(), "the lorry went over the ridge with him in it");
            helper.assertTrue(lorry.distanceToSqr(Vec3.atCenterOf(helper.absolutePos(depot))) < 81, "and is back at the depot: " + helper.relativeVec(lorry.position()));
            lorry.discard();
            SettlerGameTests.finish(helper, settlement);
        });
    }

    /** 拖拉机：摇把摇着，坐上去放下犁开过一块草地，身后三格宽的耕地都播上了麦子；麦子熟了换上收割机再开一趟，都进了斗。 */
    @GameTest(template = "empty", batch = "engine_tractor", timeoutTicks = 1200)
    public static void aTractorPloughsSowsAndReaps(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (int x = 0; x < 9; x++) {
            for (int z = 0; z < 9; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK);
        }
        ServerPlayer driver = TestPlayers.mock(helper);
        Tractor made = new Tractor(EngineModule.TRACTOR.get(), level);
        Vec3 start = helper.absoluteVec(new Vec3(2.5, 1, 4.5));
        made.moveTo(start.x, start.y, start.z, -90, 0);
        level.addFreshEntity(made);
        use(driver, made, jar(litres(Oils.HEXADECANE, 0.25)));
        use(driver, made, WaterPails.fullWooden());
        use(driver, made, new ItemStack(LifeModule.PLANT_OIL.get()));
        use(driver, made, new ItemStack(EngineModule.TRACTOR_PLOUGH.get()));
        made.setItem(0, new ItemStack(Items.WHEAT_SEEDS, 64));
        CompoundTag saved = made.saveWithoutId(new CompoundTag());
        made.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        Tractor tractor = new Tractor(EngineModule.TRACTOR.get(), level);
        tractor.load(saved);
        level.addFreshEntity(tractor);
        helper.assertTrue(tractor.implement().is(EngineModule.TRACTOR_PLOUGH.get()) && tractor.motor().fuelFraction() > 0, "the plough and the fuel are kept");

        helper.onEachTick(() -> {
            driver.setYRot(-90);
            driver.zza = driver.getVehicle() == tractor && helper.relativeVec(tractor.position()).x < 8 ? 1 : 0;
        });
        helper.startSequence().thenWaitUntil(() -> {
            if (!tractor.motor().running()) use(driver, tractor, new ItemStack(EngineModule.STARTING_HANDLE.get()));
            helper.assertTrue(tractor.motor().running(), "the handle starts it: " + tractor.status().getString());
        }).thenExecute(() -> {
            use(driver, tractor, ItemStack.EMPTY);
            helper.assertTrue(driver.getVehicle() == tractor, "the driver is in the seat");
            tractor.lower(true);
        }).thenWaitUntil(() -> helper.assertTrue(helper.relativeVec(tractor.position()).x >= 8, "it ploughs across: " + helper.relativeVec(tractor.position())))
                .thenExecute(() -> {
                    int sown = 0;
                    for (int x = 1; x <= 5; x++) {
                        for (int z = 3; z <= 5; z++) {
                            helper.assertTrue(helper.getBlockState(new BlockPos(x, 0, z)).is(Blocks.FARMLAND), "ploughed at " + x + "," + z);
                            BlockState crop = helper.getBlockState(new BlockPos(x, 1, z));
                            if (crop.is(Blocks.WHEAT)) sown++;
                            helper.setBlock(new BlockPos(x, 1, z), ((CropBlock) Blocks.WHEAT).getStateForAge(7));
                        }
                    }
                    helper.assertTrue(sown == 15 && tractor.getItem(0).getCount() <= 64 - 15, "sown behind the plough: " + sown);
                    driver.stopRiding();
                    use(driver, tractor, new ItemStack(EngineModule.REAPER.get()));
                    Vec3 back = helper.absoluteVec(new Vec3(1, 1, 4.5));
                    tractor.moveTo(back.x, back.y, back.z, -90, 0);
                    use(driver, tractor, ItemStack.EMPTY);
                    tractor.lower(true);
                }).thenWaitUntil(() -> helper.assertTrue(helper.relativeVec(tractor.position()).x >= 6, "and reaps across"))
                .thenExecute(() -> {
                    int wheat = 0;
                    for (int slot = 0; slot < Tractor.SLOTS; slot++) if (tractor.getItem(slot).is(Items.WHEAT)) wheat += tractor.getItem(slot).getCount();
                    for (int x = 3; x <= 5; x++) helper.assertTrue(helper.getBlockState(new BlockPos(x, 1, 4)).isAir(), "cut at " + x);
                    helper.assertTrue(wheat >= 3, "the wheat is in the bin: " + wheat);
                    driver.stopRiding();
                    tractor.discard();
                    driver.getServer().getPlayerList().remove(driver);
                }).thenSucceed();
    }

    private static void use(ServerPlayer player, Entity target, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        target.interact(player, InteractionHand.MAIN_HAND);
    }
}
