package com.trtr.process;

import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;

/**
 * 发电机、电动机、变压器里变成热的那部分（docs/017 电阻率）。
 *
 * <p>一台十千瓦、电解铜绕组的共损 15%：绕组 8.7%（正比于相对电阻）、铁芯 4.3%、轴承和风摩 2%。坩埚铜（相对电阻 7）绕的
 * 绕组损 61%，三分之二的电变成热。硅钢片铁芯把铁损减半，到 87%。
 *
 * <p>机器越大越省。铜里的电流密度、铁里的磁通密度各有各的上限，大小机器都用到头，所以：
 *
 * <pre>
 * 转矩 ∝ 磁通（铁的截面，尺寸²）× 电流（铜的截面，尺寸²）   同样的转速，出力 ∝ 尺寸⁴
 * 铜损 = 电阻率 × 电流密度² × 铜的体积 ∝ 尺寸³；铁损 ∝ 铁的体积 ∝ 尺寸³；风摩损也跟着表面和重量涨，慢于出力
 * 每送一瓦损掉的 ∝ 尺寸³ ÷ 尺寸⁴ = 1 ÷ 尺寸 ∝ 出力^(−1/4)
 * </pre>
 *
 * 从十千瓦的 87% 推上去，110 kW 是 92.9%，1 MW 是 95.9%，100 MW 是 98.7%；实际的电机铭牌（IEC 60034-30 的 IE1）是 87.6%、93.3%，
 * 大型水轮发电机 98% 出头。变压器同一条律：一只线圈十千瓦时损 2%，两只合起来十千伏安 96%、一百千伏安 97.8%、一兆伏安 98.7%。
 */
public final class MachineLosses {
    public static final double COPPER_LOSS = 0.087;
    public static final double CORE_LOSS = 0.043;
    public static final double FRICTION = 0.02;
    /** 变压器的一只线圈：没有气隙，也没有转的东西。 */
    public static final double COIL_COPPER_LOSS = 0.012, COIL_CORE_LOSS = 0.008;
    /** 上面这几个数是多大的机器，W。一格机座最小也按这么大做；带得再轻，也不比它更差。 */
    public static final double REFERENCE_WATTS = 10_000;
    /** 再差的绕组也剩这么多。 */
    public static final double WORST = 0.1;

    /** 绕组的相对电阻；没记绕组的（旧存档的机器）按电解铜。 */
    public static double windingResistance(Mixture winding) {
        return winding.isEmpty() ? 1 : MaterialProperties.relativeResistance(winding);
    }

    /** 容量 watts 的一台，每瓦的损耗是基准那台的几成。 */
    public static double perWatt(double watts) {
        return watts <= REFERENCE_WATTS ? 1 : Math.pow(watts / REFERENCE_WATTS, -0.25);
    }

    /** 轴功率与电功率之间剩下的比例，0～1。 */
    public static double efficiency(double windingResistance, double coreLoss, double watts) {
        return Math.max(WORST, 1 - (COPPER_LOSS * windingResistance + CORE_LOSS * coreLoss + FRICTION) * perWatt(watts));
    }

    /** 过一只变压器线圈剩下的比例。 */
    public static double coil(double windingResistance, double coreLoss, double watts) {
        return Math.max(WORST, 1 - (COIL_COPPER_LOSS * windingResistance + COIL_CORE_LOSS * coreLoss) * perWatt(watts));
    }

    private MachineLosses() {}
}
