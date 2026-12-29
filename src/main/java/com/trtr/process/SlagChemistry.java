package com.trtr.process;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.trtr.chem.Mixture;
import com.trtr.multiblock.Cell;

/**
 * 炉料的酸碱性（docs/013 炉体耐温、docs/017）：碱性氧化物记正，酸性氧化物记负，按物质 id 查表。
 * 已经化合的硅酸盐（CaSiO3 等）是中性的，不在表里。
 */
public final class SlagChemistry {
    private static final Map<String, Double> BASICITY = new ConcurrentHashMap<>(Map.of(
            "calcium_oxide", 1.0, "magnesium_oxide", 1.0, "wustite", 0.5, "manganous_oxide", 0.5,
            "silica", -1.0, "phosphorus_pentoxide", -3.0));

    /** 扩展点：登记一种物质每 mol 的碱度（正碱负酸）。 */
    public static void register(String substanceId, double basicityPerMol) {
        BASICITY.put(substanceId, basicityPerMol);
    }

    /** 净碱量 mol：正为碱性炉料，负为酸性。 */
    public static double netBasicMol(Mixture contents) {
        double net = 0;
        for (var entry : contents.asMap().entrySet()) {
            net += BASICITY.getOrDefault(entry.getKey().id(), 0.0) * entry.getValue();
        }
        return net;
    }

    /** 与该炉衬相克的炉料量 mol：酸性衬遇净碱、碱性衬遇净酸；中性衬不受侵蚀。 */
    public static double attackMol(Mixture contents, Cell.Lining lining) {
        double net = netBasicMol(contents);
        return switch (lining) {
            case ACIDIC -> Math.max(0, net);
            case BASIC -> Math.max(0, -net);
            case NEUTRAL -> 0;
        };
    }

    private SlagChemistry() {}
}
