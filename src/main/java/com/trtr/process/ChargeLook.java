package com.trtr.process;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;

/**
 * 揭开盖，坩埚里看见的是什么（docs/056 炉前看什么）。纯规则：由 {@link Crucible} 的实际内容物算出一份粗略的图样，
 * 服务端只在图样变了时发给客户端，客户端照 {@link #boxes} 画，界面也可以用同一份。
 *
 * <pre>
 * EMPTY   空锅，看得见锅底
 * LOOSE   没化过的散料：一块块棱角分明的矿、渣，条状的木炭，还原出来的金属是圆亮的小珠，各按体积占多少画多少
 * MELT    化成一片会反光的液面，浮渣和余炭靠边
 * FROZEN  化过又凝住：整块金属，边上留着一圈原来的液面，中间收缩出一个坑，面上起皱；没化过的料压在上面
 * </pre>
 *
 * @param level  堆得多高、液面多高，0～{@link #LEVELS}
 * @param metal  金属的颜色 0xRRGGBB，没有金属时是 0
 * @param grains 一格一格的料，按从边上到中间的次序占 {@link #CELLS} 格
 */
public record ChargeLook(Kind kind, int level, int metal, List<Grain> grains) {
    public enum Kind { EMPTY, LOOSE, MELT, FROZEN }

    /** STONE 矿和渣的碎块，COAL 木炭，BEAD 金属珠，SCUM 贴在液面上的渣皮。 */
    public enum Shape { STONE, COAL, BEAD, SCUM }

    public record Grain(Shape shape, int tint) {}

    /**
     * 画出来的一块。坐标以像素计（一格 16），tint 已经算上热色；glow 是自己发光。
     * 贴图名在 textures/block/fire/ 下。texels：一像素宽的面铺几个贴图像素，0 是整张贴图铺满每个面。
     */
    public record Box(double x0, double y0, double z0, double x1, double y1, double z1, String texture, int tint, boolean glow,
            double u, double v, double texels, boolean topOnly) {}

    public static final int LEVELS = 8;
    /** 锅口四格见方，每格两像素。 */
    public static final int CELLS = 16;
    public static final ChargeLook EMPTY = new ChargeLook(Kind.EMPTY, 0, 0, List.of());

    /** 一格散料合多少 mol：四格正好是一份中品位碎矿。 */
    private static final double MOL_PER_CELL = 4;
    /** 木炭有孔，表观密度约 0.4 g/cm³，真密度 1.6（Substance 里是真密度）。 */
    private static final double CHARCOAL_BULK_DENSITY = 0.4;
    private static final double USUAL_DENSITY = 3;
    private static final int SOOT = 0x383432;
    /** 一种矿物占到这么多，总有一格是它：凝住的铜上新添一份绿矿看得见。 */
    private static final double SEEN_SHARE = 0.05;
    /** 渣比金属轻，浮着的时候被拨到边上；再多也让出中间看液面。 */
    private static final int SCUM_MOST = 6;
    /** 有就看得见的最少量，mol。 */
    private static final double TRACE_MOL = 0.2;

    // ---- 由内容物得出图样

    public static ChargeLook of(Crucible crucible, double temperatureK) {
        Mixture all = crucible.contents();
        if (all.totalMoles() < TRACE_MOL) return EMPTY;
        Mixture metal = crucible.metal();
        int tint = metal.totalMoles() < TRACE_MOL ? 0 : coarse(ProductForm.tintOfMetal(metal));
        boolean melt = tint != 0 && crucible.molten(temperatureK);
        double plate = melt ? metal.totalMoles() : tint == 0 ? 0 : crucible.onceMolten();
        double beads = melt ? 0 : metal.totalMoles() - plate;
        if (plate < TRACE_MOL) {
            int cells = Math.max(1, Math.min(CELLS, (int) Math.ceil(all.totalMoles() / MOL_PER_CELL - 1e-9)));
            double spread = CELLS * MOL_PER_CELL;
            double heaped = (all.totalMoles() - spread) / (Crucible.CAPACITY_MOL - spread);
            List<Grain> grains = grains(crucible, metal.totalMoles(), tint, cells, Shape.STONE);
            return grains.isEmpty() ? EMPTY : new ChargeLook(Kind.LOOSE, step(heaped), tint, grains);
        }
        // 锅底比锅口窄：一小锭也要占到一截高度，液面按金属量的平方根升。
        int level = Math.max(1, step(Math.sqrt(plate / Crucible.CAPACITY_MOL)));
        double plateVolume = volume(metal) * plate / metal.totalMoles();
        double other = volume(crucible.slag()) + coal(crucible) + volume(metal) * beads / metal.totalMoles();
        int cells = other < 1 ? 0 : Math.max(1, Math.min(SCUM_MOST, (int) Math.round(CELLS * other / (other + plateVolume))));
        return new ChargeLook(melt ? Kind.MELT : Kind.FROZEN, level, tint, grains(crucible, beads, tint, cells, Shape.SCUM));
    }

    private static int step(double share) {
        return (int) Math.round(LEVELS * Math.max(0, Math.min(1, share)));
    }

    /** 锅里没化开的一样料：看上去是什么、什么颜色，占多少体积（cm³）。gangue 是白的脉石（染了色、熏黑了也算）。 */
    public record Part(Shape shape, int tint, double volume, boolean gangue) {}

    /** 坩埚里除了连成整块的金属，还看得见哪几样料。世界里的方块按格子画它，界面里按块数画它，认料和配色只有这一份。 */
    public static List<Part> parts(Crucible crucible, double temperatureK) {
        Mixture metal = crucible.metal();
        int tint = metal.totalMoles() < TRACE_MOL ? 0 : coarse(ProductForm.tintOfMetal(metal));
        double beads = tint == 0 || crucible.molten(temperatureK) ? 0 : metal.totalMoles() - crucible.onceMolten();
        return parts(crucible, beads, tint, Shape.STONE);
    }

    private static List<Part> parts(Crucible crucible, double beads, int metalTint, Shape mineral) {
        List<Part> parts = new ArrayList<>();
        if (beads >= TRACE_MOL) parts.add(new Part(Shape.BEAD, metalTint, volume(crucible.metal()) * beads / crucible.metal().totalMoles(), false));
        if (crucible.carbon() >= TRACE_MOL) parts.add(new Part(Shape.COAL, 0xffffff, coal(crucible), false));
        Mixture slag = crucible.slag();
        Substance stain = stain(slag);
        double coat = stain == null ? 0 : Math.min(1, 2 * volume(stain, slag.amountOf(stain)) / Math.max(1e-9, volume(slag.filter(substance -> pale(substance.colorTint())))));
        boolean sooty = metalTint != 0 || stain != null && dark(stain.colorTint());
        slag.asMap().forEach((substance, mol) -> {
            if (mol < TRACE_MOL) return;
            int own = substance.colorTint();
            // 脉石本来是白的：长着矿物的带矿物的颜色，烧黑的氧化铜粉末沾得满身都是，出过金属的锅里熏成灰。
            if (pale(own)) {
                if (stain != null) own = ProductForm.blend(own, stain.colorTint(), coat * (sooty ? 0.75 : 0.55));
                if (sooty) own = ProductForm.blend(own, SOOT, 0.45);
            }
            parts.add(new Part(mineral, coarse(own), volume(substance, mol), pale(substance.colorTint())));
        });
        return parts;
    }

    /** cells 格里各种料各占几格：按体积分；金属和余炭再少也画得出来，零星的杂质（{@link #SEEN_SHARE} 以下）不保证。 */
    private static List<Grain> grains(Crucible crucible, double beads, int metalTint, int cells, Shape mineral) {
        if (cells <= 0) return List.of();
        List<Part> parts = parts(crucible, beads, metalTint, mineral);
        if (parts.isEmpty()) return List.of(); // 锅底一点沾着的，每样都少得看不见
        List<Grain> kinds = parts.stream().map(part -> new Grain(part.shape(), part.tint())).toList();
        List<Double> volumes = parts.stream().map(Part::volume).toList();
        int[] share = new int[kinds.size()];
        double total = volumes.stream().mapToDouble(Double::doubleValue).sum();
        int left = cells;
        for (int i = 0; i < share.length && left > 0; i++) {
            share[i] = Math.min(left, switch (kinds.get(i).shape()) {
                case BEAD -> cells >= 12 ? 3 : cells >= 4 ? 2 : 1;
                case COAL -> 1;
                default -> volumes.get(i) >= SEEN_SHARE * total ? 1 : 0;
            });
            left -= share[i];
        }
        for (; left > 0; left--) { // 一格一格给最欠的那种
            int neediest = 0;
            double need = Double.NEGATIVE_INFINITY;
            for (int i = 0; i < share.length; i++) {
                double wants = cells * volumes.get(i) / total - share[i];
                if (wants > need + 1e-9) {
                    need = wants;
                    neediest = i;
                }
            }
            share[neediest]++;
        }
        // 岔开摆：同一种料不挤成一片。
        List<Grain> laid = new ArrayList<>();
        double[] owed = new double[share.length];
        for (int cell = 0; cell < cells && !kinds.isEmpty(); cell++) {
            int next = 0;
            for (int i = 0; i < share.length; i++) {
                owed[i] += (double) share[i] / cells;
                if (owed[i] > owed[next] + 1e-9) next = i;
            }
            owed[next] -= 1;
            laid.add(kinds.get(next));
        }
        return List.copyOf(laid);
    }

    private static double volume(Substance substance, double mol) {
        return mol * substance.molarMass() / (Double.isNaN(substance.density()) ? USUAL_DENSITY : substance.density());
    }

    private static double volume(Mixture mixture) {
        return mixture.asMap().entrySet().stream().mapToDouble(part -> volume(part.getKey(), part.getValue())).sum();
    }

    private static double coal(Crucible crucible) {
        return crucible.carbon() * com.trtr.chem.TRTRSubstances.CARBON.molarMass() / CHARCOAL_BULK_DENSITY;
    }

    private static boolean pale(int color) {
        return (color >> 16 & 255) + (color >> 8 & 255) + (color & 255) > 3 * 190;
    }

    private static boolean dark(int color) {
        return Math.max(color >> 16 & 255, Math.max(color >> 8 & 255, color & 255)) < 0x50;
    }

    /** 有色矿物里最多的那种，没有就是 null。 */
    private static Substance stain(Mixture slag) {
        return slag.asMap().entrySet().stream().filter(part -> !pale(part.getKey().colorTint()) && part.getValue() >= TRACE_MOL)
                .max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
    }

    /** 颜色分成粗档，成分慢慢变的时候不必每秒重发。 */
    private static int coarse(int color) {
        return color & 0xf0f0f0 | 0x080808;
    }

    // ---- 随方块实体同步

    public int[] encode() {
        int[] out = new int[2 + grains.size()];
        out[0] = kind.ordinal() << 8 | level;
        out[1] = metal;
        for (int i = 0; i < grains.size(); i++) out[2 + i] = grains.get(i).shape().ordinal() << 24 | grains.get(i).tint();
        return out;
    }

    public static ChargeLook decode(int[] data) {
        if (data.length < 2) return EMPTY;
        Kind kind = Kind.values()[Math.floorMod(data[0] >> 8, Kind.values().length)];
        List<Grain> grains = Arrays.stream(data, 2, data.length)
                .mapToObj(grain -> new Grain(Shape.values()[grain >> 24 & 3], grain & 0xffffff)).toList();
        return new ChargeLook(kind, data[0] & 255, data[1], grains);
    }

    // ---- 画法

    /** 锅底、第 0 档的料面、每档升多少，像素。与 scripts/generate_m2_data.py 里开着盖的坩埚炉模型对应。 */
    public static final double FLOOR = 9, LOWEST = 9.3, RISE = 0.46;
    private static final double INSIDE = 4, CELL = 2;
    /** 从边上到中间。 */
    private static final int[] ORDER = {1, 11, 8, 2, 14, 4, 7, 13, 0, 15, 3, 12, 5, 10, 6, 9};
    /** 先从中间摆起：散料不满一层时堆在锅底中央。 */
    private static final int[] FROM_MIDDLE = {5, 10, 6, 9, 1, 14, 8, 7, 2, 13, 4, 11, 0, 15, 3, 12};

    /** 炉体热色分档（{@link SensoryCues#heatStep}）对应的发光颜色，黑体色由暗到亮。 */
    private static final int[] GLOW = {0, 0, 0x8a1a0a, 0xc43216, 0xf05a1a, 0xff8a24, 0xffae42};
    private static final int[] MELT_GLOW = {0, 0, 0xa82410, 0xe2461a, 0xff7a20, 0xffb43a, 0xffd25c};

    /** heat：{@link SensoryCues#heatStep}。 */
    public List<Box> boxes(int heat) {
        List<Box> out = new ArrayList<>();
        double top = LOWEST + RISE * level;
        double low = INSIDE, high = INSIDE + 4 * CELL;
        switch (kind) {
            case EMPTY -> { }
            case LOOSE -> {
                if (level > 0) { // 底下压着的料，从石块缝里看得见
                    out.add(new Box(low, FLOOR, low, high, top - 0.3, high, "charge_stone", lit(0x3c3632, heat, 0.5), glows(heat), 0, 0, 2, true));
                }
                lay(out, FROM_MIDDLE, level > 0 ? top - 0.4 : FLOOR, heat);
            }
            case MELT -> {
                out.add(new Box(low, FLOOR, low, high, top, high, "charge_melt", molten(metal, heat), glows(heat), 0, 0, 2, true));
                out.add(new Box(low, FLOOR, low, high, top + 0.06, high, "charge_glint", ProductForm.blend(molten(metal, heat), 0xffffff, 0.72), glows(heat), 0, 0, 2, true));
                lay(out, ORDER, top, heat);
            }
            case FROZEN -> {
                int skin = lit(metal, heat, 0.5);
                int rim = lit(ProductForm.blend(metal, 0xffffff, 0.25), heat, 0.4);
                for (int side = 0; side < 4; side++) { // 贴着锅壁凝住的那一圈，比中间高
                    boolean along = side < 2;
                    double near = side % 2 == 0 ? low : high - 1.1;
                    double x0 = along ? low : near, z0 = along ? near : low + 1.1;
                    double x1 = along ? high : near + 1.1, z1 = along ? near + 1.1 : high - 1.1;
                    out.add(new Box(x0, FLOOR, z0, x1, top + 0.55, z1, "charge_frozen_rim", rim, glows(heat), 0, 0, 2, false));
                }
                out.add(new Box(low + 1, FLOOR, low + 1, high - 1, top, high - 1, "charge_frozen", skin, glows(heat), 0, 0, 0, true));
                lay(out, ORDER, top, heat);
            }
        }
        return out;
    }

    private void lay(List<Box> out, int[] order, double ground, int heat) {
        for (int i = 0; i < grains.size() && i < order.length; i++) {
            int cell = order[i];
            double x = INSIDE + CELL * (cell % 4), z = INSIDE + CELL * (cell / 4);
            grain(out, grains.get(i), x + jitter(cell, 1) * 0.5, ground, z + jitter(cell, 2) * 0.5, cell, heat);
        }
    }

    private static void grain(List<Box> out, Grain grain, double x, double y, double z, int cell, int heat) {
        boolean glow = glows(heat);
        double lift = (jitter(cell, 3) + 0.5) * 0.9;
        double u = Math.floorMod(cell * 5, 12), v = Math.floorMod(cell * 7, 12);
        boolean turned = jitter(cell, 4) > 0;
        int tint = lit(grain.tint(), heat, 0.3);
        switch (grain.shape()) {
            case STONE -> {
                out.add(new Box(x - 0.1, y, z - 0.1, x + 2.1, y + 0.9 + lift, z + 2.1, "charge_stone", tint, glow, u, v, 2, false));
                out.add(new Box(x + 0.3, y, z + 0.5, x + 1.5, y + 1.5 + lift, z + 1.7, "charge_stone", tint, glow, v, u, 2, false));
            }
            case COAL -> {
                double w = turned ? 3 : 1.3, d = turned ? 1.3 : 3;
                out.add(new Box(x + 1 - w / 2, y, z + 1 - d / 2, x + 1 + w / 2, y + 1.1 + lift, z + 1 + d / 2, "charge_coal",
                        lit(grain.tint(), heat, 0.4), glow, turned ? 0 : 8, v, 2, false));
            }
            case BEAD -> {
                out.add(new Box(x, y, z, x + 2, y + 0.6 + lift / 2, z + 2, "charge_stone", lit(0x2c2826, heat, 0.3), glow, u, v, 2, false));
                int shine = ProductForm.blend(lit(grain.tint(), heat, 0.5), 0xffe0c0, 0.12);
                double base = y + 0.5 + lift / 2;
                ball(out, x + (turned ? 0 : 0.6), base, z, 1.5, shine, glow);
                ball(out, x + (turned ? 1.2 : -0.1), base - 0.1, z + 1.1, 1, shine, glow);
            }
            case SCUM -> {
                double thick = 0.2 + lift * 0.2; // 薄薄一层，凝住以后那圈高出来的边不会被盖住
                out.add(new Box(x - 0.1, y - 0.2, z - 0.1, x + 2.1, y + thick, z + 2.1, "charge_stone", lit(ProductForm.blend(grain.tint(), 0x2a2622, 0.45), heat, 0.25),
                        glow, u, v, 2, false));
            }
        }
    }

    /** 小圆珠：两块错开的方，每个面铺一整张带高光的圆。 */
    private static void ball(List<Box> out, double x, double y, double z, double size, int tint, boolean glow) {
        double cut = size * 0.18;
        out.add(new Box(x, y + cut, z, x + size, y + size - cut, z + size, "charge_bead", tint, glow, 0, 0, 0, false));
        out.add(new Box(x + cut, y, z + cut, x + size - cut, y + size, z + size - cut, "charge_bead", tint, glow, 0, 0, 0, false));
    }

    /** 熔体的颜色。冷的（铅、锡）是金属本色，红热以上全看温度，比锅壁亮一档。 */
    private static int molten(int metal, int heat) {
        return heat < 2 ? metal : ProductForm.blend(metal, MELT_GLOW[Math.min(MELT_GLOW.length - 1, heat)], 0.85);
    }

    private static boolean glows(int heat) {
        return heat >= 2;
    }

    /** 这一档的热色 0xRRGGBB。 */
    public static int glow(int heat) {
        return GLOW[Math.max(0, Math.min(GLOW.length - 1, heat))];
    }

    /** 东西本来的颜色被热色盖住几成：不发光时是 0，越亮越多。 */
    public static double glowShare(int heat) {
        return heat < 2 ? 0 : 0.55 + 0.45 * Math.min(1, (heat - 1.0) / (GLOW.length - 2));
    }

    /** 热了往黑体色偏，most 是最亮时偏多少。 */
    private static int lit(int color, int heat, double most) {
        return heat < 2 ? color : ProductForm.blend(color, glow(heat), most * glowShare(heat));
    }

    /** -0.5～0.5，同一格总是同一个数。 */
    private static double jitter(int cell, int salt) {
        int hash = (cell * 73 + salt * 151) * 0x9E3779B1;
        return (hash >>> 24) / 255.0 - 0.5;
    }
}
