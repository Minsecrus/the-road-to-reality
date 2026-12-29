package com.trtr.process;

import com.trtr.chem.Heat;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;

/**
 * 洗煤（docs/019 重选、014 焦炭）。煤轻（1.3），夹在里面的黄铁矿（5.0）和矸石（2.6）重：
 * 在跳汰机里重的沉下去成矸石，浮在上层的是洗煤。和选矿相反，要的是轻的那一份。纯数值。
 *
 * <pre>
 * 黄铁矿脱除率 = 设备的重矿物保留率 × 62.5%（成粒的黄铁矿；细粒浸染的和有机硫洗不掉）
 * 灰分脱除率   = 设备的重矿物保留率 × 52%
 * 煤的损失     = 设备的轻矿物保留率（跟着矸石走的煤）
 *
 * 跳汰机（0.96 / 0.06）：硫 −60%，灰 −50%，煤损失 6%
 * 一块烟煤（C 8、H₂ 3、黄铁矿 0.1、SiO₂ 0.5）→ 洗煤（C 7.52、H₂ 2.82、黄铁矿 0.04、SiO₂ 0.25）+ 矸石（其余）
 * 洗煤炼的焦：硫 0.07 mol/块（原煤 0.17），灰 0.36 mol/块（原煤 0.71）
 * </pre>
 */
public final class CoalWashing {
    public static final double PYRITE_LIBERATED = 0.625;
    public static final double ASH_LIBERATED = 0.52;

    /** 一块煤洗出来的两份：洗煤和矸石。两份加起来就是原煤。 */
    public record Washed(Mixture clean, Mixture refuse) {}

    public static double pyriteRemoved(Dressing.Gravity gravity) {
        return gravity.heavyKept() * PYRITE_LIBERATED;
    }

    public static double ashRemoved(Dressing.Gravity gravity) {
        return gravity.heavyKept() * ASH_LIBERATED;
    }

    public static double coalLost(Dressing.Gravity gravity) {
        return gravity.lightKept();
    }

    public static Washed wash(Mixture coal, Dressing.Gravity gravity) {
        double pyrite = pyriteRemoved(gravity);
        double ash = ashRemoved(gravity);
        double lost = coalLost(gravity);
        Mixture refuse = Mixture.empty(Heat.AMBIENT_K);
        for (var entry : coal.asMap().entrySet()) {
            double share = entry.getKey() == IronworksChemistry.PYRITE ? pyrite : entry.getKey() == TRTRSubstances.SILICA ? ash : lost;
            refuse = refuse.plus(entry.getKey(), entry.getValue() * share);
        }
        Mixture clean = coal.atTemperature(Heat.AMBIENT_K);
        for (var entry : refuse.asMap().entrySet()) {
            clean = clean.plus(entry.getKey(), -entry.getValue());
        }
        return new Washed(clean, refuse);
    }

    /** 跳汰机洗出来的标准洗煤。 */
    public static Mixture washedCoal() {
        return wash(Coking.coal(), Dressing.Gravity.JIG).clean();
    }

    /** 跳汰机洗一块标准烟煤的矸石。 */
    public static Mixture refuse() {
        return wash(Coking.coal(), Dressing.Gravity.JIG).refuse();
    }

    private CoalWashing() {}
}
