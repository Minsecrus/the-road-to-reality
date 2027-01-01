package com.trtr.process;

import com.trtr.chem.Element;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;

/**
 * 铸铁（docs/014 铸铁、017 铁基）。铁水直接浇进砂型；含硅 ≥ 1% 的是灰口铁（易切削），以下是白口铁（硬脆，不能上机床）。
 * 铸铁硬度 5.5，抗压强、抗拉弱，不能做梁和工具刃。
 */
public final class CastIron {
    public static final double HARDNESS = 5.5;
    public static final double GREY_SILICON_PERCENT = BlastFurnaceRules.GREY_SILICON;
    /** 一份型砂 = 砂 2 + 黏土 1 + 煤粉 1。 */
    public static final int SAND_PER_BATCH = 4;

    public enum Grade { GREY, WHITE }

    public static double siliconPercent(Mixture mixture) {
        return IronProperties.metalWeightPercent(mixture, Element.SI);
    }

    public static Grade grade(Mixture mixture) {
        return siliconPercent(mixture) >= GREY_SILICON_PERCENT - 1e-9 ? Grade.GREY : Grade.WHITE;
    }

    /** 只有灰口铁能切削：镗气缸、刨机架、铣齿轮。 */
    public static boolean machinable(Mixture mixture) {
        return grade(mixture) == Grade.GREY;
    }

    /** 含这么多铁的一份铁水（按比例取）。 */
    public static Mixture portion(Mixture hotMetal, double ironMol) {
        double iron = IronProperties.ironMol(hotMetal);
        return iron <= 1e-9 ? hotMetal.scaled(0) : hotMetal.scaled(Math.min(1, ironMol / iron));
    }

    private CastIron() {}
}
