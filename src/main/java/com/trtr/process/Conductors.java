package com.trtr.process;

/**
 * 导线、母线的电阻与载流能力（docs/018 电：过载保护）。金属本身的相对电阻在 {@link com.trtr.chem.MaterialProperties#relativeResistance}。
 */
public final class Conductors {
    /** 每格导线的截面系数：1 欧姆·格是纯铜线的基准。 */
    public static final double WIRE_SECTION = 0.01;
    /** 导线的载流上限，A：超过就烧。 */
    public static final double WIRE_AMPACITY = 100;
    /** 母线截面是导线的 20 倍。 */
    public static final double BUSBAR_AMPACITY = 2000;
    /** 熔断器装得下的几种熔丝，A。六十安的低于导线的载流上限，护得住导线；再大的只护得住母线。头一个是刚装上时的样子。 */
    public static final double[] FUSE_STEPS = {60, 100, 200, 600, 15, 30};

    /**
     * 过载发热，按额定电流的热量计、一秒一秒攒：超载时每秒多出（电流 ÷ 额定）² − 1，不超载就散掉。
     * 攒到这么多就断。电动机起步那一两秒三倍的电流两样都扛得住，短路当场断；熔断器总比导线先到。
     */
    public static final double WIRE_HEAT = 6;
    public static final double FUSE_HEAT = 14;

    public static double heat(double before, double amperes, double rated) {
        double load = amperes / rated;
        return Math.max(0, before + load * load - 1);
    }

    /** 一格导线的电阻，欧姆。 */
    public static double wireOhm(double relativeResistance) {
        return com.trtr.network.ElectricSettlement.segmentResistance(1, relativeResistance, WIRE_SECTION);
    }

    /** 一格母线的电阻：同材料导线的 1/20。 */
    public static double busbarOhm(double relativeResistance) {
        return wireOhm(relativeResistance) * com.trtr.network.ElectricSettlement.BUSBAR_FACTOR;
    }

    // ---- 分级保护：谁先热够谁先断，断了以后串在同一条路上的别的就没电流了

    /** 一只保护断开以后，电弧还要烧这么久，s。熔断器几十毫秒，油断路器一百毫秒上下。 */
    public static final double CLEARING = 0.05;
    /** 短路时上一级至少要大这么多倍才分得清（IEC 60269 的 gG 熔断器按 1.6 : 1 配合）。 */
    public static final double GRADING = 1.6;

    /** 这一秒里走到几分之几秒时，热攒够了该断。还没攒够返回无穷大。 */
    public static double opensAt(double heat, double amperes, double rated, double holds) {
        double load = amperes / rated, rate = load * load - 1;
        return heat < holds ? Double.POSITIVE_INFINITY : rate <= 0 ? 0 : Math.clamp(1 - (heat - holds) / rate, 0, 1);
    }

    /** 电流大得没有边时，断开之前要放过去多少：攒满那么多热，按额定电流的平方折算。短路时比的是它。 */
    public static double letsThrough(double rated, double holds) {
        return holds * rated * rated;
    }

    /** 下面那只断了，上面这只站不站得住。 */
    public static boolean graded(double above, double below) {
        return above >= below * GRADING * GRADING;
    }

    // ---- 接地极

    /**
     * 打进地里的一根铜包钢棒，有 share 那么大一截在电阻率 ohmMetres 的土里，这一截给出的电导，S。
     * 单根垂直接地极 R = ρ ÷ 2πL × (ln(8L ÷ d) − 1)（Sunde），L 取 2.4 m、d 取 16 mm，R 约是 ρ 的四成；
     * 几层土各管一截，电导相加。
     */
    public static double rodSiemens(double ohmMetres, double share) {
        double length = 2.4, diameter = 0.016;
        return share * 2 * Math.PI * length / (ohmMetres * (Math.log(8 * length / diameter) - 1));
    }

    /** 碰到带电裸线受的伤，半颗心：电压越高、电流越大越重；上千伏的线碰一下就要命。 */
    public static float shock(double volts, double amperes) {
        return (float) (2 + Math.min(8, amperes / 10) + Math.max(0, volts - 110) / 60);
    }

    private Conductors() {}
}
