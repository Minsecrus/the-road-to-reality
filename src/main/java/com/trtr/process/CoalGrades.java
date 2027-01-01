package com.trtr.process;

import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.geo.GeoMaterials;

/**
 * 煤的档次（docs/014 焦炭、015 燃料）。纯数值。成分取 {@link GeoMaterials}：褐煤 C 5、挥发分 H₂ 2.5、水 3；
 * 烟煤 C 8、H₂ 3；无烟煤 C 11、H₂ 0.6（mol/块）。
 *
 * 热值、火焰温度、一块烧多久都由成分和空气系数算（{@link FurnaceFuel}）：
 * 褐煤三成是水，火苗又长，要多送六成多空气，火最软；无烟煤几乎全是炭，最热也最耐烧。
 * 烟煤和洗煤受热变软、结成焦块，能炼焦；褐煤碎成粉，无烟煤烧不软。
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

    /** 无烟煤要炉膛这么热才接得上火。 */
    public static final double ANTHRACITE_KINDLING_K = 700;

    public static final FurnaceFuel LIGNITE = FurnaceFuel.register(new FurnaceFuel("lignite", composition(Grade.LIGNITE), 1.66));
    public static final FurnaceFuel ANTHRACITE = FurnaceFuel.register(new FurnaceFuel("anthracite", composition(Grade.ANTHRACITE), 1.29));
    /** 洗过的烟煤：烧起来和烟煤一样。 */
    public static final FurnaceFuel WASHED_COAL = FurnaceFuel.register(new FurnaceFuel("washed_coal", composition(Grade.WASHED), FurnaceFuel.COAL.excessAir()));

    static {
        FurnaceFuel.registerKindling(ANTHRACITE, ANTHRACITE_KINDLING_K);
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
            case BITUMINOUS -> FurnaceFuel.COAL;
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

    /** 水分占质量的比例。 */
    public static double moisture(Mixture coal) {
        double total = coal.totalMass();
        Substance water = TRTRSubstances.byId("water");
        return total <= 0 || water == null ? 0 : coal.amountOf(water) * water.molarMass() / total;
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

    private CoalGrades() {}
}
