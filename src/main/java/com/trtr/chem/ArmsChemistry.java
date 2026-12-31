package com.trtr.chem;

import java.util.List;
import java.util.Map;

/** 硬质合金的化学（docs/047）：钨粉渗碳成碳化钨；几种合金钢的标准成分。 */
public final class ArmsChemistry {
    /** 2870 ℃ 熔化，密度 15.63。 */
    public static final Substance TUNGSTEN_CARBIDE = TRTRSubstances.defineIfAbsent("tungsten_carbide", "WC", 3143, 6273, 0x6c717c, 15.63);
    /** 钨粉和炭黑在氢里渗碳。光靠固体扩散要 1400～1600 ℃；氢把碳变成一点甲烷送过去，1100 ℃ 出头就渗得透。鼓风的炉火才够。 */
    public static final double CARBURISATION_K = 1400;
    public static final Reaction TUNGSTEN_CARBURISATION = Reaction.of("tungsten_carburisation").condition(new Reaction.Condition(CARBURISATION_K, Double.MAX_VALUE, null))
            .reactant(SynthesisSubstances.TUNGSTEN, 1).reactant(TRTRSubstances.CARBON, 1).product(TUNGSTEN_CARBIDE, 1).build();

    public static List<Reaction> all() {
        return List.of(TUNGSTEN_CARBURISATION);
    }

    /** 各牌号的一份标准成分，重量百分数（基体是铁）：弹簧钢 51CrV4 加高碳，高速钢 18-4-1，高锰钢 Hadfield。 */
    public static Mixture steel(String grade, double ironMol) {
        return switch (grade) {
            case "spring" -> byWeight(ironMol, 0.8, Element.CR, 1.1, Element.V, 0.2);
            case "high_speed" -> byWeight(ironMol, 0.7, Element.W, 18.2, Element.CR, 4, Element.V, 1);
            case "manganese" -> byWeight(ironMol, 1.2, Element.MN, 13.5);
            case "alloy" -> byWeight(ironMol, 0.8, Element.CR, 1.1);
            case "wrought" -> byWeight(ironMol, 0.05);
            default -> byWeight(ironMol, 0.8);
        };
    }

    private static final Map<Element, Substance> METALS = Map.of(Element.CR, SynthesisSubstances.CHROMIUM, Element.V, IronworksChemistry.VANADIUM,
            Element.W, SynthesisSubstances.TUNGSTEN, Element.MN, IronworksChemistry.MANGANESE);

    /** 碳按占铁碳的百分数，合金元素按占整块金属的百分数。 */
    private static Mixture byWeight(double ironMol, double carbon, Object... alloys) {
        double share = 1;
        for (int i = 1; i < alloys.length; i += 2) share -= ((Number) alloys[i]).doubleValue() / 100;
        double iron = ironMol * Element.FE.atomicMass(), whole = iron / (1 - carbon / 100) / share;
        Mixture steel = IronProperties.withCarbonPercent(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.IRON, ironMol), carbon);
        for (int i = 0; i < alloys.length; i += 2) {
            Element element = (Element) alloys[i];
            steel = steel.plus(METALS.get(element), whole * ((Number) alloys[i + 1]).doubleValue() / 100 / element.atomicMass());
        }
        return steel;
    }

    private ArmsChemistry() {}
}
