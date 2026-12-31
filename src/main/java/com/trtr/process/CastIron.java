package com.trtr.process;

import com.trtr.chem.Element;
import com.trtr.chem.IronProperties;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;

/**
 * 铸铁（docs/014 铸铁、017 铁基）。铁水直接浇进砂型；含硅 ≥ 1% 的是灰口铁（易切削），以下是白口铁（硬脆，不能上机床）。
 * 铸铁硬度 5.5，抗压强、抗拉弱，不能做梁和工具刃。
 */
public final class CastIron {
    public static final double HARDNESS = 5.5;
    public static final double GREY_SILICON_PERCENT = BlastFurnaceRules.GREY_SILICON;
    /** 铁水浇进砂型后凝固的秒数。 */
    public static final int SOLIDIFY_SECONDS = 20;
    /** 一份型砂 = 砂 2 + 黏土 1 + 煤粉 1。 */
    public static final int SAND_PER_BATCH = 4;

    public enum Grade { GREY, WHITE }

    /** 铸件：用铁量（锭当量，1 锭 = 10 mol 铁）、一模出几件。PIG 是不放砂型的砂沟，出生铁锭。 */
    public enum Casting {
        PIG(1, 1), GRATE(1, 1), POT(2, 1), PIPE(1, 2), GEAR_BLANK(2, 1), ROLL(4, 1), CYLINDER(4, 1), FRAME(6, 1), ANVIL(8, 1),
        JAW_PLATE(2, 1), CANNON(10, 1), CANNON_BALL(1, 4), RAIL_CHAIR(1, 4);

        private final int ingots;
        private final int count;

        Casting(int ingots, int count) {
            this.ingots = ingots;
            this.count = count;
        }

        public int ingots() {
            return ingots;
        }

        public int count() {
            return count;
        }

        public double ironMol() {
            return ingots * BlastFurnaceRules.INGOT_FE_MOL;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public static Casting byKey(String key) {
            for (Casting casting : values()) {
                if (casting.key().equals(key)) return casting;
            }
            return null;
        }
    }

    /** 某元素占金属部分的质量百分数。 */
    public static double massPercent(Mixture mixture, Element element) {
        Mixture metal = IronProperties.metalPart(mixture);
        double total = metal.totalMass();
        if (total <= 0) return 0;
        double mass = 0;
        for (var entry : metal.asMap().entrySet()) {
            Integer atoms = entry.getKey().formula().atoms().get(element);
            if (atoms != null) mass += atoms * entry.getValue() * element.atomicMass();
        }
        return 100 * mass / total;
    }

    public static double siliconPercent(Mixture mixture) {
        return massPercent(mixture, Element.SI);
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

    /** 重量百分数，给锻造模块的热脆、冷脆公式用。 */
    public static double weightPercent(Mixture mixture, Element element) {
        return MaterialProperties.weightPercent(IronProperties.metalPart(mixture), element);
    }

    private CastIron() {}
}
