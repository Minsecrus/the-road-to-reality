package com.trtr.water;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.mojang.logging.LogUtils;
import com.trtr.process.Drainage;
import com.trtr.process.Floods;
import com.trtr.process.WaterLedger;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.FixedBiomeSource;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * 一个维度的水系：勘察图按 2048 格见方的块存着，用到哪块勘察哪块，由种子定，不存盘。
 * 勘察要一两秒，在后台线程里做；玩家走近时就先勘察起来。还没勘察好的地方当作没有河，问的人下一秒再问。
 */
final class Rivers implements WaterLedger.Network {
    /** 一块勘察图 128×128 个区块，四周多看 128 个区块：上游的流域、出海的路大都在里面。 */
    private static final int TILE = 128;
    private static final int MARGIN = 128;
    /** 一直看不见海就再往外看，最远八公里；那么远还没有海，水就当作从图边流走。 */
    private static final int MAX_MARGIN = 512;
    private static final ExecutorService SURVEYOR = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "trtr-rivers");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY);
        return thread;
    });

    /** 人工划定的一段河（测试用）：box 里的水是 at 那一格的河水。cells 从上游到下游，每段低 drop 米。同一条河可以划几处。 */
    private record Laid(BoundingBox box, long at, List<Long> cells, double flowMb, double drop, boolean sea) {}

    private final Drainage.Terrain terrain;
    private final boolean instant;
    private final Long2ObjectOpenHashMap<Drainage.Map> tiles = new Long2ObjectOpenHashMap<>();
    private final Long2ObjectOpenHashMap<CompletableFuture<Drainage.Map>> surveys = new Long2ObjectOpenHashMap<>();
    private final List<Laid> laid = new ArrayList<>();
    /** 各条河的流域有多湿，雨水走到哪里了。 */
    final Floods storm = new Floods();
    /** 季节：四季平均是一。 */
    double season = 1;
    /** 人工划定的河眼下的流量是它平均的几倍：平常不随天气，测试要它涨水就改这个。 */
    double laidTimes = 1;
    private boolean grew;

    Rivers(ServerLevel level) {
        var chunks = level.getChunkSource();
        var biomes = chunks.getGenerator().getBiomeSource();
        terrain = new BiomeTerrain(biomes, chunks.randomState().sampler(), level.getSeaLevel());
        instant = biomes instanceof FixedBiomeSource;
    }

    // ---- 勘察

    private static long tileKey(int x, int z) {
        return ChunkPos.asLong(Math.floorDiv(x, TILE), Math.floorDiv(z, TILE));
    }

    private Drainage.Map tile(int x, int z) {
        long key = tileKey(x, z);
        Drainage.Map known = tiles.get(key);
        if (known != null) return known;
        CompletableFuture<Drainage.Map> survey = surveys.get(key);
        if (survey == null) {
            int fromX = Math.floorDiv(x, TILE) * TILE;
            int fromZ = Math.floorDiv(z, TILE) * TILE;
            survey = instant ? CompletableFuture.completedFuture(Drainage.survey(terrain, fromX, fromZ, TILE, MARGIN, MAX_MARGIN))
                    : CompletableFuture.supplyAsync(() -> Drainage.survey(terrain, fromX, fromZ, TILE, MARGIN, MAX_MARGIN), SURVEYOR);
            surveys.put(key, survey);
        }
        if (!survey.isDone()) return null;
        return finish(key, survey);
    }

    private Drainage.Map finish(long key, CompletableFuture<Drainage.Map> survey) {
        surveys.remove(key);
        Drainage.Map map;
        try {
            map = survey.join();
        } catch (RuntimeException broken) {
            // A biome source that cannot be asked from here: no rivers in this tile rather than no game.
            LogUtils.getLogger().error("Could not survey the rivers of tile {}", new ChunkPos(key), broken);
            map = Drainage.survey(new Drainage.Terrain() {
                @Override
                public Drainage.Spot at(int x, int z) {
                    return new Drainage.Spot(Drainage.Ground.LAND, 0);
                }

                @Override
                public boolean hasWaters() {
                    return false;
                }
            }, ChunkPos.getX(key) * TILE, ChunkPos.getZ(key) * TILE, TILE, 0, 0);
        }
        tiles.put(key, map);
        grew = true;
        return map;
    }

    /** 先把这附近勘察起来。勘察好了返回真。 */
    boolean survey(int x, int z) {
        return tile(x, z) != null;
    }

    /** 等这一块勘察好（测试和命令用；平时不等）。 */
    void await(int x, int z) {
        if (tile(x, z) != null) return;
        long key = tileKey(x, z);
        finish(key, surveys.get(key));
    }

    /** 上次问过以后有没有又勘察好几块。 */
    boolean takeGrew() {
        for (long key : surveys.keySet().toLongArray()) {
            CompletableFuture<Drainage.Map> survey = surveys.get(key);
            if (survey.isDone()) finish(key, survey);
        }
        boolean result = grew;
        grew = false;
        return result;
    }

    // ---- 人工划定的河

    void lay(BoundingBox box, long at, List<Long> cells, double flowMb, double drop) {
        laid.removeIf(river -> river.box.equals(box));
        laid.add(new Laid(box, at, List.copyOf(cells), flowMb, drop, false));
        grew = true;
    }

    /** 把 box 里的水当作海。 */
    void laySea(BoundingBox box, long at) {
        laid.removeIf(river -> river.box.equals(box));
        laid.add(new Laid(box, at, List.of(at), 0, 0, true));
        grew = true;
    }

    /** pos 在人工划定的海里。 */
    boolean laidSea(BlockPos pos) {
        for (Laid river : laid) if (river.sea && river.box.isInside(pos)) return true;
        return false;
    }

    void unlay(BoundingBox box) {
        grew |= laid.removeIf(river -> river.box.equals(box));
    }

    /** pos 在人工划定的河里。 */
    boolean laidAt(BlockPos pos) {
        for (Laid river : laid) {
            if (river.box.isInside(pos)) return true;
        }
        return false;
    }

    /** pos 处河水属于哪一段。 */
    long reachAt(BlockPos pos) {
        for (Laid river : laid) {
            if (river.box.isInside(pos)) return river.at;
        }
        return reach(ChunkPos.asLong(pos));
    }

    int laidSurface(BlockPos pos) {
        for (Laid river : laid) {
            if (river.box.isInside(pos)) return river.box.maxY() + 1;
        }
        return pos.getY() + 1;
    }

    private Laid laid(long cell) {
        for (Laid river : laid) {
            if (river.cells.contains(cell)) return river;
        }
        return null;
    }

    // ---- 问

    @Override
    public long next(long cell) {
        Laid river = laid.isEmpty() ? null : laid(cell);
        if (river != null) {
            int at = river.cells.indexOf(cell);
            return at + 1 < river.cells.size() ? river.cells.get(at + 1) : WaterLedger.NOWHERE;
        }
        int x = ChunkPos.getX(cell);
        int z = ChunkPos.getZ(cell);
        Drainage.Map map = tiles.get(tileKey(x, z));
        int direction = map == null ? -1 : map.direction(x, z);
        return direction < 0 ? WaterLedger.NOWHERE : ChunkPos.asLong(x + Drainage.dx(direction), z + Drainage.dz(direction));
    }

    @Override
    public Drainage.Ground ground(long cell) {
        Laid river = laid.isEmpty() ? null : laid(cell);
        if (river != null) return river.sea ? Drainage.Ground.SEA : Drainage.Ground.RIVER;
        int x = ChunkPos.getX(cell);
        int z = ChunkPos.getZ(cell);
        Drainage.Map map = tile(x, z);
        return map == null ? Drainage.Ground.LAND : map.ground(x, z);
    }

    /** 常年平均流量。 */
    double meanMb(long cell) {
        Laid river = laid.isEmpty() ? null : laid(cell);
        if (river != null) return river.flowMb;
        int x = ChunkPos.getX(cell);
        int z = ChunkPos.getZ(cell);
        Drainage.Map map = tile(x, z);
        return map == null ? 0 : map.flowMb(x, z);
    }

    @Override
    public double naturalMb(long cell) {
        double mean = meanMb(cell);
        return mean <= 0 ? 0 : mean * (!laid.isEmpty() && laid(cell) != null ? laidTimes : season * storm.times(Floods.lagSeconds(mean)));
    }

    /** 就地下的雨这会儿有几成变成径流，平均是一：流进地里的那一份跟它走。 */
    double weather() {
        return season * storm.times(0);
    }

    /** cell 那段河的流域有多湿。mud：问的是泥，泥走在水的前面。 */
    double wet(long cell, boolean mud) {
        return storm.wet(Floods.lagSeconds(meanMb(cell)) * (mud ? Floods.MUD_LEADS : 1));
    }

    /** cell 那段河、海天然的水面那一格的高度。 */
    int sheet(long cell, ServerLevel level) {
        Laid river = laid.isEmpty() ? null : laid(cell);
        return river != null ? river.box.maxY() : level.getSeaLevel() - 1;
    }

    double rise(long cell) {
        Laid river = laid.isEmpty() ? null : laid(cell);
        if (river != null) return (river.cells.size() - 1 - river.cells.indexOf(cell)) * river.drop;
        int x = ChunkPos.getX(cell);
        int z = ChunkPos.getZ(cell);
        Drainage.Map map = tile(x, z);
        return map == null ? 0 : map.rise(x, z);
    }

    /**
     * pos 这处河水属于哪一段：河有几格宽，水都在主流那一格里。从这一格起，往相邻的河格里水更多的那一格挪，最多两步。
     * 附近没有河格（河在这里太窄，勘察时漏了）就顺着地势往下找最近的一段。找不到返回自己。
     */
    long reach(long cell) {
        if (!laid.isEmpty() && laid(cell) != null) return cell;
        long at = cell;
        for (int step = 0; step < 2; step++) {
            long best = at;
            double most = ground(at) == Drainage.Ground.RIVER ? meanMb(at) : -1;
            for (int direction = 0; direction < 8; direction++) {
                long beside = ChunkPos.asLong(ChunkPos.getX(at) + Drainage.dx(direction), ChunkPos.getZ(at) + Drainage.dz(direction));
                if (ground(beside) == Drainage.Ground.RIVER && meanMb(beside) > most) {
                    most = meanMb(beside);
                    best = beside;
                }
            }
            if (best == at) break;
            at = best;
        }
        if (ground(at) == Drainage.Ground.RIVER) return at;
        long down = cell;
        for (int step = 0; step < 4 && down != WaterLedger.NOWHERE; step++) {
            if (ground(down) != Drainage.Ground.LAND) return down;
            down = next(down);
        }
        return cell;
    }

    /** 附近一圈里有没有河或海；还没勘察好时当作可能有。 */
    boolean maybeNear(int x, int z) {
        if (!laid.isEmpty() && laid(ChunkPos.asLong(x, z)) != null) return true;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Drainage.Map map = tile(x + dx, z + dz);
                if (map == null || map.ground(x + dx, z + dz) != Drainage.Ground.LAND) return true;
            }
        }
        return false;
    }
}
