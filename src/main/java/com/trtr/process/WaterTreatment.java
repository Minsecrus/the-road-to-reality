package com.trtr.process;

import static com.trtr.chem.FluidSubstances.ANHYDRITE;
import static com.trtr.chem.FluidSubstances.CALCIUM_CHLORIDE;
import static com.trtr.chem.FluidSubstances.COPPER_SULFATE;
import static com.trtr.chem.FluidSubstances.FERROUS_SULFATE;
import static com.trtr.chem.FluidSubstances.SODIUM_BICARBONATE;
import static com.trtr.chem.FluidSubstances.SODIUM_CHLORIDE;
import static com.trtr.chem.FluidSubstances.SODIUM_SULFATE;
import static com.trtr.chem.TRTRSubstances.CALCIUM_HYDROXIDE;
import static com.trtr.chem.WaterChemistry.CALCIUM_BICARBONATE;

import java.util.Map;
import java.util.Set;

import com.trtr.chem.Element;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solubility;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;

/**
 * 治水的几样办法（docs/058 治水）：沉、滤、软化、加石灰、养一层菌。都是一秒里过去的那股水进来什么样、出去什么样，
 * 和留在设备里的是什么；去掉的东西一样不少地留下。纯数值，不依赖 Minecraft。
 */
public final class WaterTreatment {
    /** 出来的水，和截下来的泥。 */
    public record Parted(Solution water, Mixture caught) {}

    private static Parted part(Solution water, double share) {
        if (water.suspended().isEmpty()) return new Parted(water, Mixture.empty(water.temperatureK()));
        Mixture caught = water.suspended().scaled(share);
        return new Parted(water.withSuspended(water.suspended().scaled(1 - share)), caught);
    }

    // ---- 沉：水在池里慢下来。平流沉淀池不加药沉得下六成（自来水厂和污水厂初沉池常见 50%～70%）

    public static final double SETTLED = 0.6;

    public static Parted settle(Solution water) {
        return part(water, SETTLED);
    }

    // ---- 滤：快滤池的砂子截得住九成五；截下来的泥填着砂缝，越填越堵

    public static final double STRAINED = 0.95;
    /** 一方砂里填得下这么多泥，g，再多就一滴也过不去。快滤池一个周期每平方米截一两公斤，容器化学的量是它的千分之一再放宽些。 */
    public static final double BED_GRAMS = 250;

    public static Parted strain(Solution water) {
        return part(water, STRAINED);
    }

    /**
     * 砂床相当于多少米直管：干净的砂床一米厚，水头掉三四十厘米，填了 share（0～1）的缝，剩下的缝越细越费劲。
     * 缝隙占砂床四成，阻力大致同 (1 − 填掉的几成) 的三次方成反比（Kozeny–Carman）。
     */
    public static double bedMetres(double clean, double share) {
        return share >= 1 ? Double.POSITIVE_INFINITY : clean / Math.pow(1 - share, 3);
    }

    // ---- 软化：沸石拿自己的钠换水里的钙（Gans 1905）

    /** 一方沸石换得下多少钙，mol（按容器的量）。 */
    public static final double EXCHANGE_MOL = 2;
    /** 一份盐（1 mol）还原多少钙：理论上半份，实际要用两倍的盐冲。 */
    public static final double CALCIUM_PER_SALT = 0.25;

    /** 出来的水，和换掉了多少钙，mol。 */
    public record Softened(Solution water, double exchanged) {}

    /** left：沸石还换得下多少钙。快换完的时候先漏一点，不是一下子失灵。 */
    public static Softened soften(Solution water, double left) {
        Mixture solutes = water.solutes();
        double hard = solutes.amountOf(CALCIUM_BICARBONATE) + solutes.amountOf(ANHYDRITE) + solutes.amountOf(CALCIUM_CHLORIDE);
        double exchanged = Math.min(hard * Math.min(1, 5 * left / EXCHANGE_MOL), left);
        if (exchanged <= 0) return new Softened(water, 0);
        double share = exchanged / hard;
        double bicarbonate = share * solutes.amountOf(CALCIUM_BICARBONATE), sulfate = share * solutes.amountOf(ANHYDRITE), chloride = share * solutes.amountOf(CALCIUM_CHLORIDE);
        return new Softened(water.withSolutes(solutes.plus(CALCIUM_BICARBONATE, -bicarbonate).plus(SODIUM_BICARBONATE, 2 * bicarbonate)
                .plus(ANHYDRITE, -sulfate).plus(SODIUM_SULFATE, sulfate).plus(CALCIUM_CHLORIDE, -chloride).plus(SODIUM_CHLORIDE, 2 * chloride)), exchanged);
    }

    /** 还原时冲出来的废盐水：换下来的钙，和没用上的那一半盐。 */
    public static Mixture spentBrine(double calcium, double temperatureK) {
        return Mixture.empty(temperatureK).plus(CALCIUM_CHLORIDE, calcium).plus(SODIUM_CHLORIDE, calcium / CALCIUM_PER_SALT - 2 * calcium);
    }

    // ---- 加石灰：酸中和，重金属沉下，硬水软化；沉渣大半留在池里

    /** 有石灰帮着结成团，沉得下九成。 */
    public static final double FLOCCULATED = 0.9;

    /** 出来的水、用掉的石灰（mol 熟石灰）、留在池里的渣。 */
    public record Limed(Solution water, double lime, Mixture caught) {}

    private static Solution reacted(Solution water) {
        return Solutions.react(water, Mixture.empty(water.temperatureK()), FluidReactions.AQUEOUS).solution();
    }

    /** left：池里还有多少熟石灰，mol。正好加够，不多加。 */
    public static Limed lime(Solution water, double left) {
        // What alkali the water has of its own takes up acid first.
        Solution treated = reacted(water);
        Mixture solutes = treated.solutes();
        double wanted = Math.max(0, treated.acidEquivalents()) / 2 + solutes.amountOf(CALCIUM_BICARBONATE)
                + solutes.amountOf(COPPER_SULFATE) + solutes.amountOf(FERROUS_SULFATE) + solutes.amountOf(ElectricSubstances.ZINC_SULFATE);
        double dosed = Math.min(wanted, Math.max(0, left));
        if (dosed > 0) treated = reacted(treated.withSolutes(solutes.plus(CALCIUM_HYDROXIDE, dosed)));
        Parted parted = part(treated, FLOCCULATED);
        return new Limed(parted.water(), dosed, parted.caught());
    }

    // ---- 养菌：石头上长一层黏膜，水淌过去，溶着的有机物被吃掉（生物滤池，1893 年 Salford）

    /** 一方石头上长满了膜，每秒吃掉多少有机物，按它要的氧算，g。高负荷滤池每立方米一天 1.6 kg，一天是游戏里的 1200 秒。 */
    public static final double DIGESTED_PER_SECOND = 1600.0 / 1200;
    /** 淌过去一趟最多吃掉八成五。 */
    public static final double DIGESTED_SHARE = 0.85;
    /** 吃掉一克长出多少克泥（菌的尸体），g。 */
    public static final double SLUDGE_PER_GRAM = 0.3;
    /** 新铺的石头上那一点点菌。 */
    public static final double SEED = 0.02;
    /** 有吃的，膜每秒长大的比例：现实里要养三个星期，这里大半天就长满，为玩法缩短的。 */
    public static final double GROWS = Math.log(1 / SEED) / 800;
    /** 断了粮，每秒饿死的比例：五天剩一半。 */
    public static final double STARVES = Math.log(2) / (5 * 1200);
    /** 遇上毒水，每秒死掉这么多。 */
    public static final double POISONED = 0.03;

    private static final Set<String> FLESH = Set.of("C", "H", "O", "N", "NA");

    /** 菌吃得动的：溶在水里的有机物。浮着的油、带氯带硫的、重的焦油吃不动。 */
    public static boolean digestible(Substance substance) {
        Map<Element, Integer> atoms = substance.formula().atoms();
        if (!atoms.containsKey(Element.C) || !atoms.containsKey(Element.H) || !Solubility.isSoluble(substance) || oxygen(substance) <= 0) return false;
        for (Element element : atoms.keySet()) if (!FLESH.contains(element.name())) return false;
        return true;
    }

    /** 烧干净一摩尔要多少氧，g。碳成二氧化碳（钠带走的那个成小苏打），氢成水，氮成氨。 */
    private static double oxygen(Substance substance) {
        Map<Element, Integer> atoms = substance.formula().atoms();
        int c = atoms.getOrDefault(Element.C, 0), h = atoms.getOrDefault(Element.H, 0), o = atoms.getOrDefault(Element.O, 0), n = atoms.getOrDefault(Element.N, 0);
        int sodium = atoms.getOrDefault(Element.NA, 0);
        return 32 * (c + (h - 3 * n + sodium) / 4.0 - o / 2.0);
    }

    /** 这股水里的有机物要多少氧，g。 */
    public static double oxygenDemand(Solution water) {
        double grams = 0;
        for (var entry : water.solutes().asMap().entrySet()) if (digestible(entry.getKey())) grams += entry.getValue() * oxygen(entry.getKey());
        return grams;
    }

    /** 出来的水，和吃掉了多少，g 氧。 */
    public record Digested(Solution water, double eaten) {}

    /** film：膜长满了几成。水越凉吃得越慢，五度以下几乎不动。 */
    public static Digested digest(Solution water, double film) {
        double demand = oxygenDemand(water);
        double most = DIGESTED_PER_SECOND * film * warmth(water.temperatureK());
        if (demand <= 0 || most <= 0) return new Digested(water, 0);
        double share = Math.min(DIGESTED_SHARE, most / demand);
        Mixture solutes = water.solutes();
        for (var entry : water.solutes().asMap().entrySet()) {
            if (!digestible(entry.getKey())) continue;
            double gone = share * entry.getValue();
            solutes = solutes.plus(entry.getKey(), -gone);
            int sodium = entry.getKey().formula().atoms().getOrDefault(Element.NA, 0), nitrogen = entry.getKey().formula().atoms().getOrDefault(Element.N, 0);
            if (sodium > 0) solutes = solutes.plus(SODIUM_BICARBONATE, gone * sodium);
            if (nitrogen > 0) solutes = solutes.plus(com.trtr.chem.FluidSubstances.AMMONIA, gone * nitrogen);
        }
        return new Digested(water.withSolutes(solutes), share * demand);
    }

    /** 每差一度快慢差百分之三点五（滴滤池的 θ = 1.035），二十度算一。 */
    private static double warmth(double kelvin) {
        double celsius = kelvin - 273.15;
        return celsius < 5 || celsius > 45 ? 0 : Math.pow(1.035, celsius - 20);
    }

    /** 毒水：太酸、太碱、太烫，或者重金属每升过一毫摩尔。 */
    public static boolean poisonous(Solution water) {
        if (water.waterMb() <= 0) return false;
        double metals = 0;
        for (var entry : water.solutes().asMap().entrySet()) {
            for (var atom : entry.getKey().formula().atoms().entrySet()) if (PollutionRules.HEAVY_METALS.contains(atom.getKey().name())) metals += atom.getValue() * entry.getValue();
        }
        double ph = water.pH();
        return ph < 5 || ph > 10 || water.temperatureK() > 318 || metals > 1e-3 * water.waterMb() / 1000;
    }

    /** 一份堆肥那么多的污泥，g。 */
    public static final double COMPOST_GRAMS = 500;

    private WaterTreatment() {}
}
