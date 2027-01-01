package com.trtr.water;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.trtr.process.AirTemperature;
import com.trtr.process.Drainage;
import com.trtr.rockbreak.RockBreak;
import com.trtr.water.WaterData.Pond;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;

/**
 * 眼前这片水是什么：沿着连通的水找过去，碰到河、海就是活水，否则是一潭死水，有几格算几格。
 * 也管死水的进出：取够一格就少一格水，放够一格就多一格水，都从最高最远的地方少起、从最低的地方涨起。
 */
final class Standing {
    /** 找一片水最多看这么多格：再大的湖也只当有这么多水，抽掉一截再重新数。 */
    private static final int WATER_LIMIT = 16384;
    /** 放出去的水漫开这么多格、这么远还没碰到围堰，就是淌走了。 */
    private static final int BASIN_LIMIT = 32768;
    /** 一条渠通不通河，沿着它找这么多格水。 */
    private static final int FED_LIMIT = 4096;
    private static final int BASIN_RANGE = 96;
    private static final int CACHE_TICKS = 100;
    private static final int OPEN_CACHE_TICKS = 600;
    /** 池壁每格天然的土石每秒渗进来多少，mB：合现实 3×10⁻⁵ m/s，中砂的渗透系数。 */
    private static final double SEEP_MB_PER_FACE = 2;
    /** 离天然地面这么多格以内的池塘和井收得到浅层的地下水；再深的归矿井渗水管（mineworks.MineDrainage）。 */
    private static final int SHALLOW = 12;
    /** 满着的池子攒得下几秒的来水。 */
    private static final double SPILL_SECONDS = 10;

    enum Kind { POND, RIVER, SEA }

    /** 一片水。活水的 cell 是河账上的那一段；死水的 cell 是来水出自哪一格，pond 是它自己的账。sources 由低到高、由近到远，从末尾取起。 */
    static final class Body {
        final Kind kind;
        final long cell;
        final Pond pond;
        final BlockPos touched;
        final List<BlockPos> sources;
        /** 水面所在的那一格的 y。 */
        final int top;
        final int columns;
        final double inflow;
        final long at;

        private Body(Kind kind, long cell, Pond pond, BlockPos touched, List<BlockPos> sources, int columns, double inflow, long at) {
            this.kind = kind;
            this.cell = cell;
            this.pond = pond;
            this.touched = touched;
            this.sources = sources;
            this.top = sources.isEmpty() ? touched.getY() : sources.getLast().getY();
            this.columns = columns;
            this.inflow = inflow;
            this.at = at;
        }

        double volumeMb() {
            return sources.size() * 1000.0;
        }

        double depth() {
            return columns == 0 ? 1 : sources.size() / (double) columns;
        }
    }

    enum Where { CLOSED, RUNNING, AWAY }

    /**
     * 放出去的水到哪里：先填 free 里围着的低处（由高到低排，从末尾填起）；填满了漫出去，
     * over 说漫到哪：河里、淌走了（都记在 reach 上），或者哪也去不了（四面围死）。landing 是水落到的那一格。
     */
    record Basin(Where over, BlockPos landing, long reach, List<BlockPos> free, long until) {}

    private static final class Cache {
        final Long2ObjectOpenHashMap<Body> bodies = new Long2ObjectOpenHashMap<>();
        final Long2ObjectOpenHashMap<Basin> basins = new Long2ObjectOpenHashMap<>();
        final Long2IntOpenHashMap surfaces = new Long2IntOpenHashMap();
        /** 问过的水：通着河海的、是死水的。 */
        final LongOpenHashSet fed = new LongOpenHashSet();
        final LongOpenHashSet still = new LongOpenHashSet();
        long knownAt = Long.MIN_VALUE / 2;
    }

    private static final Map<ServerLevel, Cache> CACHES = new WeakHashMap<>();

    private static Cache cache(ServerLevel level) {
        return CACHES.computeIfAbsent(level, key -> {
            Cache cache = new Cache();
            cache.surfaces.defaultReturnValue(Integer.MIN_VALUE);
            return cache;
        });
    }

    /** 水变了样、不想等几秒时（改了水槽，测试）：重新看。 */
    static void recheck(ServerLevel level) {
        Cache cache = cache(level);
        cache.bodies.clear();
        cache.basins.clear();
        cache.knownAt = Long.MIN_VALUE / 2;
    }

    /** 一格里的泉和井在河账上用的名字。方块坐标的编号不会是这样的负数。 */
    static long pondKey(long cell) {
        return Long.MIN_VALUE | cell ^ 0x5A5A_5A5AL;
    }

    static long cellOf(BlockPos pos) {
        return ChunkPos.asLong(pos);
    }

    static boolean isWater(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getFluidState(pos).is(FluidTags.WATER);
    }

    // ---- 活水

    /** pos 这格水是不是河水、海水：群系是河、海、海滩，低于水面，而且从这里往上一直是水。别的都返回 null。 */
    static Kind living(ServerLevel level, WaterData data, BlockPos pos) {
        if (data.rivers.laidAt(pos)) return Kind.RIVER;
        int sea = level.getSeaLevel();
        if (pos.getY() >= sea) return null;
        var biome = level.getBiome(pos);
        Kind kind = biome.is(BiomeTags.IS_RIVER) ? Kind.RIVER
                : biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_BEACH) ? Kind.SEA : null;
        if (kind == null) return null;
        BlockPos.MutableBlockPos cursor = pos.mutable();
        for (int y = pos.getY(); y < sea; y++) {
            BlockState state = level.getBlockState(cursor.setY(y));
            if (!state.getFluidState().is(FluidTags.WATER) && !state.is(BlockTags.ICE)) return null;
        }
        return kind;
    }

    /**
     * 给液体自己续水的那条原版规则用：只有河、海和通着河海的水能续。水一流动就要问许多格，
     * 所以找过一遍的整片水一起记几秒，不一格一格重新找。
     */
    static boolean replenishes(ServerLevel level, BlockPos pos) {
        Cache cache = cache(level);
        long now = level.getGameTime();
        if (now < cache.knownAt || now >= cache.knownAt + CACHE_TICKS) {
            cache.fed.clear();
            cache.still.clear();
            cache.knownAt = now;
        }
        if (cache.fed.contains(pos.asLong())) return true;
        if (cache.still.contains(pos.asLong())) return false;
        WaterData data = WaterData.get(level);
        LongOpenHashSet seen = new LongOpenHashSet();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        queue.add(pos.immutable());
        seen.add(pos.asLong());
        boolean fed = false;
        while (!queue.isEmpty() && !fed && seen.size() < FED_LIMIT) {
            BlockPos cell = queue.poll();
            fed = living(level, data, cell) != null || cache.fed.contains(cell.asLong());
            for (Direction side : Direction.values()) {
                BlockPos next = cell.relative(side);
                if (!seen.contains(next.asLong()) && isWater(level, next)) {
                    seen.add(next.asLong());
                    queue.add(next);
                }
            }
        }
        (fed ? cache.fed : cache.still).addAll(seen);
        return fed;
    }

    // ---- 这片水有多大

    /** start 这格水连着的那片水：只算不低于它的，低处的水流不上来。不是水返回 null。 */
    static Body find(ServerLevel level, WaterData data, BlockPos start) {
        if (!isWater(level, start)) return null;
        Cache cache = cache(level);
        long now = level.getGameTime();
        Body known = cache.bodies.get(start.asLong());
        if (known != null && now >= known.at && now < known.at + CACHE_TICKS
                && (known.kind != Kind.POND || known.sources.isEmpty() || level.getFluidState(known.sources.getLast()).isSource())) {
            return known;
        }
        if (cache.bodies.size() > 4096) cache.bodies.values().removeIf(body -> now >= body.at + CACHE_TICKS);
        Body found = search(level, data, start.immutable(), known == null ? null : known.pond, now);
        cache.bodies.put(start.asLong(), found);
        return found;
    }

    private static Body search(ServerLevel level, WaterData data, BlockPos start, Pond before, long now) {
        LongOpenHashSet seen = new LongOpenHashSet();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        List<BlockPos> sources = new ArrayList<>();
        Long2IntOpenHashMap near = new Long2IntOpenHashMap(); // chunk -> 1 a river may be here, 2 none is
        LongOpenHashSet columns = new LongOpenHashSet();
        queue.add(start);
        seen.add(start.asLong());
        int faces = 0;
        while (!queue.isEmpty() && seen.size() < WATER_LIMIT) {
            BlockPos cell = queue.poll();
            long chunk = cellOf(cell);
            int living = near.get(chunk);
            if (living == 0) {
                living = data.rivers.maybeNear(cell.getX() >> 4, cell.getZ() >> 4) || data.rivers.laidAt(cell) ? 1 : 2;
                near.put(chunk, living);
            }
            if (living == 1 || data.rivers.laidAt(cell)) {
                Kind kind = living(level, data, cell);
                if (kind != null) {
                    return new Body(kind, kind == Kind.SEA ? chunk : data.rivers.reachAt(cell), null, cell, List.of(), 0, 0, now);
                }
            }
            if (level.getFluidState(cell).isSource()) {
                sources.add(cell);
                columns.add(BlockPos.asLong(cell.getX(), 0, cell.getZ()));
            }
            for (Direction side : Direction.values()) {
                BlockPos next = cell.relative(side);
                if (next.getY() < start.getY() || seen.contains(next.asLong()) || !level.isLoaded(next)) continue;
                if (level.getFluidState(next).is(FluidTags.WATER)) {
                    seen.add(next.asLong());
                    queue.add(next);
                } else if (ground(level.getBlockState(next))) {
                    faces++;
                }
            }
        }
        sources.sort(Comparator.<BlockPos>comparingInt(BlockPos::getY).thenComparingDouble(pos -> pos.distSqr(start)));
        long cell = cellOf(start);
        double inflow = 0;
        boolean shallow = shallow(level, start);
        if (shallow) inflow = Math.min(faces * SEEP_MB_PER_FACE, localRunoffMb(level, start) * data.rivers.weather);
        for (BlockPos source : sources) {
            double registered = data.springs.get(source.asLong());
            if (registered > 0) {
                inflow += registered;
                cell = cellOf(source);
            } else if (shallow && sources.size() <= 4 && spring(level, source)) {
                inflow = Math.max(inflow, data.ledger.flow(cellOf(source), pondKey(cellOf(source)), now));
                cell = cellOf(source);
            }
        }
        return new Body(Kind.POND, cell, account(data, start, seen, before, inflow, now), start, sources, columns.size(), inflow, now);
    }

    /**
     * 这潭水的账：一潭水只有一本。两处原来分开、后来连通的并成一本；记账的那一格抽干了，就挪到现在取水的地方。
     * 一潭水分成两潭时，账跟着还在取水的那一潭。
     */
    private static Pond account(WaterData data, BlockPos start, LongOpenHashSet seen, Pond before, double inflow, long now) {
        Pond pond = null;
        for (Pond known : List.copyOf(data.ponds.values())) {
            if (known != before && !seen.contains(known.key)) continue;
            if (pond == null) {
                pond = known;
            } else {
                pond.debt += known.debt;
                pond.stored += known.stored;
                pond.missing += known.missing;
                data.ponds.remove(known.key);
                data.pools.move(known.key, pond.key, now);
            }
        }
        if (pond == null) {
            pond = new Pond();
            pond.key = start.asLong();
            pond.at = now;
            pond.inflow = inflow;
            pond.spill = inflow * SPILL_SECONDS;
            data.ponds.put(pond.key, pond);
        } else if (!seen.contains(pond.key)) {
            data.ponds.remove(pond.key);
            data.pools.move(pond.key, start.asLong(), now);
            pond.key = start.asLong();
            data.ponds.put(pond.key, pond);
        }
        return pond;
    }

    /** 天然的土和石头：地下水渗得过来。砌的、铺的不算。 */
    private static boolean ground(BlockState state) {
        return state.is(BlockTags.DIRT) || state.is(BlockTags.SAND) || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(Blocks.GRAVEL)
                || state.is(Blocks.CLAY) || state.is(BlockTags.TERRACOTTA) || RockBreak.isNaturalRock(state);
    }

    /** 在天然地面以下不深的地方。天然地面问世界生成器，玩家后来堆的山不算。 */
    private static boolean shallow(ServerLevel level, BlockPos pos) {
        Cache cache = cache(level);
        long column = BlockPos.asLong(pos.getX(), 0, pos.getZ());
        int surface = cache.surfaces.get(column);
        if (surface == Integer.MIN_VALUE) {
            if (cache.surfaces.size() > 8192) cache.surfaces.clear();
            surface = level.getChunkSource().getGenerator().getBaseHeight(pos.getX(), pos.getZ(), Heightmap.Types.OCEAN_FLOOR_WG,
                    level, level.getChunkSource().randomState());
            cache.surfaces.put(column, surface);
        }
        return pos.getY() < surface && pos.getY() >= surface - SHALLOW;
    }

    private static double localRunoffMb(ServerLevel level, BlockPos pos) {
        var climate = level.getBiome(pos).value().getModifiedClimateSettings();
        return Drainage.runoffMb(Drainage.runoffMm(AirTemperature.meanK(climate.temperature()), climate.downfall()));
    }

    /** 山腰上从石缝里冒出来的一股：上下和两侧都是岩土，只有一面敞着。山体里的水在这里出头，这一带的径流都从它走。 */
    private static boolean spring(ServerLevel level, BlockPos pos) {
        if (pos.getY() < level.getSeaLevel() || !ground(level.getBlockState(pos.above())) || !ground(level.getBlockState(pos.below()))) return false;
        int walls = 0;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (ground(level.getBlockState(pos.relative(side)))) walls++;
        }
        return walls == 3;
    }

    // ---- 从死水里取

    /** 结算这潭死水的来水，返回它的账。 */
    static Pond pond(ServerLevel level, WaterData data, Body body) {
        long now = level.getGameTime();
        accrue(body.pond, now);
        body.pond.inflow = body.inflow;
        data.pools.renew(body.pond.key, body.sources.isEmpty() ? 0 : body.inflow / body.volumeMb(), body.depth(), now);
        return body.pond;
    }

    /** 来水：先还零头，再攒着等补方块（{@link #refill}），池子满着就只留得住几秒的。 */
    private static void accrue(Pond pond, long now) {
        double water = now <= pond.at ? 0 : pond.inflow * (now - pond.at) / 20;
        pond.at = now;
        double repaid = Math.min(water, pond.debt);
        pond.debt -= repaid;
        water -= repaid;
        double kept = Math.min(water, Math.max(0, pond.missing * 1000.0 - pond.stored));
        pond.stored += kept;
        pond.spill = Math.min(pond.inflow * SPILL_SECONDS, pond.spill + water - kept);
    }

    static double available(Body body, Pond pond) {
        return Math.max(0, body.sources.size() * 1000.0 - pond.debt) + pond.spill;
    }

    /** who 这一秒要从这潭水里用 wanted，返回给它留下的：别人这一秒先说好的不能再给。 */
    static double claim(ServerLevel level, WaterData data, Body body, double wanted, long who) {
        long now = level.getGameTime();
        Pond pond = pond(level, data, body);
        pond.claims.values().removeIf(claim -> now < claim.at() || now >= claim.at() + 20);
        double others = 0;
        for (var claim : pond.claims.long2ObjectEntrySet()) {
            if (claim.getLongKey() != who) others += claim.getValue().amount();
        }
        double granted = Math.max(0, Math.min(wanted, available(body, pond) - others));
        pond.claims.put(who, new Pond.Claim(granted, now));
        return granted;
    }

    /** 真的取走 milliBuckets，返回取到的。 */
    static double take(ServerLevel level, WaterData data, Body body, double milliBuckets) {
        Pond pond = pond(level, data, body);
        double taken = Math.min(milliBuckets, available(body, pond));
        if (taken <= 0) return 0;
        double running = Math.min(pond.spill, taken);
        pond.spill -= running;
        pond.debt += taken - running;
        while (pond.debt >= 1000 - 1e-6) {
            BlockPos lost = null;
            while (lost == null && !body.sources.isEmpty()) {
                BlockPos last = body.sources.removeLast();
                if (level.isLoaded(last) && level.getFluidState(last).is(FluidTags.WATER) && level.getFluidState(last).isSource()) lost = last;
            }
            if (lost == null) {
                // Somebody else emptied it since we looked.
                taken -= pond.debt;
                pond.debt = 0;
                break;
            }
            if (pond.missing == 0) pond.anchor = lost;
            pond.missing++;
            pond.debt -= 1000;
            dry(level, lost);
        }
        pond.debt = Math.max(0, pond.debt);
        data.setDirty();
        return Math.max(0, taken);
    }

    private static void dry(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        level.setBlock(pos, state.hasProperty(BlockStateProperties.WATERLOGGED) ? state.setValue(BlockStateProperties.WATERLOGGED, false)
                : Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
    }

    // ---- 往外放

    private static boolean passable(ServerLevel level, BlockPos pos, BlockState state) {
        return state.isAir() || state.getFluidState().is(FluidTags.WATER)
                || state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty();
    }

    private static boolean canFill(BlockState state) {
        return (state.isAir() || state.canBeReplaced()) && !state.getFluidState().isSource();
    }

    /** 从 pos 放出去的水会到哪里。先往下掉，落到底漫开，一层一层涨，涨到能流出去的那一层为止，最高涨到 pos。pos 被堵着就哪里也去不了。 */
    static Basin basin(ServerLevel level, WaterData data, BlockPos pos) {
        Cache cache = cache(level);
        long now = level.getGameTime();
        Basin known = cache.basins.get(pos.asLong());
        if (known != null && now < known.until && (known.over != Where.CLOSED || !known.free.isEmpty())) return known;
        if (cache.basins.size() > 1024) cache.basins.values().removeIf(basin -> now >= basin.until);
        Basin found = flood(level, data, pos.immutable(), now);
        cache.basins.put(pos.asLong(), found);
        return found;
    }

    private static Basin flood(ServerLevel level, WaterData data, BlockPos pos, long now) {
        if (!level.isLoaded(pos) || !passable(level, pos, level.getBlockState(pos))) {
            return new Basin(Where.CLOSED, pos, cellOf(pos), new ArrayList<>(), now + CACHE_TICKS);
        }
        BlockPos.MutableBlockPos fall = pos.mutable();
        while (!level.isOutsideBuildHeight(fall.getY() - 1)) {
            if (level.getFluidState(fall).isSource()) break;
            BlockPos below = fall.below();
            if (!passable(level, below, level.getBlockState(below))) break;
            fall.move(Direction.DOWN);
        }
        BlockPos landing = fall.immutable();
        LongOpenHashSet seen = new LongOpenHashSet();
        List<BlockPos> free = new ArrayList<>();
        List<BlockPos> seeds = List.of(landing);
        seen.add(landing.asLong());
        Where over = Where.CLOSED;
        long reach = cellOf(landing);
        for (int height = landing.getY(); height <= pos.getY() && over == Where.CLOSED && !seeds.isEmpty(); height++) {
            ArrayDeque<BlockPos> queue = new ArrayDeque<>(seeds);
            seeds = new ArrayList<>();
            List<BlockPos> layer = new ArrayList<>();
            while (!queue.isEmpty()) {
                // Last in, first out: on open ground this runs straight for the edge instead of searching the whole field.
                BlockPos cell = queue.pollLast();
                BlockState state = level.getBlockState(cell);
                if (state.getFluidState().is(FluidTags.WATER)) {
                    Kind kind = living(level, data, cell);
                    if (kind != null) {
                        over = Where.RUNNING;
                        reach = kind == Kind.SEA ? cellOf(cell) : data.rivers.reachAt(cell);
                        break;
                    }
                }
                if (canFill(state)) layer.add(cell);
                boolean out = false;
                for (Direction side : Direction.values()) {
                    BlockPos next = cell.relative(side);
                    if (next.getY() > height + 1 || seen.contains(next.asLong()) || level.isOutsideBuildHeight(next)) continue;
                    if (!level.isLoaded(next) || seen.size() >= BASIN_LIMIT || Math.abs(next.getX() - pos.getX()) > BASIN_RANGE
                            || Math.abs(next.getZ() - pos.getZ()) > BASIN_RANGE) {
                        out = next.getY() <= height;
                        if (out) break;
                        continue;
                    }
                    if (!passable(level, next, level.getBlockState(next))) continue;
                    seen.add(next.asLong());
                    if (next.getY() > height) seeds.add(next); else queue.add(next);
                }
                if (out) {
                    over = Where.AWAY;
                    break;
                }
            }
            if (over == Where.CLOSED) free.addAll(layer); // water this high stays; one level up it may not
        }
        free.sort(Comparator.<BlockPos>comparingInt(cell -> -cell.getY()).thenComparingDouble(cell -> -cell.distSqr(landing)));
        return new Basin(over, landing, reach, free, now + (over == Where.AWAY && free.isEmpty() ? OPEN_CACHE_TICKS : CACHE_TICKS));
    }

    /** 围着的低处还放得下多少，mB。 */
    static double room(WaterData data, Basin basin) {
        return Math.max(0, basin.free.size() * 1000.0 - data.poured.get(basin.landing.asLong()));
    }

    /** 放进围着的低处，返回放进去的。不够一格的先记着。 */
    static double give(ServerLevel level, WaterData data, Basin basin, double milliBuckets) {
        double given = Math.min(milliBuckets, room(data, basin));
        if (given <= 0) return 0;
        long key = basin.landing.asLong();
        double left = fill(level, basin, data.poured.get(key) + given);
        if (left > 1e-6) data.poured.put(key, left); else data.poured.remove(key);
        data.setDirty();
        return given;
    }

    /** 从最低的地方起，攒够一格就放一格水。返回剩下的零头。 */
    private static double fill(ServerLevel level, Basin basin, double milliBuckets) {
        while (milliBuckets >= 1000 - 1e-6 && !basin.free.isEmpty()) {
            BlockPos lowest = basin.free.removeLast();
            if (!level.isLoaded(lowest) || !canFill(level.getBlockState(lowest))) continue;
            level.setBlock(lowest, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
            milliBuckets = Math.max(0, milliBuckets - 1000);
        }
        return milliBuckets;
    }

    /** 每秒一次：有来水的池子把抽走的那几格补回来。人走开的时候欠下的，回来一次补上。 */
    static void refill(ServerLevel level, WaterData data) {
        long now = level.getGameTime();
        for (Pond pond : List.copyOf(data.ponds.values())) {
            if (pond.idle() && now > pond.at + 1200 && data.pools.empty(pond.key, now)) {
                data.ponds.remove(pond.key);
                continue;
            }
            if (pond.missing == 0 || pond.inflow <= 0 || !level.isLoaded(pond.anchor)) continue;
            accrue(pond, now);
            if (pond.stored < 1000 - 1e-6) continue;
            Basin basin = basin(level, data, pond.anchor);
            int before = basin.free.size();
            pond.stored = fill(level, basin, pond.stored);
            pond.missing = basin.free.isEmpty() ? 0 : Math.max(0, pond.missing - before + basin.free.size());
            if (pond.missing == 0) pond.stored = 0; // full to the brim: the rest runs over
            data.setDirty();
        }
    }

    private Standing() {}
}
