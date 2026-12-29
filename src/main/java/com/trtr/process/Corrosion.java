package com.trtr.process;

import java.util.Set;

import com.trtr.chem.FluidReactions;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.MaterialCompatibility.Content;
import com.trtr.process.MaterialCompatibility.Material;
import com.trtr.process.MaterialCompatibility.Rating;

/**
 * 腐蚀（docs/017「耐蚀」）：每分钟结算一次。
 * △ 损耗 1 点，✗ 损耗 20 点；每点对应 0.05 mol 壁材进入内容物并在里面反应
 * （铁遇稀硫酸成 FeSO4 放氢），成为下游的杂质。素陶的"渗"不伤容器，每分钟漏掉 1% 的液体。
 * 容器完好度从 100 降到 0 即蚀穿。
 */
public final class Corrosion {
    public static final int FULL_INTEGRITY = 100;
    public static final int SLOW_LOSS = 1;
    public static final int FAIL_LOSS = 20;
    public static final double WALL_MOL_PER_POINT = 0.05;
    public static final double SEEP_FRACTION = 0.01;

    public record Result(Rating rating, Solution solution, Mixture gas, int integrityLoss, double seepedMb) {}

    /** 壁材溶下来的东西。铁在水和盐水里是生锈，记作 Fe2O3（每 2 Fe 一份）。 */
    public static Mixture wallProduct(Material material, Set<Content> contents, double wallMoles) {
        double t = com.trtr.chem.Heat.AMBIENT_K;
        boolean rust = !contents.isEmpty() && contents.stream().allMatch(c -> c == Content.WATER || c == Content.BRINE);
        return switch (material) {
            case WOOD -> Mixture.of(t, TRTRSubstances.CELLULOSE, wallMoles);
            case EARTHENWARE -> Mixture.of(t, TRTRSubstances.METAKAOLIN, wallMoles);
            case GLAZED, GLASS, BOROSILICATE -> Mixture.of(t, TRTRSubstances.SILICA, wallMoles);
            case COPPER -> contents.contains(Content.BRINE) || contents.contains(Content.HYDROCHLORIC)
                    ? Mixture.of(t, FluidSubstances.CUPRIC_CHLORIDE, wallMoles) : Mixture.of(t, TRTRSubstances.COPPER, wallMoles);
            case LEAD -> contents.contains(Content.CONCENTRATED_SULFURIC)
                    ? Mixture.of(t, FluidSubstances.LEAD_SULFATE, wallMoles) : Mixture.of(t, FluidSubstances.LEAD, wallMoles);
            case IRON, CAST_IRON, STAINLESS, GALVANIZED -> rust
                    ? Mixture.of(t, TRTRSubstances.HEMATITE, wallMoles / 2) : Mixture.of(t, TRTRSubstances.IRON, wallMoles);
            case GRAPHITE -> Mixture.of(t, TRTRSubstances.CARBON, wallMoles);
            case PLATINUM -> Mixture.empty(t);
        };
    }

    /** 一分钟的腐蚀。 */
    public static Result minute(Material material, Solution solution) {
        Rating rating = MaterialCompatibility.rating(material, solution);
        Mixture none = Mixture.empty(solution.temperatureK());
        switch (rating) {
            case OK:
                return new Result(rating, solution, none, 0, 0);
            case SEEP:
                double seeped = solution.volumeMb() * SEEP_FRACTION;
                return new Result(rating, solution.scaled(1 - SEEP_FRACTION), none, 0, seeped);
            default:
                int loss = rating == Rating.FAIL ? FAIL_LOSS : SLOW_LOSS;
                Mixture product = wallProduct(material, MaterialCompatibility.classify(solution), loss * WALL_MOL_PER_POINT);
                Mixture dissolved = product.filter(com.trtr.chem.Solubility::isSoluble);
                Mixture solid = product.filter(substance -> !com.trtr.chem.Solubility.isSoluble(substance));
                Solution dirty = solution.withSolutes(solution.solutes().plusAll(dissolved))
                        .withSuspended(solution.suspended().plusAll(solid));
                Solutions.Reacted reacted = Solutions.react(dirty, none, FluidReactions.AQUEOUS);
                return new Result(rating, reacted.solution(), reacted.gas(), loss, 0);
        }
    }

    /** 杂质：溶液里某物质占全部溶质与悬浮物的摩尔比。 */
    public static double impurityShare(Solution solution, Substance substance) {
        double total = solution.solutes().totalMoles() + solution.suspended().totalMoles();
        return total <= 0 ? 0 : (solution.solutes().amountOf(substance) + solution.suspended().amountOf(substance)) / total;
    }

    private Corrosion() {}
}
