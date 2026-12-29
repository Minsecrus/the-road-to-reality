package com.trtr.process;

import java.util.Map;

import com.trtr.chem.Heat;
import com.trtr.chem.LateChemReactions;
import com.trtr.chem.LateChemSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;

/**
 * 王水回收铂（docs/014、016）。用旧的铂催化剂——氨氧化炉磨损的铂网、接触法被砷毒死的铂网——里的铂还在：
 *
 * <pre>
 * 投进热王水（盐酸 + 硝酸，≥ 330 K）   3Pt + 4HNO3 + 18HCl → 3H2PtCl6 + 4NO + 8H2O   铂进溶液，砷霜等不溶的留在槽底
 * 加氯化铵                            H2PtCl6 + 2NH4Cl → (NH4)2PtCl6↓ + 2HCl        黄色沉淀，沉底后刮出
 * 入窑灼烧（≥ 700 K）                 3(NH4)2PtCl6 → 3Pt + 2NH4Cl + 16HCl + 2N2     海绵铂，一粒铂
 * </pre>
 *
 * 前两步是容器里的水溶液反应，由溶液的通用求解器跑；这里是第三步和各处要用的数。
 */
public final class PlatinumRecovery {
    /** 一张氨氧化铂网的铂，mol（与 PlatinumGauzeRecipe.GAUZE_PLATINUM_MOL 相同）。 */
    public static final double GAUZE_PLATINUM_MOL = 0.05;
    /** 一张接触法铂网的铂，mol（chemworks 的默认成分）。 */
    public static final double NET_PLATINUM_MOL = 0.1;
    public static final double DISSOLVE_MIN_K = LateChemReactions.PLATINUM_IN_AQUA_REGIA.condition().minTempK();
    public static final double IGNITION_K = LateChemReactions.CHLOROPLATINATE_IGNITION.condition().minTempK();

    /** 灼烧的结果：留在窑里的固体，和跑掉的气体（氯化氢、氮气、升华的氯化铵和砷霜）。 */
    public record Ignited(Mixture solids, Mixture gases) {}

    /** 磨损到只剩 activity（0～1）的铂网里还有多少铂：磨掉的随气流走了，剩下的都在网上。 */
    public static Mixture gauzeMetal(double activity) {
        double left = Math.max(0, Math.min(1, activity));
        return Mixture.of(Heat.AMBIENT_K, LateChemSubstances.PLATINUM, GAUZE_PLATINUM_MOL * left);
    }

    public static boolean ignitable(Mixture crystals) {
        return crystals.amountOf(LateChemSubstances.AMMONIUM_CHLOROPLATINATE) > 1e-9;
    }

    /** 窑温下灼烧一份沉淀；不到温度原样返回。 */
    public static Ignited ignite(Mixture crystals, double temperatureK) {
        Mixture none = Mixture.empty(Heat.AMBIENT_K);
        if (!ignitable(crystals) || temperatureK < IGNITION_K) {
            return new Ignited(crystals, none);
        }
        Mixture hot = LateChemReactions.CHLOROPLATINATE_IGNITION.solve(crystals.atTemperature(temperatureK)).output();
        Mixture solids = none;
        Mixture gases = none;
        for (Map.Entry<Substance, Double> entry : hot.asMap().entrySet()) {
            if (entry.getKey().phaseAt(temperatureK) == Substance.Phase.GAS) gases = gases.plus(entry.getKey(), entry.getValue());
            else solids = solids.plus(entry.getKey(), entry.getValue());
        }
        return new Ignited(solids, gases);
    }

    private PlatinumRecovery() {}
}
