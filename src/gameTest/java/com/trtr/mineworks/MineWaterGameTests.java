package com.trtr.mineworks;

import java.util.List;

import com.trtr.TRTR;
import com.trtr.mineworks.MineData.Mine;
import com.trtr.power.ChainPumpBlockEntity;
import com.trtr.process.Aquifer;
import com.trtr.process.MineWater;
import com.trtr.rockbreak.RoofCollapse;
import com.trtr.water.Waters;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What runs into a mine comes out of the ground round it, whether anybody is there or not (docs/058). */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class MineWaterGameTests {
    private static void fill(GameTestHelper helper, BlockPos from, BlockPos to, Block block) {
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) helper.setBlock(pos, block);
    }

    private static long flooded(GameTestHelper helper, List<BlockPos> cells) {
        return cells.stream().filter(cell -> helper.getBlockState(cell).getFluidState().isSource()).count();
    }

    /** A short heading twenty blocks under the water table: it floods when the gauge said it would, a pump holds it, an adit drains it, backfill ends it. */
    @GameTest(template = "empty", skyAccess = true, batch = "mine_water")
    public static void aHeadingFloodsAndIsPumpedAndDrained(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        fill(helper, new BlockPos(1, 0, 0), new BlockPos(7, 2, 8), Blocks.STONE);
        List<BlockPos> heading = List.of(new BlockPos(2, 1, 2), new BlockPos(3, 1, 2), new BlockPos(4, 1, 2), new BlockPos(5, 1, 2));
        BlockPos center = helper.absolutePos(heading.get(1)), gauge = center.above();
        List<ChunkPos> chunks = BlockPos.betweenClosedStream(helper.absolutePos(new BlockPos(0, 0, 0)), helper.absolutePos(new BlockPos(8, 0, 8))).map(ChunkPos::new).distinct().toList();
        for (ChunkPos chunk : chunks) Waters.layTable(level, chunk, center.getY() + 20);
        for (BlockPos cell : heading) {
            helper.setBlock(cell, Blocks.AIR);
            helper.assertTrue(MineDrainage.registerWorking(level, helper.absolutePos(cell)), "Below the water table");
        }
        // two end cells with five rock faces, two middle ones with four
        MineDrainage.Reading reading = MineDrainage.reading(level, gauge);
        double expected = 18 * Waters.seepage(level, center.below()) * 19.5;
        helper.assertTrue(Math.abs(reading.inflow() - expected) < 0.01 * expected && expected > 5, "Inflow " + reading.inflow() + ", expected " + expected);
        helper.assertTrue(!reading.drained() && reading.watts() > 0 && reading.floodSeconds() > 60 && reading.floodSeconds() < 3600, "The gauge: " + reading);
        MineDrainage.pass(level, center, 0.7 * reading.floodSeconds());
        long early = flooded(helper, heading);
        MineDrainage.pass(level, center, 0.4 * reading.floodSeconds());
        helper.assertTrue(early > 0 && early < 4 && flooded(helper, heading) == 4, "Unpumped it is up to the roof when the gauge said: " + early + ", " + flooded(helper, heading));
        helper.assertTrue(Waters.table(level, center) < center.getY() + 20, "and that much is missing round about");
        MineDrainage.pass(level, center, 600);
        helper.assertTrue(MineData.get(level).at(center).waiting <= MineWater.BUCKET_MB + 1e-6, "A flooded heading takes no more");

        // a pump over a shaft: it draws it down to the last bucket and then lives on what seeps in
        helper.setBlock(new BlockPos(3, 2, 2), Blocks.AIR);
        helper.setBlock(new BlockPos(3, 3, 2), Blocks.STONE_BRICKS); // the pump stands over the shaft, or the water would run straight back
        Waters.recheck(level);
        double lifted = 0;
        for (int second = 0; second < 300; second++) {
            lifted += ChainPumpBlockEntity.lift(level, helper.absolutePos(new BlockPos(3, 3, 2)), center, helper.absolutePos(new BlockPos(3, 3, 1)), 100);
            MineDrainage.pass(level, center, 1);
        }
        helper.assertTrue(lifted > 3000 + 200 * reading.inflow() && lifted < 4000 + 320 * reading.inflow() && flooded(helper, heading) == 1,
                "Three blocks and what came in: " + lifted + ", " + flooded(helper, heading) + " left");
        helper.assertTrue(MineData.get(level).at(center).pumped > 0.8 * reading.inflow(), "It knows how hard it is being pumped");
        helper.setBlock(new BlockPos(3, 2, 2), Blocks.STONE);
        helper.setBlock(new BlockPos(3, 3, 2), Blocks.AIR);

        for (BlockPos cell : heading) helper.setBlock(cell, Blocks.AIR);
        helper.setBlock(new BlockPos(1, 1, 2), Blocks.AIR);
        Waters.recheck(level);
        MineDrainage.pass(level, center, 1200);
        helper.assertTrue(flooded(helper, heading) == 0 && MineDrainage.reading(level, gauge).drained(), "An adit at floor level keeps it dry");

        helper.setBlock(new BlockPos(1, 1, 2), Blocks.STONE);
        for (BlockPos cell : heading) helper.setBlock(cell, MineWorksModule.WASTE_ROCK.get());
        MineDrainage.pass(level, center, 60);
        helper.assertTrue(heading.stream().noneMatch(cell -> MineDrainage.isWorking(level, helper.absolutePos(cell))), "Backfill stops the seepage");
        helper.assertTrue(RoofCollapse.supported(level, helper.absolutePos(new BlockPos(3, 2, 2))), "and carries the roof");
        for (ChunkPos chunk : chunks) Waters.layTable(level, chunk, Double.NaN);
        helper.succeed();
    }

    /** Nobody at home: the mine fills to the brim and no further, a pump left running holds it, and a save knows all of it. */
    @GameTest(template = "empty", batch = "mine_water")
    public static void anEmptyMineGoesOnSeeping(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ChunkPos far = new ChunkPos(new ChunkPos(helper.absolutePos(BlockPos.ZERO)).x + 500, 700);
        Waters.layTable(level, far, 40);
        MineData data = MineData.get(level);
        for (int i = 0; i < 12; i++) data.dig(far.getBlockAt(2 + i % 6, 10 + i / 6, 8));
        BlockPos anchor = far.getBlockAt(2, 10, 8);
        Mine mine = data.at(anchor);
        helper.assertTrue(mine.cells.size() == 12 && level.getChunkSource().getChunkNow(far.x, far.z) == null, "One mine, far from anybody");
        for (MineData.Cell cell : mine.cells.values()) cell.faces = 0.05F;
        mine.pumped = 1000;
        MineDrainage.pass(level, anchor, 1800);
        helper.assertTrue(mine.waiting < 1 && mine.rate > 10, "The pump they left running keeps up with " + mine.rate);
        double table = Waters.table(level, anchor);
        helper.assertTrue(table < 40 && table > 10, "and draws the water table down to " + table);
        mine.pumped = 0;
        MineDrainage.pass(level, anchor, 120);
        helper.assertTrue(mine.waiting > 60 * mine.rate && mine.waiting < 12_000, "Two minutes without it: " + mine.waiting);

        MineData read = MineData.load(data.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
        Mine again = read.at(anchor);
        helper.assertTrue(again.cells.size() == 12 && again.waiting == mine.waiting && again.cells.get(anchor.asLong()).faces == 0.05F, "Saved and read back");
        MineDrainage.pass(level, anchor, 6000);
        helper.assertTrue(Math.abs(mine.waiting - 12_000) < 1, "Full is full: " + mine.waiting);
        double low = Waters.naturalTable(level, anchor) - Waters.table(level, anchor);
        helper.assertTrue(low > 0 && low < 12_000 / Aquifer.Ground.ROCK.storage + 40 - table, "All of it out of this ground: " + low);
        for (long key : mine.cells.keySet().toLongArray()) MineDrainage.forget(level, BlockPos.of(key));
        Waters.layTable(level, far, Double.NaN);
        helper.succeed();
    }
}
