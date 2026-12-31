package com.trtr.process;

import static com.trtr.chem.LeadSilverSubstances.*;

import com.trtr.chem.Heat;
import com.trtr.chem.LeadSilverReactions;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;

/**
 * 下行蒸馏罐（docs/013 M3d 锌、汞；M3 支线的硫与绿矾油）：密封的罐子倒置在火上，罐口朝下接冷凝室，
 * 蒸气向下进入冷处凝结。纯 Java。四种料共用一只罐子：
 * 炉甘石（或氧化锌）加炭出锌，朱砂出汞，黄铁矿出硫，绿矾出三氧化硫。
 */
public final class RetortRules {
    /** 每罐锌的回收率（013）；其余从缝里跑掉，一见空气就烧回氧化锌。 */
    public static final double ZINC_RECOVERY = 0.6;
    public static final double MERCURY_RECOVERY = 0.9;
    public static final double SULFUR_RECOVERY = 0.8;
    /** 干馏绿矾时冷凝室留得住的三氧化硫；所以第一份硫酸量少。 */
    public static final double TRIOXIDE_RECOVERY = 0.5;
    public static final double CAPACITY_MOL = 80;

    /** 一步的结果：罐里剩的料、冷凝室里新凝下来的、跑到外面的气体与烟。 */
    public record Result(Mixture residue, Mixture condensate, Mixture lost) {}

    public static boolean distillable(Mixture charge) {
        return charge.contains(SMITHSONITE) || charge.contains(ZINC_OXIDE) || charge.contains(CINNABAR)
                || charge.contains(PYRITE) || charge.contains(FERROUS_SULFATE) || charge.contains(ZINC)
                || charge.contains(SULFUR) || charge.contains(MERCURY);
    }

    /** 一步（1 秒）：罐温下各反应进行到底，挥发物按回收率分到冷凝室与外面。 */
    public static Result step(Mixture charge, double temperatureK) {
        Mixture hot = charge.atTemperature(temperatureK);
        hot = LeadSilverReactions.SMITHSONITE_DECOMPOSITION.solve(hot).output();
        hot = LeadSilverReactions.ZINC_REDUCTION.solve(hot).output();
        // The charging hole lets in just enough air to burn the sulfur off the cinnabar.
        hot = LeadSilverReactions.CINNABAR_ROASTING.solve(hot.plus(TRTRSubstances.OXYGEN, hot.amountOf(CINNABAR))).output();
        hot = hot.filter(substance -> substance != TRTRSubstances.OXYGEN);
        hot = LeadSilverReactions.PYRITE_DECOMPOSITION.solve(hot).output();
        hot = LeadSilverReactions.VITRIOL_DISTILLATION.solve(hot).output();

        Mixture condensate = Mixture.empty(Heat.AMBIENT_K);
        Mixture lost = Mixture.empty(Heat.AMBIENT_K);
        double zinc = temperatureK >= ZINC.boilK() ? hot.amountOf(ZINC) : 0;
        double mercury = temperatureK >= MERCURY.boilK() ? hot.amountOf(MERCURY) : 0;
        double sulfur = temperatureK >= SULFUR.boilK() ? hot.amountOf(SULFUR) : 0;
        double trioxide = hot.amountOf(SULFUR_TRIOXIDE);
        double germanium = 0;
        if (zinc > 0) {
            condensate = condensate.plus(ZINC, zinc * ZINC_RECOVERY);
            lost = lost.plus(ZINC_OXIDE, zinc * (1 - ZINC_RECOVERY));
            // 锗的低价氧化物也挥发：一半随锌烟跑进烟道，一半留在罐里的渣中。锗就是从这两样下脚里收的。
            germanium = hot.amountOf(com.trtr.semiconductor.SemiconductorSubstances.GERMANIUM_DIOXIDE) / 2;
            lost = lost.plus(com.trtr.semiconductor.SemiconductorSubstances.GERMANIUM_DIOXIDE, germanium);
        }
        if (mercury > 0) {
            condensate = condensate.plus(MERCURY, mercury * MERCURY_RECOVERY);
            lost = lost.plus(MERCURY, mercury * (1 - MERCURY_RECOVERY));
        }
        if (sulfur > 0) {
            condensate = condensate.plus(SULFUR, sulfur * SULFUR_RECOVERY);
            lost = lost.plus(TRTRSubstances.SULFUR_DIOXIDE, sulfur * (1 - SULFUR_RECOVERY));
        }
        if (trioxide > 0) {
            condensate = condensate.plus(SULFUR_TRIOXIDE, trioxide * TRIOXIDE_RECOVERY);
            lost = lost.plus(SULFUR_TRIOXIDE, trioxide * (1 - TRIOXIDE_RECOVERY));
        }
        Mixture residue = hot.plus(com.trtr.semiconductor.SemiconductorSubstances.GERMANIUM_DIOXIDE, -germanium).plus(ZINC, -zinc).plus(MERCURY, -mercury).plus(SULFUR, -sulfur)
                .plus(SULFUR_TRIOXIDE, -trioxide);
        Mixture solids = residue.withoutGases();
        lost = lost.plusAll(residue.filter(substance -> !solids.contains(substance)).atTemperature(Heat.AMBIENT_K));
        return new Result(solids, condensate, lost);
    }

    private RetortRules() {}
}
