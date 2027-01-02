package com.trtr.process;

import com.trtr.chem.AlloySteel;
import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.SynthesisReactions;
import com.trtr.chem.SynthesisSubstances;

/**
 * 铝热法与钢包（docs/014 铝热法、合金钢）。纯函数。
 * 铝热剂 = 金属氧化物 + 铝粉，用镁引燃，自热到 2700 K，得到不含碳的熔融金属和浮在上面的氧化铝渣。
 * 钢包盛钢水：加进去的铁合金熔进钢里并使钢水降温；降到液相线以下就凝住，不能再加。
 */
public final class Thermite {
    /** 钢包每秒自然降温、每加 1 mol 冷料使每 mol 钢水降的温度。 */
    private static final double LADLE_COOLING_K = 2;
    public static final double CHILL_K_PER_MOL_FRACTION = 1200;
    /** 钢包容量 mol：装得下平炉的一整炉，连合金料。 */
    public static final double LADLE_CAPACITY_MOL = 2400;

    /** 盖着渣的钢水每秒凉几度。四百 mol 以上，装得越多，摊到每份钢上的表面越小，凉得越慢（表面比体积是三分之一次方）。 */
    public static double ladleCooling(double mol) {
        return LADLE_COOLING_K * Math.cbrt(400 / Math.max(400, mol));
    }

    /** 装着 mol 的钢包过一秒以后几度；凉不过周围。空包就是周围的温度。 */
    public static double ladleSecond(double kelvin, double mol, double aroundK) {
        return mol <= 0 ? aroundK : Math.max(aroundK, kelvin - ladleCooling(mol));
    }

    public record Fired(Mixture metal, Mixture slag) {}

    /** 这份料点得着吗：里面有铝，也有能被铝还原的氧化物。 */
    public static boolean ignitable(Mixture charge) {
        return SynthesisReactions.THERMITE.tick(charge.atTemperature(SynthesisReactions.THERMITE_K)).isPresent();
    }

    /** 点燃：求解到底。金属相（不含氧的物质，含没用完的铝）与渣（氧化物、脉石）分开。 */
    public static Fired fire(Mixture charge) {
        Mixture settled = SynthesisReactions.THERMITE.settle(charge.atTemperature(SynthesisReactions.THERMITE_K));
        return new Fired(IronProperties.metalPart(settled), settled.filter(IronProperties::isSlag));
    }

    /** 引燃物：成分里有镁。 */
    public static boolean ignites(Mixture igniter) {
        return igniter.contains(SynthesisSubstances.MAGNESIUM);
    }

    /** 钢水还是不是液态。 */
    public static boolean molten(Mixture melt, double temperatureK) {
        return !melt.isEmpty() && temperatureK >= AlloySteel.liquidusK(melt);
    }

    /** 往 melt 里加 added（常温）之后的温度。 */
    public static double chilled(Mixture melt, double temperatureK, Mixture added) {
        double total = melt.totalMoles() + added.totalMoles();
        return total <= 0 ? temperatureK
                : Math.max(Heat.AMBIENT_K, temperatureK - CHILL_K_PER_MOL_FRACTION * added.totalMoles() / total);
    }

    /** 两股钢水汇合的温度（按 mol 加权）。 */
    public static double merged(Mixture melt, double temperatureK, Mixture poured, double pouredK) {
        double total = melt.totalMoles() + poured.totalMoles();
        return total <= 0 ? pouredK : (temperatureK * melt.totalMoles() + pouredK * poured.totalMoles()) / total;
    }

    private Thermite() {}
}
