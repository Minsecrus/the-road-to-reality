package com.trtr.process;

import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.geo.GeoMaterials;

/**
 * 煤的档次（docs/014 焦炭、015 燃料）。纯数值。成分取 {@link GeoMaterials}：褐煤 C 5、挥发分 H₂ 2.5、水 3；
 * 烟煤 C 8、H₂ 3；无烟煤 C 11、H₂ 0.6（mol/块）。
 *
 * <pre>
 * 热值 = 0.85 ×（394 kJ × C + 242 kJ × H₂ − 44 kJ × 水）      烟煤 3.3 MJ 与 014 的计量一致
 *
 *            热值     水分   挥发分   火温    鼓风    抽风上限  冷风极限  烧多久  着火            结焦
 * 褐煤       2.1 MJ   31%    4%      1050 K  +150 K  6 格      1400 K    50 秒   一点就着        不结焦，碎成粉
 * 烟煤       3.3 MJ   0      5%      1250 K  +200 K  10 格     1700 K    80 秒   一点就着        结焦（0.6～0.7 块焦/块）
 * 洗煤       3.1 MJ   0      5%      同烟煤                                                       结焦，焦炭硫和灰都低
 * 无烟煤     3.8 MJ   0      1%      1350 K  +300 K  12 格     1850 K    120 秒  炉膛 700 K 以上  不结焦，烧不软
 * </pre>
 *
 * 无烟煤难着火：火把点不着一炉纯无烟煤，要先用木柴、木炭或烟煤把炉膛烧到 700 K，之后才接着烧它。
 */
public final class CoalGrades {
    public enum Grade {
        LIGNITE, BITUMINOUS, WASHED, ANTHRACITE;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final double CARBON_J = 394e3;
    public static final double HYDROGEN_J = 242e3;
    public static final double WATER_J = 44e3;
    /** 块煤在炉排上烧不尽、烟气带走的热。 */
    public static final double GRATE_EFFICIENCY = 0.85;
    /** 无烟煤要炉膛这么热才接得上火。 */
    public static final double ANTHRACITE_KINDLING_K = 700;

    public static final FurnaceFuel LIGNITE = FurnaceFuel.register(new FurnaceFuel("lignite", 50, 1050, 150, 6, 1400, 5));
    public static final FurnaceFuel ANTHRACITE = FurnaceFuel.register(new FurnaceFuel("anthracite", 120, 1350, 300, 12, 1850, 11));
    /** 洗过的烟煤：烧起来和烟煤一样。 */
    public static final FurnaceFuel WASHED_COAL = FurnaceFuel.register(new FurnaceFuel("washed_coal", 80, 1250, 200, 10, 1700, 7.5));

    static {
        FurnaceFuel.registerKindling(ANTHRACITE, ANTHRACITE_KINDLING_K);
        IronworksFuels.registerJoules(LIGNITE, heatJoules(composition(Grade.LIGNITE)));
        IronworksFuels.registerJoules(ANTHRACITE, heatJoules(composition(Grade.ANTHRACITE)));
        IronworksFuels.registerJoules(WASHED_COAL, heatJoules(composition(Grade.WASHED)));
    }

    public static void bootstrap() {}

    public static Mixture composition(Grade grade) {
        return switch (grade) {
            case LIGNITE -> GeoMaterials.lignite();
            case BITUMINOUS -> GeoMaterials.bituminous();
            case WASHED -> CoalWashing.wash(GeoMaterials.bituminous(), Dressing.Gravity.JIG).clean();
            case ANTHRACITE -> GeoMaterials.anthracite();
        };
    }

    public static FurnaceFuel fuel(Grade grade) {
        return switch (grade) {
            case LIGNITE -> LIGNITE;
            case BITUMINOUS -> IronworksFuels.COAL;
            case WASHED -> WASHED_COAL;
            case ANTHRACITE -> ANTHRACITE;
        };
    }

    /** 这种燃料是哪一档煤；不是煤返回 null。 */
    public static Grade gradeOf(FurnaceFuel fuel) {
        for (Grade grade : Grade.values()) {
            if (fuel(grade) == fuel) return grade;
        }
        return null;
    }

    private static double amount(Mixture coal, String id) {
        Substance substance = TRTRSubstances.byId(id);
        return substance == null ? 0 : coal.amountOf(substance);
    }

    /** 一块煤在炉排上放出的热，J。水分要先蒸掉。 */
    public static double heatJoules(Mixture coal) {
        return GRATE_EFFICIENCY * (CARBON_J * coal.amountOf(TRTRSubstances.CARBON) + HYDROGEN_J * amount(coal, "hydrogen")
                - WATER_J * amount(coal, "water"));
    }

    /** 水分占质量的比例。 */
    public static double moisture(Mixture coal) {
        double total = coal.totalMass();
        Substance water = TRTRSubstances.byId("water");
        return total <= 0 || water == null ? 0 : coal.amountOf(water) * water.molarMass() / total;
    }

    /** 挥发分（016 里折成 H₂）占干基质量的比例。 */
    public static double volatiles(Mixture coal) {
        Substance water = TRTRSubstances.byId("water");
        Substance hydrogen = TRTRSubstances.byId("hydrogen");
        double dry = coal.totalMass() - (water == null ? 0 : coal.amountOf(water) * water.molarMass());
        return dry <= 0 || hydrogen == null ? 0 : coal.amountOf(hydrogen) * hydrogen.molarMass() / dry;
    }

    /** 硫占质量的百分数。 */
    public static double sulfurPercent(Mixture coal) {
        double total = coal.totalMass();
        return total <= 0 ? 0 : 100 * Coking.sulfurMol(coal) * com.trtr.chem.Element.S.atomicMass() / total;
    }

    /** 灰分（SiO₂）占质量的百分数。 */
    public static double ashPercent(Mixture coal) {
        double total = coal.totalMass();
        return total <= 0 ? 0 : 100 * coal.amountOf(TRTRSubstances.SILICA) * TRTRSubstances.SILICA.molarMass() / total;
    }

    /** 能不能炼焦：只有烟煤（洗没洗过都行）受热变软、结成焦块。褐煤碎成粉，无烟煤烧不软。 */
    public static boolean cakes(Grade grade) {
        return grade == Grade.BITUMINOUS || grade == Grade.WASHED;
    }

    /** 炉膛这个温度下，这种燃料接不接得上火。 */
    public static boolean kindles(FurnaceFuel fuel, double hearthK) {
        return hearthK >= FurnaceFuel.kindlingK(fuel);
    }

    private CoalGrades() {}
}
