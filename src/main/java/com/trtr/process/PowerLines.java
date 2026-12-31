package com.trtr.process;

import com.trtr.chem.Element;
import com.trtr.chem.Mixture;

/**
 * 架空线的规则：导线拉得动多长、冰压断它要多厚、瓷瓶扛多少伏、过了载多久断（docs/041）。纯数值，不依赖 Minecraft。
 * 电阻和载流量不在这里：和导线方块是同一根线，见 {@link Conductors}。
 */
public final class PowerLines {
    /**
     * 裸绞线，截面都按 70 mm² 一级：每米多重（kg）、多粗（mm）、拉多大力断（kN）。
     * 硬铜绞线按 BS 125、铝绞线按 IEC 61089 的强度乘截面；钢芯铝线取 BS 215 的 Mink（六股铝包一股钢）。
     */
    public enum Conductor {
        COPPER(0.62, 10.7, 26.5), ALUMINIUM(0.19, 10.7, 11.0), STEEL_CORED(0.255, 11.0, 21.7), IRON(0.55, 10.7, 28.0);

        final double kgPerMetre, millimetres, breakingKn;

        Conductor(double kgPerMetre, double millimetres, double breakingKn) {
            this.kgPerMetre = kgPerMetre;
            this.millimetres = millimetres;
            this.breakingKn = breakingKn;
        }

        /** 按成分认是哪种线：铝里绞着钢芯的，铁占到一成以上。 */
        public static Conductor of(Mixture metal) {
            double iron = Conductors.massPercent(metal, Element.FE);
            if (Conductors.massPercent(metal, Element.AL) >= 50) return iron >= 10 ? STEEL_CORED : ALUMINIUM;
            return iron >= 50 ? IRON : COPPER;
        }
    }

    /** 一卷线几米：一锭金属拉出来的，和一锭拉 8 段瓷瓶导线一样长。 */
    public static final int METRES_PER_COIL = 8;
    public static final int MIN_SPAN = 4;

    public static int coils(double span) {
        return (int) Math.ceil(span / METRES_PER_COIL - 1e-9);
    }

    // ---- 弧垂

    /** 放线时中点的垂度占档距的比例。实际的线在 1%～3%。 */
    public static final double SAG = 0.02;
    /** 热了一级、冰厚一级，多垂多少。真实的线从冷到满载，垂度约加倍。 */
    private static final double SAG_PER_HEAT = 0.006, SAG_PER_ICE = 0.004;

    /** 离一头 part（0～1）处比两头的连线低多少米。heat、ice 见 {@link #heatStep}、{@link #iceStep}。 */
    public static double sag(double span, double part, int heat, int ice) {
        return 4 * (SAG + SAG_PER_HEAT * heat + SAG_PER_ICE * ice) * span * part * (1 - part);
    }

    // ---- 覆冰

    /** 冰最多结这么厚，mm。重冰区的设计冰厚在 20～30 mm。 */
    public static final double MAX_ICE_MM = 25;
    /** 下一整天雪结满。一场雨凇实际要一两天。 */
    public static final double ICE_MM_PER_SECOND = MAX_ICE_MM / 1200;
    /** 电流过了载流量的这个比例，线自己是热的，结不了冰。真的电网也拿大电流融冰。 */
    public static final double ICE_FREE_LOAD = 0.5;
    private static final double GRAVITY = 9.81, ICE_DENSITY = 917;

    /** 一米线带着冰有多重，N。冰裹成一个圆筒。 */
    static double weight(Conductor conductor, double iceMm) {
        double ice = Math.PI * iceMm * (conductor.millimetres + iceMm) * 1e-6 * ICE_DENSITY;
        return (conductor.kgPerMetre + ice) * GRAVITY;
    }

    /**
     * 裹着这么厚的冰，这种线最多拉多长一档：垂度是 {@link #SAG} 的抛物线，水平张力 = 线重 × 档距 ÷ (8 × 垂度比)，
     * 不许超过拉断力的一半。
     */
    public static double longestSpan(Conductor conductor, double iceMm) {
        return conductor.breakingKn * 1000 / 2 * 8 * SAG / weight(conductor, iceMm);
    }

    /** 这一档扛得住多厚的冰，mm；怎样都压不断返回正无穷。 */
    public static double iceLimit(Conductor conductor, double span) {
        if (longestSpan(conductor, MAX_ICE_MM) >= span) return Double.POSITIVE_INFINITY;
        double low = 0, high = MAX_ICE_MM;
        for (int i = 0; i < 24; i++) {
            double middle = (low + high) / 2;
            if (longestSpan(conductor, middle) >= span) low = middle;
            else high = middle;
        }
        return low;
    }

    /** 看得出的几级冰：0 没有，3 快满了。 */
    public static int iceStep(double iceMm) {
        return iceMm < 2 ? 0 : iceMm < 8 ? 1 : iceMm < 16 ? 2 : 3;
    }

    // ---- 过载

    /** 线热起来的时间常数，秒。真的 70 mm² 裸线约五分钟，这里取一分钟，等得到也来得及拉闸。 */
    public static final double HEATING_SECONDS = 60;
    /** 温升到额定的这么多倍，硬拉的线退火变软，被自己的重量拉断。 */
    public static final double PARTING_HEAT = 1.3;

    /** 过一秒的温升；1 是在载流量下长久运行的温升。发热按电流的平方，散热按温升。 */
    public static double heat(double heat, double amperes) {
        double load = amperes / Conductors.WIRE_AMPACITY;
        return heat + (load * load - heat) / HEATING_SECONDS;
    }

    public static int heatStep(double heat) {
        return heat < 0.5 ? 0 : heat < 0.8 ? 1 : heat < 1.05 ? 2 : 3;
    }

    // ---- 绝缘

    /**
     * 一层瓷瓶在雨里扛的电压，V。这种小瓷瓶（低压线路用的蝶式瓶）的额定就是 1 kV；真的击穿电压还要高十来倍，
     * 但设计按额定走，这里过了额定就闪。
     */
    public static final double VOLTS_PER_INSULATOR = 1000;
    /** 干着的瓷瓶能多扛这么多倍。手册上干闪、湿闪电压之比在 1.5～2。 */
    public static final double DRY = 1.5;
    /** 过了耐压的这个比例，瓷瓶上滋滋冒电晕。 */
    public static final double CORONA = 0.8;

    public static double holds(int layers, boolean wet) {
        return layers * VOLTS_PER_INSULATOR * (wet ? 1 : DRY);
    }

    /** 过了这个电压算高压：不用碰到，靠近了就打火。 */
    public static final double HIGH_VOLTS = 1000;
    /** 带电的线碰到人的距离，m；高压再加上安全距离（OSHA 对 0.75～15 kV 规定 0.65 m）。 */
    private static final double TOUCH = 0.2, APPROACH = 0.65;

    public static double reach(double volts) {
        return volts > HIGH_VOLTS ? TOUCH + APPROACH : TOUCH;
    }

    private PowerLines() {}
}
