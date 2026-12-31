package com.trtr.process;

import static com.trtr.chem.LeadSilverSubstances.*;

import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.LeadSilverReactions;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 渗锌法黄铜（docs/013 M3d 锌与黄铜）：铜、炉甘石、木炭装进密封坩埚，窑里烧到锌被还原成蒸气，
 * 蒸气直接溶进铜。铜吃锌有上限，含锌最多 28%，多出来的开封时跑掉。纯 Java。
 */
public final class Cementation {
    public static final double MAX_ZINC_PERCENT = 28.0;
    public static final double MIN_K = LeadSilverReactions.ZINC_REDUCTION.condition().minTempK();

    /** 烧成后的坩埚：金属、残渣、白白跑掉的锌（mol）。 */
    public record Result(Mixture metal, Mixture residue, double zincLost) {
        public Mixture contents() {
            return metal.plusAll(residue);
        }
    }

    public static boolean isMetal(Substance substance) {
        return substance == TRTRSubstances.COPPER || substance == BETA_BRASS;
    }

    /** 能装进渗锌坩埚的锌料：炉甘石或焙烧过的氧化锌。 */
    public static boolean zincSource(Mixture mixture) {
        return mixture.contains(SMITHSONITE) || mixture.contains(ZINC_OXIDE);
    }

    /** 该窑温下保温后的结果；温度不够原样返回（什么也没跑）。 */
    public static Result fire(Mixture charge, double temperatureK) {
        if (temperatureK < MIN_K) {
            return new Result(charge.filter(Cementation::isMetal), charge.filter(substance -> !isMetal(substance)), 0);
        }
        Mixture hot = charge.atTemperature(temperatureK);
        hot = LeadSilverReactions.SMITHSONITE_DECOMPOSITION.solve(hot).output();
        hot = LeadSilverReactions.ZINC_REDUCTION.solve(hot).output();
        double vapour = hot.amountOf(ZINC);
        double copperAtoms = hot.amountOf(TRTRSubstances.COPPER) + hot.amountOf(BETA_BRASS);
        double room = MAX_ZINC_PERCENT / (100 - MAX_ZINC_PERCENT) * copperAtoms * Element.CU.atomicMass() / Element.ZN.atomicMass() - hot.amountOf(BETA_BRASS);
        double absorbed = Math.max(0, Math.min(Math.min(vapour, room), hot.amountOf(TRTRSubstances.COPPER)));
        Mixture cooled = hot.plus(ZINC, -vapour).plus(TRTRSubstances.COPPER, -absorbed).plus(BETA_BRASS, absorbed)
                .filter(substance -> substance != TRTRSubstances.CARBON_MONOXIDE
                        && substance != TRTRSubstances.CARBON_DIOXIDE)
                .atTemperature(Heat.AMBIENT_K);
        return new Result(cooled.filter(Cementation::isMetal), cooled.filter(substance -> !isMetal(substance)),
                vapour - absorbed);
    }

    public static double zincPercent(Mixture metal) {
        return MaterialProperties.weightPercent(metal.filter(Cementation::isMetal), Element.ZN);
    }

    private Cementation() {}
}
