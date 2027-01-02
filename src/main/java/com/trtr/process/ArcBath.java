package com.trtr.process;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 电弧炉的一炉。一秒里头先后是：旁边的余热（{@link Warm}）和电弧（{@link #wantedWatts}）送热，{@link FurnaceModel#step} 让料受热、换氧，
 * 化平了再精炼一秒（{@link #refine}）。扒渣、倒出来时什么归金属也在这里。
 * 方块实体和试算（{@link SteelTrial}）都问它。
 */
public final class ArcBath {
    /** 铁水里溶得住的碳，占金属质量的比例：炼钢时钢里的碳不会浮到渣里去。 */
    public static final double DISSOLVED_CARBON = 0.02;

    /** 调温器此刻要多少瓦：把炉子连料顶到 setK 还差的热，炉壁散的也补上，不超过额定 rated。 */
    public static double wantedWatts(FurnaceModel furnace, FurnaceParams params, double rated, double setK) {
        return Math.min(rated, furnace.wantedJoules(params, setK));
    }

    /** 插着几根电极就有几个弧。electrodeSeconds 是这几根合起来还烧得几秒，一根一根地烧短。 */
    public static int arcs(double electrodeSeconds) {
        return (int) Math.ceil(electrodeSeconds / ElectricHeat.ELECTRODE_SECONDS - 1e-9);
    }

    /** 这几个弧一共最多吃多少瓦。 */
    public static double ratedWatts(double electrodeSeconds) {
        return arcs(electrodeSeconds) * ElectricHeat.ARC_WATTS;
    }

    /** 旁边的炉子、烟囱、汽管不要的热：kelvin 度，一秒至多 joules。 */
    public record Warm(double joules, double kelvin) {
        /** 隔着一面壁，furnaceK 度的炉子收得下多少；比炉子还凉的收不下。 */
        public double taken(double furnaceK) {
            return Math.min(joules, com.trtr.heat.Fires.SIDE_W_PER_K * Math.max(0, kelvin - furnaceK));
        }
    }

    // ---- 化平了的一池钢

    /** 料化成了一池钢：往后是精炼，不再是冶炼。 */
    public static boolean steel(FurnaceModel furnace) {
        return Refining.isSteel(furnace.contents(), furnace.temperature());
    }

    /** 这会儿炉料自己还走哪些反应：一池钢的事归 {@link Refining}。 */
    public static FurnaceParams params(FurnaceModel furnace) {
        return steel(furnace) ? ElectricHeat.ARC_STEEL : ElectricHeat.ARC;
    }

    /**
     * 炉料自己那一步（{@link FurnaceModel#step}）以后，一池钢接着精炼一秒：吹进来的 blown 先烧谁，渣和钢之间换什么。
     * 返回从池子里冒出来的气；没化平，吹进来的原样冲上去。
     */
    public static Mixture refine(FurnaceModel furnace, Mixture blown) {
        return steel(furnace) ? Refining.second(furnace, blown) : blown;
    }

    /** 搅棒扒得掉这么多，剩下的粘在钢面上。 */
    private static final double RAKED = 0.95;

    /** 扒渣：返回扒出来的；没化平、没有渣是空的。 */
    public static Mixture rake(FurnaceModel furnace) {
        Mixture slag = steel(furnace) ? furnace.contents().filter(com.trtr.chem.IronProperties::isSlag).scaled(RAKED) : Mixture.empty(furnace.temperature());
        if (slag.totalMoles() < 0.01) return Mixture.empty(furnace.temperature());
        furnace.setContents(furnace.contents().minus(slag));
        return slag;
    }

    // ---- 倒出来

    public static boolean isMetal(Substance substance) {
        return substance.formula().atoms().size() == 1 && substance != TRTRSubstances.CARBON
                && substance != ElectricSubstances.GRAPHITE && substance != ElectricSubstances.PHOSPHORUS;
    }

    /** 出炉时归金属的那部分：全部金属，有铁时再带上溶在里面的碳。钢水里的磷、硫、没脱干净的氧也跟着走。 */
    public static Mixture metal(Mixture all, double kelvin) {
        double melted = Math.max(kelvin, TRTRSubstances.IRON.meltK());
        if (Refining.isSteel(all, melted)) return Refining.steel(all, melted);
        Mixture metal = all.filter(ArcBath::isMetal);
        double carbon = metal.contains(TRTRSubstances.IRON)
                ? Math.min(all.amountOf(TRTRSubstances.CARBON), DISSOLVED_CARBON * metal.totalMass() / TRTRSubstances.CARBON.molarMass()) : 0;
        return carbon > 1e-9 ? metal.plus(TRTRSubstances.CARBON, carbon) : metal;
    }

    private ArcBath() {}
}
