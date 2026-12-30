package com.trtr.process;

import com.trtr.chem.Heat;

/**
 * 热工件的温度规则（docs/013 锻打·工件温度）：离火冷却、在火里升温、按含碳量划分的温区、锻炉火温。
 */
public final class ForgeHeat {
    /** 离火后每秒向环境冷却 3%。 */
    public static final double COOLING_PER_SECOND = 0.03;
    /**
     * 在火里每秒向火温靠近 5.1%。取这个数是为了在不鼓风的木炭火（1300 K）里，
     * 淬过的冷件每秒正好走过一档回火色：第 4 秒淡黄、5 棕黄、6 紫、7 蓝、8 灰。
     */
    public static final double HEATING_PER_SECOND = 0.051;
    /** 奥氏体化温度：淬火要先烧到这里（樱红）。 */
    public static final double AUSTENITE_K = 1050;
    /** 失磁：铁烧到奥氏体化温度就不吸磁石了（docs/013："可用磁铁试：失磁即到温"）。 */
    public static final double CURIE_K = AUSTENITE_K;
    /** 红硬性：高速钢（W ≥ 18%）在这个温度以下重新受热不回火、不变软。 */
    public static final double RED_HARD_K = 850;

    public static boolean magnetic(double temperatureK) {
        return temperatureK < CURIE_K;
    }

    /** 再结晶：烧到这里冷加工硬化清零。 */
    public static final double ANNEAL_K = 900;
    /** 低于此温度可以空手拿。 */
    public static final double SAFE_TO_TOUCH_K = 330;
    /** 熟铁过烧时每秒烧损 5%。 */
    public static final double BURN_LOSS_PER_SECOND = 0.05;
    /** 两次压风箱相隔不超过这么多秒算"猛吹"。 */
    public static final int HARD_PUMP_SECONDS = 2;
    /** 猛吹在鼓风增量之上再加的温度：这时才烧得坏熟铁。 */
    public static final double HARD_BLAST_BONUS_K = 200;

    private static final double WROUGHT_CARBON = 0.1;
    private static final double HIGH_CARBON = 0.8;

    public enum Zone {
        /** 过冷：锤一次硬化 +1，过限开裂。 */
        COLD,
        /** 锻造温度：可以成形。 */
        FORGE,
        /** 焊合温度：挤渣、锻合、折叠。 */
        WELD,
        /** 过烧。 */
        BURNING;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * 一种材料的温区边界。ruinedByBurning：过烧即报废（钢）；否则按每秒 5% 烧损（熟铁）。
     */
    public record Windows(double forgeFromK, double weldFromK, double weldToK, double burnFromK, boolean ruinedByBurning) {
        public Zone zone(double temperatureK) {
            if (temperatureK > burnFromK) return Zone.BURNING;
            if (temperatureK >= weldFromK) return Zone.WELD;
            if (temperatureK >= forgeFromK) return Zone.FORGE;
            return Zone.COLD;
        }
    }

    public static final Windows WROUGHT_IRON = new Windows(1100, 1500, 1650, 1700, false);
    public static final Windows HIGH_CARBON_STEEL = new Windows(1050, 1400, 1500, 1500, true);

    /** 按含碳量（质量%）在熟铁（≤ 0.1%）与高碳钢（≥ 0.8%）两列之间线性插值。 */
    public static Windows windows(double carbonPercent) {
        double f = Math.max(0, Math.min(1, (carbonPercent - WROUGHT_CARBON) / (HIGH_CARBON - WROUGHT_CARBON)));
        return new Windows(lerp(WROUGHT_IRON.forgeFromK, HIGH_CARBON_STEEL.forgeFromK, f),
                lerp(WROUGHT_IRON.weldFromK, HIGH_CARBON_STEEL.weldFromK, f),
                lerp(WROUGHT_IRON.weldToK, HIGH_CARBON_STEEL.weldToK, f),
                lerp(WROUGHT_IRON.burnFromK, HIGH_CARBON_STEEL.burnFromK, f), f >= 0.5);
    }

    private static double lerp(double a, double b, double f) {
        return a + (b - a) * f;
    }

    public static Zone zone(double carbonPercent, double temperatureK) {
        return windows(carbonPercent).zone(temperatureK);
    }

    /** 惰性求值（docs/023）：起始温度与经过的游戏刻 → 当前温度。 */
    public static double cooled(double startK, long elapsedTicks) {
        if (elapsedTicks <= 0 || startK <= Heat.AMBIENT_K) {
            return Math.max(startK, Heat.AMBIENT_K);
        }
        return Heat.AMBIENT_K + (startK - Heat.AMBIENT_K) * Math.pow(1 - COOLING_PER_SECOND, elapsedTicks / 20.0);
    }

    /** 工件在火里一秒后的温度：火更热则升温，火更冷则向火温冷却。 */
    public static double inFire(double pieceK, double fireK) {
        double rate = fireK > pieceK ? HEATING_PER_SECOND : COOLING_PER_SECOND;
        return pieceK + (fireK - pieceK) * rate;
    }

    /** 锻炉火温：燃料火温；有鼓风加鼓风增量；猛吹（风箱连压）再加 200 K。 */
    public static double hearthTarget(Heat.Fuel burning, boolean blast, boolean hardBlast) {
        if (burning == null) {
            return Heat.AMBIENT_K;
        }
        return Heat.furnaceTarget(burning, blast) + (blast && hardBlast ? HARD_BLAST_BONUS_K : 0);
    }

    /** 这一下压风箱算不算猛吹：距上一次不超过 2 秒。 */
    public static boolean hardPump(int secondsSinceLastPump) {
        return secondsSinceLastPump <= HARD_PUMP_SECONDS;
    }

    private ForgeHeat() {}
}
