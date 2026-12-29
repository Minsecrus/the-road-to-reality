package com.trtr.process.geo;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 矿床在世界里的分布（docs/015 生成实现要点）：每类矿床一张网格，格内随机偏移取候选点，
 * 按围岩、接触带、群系、离原点距离过滤。结果只取决于种子，按格缓存，可从任意线程查询。
 */
public final class DepositField {
    /** 生成器之外的环境：地表高度和群系。 */
    public interface Terrain {
        /** 地面以上第一格空气的 y。 */
        int surfaceY(int x, int z);

        int seaLevel();

        /** selector 为 {@code #标签} 或群系 id。 */
        boolean biomeMatches(String selector, int x, int y, int z);
    }

    /** 每格尝试的候选点数。围岩只占世界的一部分，多试几次才能接近表里的频率。 */
    public static final int ATTEMPTS = 32;
    private static final int CACHE_LIMIT = 60_000;
    private static final String OCEAN = "#minecraft:is_ocean";

    private record CellKey(int type, int cellX, int cellZ) {}

    private final long seed;
    private final List<DepositType> types;
    private final Lithology lithology;
    private final Terrain terrain;
    private final ConcurrentHashMap<CellKey, Optional<DepositInstance>> cells = new ConcurrentHashMap<>();
    private final List<DepositInstance> forced = new CopyOnWriteArrayList<>();

    public DepositField(long worldSeed, List<DepositType> types, Lithology lithology, Terrain terrain) {
        this.seed = GeoNoise.mix(worldSeed ^ 0x4465706F736974L);
        this.types = List.copyOf(types);
        this.lithology = lithology;
        this.terrain = terrain;
    }

    public List<DepositType> types() {
        return types;
    }

    public Lithology lithology() {
        return lithology;
    }

    public DepositType type(String id) {
        for (DepositType type : types) {
            if (type.id().equals(id)) return type;
        }
        return null;
    }

    /** 校正步骤指定的矿床（出生点附近的保底露头），与网格矿床同样参与生成。 */
    public void addForced(DepositInstance instance) {
        forced.add(instance);
    }

    public List<DepositInstance> forced() {
        return forced;
    }

    /** 矿体或地表迹象可能落进给定矩形的全部矿床。 */
    public List<DepositInstance> intersecting(int minX, int minZ, int maxX, int maxZ) {
        List<DepositInstance> found = new ArrayList<>();
        for (int index = 0; index < types.size(); index++) {
            DepositType type = types.get(index);
            if (type.frequency() <= 0) continue;
            int reach = type.reach();
            collect(index, minX - reach, minZ - reach, maxX + reach, maxZ + reach, found);
        }
        for (DepositInstance instance : forced) {
            int reach = instance.type().reach();
            if (instance.x() >= minX - reach && instance.x() <= maxX + reach
                    && instance.z() >= minZ - reach && instance.z() <= maxZ + reach) {
                found.add(instance);
            }
        }
        return found;
    }

    /** 中心落在 (x, z) 周围 range 格内的某类矿床。 */
    public List<DepositInstance> within(DepositType type, int x, int z, int range) {
        List<DepositInstance> found = new ArrayList<>();
        int index = types.indexOf(type);
        if (index >= 0 && type.frequency() > 0) {
            collect(index, x - range, z - range, x + range, z + range, found);
        }
        for (DepositInstance instance : forced) {
            if (instance.type() == type) found.add(instance);
        }
        found.removeIf(instance -> Math.hypot(instance.x() - x, instance.z() - z) > range);
        return found;
    }

    /** 不经过网格和过滤，直接在指定位置实例化一处矿床（校正步骤和测试用）。 */
    public DepositInstance instantiate(DepositType type, int x, int z, long salt) {
        return DepositInstance.create(type, GeoNoise.hash(seed, salt, type.id().hashCode()), x, terrain.surfaceY(x, z), z);
    }

    /** 河砂重矿物的来源：周围带砂矿指示的矿床（docs/015 找矿·淘河砂）。 */
    public record PlacerSource(String mineral, double distance, int range, int sourceSurfaceY) {
        /** 出现率随距离衰减；矿床在上游（地势不低于取样点）时全额，否则只剩三成。 */
        public double abundance(int sampleY) {
            return placerAbundance(distance, range, sourceSurfaceY >= sampleY);
        }
    }

    public static double placerAbundance(double distance, int range, boolean upstream) {
        if (distance >= range) return 0;
        return Math.pow(1 - distance / range, 1.5) * (upstream ? 1.0 : 0.3);
    }

    public List<PlacerSource> placerSources(int x, int z) {
        List<PlacerSource> sources = new ArrayList<>();
        for (DepositType type : types) {
            if (type.placerMineral() == null) continue;
            for (DepositInstance instance : within(type, x, z, type.placerRange())) {
                sources.add(new PlacerSource(type.placerMineral(), Math.hypot(instance.x() - x, instance.z() - z),
                        type.placerRange(), instance.surfaceY()));
            }
        }
        return sources;
    }

    private void collect(int typeIndex, int minX, int minZ, int maxX, int maxZ, List<DepositInstance> found) {
        int cell = types.get(typeIndex).cellSize();
        for (int cellX = Math.floorDiv(minX, cell); cellX <= Math.floorDiv(maxX, cell); cellX++) {
            for (int cellZ = Math.floorDiv(minZ, cell); cellZ <= Math.floorDiv(maxZ, cell); cellZ++) {
                DepositInstance instance = cell(typeIndex, cellX, cellZ);
                if (instance != null && instance.x() >= minX && instance.x() <= maxX
                        && instance.z() >= minZ && instance.z() <= maxZ) {
                    found.add(instance);
                }
            }
        }
    }

    private DepositInstance cell(int typeIndex, int cellX, int cellZ) {
        CellKey key = new CellKey(typeIndex, cellX, cellZ);
        Optional<DepositInstance> cached = cells.get(key);
        if (cached == null) {
            // 不用 computeIfAbsent：解析要查地形，耗时且可能重入；重复计算的结果相同，无害。
            cached = Optional.ofNullable(resolve(typeIndex, cellX, cellZ));
            if (cells.size() > CACHE_LIMIT) cells.clear();
            cells.put(key, cached);
        }
        return cached.orElse(null);
    }

    private DepositInstance resolve(int typeIndex, int cellX, int cellZ) {
        DepositType type = types.get(typeIndex);
        long cellSeed = GeoNoise.hash(seed ^ type.id().hashCode() * 0x9E3779B1L, cellX, cellZ);
        if (GeoNoise.unit(cellSeed) >= type.cellChance()) {
            return null;
        }
        int cell = type.cellSize();
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            int x = cellX * cell + (int) (GeoNoise.unit(cellSeed, attempt, 1) * cell);
            int z = cellZ * cell + (int) (GeoNoise.unit(cellSeed, attempt, 2) * cell);
            if (type.minOriginDistance() > 0 && Math.hypot(x, z) < type.minOriginDistance()) continue;
            if (!hostMatches(type, x, z)) continue;
            // 群系查询便宜、地表高度贵：先按海平面处的群系筛掉不合条件的和海里的，再对通过的候选点查一次高度
            if (type.biomes() != null ? !terrain.biomeMatches(type.biomes(), x, terrain.seaLevel(), z)
                    : terrain.biomeMatches(OCEAN, x, terrain.seaLevel(), z)) {
                continue;
            }
            int surface = terrain.surfaceY(x, z);
            if (type.biomes() == null && surface < terrain.seaLevel() - 6) continue; // 不放在深水下
            return DepositInstance.create(type, GeoNoise.hash(cellSeed, attempt, 3), x, surface, z);
        }
        return null;
    }

    /** 围岩按矿体所在深度的岩性判断，不查地形，所以先于（较贵的）地表高度过滤。 */
    private boolean hostMatches(DepositType type, int x, int z) {
        int y = terrain.seaLevel() - (int) type.top().max() - 8;
        if (!type.hosts().isEmpty() && !type.hosts().contains(lithology.rockAt(x, y, z))) {
            return false;
        }
        if (type.nearRocks().isEmpty()) {
            return true;
        }
        for (int step = 0; step < 8; step++) {
            double angle = step * Math.PI / 4;
            for (int ring = 1; ring <= 2; ring++) {
                int nx = x + (int) Math.round(Math.cos(angle) * type.nearRadius() * ring / 2.0);
                int nz = z + (int) Math.round(Math.sin(angle) * type.nearRadius() * ring / 2.0);
                if (type.nearRocks().contains(lithology.column(nx, nz).province().primary())) return true;
            }
        }
        return false;
    }
}
