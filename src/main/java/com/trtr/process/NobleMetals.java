package com.trtr.process;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;

/**
 * 铜里的贵金属痕量（docs/016 电化学、docs/015）。硫化铜矿每块带百分之几 mol 的银、千分之几 mol 的金和铂；
 * 它们比铜惰性，焙烧不走、熔炼时进金属相、吹炼烧不掉，电解精炼时落进阳极泥。
 */
public final class NobleMetals {
    /** 成分表能记住的最小量，mol。 */
    public static final double STEP_MOL = 0.001;

    public static boolean isNoble(Substance substance) {
        return substance == ElectricSubstances.SILVER || substance == ElectricSubstances.GOLD
                || substance == ElectricSubstances.PLATINUM;
    }

    /** 这份金属里银、金、铂合计多少 mol。 */
    public static double trace(Mixture metal) {
        return metal.amountOf(ElectricSubstances.SILVER) + metal.amountOf(ElectricSubstances.GOLD)
                + metal.amountOf(ElectricSubstances.PLATINUM);
    }

    /** 浇出来的这一锭要不要带着成分（带得动至少一个最小量的贵金属才带，否则是普通铜锭）。 */
    public static boolean worthKeeping(Mixture ingot) {
        return trace(ingot) >= STEP_MOL - 1e-9;
    }

    private NobleMetals() {}
}
