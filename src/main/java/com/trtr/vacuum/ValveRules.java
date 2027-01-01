package com.trtr.vacuum;

import com.trtr.chem.Element;
import com.trtr.chem.MaterialProperties;
import java.util.Locale;

/**
 * 电子管的数从做法里算出来：阴极是什么、多粗，栅极绕多密，阳极离多远。不依赖 Minecraft。
 *
 * <pre>
 * 发射    Richardson：J = A·T²·e^(−φ/kT)
 * 灯丝    辐射掉多少就要供多少：P = ε·σ·T⁴·面积
 * 空间电荷 Langmuir-Blodgett（1923）圆柱二极管：I = 14.66e-6·L/(r·β²)·V^1.5
 * 放大系数 稀疏的圆筒栅：μ = 2π·r栅·ln(r阳/r栅) ÷ (p·ln(p/2πr丝))
 * </pre>
 *
 * 三极管按 {@code Ia = a·(Va + μ·Vg)^1.5} 给出 a（circuit.Part）：栅极 0 V 时就是一只同样 a 的二极管。
 * 对照：1920 年代的收信管 UV-201A，a = 6.3e-6，μ = 8，灯丝 1.25 W。
 */
public final class ValveRules {
    /** 玻尔兹曼常数，eV/K。 */
    private static final double K_EV = 8.617e-5;
    /** 斯特藩常数，W/(cm²·K⁴)。 */
    private static final double SIGMA = 5.670e-12;
    /** 圆柱二极管的系数，A/V^1.5。 */
    private static final double LANGMUIR = 14.66e-6;

    /** 阴极。发射常数、逸出功、工作温度和发射率取 Dushman、Reimann 的常用值。 */
    public enum Cathode {
        /** 纯钨：要烧到白炽，最费电，也最不怕坏真空。 */
        TUNGSTEN(60.2, 4.54, 2500, 0.30, false),
        /** 敷钍钨：表面一层钍原子，1950 K 就够，离子一轰就没了。 */
        THORIATED(3.0, 2.63, 1950, 0.28, true),
        /** 氧化物：镍套管上一层氧化钡，暗红就发射，最省电，最怕气。 */
        OXIDE(0.01, 1.0, 1050, 0.35, true);

        public final double richardson, workFunction, temperatureK, emissivity;
        /** 残气会不会毒坏它；高压下的离子会不会把它打光。 */
        public final boolean delicate;

        Cathode(double richardson, double workFunction, double temperatureK, double emissivity, boolean delicate) {
            this.richardson = richardson;
            this.workFunction = workFunction;
            this.temperatureK = temperatureK;
            this.emissivity = emissivity;
            this.delicate = delicate;
        }

        /** 饱和发射，A/cm²。 */
        public double emissionPerCm2() {
            return richardson * temperatureK * temperatureK * Math.exp(-workFunction / (K_EV * temperatureK));
        }

        public double wattsPerCm2() {
            return emissivity * SIGMA * Math.pow(temperatureK, 4);
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** 阳极。它决定这只管子多大、能吃多高的电压。 */
    public enum Anode {
        /** 镍筒：收信管。镍烧到 1000 K，再热就软。 */
        NICKEL(1, false, 1000, 0.30),
        /** 钼筒：大功率管和整流管，烧到 1400 K 也不软。 */
        MOLYBDENUM(2.5, true, 1400, 0.20),
        /** 钨靶：X 射线管。 */
        TARGET(2.5, true, 2000, 0.25);

        /** 尺寸是收信管的几倍。 */
        public final double scale;
        /** 高压、高热：要硼硅玻壳配钨引线；管壁烫，消气剂的膜留不住。 */
        public final boolean highVoltage;
        public final double maxK, emissivity;

        Anode(double scale, boolean highVoltage, double maxK, double emissivity) {
            this.scale = scale;
            this.highVoltage = highVoltage;
            this.maxK = maxK;
            this.emissivity = emissivity;
        }

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** 做出来是什么管子：由装了什么决定，不用选。 */
    public enum Kind {
        DIODE, TRIODE, RECTIFIER, POWER_TRIODE, XRAY, CATHODE_RAY;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    // —— 工作台上的三个尺寸档。收信管的尺寸照 1915 年的法国 TM 管：阳极直径 10 mm，栅极 4.5 mm，灯丝 0.06 mm。
    /** 灯丝半径，mm。氧化物阴极是套管，不分档。 */
    public static final double[] FILAMENT_MM = {0.03, 0.05, 0.08};
    /** 栅极螺距，mm。 */
    public static final double[] PITCH_MM = {0.6, 0.8, 1.1, 1.6, 2.4};
    /** 阳极半径，mm。 */
    public static final double[] ANODE_MM = {3.5, 5, 7};
    private static final double SLEEVE_MM = 0.5;
    /** 栅极半径是阳极的这么多（TM 管 2.25/5）。 */
    private static final double GRID_RATIO = 0.45;
    /** 栅丝半径，mm。 */
    private static final double GRID_WIRE_MM = 0.05;
    private static final double LENGTH_CM = 2;
    private static final double LARGE_LENGTH_CM = 6;

    /** Langmuir 和 Blodgett 的 β²：阳极半径比阴极半径 → β²。 */
    private static final double[][] BETA_SQUARED = {{1, 0}, {2, 0.2793}, {3, 0.5170}, {4, 0.6671}, {5, 0.7666}, {10, 0.9782},
            {20, 1.0715}, {50, 1.0936}, {100, 1.0782}, {1000, 1.0}};

    static double betaSquared(double ratio) {
        for (int i = 1; i < BETA_SQUARED.length; i++) {
            if (ratio > BETA_SQUARED[i][0]) continue;
            double low = Math.log(BETA_SQUARED[i - 1][0]), high = Math.log(BETA_SQUARED[i][0]);
            double at = (Math.log(ratio) - low) / (high - low);
            return BETA_SQUARED[i - 1][1] + at * (BETA_SQUARED[i][1] - BETA_SQUARED[i - 1][1]);
        }
        return 1;
    }

    public static double lengthCm(Anode anode) {
        return anode.highVoltage ? LARGE_LENGTH_CM : LENGTH_CM;
    }

    public static double cathodeRadiusMm(Cathode cathode, int filament, Anode anode) {
        // The filament of a big valve is three times as thick; a coated sleeve grows with the valve.
        return cathode == Cathode.OXIDE ? SLEEVE_MM * anode.scale : FILAMENT_MM[filament] * (anode.highVoltage ? 3 : 1);
    }

    public static double anodeRadiusMm(Anode anode, int gap) {
        return ANODE_MM[gap] * anode.scale;
    }

    public static double pitchMm(Anode anode, int pitch) {
        return PITCH_MM[pitch] * (anode.highVoltage ? 2 : 1);
    }

    private static double cathodeAreaCm2(Cathode cathode, int filament, Anode anode) {
        return 2 * Math.PI * cathodeRadiusMm(cathode, filament, anode) / 10 * lengthCm(anode);
    }

    /** 灯丝功率，W。 */
    public static double filamentWatts(Cathode cathode, int filament, Anode anode) {
        return cathode.wattsPerCm2() * cathodeAreaCm2(cathode, filament, anode);
    }

    /** 阴极最多给得出的电流，A。 */
    public static double emissionAmperes(Cathode cathode, int filament, Anode anode) {
        return cathode.emissionPerCm2() * cathodeAreaCm2(cathode, filament, anode);
    }

    /** 放大系数。 */
    public static double mu(Anode anode, int gap, int pitch) {
        double ra = anodeRadiusMm(anode, gap), rg = GRID_RATIO * ra, p = pitchMm(anode, pitch);
        double wire = GRID_WIRE_MM * (anode.highVoltage ? 2 : 1);
        return 2 * Math.PI * rg * Math.log(ra / rg) / (p * Math.log(p / (2 * Math.PI * wire)));
    }

    /** 从阴极到半径 mm 处的 r·β²，cm。 */
    private static double reach(double radiusMm, double cathodeMm) {
        return radiusMm / 10 * betaSquared(radiusMm / cathodeMm);
    }

    /** 导流系数 a，A/V^1.5；pitch 为负表示没有栅极。 */
    public static double perveance(Cathode cathode, int filament, Anode anode, int gap, int pitch) {
        double rc = cathodeRadiusMm(cathode, filament, anode), ra = anodeRadiusMm(anode, gap);
        if (pitch < 0) return LANGMUIR * lengthCm(anode) / reach(ra, rc);
        double toGrid = reach(GRID_RATIO * ra, rc);
        double mu = mu(anode, gap, pitch);
        // The equivalent diode stands at the grid; the further anode takes its share of the field.
        return LANGMUIR * lengthCm(anode) / toGrid / Math.pow(mu + Math.pow(reach(ra, rc) / toGrid, 2.0 / 3), 1.5);
    }

    /** 平常用的阳极电压，V：收信管一组 90 V 的乙电池，大管一千伏。 */
    public static double workingVolts(Anode anode) {
        return anode.highVoltage ? 1000 : 90;
    }

    /**
     * 装进电路时算数的导流系数：阴极给不出那么多电子，电流就在发射量上打住，按工作电压折成较小的 a。
     *
     * @param emission 阴极还剩几成发射，好管 1
     */
    public static double usefulPerveance(Cathode cathode, int filament, Anode anode, int gap, int pitch, double emission) {
        double saturated = emissionAmperes(cathode, filament, anode) * emission / Math.pow(workingVolts(anode), 1.5);
        return Math.min(perveance(cathode, filament, anode, gap, pitch), saturated);
    }

    /** 阳极散得掉多少热，W：再多就烧红软掉。 */
    public static double anodeWatts(Anode anode, int gap) {
        double area = 2 * Math.PI * anodeRadiusMm(anode, gap) / 10 * lengthCm(anode);
        return anode.emissivity * SIGMA * Math.pow(anode.maxK, 4) * area;
    }

    public static Kind kind(Anode anode, boolean grid, boolean screen) {
        if (anode == Anode.TARGET) return Kind.XRAY;
        if (screen) return Kind.CATHODE_RAY;
        if (anode == Anode.MOLYBDENUM) return grid ? Kind.POWER_TRIODE : Kind.RECTIFIER;
        return grid ? Kind.TRIODE : Kind.DIODE;
    }

    // —— 封接 ——

    /** 玻璃的膨胀系数，1e-6/K，由成分算（chem.MaterialProperties）；type 是 GlassType 的 key，不认得的当钠钙。 */
    public static double glassExpansion(String type) {
        for (com.trtr.process.GlassRules.GlassType kind : com.trtr.process.GlassRules.GlassType.values()) {
            if (kind.key().equals(type) && kind.workable()) return com.trtr.process.Fusing.glass(kind);
        }
        return com.trtr.process.Fusing.glass(com.trtr.process.GlassRules.GlassType.SODA_LIME);
    }

    /** 镍钢的膨胀系数，1e-6/K，按镍的重量百分比（Guillaume；300 ℃ 以内）。 */
    private static final double[][] NICKEL_IRON = {{0, 12}, {25, 11}, {30, 6}, {36, 1.7}, {42, 5.3}, {46, 8.0}, {50, 10}, {60, 11.5}, {100, 13.3}};

    public static double nickelIronExpansion(double nickelPercent) {
        for (int i = 1; i < NICKEL_IRON.length; i++) {
            if (nickelPercent > NICKEL_IRON[i][0]) continue;
            double at = (nickelPercent - NICKEL_IRON[i - 1][0]) / (NICKEL_IRON[i][0] - NICKEL_IRON[i - 1][0]);
            return NICKEL_IRON[i - 1][1] + at * (NICKEL_IRON[i][1] - NICKEL_IRON[i - 1][1]);
        }
        return NICKEL_IRON[NICKEL_IRON.length - 1][1];
    }

    public static final double PLATINUM_EXPANSION = MaterialProperties.expansion(Element.PT), TUNGSTEN_EXPANSION = MaterialProperties.expansion(Element.W),
            COPPER_EXPANSION = MaterialProperties.expansion(Element.CU);

    /** 镍钢芯包四分之一体积的铜（杜美丝，Fink 1911）：两种金属按刚度各出一份力。 */
    public static double sheathedExpansion(double coreExpansion) {
        double core = 0.75 * 150, copper = 0.25 * 120; // share × Young's modulus, GPa
        return (core * coreExpansion + copper * COPPER_EXPANSION) / (core + copper);
    }

    /** 引线封不封得住，同釉、搪瓷一条规律（process.Fusing）。没退火的芯柱自己就带着压制时冻住的应力，配得再好也裂。 */
    public static boolean sealHolds(String glass, double leadExpansion, boolean annealed) {
        return annealed && com.trtr.process.Fusing.seals(glassExpansion(glass), leadExpansion);
    }

    private ValveRules() {}
}
