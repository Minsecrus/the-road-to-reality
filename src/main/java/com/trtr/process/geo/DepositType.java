package com.trtr.process.geo;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 一类矿床的全部参数（docs/015 矿床类型）。数据来自 data/&lt;ns&gt;/trtr/deposit/*.json，
 * 这里是不依赖 Minecraft 的表示，方块一律用 id 字符串。
 */
public record DepositType(
        String id,
        /** 每 1000×1000 格的期望个数；0 表示不自然生成（只由校正步骤放置）。 */
        double frequency,
        /** 围岩；空表示不限。 */
        List<RockType> hosts,
        /** 接触带条件：中心周围 radius 格内要有这些岩石之一。 */
        List<RockType> nearRocks,
        int nearRadius,
        /** 群系条件：{@code #标签} 或群系 id；null 不限。 */
        String biomes,
        Shape shape,
        Range bodies,
        double spread,
        /** 矿体顶面在锚点地表以下的深度。 */
        Range top,
        /** 分带深度从当地地表量（风化成因）还是从矿体顶面量（地层成因）。 */
        boolean zonesFromSurface,
        /** 岩石以外还能被矿体替换的方块 id。 */
        Set<String> extraReplace,
        /** 矿体内成矿的比例，浸染状矿床小于 1。 */
        double fill,
        double gradeBias,
        /** 每往下 100 格品位高出多少：热液从深处上来，根部最热最浓。 */
        double richerBelow,
        /** 浅处矿体正下方另有的大矿体；没有是 null。 */
        Deep deep,
        List<Zone> zones,
        List<Accessory> accessories,
        Indicator floatStones,
        Indicator plant,
        String placerMineral,
        int placerRange) {

    public enum Kind { VEIN, LAYER, LENS, PIPE }

    public record Range(double min, double max) {
        public static Range of(double value) {
            return new Range(value, value);
        }

        public double pick(double unit) {
            return min + (max - min) * unit;
        }
    }

    /**
     * 形状参数。VEIN：length 走向长、thickness 厚、depth 延深、dip 倾角（度）。
     * LAYER：radius 水平半径、thickness 厚；followSurface 时贴着当地地表起伏（结壳）。
     * LENS：radius 水平半径、thickness 垂向全厚。PIPE：radius 半径、depth 高。
     */
    public record Shape(Kind kind, Range length, Range thickness, Range depth, Range dip, Range radius, boolean followSurface) {}

    /** 深处的矿体（只用于 LENS）：顶面的深度、个数，水平和垂向都放大 scale 倍。 */
    public record Deep(Range top, Range count, double scale) {}

    public record OreEntry(String block, double weight, double gradeBias) {}

    /** 一个带：深度区间 [from, to)，to 为无穷大表示向下不封口。 */
    public record Zone(String name, double from, double to, List<OreEntry> ores, double patch) {
        /** 带内各种矿石成团出现，默认每 3 格一个小团。 */
        public static final double DEFAULT_PATCH = 3;

        public Zone(String name, double from, double to, List<OreEntry> ores) {
            this(name, from, to, ores, DEFAULT_PATCH);
        }
    }

    /** 层状矿体的顶板、底板伴生层（煤层下的耐火黏土、上面的菱铁矿结核）。 */
    public record Accessory(String block, boolean below, int thickness, double chance) {}

    /** 地表迹象：转石或指示植物。density 是矿体正上方每格的概率，向外按距离衰减到 radius。 */
    public record Indicator(String block, int radius, double density) {}

    /** 水平方向上矿体与迹象可能伸出中心多远，用来决定一个区块要查哪些网格。 */
    public int reach() {
        int indicator = Math.max(floatStones == null ? 0 : floatStones.radius(), plant == null ? 0 : plant.radius());
        return (int) Math.ceil(size() + indicator);
    }

    /** 矿体自己伸出中心多远。大的先占位，小的见缝插针（{@link DepositField}）。 */
    public double size() {
        double body = switch (shape.kind()) {
            case VEIN -> shape.length().max() / 2 + shape.depth().max() / Math.tan(Math.toRadians(Math.max(20, shape.dip().min()))) + 6;
            // 长短轴比至多 1.6，边缘再有两成起伏：与 DepositInstance 的包围半径（half × ratio × 1.25 + 3）取齐
            case LAYER, LENS -> shape.radius().max() * (deep == null ? 1 : Math.max(1, deep.scale())) * 2.0 + 4;
            case PIPE -> shape.radius().max() * 1.35 + shape.depth().max() * 0.2 + 4;
        };
        return body + spread;
    }

    /** 网格边长：让每格期望个数约 0.5。 */
    public int cellSize() {
        return cellSize(frequency);
    }

    /** 一个网格里出现矿床的概率，与 cellSize 合起来还原 frequency。 */
    public double cellChance() {
        return cellChance(frequency);
    }

    /** 按给定的候选点密度（每 1000×1000 格）算网格边长；{@link DepositField} 用补偿过围岩、群系淘汰率的密度来调。 */
    public static int cellSize(double perSquareKilometre) {
        if (perSquareKilometre <= 0) return 1024;
        return (int) Math.max(96, Math.min(4096, Math.round(Math.sqrt(0.5e6 / perSquareKilometre))));
    }

    public static double cellChance(double perSquareKilometre) {
        double cell = cellSize(perSquareKilometre);
        return Math.min(1.0, perSquareKilometre * cell * cell / 1e6);
    }

    /** 这类矿床的位置是否受围岩、接触带或群系限制。 */
    public boolean restricted() {
        return !hosts.isEmpty() || !nearRocks.isEmpty() || biomes != null;
    }

    public static Builder builder(String id, Kind kind) {
        return new Builder(id, kind);
    }

    public static final class Builder {
        private final String id;
        private final Kind kind;
        private double frequency = 1;
        private List<RockType> hosts = List.of();
        private List<RockType> nearRocks = List.of();
        private int nearRadius;
        private String biomes;
        private Range length = Range.of(0), thickness = Range.of(2), depth = Range.of(0), dip = Range.of(90), radius = Range.of(0);
        private boolean followSurface;
        private Range bodies = Range.of(1);
        private double spread;
        private Range top = Range.of(0);
        private boolean zonesFromSurface;
        private Set<String> extraReplace = Set.of();
        private double fill = 1;
        private double gradeBias;
        private double richerBelow;
        private Deep deep;
        private final List<Zone> zones = new ArrayList<>();
        private final List<Accessory> accessories = new ArrayList<>();
        private Indicator floatStones, plant;
        private String placerMineral;
        private int placerRange;

        private Builder(String id, Kind kind) {
            this.id = id;
            this.kind = kind;
        }

        public Builder frequency(double value) { frequency = value; return this; }
        public Builder hosts(List<RockType> value) { hosts = List.copyOf(value); return this; }
        public Builder near(List<RockType> rocks, int radius) { nearRocks = List.copyOf(rocks); nearRadius = radius; return this; }
        public Builder biomes(String value) { biomes = value; return this; }
        public Builder length(double min, double max) { length = new Range(min, max); return this; }
        public Builder thickness(double min, double max) { thickness = new Range(min, max); return this; }
        public Builder depth(double min, double max) { depth = new Range(min, max); return this; }
        public Builder dip(double min, double max) { dip = new Range(min, max); return this; }
        public Builder radius(double min, double max) { radius = new Range(min, max); return this; }
        public Builder followSurface(boolean value) { followSurface = value; return this; }
        public Builder bodies(double min, double max, double spreadBlocks) { bodies = new Range(min, max); spread = spreadBlocks; return this; }
        public Builder top(double min, double max) { top = new Range(min, max); return this; }
        public Builder zonesFromSurface(boolean value) { zonesFromSurface = value; return this; }
        public Builder extraReplace(Set<String> value) { extraReplace = Set.copyOf(value); return this; }
        public Builder fill(double value) { fill = value; return this; }
        public Builder gradeBias(double value) { gradeBias = value; return this; }
        public Builder richerBelow(double value) { richerBelow = value; return this; }
        public Builder deep(Deep value) { deep = value; return this; }
        public Builder zone(String name, double from, double to, OreEntry... ores) { zones.add(new Zone(name, from, to, List.of(ores))); return this; }
        public Builder zone(Zone zone) { zones.add(zone); return this; }
        public Builder accessory(String block, boolean below, int thick, double chance) { accessories.add(new Accessory(block, below, thick, chance)); return this; }
        public Builder floatStones(String block, int radiusBlocks, double density) { floatStones = new Indicator(block, radiusBlocks, density); return this; }
        public Builder plant(String block, int radiusBlocks, double density) { plant = new Indicator(block, radiusBlocks, density); return this; }
        public Builder placer(String mineral, int range) { placerMineral = mineral; placerRange = range; return this; }

        public DepositType build() {
            if (zones.isEmpty()) {
                throw new IllegalStateException("矿床 " + id + " 没有分带");
            }
            return new DepositType(id, frequency, hosts, nearRocks, nearRadius, biomes,
                    new Shape(kind, length, thickness, depth, dip, radius, followSurface), bodies, spread, top,
                    zonesFromSurface, extraReplace, fill, gradeBias, richerBelow, deep, List.copyOf(zones), List.copyOf(accessories),
                    floatStones, plant, placerMineral, placerRange);
        }
    }
}
