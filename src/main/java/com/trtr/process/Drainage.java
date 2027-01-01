package com.trtr.process;

import java.util.Arrays;

/**
 * 水往哪儿流（docs/058）：从海岸、河道和各处的干湿推出整张水系，不用看方块，也就不用加载区块。纯 Java。
 *
 * <p>地图按区块（16 米见方）分格。每一格找一条到海最省事的路：顺着河道走便宜，翻过陆地贵。
 * 最省的路拼起来是一片树，树上的每一格只有一个下游，绝不打圈，支流自己会汇到干流里。
 * 这是地理信息软件划流域的最小代价法（GRASS 的 r.watershed，Ehlschlaeger 1989）。原版的河本来就是地形的谷底，
 * 离河越远地越高，所以“流进最近的河”和照高程划出来的流域大体一样。
 *
 * <p>流量 = 上游各格的径流加起来。径流是雨减去蒸发，用 Turc（1954）的年蒸发公式。
 * 坡降照 Flint 的关系，水越大坡越缓；从河口往上加，就是每一段比海面高多少。
 */
public final class Drainage {
    public enum Ground { LAND, RIVER, SEA }

    /** 一格地：是陆地、河还是海，每年流走多深的水（mm）。 */
    public record Spot(Ground ground, double runoffMm) {}

    /** 要勘察的地方。坐标都是区块坐标。 */
    public interface Terrain {
        Spot at(int x, int z);

        /** 这个世界里有没有河、有没有海。没有就不必勘察。 */
        default boolean hasRivers() {
            return true;
        }
    }

    /** 一格 16×16 米。 */
    public static final int CELL = 16;
    /**
     * 原版的河宽照真的画，流域却小得多：二十来米宽的河现实里要有一两千平方公里的流域，这里只有一两平方公里。
     * 为玩法选的数：一平方米地当三千平方米用，这样算出的流量和看见的河宽对得上（宽度 ≈ 4.8√流量，Leopold、Maddock 1953）。
     */
    public static final double CATCHMENT_SCALE = 3000;
    /** 原版的山在竖直方向压扁到约六分之一（同 {@link AirTemperature#LAPSE_K_PER_BLOCK}）。水平方向按流域面积的平方根缩，坡降就陡这么多倍。 */
    public static final double SLOPE_SCALE = Math.sqrt(CATCHMENT_SCALE) / 6;
    /** 平均流量 10 m³/s 的河，真实坡降约万分之六；流量每大十倍，坡降减到四成（Flint 1974，凹度 0.4～0.5）。 */
    private static final double SLOPE_AT_10 = 0.0006;
    private static final double SLOPE_EXPONENT = -0.4;

    /** 走一格陆地顶走几格河道。 */
    private static final float LAND_COST = 6;
    private static final int[] DX = {0, 1, 1, 1, 0, -1, -1, -1};
    private static final int[] DZ = {-1, -1, 0, 1, 1, 1, 0, -1};
    private static final byte NO_WAY = -1;
    private static final double SECONDS_PER_YEAR = 365.25 * 86_400;

    /** 勘察好的一块。下游、平均流量、比海面高多少，都按格记着。 */
    public static final class Map {
        private final int originX;
        private final int originZ;
        private final int size;
        private final byte[] ground;
        private final byte[] next;
        private final float[] flow;
        private final float[] rise;

        private Map(int originX, int originZ, int size) {
            this.originX = originX;
            this.originZ = originZ;
            this.size = size;
            ground = new byte[size * size];
            next = new byte[size * size];
            flow = new float[size * size];
            rise = new float[size * size];
            Arrays.fill(next, NO_WAY);
        }

        private int index(int x, int z) {
            return (z - originZ) * size + x - originX;
        }

        public boolean covers(int x, int z) {
            return x >= originX && z >= originZ && x < originX + size && z < originZ + size;
        }

        public Ground ground(int x, int z) {
            return Ground.values()[ground[index(x, z)]];
        }

        /** 下游那一格在哪个方向，0～7；没有下游（海、不通海的世界）是 −1。 */
        public int direction(int x, int z) {
            return next[index(x, z)];
        }

        /** 常年平均流量，每游戏秒多少毫桶。 */
        public double flowMb(int x, int z) {
            return flow[index(x, z)];
        }

        /** 这一段河（陆地按它流进的那段河）的水面比海面高多少，米。原版把所有的河都画在海平面上，这一份落差画不出来。 */
        public double rise(int x, int z) {
            return rise[index(x, z)];
        }
    }

    public static int dx(int direction) {
        return DX[direction];
    }

    public static int dz(int direction) {
        return DZ[direction];
    }

    /** 年径流深，mm。年雨量和年蒸发都由群系的气温、湿度推出。 */
    public static double runoffMm(double meanK, double downfall) {
        double celsius = meanK - 273.15;
        // 热的空气装得下更多的水汽：同样的湿度参数，热带一年下的雨是寒带的三四倍。两头对着马瑙斯和阿尔汉格尔斯克。
        double rain = 100 + Math.max(0, downfall) * 750 * Math.exp(0.048 * (celsius - 1.9));
        double warmth = Math.max(50, 300 + 25 * celsius + 0.05 * celsius * celsius * celsius);
        double ratio = rain / warmth;
        double evaporation = ratio < 0.316 ? rain : rain / Math.sqrt(0.9 + ratio * ratio);
        return Math.max(0, rain - evaporation);
    }

    /** 一格地面每游戏秒流走的水，mB。 */
    public static double runoffMb(double runoffMm) {
        double cubicMetresPerSecond = runoffMm / 1000 * CELL * CELL / SECONDS_PER_YEAR * CATCHMENT_SCALE;
        return WaterScale.mbPerSecond(cubicMetresPerSecond);
    }

    /** 平均流量这么大的河，每走一米降多少米。 */
    public static double slope(double flowMb) {
        double flow = Math.max(0.01, WaterScale.cubicMetresPerSecond(flowMb));
        return SLOPE_AT_10 * SLOPE_SCALE * Math.pow(flow / 10, SLOPE_EXPONENT);
    }

    /**
     * 勘察以 (coreX, coreZ) 为角、边长 core 的一块。四周多看 margin 格，好把上游的流域和出海的路都看全；
     * 一路看不见海，就再往外看，直到 maxMargin。到那里还没有海，就让水从边上流出去。
     */
    public static Map survey(Terrain terrain, int coreX, int coreZ, int core, int margin, int maxMargin) {
        Map result = new Map(coreX, coreZ, core);
        if (!terrain.hasRivers()) {
            for (int z = 0; z < core; z++) {
                for (int x = 0; x < core; x++) result.ground[z * core + x] = (byte) terrain.at(coreX + x, coreZ + z).ground().ordinal();
            }
            return result;
        }
        int around = margin;
        while (true) {
            int size = core + 2 * around;
            int fromX = coreX - around;
            int fromZ = coreZ - around;
            byte[] ground = new byte[size * size];
            float[] own = new float[size * size];
            boolean sea = false;
            for (int z = 0; z < size; z++) {
                for (int x = 0; x < size; x++) {
                    Spot here = terrain.at(fromX + x, fromZ + z);
                    ground[z * size + x] = (byte) here.ground().ordinal();
                    if (here.ground() == Ground.SEA) sea = true;
                    else own[z * size + x] = (float) runoffMb(here.runoffMm());
                }
            }
            if (!sea && around < maxMargin) {
                around = Math.min(maxMargin, around * 2);
                continue;
            }
            route(result, ground, own, fromX, fromZ, size, around, sea);
            return result;
        }
    }

    private static void route(Map result, byte[] ground, float[] own, int fromX, int fromZ, int size, int around, boolean sea) {
        int cells = size * size;
        float[] cost = new float[cells];
        Arrays.fill(cost, Float.POSITIVE_INFINITY);
        byte[] next = new byte[cells];
        Arrays.fill(next, NO_WAY);
        int[] order = new int[cells];
        int settled = 0;
        Heap heap = new Heap(cells / 4);
        for (int i = 0; i < cells; i++) {
            int x = i % size;
            int z = i / size;
            boolean outlet = sea ? ground[i] == Ground.SEA.ordinal() : x == 0 || z == 0 || x == size - 1 || z == size - 1;
            if (outlet) {
                cost[i] = 0;
                heap.push(0, i);
            }
        }
        boolean[] done = new boolean[cells];
        while (heap.size > 0) {
            int cell = heap.pop();
            if (done[cell]) continue;
            done[cell] = true;
            order[settled++] = cell;
            int x = cell % size;
            int z = cell / size;
            for (int direction = 0; direction < 8; direction++) {
                int nx = x + DX[direction];
                int nz = z + DZ[direction];
                if (nx < 0 || nz < 0 || nx >= size || nz >= size) continue;
                int neighbour = nz * size + nx;
                if (done[neighbour]) continue;
                float length = (direction & 1) == 0 ? 1 : 1.41421356F;
                // 每一格自己的一点起伏，由坐标定，哪一块来勘察都一样：平地上的水路才不会全是直线。
                float rough = 1 + 0.25F * hash(fromX + nx, fromZ + nz);
                float step = length * (ground[neighbour] == Ground.RIVER.ordinal() ? 1 + 0.05F * (rough - 1) : LAND_COST * rough);
                float total = cost[cell] + step;
                if (total < cost[neighbour]) {
                    cost[neighbour] = total;
                    next[neighbour] = (byte) ((direction + 4) & 7);
                    heap.push(total, neighbour);
                }
            }
        }
        float[] first = gather(own, next, order, settled, size);
        // 一条河有两三格宽，并排的几股各走各的。再走一遍：每格河水都往下游邻格里周围水最多的那一格去，几股就并成河心一条主流。
        // 只往代价更小的格子走，所以仍然不会打圈。
        for (int i = 0; i < settled; i++) {
            int cell = order[i];
            if (next[cell] == NO_WAY || ground[cell] != Ground.RIVER.ordinal()) continue;
            int x = cell % size;
            int z = cell / size;
            float most = -1;
            for (int direction = 0; direction < 8; direction++) {
                int nx = x + DX[direction];
                int nz = z + DZ[direction];
                if (nx < 0 || nz < 0 || nx >= size || nz >= size) continue;
                int neighbour = nz * size + nx;
                if (cost[neighbour] >= cost[cell] - 0.5F || ground[neighbour] != Ground.RIVER.ordinal()) continue;
                float nearby = first[neighbour] * 0.01F;
                for (int beside = -1; beside <= 1; beside++) {
                    for (int along = -1; along <= 1; along++) {
                        int bx = nx + along;
                        int bz = nz + beside;
                        if (bx >= 0 && bz >= 0 && bx < size && bz < size && ground[bz * size + bx] == Ground.RIVER.ordinal()) nearby += first[bz * size + bx];
                    }
                }
                if (nearby > most) {
                    most = nearby;
                    next[cell] = (byte) direction;
                }
            }
        }
        float[] flow = gather(own, next, order, settled, size);
        float[] rise = new float[cells];
        for (int i = 0; i < settled; i++) {
            int cell = order[i];
            if (next[cell] == NO_WAY) continue;
            int below = cell + DX[next[cell]] + size * DZ[next[cell]];
            rise[cell] = rise[below];
            if (ground[cell] == Ground.RIVER.ordinal()) {
                double metres = CELL * ((next[cell] & 1) == 0 ? 1 : 1.41421356);
                rise[cell] += (float) (metres * slope(flow[cell]));
            }
        }
        for (int z = 0; z < result.size; z++) {
            int from = (z + around) * size + around;
            System.arraycopy(ground, from, result.ground, z * result.size, result.size);
            System.arraycopy(next, from, result.next, z * result.size, result.size);
            System.arraycopy(flow, from, result.flow, z * result.size, result.size);
            System.arraycopy(rise, from, result.rise, z * result.size, result.size);
        }
    }

    /** 从最远的格子往海边加：每格的水 = 自己的径流 + 上游流来的。order 是离海由近到远。 */
    private static float[] gather(float[] own, byte[] next, int[] order, int settled, int size) {
        float[] flow = own.clone();
        for (int i = settled - 1; i >= 0; i--) {
            int cell = order[i];
            if (next[cell] != NO_WAY) flow[cell + DX[next[cell]] + size * DZ[next[cell]]] += flow[cell];
        }
        return flow;
    }

    /** 由坐标定的 0～1。 */
    private static float hash(int x, int z) {
        long mixed = (x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL) * 0xBF58476D1CE4E5B9L;
        return (mixed >>> 40) / (float) (1 << 24);
    }

    /** 按代价从小到大取；代价相同先放进去的先取，结果不随实现变。 */
    private static final class Heap {
        private float[] keys;
        private int[] values;
        private int size;

        Heap(int capacity) {
            keys = new float[Math.max(16, capacity)];
            values = new int[keys.length];
        }

        void push(float key, int value) {
            if (size == keys.length) {
                keys = Arrays.copyOf(keys, size * 2);
                values = Arrays.copyOf(values, size * 2);
            }
            int at = size++;
            while (at > 0) {
                int parent = (at - 1) >> 1;
                if (keys[parent] < key || keys[parent] == key && values[parent] <= value) break;
                keys[at] = keys[parent];
                values[at] = values[parent];
                at = parent;
            }
            keys[at] = key;
            values[at] = value;
        }

        int pop() {
            int top = values[0];
            float key = keys[--size];
            int value = values[size];
            int at = 0;
            while (true) {
                int child = 2 * at + 1;
                if (child >= size) break;
                if (child + 1 < size && (keys[child + 1] < keys[child] || keys[child + 1] == keys[child] && values[child + 1] < values[child])) child++;
                if (key < keys[child] || key == keys[child] && value <= values[child]) break;
                keys[at] = keys[child];
                values[at] = values[child];
                at = child;
            }
            keys[at] = key;
            values[at] = value;
            return top;
        }
    }

    private Drainage() {}
}
