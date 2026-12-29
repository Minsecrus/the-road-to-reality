package com.trtr.process;

import com.trtr.chem.Mixture;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.TRTRReactions;
import com.trtr.chem.TRTRSubstances;

/** 陶窑内的化学（docs/012）：充足空气、当前窑温下求解。 */
public final class KilnRules {
    public static final int SOAK_SECONDS = 30;
    public static final double ANNEAL_K = 700;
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
