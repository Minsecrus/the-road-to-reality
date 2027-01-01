package com.trtr.process;

import java.util.Set;

import com.trtr.chem.FluidReactions;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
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
            case POLYETHYLENE -> Mixture.of(t, com.trtr.chem.PolymerSubstances.POLYETHYLENE, wallMoles);
            case HDPE -> Mixture.of(t, com.trtr.chem.PolymerSubstances.HDPE, wallMoles);
            case PVC -> Mixture.of(t, com.trtr.chem.PolymerSubstances.PVC, wallMoles);
            case PTFE -> Mixture.of(t, com.trtr.chem.PolymerSubstances.PTFE, wallMoles);
            case PLATINUM -> Mixture.empty(t);
        };
    }

    /** 一分钟的腐蚀。 */
    public static Result minute(Material material, Solution solution) {
        return minute(material, solution, 1);
    }

    /** 同上；seepage 是素陶渗水比平常的快几倍，看泥料（{@link ClayBody#seepage}）。 */
    public static Result minute(Material material, Solution solution, double seepage) {
        Rating rating = MaterialCompatibility.rating(material, solution);
        Mixture none = Mixture.empty(solution.temperatureK());
        switch (rating) {
            case OK:
                return new Result(rating, solution, none, 0, 0);
            case SEEP:
                double share = Math.min(1, SEEP_FRACTION * seepage);
                return new Result(rating, solution.scaled(1 - share), none, 0, solution.volumeMb() * share);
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

    private Corrosion() {}
}
