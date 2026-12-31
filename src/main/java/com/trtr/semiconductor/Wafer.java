package com.trtr.semiconductor;

import java.util.List;
import java.util.Optional;

/**
 * 一片晶圆，和它走到了哪一步。每道工序从一片得出另一片（不可变），规则在 {@link Planar} 与 {@link Devices}。
 */
public record Wafer(Semiconductor material, Trace body, boolean single, double dislocations, Surface surface, List<Layer> layers, Work work) {
    /** 面积，cm²：硅片直径 25 mm（1960 年前后的尺寸），锗片从 1 cm² 的条上切下来。 */
    public static double area(Semiconductor material) {
        return material == Semiconductor.SILICON ? 4.9 : 1.0;
    }

    /**
     * 表面。
     *
     * @param micron  厚度，µm
     * @param damage  锯和磨留下的碎裂层，µm；没腐蚀掉的表面吃掉所有少数载流子
     * @param oxide   二氧化硅的厚度，nm
     * @param window  氧化层上开着窗，窗里露着硅
     * @param defects 落下的灰尘毁掉的地方，每平方厘米几处
     */
    public record Surface(double micron, double damage, double oxide, boolean window, double defects) {
        public Surface {
            micron = Trace.rounded(micron);
            damage = Trace.rounded(damage);
            oxide = oxide < 1 ? 0 : Math.round(oxide);
            defects = Trace.rounded(defects);
        }
    }

    /**
     * 一层扩散进去的杂质，按高斯分布：表面浓度 dose/√(π·Dt)，深处 exp(−x²/4Dt)。
     *
     * @param dose 每平方厘米进去多少个原子
     * @param dt   扩散系数 × 时间的累计，cm²
     */
    public record Layer(Dopant dopant, double dose, double dt) {
        public Layer {
            dose = Trace.rounded(dose);
            dt = Trace.rounded(dt);
        }

        public double surface() {
            return dt <= 0 ? 0 : Math.min(dopant.limit(), dose / Math.sqrt(Math.PI * dt));
        }

        /** 深 cm 处的浓度，个/cm³。 */
        public double at(double cm) {
            return dt <= 0 ? 0 : surface() * Math.exp(-cm * cm / (4 * dt));
        }
    }

    /**
     * 做到哪一步。
     *
     * @param resist 0 没有胶，1 涂了胶，2 曝过光、显了影
     * @param masks  曝过几块版
     * @param bead   铟珠：0 没有，1 摆好了，2 烧结过
     * @param alloyK 烧结的最高温度，K
     * @param metal  蒸了铝
     * @param flaw   做坏了的原因（译文键的末段），没坏是空串
     * @param design 掩模上的图：没有就是单个晶体管
     */
    public record Work(int resist, int masks, int bead, double alloyK, boolean metal, String flaw, Optional<ChipDesign> design) {
        static final Work NONE = new Work(0, 0, 0, 0, false, "", Optional.empty());
        Work withResist(int value) { return new Work(value, masks, bead, alloyK, metal, flaw, design); }
        Work exposed(Optional<ChipDesign> with) { return new Work(2, masks + 1, bead, alloyK, metal, flaw, with); }
        Work withBead(int value, double kelvin) { return new Work(resist, masks, value, kelvin, metal, flaw, design); }
        Work metallised() { return new Work(resist, masks, bead, alloyK, true, flaw, design); }
        Work spoilt(String reason) { return flaw.isEmpty() ? new Work(resist, masks, bead, alloyK, metal, reason, design) : this; }
    }

    public Wafer {
        layers = List.copyOf(layers);
        dislocations = Trace.rounded(dislocations);
    }

    /** 锯完磨完的一片。 */
    public static Wafer sawn(Crystal crystal, int cell) {
        boolean silicon = crystal.material() == Semiconductor.SILICON;
        return new Wafer(crystal.material(), crystal.cells().get(cell), crystal.single(), crystal.dislocations(),
                new Surface(silicon ? SILICON_MICRON : GERMANIUM_MICRON, SAW_DAMAGE, 0, false, 0), List.of(), Work.NONE);
    }

    /** 磨完的厚度：硅片要经得起拿，锗片要薄，合金结从两面往里化。 */
    public static final double SILICON_MICRON = 400;
    public static final double GERMANIUM_MICRON = 180;
    /** 碳化硅浆磨过以后还碎着的一层，µm。 */
    public static final double SAW_DAMAGE = 20;

    Wafer withSurface(Surface next) { return new Wafer(material, body, single, dislocations, next, layers, work); }
    Wafer withWork(Work next) { return new Wafer(material, body, single, dislocations, surface, layers, next); }
    Wafer withLayers(List<Layer> next) { return new Wafer(material, body, single, dislocations, surface, next, work); }
    Wafer spoilt(String reason) { return withWork(work.spoilt(reason)); }

    /** 又落了些灰。 */
    public Wafer dusted(double defects) {
        return defects <= 0 ? this : withSurface(new Surface(surface.micron, surface.damage, surface.oxide, surface.window, surface.defects + defects));
    }

    public double area() {
        return area(material);
    }

    /** 少数载流子的寿命，s。 */
    public double lifetime() {
        return Semiconductor.lifetime(body, single ? dislocations : Math.max(dislocations, Crystal.COARSE));
    }
}
