package com.trtr.process.geo;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 矿床在世界里的分布（docs/015 生成实现要点）：每类矿床一张网格，格内随机偏移取候选点，
 * 按围岩、接触带、群系、离原点距离过滤。结果只取决于种子，按格缓存，可从任意线程查询。
 *
 * <p><b>频率补偿。</b>候选点要落在围岩里、对的群系里、不在海里，大多数会被淘汰。每类矿床先在原点周围
 * 约 16 km 见方的范围里抽样，估出候选点的通过率 p，再把网格加密到 频率 ÷ p（至多 {@link #MAX_BOOST} 倍）：
 * 每格只有一个候选点决定这一格有没有矿，所以实得频率的期望就是 015 表里的频率，矿床集中在自己的围岩省、
 * 自己的群系里。
 *
 * <p><b>重叠。</b>类型按"少的先放"排了先后（频率小的优先，同频率按 id）。后放的类型选址时，若矿体与先放的
 * 类型的矿床可能相交，就在格内另选一处（至多 {@link #ATTEMPTS} 次），都不行这一格就不放。还剩下的零星重叠
 * 按同一先后写进世界：先放的占位。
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

    /** 候选点与先放的矿床相撞时，格内另选位置的次数（第一个候选点决定这一格有没有矿）。 */
    public static final int ATTEMPTS = 12;
    /** 网格最多加密到名义频率的多少倍；通过率低于它的倒数的类型达不到名义频率。 */
    public static final double MAX_BOOST = 32;
    /** 估通过率的抽样：原点周围 SAMPLE_SIDE × SAMPLE_SIDE 个点，间距 SAMPLE_STEP 格。 */
    private static final int SAMPLE_SIDE = 64;
    private static final int SAMPLE_STEP = 256;
    private static final int CACHE_LIMIT = 60_000;
    private static final String OCEAN = "#minecraft:is_ocean";

    private record CellKey(int type, int cellX, int cellZ) {}

    private final long seed;
    private final List<DepositType> types;
    private final Lithology lithology;
    private final Terrain terrain;
    private final ConcurrentHashMap<CellKey, Optional<DepositInstance>> cells = new ConcurrentHashMap<>();
    private final List<DepositInstance> forced = new CopyOnWriteArrayList<>();
    /** 各类型候选点的通过率，用到时才估（NaN 表示还没估）。 */
    private final double[] acceptance;
    /** 放置先后：order[k] 是第 k 个放的类型的下标；rank 是它的反查。 */
    private final int[] order;
    private final int[] rank;

    public DepositField(long worldSeed, List<DepositType> types, Lithology lithology, Terrain terrain) {
        this.seed = GeoNoise.mix(worldSeed ^ 0x4465706F736974L);
        this.types = List.copyOf(types);
        this.lithology = lithology;
        this.terrain = terrain;
        this.acceptance = new double[this.types.size()];
        java.util.Arrays.fill(acceptance, Double.NaN);
        Integer[] sorted = new Integer[this.types.size()];
        for (int index = 0; index < sorted.length; index++) sorted[index] = index;
        java.util.Arrays.sort(sorted, java.util.Comparator
                .comparingDouble((Integer index) -> this.types.get(index).frequency())
                .thenComparing(index -> this.types.get(index).id()));
        this.order = new int[sorted.length];
        this.rank = new int[sorted.length];
        for (int position = 0; position < sorted.length; position++) {
            order[position] = sorted[position];
            rank[sorted[position]] = position;
        }
    }

    /**
     * 某类矿床候选点的通过率：围岩、接触带、群系都对，且不在海洋群系里的比例。不受限制的类型只扣海洋。
     * 由种子决定，抽样点固定，所以同一世界每次算出的都一样。
     */
    public double acceptance(DepositType type) {
        int index = types.indexOf(type);
        return index < 0 ? 1 : acceptance(index);
    }

    private double acceptance(int typeIndex) {
        double known = acceptance[typeIndex];
        if (!Double.isNaN(known)) return known;
        DepositType type = types.get(typeIndex);
        int passed = 0;
        long salt = GeoNoise.hash(seed, 0x5a3b1e, 17);
        for (int i = 0; i < SAMPLE_SIDE; i++) {
            for (int j = 0; j < SAMPLE_SIDE; j++) {
                int x = (i - SAMPLE_SIDE / 2) * SAMPLE_STEP + (int) (GeoNoise.unit(salt, i, j) * SAMPLE_STEP);
                int z = (j - SAMPLE_SIDE / 2) * SAMPLE_STEP + (int) (GeoNoise.unit(salt + 1, i, j) * SAMPLE_STEP);
                if (hostMatches(type, x, z) && biomeMatches(type, x, z)) passed++;
            }
        }
        double share = passed / (double) (SAMPLE_SIDE * SAMPLE_SIDE);
        acceptance[typeIndex] = share;
        return share;
    }

    /** 网格用的候选点密度（每 1000×1000 格）：名义频率 ÷ 通过率，至多 {@link #MAX_BOOST} 倍。 */
    public double candidateDensity(DepositType type) {
        int index = types.indexOf(type);
        return index < 0 ? type.frequency() : candidateDensity(index);
    }

    private double candidateDensity(int typeIndex) {
        double frequency = types.get(typeIndex).frequency();
        if (frequency <= 0) return 0;
        return frequency / Math.max(acceptance(typeIndex), 1 / MAX_BOOST);
    }

    /** 放置的先后：频率小的类型先放，重叠时它占位。 */
    public List<DepositType> placementOrder() {
        List<DepositType> ordered = new ArrayList<>(order.length);
        for (int index : order) ordered.add(types.get(index));
        return ordered;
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
        // 返回的顺序就是写进世界的顺序：保底矿床最先，其余按放置先后；两处矿床争同一格时先写的占位
        for (DepositInstance instance : forced) {
            int reach = instance.type().reach();
            if (instance.x() >= minX - reach && instance.x() <= maxX + reach
                    && instance.z() >= minZ - reach && instance.z() <= maxZ + reach) {
                found.add(instance);
            }
        }
        for (int index : order) {
            DepositType type = types.get(index);
            if (type.frequency() <= 0) continue;
            int reach = type.reach();
            collect(index, minX - reach, minZ - reach, maxX + reach, maxZ + reach, found);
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

    /** 这个位置的围岩、接触带、群系是否合这类矿床的条件（校正步骤给保底矿床选址用）。 */
    public boolean suits(DepositType type, int x, int z) {
        return hostMatches(type, x, z) && biomeMatches(type, x, z);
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
        int cell = DepositType.cellSize(candidateDensity(typeIndex));
        int from = found.size();
        for (int cellX = Math.floorDiv(minX, cell); cellX <= Math.floorDiv(maxX, cell); cellX++) {
            for (int cellZ = Math.floorDiv(minZ, cell); cellZ <= Math.floorDiv(maxZ, cell); cellZ++) {
                DepositInstance instance = cell(typeIndex, cellX, cellZ);
                if (instance != null && instance.x() >= minX && instance.x() <= maxX
                        && instance.z() >= minZ && instance.z() <= maxZ) {
                    found.add(instance);
                }
            }
        }
        // 同一类型里的先后也固定下来，不随查询窗口变
        found.subList(from, found.size()).sort(java.util.Comparator.comparingInt(DepositInstance::x).thenComparingInt(DepositInstance::z));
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
        double density = candidateDensity(typeIndex);
        long cellSeed = GeoNoise.hash(seed ^ type.id().hashCode() * 0x9E3779B1L, cellX, cellZ);
        if (GeoNoise.unit(cellSeed) >= DepositType.cellChance(density)) {
            return null;
        }
        int cell = DepositType.cellSize(density);
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            int x = cellX * cell + (int) (GeoNoise.unit(cellSeed, attempt, 1) * cell);
            int z = cellZ * cell + (int) (GeoNoise.unit(cellSeed, attempt, 2) * cell);
            DepositInstance instance = candidate(type, cellSeed, attempt, x, z);
            if (instance == null) {
                // 第一个候选点决定这一格有没有矿：这样实得频率 = 候选点密度 × 通过率，不偏高也不偏低。
                // 之后的候选点只是给"撞上了别的矿床"找个让开的位置，同样要过全部条件。
                if (attempt == 0) return null;
                continue;
            }
            if (!collides(typeIndex, instance)) return instance;
        }
        return null;
    }

    /** 一个候选点过了全部条件就实例化，否则返回 null。 */
    private DepositInstance candidate(DepositType type, long cellSeed, int attempt, int x, int z) {
        if (type.minOriginDistance() > 0 && Math.hypot(x, z) < type.minOriginDistance()) return null;
        // 岩性最便宜，群系其次，地表高度最贵：按这个顺序筛
        if (!hostMatches(type, x, z) || !biomeMatches(type, x, z)) return null;
        int surface = terrain.surfaceY(x, z);
        if (type.biomes() == null && surface < terrain.seaLevel() - 6) return null; // 不放在深水下
        return DepositInstance.create(type, GeoNoise.hash(cellSeed, attempt, 3), x, surface, z);
    }

    /** 限群系的类型要在自己的群系里；不限的不放在海洋群系里。按海平面处的群系判断。 */
    private boolean biomeMatches(DepositType type, int x, int z) {
        return type.biomes() != null ? terrain.biomeMatches(type.biomes(), x, terrain.seaLevel(), z)
                : !terrain.biomeMatches(OCEAN, x, terrain.seaLevel(), z);
    }

    /** 矿体是否可能与先放的类型的某处矿床相交。只看排在前面的类型，所以解析不会成环。 */
    private boolean collides(int typeIndex, DepositInstance instance) {
        List<DepositInstance> near = new ArrayList<>();
        for (int position = 0; position < rank[typeIndex]; position++) {
            int other = order[position];
            DepositType otherType = types.get(other);
            if (otherType.frequency() <= 0) continue;
            int reach = instance.footprint() + otherType.reach();
            near.clear();
            collect(other, instance.x() - reach, instance.z() - reach, instance.x() + reach, instance.z() + reach, near);
            for (DepositInstance placed : near) {
                if (instance.mayOverlap(placed)) return true;
            }
        }
        return false;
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
