package com.trtr.process;

import com.trtr.chem.Element;
import com.trtr.chem.Mixture;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.TRTRReactions;
import com.trtr.chem.TRTRSubstances;

/** 陶窑内的化学（docs/012）：充足空气、当前窑温下求解。 */
public final class KilnRules {
    public static final int SOAK_SECONDS = 30;
    public static final double ANNEAL_K = 700;
    /** 高过这个窑温用手掏砖，细泥砖急冷开裂（docs/017）。 */
    /** 什么泥坯烧到这么热都成了。 */
    public static final double HOTTEST_CLAY_K = 1600;
    public static final double FINE_CLAY_SHOCK_K = 800;
    private static final double EXCESS_AIR_MOL = 1.0e6;
    private static final ReactionRegistry KILN = TRTRReactions.kilnRegistry();

    /** 扩展点（脚本）：往陶窑的反应表末尾加一条反应。 */
    public static synchronized void registerReaction(com.trtr.chem.Reaction reaction) {
        KILN.register(reaction);
    }

    /** 陶窑此刻实际求解用的反应表。 */
    public static java.util.List<com.trtr.chem.Reaction> reactions() {
        return KILN.all();
    }

    /**
     * 这个转变要不要窑里的空气：产物（固体里剩下的氧，加上跑掉的碳、硫、氢按 CO2、SO2、H2O 带走的氧）
     * 比原料自己带的氧多，多出来的就得从空气里来。硫化矿焙烧要，石灰石、粘土不要。
     */
    public static boolean needsAir(Mixture before, Mixture after) {
        double gained = change(before, after, Element.O) - 2 * change(before, after, Element.C)
                - 2 * change(before, after, Element.S) - change(before, after, Element.H) / 2;
        return gained > 1e-6;
    }

    private static double change(Mixture before, Mixture after, Element element) {
        return LeadSmelting.atoms(after, element) - LeadSmelting.atoms(before, element);
    }

    public enum CeramicStage { RAW, EARTHENWARE, STONEWARE }

    /** 物料在窑温下、氧化气氛中的稳态成分（气体已排走）。 */
    public static Mixture fire(Mixture charge, double temperatureK) {
        Mixture hot = charge.atTemperature(temperatureK).plus(TRTRSubstances.OXYGEN, EXCESS_AIR_MOL);
        return KILN.settle(hot).filter(substance -> substance != TRTRSubstances.OXYGEN).withoutGases();
    }

    /** 黏土坯在该窑温下能烧到哪一级：由高岭石的反应产物决定，不查表。 */
    public static CeramicStage ceramicStage(double temperatureK) {
        Mixture fired = fire(Mixture.of(temperatureK, TRTRSubstances.KAOLINITE, 3), temperatureK);
        if (fired.contains(TRTRSubstances.MULLITE)) {
            return CeramicStage.STONEWARE;
        }
        return fired.contains(TRTRSubstances.METAKAOLIN) ? CeramicStage.EARTHENWARE : CeramicStage.RAW;
    }

    /** 两份成分是否相同到可以认为"没有变化"。 */
    public static boolean sameComposition(Mixture a, Mixture b) {
        if (!a.components().equals(b.components())) {
            return false;
        }
        for (var entry : a.asMap().entrySet()) {
            if (Math.abs(entry.getValue() - b.amountOf(entry.getKey())) > 1e-6) {
                return false;
            }
        }
        return true;
    }

    private KilnRules() {}
}
