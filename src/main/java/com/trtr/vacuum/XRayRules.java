package com.trtr.vacuum;

import java.util.Map;

import com.trtr.chem.Element;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;

/** X 射线穿过东西剩多少。不依赖 Minecraft。 */
public final class XRayRules {
    /** 管电压的几档，kV；1913 年的 Coolidge 管用到 140。 */
    public static final int[] KILOVOLTS = {50, 80, 110, 140};
    public static final double MILLIAMPERES = 5;
    /** 重元素从碘、钡算起：片子上是一团浓黑。 */
    private static final double HEAVY = 100;

    /** 连续谱的有效能量约是管电压的一半，keV。 */
    public static double effectiveKev(double kilovolts) {
        return 0.5 * kilovolts;
    }

    /** 从原子量估原子序数：{@link Element} 里没有记。轻元素是一半，重的渐渐到四成（稳定谷的液滴模型）。 */
    static double atomicNumber(double mass) {
        return mass < 2 ? 1 : mass / (1.98 + 0.0155 * Math.pow(mass, 2.0 / 3));
    }

    /**
     * 质量衰减系数，cm²/g：光电 27.7·Z⁴/(A·E³)，低于 K 吸收边时小六倍，加康普顿 0.16。
     * 60 keV 上对 Al 0.28、Ca 0.66、Fe 1.2、Cu 1.6、W 3.7、Pb 5.0（NIST）都在一成多以内。
     */
    public static double attenuation(double mass, double kev) {
        double z = atomicNumber(mass);
        double edge = 0.0136 * (z - 3) * (z - 3);
        double photo = 27.7 * Math.pow(z, 4) / (mass * Math.pow(kev, 3));
        return (z > 3 && kev < edge ? photo / 6 : photo) + 0.16;
    }

    /**
     * @param passed 透过去的几成
     * @param heavy  挡掉的里面，重元素（碘、钡以上）占几成
     */
    public record View(double passed, double heavy) {}

    /** 一件东西的影子：质量按它的成分，横截面按一块矿石大小 100 cm² 摊开。 */
    public static View through(Mixture mixture, double kilovolts) {
        double kev = effectiveKev(kilovolts), total = 0, heavy = 0;
        for (Map.Entry<Substance, Double> part : mixture.asMap().entrySet()) {
            for (Map.Entry<Element, Integer> atom : part.getKey().formula().atoms().entrySet()) {
                double mass = atom.getKey().atomicMass();
                double stopped = attenuation(mass, kev) * mass * atom.getValue() * part.getValue() / 100;
                total += stopped;
                if (mass > HEAVY) heavy += stopped;
            }
        }
        return new View(Math.exp(-total), total <= 0 ? 0 : heavy / total);
    }

    /**
     * 离管子一米处每秒的剂量，Gy。没加滤片的老管子约 0.15 mGy/mAs（100 kV），随电压的平方涨。
     */
    public static double grayPerSecond(double kilovolts) {
        return 1.5e-4 * MILLIAMPERES * Math.pow(kilovolts / 100, 2);
    }

    /** 机器用的电，W：高压乘管流，加灯丝和变压器。整流管装上，两个半波都用得着，像亮一倍。 */
    public static double watts(double kilovolts) {
        return kilovolts * MILLIAMPERES + 100;
    }

    /** 皮肤照到这么多就起红斑、溃烂，Gy。 */
    public static final double SKIN_BURN_GRAY = 2;
    /** 世界的钟比玩家的快七十二倍（一天二十分钟）：站一秒算照一分多钟。 */
    public static final double WORLD_CLOCK = 72;

    private XRayRules() {}
}
