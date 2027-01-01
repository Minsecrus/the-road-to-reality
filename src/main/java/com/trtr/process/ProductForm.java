package com.trtr.process;

import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.function.ToDoubleFunction;

import com.trtr.chem.AlloySteel;
import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solubility;
import com.trtr.chem.Substance;

/**
 * 只靠成分区分的产物（金属块、晶体）长什么样：由成分决定形态，由主要物质的 colorTint 决定颜色。
 * 纯规则，不依赖 Minecraft；客户端按 {@link #index()} 选贴图、按 {@link #tint} 染色，物品名按 {@link #id()} 选词。
 *
 * <pre>
 * 金属（熔出、电解出的整块）        罐：碱金属（泡在油里）
 *                                  瓶：室温下是液体（汞、汞齐）
 *                                  块：铁合金（铁和另一种铁合金元素都占 10% 以上），以及硅
 *                                  锭：半锭（5 mol）以上；不到的是小珠
 * 散料（沉淀、焙烧、还原、结晶）     金属成粉，碱金属和汞同上
 *                                  碳、石墨成块；白磷泡在水里，装罐
 *                                  溶于水的盐、卤化物成晶体；其余（氧化物、氢氧化物、硅酸盐……）成粉
 * </pre>
 */
public enum ProductForm {
    BUTTON, INGOT, LUMP, POWDER, CRYSTALS, JAR, FLASK;

    /** 少于半锭的金属是一颗小珠，不是锭。 */
    public static final double INGOT_FROM_MOL = 5;
    /** 铁合金：铁和合金元素都至少占这么多（质量 %）。 */
    public static final double FERROALLOY_PERCENT = 10;
    /** 每 100 g 水溶不到这么多克的不算能结晶的盐（石膏、熟石灰）。 */
    private static final double SALT_SOLUBILITY = 2;
    /** 贴图会把颜色再压暗，太黑的物质提到这个亮度，免得只剩一团黑。 */
    private static final int DARKEST = 0x58;
    private static final int STEEL = 0xb8c6d8;
    private static final int NEUTRAL = 0xffffff;
    private static final int FRESH_PLATINUM = 0xe8e8ee;
    private static final int POISONED = 0x6a5a48;

    private static final Set<Element> NONMETALS = EnumSet.of(Element.H, Element.B, Element.C, Element.N, Element.O, Element.F, Element.SI,
            Element.P, Element.S, Element.CL, Element.AS, Element.BR, Element.I);
    private static final Set<Element> HALOGENS = EnumSet.of(Element.F, Element.CL, Element.BR, Element.I);
    private static final Set<Element> ALKALI = EnumSet.of(Element.LI, Element.NA, Element.K);
    private static final Set<Element> FERROALLOYING = EnumSet.of(Element.CR, Element.MN, Element.W, Element.MO, Element.V, Element.SI, Element.NI,
            Element.TI);

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    /** 物品模型属性 trtr:form 的取值；生成脚本里的顺序与此一致。 */
    public int index() {
        return ordinal();
    }

    /** 熔出来或电解出来的一整块金属。空成分（创造栏里的样品）是小珠。 */
    public static ProductForm ofMetal(Mixture metal) {
        Substance main = mainByMass(metal);
        if (main == null) return BUTTON;
        ProductForm kept = kept(main);
        if (kept != null) return kept;
        if (main.formula().atoms().containsKey(Element.SI) || isFerroalloy(metal)) return LUMP;
        return metal.totalMoles() >= INGOT_FROM_MOL ? INGOT : BUTTON;
    }

    /** 一批散料：容器里刮出来的、窑里烧出来的、滤饼、烟道灰。 */
    public static ProductForm ofLoose(Mixture solids) {
        Substance main = mainByMoles(solids);
        if (main == null) return CRYSTALS;
        ProductForm kept = kept(main);
        if (kept != null) return kept;
        Map<Element, Integer> atoms = main.formula().atoms();
        if (atoms.keySet().equals(Set.of(Element.C))) return LUMP;
        if (isMetal(main)) return POWDER;
        boolean halide = !atoms.containsKey(Element.O) && atoms.keySet().stream().anyMatch(HALOGENS::contains);
        return halide || isSalt(main) ? CRYSTALS : POWDER;
    }

    /** 不能露天放的：碱金属和白磷装罐，室温下是液体的金属装瓶；其余返回 null。 */
    private static ProductForm kept(Substance main) {
        Set<Element> elements = main.formula().atoms().keySet();
        if (elements.size() == 1 && (ALKALI.containsAll(elements) || elements.contains(Element.P))) return JAR;
        return isMetal(main) && main.phaseAt(Heat.AMBIENT_K) == Substance.Phase.LIQUID ? FLASK : null;
    }

    private static boolean isSalt(Substance substance) {
        return Solubility.isSoluble(substance) && Solubility.gramsPer100g(substance, Heat.AMBIENT_K) >= SALT_SOLUBILITY;
    }

    /** 单质金属和金属间化合物。 */
    static boolean isMetal(Substance substance) {
        return substance.formula().atoms().keySet().stream().noneMatch(NONMETALS::contains);
    }

    static boolean isFerroalloy(Mixture metal) {
        double mass = metal.totalMass();
        if (mass <= 0) return false;
        double alloying = 0;
        for (Element element : FERROALLOYING) alloying += elementMass(metal, element);
        return 100 * elementMass(metal, Element.FE) / mass >= FERROALLOY_PERCENT && 100 * alloying / mass >= FERROALLOY_PERCENT;
    }

    /** 铁合金叫什么：按最多的那种合金元素，cr、mn、si……；不是铁合金返回 null。 */
    public static String ferroalloy(Mixture metal) {
        if (!isFerroalloy(metal)) return null;
        Element most = null;
        for (Element element : FERROALLOYING) {
            if (most == null || elementMass(metal, element) > elementMass(metal, most)) most = element;
        }
        return most == null ? null : most.name().toLowerCase(java.util.Locale.ROOT);
    }

    private static double elementMass(Mixture mixture, Element element) {
        return mixture.asMap().entrySet().stream()
                .mapToDouble(entry -> entry.getKey().formula().atoms().getOrDefault(element, 0) * element.atomicMass() * entry.getValue()).sum();
    }

    // —— 主要物质：与物品名的取法一致，金属按质量，散料按 mol ——

    private static Substance main(Mixture mixture, ToDoubleFunction<Map.Entry<Substance, Double>> amount) {
        Substance best = null;
        double most = 0;
        for (Map.Entry<Substance, Double> entry : mixture.asMap().entrySet()) {
            double value = amount.applyAsDouble(entry);
            if (value > most) {
                most = value;
                best = entry.getKey();
            }
        }
        return best;
    }

    public static Substance mainByMass(Mixture mixture) {
        return main(mixture, ProductForm::mass);
    }

    public static Substance mainByMoles(Mixture mixture) {
        return main(mixture, Map.Entry::getValue);
    }

    private static double mass(Map.Entry<Substance, Double> entry) {
        return entry.getKey().molarMass() * entry.getValue();
    }

    // —— 颜色 ——

    /** 金属的颜色 0xRRGGBB：主要金属的颜色，合金再向第二多的成分偏一点（最多四成）。 */
    public static int tintOfMetal(Mixture metal) {
        return tint(metal, mainByMass(metal), ProductForm::mass);
    }

    /** 散料的颜色，规则相同，按 mol。 */
    public static int tintOfLoose(Mixture solids) {
        return tint(solids, mainByMoles(solids), Map.Entry::getValue);
    }

    private static int tint(Mixture mixture, Substance main, ToDoubleFunction<Map.Entry<Substance, Double>> amount) {
        if (main == null) return NEUTRAL;
        Substance second = main(mixture.filter(substance -> !substance.equals(main)), amount);
        if (second == null) return visible(main.colorTint());
        double total = mixture.asMap().entrySet().stream().mapToDouble(amount).sum();
        double share = mixture.asMap().entrySet().stream().filter(entry -> entry.getKey().equals(second)).mapToDouble(amount).sum() / total;
        return visible(blend(main.colorTint(), second.colorTint(), share < 0.03 ? 0 : Math.min(0.4, 2 * share)));
    }

    /** 合金钢锭：钢的底色，向最多的那种合金元素偏，18% 的钨钢发暗、铬钢发亮。 */
    public static int tintOfSteel(Mixture steel) {
        double chromium = AlloySteel.chromium(steel);
        double nickel = AlloySteel.nickel(steel);
        double tungsten = AlloySteel.tungsten(steel);
        double manganese = AlloySteel.manganese(steel);
        double most = Math.max(Math.max(chromium, nickel), Math.max(tungsten, manganese));
        if (IronProperties.metalPart(steel).isEmpty() || most < 1) return STEEL;
        int toward = most == tungsten ? 0x4c5268 : most == chromium ? 0xe6f6ff : most == nickel ? 0xe0cf9c : 0xb88f88;
        return blend(STEEL, toward, Math.min(0.8, most / 15));
    }

    /** 铂网、触媒：活性 1 是铂的亮白，中毒到 0 变成灰褐。 */
    public static int tintOfCatalyst(double activity) {
        return blend(POISONED, FRESH_PLATINUM, Math.max(0, Math.min(1, activity)));
    }

    static int blend(int from, int to, double weight) {
        int out = 0;
        for (int shift = 16; shift >= 0; shift -= 8) {
            int a = from >> shift & 255;
            int b = to >> shift & 255;
            out |= (int) Math.round(a + (b - a) * weight) << shift;
        }
        return out;
    }

    private static int visible(int color) {
        int brightest = Math.max(color >> 16 & 255, Math.max(color >> 8 & 255, color & 255));
        return brightest >= DARKEST ? color : brightest == 0 ? DARKEST * 0x010101 : scaled(color, (double) DARKEST / brightest);
    }

    /** 小颗粒、小斑块：贴图的中间调按这个提亮，染出来正好是物质本来的颜色，不被灰度压暗。 */
    static int bright(int color) {
        return scaled(visible(color), 1.25);
    }

    private static int scaled(int color, double factor) {
        int out = 0;
        for (int shift = 16; shift >= 0; shift -= 8) out |= Math.min(255, (int) Math.round((color >> shift & 255) * factor)) << shift;
        return out;
    }
}
