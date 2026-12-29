package com.trtr.geology;

import com.mojang.logging.LogUtils;
import com.trtr.process.geo.DepositInstance;
import com.trtr.process.geo.DepositType;
import com.trtr.process.geo.GeoNoise;
import com.trtr.world.ChunkGeology;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import org.slf4j.Logger;

/**
 * 出生点校正（docs/015 分布与距离）：出生点 400 格内保证有一处孔雀石露头和一处带黏土的水边，避免死档。
 * 新世界第一次启动时执行一次，结果记在 {@link GeologyData}。
 */
public final class SpawnCorrection {
    public static final String OUTCROP_TYPE = "trtr:spawn_copper_outcrop";
    public static final String MALACHITE = "trtr:malachite_ore";
    public static final int RADIUS = 400;
    /** 在矿床中心周围多大范围里找露出地表的孔雀石。 */
    private static final int EXPOSURE_SEARCH = 20;
    private static final Logger LOGGER = LogUtils.getLogger();

    /** 只对噪声地形的世界生效（超平坦、调试世界和游戏测试世界不动）。 */
    public static void run(ServerLevel level) {
        GeologyData data = GeologyData.get(level);
        if (data.corrected || !(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator)) {
            return;
        }
        BlockPos spawn = level.getSharedSpawnPos();
        data.outcrop = ensureOutcrop(level, spawn);
        data.clay = ensureClay(level, spawn);
        data.corrected = true;
        data.setDirty();
        LOGGER.info("TRTR geology: spawn correction done, malachite outcrop at {}, clay at {}", data.outcrop, data.clay);
    }

    /**
     * 400 格内已有孔雀石真的露出地表的矿床就用它，否则在 160～340 格处的陆地上补一处。返回露头位置。
     * 天然矿床只算"顶带就是孔雀石"的类型，并且要在世界里看到露出的孔雀石才算数：
     * 脉状铜矿顶上盖着铁帽和表土，孔雀石在五六格以下，不是露头。
     */
    public static BlockPos ensureOutcrop(ServerLevel level, BlockPos spawn) {
        GeologyWorld world = GeologyWorld.of(level);
        for (DepositType type : world.field().types()) {
            if (type.frequency() <= 0 || type.top().max() > 2 || !hasMalachite(type)) continue;
            for (DepositInstance deposit : world.field().within(type, spawn.getX(), spawn.getZ(), RADIUS - 60)) {
                BlockPos seen = exposedMalachite(level, deposit);
                if (seen != null) return seen;
            }
        }
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        int sea = generator.getSeaLevel();
        int x = spawn.getX() + 64;
        int z = spawn.getZ();
        for (int attempt = 0; attempt < 48; attempt++) {
            double angle = GeoNoise.unit(world.seed(), attempt, 0x5a1) * Math.PI * 2;
            double distance = 160 + 180 * GeoNoise.unit(world.seed(), attempt, 0x5a2);
            int cx = spawn.getX() + (int) Math.round(Math.cos(angle) * distance);
            int cz = spawn.getZ() + (int) Math.round(Math.sin(angle) * distance);
            int surface = generator.getBaseHeight(cx, cz, Heightmap.Types.OCEAN_FLOOR_WG, level, level.getChunkSource().randomState());
            if (surface > sea + 1 && surface < sea + 70) {
                x = cx;
                z = cz;
                break;
            }
        }
        DepositInstance deposit = forceDeposit(level, OUTCROP_TYPE, x, z);
        if (deposit == null) return null;
        BlockPos seen = exposedMalachite(level, deposit);
        if (seen == null) {
            LOGGER.warn("TRTR geology: the guaranteed outcrop at {}, {} shows no malachite at the surface", deposit.x(), deposit.z());
            return new BlockPos(deposit.x(), deposit.surfaceY(), deposit.z());
        }
        return seen;
    }

    /** 矿床中心周围地表上露出的孔雀石（上面没有实心方块），取离中心最近的一格；没有返回 null。 */
    public static BlockPos exposedMalachite(ServerLevel level, DepositInstance deposit) {
        Block malachite = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(MALACHITE));
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int x = deposit.x() - EXPOSURE_SEARCH; x <= deposit.x() + EXPOSURE_SEARCH; x++) {
            for (int z = deposit.z() - EXPOSURE_SEARCH; z <= deposit.z() + EXPOSURE_SEARCH; z++) {
                double distance = Math.hypot(x - deposit.x(), z - deposit.z());
                if (distance >= bestDistance) continue;
                int top = level.getChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z))
                        .getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15);
                if (level.getBlockState(cursor.set(x, top, z)).is(malachite)) {
                    best = cursor.immutable();
                    bestDistance = distance;
                }
            }
        }
        return best;
    }

    /**
     * 在指定位置登记一处保底矿床并立即写进世界。尚未生成的区块之后会由世界生成照常放置；
     * 已生成的区块在这里补放（放置是幂等的）。
     */
    public static DepositInstance forceDeposit(ServerLevel level, String typeId, int x, int z) {
        GeologyData data = GeologyData.get(level);
        DepositType type = GeologyWorld.of(level).field().type(typeId);
        if (type == null) {
            LOGGER.error("TRTR geology: deposit type {} is missing, cannot place it", typeId);
            return null;
        }
        DepositInstance planned = GeologyWorld.of(level).field().instantiate(type, x, z, data.forced.size() + 1);
        data.forced.add(new GeologyData.Forced(typeId, planned.seed(), planned.x(), planned.surfaceY(), planned.z()));
        data.setDirty();
        GeologyWorld.setForced(level.dimension(), data.forced);
        DepositInstance deposit = GeologyWorld.of(level).field().forced().getLast();
        ChunkGeology.placeDeposit(level, deposit, Integer.MIN_VALUE / 2, Integer.MIN_VALUE / 2, Integer.MAX_VALUE / 2, Integer.MAX_VALUE / 2);
        return deposit;
    }

    /** 找 400 格内的河（没有就找任意水域），保证水底有黏土；一处水都没有时在出生点旁挖一个黏土坑。 */
    public static BlockPos ensureClay(ServerLevel level, BlockPos spawn) {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        var randomState = level.getChunkSource().randomState();
        int sea = generator.getSeaLevel();
        BlockPos water = null;
        var river = generator.getBiomeSource().findBiomeHorizontal(spawn.getX(), sea, spawn.getZ(), RADIUS - 16, 4,
                biome -> biome.is(BiomeTags.IS_RIVER), level.getRandom(), true, randomState.sampler());
        if (river != null) {
            water = nearbyWater(level, river.getFirst(), sea);
        }
        for (int ring = 48; water == null && ring <= RADIUS - 16; ring += 32) {
            for (int step = 0; water == null && step < 16; step++) {
                int x = spawn.getX() + (int) Math.round(Math.cos(step * Math.PI / 8) * ring);
                int z = spawn.getZ() + (int) Math.round(Math.sin(step * Math.PI / 8) * ring);
                if (generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, randomState) < sea - 1) {
                    water = nearbyWater(level, new BlockPos(x, sea, z), sea);
                }
            }
        }
        if (water == null) {
            water = digClayPit(level, spawn.offset(48, 0, 0));
        }
        placeClay(level, water);
        return water;
    }

    /** 以给定水柱为中心，在水底铺一片半径 3 的黏土；周围已有黏土就不动。返回新铺的格数。 */
    public static int placeClay(ServerLevel level, BlockPos water) {
        int existing = 0;
        for (BlockPos pos : BlockPos.betweenClosed(water.offset(-5, -6, -5), water.offset(5, 2, 5))) {
            if (level.getBlockState(pos).is(Blocks.CLAY)) existing++;
        }
        if (existing >= 6) {
            return 0;
        }
        int placed = 0;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                if (dx * dx + dz * dz > 10) continue;
                int x = water.getX() + dx;
                int z = water.getZ() + dz;
                int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z) - 1;
                BlockPos pos = new BlockPos(x, floor, z);
                if (level.getFluidState(pos.above()).is(FluidTags.WATER) && !level.getBlockState(pos).isAir()) {
                    level.setBlock(pos, Blocks.CLAY.defaultBlockState(), Block.UPDATE_CLIENTS);
                    placed++;
                }
            }
        }
        return placed;
    }

    private static BlockPos nearbyWater(ServerLevel level, BlockPos around, int sea) {
        for (int radius = 0; radius <= 24; radius += 4) {
            for (int dx = -radius; dx <= radius; dx += 4) {
                for (int dz = -radius; dz <= radius; dz += 4) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    int x = around.getX() + dx;
                    int z = around.getZ() + dz;
                    level.getChunk(SectionPos.blockToSectionCoord(x), SectionPos.blockToSectionCoord(z));
                    int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
                    if (floor < sea && level.getFluidState(new BlockPos(x, floor, z)).is(FluidTags.WATER)) {
                        return new BlockPos(x, floor, z);
                    }
                }
            }
        }
        return null;
    }

    /** 5×5 的浅水坑，坑底是黏土。返回坑中心的水格。 */
    private static BlockPos digClayPit(ServerLevel level, BlockPos around) {
        level.getChunk(SectionPos.blockToSectionCoord(around.getX()), SectionPos.blockToSectionCoord(around.getZ()));
        int surface = level.getHeight(Heightmap.Types.OCEAN_FLOOR, around.getX(), around.getZ());
        BlockPos centre = new BlockPos(around.getX(), surface - 1, around.getZ());
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                level.setBlock(centre.offset(dx, 0, dz), Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
                level.setBlock(centre.offset(dx, -1, dz), Blocks.CLAY.defaultBlockState(), Block.UPDATE_CLIENTS);
                for (int up = 1; up <= 3; up++) {
                    level.setBlock(centre.offset(dx, up, dz), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        return centre;
    }

    /** 顶带（从 0 起）里有孔雀石的类型才可能露头。 */
    private static boolean hasMalachite(DepositType type) {
        return type.zones().stream().anyMatch(zone -> zone.from() <= 0
                && zone.ores().stream().anyMatch(ore -> ore.block().equals(MALACHITE)));
    }

    private SpawnCorrection() {}
}
