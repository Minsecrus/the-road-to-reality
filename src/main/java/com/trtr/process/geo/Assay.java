package com.trtr.process.geo;

import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.process.Ores;

/** 敲样看断口（docs/015 找矿）：从成分认出矿物组合，并给出贫、中、富的粗估。 */
public final class Assay {
    public record Result(OreType type, String mineral, Ores.Grade grade) {}

    /** 认不出（不含任何已知矿石矿物）时返回 null。 */
    public static Result identify(Mixture sample) {
        // 每种组合看样品里它的矿石矿物相对中品位配比够不够：取最缺的那一种的比例作为吻合度。
        // 按质量比会被伴生矿物带偏（含金石英里黄铁矿比金重得多）。
        OreType best = null;
        double bestScore = 0;
        for (OreType type : OreType.values()) {
            double score = Double.MAX_VALUE;
            for (OreType.Component component : type.components()) {
                if (component.role() == OreType.Role.ORE) {
                    Substance substance = GeoSubstances.get(component.substance());
                    score = Math.min(score, sample.amountOf(substance) / component.mol());
                }
            }
            if (score > bestScore * (1 + 1e-9)) {
                best = type;
                bestScore = score;
            }
        }
        if (best == null) {
            return null;
        }
        double ratio = sample.amountOf(GeoSubstances.get(best.mineral())) / best.mediumMol(best.mineral());
        Ores.Grade grade = ratio < 0.8 ? Ores.Grade.POOR : ratio > 1.2 ? Ores.Grade.RICH : Ores.Grade.MEDIUM;
        return new Result(best, best.mineral(), best.graded() ? grade : Ores.Grade.MEDIUM);
    }

    private Assay() {}
}
