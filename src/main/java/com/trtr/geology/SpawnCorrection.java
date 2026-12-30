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
 * 出生点校正（docs/015 分布与距离）：开局要用的几样东西按"分布与距离"表保证在出生点附近，避免死档——
 * 400 格内一处孔雀石露头和一条带黏土的河，150 格内的水下黏土和沼铁，200～500 格的石灰岩，
 * 800～1500 格的锡矿脉（砂锡的源头）和带耐火黏土底板的烟煤田。天然有的就用天然的，没有才补。
 * 新世界第一次启动时执行一次，结果记在 {@link GeologyData}。
 */
public final class SpawnCorrection {
    public static final String OUTCROP_TYPE = "trtr:spawn_copper_outcrop";
    public static final String MALACHITE = "trtr:malachite_ore";
    public static final String LIMESTONE_TYPE = "trtr:spawn_limestone_outcrop";
    public static final String BOG_IRON_TYPE = "trtr:bog_iron";
    public static final String TIN_TYPE = "trtr:greisen_tin";
    public static final String COAL_TYPE = "trtr:bituminous_coalfield";
    public static final int RADIUS = 400;
    /** 黏土、沼铁：出生点多少格以内（015 表 "< 150"）。 */
    public static final int NEAR = 150;
    /** 石灰岩：200～500 格。 */
    public static final int LIMESTONE_MAX = 500;
    /** 砂锡的源头、烟煤田：800～1500 格。 */
    public static final int FAR_MIN = 800;
    public static final int FAR_MAX = 1500;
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
        data.nearClay = distance(data.clay, spawn) <= NEAR - 10 ? data.clay : ensureClay(level, spawn, NEAR);
        data.bogIron = ensureBogIron(level, spawn);
        data.limestone = ensureLimestone(level, spawn, data.outcrop);
        data.tin = ensureDistant(level, spawn, TIN_TYPE);
        data.coal = ensureDistant(level, spawn, COAL_TYPE);
        data.corrected = true;
        data.setDirty();
        LOGGER.info("TRTR geology: spawn correction done, malachite outcrop at {}, clay at {} and {}, bog iron at {}, limestone at {}, "
                + "tin at {}, coal at {}", data.outcrop, data.clay, data.nearClay, data.bogIron, data.limestone, data.tin, data.coal);
    }

    private static double distance(BlockPos a, BlockPos b) {
        return a == null || b == null ? Double.MAX_VALUE : Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
    }

    private static int groundAt(ServerLevel level, int x, int z) {
        return level.getChunkSource().getGenerator().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, level.getChunkSource().randomState());
    }

    private static BlockPos centre(DepositInstance deposit) {
        return new BlockPos(deposit.x(), deposit.surfaceY(), deposit.z());
    }

    private static DepositInstance nearest(GeologyWorld world, DepositType type, BlockPos spawn, int range) {
        DepositInstance best = null;
        for (DepositInstance deposit : world.field().within(type, spawn.getX(), spawn.getZ(), range)) {
            if (best == null || Math.hypot(deposit.x() - spawn.getX(), deposit.z() - spawn.getZ())
                    < Math.hypot(best.x() - spawn.getX(), best.z() - spawn.getZ())) {
                best = deposit;
            }
        }
        return best;
    }

    /**
     * 150 格内的沼铁（015：沼泽、湖岸浅水下的结壳）。附近有沼泽时天然就有；没有就在 40～130 格处补一片，
     * 优先放在浅水底，其次是贴近水面的低地。
     */
    public static BlockPos ensureBogIron(ServerLevel level, BlockPos spawn) {
        GeologyWorld world = GeologyWorld.of(level);
        DepositType type = world.field().type(BOG_IRON_TYPE);
        if (type == null) return null;
        DepositInstance natural = nearest(world, type, spawn, NEAR - 20);
        if (natural != null) return centre(natural);
        int sea = level.getChunkSource().getGenerator().getSeaLevel();
        int bestX = spawn.getX() + 60, bestZ = spawn.getZ();
        double bestScore = Double.MAX_VALUE;
        for (int attempt = 0; attempt < 96; attempt++) {
            double angle = GeoNoise.unit(world.seed(), attempt, 0x5b1) * Math.PI * 2;
            double distance = 40 + 90 * GeoNoise.unit(world.seed(), attempt, 0x5b2);
            int x = spawn.getX() + (int) Math.round(Math.cos(angle) * distance);
            int z = spawn.getZ() + (int) Math.round(Math.sin(angle) * distance);
            int ground = groundAt(level, x, z);
            if (ground < sea - 5) continue; // 深水下不放
            // 浅水底最好（0 分），其次水边低地，再次越高越差
            double score = ground < sea ? 0 : 1 + (ground - sea) / 8.0;
            if (score < bestScore) {
                bestScore = score;
                bestX = x;
                bestZ = z;
                if (score == 0) break;
            }
        }
        DepositInstance deposit = forceDeposit(level, BOG_IRON_TYPE, bestX, bestZ);
        return deposit == null ? null : centre(deposit);
    }

    /**
     * 200～500 格的石灰岩。岩性省里靠近地表（地面下 4 格处）就是石灰岩的陆地算数；
     * 500 格内一处都没有时，在 200～440 格处补一片露出地表的石灰岩（不压在孔雀石露头上）。
     */
    public static BlockPos ensureLimestone(ServerLevel level, BlockPos spawn, BlockPos outcrop) {
        GeologyWorld world = GeologyWorld.of(level);
        if (world.rockState(com.trtr.process.geo.RockType.LIMESTONE) == null) return null; // 石灰模块不在
        int sea = level.getChunkSource().getGenerator().getSeaLevel();
        for (int ring = 0; ring <= (LIMESTONE_MAX - 20) / 16; ring++) {
            int steps = Math.max(1, ring * 6);
            for (int step = 0; step < steps; step++) {
                double angle = step * Math.PI * 2 / steps;
                int x = spawn.getX() + (int) Math.round(Math.cos(angle) * ring * 16);
                int z = spawn.getZ() + (int) Math.round(Math.sin(angle) * ring * 16);
                // 岩性便宜、地面高度贵：先粗查海平面附近的岩性，再按真实地面复核
                if (world.lithology().rockAt(x, sea, z) != com.trtr.process.geo.RockType.LIMESTONE) continue;
                int ground = groundAt(level, x, z);
                if (ground >= sea && world.lithology().rockAt(x, ground - 4, z) == com.trtr.process.geo.RockType.LIMESTONE) {
                    return new BlockPos(x, ground, z);
                }
            }
        }
        int x = spawn.getX() - 260, z = spawn.getZ();
        for (int attempt = 0; attempt < 64; attempt++) {
            double angle = GeoNoise.unit(world.seed(), attempt, 0x5c1) * Math.PI * 2;
            double distance = 200 + 240 * GeoNoise.unit(world.seed(), attempt, 0x5c2);
            int cx = spawn.getX() + (int) Math.round(Math.cos(angle) * distance);
            int cz = spawn.getZ() + (int) Math.round(Math.sin(angle) * distance);
            if (outcrop != null && Math.hypot(cx - outcrop.getX(), cz - outcrop.getZ()) < 90) continue;
            int ground = groundAt(level, cx, cz);
            if (ground > sea + 1 && ground < sea + 70) {
                x = cx;
                z = cz;
                break;
            }
        }
        DepositInstance deposit = forceDeposit(level, LIMESTONE_TYPE, x, z);
        return deposit == null ? null : centre(deposit);
    }

    /**
     * 800～1500 格处要有的矿床（锡矿脉、烟煤田）。1400 格内天然有就用它；没有就在 850～1400 格处登记一处，
     * 优先选围岩合条件的陆地。那里的区块还没有生成，矿床由世界生成照常写进去，这里不去加载区块。
     */
    public static BlockPos ensureDistant(ServerLevel level, BlockPos spawn, String typeId) {
        GeologyWorld world = GeologyWorld.of(level);
        DepositType type = world.field().type(typeId);
        if (type == null) return null;
        DepositInstance natural = nearest(world, type, spawn, FAR_MAX - 100);
        if (natural != null) return centre(natural);
        int sea = level.getChunkSource().getGenerator().getSeaLevel();
        int salt = typeId.hashCode();
        int[] fallback = null;
        int[] chosen = null;
        for (int attempt = 0; attempt < 400 && chosen == null; attempt++) {
            double angle = GeoNoise.unit(world.seed() ^ salt, attempt, 0x5d1) * Math.PI * 2;
            double distance = FAR_MIN + 50 + (FAR_MAX - FAR_MIN - 150) * GeoNoise.unit(world.seed() ^ salt, attempt, 0x5d2);
            int x = spawn.getX() + (int) Math.round(Math.cos(angle) * distance);
            int z = spawn.getZ() + (int) Math.round(Math.sin(angle) * distance);
            if (Math.hypot(x, z) < type.minOriginDistance()) continue;
            boolean suits = world.field().suits(type, x, z);
            if (!suits && fallback != null) continue;
            if (groundAt(level, x, z) <= sea) continue;
            if (suits) chosen = new int[] {x, z};
            else fallback = new int[] {x, z};
        }
        if (chosen == null) chosen = fallback;
        if (chosen == null) chosen = new int[] {spawn.getX() + FAR_MIN + 200, spawn.getZ()};
        DepositInstance deposit = registerDeposit(level, typeId, chosen[0], chosen[1]);
        return deposit == null ? null : centre(deposit);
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
        DepositInstance deposit = registerDeposit(level, typeId, x, z);
        if (deposit != null) {
            ChunkGeology.placeDeposit(level, deposit, Integer.MIN_VALUE / 2, Integer.MIN_VALUE / 2, Integer.MAX_VALUE / 2, Integer.MAX_VALUE / 2);
        }
        return deposit;
    }

    /** 只登记、不立即写进世界：用于离出生点很远、区块还没生成的保底矿床。 */
    public static DepositInstance registerDeposit(ServerLevel level, String typeId, int x, int z) {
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
        return GeologyWorld.of(level).field().forced().getLast();
    }

    /** 找 400 格内的河（没有就找任意水域），保证水底有黏土；一处水都没有时在出生点旁挖一个黏土坑。 */
    public static BlockPos ensureClay(ServerLevel level, BlockPos spawn) {
        return ensureClay(level, spawn, RADIUS);
    }

    /** 同上，范围改为 radius 格（150 格内的那一处用它）。 */
    public static BlockPos ensureClay(ServerLevel level, BlockPos spawn, int radius) {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        var randomState = level.getChunkSource().randomState();
        int sea = generator.getSeaLevel();
        BlockPos water = null;
        var river = generator.getBiomeSource().findBiomeHorizontal(spawn.getX(), sea, spawn.getZ(), radius - 16, 4,
                biome -> biome.is(BiomeTags.IS_RIVER), level.getRandom(), true, randomState.sampler());
        if (river != null) {
            water = nearbyWater(level, river.getFirst(), sea);
        }
        for (int ring = 48; water == null && ring <= radius - 16; ring += 32) {
            for (int step = 0; water == null && step < 16; step++) {
                int x = spawn.getX() + (int) Math.round(Math.cos(step * Math.PI / 8) * ring);
                int z = spawn.getZ() + (int) Math.round(Math.sin(step * Math.PI / 8) * ring);
                if (generator.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, level, randomState) < sea - 1) {
                    water = nearbyWater(level, new BlockPos(x, sea, z), sea);
                }
            }
        }
        if (water == null) {
            water = digClayPit(level, spawn.offset(Math.min(48, radius / 3), 0, 0));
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
