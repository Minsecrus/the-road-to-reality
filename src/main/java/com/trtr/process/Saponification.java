package com.trtr.process;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.trtr.chem.Fats;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.Solubility;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;

/**
 * 制皂（docs/020「制皂」）：油脂加碱，慢慢变成皂和甘油；盐析把皂从废液里夺出来，甘油留在废液里。纯规则，不依赖 Minecraft。
 *
 * <p>三样都是真的，所以玩家非这么做不可：
 * <ul>
 * <li><b>要热。</b>油脂先得化开才溶得进碱液（牛脂 72 ℃、猪脂 66 ℃ 才化，植物油常温就是液体），皂化本身又是
 * 温度每高十度快一倍的反应。所以锅底下的火要一直烧着，烧开的一锅四五个钟头皂化完，温吞的要几天。</li>
 * <li><b>碱要配准。</b>一摩尔甘油三酯吃三摩尔碱。碱多了，洗完的皂里裹着游离碱，烧手；碱少了，没皂化的油留在皂里，发腻、
 * 打不起泡。只能靠看和尝：舌尖发辣是碱多，手上打滑发黏是油多。</li>
 * <li><b>盐析。</b>皂热水里化得开，可是卤水里化不开——盐把水占住了。撒一把盐，皂粒结出来浮在上面，捞走；
 * 甘油和多余的碱留在废液（下脚水）里。这是十八世纪以来一直这么做的"盐析法"，也是后来甘油工业的来历。</li>
 * </ul>
 */
public final class Saponification {
    /** 碱液不到四十度，皂化慢得不值得等（反应条件的下限）。 */
    public static final double WORKS_K = 313;
    /** 烧开的一锅要煮几个真实的钟头（真实的皂锅四到六小时）。 */
    public static final double BOIL_HOURS = 5;
    /** 温度每高这么多度，快一倍（有机反应的经验律）。 */
    public static final double DOUBLES_K = 10;
    /** 到这个份上就算煮透了（剩下的油脂不到一成）。 */
    private static final double DONE = 3;

    /** 一块皂里游离碱占到这么重，就烧手（真实的皂：好皂不到千分之一，洗衣皂千分之三，再多就辣手）。 */
    public static final double CAUSTIC = 0.005;
    /** 没皂化的油脂占到这么重，就发腻打不起泡（有意多留一点油是"超脂"，到一成半就成了一块油）。 */
    public static final double GREASY = 0.15;
    /** 皂粒从碱液里结出来时，裹走这么多的游离碱（真实的皂粒含两三成"下脚水"，洗一道去掉大半）。 */
    private static final double TRAPPED = 0.1;

    private static final double BOILING_K = 373;

    /** 一条皂化反应：油脂 + 3 碱 → 3 皂 + 甘油。 */
    private record Soaping(Substance fat, Substance alkali, Substance soap, Reaction reaction) {}

    private static final List<Soaping> MAKING = new ArrayList<>();

    /** 一摩尔甘油三酯吃三摩尔碱，出三摩尔皂和一摩尔甘油：原子一个不多一个不少。 */
    private static Reaction soaping(Substance fat, Substance alkali, Substance soap, Reaction.Builder builder) {
        Reaction reaction = builder.reactant(fat, 1).reactant(alkali, 3)
                .product(soap, 3).product(Fats.GLYCEROL, 1)
                .condition(new Reaction.Condition(WORKS_K, Double.MAX_VALUE, null)).build();
        MAKING.add(new Soaping(fat, alkali, soap, reaction));
        return reaction;
    }

    public static final Reaction TALLOW_SODA = soaping(Fats.TRISTEARIN, FluidSubstances.SODIUM_HYDROXIDE,
            Fats.SODIUM_STEARATE, Reaction.of("saponify_tallow_soda"));
    public static final Reaction LARD_SODA = soaping(Fats.TRIPALMITIN, FluidSubstances.SODIUM_HYDROXIDE,
            Fats.SODIUM_PALMITATE, Reaction.of("saponify_lard_soda"));
    public static final Reaction OIL_SODA = soaping(Fats.TRIOLEIN, FluidSubstances.SODIUM_HYDROXIDE,
            Fats.SODIUM_OLEATE, Reaction.of("saponify_oil_soda"));
    public static final Reaction TALLOW_POTASH = soaping(Fats.TRISTEARIN, FluidSubstances.POTASSIUM_HYDROXIDE,
            Fats.POTASSIUM_STEARATE, Reaction.of("saponify_tallow_potash"));
    public static final Reaction LARD_POTASH = soaping(Fats.TRIPALMITIN, FluidSubstances.POTASSIUM_HYDROXIDE,
            Fats.POTASSIUM_PALMITATE, Reaction.of("saponify_lard_potash"));
    public static final Reaction OIL_POTASH = soaping(Fats.TRIOLEIN, FluidSubstances.POTASSIUM_HYDROXIDE,
            Fats.POTASSIUM_OLEATE, Reaction.of("saponify_oil_potash"));

    public static List<Reaction> all() {
        return MAKING.stream().map(Soaping::reaction).toList();
    }

    /** 这个温度下一秒皂化掉几成（一阶）：烧开的锅五个钟头煮透，每低十度慢一倍。 */
    public static double perSecond(double kelvin) {
        if (kelvin < WORKS_K) return 0;
        double atBoil = DONE / (BOIL_HOURS * MedicineRules.SECONDS_PER_HOUR);
        return atBoil * Math.pow(2, (kelvin - BOILING_K) / DOUBLES_K);
    }

    /**
     * 锅里走一步：化开的油脂和溶着的碱按 {@link #perSecond} 反应，再看盐析出来多少皂粒。
     * 油脂没化开（还在锅底）就不在 liquor 里，所以"先把油熬化"是物理本身要求的，不是另写的条件。
     */
    public static Solutions.Separation step(Solution liquor, Mixture sediment, double seconds) {
        if (liquor.waterMb() <= 0) return new Solutions.Separation(liquor, sediment);
        Mixture solutes = liquor.solutes();
        double share = Math.min(1, perSecond(liquor.temperatureK()) * seconds);
        if (share > 0) {
            for (Soaping making : MAKING) {
                Reaction.Result full = making.reaction().solve(solutes);
                if (full.occurred()) solutes = full.partial(solutes, share).output();
            }
        }
        return grain(liquor.withSolutes(solutes), sediment);
    }

    /**
     * 盐析：溶着的盐占去了水，皂在剩下的水里挤不下，结成皂粒。皂粒带走按比例的那一份没皂化的油脂
     * （所以碱少了皂就腻），和一小份裹在里面的碱液（所以碱多了皂就辣手）。
     */
    public static Solutions.Separation grain(Solution liquor, Mixture sediment) {
        double free = freeWaterMb(liquor);
        Mixture solutes = liquor.solutes(), out = sediment;
        double soapTotal = 0, grained = 0;
        for (Map.Entry<Substance, Double> entry : Fats.soapIn(solutes).asMap().entrySet()) {
            soapTotal += entry.getValue();
            double room = Solubility.maxMoles(entry.getKey(), free, liquor.temperatureK());
            double extra = entry.getValue() - room;
            if (extra <= 1e-9) continue;
            grained += extra;
            solutes = solutes.plus(entry.getKey(), -extra);
            out = out.plus(entry.getKey(), extra);
        }
        if (grained <= 0) return new Solutions.Separation(liquor.withSolutes(solutes), out);
        double part = soapTotal <= 0 ? 0 : grained / soapTotal;
        for (Map.Entry<Substance, Double> entry : Fats.in(solutes).asMap().entrySet()) {
            double taken = entry.getValue() * part;
            solutes = solutes.plus(entry.getKey(), -taken);
            out = out.plus(entry.getKey(), taken);
        }
        for (Substance alkali : ALKALIS) {
            double taken = solutes.amountOf(alkali) * part * TRAPPED;
            if (taken <= 1e-12) continue;
            solutes = solutes.plus(alkali, -taken);
            out = out.plus(alkali, taken);
        }
        return new Solutions.Separation(liquor.withSolutes(solutes), out);
    }

    private static final List<Substance> ALKALIS = List.of(FluidSubstances.SODIUM_HYDROXIDE, FluidSubstances.POTASSIUM_HYDROXIDE);

    /** 盐占走以后还剩多少水能化皂，mB：卤水越浓，剩得越少，饱和了就一点也不剩。 */
    public static double freeWaterMb(Solution liquor) {
        double full = Solubility.maxMoles(FluidSubstances.SODIUM_CHLORIDE, liquor.waterMb(), liquor.temperatureK());
        double salt = liquor.solutes().amountOf(FluidSubstances.SODIUM_CHLORIDE);
        return full <= 0 ? liquor.waterMb() : liquor.waterMb() * Math.max(0, 1 - salt / full);
    }

    // ---- 洗出来的一块皂好不好

    /** 这块皂里游离碱占多少重量。 */
    public static double freeAlkali(Mixture soap) {
        double mass = soap.totalMass();
        if (mass <= 0) return 0;
        double alkali = 0;
        for (Substance one : ALKALIS) alkali += soap.amountOf(one) * one.molarMass();
        return alkali / mass;
    }

    /** 这块皂里没皂化的油脂占多少重量。 */
    public static double grease(Mixture soap) {
        double mass = soap.totalMass();
        return mass <= 0 ? 0 : Fats.in(soap).totalMass() / mass;
    }

    /** 烧手。 */
    public static boolean caustic(Mixture soap) {
        return freeAlkali(soap) > CAUSTIC;
    }

    /** 发腻，打不起泡。 */
    public static boolean greasy(Mixture soap) {
        return grease(soap) > GREASY;
    }

    // ---- 洗东西要多少皂

    /** 一升软水洗干净一身要多少皂，g（真实的洗衣用量，每升一克上下）。 */
    public static final double WASHING_G_PER_L = 1;
    /** 硬水里先得把钙全夺下来才起泡：一摩尔钙吃两摩尔皂（硬脂酸钙，不溶，就是盆底那层垢）。 */
    public static final double SOAP_PER_CALCIUM = 2;
    /** 算硬水吃掉多少皂时，皂按硬脂酸钠的分子量，g/mol。 */
    private static final double SOAP_G_PER_MOL = 306.5;

    /**
     * 洗 litres 升这样硬的水要多少克皂（{@code WaterQuality.hardness} 给出 mol/L）。一般河水 1 mmol/L，
     * 石灰岩地方的井水两三倍，洗一盆水要多花半块皂——这是软水井、接雨水、后来用纯碱软化的来历。
     */
    public static double soapGrams(double litres, double hardnessMolPerL) {
        return litres * (WASHING_G_PER_L + SOAP_PER_CALCIUM * Math.max(0, hardnessMolPerL) * SOAP_G_PER_MOL);
    }

    private Saponification() {}
}
