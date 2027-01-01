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
    /** 熔断器的额定电流：低于导线的载流上限，所以先断的是它。 */
    public static final double FUSE_AMPERES = 60;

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

    /**
     * 过载时烧掉什么（docs/018：没有熔断器时过载烧毁导线）。熔断器比导线先动作：
     * 只要这一秒有熔断器过流，导线就不烧。
     */
    public enum Trip { NONE, FUSE, WIRE }

    public static Trip trip(boolean fuseOverCurrent, boolean wireOverCurrent) {
        return fuseOverCurrent ? Trip.FUSE : wireOverCurrent ? Trip.WIRE : Trip.NONE;
    }

    /** 碰到带电裸线受的伤，半颗心：电压越高、电流越大越重；上千伏的线碰一下就要命。 */
    public static float shock(double volts, double amperes) {
        return (float) (2 + Math.min(8, amperes / 10) + Math.max(0, volts - 110) / 60);
    }

    private Conductors() {}
}
