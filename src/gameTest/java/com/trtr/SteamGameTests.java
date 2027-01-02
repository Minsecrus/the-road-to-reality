package com.trtr;

import com.trtr.chem.Solution;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.electric.ElectricModule;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.FluidTransport;
import com.trtr.fluid.PumpBlock;
import com.trtr.fluid.PumpBlockEntity;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.heat.HeatModule;
import com.trtr.heat.RoomHeater;
import com.trtr.heat.SteamDevices;
import com.trtr.heat.SteamMains;
import com.trtr.heat.SteamValveBlock;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.SteamEngineBlockEntity;
import com.trtr.power.MachineBlock;
import com.trtr.process.ElectricHeat;
import com.trtr.process.PipeHeat;
import com.trtr.process.Solutions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 一把火先发电再供热（docs/059）：汽从细管进汽轮机，抽出来的从粗管去暖气片，水从疏水器回来，热水绕一圈回家。热和水都对得上。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class SteamGameTests {
    private static <T extends BlockEntity> T place(GameTestHelper helper, BlockPos pos, Block block) {
        helper.setBlock(pos, block);
        return helper.getBlockEntity(pos);
    }

    @GameTest(template = "empty", timeoutTicks = 3000)
    public static void oneFireMakesCurrentAndWarmsTheHouses(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BoilerBlockEntity boiler = place(helper, new BlockPos(1, 3, 2), IronworksModule.STEEL_BOILER.get());
        boiler.boiler().setSafetyValve(true);
        boiler.boiler().addWater(18_000, true, 370);
        boiler.boiler().addFuel(2e9);
        boiler.boiler().ignite();
        for (int x = 2; x <= 4; x++) helper.setBlock(new BlockPos(x, 3, 2), HeatModule.STEAM_PIPE.get());
        BlockPos turbineAt = new BlockPos(5, 3, 2), dynamoAt = turbineAt.east();
        // the exhaust main: a stop valve, then a run with radiators on it and a trap under its far end
        BlockPos valve = new BlockPos(5, 5, 2);
        helper.setBlock(new BlockPos(5, 4, 2), HeatModule.EXHAUST_PIPE.get());
        helper.setBlock(valve, HeatModule.STEAM_VALVE.get());
        helper.setBlock(new BlockPos(5, 6, 2), HeatModule.EXHAUST_PIPE.get());
        for (int z = 3; z <= 8; z++) helper.setBlock(new BlockPos(5, 6, z), HeatModule.EXHAUST_PIPE.get());
        SteamDevices.Radiator[] radiators = new SteamDevices.Radiator[6];
        for (int i = 0; i < 6; i++) radiators[i] = place(helper, new BlockPos(5, 7, 3 + i), HeatModule.RADIATOR.get());
        for (int y = 3; y <= 5; y++) helper.setBlock(new BlockPos(5, y, 8), HeatModule.EXHAUST_PIPE.get());
        place(helper, new BlockPos(5, 2, 8), HeatModule.STEAM_TRAP.get());
        VesselBlockEntity returned = place(helper, new BlockPos(5, 1, 8), FluidModule.block(VesselKind.IRON_TANK));
        // the load: one arc, sixty kilowatts
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            helper.setBlock(turbineAt, IronworksModule.STEAM_TURBINE.get().defaultBlockState().setValue(MachineBlock.FACING, facing));
            helper.setBlock(dynamoAt, ElectricModule.DYNAMO.get().defaultBlockState().setValue(MachineBlock.FACING, facing));
            SteamEngineBlockEntity turbine = helper.getBlockEntity(turbineAt);
            turbine.ensureJoined();
            helper.<com.trtr.power.MechanicalBlockEntity>getBlockEntity(dynamoAt).ensureJoined();
            if (turbine.networkComponent().nodes().size() > 1) break;
        }
        helper.setBlock(dynamoAt.east(), ElectricModule.BUSBAR.get());
        ElectricFurnaceBlockEntity furnace = place(helper, dynamoAt.east(2), ElectricModule.ARC_FURNACE.get());
        furnace.insert(new ItemStack(ElectricModule.GRAPHITE_ELECTRODE.get()));
        furnace.setSetpoint(ElectricHeat.ARC_K);
        furnace.setOn(true);

        SteamEngineBlockEntity turbine = helper.getBlockEntity(turbineAt);
        helper.assertTrue(turbine.fitGovernor(), "A governor, or it would swallow steam for a full load whatever the load");
        double[] open = new double[2];
        helper.startSequence().thenExecuteAfter(1800, () -> {
            double radiated = 0;
            for (SteamDevices.Radiator each : radiators) radiated += each.watts();
            helper.assertTrue(turbine.stopped().equals("running") && turbine.output() > 50_000, "Steam from a pipe drives it: " + turbine.stopped() + ", " + turbine.output());
            double atm = SteamMains.atm(level, helper.absolutePos(new BlockPos(5, 6, 5)));
            helper.assertTrue(radiated > 25_000 && radiated < 45_000 && atm > 1.3, "Six radiators on its exhaust: " + radiated + " W at " + atm + " atm");
            helper.assertTrue(turbine.heating() > radiated && turbine.heating() < 1.4 * radiated, "All of it comes out of the turbine, and what the bare pipe loses besides: " + turbine.heating());
            helper.assertTrue(returned.volumeMb() > 300 && returned.solution().temperatureK() > 340, "The water it turned into comes home hot: " + returned.volumeMb() + " mB at " + returned.solution().temperatureK());
            open[0] = turbine.strength();
            open[1] = turbine.heating();
            helper.setBlock(valve, helper.getBlockState(valve).setValue(SteamValveBlock.OPEN, false));
        }).thenExecuteAfter(50, () -> {
            double lost = (turbine.strength() - open[0]) * turbine.engine().watts();
            helper.assertTrue(turbine.heating() < 0.1 * open[1], "The valve is shut: " + turbine.heating());
            helper.assertTrue(lost > 0.03 * open[1] && lost < 0.25 * open[1], "Heat off the exhaust costs a little of the shaft, far less than its own worth: " + lost + " W for " + open[1]);
        }).thenExecuteAfter(100, () -> {
            double cold = SteamMains.atm(level, helper.absolutePos(new BlockPos(5, 6, 5)));
            helper.assertTrue(cold < 0.2, "and the main beyond it goes cold: " + cold);
        }).thenSucceed();
    }

    @GameTest(template = "empty")
    public static void hotWaterAndStoredSteamLoseNothingOnTheWay(GameTestHelper helper) {
        // tank, pump, calorifier, radiator, and home to the tank
        VesselBlockEntity tank = place(helper, new BlockPos(1, 2, 1), FluidModule.block(VesselKind.IRON_TANK));
        tank.setSolution(Solution.water(4000).atTemperature(330));
        BlockPos pumpAt = new BlockPos(3, 2, 1);
        helper.setBlock(new BlockPos(2, 2, 1), FluidModule.CAST_IRON_PIPE.get());
        helper.setBlock(pumpAt, FluidModule.PUMP.get().defaultBlockState().setValue(PumpBlock.FACING, Direction.EAST));
        helper.setBlock(new BlockPos(4, 2, 1), HeatModule.CALORIFIER.get());
        for (BlockPos pos : new BlockPos[] {new BlockPos(5, 2, 1), new BlockPos(5, 2, 2), new BlockPos(5, 2, 3), new BlockPos(4, 2, 3), new BlockPos(2, 2, 3), new BlockPos(1, 2, 3), new BlockPos(1, 2, 2)}) {
            helper.setBlock(pos, FluidModule.CAST_IRON_PIPE.get().defaultBlockState().setValue(com.trtr.fluid.PipeBlock.LAGGED, true));
        }
        helper.setBlock(new BlockPos(3, 2, 3), HeatModule.RADIATOR.get());
        PumpBlockEntity pump = helper.getBlockEntity(pumpAt);
        SteamDevices.Calorifier calorifier = helper.getBlockEntity(new BlockPos(4, 2, 1));
        SteamDevices.Radiator radiator = helper.getBlockEntity(new BlockPos(3, 2, 3));
        double given = 0, before = tank.solution().temperatureK() * Solutions.heatCapacity(tank.solution()), pipes = 0;
        for (int second = 0; second < 60; second++) {
            given += calorifier.takeHeat(20_000, 384);
            pump.supplied(1);
            FluidTransport.push(tank);
            calorifier.stepSecond();
            radiator.stepSecond();
            pipes += (7 * PipeHeat.wallWattsPerK(0.08, true) + PipeHeat.wallWattsPerK(0.08, false)) * (tank.solution().temperatureK() - com.trtr.fluid.Atmosphere.ambientK(helper.getLevel(), helper.absolutePos(pumpAt)));
        }
        double gained = tank.solution().temperatureK() * Solutions.heatCapacity(tank.solution()) - before, room = radiator.collect();
        helper.assertTrue(tank.volumeMb() > 3999.9 && room > 60 * 1500 && given > 300_000, "It goes round and warms the room: " + room + " J, fed " + given);
        double stays = given - gained - room;
        helper.assertTrue(stays > 0 && stays < 400_000 + 2 * pipes, "What was put in is in the water, in the room, in the coil or off the pipes: " + given + " = " + gained + " + " + room + " + " + stays);
        helper.assertTrue(radiator.collect() == 0 && RoomHeater.around(helper.getLevel(), helper.absolutePos(pumpAt), 4).contains(radiator), "Counted once");

        // Well water out of limestone scales its tubes, by the lime that is in it; a jar of dilute acid takes the scale off again.
        Solution river = com.trtr.process.WaterQuality.season(Solution.water(100).atTemperature(300), com.trtr.process.WaterQuality.ground(1)), once = river;
        var lime = com.trtr.chem.WaterChemistry.CALCIUM_BICARBONATE;
        double left = 0;
        for (int second = 0; second < 8000; second++) {
            calorifier.takeHeat(400_000, 384);
            once = calorifier.through(river);
            calorifier.passed(river, once);
            left += once.solutes().amountOf(lime);
        }
        helper.assertTrue(left < 8000 * river.solutes().amountOf(lime) - 0.5 && calorifier.clean() < 0.9, "The lime is in the tubes, not in the water: " + calorifier.clean());
        helper.assertTrue(com.trtr.upkeep.Upkeep.due(calorifier) != null == calorifier.clean() <= 0.7, "It asks to be cleaned when it is thick enough: " + calorifier.clean());
        var acid = new ItemStack(com.trtr.fluid.FluidModule.item(VesselKind.GLAZED_JAR));
        com.trtr.fluid.FluidItems.setContent(acid, Solution.of(250, com.trtr.chem.FluidSubstances.HYDROCHLORIC_ACID, 20));
        calorifier.use(TestPlayers.mock(helper), net.minecraft.world.InteractionHand.MAIN_HAND, acid);
        helper.assertTrue(calorifier.clean() > 0.999 && com.trtr.fluid.FluidItems.content(acid).solutes().amountOf(com.trtr.chem.FluidSubstances.CALCIUM_CHLORIDE) > 0.5, "The acid has it all, as chloride");

        // the accumulator: steam goes in as hot water and comes out as steam
        SteamDevices.Accumulator store = place(helper, new BlockPos(7, 2, 5), HeatModule.ACCUMULATOR.get());
        store.fill(Solution.water(45_000).atTemperature(373));
        double water = store.waterMb(), put = 0;
        for (int second = 0; second < 40; second++) {
            var demand = store.demands(true);
            if (demand == null || demand.atm() > 16) break;
            store.delivered(true, demand.joules(), 16);
            put += demand.joules();
        }
        helper.assertTrue(put > 10e6 && store.innerAtm() > 10 && store.waterMb() > water + 4000, "Charged: " + put + " J, " + store.innerAtm() + " atm, " + store.waterMb() + " mB");
        net.minecraft.nbt.CompoundTag saved = store.saveWithFullMetadata(helper.getLevel().registryAccess());
        helper.setBlock(new BlockPos(7, 2, 5), net.minecraft.world.level.block.Blocks.AIR);
        store = place(helper, new BlockPos(7, 2, 5), HeatModule.ACCUMULATOR.get());
        store.loadWithComponents(saved, helper.getLevel().registryAccess());
        double back = 0;
        for (int second = 0; second < 200 && store.supplies(false) != null; second++) {
            double out = store.supplies(false).joules();
            store.supplied(false, out, 1.4);
            back += out;
        }
        helper.assertTrue(Math.abs(back / put - 1) < 0.05 && Math.abs(store.waterMb() - water) < 300, "and it gives back what it was given: " + back + " of " + put + ", " + store.waterMb() + " mB");
        helper.succeed();
    }

    /** 摆拍搭得起来，也真的是那个样子：积水的管子报修，裂了的窑报修，糊好就不报；塔把冷凝器的热带走，水不够它蒸的就只剩风。 */
    @GameTest(template = "empty", timeoutTicks = 800)
    public static void floodsCracksAndTowersSayWhatTheyAre(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos dip = com.trtr.clientcheck.HeatScenes.hammering(level, helper.absolutePos(new BlockPos(0, 3, 0)));
        com.trtr.clientcheck.HeatScenes.warmRoom(level, helper.absolutePos(new BlockPos(0, 3, 3)));
        com.trtr.clientcheck.HeatScenes.store(level, helper.absolutePos(new BlockPos(0, 2, 7)));
        com.trtr.block.entity.KilnBlockEntity cracked = com.trtr.clientcheck.HeatScenes.kilns(level, helper.absolutePos(new BlockPos(0, 2, 11)));
        com.trtr.clientcheck.HeatScenes.rods(level, helper.absolutePos(new BlockPos(0, 6, 11)));
        com.trtr.heat.CoolingTower tower = com.trtr.clientcheck.HeatScenes.tower(level, helper.absolutePos(new BlockPos(11, 2, 2)));
        helper.assertTrue(helper.getBlockState(new BlockPos(4, 6, 11)).getValue(com.trtr.electric.RodFurnaceBlock.RODS) == 3, "Sixteen rods fill the row under the door");
        helper.startSequence().thenExecuteAfter(45, () -> {
            com.trtr.upkeep.Fault wet = com.trtr.upkeep.Upkeep.due(level.getBlockEntity(helper.absolutePos(new BlockPos(0, 3, 0))));
            helper.assertTrue(wet != null && wet.kind().equals("steam.wet") && SteamMains.water(level, dip) > 0.5, "The boiler hears the water in its main: " + wet);
            SteamMains.flood(level, dip, 1);
        }).thenExecuteAfter(45, () -> {
            com.trtr.upkeep.Fault full = com.trtr.upkeep.Upkeep.due(level.getBlockEntity(helper.absolutePos(new BlockPos(0, 3, 0))));
            helper.assertTrue(full != null && full.kind().equals("steam.blocked") && full.urgency() == com.trtr.upkeep.Fault.Urgency.STOPPED, "Full to the brim nothing passes: " + full);
            helper.assertTrue(SteamMains.atm(level, helper.absolutePos(new BlockPos(7, 3, 0))) < 0.5, "and the far end is cold");
            com.trtr.upkeep.Fault kiln = com.trtr.upkeep.Upkeep.due(cracked);
            helper.assertTrue(kiln != null && kiln.kind().equals("kiln") && kiln.spares().getFirst().count() == 3, "Three lumps of clay for that kiln: " + kiln);
            cracked.furnace().extinguish();
            cracked.furnace().cool(cracked.stepParams(), 20_000);
            for (int lump = 0; lump < 3; lump++) helper.assertTrue(cracked.patch(), "It is cool enough to daub");
            helper.assertTrue(com.trtr.upkeep.Upkeep.due(cracked) == null, "and then it is whole");
        }).thenExecuteAfter(25, () -> {
            double wetBulb = com.trtr.fluid.Atmosphere.wetBulbK(level, tower.getBlockPos());
            double taken = tower.takeHeat(1e9, 333);
            helper.assertTrue(taken > 500_000 && taken < 6e6 && tower.takeHeat(1e9, 333) < 1, "Two metres square and three high gets rid of a turbine's heat, once a second: " + taken);
            helper.assertTrue(tower.takeHeat(1000, wetBulb - 1) == 0, "but nothing below the wet bulb");
        }).thenExecuteAfter(20, () -> {
            double evaporated = tower.evaporating() * Solutions.VAPORISATION_J_PER_MB;
            helper.assertTrue(evaporated > 0.7 * tower.watts() && evaporated < tower.watts(), "Most of it goes off in the vapour, the rest warms the wind: " + evaporated + " of " + tower.watts());
            for (BlockPos pos : BlockPos.betweenClosed(helper.absolutePos(new BlockPos(11, 2, 2)), helper.absolutePos(new BlockPos(12, 2, 3)))) level.setBlock(pos, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
        }).thenExecuteAfter(125, () -> {
            double dry = tower.takeHeat(1e9, 333);
            helper.assertTrue(dry > 10_000 && dry < 400_000, "Without water it is only a draughty box: " + dry);
        }).thenSucceed();
    }

    /** 一千安的食盐槽热到六十来度就停住，和真的一样；盐水稀了，电阻大，才烧得开。 */
    @GameTest(template = "empty")
    public static void aBrineCellRunsHotAndDoesNotBoil(GameTestHelper helper) {
        BlockPos at = new BlockPos(3, 2, 3);
        VesselBlockEntity vat = place(helper, at, FluidModule.block(VesselKind.STONEWARE_VAT));
        place(helper, at.above(), ElectricModule.DIAPHRAGM_CELL.get());
        double around = com.trtr.fluid.Atmosphere.ambientK(helper.getLevel(), helper.absolutePos(at));
        var brine = com.trtr.process.Electrolysis.Process.DIAPHRAGM;
        for (double molPerL : new double[] {5, 1}) {
            vat.setSolution(Solution.of(3000, com.trtr.chem.FluidSubstances.SODIUM_CHLORIDE, 3 * molPerL).atTemperature(around));
            for (int second = 0; second < 3000; second++) {
                vat.setSolution(com.trtr.process.CellVoltage.warm(brine, vat.solution(), 1000));
                vat.stepSecond();
            }
            double rise = vat.solution().temperatureK() - around;
            if (molPerL > 2) helper.assertTrue(rise > 30 && rise < 50 && Math.abs(rise - com.trtr.process.CellVoltage.steadyRiseK(brine, 1000, molPerL)) < 5 && vat.solution().waterMb() > 2990,
                    "Hot and steady: " + rise + " K over the room, " + vat.solution().waterMb() + " mB of water");
            else helper.assertTrue(vat.solution().waterMb() < 2900, "Weak brine boils: " + vat.solution());
        }
        helper.succeed();
    }
}
