package com.trtr.process.geo;

import java.util.List;

import com.trtr.process.Ores;
import com.trtr.process.geo.DepositType.Kind;

/**
 * 一处具体的矿床：类型 + 中心 + 种子，几何参数全部由种子推出。{@link #sample} 是纯函数，
 * 给出任一格是否属于矿体、属于哪个带、是什么矿、什么品位，所以矿床跨区块不会错位（docs/015 生成实现要点）。
 */
public final class DepositInstance {
    /** 出露的矿脉可以随地形升到锚点以上多高。 */
    public static final int RISE = 40;

    public record Sample(String block, Ores.Grade grade, int zone, double coreDistance, boolean accessory) {}

    private record Body(double cx, double cz, double topY, double sx, double sz, double half, double thickness,
            double extent, double cot, double ratio, double tiltX, double tiltZ, long seed, double wide, double low, double high) {}

    private record Hit(double n, double depthBelowTop) {}

    private final DepositType type;
    private final long seed;
    private final int x;
    private final int surfaceY;
    private final int z;
    private final Body[] bodies;
    private final int minX, maxX, minZ, maxZ, minY, maxY;

    private DepositInstance(DepositType type, long seed, int x, int surfaceY, int z) {
        this.type = type;
        this.seed = seed;
        this.x = x;
        this.surfaceY = surfaceY;
        this.z = z;
        DepositType.Shape shape = type.shape();
        Kind kind = shape.kind();
        int count = Math.max(1, (int) Math.round(type.bodies().pick(roll(0))));
        double strike = roll(1) * Math.PI;
        // 深处的矿体排在浅的后面：浅处的骰子不变，浅矿体就是它的线索
        DepositType.Deep deep = type.deep();
        int shallow = count;
        if (deep != null) count += (int) Math.round(deep.count().pick(roll(2)));
        this.bodies = new Body[count];
        double reach = 0;
        double low = Double.MAX_VALUE;
        double high = -Double.MAX_VALUE;
        for (int index = 0; index < count; index++) {
            int base = 16 + index * 16;
            double angle = strike + (index == 0 ? 0 : (roll(base) - 0.5) * 0.3);
            double sx = Math.cos(angle);
            double sz = Math.sin(angle);
            double cx = x + 0.5;
            double cz = z + 0.5;
            boolean below = index >= shallow;
            double topY = surfaceY - 1 - (below ? deep.top() : type.top()).pick(roll(base + 1));
            if (index > 0) {
                switch (kind) {
                    case VEIN -> {
                        double across = (roll(base + 2) - 0.5) * 2 * type.spread();
                        double along = (roll(base + 3) - 0.5) * type.spread();
                        cx += -sz * across + sx * along;
                        cz += sx * across + sz * along;
                    }
                    case LAYER -> topY -= index * type.spread();
                    case LENS, PIPE -> {
                        double distance = Math.sqrt(roll(base + 2)) * type.spread();
                        double bearing = roll(base + 3) * Math.PI * 2;
                        cx += Math.cos(bearing) * distance;
                        cz += Math.sin(bearing) * distance;
                        if (kind == Kind.LENS) topY -= (roll(base + 4) - 0.5) * type.spread() * 0.5;
                    }
                }
            }
            double scale = below ? deep.scale() : 1;
            double thickness = scale * shape.thickness().pick(roll(base + 5));
            double half = kind == Kind.VEIN ? shape.length().pick(roll(base + 6)) / 2 : scale * shape.radius().pick(roll(base + 6));
            double extent = shape.depth().pick(roll(base + 7));
            double cot = 1.0 / Math.tan(Math.toRadians(shape.dip().pick(roll(base + 8))));
            if (roll(base + 9) < 0.5) cot = -cot;
            double ratio = 1.0 + 0.6 * roll(base + 10);
            double tiltX = (roll(base + 11) - 0.5) * 0.3;
            double tiltZ = (roll(base + 12) - 0.5) * 0.3;
            double horizontal = switch (kind) {
                case VEIN -> half + extent * Math.abs(cot) + thickness + 4;
                case LAYER, LENS -> half * ratio * 1.25 + 3;
                case PIPE -> half * 1.25 + 0.15 * extent + 3;
            };
            reach = Math.max(reach, Math.hypot(cx - x, cz - z) + horizontal);
            double bottom = switch (kind) {
                case VEIN, PIPE -> topY - extent - 1;
                case LAYER -> topY - thickness - 6 - accessoryDepth(true);
                case LENS -> topY - thickness - 3;
            };
            double roof = switch (kind) {
                case VEIN -> type.top().max() <= 0 ? topY + RISE : topY + 1;
                case LAYER -> topY + 4 + accessoryDepth(false);
                case LENS, PIPE -> topY + 2;
            };
            bodies[index] = new Body(cx, cz, topY, sx, sz, half, thickness, extent, cot, ratio, tiltX, tiltZ,
                    GeoNoise.hash(seed, 7, index), horizontal, bottom, roof);
            low = Math.min(low, bottom);
            high = Math.max(high, roof);
        }
        int margin = (int) Math.ceil(reach);
        this.minX = x - margin;
        this.maxX = x + margin;
        this.minZ = z - margin;
        this.maxZ = z + margin;
        boolean crust = shape.followSurface();
        this.minY = crust ? Integer.MIN_VALUE : (int) Math.floor(low);
        this.maxY = crust ? Integer.MAX_VALUE : (int) Math.ceil(high);
    }

    /** surfaceY：中心处地面以上第一格空气的高度。 */
    public static DepositInstance create(DepositType type, long seed, int x, int surfaceY, int z) {
        return new DepositInstance(type, seed, x, surfaceY, z);
    }

    public DepositType type() { return type; }
    public long seed() { return seed; }
    public int x() { return x; }
    public int surfaceY() { return surfaceY; }
    public int z() { return z; }
    public int minX() { return minX; }
    public int maxX() { return maxX; }
    public int minZ() { return minZ; }
    public int maxZ() { return maxZ; }

    /** 矿体的水平包围半径（从中心量）。 */
    public int footprint() { return maxX - x; }

    /**
     * 两处矿床的矿体是否可能占同一格：有两个矿体水平包围圆相交，按锚点地表算的垂向范围也相交。
     * 一个一个矿体比：浅处一团、深处一团的矿床，中间那段空着的岩石不算它占的。
     * 偏保守（包围圆比矿体大），用来在放置时让后来者让开（{@link DepositField}）。
     */
    public boolean mayOverlap(DepositInstance other) {
        double reach = footprint() + other.footprint();
        double dx = x - other.x, dz = z - other.z;
        if (dx * dx + dz * dz >= reach * reach) return false;
        for (Body body : bodies) {
            for (Body theirs : other.bodies) {
                double tx = theirs.cx() - body.cx(), tz = theirs.cz() - body.cz();
                if (Math.hypot(tx, tz) < wide(body, tx, tz) + other.wide(theirs, tx, tz)
                        && low(body) <= other.high(theirs) && other.low(theirs) <= high(body)) return true;
            }
        }
        return false;
    }

    /** 矿体朝 (tx, tz) 方向伸出多远：层和透镜体是椭圆，矿脉是沿走向长、横向窄的一条。 */
    private double wide(Body body, double tx, double tz) {
        double distance = Math.hypot(tx, tz);
        if (distance < 1) return body.wide();
        double u = Math.abs(tx * body.sx() + tz * body.sz()) / distance;
        double v = Math.abs(-tx * body.sz() + tz * body.sx()) / distance;
        return switch (type.shape().kind()) {
            case LAYER, LENS -> 1.18 / Math.hypot(u / body.half(), v / (body.half() * body.ratio())) + 2;
            case VEIN -> {
                double across = Math.max(body.extent(), type.top().max() <= 0 ? RISE : 0) * Math.abs(body.cot()) + body.thickness() + 3;
                yield Math.min((body.half() + 2) / Math.max(u, 1e-6), across / Math.max(v, 1e-6));
            }
            case PIPE -> body.wide();
        };
    }

    private double low(Body body) {
        return type.shape().followSurface() ? minY(surfaceY) : body.low();
    }

    private double high(Body body) {
        return type.shape().followSurface() ? maxY(surfaceY) : Math.min(body.high(), surfaceY - 1);
    }

    /** 这一柱里矿体可能出现的最低、最高 y（含）。localSurface 是该柱地面以上第一格空气。 */
    public int minY(int localSurface) {
        return minY != Integer.MIN_VALUE ? minY
                : localSurface - 3 - (int) Math.ceil(type.top().max() + type.shape().thickness().max()
                        + (type.bodies().max() - 1) * type.spread()) - accessoryDepth(true);
    }

    public int maxY(int localSurface) {
        return Math.min(maxY, localSurface - 1);
    }

    /** 快速排除：这一柱在任何高度都不会碰到矿体。 */
    public boolean columnMayContain(int px, int pz) {
        if (px < minX || px > maxX || pz < minZ || pz > maxZ) return false;
        for (Body body : bodies) {
            double dx = px + 0.5 - body.cx();
            double dz = pz + 0.5 - body.cz();
            double u = dx * body.sx() + dz * body.sz();
            double v = -dx * body.sz() + dz * body.sx();
            boolean near = switch (type.shape().kind()) {
                case VEIN -> {
                    double lean = body.extent() * body.cot();
                    double rise = -RISE * body.cot();
                    double margin = body.thickness() + 4;
                    yield Math.abs(u) <= body.half() + 1
                            && v >= Math.min(Math.min(lean, rise), 0) - margin && v <= Math.max(Math.max(lean, rise), 0) + margin;
                }
                case LAYER, LENS -> u * u + v * v <= sq(body.half() * body.ratio() * 1.25 + 2);
                case PIPE -> u * u + v * v <= sq(body.half() * 1.25 + 0.15 * body.extent() + 2);
            };
            if (near) return true;
        }
        return false;
    }

    /**
     * 某一格的矿化。localSurface 是该柱地面以上第一格空气的 y（风化分带和结壳都跟着当地地形走）。
     * 不属于矿体时返回 null。
     */
    public Sample sample(int px, int py, int pz, int localSurface) {
        Hit best = null;
        for (Body body : bodies) {
            Hit hit = hit(body, px, py, pz, localSurface);
            if (hit != null && (best == null || hit.n() < best.n())) best = hit;
        }
        if (best == null) {
            return accessory(px, py, pz, localSurface);
        }
        if (type.fill() < 1) {
            double keep = type.fill() * (1.4 - 0.8 * best.n());
            if (GeoNoise.unit(seed + 11, px, py, pz) >= keep) return null;
        }
        double depth = type.zonesFromSurface() ? localSurface - 1 - py : best.depthBelowTop();
        depth = Math.max(0, depth + 1.5 * GeoNoise.value2(seed + 77, px / 9.0, pz / 9.0));
        List<DepositType.Zone> zones = type.zones();
        for (int index = 0; index < zones.size(); index++) {
            DepositType.Zone zone = zones.get(index);
            if (depth >= zone.from() && depth < zone.to()) {
                DepositType.OreEntry entry = pick(zone, index, px, py, pz);
                return new Sample(entry.block(), grade(best.n(), entry.gradeBias(), px, py, pz), index, best.n(), false);
            }
        }
        return null;
    }

    /** 指定方块在这一格应有的品位（原版矿石方块没有品位状态，掉落时按位置重算）。不在矿体内返回 null。 */
    public Ores.Grade gradeFor(int px, int py, int pz, String block) {
        Hit best = null;
        for (Body body : bodies) {
            Hit hit = hit(body, px, py, pz, py + 1);
            if (hit != null && (best == null || hit.n() < best.n())) best = hit;
        }
        if (best == null) return null;
        for (DepositType.Zone zone : type.zones()) {
            for (DepositType.OreEntry entry : zone.ores()) {
                if (entry.block().equals(block)) return grade(best.n(), entry.gradeBias(), px, py, pz);
            }
        }
        return null;
    }

    /** 到矿体地表投影的水平距离；矿体正上方为 0。 */
    public double horizontalDistance(int px, int pz) {
        double nearest = Double.MAX_VALUE;
        for (Body body : bodies) {
            double dx = px + 0.5 - body.cx();
            double dz = pz + 0.5 - body.cz();
            double distance;
            if (type.shape().kind() == Kind.VEIN) {
                double u = dx * body.sx() + dz * body.sz();
                double v = -dx * body.sz() + dz * body.sx();
                distance = Math.hypot(Math.max(0, Math.abs(u) - body.half()), Math.max(0, Math.abs(v) - body.thickness() / 2));
            } else {
                distance = Math.max(0, Math.hypot(dx, dz) - body.half());
            }
            nearest = Math.min(nearest, distance);
        }
        return nearest;
    }

    private Hit hit(Body body, int px, int py, int pz, int localSurface) {
        double dx = px + 0.5 - body.cx();
        double dz = pz + 0.5 - body.cz();
        double u = dx * body.sx() + dz * body.sz();
        double v = -dx * body.sz() + dz * body.sx();
        DepositType.Shape shape = type.shape();
        switch (shape.kind()) {
            case VEIN -> {
                double d = body.topY() - py;
                if (d > body.extent() || d < (type.top().max() <= 0 ? -RISE : 0) || Math.abs(u) > body.half()) return null;
                double along = u / body.half();
                double down = Math.max(0, d) / body.extent();
                double halfThickness = body.thickness() / 2 * Math.sqrt(Math.max(0, 1 - along * along))
                        * Math.sqrt(Math.max(0, 1 - down * down * down));
                if (halfThickness < 0.5) return null;
                double centre = d * body.cot() + 1.5 * GeoNoise.value2(body.seed(), u / 18.0, d / 18.0);
                double across = Math.abs(v - centre) / halfThickness;
                return across > 1 ? null : new Hit(Math.max(across, Math.max(along * along, down * down)), Math.max(0, d));
            }
            case LAYER -> {
                double r = Math.hypot(u / body.half(), v / (body.half() * body.ratio()))
                        * (1 + 0.18 * GeoNoise.value2(body.seed() + 7, px / 30.0, pz / 30.0));
                if (r >= 1) return null;
                int top = slabTop(body, px, pz, localSurface);
                int thick = slabThickness(body, px, pz, r);
                int dv = top - py;
                if (dv < 0 || dv >= thick) return null;
                return new Hit(Math.max(r, 0.8 * Math.abs(2 * (dv + 0.5) / thick - 1)), dv);
            }
            case LENS -> {
                double half = body.thickness() / 2;
                double w = body.topY() - half - py;
                double n = Math.sqrt(sq(u / body.half()) + sq(v / (body.half() * body.ratio())) + sq(w / half))
                        + 0.18 * GeoNoise.value3(body.seed() + 8, px / 7.0, py / 7.0, pz / 7.0);
                return n > 1 ? null : new Hit(Math.max(0, n), body.topY() - py);
            }
            case PIPE -> {
                double d = body.topY() - py;
                if (d < 0 || d > body.extent()) return null;
                double ax = dx - body.tiltX() * d;
                double az = dz - body.tiltZ() * d;
                double r = Math.hypot(ax, az) / (body.half() * (1 + 0.15 * GeoNoise.value3(body.seed() + 9, px / 12.0, py / 20.0, pz / 12.0)));
                double down = d / body.extent();
                return r > 1 ? null : new Hit(Math.max(r, down * down * down), d);
            }
            default -> throw new IllegalStateException();
        }
    }

    private int slabTop(Body body, int px, int pz, int localSurface) {
        if (type.shape().followSurface()) {
            return localSurface - 1 - (int) Math.round(surfaceY - 1 - body.topY());
        }
        return (int) Math.round(body.topY() + 3 * GeoNoise.value2(body.seed() + 5, px / 60.0, pz / 60.0));
    }

    private int slabThickness(Body body, int px, int pz, double r) {
        double local = body.thickness() * (0.8 + 0.2 * GeoNoise.value2(body.seed() + 6, px / 25.0, pz / 25.0))
                * Math.min(1, 2.2 * Math.sqrt(Math.max(0, 1 - r * r)));
        return Math.max(1, (int) Math.round(local));
    }

    private Sample accessory(int px, int py, int pz, int localSurface) {
        if (type.accessories().isEmpty() || type.shape().kind() != Kind.LAYER) return null;
        for (Body body : bodies) {
            double dx = px + 0.5 - body.cx();
            double dz = pz + 0.5 - body.cz();
            double u = dx * body.sx() + dz * body.sz();
            double v = -dx * body.sz() + dz * body.sx();
            double r = Math.hypot(u / body.half(), v / (body.half() * body.ratio()))
                    * (1 + 0.18 * GeoNoise.value2(body.seed() + 7, px / 30.0, pz / 30.0));
            if (r >= 1) continue;
            int dv = slabTop(body, px, pz, localSurface) - py;
            int thick = slabThickness(body, px, pz, r);
            for (int index = 0; index < type.accessories().size(); index++) {
                DepositType.Accessory accessory = type.accessories().get(index);
                boolean inside = accessory.below() ? dv >= thick && dv < thick + accessory.thickness()
                        : dv < 0 && dv >= -accessory.thickness();
                if (inside && GeoNoise.unit(seed + 13 + index, px, py, pz) < accessory.chance()) {
                    return new Sample(accessory.block(), Ores.Grade.MEDIUM, -1, r, true);
                }
            }
        }
        return null;
    }

    /** 带内各种矿石按权重成团出现：默认每 3 格一个小团，带的 patch 可以把团放大成一段一段的（含砷的地段）。 */
    private DepositType.OreEntry pick(DepositType.Zone zone, int zoneIndex, int px, int py, int pz) {
        List<DepositType.OreEntry> ores = zone.ores();
        if (ores.size() == 1) return ores.getFirst();
        double total = 0;
        for (DepositType.OreEntry entry : ores) total += entry.weight();
        double patch = zone.patch();
        double roll = total * GeoNoise.unit(seed + 101 + zoneIndex,
                GeoNoise.floor(px / patch), GeoNoise.floor(py / patch) * 4099L + GeoNoise.floor(pz / patch));
        for (DepositType.OreEntry entry : ores) {
            roll -= entry.weight();
            if (roll < 0) return entry;
        }
        return ores.getLast();
    }

    /** 矿体中心富、边缘贫（docs/015）。 */
    private Ores.Grade grade(double coreDistance, double entryBias, int px, int py, int pz) {
        double deeper = type.richerBelow() * Math.max(0, surfaceY - py) / 100;
        return gradeOf((1 - coreDistance) + type.gradeBias() + entryBias + deeper + (GeoNoise.unit(seed + 5, px, py, pz) - 0.5) * 0.3);
    }

    public static Ores.Grade gradeOf(double richness) {
        return richness >= 0.62 ? Ores.Grade.RICH : richness >= 0.30 ? Ores.Grade.MEDIUM : Ores.Grade.POOR;
    }

    private int accessoryDepth(boolean below) {
        int depth = 0;
        for (DepositType.Accessory accessory : type.accessories()) {
            if (accessory.below() == below) depth = Math.max(depth, accessory.thickness());
        }
        return depth;
    }

    private double roll(int index) {
        return GeoNoise.unit(seed, index, 0x5eed);
    }

    private static double sq(double value) {
        return value * value;
    }
}
