package com.trtr.process;

import java.util.EnumMap;
import java.util.Map;

import com.trtr.chem.Heat;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;

/**
 * 玻璃熔在别的东西面上，或者封着一根金属丝：釉和坯、搪瓷和铁、芯柱和引线，同一条规律（docs/012 釉）。纯数值。
 *
 * <pre>
 * 玻璃过了定住的温度就是硬的，往后冷下来，它和底子各缩各的。
 * 玻璃缩得多  它被底子拽着，受拉：玻璃不经拉，面上裂出一张网（开片），水从缝里走
 * 玻璃缩得少  它被底子压着：玻璃经压，反而结实；压得太狠就从边上整片弹掉（剥釉、爆瓷）
 * </pre>
 *
 * 所以釉要比坯略缩得少一点。单位：膨胀 1e-6/K，应力 MPa，正的是受拉。
 */
public final class Fusing {
    /** 软玻璃、釉冷到这里就不再流动，K。 */
    private static final double SET_K = 770;
    /** 玻璃的弹性模量 MPa、泊松比。 */
    private static final double MODULUS = 70e3, POISSON = 0.22;
    /** 薄薄一层釉面上总有针眼，三十 MPa 就裂；封在丝外面、火抛光过的玻璃受得住六十多（玻璃工程手册的许用应力）。 */
    public static final double GLAZE_TENSION = 30, SEAL_STRESS = 64;
    /** 压到一百五十 MPa，釉层从边角上弹起来。 */
    public static final double SHIVERS = 150;

    public enum Fit {
        SOUND, CRAZED, FLAKED;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 冷透以后玻璃里的应力，MPa。 */
    public static double stress(double glass, double base) {
        return MODULUS * (glass - base) * 1e-6 * (SET_K - Heat.AMBIENT_K) / (1 - POISSON);
    }

    /** 一层釉、一层搪瓷挂在底子上，冷透了是什么样。 */
    public static Fit coat(double glass, double base) {
        double stress = stress(glass, base);
        return stress > GLAZE_TENSION ? Fit.CRAZED : stress < -SHIVERS ? Fit.FLAKED : Fit.SOUND;
    }

    /** 封接：丝穿在玻璃里，哪边缩得多都是玻璃吃亏。 */
    public static boolean seals(double glass, double metal) {
        return Math.abs(stress(glass, metal)) <= SEAL_STRESS;
    }

    // ---- 各种玻璃和坯

    private static final Map<GlassRules.GlassType, Double> STANDARD = new EnumMap<>(GlassRules.GlassType.class);

    /** 照标准配合料熔成的这种玻璃。 */
    public static double glass(GlassRules.GlassType type) {
        return STANDARD.computeIfAbsent(type, kind -> MaterialProperties.glassExpansion(switch (kind) {
            case BOROSILICATE -> GlassRules.borosilicateBatch();
            case LEAD -> GlassRules.potashBatch(true).plus(com.trtr.chem.TRTRSubstances.CALCIUM_CARBONATE, -GlassRules.BATCH_ALKALI_MOL)
                    .plus(com.trtr.chem.LeadSilverSubstances.LITHARGE, GlassRules.BATCH_LITHARGE_MOL);
            case SODA_LIME -> GlassRules.sodaBatch(true);
            default -> GlassRules.potashBatch(true);
        }));
    }

    /** 黏土烧成的那一片细基质（玻璃相和莫来石）；石英过 846 K 胀一大截；烧到炻器的火候，燧石成了方石英，胀得更多。从常温到 SET_K 的平均。 */
    private static final double MATRIX = 4.5, QUARTZ = 18, CRISTOBALITE = 28;
    private static final double CRISTOBALITE_K = 1400;

    /** 一块坯烧到 firedK 以后的膨胀。掺沙的胀得多，掺碎陶的和不掺一样：碎陶就是这种坯。 */
    public static double body(ClayBody body, double firedK) {
        double own = body.clay().quartz * QUARTZ + (1 - body.clay().quartz) * MATRIX, share = body.temper() / 100.0;
        return switch (body.kind()) {
            case GROG -> own;
            case SAND -> share * QUARTZ + (1 - share) * own;
            case FLINT -> share * (firedK >= CRISTOBALITE_K ? CRISTOBALITE : QUARTZ) + (1 - share) * own;
        };
    }

    /** 这种釉挂在这种坯上。 */
    public static Fit glaze(LimeRules.Glaze glaze, ClayBody body) {
        return coat(glaze.expansion(), body(body, glaze.maturingK()));
    }

    /** 开片的釉漏掉的是素坯的几成：水只从缝里走。剥了釉的就是素坯。 */
    public static double leaks(Fit fit) {
        return fit == Fit.SOUND ? 0 : fit == Fit.CRAZED ? 0.3 : 1;
    }

    private Fusing() {}
}
