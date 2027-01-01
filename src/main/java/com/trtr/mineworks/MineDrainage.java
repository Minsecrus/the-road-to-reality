package com.trtr.mineworks;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.trtr.mineworks.MineData.Cell;
import com.trtr.mineworks.MineData.Mine;
import com.trtr.process.MineWater;
import com.trtr.water.Waters;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * 井下渗水（docs/019「排水」、docs/058 地下水）。在地下水面以下挖开（或震塌）的每一格都登记着，挨在一起的是一座矿；
 * 一口井就是一座小矿。岩面渗出来的水聚到最低处，一格一格涨上来，涨到和地下水面一样高就停；有平硐，涨到硐口就自己流走。
 * 渗出来多少，地里就少多少：抽得多，四周的地下水面降下去（{@link Waters#table}），渗得也就少了。
 *
 * <p>人走开照样渗，按岩面上次的样子算；走开时泵在抽，就当它照那样抽着。回来时该淹到哪里就淹到哪里。
 * 开销：每座矿每 5 秒看一遍自己的格子，大矿分几回看。
 */
public final class MineDrainage {
    private static final int CHECK_TICKS = 100;
    /** 一回最多看这么多格，大矿分几回看完。 */
    private static final int CHECKS_AT_ONCE = 2048;
    private static final int PLACE_INTERVAL = 40;
    /** 泵抽得多快，按这么多秒平均。 */
    private static final double PUMPED_SECONDS = 60;
    /** 水位标尺看得到多远的矿。 */
    private static final int GAUGE_RANGE = 24;

    /** 水位标尺的读数。水面高度按方块坐标。 */
    public record Reading(double inflow, double water, double table, double lift, double watts, boolean drained, double floodSeconds) {}

    public static boolean enabled(ServerLevel level) {
        return level.getGameRules().getBoolean(MineWorksModule.RULE_MINE_SEEPAGE);
    }

    /** pos 在天然的地下水面以下：没人抽水时这里渗水。 */
    public static boolean wet(ServerLevel level, BlockPos pos) {
        return pos.getY() + 0.5 < Waters.naturalTable(level, pos);
    }

    /** 挖开了一格；不在地下水面以下、规则关着时不登记。 */
    public static boolean registerWorking(ServerLevel level, BlockPos pos) {
        if (!enabled(level) || !wet(level, pos)) return false;
        MineData.get(level).dig(pos);
        return true;
    }

    public static boolean isWorking(ServerLevel level, BlockPos pos) {
        return MineData.get(level).at(pos) != null;
    }

    /** 这一格四周的岩面每米水位差透过来多少水；格子被填实了返回 -1。 */
    private static double rockFaces(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!state.isAir() && !state.getCollisionShape(level, pos).isEmpty()) return -1;
        double faces = 0;
        for (Direction direction : Direction.values()) {
            BlockPos beside = pos.relative(direction);
            if (!level.isLoaded(beside)) return Double.NaN;
            faces += level.getBlockState(beside).is(MineWorksModule.FIREDAMP_SOURCE) ? MineWater.ROCK_FACE : Waters.seepage(level, beside);
        }
        return faces;
    }

    // ---- 一座矿

    /** 各层采空了几格、透水多少，按区块分开。 */
    private static Map<Long, Map<Integer, double[]>> levels(Mine mine) {
        Map<Long, Map<Integer, double[]>> levels = new HashMap<>();
        for (var entry : mine.cells.long2ObjectEntrySet()) {
            BlockPos pos = BlockPos.of(entry.getLongKey());
            double[] level = levels.computeIfAbsent(ChunkPos.asLong(pos), key -> new TreeMap<>()).computeIfAbsent(pos.getY(), key -> new double[2]);
            level[0]++;
            if (!Float.isNaN(entry.getValue().faces)) level[1] += entry.getValue().faces;
        }
        return levels;
    }

    private static Map<Integer, double[]> together(Map<Long, Map<Integer, double[]>> levels) {
        Map<Integer, double[]> all = new TreeMap<>();
        levels.values().forEach(chunk -> chunk.forEach((y, level) -> {
            double[] sum = all.computeIfAbsent(y, key -> new double[2]);
            sum[0] += level[0];
            sum[1] += level[1];
        }));
        return all;
    }

    /** 水面多高：淹了的格数从最低的一层往上数。 */
    private static double water(Mine mine, Map<Integer, double[]> levels) {
        double volume = mine.cells.values().stream().filter(cell -> cell.wet).count() + mine.waiting / MineWater.BUCKET_MB;
        double water = mine.lowest.getY();
        for (Map.Entry<Integer, double[]> level : levels.entrySet()) {
            double here = Math.min(volume, level.getValue()[0]);
            if (here <= 0) break;
            water = level.getKey() + here / level.getValue()[0];
            volume -= here;
        }
        return water;
    }

    /** 看一遍这座矿：哪些填实了，哪些淹着，每秒渗多少。 */
    private static void check(ServerLevel level, MineData data, Mine mine) {
        int rounds = mine.cells.size() / CHECKS_AT_ONCE + 1;
        long round = Math.floorMod(level.getGameTime() / CHECK_TICKS, rounds);
        for (long key : mine.cells.keySet().toLongArray()) {
            Cell cell = mine.cells.get(key);
            if (rounds > 1 && !Float.isNaN(cell.faces) && Math.floorMod(it.unimi.dsi.fastutil.HashCommon.mix(key), rounds) != round) continue;
            BlockPos pos = BlockPos.of(key);
            if (!level.isLoaded(pos)) continue;
            double faces = rockFaces(level, pos);
            if (faces < 0) {
                data.fill(mine, key);
                continue;
            }
            if (!Double.isNaN(faces)) cell.faces = (float) faces;
            cell.wet = level.getFluidState(pos).is(FluidTags.WATER) && level.getFluidState(pos).isSource();
        }
        mine.checkedAt = level.getGameTime();
        mine.shares.clear();
        mine.rate = 0;
        if (mine.cells.isEmpty()) return;
        var levels = levels(mine);
        double water = water(mine, together(levels));
        levels.forEach((chunk, layers) -> {
            BlockPos middle = new ChunkPos(chunk).getMiddleBlockPosition(mine.lowest.getY());
            double seeping = MineWater.inflow(layers, Waters.table(level, middle), water);
            if (seeping <= 0) return;
            mine.shares.put(chunk, seeping);
            mine.rate += seeping;
        });
        data.setDirty();
    }

    private static void step(ServerLevel level, MineData data, Mine mine, double seconds) {
        long now = level.getGameTime();
        if (seconds > 1 || now < mine.checkedAt || now - mine.checkedAt >= CHECK_TICKS * (1 + mine.cells.size() / (4 * CHECKS_AT_ONCE))) check(level, data, mine);
        if (mine.cells.isEmpty()) return;
        mine.shares.forEach((chunk, rate) -> Waters.drain(level, new ChunkPos(chunk).getMiddleBlockPosition(0), rate * seconds));
        mine.waiting += mine.rate * seconds;
        boolean here = level.shouldTickBlocksAt(ChunkPos.asLong(mine.lowest));
        if (here) {
            mine.pumped += (mine.taken / seconds - mine.pumped) * Math.min(1, seconds / PUMPED_SECONDS);
            mine.taken = 0;
            if (mine.waiting >= MineWater.BUCKET_MB && (seconds > 1 || now < mine.placedAt || now - mine.placedAt >= PLACE_INTERVAL) || mine.drained) rise(level, mine, seconds);
        } else {
            // Nobody is there: an adit goes on running, a pump goes on as it did, and what is left over stays in the mine.
            double leaves = Math.min(mine.waiting, mine.drained ? mine.waiting : mine.pumped * seconds);
            if (leaves > 0) Waters.giveBack(level, mine.lowest, leaves / seconds);
            mine.waiting -= leaves;
            double room = mine.cells.values().stream().filter(cell -> !cell.wet).count() * (double) MineWater.BUCKET_MB;
            if (mine.waiting > room) {
                Waters.drain(level, mine.lowest, room - mine.waiting);
                mine.waiting = room;
            }
        }
        if (mine.rate > 0) data.setDirty();
    }

    /** 渗出来的水往上涨；涨得到头，多的留在岩缝里。 */
    private static void rise(ServerLevel level, Mine mine, double seconds) {
        int top = (int) Math.ceil(Waters.table(level, mine.lowest) - 0.5) - 1;
        double gone = Waters.flood(level, mine.lowest, top, mine.waiting, seconds);
        mine.drained = gone < 0;
        mine.waiting = Math.max(0, mine.waiting - Math.abs(gone));
        mine.placedAt = level.getGameTime();
        if (gone > 0) mine.checkedAt = Long.MIN_VALUE / 2;
        if (gone == 0 && mine.waiting > MineWater.BUCKET_MB) {
            Waters.drain(level, mine.lowest, MineWater.BUCKET_MB - mine.waiting);
            mine.waiting = MineWater.BUCKET_MB;
        }
    }

    /** 每秒一步。 */
    public static void step(ServerLevel level) {
        MineData data = MineData.get(level);
        if (data.mines().isEmpty() || !enabled(level)) return;
        for (Mine mine : List.copyOf(data.mines())) step(level, data, mine, 1);
    }

    /** pos 那座矿过了 seconds 秒（测试用）：一分钟一步。 */
    public static void pass(ServerLevel level, BlockPos pos, double seconds) {
        MineData data = MineData.get(level);
        Mine mine = data.at(pos);
        for (double left = seconds; left > 0 && mine != null && !mine.cells.isEmpty(); left -= 60) step(level, data, mine, Math.min(60, left));
    }

    // ---- 读数

    private static Mine near(ServerLevel level, BlockPos pos) {
        Mine best = null;
        double closest = GAUGE_RANGE * GAUGE_RANGE + 1e-6;
        for (Mine mine : MineData.get(level).mines()) {
            for (long key : mine.cells.keySet()) {
                BlockPos cell = BlockPos.of(key);
                int dx = cell.getX() - pos.getX(), dz = cell.getZ() - pos.getZ();
                // Over the mouth of a well, however deep it goes, the gauge reads that well.
                double distance = dx * dx + dz * dz <= 16 ? dx * dx + dz * dz : pos.distSqr(cell);
                if (distance < closest) {
                    closest = distance;
                    best = mine;
                }
            }
        }
        return best;
    }

    /** 水位标尺：附近那座矿每秒渗多少、水面在哪里、要提多高、要多大功率，停了泵几秒淹到标尺这里。附近没有矿返回 null。 */
    public static Reading reading(ServerLevel level, BlockPos pos) {
        Mine mine = near(level, pos);
        if (mine == null) return null;
        check(level, MineData.get(level), mine);
        if (mine.cells.isEmpty()) return null;
        var levels = together(levels(mine));
        double water = water(mine, levels);
        double table = Waters.table(level, mine.lowest);
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
        double lift = Math.max(0, surface - Math.floor(water));
        int top = (int) Math.ceil(table - 0.5) - 1;
        boolean drained = Waters.runsOut(level, mine.lowest, top);
        return new Reading(mine.rate, water, table, lift, drained ? 0 : MineWater.pumpWatts(mine.rate, lift), drained,
                drained ? Double.POSITIVE_INFINITY : MineWater.floodSeconds(levels, table, water, Math.min(pos.getY(), surface)));
    }

    /** 忘掉这一格（测试收尾用）。 */
    public static void forget(ServerLevel level, BlockPos pos) {
        MineData data = MineData.get(level);
        Mine mine = data.at(pos);
        if (mine != null) data.fill(mine, pos.asLong());
    }

    static Waters.Seep seep(ServerLevel level, BlockPos pos) {
        return enabled(level) ? MineData.get(level).at(pos) : null;
    }

    private MineDrainage() {}
}
