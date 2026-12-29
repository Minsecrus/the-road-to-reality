package com.trtr.world;

import java.util.Map;

import com.trtr.geology.GeologyWorld;
import com.trtr.process.Ores;
import com.trtr.process.geo.DepositGenerator;
import com.trtr.process.geo.DepositInstance;
import com.trtr.process.geo.DepositType;
import com.trtr.process.geo.Lithology;
import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * 一个区块的地质处理：先把原版石头按岩性省换成岩石，并清掉噪声阶段留下的原版矿脉方块；
 * 再把落进本区块的矿床和地表迹象写进去。
 */
public final class ChunkGeology {
    /** rockNanos、depositNanos：两步各自的耗时，供性能检查。 */
    public record Result(int rock, int sweptOre, DepositGenerator.Stats deposits, long rockNanos, long depositNanos) {}

    /** 噪声阶段的"大矿脉"和残留的原版矿石：换回围岩（true 表示深板岩里的）。 */
    private static final Map<Block, Boolean> VANILLA_ORES = Map.ofEntries(
            Map.entry(Blocks.COAL_ORE, false), Map.entry(Blocks.IRON_ORE, false), Map.entry(Blocks.COPPER_ORE, false),
            Map.entry(Blocks.GOLD_ORE, false), Map.entry(Blocks.REDSTONE_ORE, false), Map.entry(Blocks.LAPIS_ORE, false),
            Map.entry(Blocks.DIAMOND_ORE, false), Map.entry(Blocks.EMERALD_ORE, false), Map.entry(Blocks.RAW_COPPER_BLOCK, false),
            Map.entry(Blocks.DEEPSLATE_COAL_ORE, true), Map.entry(Blocks.DEEPSLATE_IRON_ORE, true),
            Map.entry(Blocks.DEEPSLATE_COPPER_ORE, true), Map.entry(Blocks.DEEPSLATE_GOLD_ORE, true),
            Map.entry(Blocks.DEEPSLATE_REDSTONE_ORE, true), Map.entry(Blocks.DEEPSLATE_LAPIS_ORE, true),
            Map.entry(Blocks.DEEPSLATE_DIAMOND_ORE, true), Map.entry(Blocks.DEEPSLATE_EMERALD_ORE, true),
            Map.entry(Blocks.RAW_IRON_BLOCK, true));

    /** 完整处理一个区块（世界生成入口）。 */
    public static Result process(WorldGenLevel level, ChunkAccess chunk) {
        return process(GeologyWorld.of(level.getLevel()), level, chunk);
    }

    /**
     * 用给定的地质状态处理一个区块。level 为 null 表示这个区块不属于任何世界（离线生成的原型区块），
     * 此时一切都直接写进区块。
     */
    public static Result process(GeologyWorld world, @Nullable WorldGenLevel level, ChunkAccess chunk) {
        long started = System.nanoTime();
        int[] lithology = replaceStone(world, chunk);
        long rockDone = System.nanoTime();
        ChunkPos pos = chunk.getPos();
        DepositGenerator.Stats stats = new DepositGenerator.Stats(0, 0, 0);
        Sink sink = new Sink(level, chunk, world);
        for (DepositInstance deposit : world.field().intersecting(pos.getMinBlockX(), pos.getMinBlockZ(), pos.getMaxBlockX(), pos.getMaxBlockZ())) {
            stats = stats.plus(DepositGenerator.generate(deposit, pos.getMinBlockX(), pos.getMinBlockZ(), pos.getMaxBlockX(), pos.getMaxBlockZ(), sink));
        }
        return new Result(lithology[0], lithology[1], stats, rockDone - started, System.nanoTime() - rockDone);
    }

    /**
     * 把一处矿床落在 [minX, maxX] × [minZ, maxZ] 内的部分写进已加载的世界（校正步骤和测试用）。
     * 幂等：矿石不会被再次替换，已有迹象的位置不会再放。
     */
    public static DepositGenerator.Stats placeDeposit(ServerLevel level, DepositInstance deposit, int minX, int minZ, int maxX, int maxZ) {
        GeologyWorld world = GeologyWorld.of(level);
        DepositGenerator.Stats stats = new DepositGenerator.Stats(0, 0, 0);
        minX = Math.max(minX, deposit.x() - deposit.type().reach());
        maxX = Math.min(maxX, deposit.x() + deposit.type().reach());
        minZ = Math.max(minZ, deposit.z() - deposit.type().reach());
        maxZ = Math.min(maxZ, deposit.z() + deposit.type().reach());
        for (int chunkX = minX >> 4; chunkX <= maxX >> 4; chunkX++) {
            for (int chunkZ = minZ >> 4; chunkZ <= maxZ >> 4; chunkZ++) {
                ChunkAccess chunk = level.getChunk(chunkX, chunkZ);
                ChunkPos pos = chunk.getPos();
                stats = stats.plus(DepositGenerator.generate(deposit, Math.max(minX, pos.getMinBlockX()), Math.max(minZ, pos.getMinBlockZ()),
                        Math.min(maxX, pos.getMaxBlockX()), Math.min(maxZ, pos.getMaxBlockZ()), new Sink(level, chunk, world)));
            }
        }
        return stats;
    }

    /** 返回 {换成岩石的石头数, 清掉的原版矿石数}。直接写区段：实心换实心，高度图和光照都不变。 */
    private static int[] replaceStone(GeologyWorld world, ChunkAccess chunk) {
        ChunkPos pos = chunk.getPos();
        Lithology.Column[] columns = new Lithology.Column[256];
        int rock = 0;
        int swept = 0;
        LevelChunkSection[] sections = chunk.getSections();
        for (int index = 0; index < sections.length; index++) {
            LevelChunkSection section = sections[index];
            if (section.hasOnlyAir() || !section.maybeHas(state -> state.is(Blocks.STONE) || VANILLA_ORES.containsKey(state.getBlock()))) {
                continue;
            }
            int baseY = chunk.getSectionYFromSectionIndex(index) << 4;
            section.acquire();
            try {
                for (int y = 0; y < 16; y++) {
                    for (int z = 0; z < 16; z++) {
                        for (int x = 0; x < 16; x++) {
                            BlockState state = section.getBlockState(x, y, z);
                            boolean stone = state.is(Blocks.STONE);
                            Boolean deep = stone ? null : VANILLA_ORES.get(state.getBlock());
                            if (!stone && deep == null) continue;
                            BlockState replacement;
                            if (deep != null && deep) {
                                replacement = Blocks.DEEPSLATE.defaultBlockState();
                            } else {
                                Lithology.Column column = columns[z << 4 | x];
                                if (column == null) {
                                    column = columns[z << 4 | x] = world.lithology().column(pos.getMinBlockX() + x, pos.getMinBlockZ() + z);
                                }
                                replacement = world.rockState(column.rockAt(baseY + y));
                                if (replacement == null) {
                                    if (stone) continue; // 该岩石的方块没有登记：保留原版石头
                                    replacement = Blocks.STONE.defaultBlockState();
                                }
                            }
                            section.setBlockState(x, y, z, replacement, false);
                            if (stone) rock++;
                            else swept++;
                        }
                    }
                }
            } finally {
                section.release();
            }
        }
        if (rock + swept > 0) {
            chunk.setUnsaved(true);
        }
        return new int[] {rock, swept};
    }

    /**
     * 生成器看到的世界。世界生成时直接写本区块的区段（实心换实心，高度图不变）；
     * 对已加载的世界走 setBlock，让客户端和存档都知道。
     */
    private static final class Sink implements DepositGenerator.BlockSink {
        @Nullable
        private final WorldGenLevel level;
        private final ChunkAccess chunk;
        private final GeologyWorld world;
        private final boolean live;
        private final int[] surface = new int[256];
        private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        Sink(@Nullable WorldGenLevel level, ChunkAccess chunk, GeologyWorld world) {
            this.level = level;
            this.chunk = chunk;
            this.world = world;
            this.live = level instanceof ServerLevel;
            java.util.Arrays.fill(surface, Integer.MIN_VALUE);
        }

        @Override
        public int minY() {
            return chunk.getMinBuildHeight() + 1;
        }

        @Override
        public int surfaceY(int x, int z) {
            int index = (z & 15) << 4 | (x & 15);
            if (surface[index] == Integer.MIN_VALUE) {
                Heightmap.Types type = chunk instanceof LevelChunk ? Heightmap.Types.OCEAN_FLOOR : Heightmap.Types.OCEAN_FLOOR_WG;
                int y = chunk.getHeight(type, x & 15, z & 15);
                // 高度图会停在树冠、树干上；往下找到真正的地面
                for (int steps = 0; steps < 48 && y > chunk.getMinBuildHeight(); steps++, y--) {
                    BlockState state = chunk.getBlockState(cursor.set(x, y, z));
                    if (state.blocksMotion() && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.LOGS)) break;
                }
                surface[index] = y + 1;
            }
            return surface[index];
        }

        @Override
        public boolean canReplace(int x, int y, int z, DepositType type) {
            if (y < chunk.getMinBuildHeight() || y >= chunk.getMaxBuildHeight()) return false;
            return world.canReplace(chunk.getBlockState(cursor.set(x, y, z)), type);
        }

        @Override
        public void place(int x, int y, int z, String block, Ores.Grade grade) {
            cursor.set(x, y, z);
            BlockState state = world.oreState(block, grade, chunk.getBlockState(cursor));
            if (state == null) return;
            if (live) {
                level.setBlock(cursor, state, Block.UPDATE_CLIENTS);
            } else {
                chunk.getSection(chunk.getSectionIndex(y)).setBlockState(x & 15, y & 15, z & 15, state);
            }
        }

        /** 转石要有托得住它的顶面，指示植物要长在土上；不放进水里、雪里。 */
        @Override
        public boolean placeOnSurface(int x, int z, String block) {
            BlockState state = world.oreState(block, Ores.Grade.MEDIUM, Blocks.AIR.defaultBlockState());
            if (state == null) return false;
            BlockPos pos = new BlockPos(x, surfaceY(x, z), z);
            if (pos.getY() >= chunk.getMaxBuildHeight() || !chunk.getBlockState(pos).isAir()) return false;
            BlockState below = chunk.getBlockState(pos.below());
            boolean supported = state.getBlock() instanceof BushBlock ? below.is(BlockTags.DIRT)
                    : below.isFaceSturdy(chunk, pos.below(), Direction.UP);
            if (!supported) return false;
            if (level != null) {
                return level.setBlock(pos, state, Block.UPDATE_CLIENTS);
            }
            chunk.setBlockState(pos, state, false);
            return true;
        }
    }

    private ChunkGeology() {}
}
