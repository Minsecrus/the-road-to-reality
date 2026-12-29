package com.trtr.process;

import static com.trtr.chem.LeadSilverSubstances.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.LeadAlloys;
import com.trtr.chem.LeadSilverReactions;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRReactions;
import com.trtr.chem.TRTRSubstances;

/**
 * 铅、锌、汞矿的焙烧与铅的熔炼（docs/013 M3d 铅）。纯 Java：窑里的焙烧、坩埚的反应表、铅锅的一步。
 */
public final class LeadSmelting {
    /** 铅锅装得下的物料（mol）。 */
    public static final double PAN_CAPACITY_MOL = 80;
    /** 敞口的铅锅每秒进入炉料的氧。 */
    public static final double PAN_AIR_MOL = 0.5;
    private static final double EXCESS_AIR_MOL = 1.0e6;

    private static final ReactionRegistry ROAST = roastRegistry();
    private static final ReactionRegistry PAN = new ReactionRegistry()
            .register(LeadSilverReactions.SMITHSONITE_DECOMPOSITION)
            .register(LeadSilverReactions.LITHARGE_REDUCTION).register(LeadSilverReactions.ROAST_REACTION_LEAD)
            .register(Roasting.GALENA_ROASTING).register(TRTRReactions.REFINING_CARBON);
    /** 铅锅里熔成一汪、能舀出来的金属。铜在锅里化不开，留在渣里（熔析）。 */
    private static final Set<Substance> PAN_METAL = Set.of(LEAD, TRTRSubstances.TIN, SILVER, ZINC);

    private static ReactionRegistry roastRegistry() {
        ReactionRegistry registry = TRTRReactions.kilnRegistry();
        Roasting.all().forEach(registry::register);
        return registry.register(LeadSilverReactions.SMITHSONITE_DECOMPOSITION)
                .register(LeadSilverReactions.CINNABAR_ROASTING);
    }

    /** 焙烧结果：留下的固体，和随烟走掉的 SO2 与汞蒸气（mol）。 */
    public record Roast(Mixture solids, double sulfurDioxide, double mercury) {}

    /** 这份料进窑焙烧有没有本模块管的变化：炉甘石、朱砂，或整块的方铅矿、闪锌矿、黄铁矿。 */
    public static boolean roastable(Mixture charge) {
        return charge.contains(SMITHSONITE) || charge.contains(CINNABAR) || charge.contains(GALENA)
                || charge.contains(SPHALERITE) || charge.contains(PYRITE) || charge.contains(CHALCOPYRITE);
    }

    /** 充足空气里在该窑温下烧到稳态。汞一还原出来就是蒸气，全部随烟走。 */
    public static Roast roast(Mixture charge, double temperatureK) {
        Mixture settled = ROAST.settle(charge.atTemperature(temperatureK).plus(TRTRSubstances.OXYGEN, EXCESS_AIR_MOL));
        Mixture solids = settled.filter(substance -> substance != TRTRSubstances.OXYGEN).withoutGases()
                .atTemperature(Heat.AMBIENT_K);
        return new Roast(solids, settled.amountOf(TRTRSubstances.SULFUR_DIOXIDE),
                temperatureK >= MERCURY.boilK() ? settled.amountOf(MERCURY) : 0);
    }

    /**
     * 在已有的坩埚反应表里按热力学次序插入铅的反应：夺炭 CuO → Cu2O → PbO → …；
     * 自还原紧随其后；敞口时硫化铅与别的硫化物一起焙烧，铅先于铜氧化成密陀僧；锌遇铜即溶成黄铜。
     */
    public static ReactionRegistry crucibleRegistry(ReactionRegistry base) {
        List<Reaction> order = new ArrayList<>(base.all());
        insert(order, TRTRReactions.CUPROUS_REDUCTION, true,
                LeadSilverReactions.LITHARGE_REDUCTION, LeadSilverReactions.ROAST_REACTION_LEAD);
        insert(order, TRTRReactions.CHALCOCITE_ROASTING, true, Roasting.GALENA_ROASTING);
        insert(order, TRTRReactions.REFINING_COPPER, false, LeadSilverReactions.CUPELLATION);
        insert(order, TRTRReactions.MALACHITE_DECOMPOSITION, true,
                LeadSilverReactions.SMITHSONITE_DECOMPOSITION, LeadSilverReactions.BRASS_ALLOYING);
        ReactionRegistry registry = new ReactionRegistry();
        order.forEach(registry::register);
        return registry;
    }

    private static void insert(List<Reaction> order, Reaction anchor, boolean after, Reaction... added) {
        int index = order.indexOf(anchor);
        List<Reaction> fresh = new ArrayList<>();
        for (Reaction reaction : added) {
            if (!order.contains(reaction)) fresh.add(reaction);
        }
        order.addAll(index < 0 ? order.size() : index + (after ? 1 : 0), fresh);
    }

    /** 铅锅的一步：留在锅里的料，和这一秒放出的气体。 */
    public record PanStep(Mixture contents, Mixture gases) {}

    /** 一步（1 秒）：敞口进一点空气，硫化铅慢慢烧成密陀僧，有炭就还原成铅。 */
    public static PanStep panStep(Mixture contents, double temperatureK) {
        if (contents.isEmpty()) {
            return new PanStep(contents, Mixture.empty(temperatureK));
        }
        Mixture settled = PAN.settle(contents.atTemperature(temperatureK).plus(TRTRSubstances.OXYGEN, PAN_AIR_MOL))
                .filter(substance -> substance != TRTRSubstances.OXYGEN);
        Mixture kept = settled.withoutGases();
        return new PanStep(kept, settled.filter(substance -> !kept.contains(substance)));
    }

    public static Mixture panMetal(Mixture contents) {
        return contents.filter(PAN_METAL::contains);
    }

    public static Mixture panResidue(Mixture contents) {
        return contents.filter(substance -> !PAN_METAL.contains(substance));
    }

    public static boolean panMolten(Mixture contents, double temperatureK) {
        Mixture metal = panMetal(contents);
        return metal.totalMoles() > 1e-9 && temperatureK >= LeadAlloys.liquidus(metal);
    }

    /** 这份料里铅的摩尔数（金属与化合物都算），用来核对物料守恒。 */
    public static double leadAtoms(Mixture mixture) {
        return atoms(mixture, Element.PB);
    }

    public static double atoms(Mixture mixture, Element element) {
        double total = 0;
        for (var entry : mixture.asMap().entrySet()) {
            total += entry.getKey().formula().atoms().getOrDefault(element, 0) * entry.getValue();
        }
        return total;
    }

    /** 银占铅银之和的摩尔百分数：粗铅的"含银"。 */
    public static double silverPerHundredLead(Mixture metal) {
        double lead = metal.amountOf(LEAD);
        return lead <= 0 ? 0 : 100 * metal.amountOf(SILVER) / lead;
    }

    static double percent(Mixture metal, Element element) {
        return MaterialProperties.atomPercent(metal, element);
    }

    private LeadSmelting() {}
}
