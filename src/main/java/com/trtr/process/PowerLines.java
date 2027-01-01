package com.trtr.process;

import com.trtr.chem.Element;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;

/**
 * 架空线的规则：导线拉得动多长、冰压断它要多厚、瓷瓶扛多少伏（docs/041）。纯数值，不依赖 Minecraft。
 * 电阻、载流量、过载烧断不在这里：和导线方块是同一根线，见 {@link Conductors}。
 */
public final class PowerLines {
    /** 线的种类：只管叫什么、怎么画。多重、多粗、多结实照金属算，见 {@link Wire}。 */
    public enum Conductor {
        COPPER, ALUMINIUM, STEEL_CORED, IRON;

        /** 按成分认是哪种线：铝里绞着钢芯的，铁占到一成以上。 */
        public static Conductor of(Mixture metal) {
            double iron = metal.weightPercent(Element.FE);
            if (metal.weightPercent(Element.AL) >= 50) return iron >= 10 ? STEEL_CORED : ALUMINIUM;
            return iron >= 50 ? IRON : COPPER;
        }
    }

    /**
     * 一卷金属拉成 {@link #METRES_PER_COIL} 米的裸绞线：每米多重（kg）、多粗（mm）、拉多大力断（kN）。全由这卷金属的成分和重量算，
     * 所以一锭拉出来的线还是一锭重。一锭铜合 9 mm² 的线，风里吹着正好带得动 100 A 上下（{@link Conductors#WIRE_AMPACITY}）。
     */
    public record Wire(double kgPerMetre, double millimetres, double breakingKn) {
        /** 七股绞成一根，外径比同样截面的圆棒大这么多。 */
        private static final double STRANDING = 1.13;

        public static Wire of(Mixture coil) {
            double section = MaterialProperties.volumeCm3(coil) / METRES_PER_COIL; // cm³ per metre is mm²
            return new Wire(coil.totalMass() / 1000 / METRES_PER_COIL, STRANDING * Math.sqrt(4 * section / Math.PI),
                    MaterialProperties.tensileMPa(coil, true) * section / 1000);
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

    /** 冰最多结这么厚，mm：美国电气安全规范（NESC）重冰区的设计冰厚，半英寸。 */
    public static final double MAX_ICE_MM = 12.7;
    /** 下一整天雪结满。一场雨凇实际要一两天。 */
    public static final double ICE_MM_PER_SECOND = MAX_ICE_MM / 1200;
    /** 电流过了载流量的这个比例，线自己是热的，结不了冰。真的电网也拿大电流融冰。 */
    public static final double ICE_FREE_LOAD = 0.5;
    private static final double GRAVITY = 9.81, ICE_DENSITY = 917;

    /** 一米线带着冰有多重，N。冰裹成一个圆筒。 */
    static double weight(Wire conductor, double iceMm) {
        double ice = Math.PI * iceMm * (conductor.millimetres + iceMm) * 1e-6 * ICE_DENSITY;
        return (conductor.kgPerMetre + ice) * GRAVITY;
    }

    /**
     * 裹着这么厚的冰，这种线最多拉多长一档：垂度是 {@link #SAG} 的抛物线，水平张力 = 线重 × 档距 ÷ (8 × 垂度比)，
     * 不许超过拉断力的一半。
     */
    public static double longestSpan(Wire conductor, double iceMm) {
        return conductor.breakingKn * 1000 / 2 * 8 * SAG / weight(conductor, iceMm);
    }

    /** 这一档扛得住多厚的冰，mm；怎样都压不断返回正无穷。 */
    public static double iceLimit(Wire conductor, double span) {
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
        return iceMm < 1 ? 0 : iceMm < 4 ? 1 : iceMm < 8 ? 2 : 3;
    }

    // ---- 过载：什么时候断和导线方块同一条规矩（Conductors.heat），这里只管看得出几级热

    /** 0 凉，1 温热、垂得低些，2 过了载流量，3 快断了。 */
    public static int heatStep(double heat, double amperes) {
        return heat >= Conductors.WIRE_HEAT / 2 ? 3 : heat > 0 ? 2 : amperes > 0.7 * Conductors.WIRE_AMPACITY ? 1 : 0;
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
