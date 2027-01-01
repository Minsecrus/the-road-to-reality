package com.trtr.mineworks;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.WeakHashMap;

import com.trtr.process.MineWater;
import com.trtr.rockbreak.RockBreak;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * 井下渗水（docs/019「排水」）。玩家挖掉（或震碎）地下水位以下的岩石时，那一格登记为采空区；
 * 玩家附近的采空区按暴露的岩面渗水，攒够一桶就在连通空间的最低处放一格真的水。
 * 连通空间有不高于那一格的露天出口（排水平硐）时水自己流走，不放。回填了的格子不再渗。
 * 开销：只算玩家 24 格内的采空区；找最低处的洪泛上限 2048 格、48 格以内，结果缓存 5 秒；每 2 秒最多放一格水。
 */
public final class MineDrainage {
    public static final int PLAYER_RANGE = 24;
    public static final int MAX_WORKINGS = 4096;
    private static final int FLOOD_LIMIT = 2048;
    private static final int FLOOD_RANGE = 48;
    private static final int CACHE_TICKS = 100;
    private static final int PLACE_INTERVAL = 40;
    private static final int NO_OUTLET = Integer.MAX_VALUE;

    /** 一处连通空间的排水情况。 */
    public record Drain(LongOpenHashSet cells, int outletY, BlockPos outlet, int sumpY, long computedAt) {
        /** 有没有通到露天的出口。 */
        public boolean hasOutlet() {
            return outletY != NO_OUTLET;
        }
    }

    /** 水位标尺的读数。 */
    public record Reading(double inflowMbPerMinute, int head, double pumpWatts, boolean drained) {}

    private static final class State {
        long placedAt = Long.MIN_VALUE / 2;
        final Long2ObjectOpenHashMap<Drain> drains = new Long2ObjectOpenHashMap<>();
    }

    private static final Map<ServerLevel, State> STATES = new WeakHashMap<>();

    private static State state(ServerLevel level) {
        return STATES.computeIfAbsent(level, key -> new State());
    }

    public static boolean enabled(ServerLevel level) {
        return level.getGameRules().getBoolean(MineWorksModule.RULE_MINE_SEEPAGE);
    }

    // ---- 地下水位

    /** pos 是否在地下水位以下：低于海平面，或 12 格内有水。 */
    public static boolean wet(ServerLevel level, BlockPos pos) {
        if (level.dimensionType().ultraWarm()) return false;
        if (MineWater.belowWaterTable(pos.getY(), level.getSeaLevel(), pos.getY() >= level.getSeaLevel() && waterNear(level, pos))) return true;
        return MineWater.inAquifer(pos.getY(), level.getSeaLevel(), touchesAquifer(level, pos));
    }

    /** 含水层、隔水层的岩石（docs/019 排水：含水层判定）。 */
    public static final net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> AQUIFER = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.BLOCK, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.trtr.TRTR.MODID, "aquifer"));
    public static final net.minecraft.tags.TagKey<net.minecraft.world.level.block.Block> AQUITARD = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.BLOCK, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.trtr.TRTR.MODID, "aquitard"));

    private static boolean touchesAquifer(ServerLevel level, BlockPos pos) {
        for (Direction direction : Direction.values()) {
            BlockPos beside = pos.relative(direction);
            if (level.isLoaded(beside) && level.getBlockState(beside).is(AQUIFER)) return true;
        }
        return false;
    }

    private static boolean waterNear(ServerLevel level, BlockPos pos) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int range = MineWater.NEAR_WATER;
        for (int dx = -range; dx <= range; dx += 3) {
            for (int dy = -range; dy <= range; dy += 3) {
                for (int dz = -range; dz <= range; dz += 3) {
                    cursor.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
                    if (level.isLoaded(cursor) && level.getFluidState(cursor).is(FluidTags.WATER)) return true;
                }
            }
        }
        return false;
    }

    private static int depth(ServerLevel level, BlockPos pos) {
        return Math.max(0, level.getSeaLevel() - pos.getY());
    }

    // ---- 采空区

    /** 登记一格采空区；不在地下水位以下、规则关着时不登记。 */
    public static boolean registerWorking(ServerLevel level, BlockPos pos) {
        if (!enabled(level) || !wet(level, pos)) return false;
        MineData data = MineData.get(level);
        if (data.workings().add(pos.asLong())) {
            while (data.workings().size() > MAX_WORKINGS) data.workings().removeFirstLong();
            data.setDirty();
        }
        return true;
    }

    public static boolean isWorking(ServerLevel level, BlockPos pos) {
        return MineData.get(level).workings().contains(pos.asLong());
    }

    private static boolean open(ServerLevel level, BlockPos pos, BlockState state) {
        return state.isAir() || state.getCollisionShape(level, pos).isEmpty();
    }

    /** 这一格暴露的含水岩面数；格子被填实了返回 -1。 */
    private static double rockFaces(ServerLevel level, BlockPos pos) {
        if (!open(level, pos, level.getBlockState(pos))) return -1;
        double faces = 0;
        for (Direction direction : Direction.values()) {
            BlockPos beside = pos.relative(direction);
            if (!level.isLoaded(beside)) continue;
            BlockState side = level.getBlockState(beside);
            if (side.is(AQUIFER)) faces += MineWater.AQUIFER_FACTOR;
            else if (side.is(AQUITARD)) faces += MineWater.AQUITARD_FACTOR;
            else if (RockBreak.isNaturalRock(side) || side.is(MineWorksModule.FIREDAMP_SOURCE)) faces++;
        }
        return faces;
    }

    /** center 周围 {@link #PLAYER_RANGE} 格内的采空区每分钟的渗水量，mB（已限速）；顺手清掉填实了的。 */
    public static double inflowPerMinute(ServerLevel level, BlockPos center) {
        return inflowPerMinute(level, java.util.List.of(center));
    }

    /** 几个人在一处时，谁附近的采空区都只算一遍。 */
    private static double inflowPerMinute(ServerLevel level, java.util.List<BlockPos> centers) {
        MineData data = MineData.get(level);
        if (data.workings().isEmpty()) return 0;
        double total = 0;
        LongArrayList filled = null;
        for (LongIterator iterator = data.workings().iterator(); iterator.hasNext();) {
            long key = iterator.nextLong();
            BlockPos pos = BlockPos.of(key);
            if (centers.stream().noneMatch(center -> pos.closerThan(center, PLAYER_RANGE)) || !level.isLoaded(pos)) continue;
            double faces = rockFaces(level, pos);
            if (faces < 0) {
                if (filled == null) filled = new LongArrayList();
                filled.add(key);
            } else {
                total += MineWater.seepPerMinute(faces, depth(level, pos));
            }
        }
        if (filled != null) {
            for (long key : filled) data.workings().remove(key);
            data.setDirty();
        }
        return MineWater.limited(total);
    }

    private static BlockPos nearestWorking(ServerLevel level, BlockPos center) {
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        for (LongIterator iterator = MineData.get(level).workings().iterator(); iterator.hasNext();) {
            BlockPos pos = BlockPos.of(iterator.nextLong());
            double distance = pos.distSqr(center);
            if (distance < bestDistance && distance <= PLAYER_RANGE * PLAYER_RANGE && level.isLoaded(pos)) {
                best = pos;
                bestDistance = distance;
            }
        }
        return best;
    }

    // ---- 汇水

    /** 从 anchor 洪泛出连通的空间（空气、不挡路的东西、水），记下最低处和最低的露天出口。缓存 5 秒。 */
    public static Drain drainOf(ServerLevel level, BlockPos anchor) {
        State state = state(level);
        Drain cached = state.drains.get(anchor.asLong());
        if (cached != null && level.getGameTime() - cached.computedAt() < CACHE_TICKS) return cached;
        if (state.drains.size() > 64) state.drains.clear();
        Drain drain = flood(level, anchor);
        state.drains.put(anchor.asLong(), drain);
        return drain;
    }

    private static Drain flood(ServerLevel level, BlockPos anchor) {
        LongOpenHashSet cells = new LongOpenHashSet();
        int outlet = NO_OUTLET;
        BlockPos mouth = null;
        int sump = anchor.getY();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        if (level.isLoaded(anchor) && open(level, anchor, level.getBlockState(anchor))) {
            cells.add(anchor.asLong());
            queue.add(anchor.immutable());
        }
        while (!queue.isEmpty()) {
            BlockPos cell = queue.poll();
            sump = Math.min(sump, cell.getY());
            for (Direction direction : Direction.values()) {
                BlockPos next = cell.relative(direction);
                if (cells.contains(next.asLong()) || level.isOutsideBuildHeight(next) || !level.isLoaded(next)) continue;
                if (Math.abs(next.getX() - anchor.getX()) > FLOOD_RANGE || Math.abs(next.getZ() - anchor.getZ()) > FLOOD_RANGE
                        || Math.abs(next.getY() - anchor.getY()) > FLOOD_RANGE) continue;
                if (!open(level, next, level.getBlockState(next))) continue;
                if (next.getY() >= level.getHeight(Heightmap.Types.MOTION_BLOCKING, next.getX(), next.getZ())) {
                    if (next.getY() < outlet) {
                        outlet = next.getY();
                        mouth = next;
                    }
                    continue;
                }
                if (cells.size() >= FLOOD_LIMIT) continue;
                cells.add(next.asLong());
                queue.add(next);
            }
        }
        return new Drain(cells, outlet, mouth, sump, level.getGameTime());
    }

    /** 水该落在哪：出口以下、最低、还能放水的一格；都流走了或已经淹满返回 null。 */
    public static BlockPos sump(ServerLevel level, BlockPos anchor) {
        Drain drain = drainOf(level, anchor);
        BlockPos best = null;
        double bestDistance = Double.MAX_VALUE;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (LongIterator iterator = drain.cells().iterator(); iterator.hasNext();) {
            cursor.set(iterator.nextLong());
            if (drain.hasOutlet() && MineWater.drains(cursor.getY(), drain.outletY())) continue;
            if (best != null && cursor.getY() > best.getY()) continue;
            BlockState state = level.getBlockState(cursor);
            if (state.getFluidState().isSource() || !(state.isAir() || state.canBeReplaced())) continue;
            double distance = cursor.distSqr(anchor);
            if (best == null || cursor.getY() < best.getY() || distance < bestDistance) {
                best = cursor.immutable();
                bestDistance = distance;
            }
        }
        return best;
    }

    /** 在 anchor 所在空间的最低处放一格水；流走了或放不下返回 null。 */
    public static BlockPos placeWater(ServerLevel level, BlockPos anchor) {
        BlockPos target = sump(level, anchor);
        if (target == null) return null;
        level.setBlock(target, Blocks.WATER.defaultBlockState(), 3);
        state(level).drains.remove(anchor.asLong());
        return target;
    }

    /** center 附近渗了 seconds 秒的水；攒够一桶就落到最低处。返回这一步放下的水的位置（没有为 null）。 */
    public static BlockPos seep(ServerLevel level, BlockPos center, double seconds) {
        return seep(level, java.util.List.of(center), seconds);
    }

    private static BlockPos seep(ServerLevel level, java.util.List<BlockPos> centers, double seconds) {
        double inflow = inflowPerMinute(level, centers);
        BlockPos anchor = null;
        for (int i = 0; i < centers.size() && anchor == null; i++) anchor = nearestWorking(level, centers.get(i));
        if (inflow <= 0 || anchor == null) return null;
        MineData data = MineData.get(level);
        long mine = net.minecraft.world.level.ChunkPos.asLong(anchor);
        double pending = Math.min(MineWater.MAX_INFLOW_MB_PER_MINUTE, data.pending().get(mine) + inflow / 60 * seconds);
        Drain drain = drainOf(level, anchor);
        BlockPos placed = null;
        if (drain.hasOutlet() && sump(level, anchor) == null) {
            // An adit: what seeps in runs out at its mouth and on down to the river.
            com.trtr.water.Waters.release(level, drain.outlet(), com.trtr.chem.Solution.water(pending)
                    .atTemperature(com.trtr.fluid.Atmosphere.waterK(level, anchor)), anchor);
            pending = 0;
        } else if (pending >= MineWater.BUCKET_MB) {
            placed = placeWater(level, anchor);
            pending = placed == null ? 0 : pending - MineWater.BUCKET_MB; // brim-full: no more comes in
            state(level).placedAt = level.getGameTime();
        }
        if (pending > 0) data.pending().put(mine, pending); else data.pending().remove(mine);
        data.setDirty();
        return placed;
    }

    /** 每秒一步。 */
    public static void step(ServerLevel level) {
        if (!enabled(level) || MineData.get(level).workings().isEmpty()) return;
        State state = state(level);
        if (level.getGameTime() - state.placedAt < PLACE_INTERVAL) return;
        java.util.List<BlockPos> left = new java.util.ArrayList<>();
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator()) left.add(player.blockPosition());
        }
        while (!left.isEmpty()) {
            // Miners working side by side share one mine: its rock seeps once, not once for each of them.
            java.util.List<BlockPos> party = new java.util.ArrayList<>(java.util.List.of(left.removeFirst()));
            for (int i = 0; i < party.size(); i++) {
                BlockPos here = party.get(i);
                left.removeIf(other -> other.closerThan(here, 2 * PLAYER_RANGE) && party.add(other));
            }
            seep(level, party, 1);
        }
    }

    /** 水位标尺：附近的渗水量、要提的高度、所需的排水功率。 */
    public static Reading reading(ServerLevel level, BlockPos pos) {
        double inflow = inflowPerMinute(level, pos);
        BlockPos anchor = nearestWorking(level, pos);
        Drain drain = flood(level, anchor == null ? pos : anchor);
        int top = drain.hasOutlet() ? drain.outletY() : level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
        int head = Math.max(0, top - drain.sumpY());
        boolean drained = drain.hasOutlet() && MineWater.drains(drain.sumpY(), drain.outletY());
        return new Reading(inflow, head, drained ? 0 : MineWater.pumpWatts(inflow, head), drained);
    }

    /** 丢掉缓存的汇水洪泛结果（刚挖通平硐、不想等 5 秒时）。 */
    public static void clearCache(ServerLevel level) {
        state(level).drains.clear();
    }

    /** 清掉这个世界里的采空区记录（测试收尾用）。 */
    public static void forget(ServerLevel level, BlockPos pos) {
        if (MineData.get(level).workings().remove(pos.asLong())) MineData.get(level).setDirty();
        MineData.get(level).pending().clear();
    }

    private MineDrainage() {}
}
