package com.trtr.process;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.geo.GeoSubstances;
import com.trtr.process.geo.OreType;

/**
 * 矿块、碎矿、精矿露出多少矿物（docs/022 物体如何表现状态）：只分贫、中、富三档，精确的成分要化验。
 * <p>
 * 断面上一种矿物占的面积等于它占的体积（Delesse 1847，岩相薄片数点法的依据），所以按矿物的体积分数归档。
 * 界线取同一种矿贫、中、富三档标准矿块（{@link OreType}）的中点，人眼比的是“在孔雀石里算不算富”。
 * 精矿和淘洗过的标准矿块比，焙烧过的和焙烧过的比，所以一块富矿敲碎、淘洗、烧黑以后还是富的。
 */
public final class OreLooks {
    /** 露出几成矿物、脉石和矿物各是什么颜色（0xRRGGBB）。 */
    public record Look(Ores.Grade grade, int gangue, int mineral) {}

    /** 没有成分可查的（创造栏的样品、别的模组给的）：平常的样子。 */
    private static final Look UNKNOWN = new Look(Ores.Grade.MEDIUM, 0xa89c88, 0x6f6a62);

    /** 不算矿物的：脉石，和它在窑里烧成的东西。 */
    private static final Set<Substance> GANGUE = Set.of(TRTRSubstances.SILICA, TRTRSubstances.CALCIUM_CARBONATE,
            TRTRSubstances.CALCIUM_OXIDE, TRTRSubstances.CALCIUM_SILICATE);
    /** 焙烧样品的窑温：木柴窑到得了，碳酸盐分解、硫化物脱硫都够。 */
    private static final double ROASTED_K = 1100;
    /** 没有密度数据的成分按一般岩石算。 */
    private static final double ROCK_DENSITY = 2.7;

    /** 一种矿物的标准：中品位一块有多少 mol，贫与中、中与富的体积分数界线（淘洗前、后）。 */
    private record Standard(Substance mineral, double mediumMol, double[] raw, double[] washed) {}

    /** 第一次用到时算一遍：每种矿三档，生的和烧过的。 */
    private static final class Standards {
        private static final List<Standard> ALL = new ArrayList<>();

        static {
            for (OreType type : OreType.values()) add(GeoSubstances.get(type.mineral()), type, false);
            for (OreType type : OreType.values()) {
                Substance main = heaviest(KilnRules.fire(type.composition(Ores.Grade.MEDIUM), ROASTED_K));
                if (main != null) add(main, type, true);
            }
        }

        /** 几种矿出同一种矿物时以先登记的为准（氧化铜取孔雀石的）。 */
        private static void add(Substance mineral, OreType type, boolean roasted) {
            if (ALL.stream().anyMatch(known -> known.mineral().equals(mineral))) return;
            Mixture[] grades = new Mixture[3];
            for (Ores.Grade grade : Ores.Grade.values()) {
                Mixture ore = type.sample(grade);
                grades[grade.ordinal()] = roasted ? KilnRules.fire(ore, ROASTED_K) : ore;
            }
            ALL.add(new Standard(mineral, grades[1].amountOf(mineral), borders(mineral, grades, false), borders(mineral, grades, true)));
        }

        private static double[] borders(Substance mineral, Mixture[] grades, boolean washed) {
            double[] share = new double[3];
            for (int i = 0; i < 3; i++) share[i] = share(washed ? OreDressing.wash(grades[i]) : grades[i], mineral);
            return new double[] {(share[0] + share[1]) / 2, (share[1] + share[2]) / 2};
        }
    }

    /** washed：这份料是精矿，和淘洗过的标准矿块比。 */
    public static Look of(Mixture ore, boolean washed) {
        if (ore.isEmpty()) return UNKNOWN;
        Standard best = null;
        double most = 0;
        for (Standard standard : Standards.ALL) { // 样品里相对自己那种矿最足的矿物：含金石英认金，不认重得多的黄铁矿
            double ratio = ore.amountOf(standard.mineral()) / standard.mediumMol();
            if (ratio > most) {
                best = standard;
                most = ratio;
            }
        }
        if (best == null) {
            int plain = ProductForm.tintOfLoose(ore);
            return new Look(Ores.Grade.POOR, plain, plain);
        }
        Substance mineral = best.mineral();
        double[] borders = washed ? best.washed() : best.raw();
        double share = share(ore, mineral);
        Ores.Grade grade = share < borders[0] ? Ores.Grade.POOR : share > borders[1] ? Ores.Grade.RICH : Ores.Grade.MEDIUM;
        Mixture rest = ore.filter(substance -> !substance.equals(mineral));
        return new Look(grade, rest.isEmpty() ? ProductForm.bright(mineral.colorTint()) : ProductForm.tintOfLoose(rest),
                ProductForm.bright(mineral.colorTint()));
    }

    /** 矿物的体积分数。 */
    static double share(Mixture ore, Substance mineral) {
        double all = 0, its = 0;
        for (Map.Entry<Substance, Double> part : ore.asMap().entrySet()) {
            double density = part.getKey().density();
            double volume = part.getKey().molarMass() * part.getValue() / (Double.isNaN(density) ? ROCK_DENSITY : density);
            all += volume;
            if (part.getKey().equals(mineral)) its = volume;
        }
        return all <= 0 ? 0 : its / all;
    }

    private static Substance heaviest(Mixture ore) {
        return ProductForm.mainByMass(ore.filter(substance -> !GANGUE.contains(substance)));
    }

    private OreLooks() {}
}
