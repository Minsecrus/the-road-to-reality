package com.trtr.process;

import com.trtr.chem.ChemWorksReactions;
import com.trtr.chem.ChemWorksSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 钒触媒的来路（docs/014 接触法、016）：
 *
 * <pre>
 * 磁铁矿带一点钒尖晶石 → 高炉里钒进铁水 → 转炉硅锰期先于碳氧化，出钢时倒出钒渣（炉里不加石灰）
 * 钒渣磨细，配纯碱入窑（≥1000 K）   4FeV2O4 + 4Na2CO3 + 5O2 → 8NaVO3 + 2Fe2O3 + 4CO2
 * 水浸，清液加铵盐                  NaVO3 + NH4Cl → NH4VO3↓ + NaCl（硫酸铵也行）
 * 沉淀入窑（≥650 K）                2NH4VO3 → V2O5 + 2NH3 + H2O
 * 五氧化二钒 + 钾碱 + 硅藻土         → 钒触媒
 * </pre>
 *
 * 沉钒是容器里的水溶液反应，煅烧在 {@link SodaRules} 的窑内干法表里；这里是焙烧和配触媒要用的数。
 */
public final class VanadiumRules {
    /** 一份钒触媒的 V2O5，mol。 */
    public static final double CATALYST_MOL = 0.5;
    /** 一份钾碱和一块硅藻土最多载出几份触媒。 */
    public static final int CATALYST_PER_CARRIER = 8;
    /** 配触媒的晶体里 V2O5 至少占的摩尔分数。 */
    public static final double MIN_PURITY = 0.6;
    public static final double ROAST_K = ChemWorksReactions.VANADIUM_ROASTING.condition().minTempK();
    public static final double CALCINE_K = ChemWorksReactions.METAVANADATE_CALCINATION.condition().minTempK();
    private static final double EXCESS_AIR_MOL = 1.0e6;
    private static final ReactionRegistry ROASTING = new ReactionRegistry().register(ChemWorksReactions.VANADIUM_ROASTING);

    /** 窑温下、空气里焙烧后的全部产物（含放出的 CO2，不含空气）。 */
    private static Mixture settled(Mixture charge, double temperatureK) {
        return ROASTING.settle(charge.atTemperature(temperatureK).plus(TRTRSubstances.OXYGEN, EXCESS_AIR_MOL))
                .filter(substance -> !substance.equals(TRTRSubstances.OXYGEN));
    }

    /** 焙烧后留下的固体；不到温度原样返回。 */
    public static Mixture roast(Mixture charge, double temperatureK) {
        return settled(charge, temperatureK).withoutGases().atTemperature(Heat.AMBIENT_K);
    }

    /** 焙烧放出的 CO2。 */
    public static Mixture roastGases(Mixture charge, double temperatureK) {
        return settled(charge, temperatureK).filter(substance -> substance.equals(TRTRSubstances.CARBON_DIOXIDE));
    }

    /** 焙透一份渣要的纯碱，mol。 */
    public static double sodaFor(Mixture slag) {
        return slag.amountOf(IronworksChemistry.COULSONITE);
    }

    /** 这些五氧化二钒配得出几份触媒；太杂或不够一份是 0。 */
    public static int catalysts(Mixture oxide) {
        Substance pentoxide = ChemWorksSubstances.VANADIUM_PENTOXIDE;
        double total = oxide.totalMoles();
        if (total <= 0 || oxide.amountOf(pentoxide) / total < MIN_PURITY) return 0;
        return Math.min(CATALYST_PER_CARRIER, (int) Math.floor(oxide.amountOf(pentoxide) / CATALYST_MOL + 1e-9));
    }

    private VanadiumRules() {}
}
