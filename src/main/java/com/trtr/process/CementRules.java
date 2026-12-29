package com.trtr.process;

import java.util.List;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRReactions;
import com.trtr.chem.TRTRSubstances;

/**
 * 水泥与混凝土（docs/014 M4b 水泥、docs/017 耐火与结构）。纯规则：生料配比、回转窑的火温、熟料的游离石灰、
 * 混凝土的硬化时刻与承重。
 */
public final class CementRules {
    /** 硅酸三钙：水泥熟料的主要矿物。 */
    public static final Substance ALITE =
            TRTRSubstances.defineIfAbsent("alite", "Ca3SiO5", 2340, Double.NaN, 0x8f918c, 3.15);

    /** 3CaO + SiO2 → Ca3SiO5（docs/016 clinker）。 */
    public static final Reaction CLINKER = Reaction.of("clinker")
            .reactant(TRTRSubstances.CALCIUM_OXIDE, 3).reactant(TRTRSubstances.SILICA, 1)
            .product(ALITE, 1)
            .condition(new Reaction.Condition(1700, Double.MAX_VALUE, null)).build();

    private static final ReactionRegistry KILN = new ReactionRegistry()
            .register(TRTRReactions.KAOLINITE_FIRING).register(TRTRReactions.MULLITE_FORMATION)
            .register(TRTRReactions.LIME_CALCINATION).register(CLINKER);

    // ---- 生料
    /** 一团黏土的高岭石（与陶窑的坯体同一约定）。 */
    public static final double CLAY_KAOLINITE_MOL = 3;
    /** 2 石灰石 + 1 黏土 + 1 沙配出这么多份生料。 */
    public static final int RAW_MIX_COUNT = 4;

    // ---- 回转窑
    public static final double KILN_WATTS = 600;
    /** 满转时物料逆着火焰走，废气预热生料：火温多出这么多。随转速按比例减少。 */
    public static final double COUNTERFLOW_K = 450;
    public static final double KILN_MAX_K = 1750;
    /** 满转、到温时每份生料的秒数。 */
    public static final double KILN_SECONDS = 5;
    /** 游离石灰（占原有 CaO）不超过 5% 才算烧成熟料；多了水泥会自己胀裂。 */
    public static final double FREE_LIME_LIMIT = 0.05;

    // ---- 混凝土
    /** 10 分钟硬化。 */
    public static final long HARDEN_TICKS = 12000;
    /** 模板围起来的一次浇筑，水平方向最多这么多格。 */
    public static final int POUR_LIMIT = 64;
    /** 钢筋混凝土梁跨（docs/017）。 */
    public static final int BEAM_SPAN = 12;
    /** 钢筋混凝土悬挑。 */
    public static final int CANTILEVER = 3;
    /** 这个方向上走不到支点。 */
    public static final int NO_BEARING = -1;

    /** 一份生料的成分：2 石灰石 + 1 黏土 + 1 沙，磨匀后分成 4 份。 */
    public static Mixture rawMix() {
        return LimeRules.limestone().scaled(2)
                .plus(TRTRSubstances.KAOLINITE, CLAY_KAOLINITE_MOL)
                .plus(TRTRSubstances.SILICA, GlassRules.BATCH_SILICA_MOL)
                .scaled(1.0 / RAW_MIX_COUNT);
    }

    /** 窑温下的稳态成分，气体已排走。 */
    public static Mixture burn(Mixture meal, double temperatureK) {
        return KILN.settle(meal.atTemperature(temperatureK)).withoutGases().atTemperature(Heat.AMBIENT_K);
    }

    /** 烧完还剩下的 CaO 占生料全部钙的比例。 */
    public static double freeLime(Mixture burnt) {
        double free = burnt.amountOf(TRTRSubstances.CALCIUM_OXIDE);
        double total = free + 3 * burnt.amountOf(ALITE) + burnt.amountOf(TRTRSubstances.CALCIUM_CARBONATE);
        return total <= 0 ? 0 : free / total;
    }

    /** 这份生料在该窑温下能不能烧成熟料：生成了硅酸三钙，且没剩多少游离石灰。 */
    public static boolean makesClinker(Mixture meal, double temperatureK) {
        Mixture burnt = burn(meal, temperatureK);
        return burnt.contains(ALITE) && !burnt.contains(TRTRSubstances.CALCIUM_CARBONATE)
                && freeLime(burnt) <= FREE_LIME_LIMIT + 1e-9;
    }

    /** 回转窑这一秒的参数。ratio 是转速比例：窑筒转得慢，逆流预热就少。 */
    public static FurnaceParams kilnParams(double ratio) {
        double turning = Math.max(0, Math.min(1, ratio));
        return FurnaceParams.builder().draughtPerCell(COUNTERFLOW_K * turning).stack(1, 1)
                .maxTarget(KILN_MAX_K).fuelCapacity(1).build();
    }

    // ---- 混凝土

    /** 只存浇筑时刻，用到时再算（docs/023 惰性求值）。 */
    public static boolean hardened(long pouredAt, long now) {
        return now - pouredAt >= HARDEN_TICKS;
    }

    public static long ticksLeft(long pouredAt, long now) {
        return Math.max(0, HARDEN_TICKS - (now - pouredAt));
    }

    /**
     * 没有直接落在支点上的一格混凝土承不承得住。back、forward 是沿一条水平轴向两边各走几格到支点，
     * {@link #NO_BEARING} 表示那一边走不到。素混凝土不受拉，悬空就断；钢筋混凝土两端有支点时梁跨 12 格，
     * 只有一端时悬挑 3 格。
     */
    public static boolean bears(boolean reinforced, int back, int forward) {
        if (!reinforced) {
            return false;
        }
        if (back != NO_BEARING && forward != NO_BEARING && back + forward - 1 <= BEAM_SPAN) {
            return true;
        }
        return (back != NO_BEARING && back <= CANTILEVER) || (forward != NO_BEARING && forward <= CANTILEVER);
    }

    public static List<Reaction> all() {
        return List.of(CLINKER);
    }

    private CementRules() {}
}
