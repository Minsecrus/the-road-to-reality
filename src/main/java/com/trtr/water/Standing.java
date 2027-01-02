package com.trtr.water;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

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
    /** 水面比地下水面高出不到一格就算平着：高过一整格才往下渗，差半格以内就不再往上涨。 */
    private static final double LEVEL_WITH = 1, BRIM = 0.5;
    /** 一回最多渗掉这么多格，免得一座湖一下子少一层。 */
    private static final int SINKS_AT_ONCE = 256;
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
        /** 这潭水在哪处坑道里（{@link Waters.Seep}）；不在是 null。 */
        final Waters.Seep seep;

        private Body(Kind kind, long cell, Pond pond, BlockPos touched, List<BlockPos> sources, int columns, double inflow, Waters.Seep seep, long at) {
            this.kind = kind;
            this.cell = cell;
            this.pond = pond;
            this.touched = touched;
            this.sources = sources;
            this.top = sources.isEmpty() ? touched.getY() : sources.getLast().getY();
            this.columns = columns;
            this.inflow = inflow;
            this.seep = seep;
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
    record Basin(Where over, BlockPos landing, long reach, List<BlockPos> free, int top, long until) {}

    private static final class Cache {
        final Long2ObjectOpenHashMap<Body> bodies = new Long2ObjectOpenHashMap<>();
        final Long2ObjectOpenHashMap<Basin> basins = new Long2ObjectOpenHashMap<>();
        final Long2ObjectOpenHashMap<Basin> pits = new Long2ObjectOpenHashMap<>();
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
        cache.pits.clear();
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
        if (data.dams.holding(pos) != null) return Kind.RIVER;
        if (data.rivers.laidAt(pos)) return data.rivers.laidSea(pos) ? Kind.SEA : Kind.RIVER;
        FloodPlain.Sheet flood = data.floods.holds(pos) ? data.floods.at(pos) : null;
        if (flood != null) return flood.sea ? Kind.SEA : Kind.RIVER;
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
        double conductance = 0;
        while (!queue.isEmpty() && seen.size() < WATER_LIMIT) {
            BlockPos cell = queue.poll();
            long chunk = cellOf(cell);
            int living = near.get(chunk);
            if (living == 0) {
                living = data.rivers.maybeNear(cell.getX() >> 4, cell.getZ() >> 4) || data.rivers.laidAt(cell) || !data.dams.dams.isEmpty() || !data.floods.sheets.isEmpty() ? 1 : 2;
                near.put(chunk, living);
            }
            if (living == 1 || data.rivers.laidAt(cell)) {
                Kind kind = living(level, data, cell);
                if (kind != null) {
                    return new Body(kind, data.floods.holds(cell) ? data.floods.at(cell).reach : kind == Kind.SEA && !data.rivers.laidAt(cell) ? chunk : data.dams.reachAt(data.rivers, cell), null, cell, List.of(), 0, 0, null, now);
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
                } else {
                    conductance += data.ground.face(next, level.getBlockState(next));
                }
            }
        }
        // What lies deeper than the intake cannot be drawn from here, but it is the same water, with the same book and the same seepage.
        List<BlockPos> deeper = new ArrayList<>();
        int area = columns.size();
        for (BlockPos source : sources) if (source.getY() == start.getY()) queue.add(source);
        while (!queue.isEmpty() && seen.size() < WATER_LIMIT) {
            BlockPos cell = queue.poll();
            for (Direction side : Direction.values()) {
                BlockPos next = cell.relative(side);
                if (next.getY() >= start.getY() || seen.contains(next.asLong()) || !level.isLoaded(next)) continue;
                FluidState fluid = level.getFluidState(next);
                if (fluid.is(FluidTags.WATER) && fluid.isSource()) {
                    seen.add(next.asLong());
                    queue.add(next);
                    deeper.add(next);
                    columns.add(BlockPos.asLong(next.getX(), 0, next.getZ()));
                } else if (!fluid.is(FluidTags.WATER)) {
                    conductance += data.ground.face(next, level.getBlockState(next));
                }
            }
        }
        sources.sort(Comparator.<BlockPos>comparingInt(BlockPos::getY).thenComparingDouble(pos -> pos.distSqr(start)));
        long cell = cellOf(start);
        double springs = 0;
        for (BlockPos source : deeper) springs += data.springs.get(source.asLong());
        Waters.Seep seep = null;
        for (BlockPos source : sources) {
            if (seep == null) seep = Waters.seepAt(level, source);
            double registered = data.springs.get(source.asLong());
            if (registered > 0) {
                springs += registered;
                cell = cellOf(source);
            } else if (sources.size() <= 4 && spring(level, source)) {
                springs = Math.max(springs, data.ledger.flow(cellOf(source), pondKey(cellOf(source)), now));
                cell = cellOf(source);
            }
        }
        double surface = (sources.isEmpty() ? start : sources.getLast()).getY() + 1;
        double yield = seep != null ? 0 : com.trtr.process.Aquifer.wellYield(conductance, columns.size(), data.ground.ground(cellOf(start)));
        double inflow = springs + yield * Math.max(0, data.ground.table(start) - surface);
        Pond pond = account(data, start, seen, before, inflow, now);
        accrue(data, pond, now);
        pond.springs = springs;
        pond.yield = yield;
        pond.inflow = inflow;
        return new Body(Kind.POND, cell, pond, start, sources, area, seep == null ? inflow : springs + seep.rate(), seep, now);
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
                pond.extra += known.extra;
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
            rekey(data, pond, start.asLong(), now);
        }
        return pond;
    }

    /** 记账的那一格干了，挪到这潭水别的一格上，不然下回就认不出是同一潭。 */
    private static void rekey(WaterData data, Pond pond, long key, long now) {
        data.ponds.remove(pond.key);
        data.pools.move(pond.key, key, now);
        pond.key = key;
        data.ponds.put(key, pond);
    }

    /** 泉从这么深以内的山坡里出来，格。 */
    private static final int SPRING_DEPTH = 12;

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
        return pos.getY() < surface && pos.getY() >= surface - SPRING_DEPTH;
    }

    /** 山腰上从石缝里冒出来的一股：上下和两侧都是岩土，只有一面敞着。山体里的水在这里出头，这一带的径流都从它走。 */
    private static boolean spring(ServerLevel level, BlockPos pos) {
        if (pos.getY() < level.getSeaLevel() || !Groundwater.porous(level.getBlockState(pos.above())) || !Groundwater.porous(level.getBlockState(pos.below()))
                || !shallow(level, pos)) return false;
        int walls = 0;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (Groundwater.porous(level.getBlockState(pos.relative(side)))) walls++;
        }
        return walls == 3;
    }

    // ---- 从死水里取

    /** 结算这潭死水的来水，返回它的账。 */
    static Pond pond(ServerLevel level, WaterData data, Body body) {
        long now = level.getGameTime();
        long before = body.pond.at;
        accrue(data, body.pond, now);
        sink(level, data, body, Math.max(0, now - before) / 20.0);
        data.pools.renew(body.pond.key, body.sources.isEmpty() ? 0 : body.inflow / body.volumeMb(), body.depth(), now);
        return body.pond;
    }

    /** 来水：先还零头，再攒着等补方块（{@link #refill}），池子满着就只留得住几秒的。 */
    private static void accrue(WaterData data, Pond pond, long now) {
        double water = now <= pond.at ? 0 : pond.inflow * (now - pond.at) / 20;
        double came = water;
        pond.at = now;
        double repaid = Math.min(water, pond.debt);
        pond.debt -= repaid;
        water -= repaid;
        double kept = Math.min(water, Math.max(0, pond.missing * 1000.0 - pond.stored));
        pond.stored += kept;
        data.ground.aquifer.take(cellOf(BlockPos.of(pond.key)), (came - water + kept) * pond.seeping());
        pond.spill = Math.min(pond.inflow * SPILL_SECONDS, pond.spill + water - kept);
    }

    /** 附近的地下水被抽低了：本来和它平着的水面跟着往下渗。架在高处、本来就和地下水不相干的池子不渗。 */
    private static void sink(ServerLevel level, WaterData data, Body body, double seconds) {
        Pond pond = body.pond;
        if (pond.yield <= 0 || seconds <= 0 || body.sources.isEmpty() || data.ground.aquifer.isEmpty()) return;
        int top = body.sources.getLast().getY() + 1;
        double table = data.ground.table(body.touched);
        if (top <= table + LEVEL_WITH || top > data.ground.natural(body.touched) + LEVEL_WITH) return;
        double lost = Math.min(SINKS_AT_ONCE * 1000.0, pond.yield * (top - table) * seconds);
        int above = 0;
        for (int i = body.sources.size() - 1; i >= 0 && body.sources.get(i).getY() + 1 > table + LEVEL_WITH; i--) above++;
        lost = Math.min(lost, above * 1000.0 - pond.debt);
        if (lost <= 0) return;
        pond.debt += lost;
        lower(level, data, body, pond);
        data.ground.aquifer.take(cellOf(body.touched), -lost);
        data.setDirty();
    }

    /** keep：抽水的设备把池底那一格留着当吸水坑，来多少抽多少；拿桶舀的舀得走。 */
    private static double available(Body body, Pond pond, boolean keep) {
        boolean seeping = body.seep != null ? body.seep.rate() > 0 : pond.seeping() > 0;
        double blocks = body.sources.size() * 1000.0 + pond.extra - pond.debt - (keep && seeping ? 1000 : 0);
        return Math.max(0, blocks) + pond.spill + (body.seep == null ? 0 : body.seep.waiting());
    }

    static double available(Body body, Pond pond) {
        return available(body, pond, false);
    }

    /** who 这一秒要从这潭水里用 wanted，返回给它留下的：别人这一秒先说好的不能再给。 */
    static double claim(ServerLevel level, WaterData data, Body body, double wanted, long who) {
        double granted = Math.max(0, Math.min(wanted, free(level, data, body, who)));
        body.pond.claims.put(who, new Pond.Claim(granted, level.getGameTime()));
        return granted;
    }

    /** who 这一秒还能用多少：别人先说好的不算在内。 */
    static double free(ServerLevel level, WaterData data, Body body, long who) {
        long now = level.getGameTime();
        Pond pond = pond(level, data, body);
        pond.claims.values().removeIf(claim -> now < claim.at() || now >= claim.at() + 20);
        double others = 0;
        for (var claim : pond.claims.long2ObjectEntrySet()) {
            if (claim.getLongKey() != who) others += claim.getValue().amount();
        }
        return Math.max(0, available(body, pond, who != body.touched.asLong()) - others);
    }

    /** 满着的池子这 seconds 秒里流进来又流走的水，能用上的有多少，最多要 wanted。 */
    static double came(WaterData data, Body body, double wanted, double seconds) {
        if (body.pond.missing > 0 || body.pond.inflow <= 0) return 0;
        double came = Math.min(wanted, body.pond.inflow * seconds);
        data.ground.aquifer.take(cellOf(body.touched), came * body.pond.seeping());
        return came;
    }

    /** 真的取走 milliBuckets，返回取到的。 */
    static double take(ServerLevel level, WaterData data, Body body, double milliBuckets) {
        Pond pond = pond(level, data, body);
        double taken = Math.min(milliBuckets, available(body, pond));
        if (taken <= 0) return 0;
        double running = Math.min(pond.spill, taken);
        pond.spill -= running;
        data.ground.aquifer.take(cellOf(body.touched), running * pond.seeping());
        if (body.seep != null) {
            double waiting = Math.min(body.seep.waiting(), taken - running);
            body.seep.taken(waiting, taken);
            running += waiting;
        }
        double loose = Math.min(pond.extra, taken - running);
        pond.extra -= loose;
        pond.debt += taken - running - loose;
        taken -= lower(level, data, body, pond);
        data.setDirty();
        return Math.max(0, taken);
    }

    /** 欠够一格就少一格水，从最高最远的起。返回找不到水来扣的那一份。 */
    private static double lower(ServerLevel level, WaterData data, Body body, Pond pond) {
        double missed = 0;
        while (pond.debt >= 1000 - 1e-6) {
            BlockPos lost = null;
            while (lost == null && !body.sources.isEmpty()) {
                BlockPos last = body.sources.removeLast();
                if (level.isLoaded(last) && level.getFluidState(last).is(FluidTags.WATER) && level.getFluidState(last).isSource()) lost = last;
            }
            if (lost == null) {
                // Somebody else emptied it since we looked.
                missed = pond.debt;
                pond.debt = 0;
                break;
            }
            if (body.seep == null) { // a working fills itself
                if (pond.missing == 0) pond.anchor = lost;
                pond.missing++;
            }
            pond.debt -= 1000;
            dry(level, lost);
            if (lost.asLong() == pond.key && !body.sources.isEmpty()) rekey(data, pond, body.sources.getFirst().asLong(), level.getGameTime());
        }
        pond.debt = Math.max(0, pond.debt);
        return missed;
    }

    private static void dry(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        level.setBlock(pos, state.hasProperty(BlockStateProperties.WATERLOGGED) ? state.setValue(BlockStateProperties.WATERLOGGED, false)
                : Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
    }

    // ---- 往外放

    static boolean passable(ServerLevel level, BlockPos pos, BlockState state) {
        return state.isAir() || state.getFluidState().is(FluidTags.WATER)
                || state.getFluidState().isEmpty() && state.getCollisionShape(level, pos).isEmpty();
    }

    static boolean canFill(BlockState state) {
        return (state.isAir() || state.canBeReplaced()) && !state.getFluidState().isSource();
    }

    /** 从 pos 放出去的水会到哪里。先往下掉，落到底漫开，一层一层涨，涨到能流出去的那一层为止，最高涨到 pos。pos 被堵着就哪里也去不了。 */
    static Basin basin(ServerLevel level, WaterData data, BlockPos pos) {
        Cache cache = cache(level);
        long now = level.getGameTime();
        Basin known = cache.basins.get(pos.asLong());
        if (known != null && now < known.until && (known.over != Where.CLOSED || !known.free.isEmpty())) return known;
        if (cache.basins.size() > 1024) cache.basins.values().removeIf(basin -> now >= basin.until);
        Basin found = flood(level, data, pos.immutable(), pos.getY(), false, now);
        cache.basins.put(pos.asLong(), found);
        return found;
    }

    /** 坑道里的水从 lowest 起最高涨到 top 那一层；地下看不到头的地方当作死巷，露了天还看不到头的才是流走了。 */
    static Basin pit(ServerLevel level, WaterData data, BlockPos lowest, int top) {
        Cache cache = cache(level);
        long now = level.getGameTime();
        Basin known = cache.pits.get(lowest.asLong());
        if (known != null && known.top == top && now < known.until && (known.over != Where.CLOSED || !known.free.isEmpty())) return known;
        if (cache.pits.size() > 1024) cache.pits.values().removeIf(basin -> now >= basin.until);
        Basin found = flood(level, data, lowest.immutable(), top, true, now);
        cache.pits.put(lowest.asLong(), found);
        return found;
    }

    /** 水落在平地上先往近处的低处淌，和原版的水一样找四格。pos 这一层四格以内底下空着的那一格；没有返回 null。 */
    private static BlockPos hole(ServerLevel level, BlockPos pos) {
        if (level.getFluidState(pos).isSource()) return null;
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        LongOpenHashSet seen = new LongOpenHashSet();
        queue.add(pos);
        seen.add(pos.asLong());
        while (!queue.isEmpty()) {
            BlockPos cell = queue.poll();
            BlockPos below = cell.below();
            if (!cell.equals(pos) && level.isLoaded(below) && !level.isOutsideBuildHeight(below.getY()) && passable(level, below, level.getBlockState(below))
                    && !level.getFluidState(below).isSource()) return below;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos next = cell.relative(side);
                if (next.distManhattan(pos) <= 4 && level.isLoaded(next) && passable(level, next, level.getBlockState(next)) && seen.add(next.asLong())) queue.add(next);
            }
        }
        return null;
    }

    private static Basin flood(ServerLevel level, WaterData data, BlockPos pos, int top, boolean deep, long now) {
        int range = deep ? 2 * BASIN_RANGE : BASIN_RANGE;
        if (!level.isLoaded(pos) || !passable(level, pos, level.getBlockState(pos))) {
            return new Basin(Where.CLOSED, pos, cellOf(pos), new ArrayList<>(), top, now + CACHE_TICKS);
        }
        BlockPos.MutableBlockPos fall = pos.mutable();
        while (!level.isOutsideBuildHeight(fall.getY() - 1)) {
            if (level.getFluidState(fall).isSource()) break;
            BlockPos below = fall.below();
            if (!passable(level, below, level.getBlockState(below))) break;
            fall.move(Direction.DOWN);
        }
        BlockPos landing = fall.immutable();
        for (BlockPos hole = deep ? null : hole(level, landing); hole != null; hole = hole(level, landing)) {
            fall.set(hole);
            while (passable(level, fall.below(), level.getBlockState(fall.below())) && !level.getFluidState(fall).isSource()
                    && !level.isOutsideBuildHeight(fall.getY() - 1)) fall.move(Direction.DOWN);
            landing = fall.immutable();
        }
        LongOpenHashSet seen = new LongOpenHashSet();
        List<BlockPos> free = new ArrayList<>();
        List<BlockPos> seeds = List.of(landing);
        seen.add(landing.asLong());
        Where over = Where.CLOSED;
        long reach = cellOf(landing);
        for (int height = landing.getY(); height <= top && over == Where.CLOSED && !seeds.isEmpty(); height++) {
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
                        reach = kind == Kind.SEA ? cellOf(cell) : data.dams.reachAt(data.rivers, cell);
                        break;
                    }
                }
                if (canFill(state)) layer.add(cell);
                boolean out = false;
                for (Direction side : Direction.values()) {
                    BlockPos next = cell.relative(side);
                    if (next.getY() > height + 1 || seen.contains(next.asLong()) || level.isOutsideBuildHeight(next)) continue;
                    if (!level.isLoaded(next) || seen.size() >= BASIN_LIMIT || Math.abs(next.getX() - pos.getX()) > range
                            || Math.abs(next.getZ() - pos.getZ()) > range) {
                        out = next.getY() <= height && (!deep || level.canSeeSky(cell));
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
        BlockPos bottom = landing;
        free.sort(Comparator.<BlockPos>comparingInt(cell -> -cell.getY()).thenComparingDouble(cell -> -cell.distSqr(bottom)));
        return new Basin(over, landing, reach, free, top, now + (over == Where.AWAY && free.isEmpty() ? OPEN_CACHE_TICKS : CACHE_TICKS));
    }

    /** 水落进的那潭水的账；落在干地上没有，是 null。 */
    private static Pond into(ServerLevel level, WaterData data, BlockPos landing) {
        Body body = find(level, data, landing);
        return body == null || body.kind != Kind.POND ? null : body.pond;
    }

    /** 围着的低处还放得下多少，mB。 */
    static double room(ServerLevel level, WaterData data, Basin basin) {
        Pond pond = into(level, data, basin.landing);
        return Math.max(0, basin.free.size() * 1000.0 - data.poured.get(basin.landing.asLong()) - (pond == null ? 0 : pond.extra - pond.debt));
    }

    /** 放进围着的低处，返回放进去的。先补上已经取走、还没从方块上扣掉的；不够一格的记着，水是记在那潭水上，干地上记在落水的那一格。 */
    static double give(ServerLevel level, WaterData data, Basin basin, double milliBuckets) {
        double given = Math.min(milliBuckets, room(level, data, basin));
        if (given <= 0) return 0;
        long key = basin.landing.asLong();
        Pond pond = into(level, data, basin.landing);
        double water = given + data.poured.remove(key);
        if (pond != null) {
            water += pond.extra - pond.debt;
            pond.extra = 0;
            pond.debt = Math.max(0, -water);
        }
        double left = water <= 0 ? 0 : fill(level, basin, water);
        if (left > 1e-6) {
            if (pond == null) pond = into(level, data, basin.landing);
            if (pond != null) pond.extra = left; else data.poured.put(key, left);
        }
        data.setDirty();
        return given;
    }

    /** 从最低的地方起，攒够一格就放一格水。返回剩下的零头。 */
    static double fill(ServerLevel level, Basin basin, double milliBuckets) {
        List<BlockPos> risen = new ArrayList<>();
        while (milliBuckets >= 1000 - 1e-6 && !basin.free.isEmpty()) {
            BlockPos lowest = basin.free.removeLast();
            if (!level.isLoaded(lowest) || !canFill(level.getBlockState(lowest))) continue;
            level.setBlock(lowest, Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
            risen.add(lowest);
            milliBuckets = Math.max(0, milliBuckets - 1000);
        }
        lift(level, risen);
        return milliBuckets;
    }

    /** 船吃水这么深，格。原版的船停稳时就是这样。 */
    private static final double DRAUGHT = 0.37;

    /** 水涨上来，船跟着浮：原版的水一格一格地涨，船来不及浮就沉了。 */
    static void lift(ServerLevel level, List<BlockPos> risen) {
        if (risen.isEmpty()) return;
        net.minecraft.world.phys.AABB box = null;
        for (BlockPos pos : risen) box = box == null ? new net.minecraft.world.phys.AABB(pos) : box.minmax(new net.minecraft.world.phys.AABB(pos));
        for (var boat : level.getEntitiesOfClass(net.minecraft.world.entity.vehicle.Boat.class, box.inflate(1, 1.5, 1))) {
            BlockPos.MutableBlockPos top = BlockPos.containing(boat.getX(), boat.getY(), boat.getZ()).mutable();
            if (!isWater(level, top)) continue;
            while (isWater(level, top.above())) top.move(Direction.UP);
            double afloat = top.getY() + level.getFluidState(top).getHeight(level, top) - DRAUGHT;
            if (afloat > boat.getY() + 0.1 && level.noCollision(boat, boat.getBoundingBox().move(0, afloat - boat.getY(), 0))) boat.setPos(boat.getX(), afloat, boat.getZ());
        }
    }

    /** 每秒一次：有来水的池子把抽走的那几格补回来。人走开的时候欠下的，回来一次补上。 */
    static void refill(ServerLevel level, WaterData data) {
        long now = level.getGameTime();
        for (Pond pond : List.copyOf(data.ponds.values())) {
            if (pond.idle() && now > pond.at + 1200 && data.pools.empty(pond.key, now)) {
                data.ponds.remove(pond.key);
                continue;
            }
            if (pond.missing == 0 || !level.isLoaded(pond.anchor)) continue;
            accrue(data, pond, now);
            Basin basin = basin(level, data, pond.anchor);
            if (!basin.free.isEmpty() && pond.yield > 0) {
                // The fuller it is, the slower it comes, and never above the water table.
                double low = basin.free.getLast().getY();
                double table = data.ground.table(pond.anchor);
                pond.inflow = pond.springs + pond.yield * Math.max(0, table - low);
                if (pond.springs <= 0 && low + 1 > table + BRIM) {
                    pond.stored = Math.min(pond.stored, 1000);
                    continue;
                }
            }
            if (pond.stored < 1000 - 1e-6) continue;
            int before = basin.free.size();
            pond.stored = fill(level, basin, pond.stored);
            pond.missing = basin.free.isEmpty() ? 0 : Math.max(0, pond.missing - before + basin.free.size());
            if (pond.missing == 0) pond.stored = 0; // full to the brim: the rest runs over
            data.setDirty();
        }
    }

    private Standing() {}
}
