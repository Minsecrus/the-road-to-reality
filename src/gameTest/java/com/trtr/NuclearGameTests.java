package com.trtr;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.LateChemSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Uranium;
import com.trtr.civ.Civilization;
import com.trtr.civ.Milestone;
import com.trtr.component.Compositions;
import com.trtr.electric.ElectricBlockEntity;
import com.trtr.electric.ElectricModule;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.geology.GeoOres;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.SteamEngineBlockEntity;
import com.trtr.network.ElectricSettlement;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.MechanicalNetwork;
import com.trtr.process.Ores;
import com.trtr.process.RadiationRules;
import com.trtr.process.geo.OreType;
import com.trtr.radiation.Contamination;
import com.trtr.radiation.Exposure;
import com.trtr.radiation.RadiationField;
import com.trtr.radiation.RadiationModule;
import com.trtr.reactor.Fuel;
import com.trtr.reactor.FuelChannelBlock;
import com.trtr.reactor.FuelChannelBlockEntity;
import com.trtr.reactor.FuelRackBlock;
import com.trtr.reactor.FuelRackBlockEntity;
import com.trtr.reactor.PileConsoleBlockEntity;
import com.trtr.reactor.ReactorModule;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Radioactivity and nuclear power end to end (docs/045). The numbers themselves are in NuclearRulesTest. */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class NuclearGameTests {
    private static final double K = Heat.AMBIENT_K;

    private static VesselBlockEntity vat(GameTestHelper helper, int x, Mixture solids, Solution liquor) {
        BlockPos pos = new BlockPos(x, 1, 1);
        helper.setBlock(pos, FluidModule.block(VesselKind.SETTLING_TANK));
        VesselBlockEntity vat = helper.getBlockEntity(pos);
        vat.setSolution(liquor);
        vat.addSolids(solids);
        for (int second = 0; second < 5; second++) vat.stepSecond();
        return vat;
    }

    /** Ore in, yellowcake and radium out: the uranium goes with the acid, the radium stays with the barium, peroxide leaves the manganese behind. */
    @GameTest(template = "empty")
    public static void oreGivesYellowcakeAndRadium(GameTestHelper helper) {
        Mixture ore = GeoOres.composition(OreType.PITCHBLENDE, Ores.Grade.MEDIUM);
        double uranium = Uranium.uraniumMol(ore);
        Mixture charge = ore.plus(ElectricSubstances.PYROLUSITE, 1.5);
        VesselBlockEntity leach = vat(helper, 1, charge, Solution.of(1500, FluidSubstances.SULFURIC_ACID, 7));
        double dissolved = leach.solution().solutes().amountOf(Uranium.URANYL_SULFATE);
        helper.assertTrue(dissolved > 0.95 * uranium, "The acid takes the uranium: " + dissolved + " of " + uranium);
        Mixture residue = leach.takeSediment();
        helper.assertTrue(residue.contains(Uranium.RADIUM_BARITE), "The radium stays with the barium in the residue");

        VesselBlockEntity crude = vat(helper, 2, Mixture.empty(K), leach.solution());
        crude.fill(Solution.of(800, FluidSubstances.AMMONIA, 24));
        for (int second = 0; second < 90; second++) crude.stepSecond();
        ItemStack cake = crude.scrape();
        helper.assertTrue(cake.is(RadiationModule.YELLOWCAKE.get()) && Compositions.of(cake).contains(Uranium.MANGANESE_HYDROXIDE), "Crude yellowcake carries manganese: " + cake + " of " + Compositions.of(cake).asMap());

        Mixture whole = Mixture.empty(K);
        for (var entry : Compositions.of(cake).asMap().entrySet()) whole = whole.plus(entry.getKey(), entry.getValue() * cake.getCount());
        VesselBlockEntity pure = vat(helper, 3, whole, Solution.of(1500, FluidSubstances.SULFURIC_ACID, 12));
        pure.fill(Solution.of(500, LateChemSubstances.HYDROGEN_PEROXIDE, 6));
        for (int second = 0; second < 90; second++) pure.stepSecond();
        ItemStack peroxide = pure.scrape();
        helper.assertTrue(peroxide.is(RadiationModule.YELLOWCAKE.get()) && Compositions.of(peroxide).contains(Uranium.URANIUM_PEROXIDE)
                && !Compositions.of(peroxide).contains(Uranium.MANGANESE_HYDROXIDE), "Peroxide brings down the uranium alone: " + Compositions.of(peroxide));

        Mixture barium = residue.filter(substance -> substance == Uranium.RADIUM_BARITE).scaled(10);
        VesselBlockEntity soda = vat(helper, 4, barium, Solution.of(2000, FluidSubstances.SODIUM_CARBONATE, 3).atTemperature(370));
        VesselBlockEntity acid = vat(helper, 5, soda.takeSediment(), Solution.of(300, FluidSubstances.HYDROCHLORIC_ACID, 3));
        acid.evaporate(5000, true);
        helper.assertTrue(acid.sediment().contains(Uranium.RADIUM_BARIUM_CHLORIDE), "Boiled down, the radium-bearing chloride crystallises: " + acid.sediment());
        helper.succeed();
    }

    /** A chest of radium irradiates whoever stands by it, lead stops it, a splash of water clears spilt activity. */
    @GameTest(template = "empty")
    public static void doseFollowsDistanceShieldingAndWashing(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos chest = helper.absolutePos(new BlockPos(1, 1, 4)), near = helper.absolutePos(new BlockPos(3, 1, 4)), far = helper.absolutePos(new BlockPos(6, 1, 4));
        level.setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
        ((ChestBlockEntity) level.getBlockEntity(chest)).setItem(0, new ItemStack(RadiationModule.RADIUM_TUBE.get(), 16));
        var settler = SettlerModule.SETTLER.get().create(level);
        settler.setPos(Vec3.atBottomCenterOf(near));
        level.addFreshEntity(settler);
        double close = Exposure.around(level, settler);
        settler.setPos(Vec3.atBottomCenterOf(far));
        double away = Exposure.around(level, settler);
        helper.assertTrue(close > 3 * away && away > 0, "Distance thins it: " + close + " near, " + away + " far");
        settler.setPos(Vec3.atBottomCenterOf(near));
        for (int second = 0; second < 30; second++) Exposure.second(level, settler);
        double dose = Exposure.of(settler).body();
        helper.assertTrue(Math.abs(dose - 30 * close * RadiationRules.HOURS_PER_SECOND) < 0.2 * dose, "Thirty seconds of it are reckoned up: " + dose);
        for (int y = 0; y < 3; y++) for (int z = 3; z <= 5; z++) helper.setBlock(new BlockPos(2, 1 + y, z), RadiationModule.LEAD_BRICKS.get());
        helper.assertTrue(Exposure.around(level, settler) < 0.01 * close, "A lead wall stops it");
        for (int y = 0; y < 3; y++) for (int z = 3; z <= 5; z++) helper.setBlock(new BlockPos(2, 1 + y, z), Blocks.AIR);
        level.setBlock(chest, Blocks.AIR.defaultBlockState(), 3);
        double film = Exposure.of(settler).external();
        RadiationField.beam(level, chest.above(), Direction.EAST, 100);
        double inBeam = RadiationField.at(level, Vec3.atCenterOf(near.above())), beside = RadiationField.at(level, Vec3.atCenterOf(chest.offset(0, 1, -2)));
        helper.assertTrue(inBeam > 20 && beside < 0.05 * inBeam, "An X-ray tube shines one way: " + inBeam + " in the beam, " + beside + " beside it");
        Exposure.second(level, settler);
        helper.assertTrue(Exposure.of(settler).external() > film + 5, "And the film badge of whoever stands in it shows it");
        settler.discard();

        BlockPos ground = helper.absolutePos(new BlockPos(6, 0, 1));
        level.setBlock(ground, Blocks.STONE.defaultBlockState(), 3);
        Contamination.add(level, ground, 10);
        double before = RadiationField.at(level, Vec3.upFromBottomCenterOf(ground, 2));
        com.trtr.bronze.JarItem.pourWater(level, ground, 1000);
        helper.assertTrue(before > 0 && Contamination.at(level, ground) < 3, "A jar of water washes most of it away: " + Contamination.at(level, ground));
        helper.succeed();
    }

    // ---- the pile

    /** One second with current on every line (or on none), and the steam plant behind it. */
    private static void second(ServerLevel level, PileConsoleBlockEntity console, List<ElectricBlockEntity> machines, boolean current, BlockPos boiler, BlockPos turbine) {
        var line = new ElectricSettlement.Result(current ? 60_000 : 0, 20_000, 0, 0, current ? 1 : 0);
        for (ElectricBlockEntity machine : machines) machine.settled(line, current ? 1 : 0, 0);
        console.settled(line, current ? 1 : 0, 0);
        ((BoilerBlockEntity) level.getBlockEntity(boiler)).stepSecond();
        MechanicalNetwork.settle(level, turbine);
    }

    /**
     * A graphite pile seven blocks a side: loaded through its mouths, started on a source, brought to power, its heat turning a
     * generator; the current fails and the rods fall; a worn slug is pushed out into the pond and, once cool, goes into a cask.
     */
    @GameTest(template = "yard")
    public static void graphitePileDrivesAGenerator(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos corner = helper.absolutePos(new BlockPos(4, 1, 6));
        List<ElectricBlockEntity> machines = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(corner, corner.offset(6, 6, 6))) {
            int x = pos.getX() - corner.getX(), y = pos.getY() - corner.getY(), z = pos.getZ() - corner.getZ();
            level.setBlock(pos, x % 2 == 1 && y % 2 == 1 ? ReactorModule.FUEL_CHANNEL.get().defaultBlockState().setValue(FuelChannelBlock.AXIS, Direction.Axis.Z)
                    : (x == 2 || x == 4) && z % 2 == 1 ? ReactorModule.ROD_CHANNEL.get().defaultBlockState() : ReactorModule.NUCLEAR_GRAPHITE.get().defaultBlockState(), 2);
        }
        for (int x : new int[] {2, 4}) for (int z : new int[] {1, 3, 5}) {
            level.setBlock(corner.offset(x, 7, z), ReactorModule.ROD_DRIVE.get().defaultBlockState(), 3);
            level.setBlock(corner.offset(x, 8, z), Blocks.REDSTONE_BLOCK.defaultBlockState(), 3);
            machines.add((ElectricBlockEntity) level.getBlockEntity(corner.offset(x, 7, z)));
        }
        // the pond behind the pile, a rack at the bottom under the middle row
        for (int y = -1; y <= 0; y++) level.setBlock(corner.offset(1, y, 7), y < 0 ? Blocks.STONE.defaultBlockState()
                : ReactorModule.FUEL_RACK.get().defaultBlockState().setValue(FuelRackBlock.WATERLOGGED, true), 3);
        FuelRackBlockEntity rack = (FuelRackBlockEntity) level.getBlockEntity(corner.offset(1, 0, 7));

        ItemStack slug = Fuel.INSPECTED.on(new ItemStack(ReactorModule.METAL_SLUG.get()));
        BlockPos mouth = corner.offset(1, 1, 0);
        for (int x = 1; x < 7; x += 2) for (int y = 1; y < 7; y += 2) for (int i = 0; i < 28; i++) {
            FuelChannelBlock.push(level, corner.offset(x, y, 0), Direction.SOUTH, slug.copy());
        }
        BlockPos at = corner.offset(-2, 0, 3), fan = corner.offset(7, 0, 3), boiler = fan.east(), turbine = boiler.east(), generator = turbine.east();
        level.setBlock(at, ReactorModule.CONSOLE.get().defaultBlockState(), 3);
        level.setBlock(fan, ReactorModule.CIRCULATOR.get().defaultBlockState(), 3);
        level.setBlock(boiler, IronworksModule.STEEL_BOILER.get().defaultBlockState(), 3);
        for (Direction facing : Direction.Plane.HORIZONTAL) { // whichever way round its shaft meets the generator
            level.setBlock(turbine, IronworksModule.STEAM_TURBINE.get().defaultBlockState().setValue(MachineBlock.FACING, facing), 3);
            level.setBlock(generator, ElectricModule.ALTERNATOR.get().defaultBlockState().setValue(MachineBlock.FACING, facing), 3);
            ((MechanicalBlockEntity) level.getBlockEntity(turbine)).ensureJoined();
            ((MechanicalBlockEntity) level.getBlockEntity(generator)).ensureJoined();
            if (((MechanicalBlockEntity) level.getBlockEntity(turbine)).networkComponent().nodes().size() > 1) break;
        }
        machines.add((ElectricBlockEntity) level.getBlockEntity(fan));
        var steam = ((BoilerBlockEntity) level.getBlockEntity(boiler)).boiler();
        steam.addWater(4000, true);
        steam.setSafetyValve(true);
        PileConsoleBlockEntity console = (PileConsoleBlockEntity) level.getBlockEntity(at);
        console.setSource(true);
        console.survey();
        helper.assertTrue(console.lattice().slugs() == 252 && console.lattice().cold() > 1.02, "The pile is recognised: " + console.lattice() + " k " + console.lattice().cold());

        for (int step = 0; step < 5; step++) console.change(1);
        SteamEngineBlockEntity engine = (SteamEngineBlockEntity) level.getBlockEntity(turbine);
        int running = 0;
        for (int second = 0; second < 2400 && running < 60; second++) {
            second(level, console, machines, true, boiler, turbine);
            if (engine.output() > 0) running++;
            steam.addWater(100, true);
            helper.assertTrue(!console.tripped(), "A start on the source must not trip it (second " + second + "): " + console.reading().getString());
        }
        helper.assertTrue(running >= 60 && engine.drivesGenerator(), "Its steam turns the generator: " + console.reading().getString() + ", steam " + steam.gaugeAtm() + " atm, turbine " + engine.stopped());
        helper.assertTrue(Civilization.level(level) >= Milestone.NUCLEAR.level(), "And that is the nuclear age");
        double power = console.core().watts;
        // The console's screen: what it says will come does come, a setting tried is not yet a setting made, and the red button works.
        net.minecraft.server.level.ServerPlayer player = TestPlayers.survivor(helper, "pile-console");
        player.setPos(Vec3.atBottomCenterOf(at.north(2)));
        helper.assertTrue(com.trtr.scene.PileMenu.open(player, console) && player.containerMenu instanceof com.trtr.scene.PileMenu, "An empty hand opens the console");
        com.trtr.scene.PileMenu menu = (com.trtr.scene.PileMenu) player.containerMenu;
        for (int second = 0; second < 120 && !engine.stopped().equals("tripped"); second++) second(level, console, machines, true, boiler, turbine); // nothing hangs on the generator, and the turbine runs away
        for (int second = 0; second < 3; second++) second(level, console, machines, true, boiler, turbine);
        var registries = level.registryAccess();
        var state = com.trtr.scene.PileState.read(menu.pile().write(registries), registries);
        var foretold = com.trtr.process.PileTrial.after(state.pile(), state.ambientK(), 60);
        for (int second = 0; second < 60; second++) {
            second(level, console, machines, true, boiler, turbine);
            steam.addWater(100, true);
        }
        helper.assertTrue(Math.abs(foretold.core().fuelK - console.core().fuelK) < 15 && Math.abs(foretold.core().watts / console.core().watts - 1) < 0.1,
                "As it was said: " + foretold.core().fuelK + " K " + foretold.core().watts + " W, and it is " + console.core().fuelK + " K " + console.core().watts + " W");
        helper.assertTrue(state.plan(0, true).at(20).watts() < 0.1 * state.plan(state.setting(), true).at(20).watts() && console.setting() == state.setting(), "Turned down, it would die away; only trying it changes nothing");
        menu.act(player, new com.trtr.scene.ScenePayloads.Act(menu.containerId, com.trtr.scene.PileMenu.SCRAM, 0, false, 0, new byte[0]));
        helper.assertTrue(console.trippedByHand(), "The red button");
        int set = console.setting();
        menu.act(player, new com.trtr.scene.ScenePayloads.Act(menu.containerId, com.trtr.scene.PileMenu.SCRAM, 0, false, 0, new byte[0]));
        menu.act(player, new com.trtr.scene.ScenePayloads.Act(menu.containerId, com.trtr.scene.PileMenu.SETTING, 0, false, set, new byte[0]));
        helper.assertTrue(!console.tripped() && console.setting() == set, "Reset, and set again");
        player.closeContainer();
        player.discard();

        for (int second = 0; second < 40; second++) second(level, console, machines, false, boiler, turbine);
        double left = console.core().watts;
        helper.assertTrue(left < 0.03 * power && console.core().decayWatts() > 1000, "The current fails, the rods fall, the fuel stays warm: " + power + " -> " + left);

        FuelChannelBlock.push(level, mouth, Direction.SOUTH, slug.copy());
        helper.assertTrue(rack.slugs().size() == 1 && Fuel.of(rack.slugs().getFirst()).burned() > 0 && rack.strength() > 0, "A new slug in front pushes the oldest out into the pond");
        helper.setBlock(new BlockPos(4, 1, 15), ReactorModule.FUEL_CASK.get());
        FuelRackBlockEntity cask = helper.getBlockEntity(new BlockPos(4, 1, 15));
        helper.assertTrue(rack.moveToCasks() == 0, "It is too hot for the cask yet");
        Fuel hot = Fuel.of(rack.slugs().getFirst());
        rack.slugs().set(0, new Fuel(hot.inspected(), hot.burned(), hot.since() - (long) (120 * RadiationRules.TICKS_PER_DAY), false).on(rack.slugs().getFirst().copy()));
        helper.assertTrue(rack.moveToCasks() == 1 && cask.slugs().size() == 1 && cask.strength() < 0.01, "A hundred days later it goes in, and next to nothing comes out");

        // the two trades: the operator turns the pile down and pushes fresh fuel into a worn row, the health physicist washes the floor
        SettlerEntity worker = SettlerModule.SETTLER.get().create(level);
        worker.setPos(Vec3.atBottomCenterOf(at.north()));
        worker.carry(slug.copyWithCount(4));
        for (FuelChannelBlockEntity.Slug worn : ((FuelChannelBlockEntity) level.getBlockEntity(mouth.south(3))).slugs()) worn.wearOut();
        if (console.tripped()) console.scram();
        console.change(2);
        ReactorModule.OPERATOR.plan(worker, level, at).action().run();
        helper.assertTrue(console.target() == 0, "He shuts it down first");
        for (int second = 0; second < 200; second++) second(level, console, machines, false, boiler, turbine);
        var push = ReactorModule.OPERATOR.plan(worker, level, at);
        helper.assertTrue(push != null && push.target().equals(mouth.north()), "Then he goes to the mouth of the worn row: " + push);
        push.action().run();
        helper.assertTrue(rack.slugs().size() == 1 && worker.carried(Fuel::isFresh) == 3, "One in, one out");
        BlockPos monitor = helper.absolutePos(new BlockPos(2, 1, 2)), spill = helper.absolutePos(new BlockPos(3, 0, 2));
        level.setBlock(monitor, RadiationModule.MONITOR.get().defaultBlockState(), 3);
        Contamination.add(level, spill, 4);
        ReactorModule.HEALTH_PHYSICIST.plan(worker, level, monitor).action().run();
        helper.assertTrue(Contamination.at(level, spill) < 1.5, "He washes the spill away: " + Contamination.at(level, spill));
        worker.discard();
        for (BlockPos pos : BlockPos.betweenClosed(corner.offset(-2, 0, 0), corner.offset(10, 8, 9))) if (level.getBlockEntity(pos) instanceof FuelChannelBlockEntity channel) channel.slugs().clear();
        for (BlockPos pos : BlockPos.betweenClosed(corner.offset(-2, 0, 0), corner.offset(10, 8, 9))) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        helper.succeed();
    }
}
