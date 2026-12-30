package com.trtr.process;

import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;

/**
 * 冷铁料进转炉（docs/014 炼钢）。转炉没有外来的热：冷生铁要么靠一起装进去的焦炭先化开（化铁期，像冲天炉），
 * 要么泡在铁水里，由吹炼放出的热慢慢化掉。纯数值。
 *
 * <pre>
 * 把 1 mol 冷生铁变成 1550 K 的铁水      64 kJ（升温 1250 K + 熔化热）
 * 铁水的热容                             46 J/(mol·K)   → 熔池里每化进 1% 的冷料，炉温降约 14 K
 * 焦炭在转炉里烧给铁的热                 每 mol C 394 kJ × 40% = 158 kJ → 每块焦炭化 2.5 锭生铁
 * 冷料化进铁水的速度                     每秒化掉相当于熔池 2% 的铁
 * 凝固点                                 1780 − 85 × C%，不低于 1420 K
 * </pre>
 *
 * 标准生铁（Si 1.5%、C 4%）吹到终点是 1900 K，钢水 1772 K 凝固：富余 128 K，够化 9% 的冷料。
 * 冷料加多了，炉温掉到凝固点以下，整炉凝死（"冷炉"）。
 */
public final class ColdCharge {
    /** 冷生铁升到装入温度并化开的热，kJ/mol 铁。 */
    public static final double MELT_KJ_PER_FE = 64;
    /** 铁水的热容，kJ/(mol·K)。 */
    public static final double BATH_KJ_PER_FE_K = 0.046;
    /** 焦炭烧成 CO2 的热和给到铁料上的份额。 */
    public static final double CARBON_KJ = 394;
    public static final double CUPOLA_EFFICIENCY = 0.4;
    /** 每秒化进熔池的冷料：熔池铁量的这个比例。 */
    public static final double DISSOLVE_SHARE_PER_SECOND = 0.02;
    public static final double FREEZING_PURE_K = 1780;
    public static final double FREEZING_PER_CARBON_PERCENT = 85;
    public static final double FREEZING_FLOOR_K = 1420;
    /** 凿掉一炉凝钢伤掉的炉衬寿命（占全寿命的比例）。 */
    public static final double SKULL_LINING_DAMAGE = 0.10;

    /** 化铁期的一秒：烧掉的焦炭、化开的铁、多出来没用上的热（kJ）。 */
    public record Melt(double carbonBurnt, double ironMelted, double spareKj) {}

    /** 泡在铁水里的一秒：化进去的铁和新的炉温亏欠。 */
    public record Dissolve(double ironMelted, double chillK) {}

    /** 每 mol 焦炭的碳能化多少 mol 铁。 */
    public static double ironPerCarbon() {
        return CARBON_KJ * CUPOLA_EFFICIENCY / MELT_KJ_PER_FE;
    }

    /** 熔池的凝固点，K：碳越低越高。 */
    public static double freezingK(Mixture bath) {
        return Math.max(FREEZING_FLOOR_K, FREEZING_PURE_K - FREEZING_PER_CARBON_PERCENT * IronProperties.carbonPercent(bath));
    }

    /** 出钢时炉温要比凝固点高出这么多才倒得干净。 */
    public static final double POUR_SUPERHEAT_K = 60;
    /** 富余每差 1 K，多凝在炉里的份额；最多三成。 */
    public static final double SKULL_PER_K = 0.005;
    public static final double MOST_SKULL = 0.30;

    /** 吹得不够热（铁水含硅低）时，出钢倒不出来、凝在炉壁上的份额。标准生铁富余 128 K，一点不凝。 */
    public static double skullShare(Mixture bath, double temperatureK) {
        return Math.clamp((POUR_SUPERHEAT_K - (temperatureK - freezingK(bath))) * SKULL_PER_K, 0, MOST_SKULL);
    }

    /** 每化进 share（占化完之后熔池的比例）的冷料，炉温降多少 K。 */
    public static double chillPerShare(double share) {
        return share * MELT_KJ_PER_FE / BATH_KJ_PER_FE_K;
    }

    /** 富余 superheatK 的炉温最多能化掉占熔池多大比例的冷料。 */
    public static double affordableShare(double superheatK) {
        return Math.max(0, superheatK) * BATH_KJ_PER_FE_K / MELT_KJ_PER_FE;
    }

    /**
     * 化铁期：这一秒的风全烧焦炭（C + O2 → CO2），热先化冷料。
     *
     * @param solidIron 还没化的铁，mol
     * @param cokeCarbon 炉里的焦炭碳，mol
     * @param oxygen 这一秒吹进的 O2，mol
     */
    public static Melt meltWithCoke(double solidIron, double cokeCarbon, double oxygen) {
        double burnt = Math.max(0, Math.min(cokeCarbon, oxygen));
        double heat = burnt * CARBON_KJ * CUPOLA_EFFICIENCY;
        double melted = Math.min(Math.max(0, solidIron), heat / MELT_KJ_PER_FE);
        return new Melt(burnt, melted, heat - melted * MELT_KJ_PER_FE);
    }

    /**
     * 冷料泡在铁水里的一秒：不管炉温够不够，都化进熔池铁量的 2%，热从熔池里出。
     *
     * @param chillK 这之前熔池已经亏欠的温度
     */
    public static Dissolve dissolve(double solidIron, double liquidIron, double chillK) {
        if (solidIron <= 1e-9 || liquidIron <= 1e-9) {
            return new Dissolve(0, chillK);
        }
        double melted = Math.min(solidIron, liquidIron * DISSOLVE_SHARE_PER_SECOND);
        return new Dissolve(melted, mixedChill(chillK, liquidIron, melted, MELT_KJ_PER_FE / BATH_KJ_PER_FE_K));
    }

    /** 往亏欠 chillK 的 liquidIron 里兑进 addedIron（它自己亏欠 addedChillK）之后的亏欠。 */
    public static double mixedChill(double chillK, double liquidIron, double addedIron, double addedChillK) {
        double total = liquidIron + addedIron;
        return total <= 1e-9 ? 0 : (chillK * liquidIron + addedChillK * addedIron) / total;
    }

    /** 用多出来的热（kJ）把熔池的亏欠补回一些。 */
    public static double reheated(double chillK, double liquidIron, double spareKj) {
        if (liquidIron <= 1e-9) return chillK;
        return Math.max(0, chillK - spareKj / (liquidIron * BATH_KJ_PER_FE_K));
    }

    /** 熔池是不是凝了。 */
    public static boolean frozen(Mixture bath, double temperatureK) {
        return bath.amountOf(TRTRSubstances.IRON) > 1e-6 && temperatureK < freezingK(bath);
    }

    private ColdCharge() {}
}
