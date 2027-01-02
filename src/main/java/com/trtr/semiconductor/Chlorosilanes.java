package com.trtr.semiconductor;

/** 氯化床、精馏柱、西门子炉的数。 */
public final class Chlorosilanes {
    // —— 流化床：硅粒里通干的氯化氢 ——
    public static final double BED_MIN_K = 550;
    /** 床温档，K。 */
    public static final double[] BED_LEVELS = {575, 625, 675, 725, 800};
    /** 这么热、又有四氯化硅和氢时，倒回去成三氯氢硅（联合碳化物的氢氯化法；真实里还要加压和铜触媒，这里省了）。 */
    public static final double HYDROGENATION_K = 775;

    /** 出来的氯硅烷里三氯氢硅占几成：300 ℃ 九成，越热四氯化硅越多，500 ℃ 只剩四成（Ceccaroli, Lohne）。 */
    public static double selectivity(double bedK) {
        return Math.max(0.2, Math.min(0.92, 0.92 - (bedK - 575) * 0.0026));
    }

    // —— 精馏柱 ——
    /** 一节填玻璃圈的柱子顶几块理论塔板。 */
    public static final int PLATES_PER_SECTION = 6;
    public static final int MAX_SECTIONS = 6;
    /** 回流比档：每收一份，压回柱里几份。 */
    public static final int[] REFLUX = {2, 5, 10, 20};
    /** 夹带的雾沫：柱子再高也有这么一点原样带过去。 */
    private static final double ENTRAINED = 1e-7;
    /** 头馏和釜底各切掉一成，主馏分八成。 */
    public static final double HEART = 0.8;

    /**
     * 相对挥发度，由两个沸点估：特鲁顿规则给出汽化熵 88 J/(mol·K)，代进克劳修斯–克拉珀龙方程，ln α = 10.6·ΔT/T。
     */
    public static double volatility(double lowBoilK, double highBoilK) {
        return Math.exp(TROUTON * (highBoilK - lowBoilK) / ((lowBoilK + highBoilK) / 2));
    }

    /** 一种杂质过完柱子剩几成。回流小，塔板只抵得上一部分。 */
    public static double kept(double productBoilK, double impurityBoilK, int sections, int reflux) {
        double plates = 1 + sections * PLATES_PER_SECTION * reflux / (reflux + 1.0);
        double alpha = volatility(Math.min(productBoilK, impurityBoilK), Math.max(productBoilK, impurityBoilK));
        return Math.max(ENTRAINED, Math.pow(alpha, -plates));
    }

    /** 特鲁顿规则的汽化熵除以气体常数，88 ÷ 8.314；{@link #volatility} 里的也是它。 */
    private static final double TROUTON = 10.6;

    /**
     * 几样氯化物混在一起几度沸腾：各自的蒸气压按拉乌尔定律加起来正好一个大气压。好挥发的蒸走了，剩下的就越来越难烧开，
     * 所以釜比柱顶热，越蒸越热。
     */
    public static double boilK(com.trtr.chem.Mixture liquid) {
        double low = Double.POSITIVE_INFINITY, high = 0, total = liquid.totalMoles();
        for (var substance : liquid.components()) {
            low = Math.min(low, substance.boilK());
            high = Math.max(high, substance.boilK());
        }
        for (int i = 0; i < 40 && high - low > 1e-4; i++) {
            double middle = (low + high) / 2, pressure = 0;
            for (var entry : liquid.asMap().entrySet()) pressure += entry.getValue() / total * Math.exp(TROUTON * (1 - entry.getKey().boilK() / middle));
            if (pressure < 1) low = middle; else high = middle;
        }
        return high;
    }

    /** 釜里这样的料，蒸气爬过 sections 节以后是什么成分。 */
    public static com.trtr.chem.Mixture risen(com.trtr.chem.Mixture pot, com.trtr.chem.Substance product, int sections, int reflux) {
        com.trtr.chem.Mixture out = pot;
        for (var entry : pot.asMap().entrySet()) {
            if (entry.getKey() != product) out = out.plus(entry.getKey(), -entry.getValue() * (1 - kept(product.boilK(), entry.getKey().boilK(), sections, reflux)));
        }
        return out;
    }

    /** 每秒收得出几 mol：热先把回流的那几份也蒸一遍。 */
    public static double collected(double watts, double heatPerMol, int reflux) {
        return watts / heatPerMol / (reflux + 1);
    }

    /** 掺杂元素的氯化物的沸点，K：BCl₃、PCl₃、AsCl₃、GaCl₃；铟和重金属的氯化物按氯化铁计。 */
    private static double chlorideBoilK(Dopant dopant) {
        return switch (dopant) {
            case BORON -> 286;
            case PHOSPHORUS -> 349;
            case ARSENIC -> 403;
            case GALLIUM -> 474;
            case INDIUM, METAL -> 589;
        };
    }

    public static Trace distilled(Trace crude, double productBoilK, int sections, int reflux) {
        double[] out = new double[Dopant.values().length];
        for (Dopant dopant : Dopant.values()) {
            out[dopant.ordinal()] = crude.of(dopant) * kept(productBoilK, chlorideBoilK(dopant), sections, reflux);
        }
        return Trace.of(out);
    }

    /** 没有精馏过的三氯氢硅：重金属多半留在床里，硼、磷的氯化物跟着跑出来。折成做出来的硅里每立方厘米几个。 */
    static final Trace CRUDE_SILANE = Trace.of(Dopant.BORON, 4e17, Dopant.PHOSPHORUS, 8e17, Dopant.METAL, 1e17);
    /** 从下脚里氯化出来的四氯化锗：砷的氯化物沸点不远，带过来一些。 */
    static final Trace CRUDE_GERMANE = Trace.of(Dopant.ARSENIC, 5e17, Dopant.BORON, 1e14, Dopant.METAL, 1e17);

    // —— 西门子炉：1953 年起 ——
    /** 硅棒通电烧到这么热；低了不长，再高就软。 */
    public static final double ROD_MIN_K = 1273;
    public static final double ROD_K = 1373;
    /** 过一遍热棒，三氯氢硅几成被氢还原成硅，几成歧化成四氯化硅；其余原样出来，冷凝了再蒸。 */
    public static final double REDUCED = 0.25;
    public static final double DISPROPORTIONED = 0.40;
    /** 氢和三氯氢硅的配比，mol/mol。真实里要大大过量，过剩的回收再用。 */
    public static final double HYDROGEN_RATIO = 2;

    private Chlorosilanes() {}
}
