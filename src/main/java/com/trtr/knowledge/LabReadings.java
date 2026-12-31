package com.trtr.knowledge;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.trtr.TRTR;
import com.trtr.chem.Element;
import com.trtr.chem.IronProperties;
import com.trtr.chem.IronProperties.Temper;
import com.trtr.chem.IronProperties.Treatment;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.component.Compositions;
import com.trtr.dressing.Grains;
import com.trtr.forge.Workpieces;
import com.trtr.ironworks.ConverterBlockEntity;
import com.trtr.knowledge.InstrumentItem.Reading;
import com.trtr.process.Describing;
import com.trtr.process.Dressing;
import com.trtr.process.GrainSize;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 滴定管、分光镜、显微镜和分项化验的读数（docs/022 三）。各自回答化验台答不了、或答得更贵的问题：
 *
 * <pre>
 * 滴定管   一槽溶液的酸碱度到底是多少、中和它要多少碱（化验台只收固体样品）
 * 分光镜   不耗试剂认出千分之几以下的伴生元素；看转炉的火焰报碳、硅、锰还剩多少（化验台要等出钢）
 * 显微镜   钢的组织和热处理、热脆冷脆的征兆；矿石要碾到多细才解离（成分里看不出来）
 * 分项化验 只测一种元素，用一份便宜的料，精确到万分之一（化验单对不足 0.1% 的只写"<0.1"）
 * </pre>
 */
public final class LabReadings {
    private static final String PREFIX = "message.trtr.knowledge.";
    /** 吹管认得出的下限，重量百分数；再少要靠分光镜或分项化验。 */
    public static final double BLOWPIPE_FLOOR_PERCENT = 0.5;
    /** 分光镜里算作"微量"的上限，重量百分数。 */
    public static final double TRACE_PERCENT = 1;
    /** 没退火的透镜条纹多：再弱的谱线就看不清了。 */
    private static final double CRUDE_FLOOR_PERCENT = 0.1;
    /** 发射光谱里看不见的元素（氧、卤素、硫、氮、氢的线太弱或在紫外）。 */
    private static final Set<Element> UNSEEN = Set.of(Element.O, Element.H, Element.N, Element.S, Element.F, Element.CL,
            Element.BR, Element.I);

    // ---- 滴定管

    /** 滴定一槽溶液：酸或碱的当量浓度、pH、中和整槽要多少 mol。 */
    static Reading burette(Solution solution, Describing.Quality quality) {
        double net = solution.acidEquivalents();
        double litres = solution.volumeMb() / 1000.0;
        if (litres <= 0) return new Reading(PREFIX + "nothing_to_measure", List.of());
        if (Math.abs(net) / litres < 1e-4) return new Reading(PREFIX + "burette.neutral", List.of());
        return new Reading(PREFIX + (net > 0 ? "burette.acid" : "burette.alkali"),
                List.of(format("%.3f", Describing.rounded(Math.abs(net) / litres, Describing.step(0.005, 0.001, quality))), format("%.1f", solution.pH()), format("%.1f", Math.abs(net))));
    }

    // ---- 分光镜

    /** 样品的谱线：先主要的，再单列微量的。 */
    static Reading spectrum(Mixture sample, Describing.Quality quality) {
        List<String> main = new ArrayList<>();
        List<String> traces = new ArrayList<>();
        for (Map.Entry<Element, Double> entry : InstrumentItem.elements(sample)) {
            if (UNSEEN.contains(entry.getKey()) || quality == Describing.Quality.CRUDE && entry.getValue() < CRUDE_FLOOR_PERCENT) continue;
            (entry.getValue() < TRACE_PERCENT ? traces : main).add(InstrumentItem.elementKey(entry.getKey()));
        }
        if (main.isEmpty() && traces.isEmpty()) return new Reading(PREFIX + "spectrum.none", List.of());
        if (traces.isEmpty()) return new Reading(PREFIX + "spectrum", List.of(String.join("|", main)));
        if (main.isEmpty()) return new Reading(PREFIX + "spectrum.only_traces", List.of(String.join("|", traces)));
        return new Reading(PREFIX + "spectrum.traces", List.of(String.join("|", main), String.join("|", traces)));
    }

    /** 转炉火焰的谱线：碳、硅、锰还剩多少（质量或重量百分数，两位小数）。没有炉料时返回 null。 */
    static Reading converterFlame(ConverterBlockEntity converter) {
        if (!converter.hasCharge() || converter.frozen()) return null;
        Mixture bath = converter.bath();
        return new Reading(PREFIX + "spectrum.converter", List.of(format("%.2f", IronProperties.carbonPercent(bath)),
                format("%.2f", IronProperties.metalWeightPercent(bath, Element.SI)),
                format("%.2f", IronProperties.metalWeightPercent(bath, Element.MN))));
    }

    // ---- 显微镜

    /** 金属看金相，矿石看解离粒度；都不是返回 microscope.nothing。 */
    static Reading microscope(ItemStack stack, Mixture sample, Describing.Quality quality) {
        if (Workpieces.isPiece(stack) || Workpieces.isIronTool(stack) || mostlyIronMetal(sample)) return metallography(stack, sample, quality);
        Substance mineral = Dressing.dominantMineral(sample);
        if (mineral == null || Dressing.isGangue(mineral)) return new Reading(PREFIX + "microscope.nothing", List.of());
        GrainSize needed = Dressing.liberationOf(sample);
        boolean free = Dressing.liberated(sample, Grains.of(stack));
        return new Reading(PREFIX + (free ? "microscope.free" : "microscope.locked"),
                List.of("#substance.trtr." + mineral.id(), "#compat.trtr.grain." + needed.key()));
    }

    private static boolean mostlyIronMetal(Mixture sample) {
        Mixture metal = IronProperties.metalPart(sample);
        return IronProperties.ironMol(sample) > 0 && metal.totalMoles() > 0.5 * sample.totalMoles()
                && IronProperties.metalWeightPercent(sample, Element.FE) > 50;
    }

    private static Reading metallography(ItemStack stack, Mixture sample, Describing.Quality quality) {
        double sulfur = IronProperties.metalWeightPercent(sample, Element.S);
        double phosphorus = IronProperties.metalWeightPercent(sample, Element.P);
        double hot = IronProperties.hotShortness(sulfur, IronProperties.metalWeightPercent(sample, Element.MN));
        String verdict = hot > 0.005 ? "hot_short" : IronProperties.coldShortFactor(phosphorus) < 1 ? "cold_short"
                : IronProperties.slagPercent(sample) > 1 ? "slag" : "clean";
        return new Reading(PREFIX + "microscope.metal", List.of(
                "#metallography.trtr." + structure(Workpieces.treatment(stack), Workpieces.carbon(stack).blister(),
                        Workpieces.carbon(stack).surface()),
                format("%.2f", Describing.rounded(Workpieces.carbon(stack).surface(), Describing.step(0.02, 0.01, quality))), "#metallography.trtr." + verdict));
    }

    /** 金相组织，返回语言键后缀。 */
    static String structure(Treatment treatment, boolean blister, double carbon) {
        if (carbon >= 2) return "cast_iron";
        if (treatment.hardened() && carbon >= IronProperties.STEEL_CARBON - 1e-9) {
            return treatment.temper() == Temper.NONE ? "martensite" : "tempered";
        }
        if (blister) return "blister";
        if (carbon < 0.05) return "ferrite";
        if (carbon < 0.7) return "ferrite_pearlite";
        return carbon <= 0.9 ? "pearlite" : "cementite";
    }

    // ---- 分项化验

    /** 一项化验：试剂物品标签 trtr:assay/&lt;id&gt;，测哪些元素。 */
    public enum Test {
        /** 灰吹：和铅一起熔，铅渗进灰皿，剩下金银珠称重。 */
        PRECIOUS(Element.AG, Element.AU),
        /** 燃烧，二氧化碳通进熟石灰称重。 */
        CARBON(Element.C),
        /** 烧样品，二氧化硫让浸湿的石蕊褪色。 */
        SULFUR(Element.S),
        /** 溶样后用铁把铜换出来称重。 */
        COPPER(Element.CU),
        /** 硝酸溶样后加钼酸铵，磷成黄色的磷钼酸铵沉下来称重。 */
        PHOSPHORUS(Element.P);

        private final List<Element> elements;
        private final TagKey<Item> tag;

        Test(Element... elements) {
            this.elements = List.of(elements);
            this.tag = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "assay/" + name().toLowerCase(Locale.ROOT)));
        }

        public static Test of(ItemStack reagent) {
            for (Test item : values()) {
                if (!reagent.isEmpty() && reagent.is(item.tag)) return item;
            }
            return null;
        }
    }

    /** 分项化验的读数：各元素的质量百分数，三位小数。 */
    static Reading itemised(Test item, ItemStack sample) {
        Mixture mixture = Compositions.of(sample);
        double total = mixture.asMap().entrySet().stream().mapToDouble(e -> e.getKey().molarMass() * e.getValue()).sum();
        List<String> args = new ArrayList<>();
        args.add("#" + sample.getDescriptionId());
        for (Element element : item.elements) {
            double mass = 0;
            for (Map.Entry<Substance, Double> entry : mixture.asMap().entrySet()) {
                mass += entry.getKey().formula().atoms().getOrDefault(element, 0) * entry.getValue() * element.atomicMass();
            }
            args.add(format("%.3f", total <= 0 ? 0 : 100 * mass / total));
        }
        return new Reading(PREFIX + "itemised." + item.name().toLowerCase(Locale.ROOT), args);
    }

    // ---- 不带仪器时的粗读数

    /** 溶液浓度的写法：带滴定管两位小数，带比重计一位小数，都没有只说个约数。 */
    public static String concentration(double molPerLitre, Set<com.trtr.process.Instrument> reach) {
        if (reach.contains(com.trtr.process.Instrument.BURETTE)) return format("%.2f", molPerLitre);
        if (reach.contains(com.trtr.process.Instrument.HYDROMETER)) return format("%.1f", molPerLitre);
        if (molPerLitre < 0.05) return "<0.1";
        double step = molPerLitre >= 1 ? 1 : molPerLitre >= 0.3 ? 0.5 : 0.1;
        return "~" + format(step >= 1 ? "%.0f" : "%.1f", Math.max(step, Describing.rounded(molPerLitre, step)));
    }

    private static String format(String pattern, double value) {
        return String.format(Locale.ROOT, pattern, value);
    }

    private LabReadings() {}
}
