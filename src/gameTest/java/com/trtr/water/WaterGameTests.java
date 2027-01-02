package com.trtr.water;

import java.util.ArrayList;
import java.util.List;

import com.trtr.TRTR;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.fluid.Atmosphere;
import com.trtr.measure.Measures;
import com.trtr.measure.Quantity;
import com.trtr.network.PowerSettlement;
import com.trtr.power.ChainPumpBlockEntity;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.PowerModule;
import com.trtr.power.SourceBlockEntity;
import com.trtr.power.WheelBlock;
import com.trtr.process.Drainage;
import com.trtr.process.WaterScale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** One ledger for the water of the world (docs/058): pumped, fallen, scooped and fouled, it all adds up. */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class WaterGameTests {
    private static void fill(GameTestHelper helper, BlockPos from, BlockPos to, Block block) {
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) helper.setBlock(pos, block);
    }

    private static int sources(GameTestHelper helper, BlockPos from, BlockPos to) {
        int count = 0;
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            if (helper.getLevel().getFluidState(helper.absolutePos(pos)).isSource()) count++;
        }
        return count;
    }

    private static double read(ServerLevel level, BlockPos pos, Quantity quantity) {
        return Measures.truth(level, pos, quantity, null);
    }

    @SuppressWarnings("unchecked")
    private static <T> T place(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.setBlock(pos, state);
        if (helper.getBlockEntity(pos) instanceof MechanicalBlockEntity node) helper.assertTrue(node.ensureJoined(), "Joined at " + pos);
        return (T) helper.getBlockEntity(pos);
    }

    /**
     * A pit of eighteen blocks under a chain pump, and a walled tank beside it. The pump goes on and on: bucket after bucket
     * comes up, the pit runs dry, and every block of it is in the tank. Then the pump has nothing left to do.
     */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void aPumpEmptiesThePitIntoTheTank(GameTestHelper helper) {
        fill(helper, new BlockPos(0, 0, 0), new BlockPos(8, 3, 4), Blocks.STONE);
        BlockPos pitFrom = new BlockPos(1, 1, 1), pitTo = new BlockPos(3, 2, 3);
        fill(helper, pitFrom, pitTo, Blocks.WATER);
        helper.setBlock(new BlockPos(2, 3, 2), Blocks.AIR); // the shaft
        BlockPos tankFrom = new BlockPos(3, 4, 1), tankTo = new BlockPos(6, 5, 3);
        fill(helper, new BlockPos(1, 4, 0), new BlockPos(7, 5, 4), Blocks.STONE);
        fill(helper, tankFrom.east(), tankTo, Blocks.AIR);
        helper.setBlock(new BlockPos(3, 5, 2), Blocks.AIR); // the spout, over its own sill
        BlockPos pumpPos = new BlockPos(2, 5, 2);
        helper.setBlock(new BlockPos(2, 4, 2), Blocks.AIR);
        ChainPumpBlockEntity pump = place(helper, pumpPos, PowerModule.CHAIN_PUMP.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.EAST));
        helper.assertTrue(pump.head() == 3 && pump.demandWatts() > 50 && pump.demandWatts() < 100, "Three blocks down to the water, a man can wind that: " + pump.demandWatts());
        int before = sources(helper, pitFrom, pitTo);
        helper.assertTrue(before == 18, "The pit is full");
        ServerLevel level = helper.getLevel();
        double lifted = 0;
        int seconds = 0;
        while (pump.intake() != null && seconds++ < 400) {
            // Somebody at the crank, at full speed: what the shaft does is tested elsewhere.
            lifted += ChainPumpBlockEntity.lift(level, helper.absolutePos(pumpPos), pump.intake(), helper.absolutePos(pumpPos.east()), 100);
            if (seconds == 30) helper.assertTrue(sources(helper, pitFrom, pitTo) == 15 && sources(helper, tankFrom, tankTo) == 3, "Three buckets in half a minute, and no stop: "
                    + sources(helper, pitFrom, pitTo) + " left, " + sources(helper, tankFrom, tankTo) + " up, " + lifted + " mB");
            if (sources(helper, pitFrom, pitTo) == 0) break;
        }
        helper.assertTrue(seconds == 180 && Math.abs(lifted - 18_000) < 1, "Eighteen blocks take three minutes: " + seconds + " s, " + lifted + " mB");
        helper.assertTrue(sources(helper, pitFrom, pitTo) == 0 && sources(helper, tankFrom, tankTo) == 18, "Every block of the pit stands in the tank: "
                + sources(helper, tankFrom, tankTo));
        helper.runAfterDelay(40, () -> {
            // Vanilla would have bred new sources in the corners by now.
            helper.assertTrue(sources(helper, pitFrom, pitTo) == 0 && sources(helper, tankFrom, tankTo) == 18, "and it stays that way");
            Waters.recheck(level);
            helper.assertTrue(pump.demandWatts() == 0, "A dry pit asks for no power");
            fill(helper, tankFrom, tankTo, Blocks.AIR);
            helper.succeed();
        });
    }

    /**
     * A wheel under a trough of eight, a chain pump on its own shaft lifting the tail water back up. It runs down: the trough
     * empties into the race below, the pump cannot keep up, and no water is made or lost on the way.
     */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aWheelCannotPumpItsOwnWaterBack(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos foot = new BlockPos(1, 2, 1);
        // The race below: a walled pit that catches the tail water. The trough above, walled too.
        fill(helper, new BlockPos(0, 0, 0), new BlockPos(5, 1, 2), Blocks.STONE);
        fill(helper, new BlockPos(1, 1, 1), new BlockPos(4, 1, 1), Blocks.AIR);
        fill(helper, new BlockPos(0, 6, 0), new BlockPos(5, 6, 2), Blocks.STONE);
        fill(helper, new BlockPos(2, 5, 1), new BlockPos(4, 5, 1), Blocks.STONE);
        for (int i = 0; i < 4; i++) place(helper, foot.above(i), PowerModule.OVERSHOT_WHEEL.get().defaultBlockState().setValue(WheelBlock.AXIS, Direction.Axis.Z));
        BlockPos troughFrom = new BlockPos(1, 6, 1), troughTo = new BlockPos(4, 6, 1);
        fill(helper, troughFrom, troughTo, Blocks.WATER);
        Waters.recheck(level);
        SourceBlockEntity wheel = (SourceBlockEntity) helper.getBlockEntity(foot);
        helper.assertTrue(Math.abs(wheel.supplyWatts() - 400) < 1, "Full while the water lasts: " + wheel.supplyWatts());
        helper.assertTrue(sources(helper, troughFrom, troughTo) == 4, "Looking at the water does not use it");
        double joules = 0;
        int seconds = 0;
        for (; seconds < 60; seconds++) {
            double supply = wheel.supplyWatts();
            if (supply <= 0) break;
            // Everything it can give is taken: the fastest way to spend a trough.
            for (int i = 0; i < 4; i++) ((SourceBlockEntity) helper.getBlockEntity(foot.above(i))).supplyWatts();
            for (int i = 0; i < 4; i++) ((SourceBlockEntity) helper.getBlockEntity(foot.above(i))).settled(PowerSettlement.Result.turning(1, supply));
            joules += 4 * supply;
        }
        double potential = WaterScale.watts(4000, 4);
        helper.assertTrue(seconds <= 3, "Four blocks of still water last a second or two: " + seconds);
        helper.assertTrue(joules <= potential && joules > 0.8 * potential, "It gives what the water was worth, less the wheel's own loss: " + joules + " of " + potential);
        helper.assertTrue(sources(helper, troughFrom, troughTo) == 0 && sources(helper, new BlockPos(1, 1, 1), new BlockPos(4, 1, 1)) == 4,
                "All of it lies in the race below now");
        helper.assertTrue(joules < 4000 / 100.0 * com.trtr.process.MechanicalPower.pump(5), "Lifting it back costs more than it gave");
        fill(helper, new BlockPos(1, 1, 1), new BlockPos(4, 1, 1), Blocks.STONE);
        helper.succeed();
    }

    /**
     * A small river with its upper reaches far away in chunks nobody has loaded. What is tipped in and taken out up there
     * is felt here; the pail comes up with the same water the river carries; and it is all still so after a save.
     */
    @GameTest(template = "empty", batch = "water_river")
    public static void aRiverRemembersWhatHappensUpstream(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos from = new BlockPos(1, 1, 1), to = new BlockPos(6, 2, 2);
        fill(helper, new BlockPos(0, 0, 0), new BlockPos(7, 2, 3), Blocks.STONE);
        fill(helper, from, to, Blocks.WATER);
        BoundingBox box = BoundingBox.fromCorners(helper.absolutePos(from), helper.absolutePos(to));
        ChunkPos here = new ChunkPos(helper.absolutePos(from));
        List<ChunkPos> cells = new ArrayList<>();
        for (int i = 6; i >= 0; i--) cells.add(new ChunkPos(here.x + 400 + i, here.z + 400));
        cells.add(here);
        double flow = WaterScale.mbPerSecond(0.1); // a brook: a hundred litres a second
        Waters.layRiver(level, box, here, cells, flow, 0.5);
        BlockPos water = helper.absolutePos(from.above());
        BlockPos far = cells.getFirst().getWorldPosition();
        helper.assertTrue(level.getChunkSource().getChunkNow(cells.getFirst().x, cells.getFirst().z) == null, "The headwaters are not loaded");
        WaterData data = WaterData.get(level);
        long now = level.getGameTime();

        helper.assertTrue(Waters.running(level, water) && Math.abs(Waters.flow(level, water) - flow) < 1, "It runs with its natural flow");
        helper.assertTrue(Waters.fresh(level, water), "and clean");
        data.ledger.use(1, cells.getFirst().toLong(), 0.75 * flow, now);
        helper.assertTrue(Math.abs(Waters.flow(level, water) - 0.25 * flow) < 1, "Three quarters led away upstream are missing here");
        double first = Waters.reserve(level, water, flow, water), second = Waters.reserve(level, water, flow, water.east());
        helper.assertTrue(Math.abs(first - 0.25 * flow) < 1 && second < 1, "One user takes the rest, the next gets nothing: " + first + ", " + second);
        data.ledger.use(water.asLong(), here.toLong(), 0, now);
        // A field settles its water once a day: it may have the whole day's stream, and the day after runs that much lower.
        double day = Waters.drawOver(level, water, 20 * flow, 1200, water.above()).waterMb();
        helper.assertTrue(Math.abs(day - 20 * flow) < 1 && Math.abs(Waters.flow(level, water) - (0.25 - 20 / 1200.0) * flow) < 1, "A day's irrigation: " + day);
        data.ledger.use(water.above().asLong() ^ 1L << 62, here.toLong(), 0, now);

        data.ledger.put(cells.getFirst().toLong(), Solution.of(0, Mixture.of(Heat.AMBIENT_K, FluidSubstances.SULFURIC_ACID, 50), Heat.AMBIENT_K),
                0, 5e6, false, now);
        double warm = read(level, water, Quantity.TEMPERATURE), sour = read(level, water, Quantity.ACIDITY);
        helper.assertTrue(Math.abs(read(level, water, Quantity.FLOW) - WaterScale.litresPerSecond(0.25 * flow)) < 0.01, "A gauge in the stream reads the litres left: " + read(level, water, Quantity.FLOW));
        Solution pail = Waters.scoop(level, water, 1000);
        helper.assertTrue(Math.abs(pail.pH() - sour) < 0.01 && Math.abs(pail.temperatureK() - warm) < 0.01, "River and pail read alike: " + sour + ", " + warm);
        double acid = pail.solutes().amountOf(FluidSubstances.SULFURIC_ACID);
        double expected = 50 / 60.0 / (0.25 * flow) * 1000;
        helper.assertTrue(Math.abs(acid - expected) < 0.05 * expected, "The pail holds the river's acid: " + acid + ", expected " + expected);
        helper.assertTrue(pail.temperatureK() > Atmosphere.waterK(level, water) + 2, "and its warmth: " + pail.temperatureK());
        helper.assertTrue(!Waters.fresh(level, water) && com.trtr.environment.Pollution.fishFactor(level, water) < 1, "Nobody drinks that, and fish die");

        CompoundTag saved = data.save(new CompoundTag(), level.registryAccess());
        WaterData read = WaterData.load(level, saved);
        read.rivers.lay(box, here.toLong(), cells.stream().map(ChunkPos::toLong).toList(), flow, 0.5);
        Waters.grow(read);
        helper.assertTrue(Math.abs(read.ledger.flow(here.toLong(), 7, now) - data.ledger.flow(here.toLong(), 7, now)) < 1e-6
                && Math.abs(read.ledger.read(here.toLong(), now).dissolved().totalMoles() - data.ledger.read(here.toLong(), now).dissolved().totalMoles()) < 1e-6,
                "Read back, the river knows the same");
        helper.assertTrue(read.ledger.read(here.toLong(), now + 24_000).dissolved().totalMoles() < 1e-6, "A day later it has all gone by");

        data.ledger.use(1, cells.getFirst().toLong(), 0, now);
        for (ChunkPos cell : cells) Waters.clear(level, cell);
        Waters.unlayRiver(level, box);
        fill(helper, from, to, Blocks.STONE);
        helper.succeed();
    }

    /**
     * The neck of a river bend: both ends lie at the same height to the eye, but the river falls five blocks on its way round.
     * A turbine across the neck gives flow times fall, a second one only what the first leaves, and the bend between runs low.
     * And a small spring fills its trough again while nobody is there.
     */
    @GameTest(template = "empty", batch = "water_bend")
    public static void aTurbineAcrossARiverBend(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        fill(helper, new BlockPos(0, 0, 0), new BlockPos(6, 3, 6), Blocks.STONE);
        ChunkPos origin = new ChunkPos(helper.absolutePos(BlockPos.ZERO));
        List<ChunkPos> bend = new ArrayList<>();
        for (int i = 0; i <= 8; i++) bend.add(new ChunkPos(origin.x - 300 + i, origin.z - 300));
        double flow = WaterScale.mbPerSecond(1);
        BlockPos[] turbines = {new BlockPos(2, 1, 2), new BlockPos(2, 1, 4)};
        BlockPos intakeFrom = new BlockPos(2, 2, 1), intakeTo = new BlockPos(2, 3, 5), tailFrom = new BlockPos(3, 1, 1), tailTo = new BlockPos(4, 3, 5);
        fill(helper, intakeFrom, intakeTo, Blocks.WATER);
        fill(helper, tailFrom, tailTo, Blocks.WATER);
        BoundingBox above = BoundingBox.fromCorners(helper.absolutePos(intakeFrom), helper.absolutePos(intakeTo));
        BoundingBox below = BoundingBox.fromCorners(helper.absolutePos(tailFrom), helper.absolutePos(tailTo));
        Waters.layRiver(level, above, bend.get(1), bend, flow, 1);
        Waters.layRiver(level, below, bend.get(6), bend, flow, 1);
        double[] watts = new double[2];
        com.trtr.electric.TurbineBlockEntity[] sets = new com.trtr.electric.TurbineBlockEntity[2];
        for (int i = 0; i < 2; i++) {
            sets[i] = place(helper, turbines[i], com.trtr.electric.ElectricModule.WATER_TURBINE.get().defaultBlockState());
            watts[i] = sets[i].supplyWatts();
        }
        helper.assertTrue(Math.abs(sets[0].head() - 5) < 1e-3, "Five cells of river, a block each: " + sets[0].head());
        helper.assertTrue(Math.abs(watts[0] - WaterScale.turbineWatts(WaterScale.turbineIntakeMb(5), 5)) < 1 && watts[0] > 30_000, "Flow times fall: " + watts[0]);
        helper.assertTrue(Math.abs(sets[0].flow() + sets[1].flow() - flow) < 1 && watts[1] < 0.5 * watts[0], "The second gets what is left: " + watts[1]);
        for (int i = 0; i < 2; i++) sets[i].settled(PowerSettlement.Result.turning(1, watts[i]));
        helper.assertTrue(Math.abs(read(level, helper.absolutePos(turbines[0]), Quantity.FLOW) - WaterScale.litresPerSecond(WaterScale.turbineIntakeMb(5))) < 0.2
                && Math.abs(read(level, helper.absolutePos(turbines[0]), Quantity.PRESSURE) - 49) < 1, "Its own dials say so: litres a second, kilopascals");
        WaterData data = WaterData.get(level);
        long now = level.getGameTime();
        helper.assertTrue(data.ledger.flow(bend.get(0).toLong(), 0, now) > 0.99 * flow && data.ledger.flow(bend.get(3).toLong(), 0, now) < 0.01 * flow
                && data.ledger.flow(bend.get(8).toLong(), 0, now) > 0.99 * flow, "Round the bend the river is dry, below it whole again");
        Waters.unlayRiver(level, above);
        Waters.unlayRiver(level, below);
        fill(helper, intakeFrom, tailTo, Blocks.AIR);

        BlockPos trough = new BlockPos(1, 4, 1);
        fill(helper, new BlockPos(0, 3, 0), new BlockPos(4, 4, 2), Blocks.STONE);
        fill(helper, trough, trough.east(2), Blocks.WATER);
        Waters.openSpring(level, helper.absolutePos(trough), 50);
        BlockPos spring = helper.absolutePos(trough);
        helper.assertTrue(Math.abs(Waters.draw(level, spring, 10_000).waterMb() - 3500) < 1e-6 && sources(helper, trough, trough.east(2)) == 0,
                "Three blocks and what ten seconds of the spring had brought");
        for (WaterData.Pond pond : data.ponds.values()) {
            if (pond.anchor.closerThan(spring, 4)) pond.at -= 20 * 41; // away for forty seconds
        }
        Waters.recheck(level);
        Standing.refill(level, data);
        helper.assertTrue(sources(helper, trough, trough.east(2)) == 2, "Two blocks have come back meanwhile: " + sources(helper, trough, trough.east(2)));
        Waters.openSpring(level, spring, 0);
        fill(helper, trough, trough.east(2), Blocks.AIR);
        helper.succeed();
    }

    /**
     * A wall across a small river with a weir in its top. Behind it the water climbs block by block while the bed below runs low;
     * then it spills and the river is whole again, three blocks of head for whoever wants it and a pool to draw on. A hole in the
     * wall lets it down to the hole, the board drawn lets it all go, and without the weir nothing of it is left.
     */
    @GameTest(template = "plant", batch = "water_dam")
    public static void aWeirRaisesTheRiverBehindIt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        fill(helper, new BlockPos(0, 0, 0), new BlockPos(15, 4, 8), Blocks.STONE);
        fill(helper, new BlockPos(1, 1, 3), new BlockPos(14, 4, 5), Blocks.AIR);
        fill(helper, new BlockPos(10, 1, 3), new BlockPos(10, 4, 5), Blocks.STONE_BRICKS);
        BlockPos upFrom = new BlockPos(1, 1, 3), upTo = new BlockPos(9, 1, 5), downFrom = new BlockPos(11, 1, 3), downTo = new BlockPos(14, 1, 5);
        fill(helper, upFrom, upTo, Blocks.WATER);
        fill(helper, downFrom, downTo, Blocks.WATER);
        ChunkPos origin = new ChunkPos(helper.absolutePos(BlockPos.ZERO));
        List<ChunkPos> cells = new ArrayList<>();
        for (int i = 0; i < 4; i++) cells.add(new ChunkPos(origin.x - 900 + i, origin.z - 900));
        double flow = WaterScale.mbPerSecond(0.1);
        BoundingBox up = BoundingBox.fromCorners(helper.absolutePos(upFrom), helper.absolutePos(upTo));
        BoundingBox down = BoundingBox.fromCorners(helper.absolutePos(downFrom), helper.absolutePos(downTo));
        Waters.layRiver(level, up, cells.get(1), cells, flow, 0);
        Waters.layRiver(level, down, cells.get(2), cells, flow, 0);
        BlockPos gate = new BlockPos(10, 4, 4), behind = helper.absolutePos(new BlockPos(8, 1, 4)), below = helper.absolutePos(new BlockPos(12, 1, 4));
        BlockPos poolFrom = new BlockPos(1, 2, 3), poolTo = new BlockPos(9, 4, 5);
        helper.setBlock(gate, WaterModule.WEIR.get().defaultBlockState().setValue(WeirBlock.FACING, Direction.EAST));
        WaterData data = WaterData.get(level);
        Dams.Dam dam = data.dams.at(helper.absolutePos(gate));
        for (int second = 0; second < 5; second++) data.dams.step(level, data, dam, 1);
        helper.assertTrue(dam.trouble == Dams.Trouble.NONE && dam.room.size() == 81, "Three layers of twenty-seven: " + dam.trouble + ", " + (dam.room == null ? -1 : dam.room.size()));
        helper.assertTrue(sources(helper, poolFrom, poolTo) == (int) (5 * flow / 1000) && Waters.flow(level, below) < 1,
                "Five seconds of river stand behind it, none of it below: " + sources(helper, poolFrom, poolTo) + ", " + Waters.flow(level, below));
        for (int second = 0; second < 10; second++) data.dams.step(level, data, dam, 1);
        helper.assertTrue(sources(helper, poolFrom, poolTo) == 81 && helper.getBlockState(gate).getValue(WeirBlock.WATERLOGGED)
                && Math.abs(Waters.flow(level, below) - flow) < 1, "Full, it runs over and the river goes on");
        helper.assertTrue(Math.abs(Waters.surface(level, behind) - Waters.surface(level, below) - 3) < 1e-6, "Three blocks of fall");
        helper.assertTrue(Waters.speed(level, behind) == 0 && Waters.living(level, behind.above(2)), "Still water, but the river's");
        double drawn = Waters.draw(level, behind.above(2), 4 * flow, behind).waterMb();
        helper.assertTrue(Math.abs(drawn - 4 * flow) < 1 && Math.abs(dam.volume - (81_000 - 4 * flow)) < 1, "For once it gives four times what the river brings: " + drawn);

        WaterData read = WaterData.load(level, data.save(new CompoundTag(), level.registryAccess()));
        Dams.Dam again = read.dams.at(helper.absolutePos(gate));
        helper.assertTrue(again.volume == dam.volume && again.held.size() == dam.held.size() && read.dams.holding(behind.above()) != null, "A save knows it");

        helper.setBlock(new BlockPos(10, 3, 3), Blocks.AIR);
        data.dams.disturbed(helper.absolutePos(new BlockPos(10, 3, 3)));
        for (int second = 0; second < 10; second++) data.dams.step(level, data, dam, 1);
        helper.assertTrue(dam.trouble == Dams.Trouble.LEAKS && sources(helper, poolFrom, poolTo) == 27 && Waters.flow(level, below) > 0.99 * flow,
                "A hole two blocks up: down to it, and no further: " + dam.trouble + ", " + sources(helper, poolFrom, poolTo));
        helper.assertTrue(dam.feasible == 3 && dam.gaps.equals(List.of(helper.absolutePos(new BlockPos(10, 3, 3)))) && dam.missing(1) == 0 && dam.missing(2) == 1,
                "It knows what to mend, and that one block would do without: " + dam.feasible + ", " + dam.gaps);
        helper.setBlock(new BlockPos(10, 3, 3), Blocks.STONE_BRICKS);
        data.dams.disturbed(helper.absolutePos(new BlockPos(10, 3, 3)));
        for (int second = 0; second < 12; second++) data.dams.step(level, data, dam, 1);
        helper.assertTrue(dam.full(), "Mended, it fills again");

        // A second notch, a block lower: the pool stands no higher than that, and it is still one pool.
        BlockPos notch = new BlockPos(10, 3, 5);
        helper.setBlock(notch, WaterModule.WEIR.get().defaultBlockState().setValue(WeirBlock.FACING, Direction.EAST));
        data.dams.disturbed(helper.absolutePos(notch));
        Dams.Dam twin = data.dams.at(helper.absolutePos(notch));
        for (int i = 0; i < 4; i++) for (Dams.Dam each : List.of(dam, twin)) data.dams.step(level, data, each, 1);
        helper.assertTrue(twin.main == dam && sources(helper, poolFrom, poolTo) == 54 && Waters.flow(level, below) > 0.99 * flow,
                "Two weirs, one pool, as high as the lower of them: " + sources(helper, poolFrom, poolTo));
        helper.setBlock(notch, Blocks.STONE_BRICKS);
        data.dams.disturbed(helper.absolutePos(notch));
        for (int i = 0; i < 8; i++) for (Dams.Dam each : List.of(dam, twin)) data.dams.step(level, data, each, 1);
        helper.assertTrue(dam.full() && !data.dams.dams.contains(twin), "Walled up again, it rises to the first");

        helper.setBlock(gate, helper.getBlockState(gate).setValue(WeirBlock.OPEN, true));
        data.dams.step(level, data, dam, 1);
        helper.assertTrue(Waters.flow(level, below) > 3 * flow, "The board drawn, a flood below: " + Waters.flow(level, below));
        for (int second = 0; second < 10; second++) data.dams.step(level, data, dam, 1);
        helper.assertTrue(dam.high() < 1 && Waters.flow(level, below) < 1.3 * flow, "and it has run down: " + dam.high());
        helper.setBlock(gate, Blocks.AIR);
        for (int second = 0; second < 3; second++) data.dams.step(level, data, dam, 1);
        helper.assertTrue(!data.dams.dams.contains(dam) && sources(helper, poolFrom, poolTo) == 0 && sources(helper, upFrom, upTo) == 27, "No weir, no pool; the river bed is as it was: "
                + sources(helper, poolFrom, poolTo) + ", " + sources(helper, upFrom, upTo));
        Waters.unlayRiver(level, up);
        Waters.unlayRiver(level, down);
        helper.succeed();
    }

    /**
     * A river in flood, piped through a liming basin, a sand filter and a softener to a tank. What the river brings down no boiler
     * will take; what reaches the tank is clear, soft and fresh, and every gram of mud lies in the basin and the filter. A choked filter
     * stops the line till it is washed, spent zeolite wants salt, and a slimy bed of stones eats phenol till it is poisoned.
     */
    @GameTest(template = "plant", batch = "water_works", timeoutTicks = 400)
    public static void floodWaterIsMadeFitForTheBoiler(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos from = new BlockPos(1, 5, 1), to = new BlockPos(3, 5, 1);
        fill(helper, new BlockPos(0, 4, 0), new BlockPos(4, 5, 2), Blocks.STONE_BRICKS);
        fill(helper, from, to, Blocks.WATER);
        BoundingBox box = BoundingBox.fromCorners(helper.absolutePos(from), helper.absolutePos(to));
        ChunkPos here = new ChunkPos(helper.absolutePos(from));
        Waters.layRiver(level, box, here, List.of(new ChunkPos(here.x + 300, here.z + 300), here), WaterScale.mbPerSecond(1), 0.5);
        WaterData data = WaterData.get(level);
        double usual = data.wetness;
        data.wetness = 1;
        BlockPos mouthPos = new BlockPos(2, 5, 1);
        helper.setBlock(mouthPos, com.trtr.fluid.FluidModule.PIPE_MOUTH.get().defaultBlockState().setValue(com.trtr.fluid.PipeMouthBlock.WATERLOGGED, true));
        Block pipe = com.trtr.fluid.FluidModule.CAST_IRON_PIPE.get();
        for (BlockPos pos : List.of(new BlockPos(2, 4, 1), new BlockPos(2, 3, 1), new BlockPos(2, 2, 1), new BlockPos(3, 2, 1), new BlockPos(6, 2, 1), new BlockPos(8, 2, 1))) helper.setBlock(pos, pipe);
        com.trtr.environment.PondBlockEntity basin = place(helper, new BlockPos(4, 2, 1), com.trtr.environment.EnvironmentModule.NEUTRALIZATION_POND.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        TreatmentBlockEntity sand = place(helper, new BlockPos(5, 2, 1), WaterModule.SAND_FILTER.get().defaultBlockState().setValue(TreatmentBlock.FACING, Direction.EAST));
        TreatmentBlockEntity zeolite = place(helper, new BlockPos(7, 2, 1), WaterModule.WATER_SOFTENER.get().defaultBlockState().setValue(TreatmentBlock.FACING, Direction.EAST));
        com.trtr.fluid.VesselBlockEntity tank = place(helper, new BlockPos(9, 2, 1), com.trtr.fluid.FluidModule.block(com.trtr.fluid.VesselKind.IRON_TANK).defaultBlockState());
        basin.addLime();
        BlockPos mouth = helper.absolutePos(mouthPos);
        Solution raw = Waters.sample(level, mouth);
        helper.assertTrue(com.trtr.process.WaterQuality.turbidity(raw) > 0.5 && !com.trtr.ironworks.BoilerBlockEntity.feedWater(raw) && read(level, mouth, Quantity.TURBIDITY) > 500,
                "The river is brown and no boiler takes it: " + raw);
        helper.assertTrue(Waters.scoop(level, mouth, 1000).solutes().isEmpty(), "In a pail it is a pail of water");
        com.trtr.fluid.LiquidPort intake = helper.getBlockEntity(mouthPos);
        double moved = 0;
        for (int second = 0; second < 5; second++) moved += com.trtr.fluid.FluidTransport.push(intake);
        Solution clean = tank.solution();
        helper.assertTrue(moved > 500 && Math.abs(moved - tank.volumeMb()) < 0.01 * moved, "It gets there: " + moved + ", " + tank.volumeMb());
        helper.assertTrue(com.trtr.process.WaterQuality.turbidity(clean) < 0.01 && com.trtr.process.WaterQuality.hardness(clean) < 1e-5 && com.trtr.process.WaterQuality.fresh(clean)
                && com.trtr.ironworks.BoilerBlockEntity.feedWater(clean), "Clear, soft and fresh: " + clean);
        double mud = com.trtr.process.WaterQuality.turbidity(raw) * moved / 1000;
        com.trtr.chem.Substance clay = com.trtr.chem.TRTRSubstances.KAOLINITE;
        double found = clay.molarMass() * (basin.sludge().amountOf(clay) + sand.caught().amountOf(clay) + zeolite.caught().amountOf(clay) + clean.suspended().amountOf(clay));
        helper.assertTrue(Math.abs(found - mud) < 0.01 * mud && basin.sludge().amountOf(com.trtr.chem.TRTRSubstances.CALCIUM_CARBONATE) > 0, "The mud lies in the basin and the filter: " + found + " g of " + mud);

        sand.passed(raw.scaled(1000), raw);
        helper.assertTrue(Double.isInfinite(sand.metres()) && com.trtr.fluid.FluidTransport.push(intake) == 0, "Choked with mud it lets nothing by");
        sand.wash();
        helper.assertTrue(sand.extractItem(64, true).is(Items.CLAY_BALL) || sand.caught().amountOf(clay) > 1, "Washed down, the mud is there to take");
        double spent = zeolite.exchanged();
        zeolite.passed(Solution.of(4_000_000, com.trtr.chem.WaterChemistry.CALCIUM_BICARBONATE, 4), raw);
        helper.assertTrue(zeolite.exchanged() > spent && zeolite.exchanged() > 1.99, "Spent: " + zeolite.exchanged());
        for (int i = 0; i < 8; i++) zeolite.insertItem(new ItemStack(com.trtr.life.LifeModule.SALT.get()), false);
        zeolite.wash();
        helper.assertTrue(zeolite.exchanged() < 0.26, "Eight of salt bring it back: " + zeolite.exchanged());

        com.trtr.fluid.VesselBlockEntity liquor = place(helper, new BlockPos(1, 3, 5), com.trtr.fluid.FluidModule.block(com.trtr.fluid.VesselKind.IRON_TANK).defaultBlockState());
        TreatmentBlockEntity stones = place(helper, new BlockPos(3, 3, 5), WaterModule.TRICKLING_FILTER.get().defaultBlockState().setValue(TreatmentBlock.FACING, Direction.EAST));
        for (BlockPos pos : List.of(new BlockPos(2, 3, 5), new BlockPos(4, 3, 5), new BlockPos(4, 2, 5))) helper.setBlock(pos, com.trtr.fluid.FluidModule.CERAMIC_PIPE.get());
        com.trtr.fluid.VesselBlockEntity clear = place(helper, new BlockPos(5, 2, 5), com.trtr.fluid.FluidModule.block(com.trtr.fluid.VesselKind.IRON_TANK).defaultBlockState());
        com.trtr.chem.Substance phenol = com.trtr.chem.OrganicSubstances.PHENOL;
        double[] left = new double[2];
        for (int grown = 0; grown < 2; grown++) {
            liquor.setSolution(Solution.of(4000, phenol, 0.01).atTemperature(293));
            clear.setSolution(Solution.EMPTY);
            if (grown == 1) stones.ripen();
            com.trtr.fluid.FluidTransport.push(liquor);
            left[grown] = clear.solution().solutes().amountOf(phenol) / (0.01 * clear.volumeMb() / 4000);
        }
        helper.assertTrue(left[0] > 0.5 && left[1] < 0.2, "Bare stones do little, slimy ones eat it: " + left[0] + ", " + left[1]);
        for (int i = 0; i < 100; i++) stones.passed(Solution.of(1000, FluidSubstances.COPPER_SULFATE, 0.1), Solution.EMPTY);
        helper.assertTrue(stones.grown() < 0.1, "Copper kills the slime: " + stones.grown());

        helper.runAfterDelay(210, () -> {
            Waters.recheck(level);
            helper.assertTrue(com.trtr.fluid.FluidTransport.push(intake) > 100, "The washed filter runs again: " + sand.metres() + ", " + sand.status().getString() + ", tank " + tank.volumeMb() + ", river " + intake.outflowMb());
            data.wetness = usual;
            Waters.unlayRiver(level, box);
            Waters.clear(level, here);
            fill(helper, new BlockPos(0, 2, 0), new BlockPos(9, 5, 5), Blocks.AIR);
            helper.succeed();
        });
    }

    /**
     * Two walled ponds, one five blocks over the other, and one machine between them. Driven backwards it takes the lower pond up
     * to the upper; let go it gives back a little over three quarters of what it took, and every block of water is where it was.
     */
    @GameTest(template = "plant", batch = "water_storage")
    public static void waterPumpedUpComesBackForThreeQuarters(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        fill(helper, new BlockPos(0, 0, 0), new BlockPos(8, 9, 6), Blocks.STONE_BRICKS);
        BlockPos lowFrom = new BlockPos(1, 1, 1), lowTo = new BlockPos(3, 2, 5), highFrom = new BlockPos(4, 7, 1), highTo = new BlockPos(7, 9, 5);
        BlockPos machine = new BlockPos(4, 1, 3), shaft = machine.above();
        fill(helper, lowFrom, lowTo, Blocks.WATER);
        helper.setBlock(new BlockPos(3, 2, 3), Blocks.STONE_BRICKS); // the draught hole is at the bottom, under the wall of the shaft
        fill(helper, highFrom, highTo, Blocks.AIR);
        fill(helper, shaft, new BlockPos(4, 6, 3), Blocks.WATER);
        com.trtr.electric.TurbineBlockEntity set = place(helper, machine, com.trtr.electric.ElectricModule.WATER_TURBINE.get().defaultBlockState());
        Waters.recheck(level);
        int below = sources(helper, lowFrom, lowTo), above = sources(helper, new BlockPos(4, 2, 1), highTo);
        helper.assertTrue(below == 29 && above == 5, "A full pond below, a full shaft and nothing in the pond above: " + below + ", " + above);
        helper.setBlock(machine.below(), Blocks.REDSTONE_BLOCK);
        helper.assertTrue(set.pumping() && set.demandWatts() > 0, "Told to pump, it asks for power");
        int seconds = 0;
        for (; seconds < 200 && sources(helper, lowFrom, lowTo) > 2; seconds++) {
            double watts = set.demandWatts();
            set.settled(PowerSettlement.Result.turning(1, watts));
            Waters.recheck(level);
        }
        int lifted = sources(helper, new BlockPos(4, 2, 1), highTo) - above;
        helper.assertTrue(lifted > 20 && lifted + sources(helper, lowFrom, lowTo) >= 28, "It is all upstairs: " + lifted + " after " + seconds + " s");
        helper.setBlock(machine.below(), Blocks.STONE_BRICKS);
        for (seconds = 0; seconds < 200 && sources(helper, new BlockPos(4, 2, 1), highTo) > above; seconds++) {
            double watts = set.supplyWatts();
            // A light load: a block or so a second, as a pond this small allows.
            set.settled(PowerSettlement.Result.turning(1, Math.min(watts, 1500)));
            Waters.recheck(level);
        }
        double part = set.returned() / set.spent();
        helper.assertTrue(part > 0.7 && part < 0.8, "Of " + set.spent() + " J it gave back " + set.returned() + ": " + part);
        helper.assertTrue(sources(helper, lowFrom, lowTo) >= 28 && sources(helper, new BlockPos(4, 2, 1), highTo) <= above, "and the water lies below again: " + sources(helper, lowFrom, lowTo));
        helper.succeed();
    }

    /**
     * A lock between an upper and a lower pound. The gate will not move against the water; the paddles level it, the boat in the
     * chamber rises with it, the gate opens, and after the boat has gone down the other way not a block of water is made or lost.
     */
    @GameTest(template = "plant", batch = "water_lock")
    public static void aLockLiftsABoat(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        fill(helper, new BlockPos(0, 0, 0), new BlockPos(15, 5, 4), Blocks.STONE_BRICKS);
        fill(helper, new BlockPos(1, 1, 1), new BlockPos(14, 5, 3), Blocks.AIR);
        fill(helper, new BlockPos(1, 1, 1), new BlockPos(4, 3, 3), Blocks.WATER);
        fill(helper, new BlockPos(6, 1, 1), new BlockPos(9, 1, 3), Blocks.WATER);
        fill(helper, new BlockPos(11, 1, 1), new BlockPos(14, 1, 3), Blocks.WATER);
        BlockState gate = WaterModule.LOCK_GATE.get().defaultBlockState().setValue(LockGateBlock.AXIS, Direction.Axis.Z);
        for (int x : new int[] {5, 10}) for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(x, 1, 1), new BlockPos(x, 4, 3))) helper.setBlock(pos, gate);
        BlockPos upper = helper.absolutePos(new BlockPos(5, 1, 1)), lower = helper.absolutePos(new BlockPos(10, 1, 1)), from = new BlockPos(1, 1, 1), to = new BlockPos(14, 4, 3);
        int all = sources(helper, from, to);
        var boat = helper.spawn(net.minecraft.world.entity.EntityType.BOAT, new net.minecraft.world.phys.Vec3(7.5, 1.55, 2.5));
        helper.assertTrue(all == 60 && LockGateBlock.swing(level, upper, true) != 0 && !helper.getBlockState(new BlockPos(5, 1, 1)).getValue(LockGateBlock.OPEN),
                "Two blocks of water hold the gate shut");
        int seconds = 0;
        while (seconds < 60 && !LockGateBlock.leak(level, upper, 1)) seconds++;
        helper.assertTrue(seconds > 0 && seconds < 20 && sources(helper, new BlockPos(6, 1, 1), new BlockPos(9, 3, 3)) == 24 && sources(helper, from, to) == all,
                "The chamber fills in a few seconds from the upper pound: " + seconds + " s, " + sources(helper, new BlockPos(6, 1, 1), new BlockPos(9, 3, 3)) + " in it, " + sources(helper, from, to) + " in all");
        helper.assertTrue(boat.getY() > helper.absoluteVec(new net.minecraft.world.phys.Vec3(0, 2.4, 0)).y, "and the boat is up with it: " + boat.getY());
        helper.assertTrue(LockGateBlock.swing(level, upper, true) == 0 && helper.getBlockState(new BlockPos(5, 2, 2)).getValue(LockGateBlock.WATERLOGGED)
                && sources(helper, from, to) == all, "Level, it swings, and the water in the gateway came from beside it: " + sources(helper, from, to));
        LockGateBlock.swing(level, upper, false);
        while (seconds < 120 && !LockGateBlock.leak(level, lower, 1)) seconds++;
        double still = LockGateBlock.swing(level, lower, true);
        helper.assertTrue(still == 0, "Down again on the other side: " + still + " " + java.util.Arrays.toString(Waters.gauge(level, lower.west())) + java.util.Arrays.toString(Waters.gauge(level, lower.east())) + seconds);
        LockGateBlock.swing(level, lower, false);
        LockGateBlock.swing(level, upper, false);
        for (int x : new int[] {5, 10}) for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(x, 1, 1), new BlockPos(x, 4, 3))) helper.setBlock(pos, Blocks.STONE_BRICKS);
        helper.assertTrue(sources(helper, from, to) == all, "Gates gone, the water they stood in is given back: " + sources(helper, from, to) + " of " + all);
        boat.discard();
        helper.succeed();
    }

    /** On the real overworld generator, no chunk loaded: every river finds the sea, and the big ones carry what their width promises. */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void realRiversRunToTheSea(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        var settings = registries.registryOrThrow(Registries.NOISE_SETTINGS).getHolderOrThrow(NoiseGeneratorSettings.OVERWORLD);
        var biomes = MultiNoiseBiomeSource.createFromPreset(registries.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                .getHolderOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD));
        RandomState state = RandomState.create(settings.value(), registries.lookupOrThrow(Registries.NOISE), 20241229L);
        int size = 96;
        Drainage.Map map = Drainage.survey(new BiomeTerrain(biomes, state.sampler(), settings.value().seaLevel()), -48, -48, size, 48, 192);
        int rivers = 0;
        double most = 0;
        for (int z = -48; z < 48; z++) {
            for (int x = -48; x < 48; x++) {
                if (map.ground(x, z) != Drainage.Ground.RIVER) continue;
                rivers++;
                most = Math.max(most, WaterScale.cubicMetresPerSecond(map.flowMb(x, z)));
                int atX = x, atZ = z, steps = 0;
                while (map.covers(atX, atZ) && map.ground(atX, atZ) != Drainage.Ground.SEA) {
                    int way = map.direction(atX, atZ);
                    helper.assertTrue(way >= 0 && steps++ < size * size, "A river goes nowhere at " + x + ", " + z);
                    atX += Drainage.dx(way);
                    atZ += Drainage.dz(way);
                }
            }
        }
        helper.assertTrue(rivers > 100 && most > 1 && most < 200, "Rivers of a believable size: " + rivers + " cells, up to " + most + " m3/s");
        helper.succeed();
    }
}
