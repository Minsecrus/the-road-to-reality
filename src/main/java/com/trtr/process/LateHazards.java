package com.trtr.process;

/**
 * 几种危险物的后果（docs/016 危险物表）：钠遇水、氢气与空气的爆鸣、二氧化氮的迟发伤害、吸收 SO3 时的酸雾。
 * 浓度单位 mol/格，常压下一格空气 40 mol（与 {@link GasRules}、{@link MineAir} 相同）。
 */
public final class LateHazards {
    public static final double AIR_MOL_PER_CELL = MineAir.AIR_MOL_PER_CELL;
    public static final double AIR_OXYGEN = 0.21;

    // ---- 氢 + 空气：4%～75% 遇明火爆炸

    public static final double HYDROGEN_LOWER = 0.04;
    public static final double HYDROGEN_UPPER = 0.75;

    /** 密闭空间里氢的体积分数：氢的 mol 数 ÷（40 mol/格 × 格数）。 */
    public static double hydrogenFraction(double hydrogenMol, int cells) {
        return cells <= 0 ? 0 : Math.min(1, hydrogenMol / (AIR_MOL_PER_CELL * cells));
    }

    public static boolean hydrogenExplosive(double fraction) {
        return fraction >= HYDROGEN_LOWER - 1e-12 && fraction <= HYDROGEN_UPPER + 1e-12;
    }

    /** 手里的火苗（或安全灯）从这个浓度起显出淡蓝的焰晕，比爆炸下限早得多。 */
    public static final double HYDROGEN_HALO = 0.01;
    /** 举着明火进了爆炸限内的屋子，焰晕窜起到炸开之间的秒数。 */
    public static final int HELD_FLAME_SECONDS = 4;

    /** 这一炸烧掉的氢：屋里的氧够就全烧，不够（富氢）只烧到氧用完，2H2 + O2。 */
    public static double hydrogenBurnt(double hydrogenMol, int cells) {
        double fraction = hydrogenFraction(hydrogenMol, cells);
        double oxygen = AIR_OXYGEN * (1 - fraction) * AIR_MOL_PER_CELL * cells;
        return Math.max(0, Math.min(hydrogenMol, 2 * oxygen));
    }

    /** 爆炸威力（原版爆炸半径）：2～7。氢每 mol 的热只有甲烷的三成，所以同样 mol 数比瓦斯弱。 */
    public static float hydrogenBlastPower(double burntMol) {
        return (float) Math.max(2, Math.min(7, 2 + Math.sqrt(Math.max(0, burntMol)) / 3));
    }

    /** 屋里的人挨的冲击和灼伤（半颗心为 1）：下限处 6，到化学计量比（29.6%）最重 20，再浓又弱下去。 */
    public static float hydrogenBurnDamage(double fraction) {
        if (!hydrogenExplosive(fraction)) return 0;
        double peak = 0.296;
        double closeness = fraction <= peak ? (fraction - HYDROGEN_LOWER) / (peak - HYDROGEN_LOWER)
                : (HYDROGEN_UPPER - fraction) / (HYDROGEN_UPPER - peak);
        return (float) (6 + 14 * Math.max(0, Math.min(1, closeness)));
    }

    // ---- 钠遇水：2Na + 2H2O → 2NaOH + H2，放出的氢当场点着

    /** 少于这么多钠只是嘶嘶作响，不算。 */
    public static final double SODIUM_MIN_MOL = 0.01;

    /** 爆炸威力：1～6；一罐 10 mol 的钠相当于一块 TNT（4）。 */
    public static float sodiumBlastPower(double sodiumMol) {
        return sodiumMol < SODIUM_MIN_MOL ? 0 : (float) Math.max(1, Math.min(6, 1 + Math.sqrt(sodiumMol)));
    }

    /** 身上的钠在水里泡 4 秒、在雨里淋 12 秒才着，之前只是嘶嘶冒泡。 */
    public static final int PACK_WETNESS_FLARE = 12;
    /** 着了一件以后，下一件隔多久：水里 2 秒、雨里 6 秒。 */
    public static final int PACK_WETNESS_STEP = 6;

    /** 每秒加多少湿度：整个人在水里 3，淋雨 1。 */
    public static int packWetness(boolean inWater) {
        return inWater ? 3 : 1;
    }

    /** 背包里一件钠着了烧多少（半颗心为 1）：1 + √mol，至多 6。 */
    public static float packBurn(double sodiumMol) {
        return (float) Math.min(6, 1 + Math.sqrt(sodiumMol));
    }

    /** 放出的氢，mol。 */
    public static double sodiumHydrogen(double sodiumMol) {
        return sodiumMol / 2;
    }

    // ---- 二氧化氮：吸进去当时只是呛一下，几小时后肺水肿

    /** 开始记剂量的浓度，mol/格（约 50 ppm）。 */
    public static final double NO2_NOTICE = 0.002;
    /** 浓度再高，每秒也至多记这么多份（浓到一定程度人已经在跑了）。 */
    public static final double NO2_MAX_RATE = 5;
    /** 潜伏期：六个游戏小时。从这一轮吸入的第一口算起。 */
    public static final long NO2_LATENCY_TICKS = 6000;
    /** 每份剂量的伤害（半颗心为 1）：在刚够浓度的地方站一分钟是 3，在浓烟里站一分钟是 15。 */
    public static final double NO2_DAMAGE_PER_DOSE = 0.05;
    /** 一个人至多背这么多伤害的剂量：足以致命。 */
    public static final double NO2_MAX_DAMAGE = 40;
    /** 居民发作时至少留这么多生命：他病倒停工，不会死在肺水肿上。 */
    public static final float SETTLER_LAST_HEALTH = 2;
    /** 发作后每次结算的伤害（每 2 秒一次）。 */
    public static final float NO2_HIT = 1;

    /**
     * 一个人的肺：latent 是吸进去还没发作的剂量，dueTick 是它发作的时刻，active 是已经发作、正在一点点结算的剂量。
     */
    public record Lungs(double latent, long dueTick, double active) {
        public static final Lungs CLEAR = new Lungs(0, 0, 0);

        public boolean clear() {
            return latent <= 1e-9 && active <= 1e-9;
        }

        /** 还没结算的伤害合计。 */
        public double pendingDamage() {
            return (latent + active) * NO2_DAMAGE_PER_DOSE;
        }
    }

    /** 在这个浓度里待一秒记多少份剂量；protection 是防护减免的比例（0～1）。 */
    public static double nitrousDose(double molPerCell, double protection) {
        if (molPerCell < NO2_NOTICE) return 0;
        return Math.min(NO2_MAX_RATE, molPerCell / NO2_NOTICE) * (1 - Math.max(0, Math.min(1, protection)));
    }

    /** 吸进一份：没在潜伏期里的话，潜伏期从现在算起；已经在潜伏期里不重新计时。 */
    public static Lungs inhale(Lungs lungs, double dose, long now) {
        if (dose <= 0) return lungs;
        double room = NO2_MAX_DAMAGE / NO2_DAMAGE_PER_DOSE - lungs.latent() - lungs.active();
        double taken = Math.max(0, Math.min(dose, room));
        if (taken <= 0) return lungs;
        long due = lungs.latent() > 1e-9 ? lungs.dueTick() : now + NO2_LATENCY_TICKS;
        return new Lungs(lungs.latent() + taken, due, lungs.active());
    }

    /** 到时候了：潜伏的剂量开始发作。 */
    public static Lungs mature(Lungs lungs, long now) {
        if (lungs.latent() <= 1e-9 || now < lungs.dueTick()) return lungs;
        return new Lungs(0, 0, lungs.active() + lungs.latent());
    }

    /** 发作中的这一次结算打多少（没有发作为 0）。 */
    public static float nitrousHit(Lungs lungs) {
        return lungs.active() <= 1e-9 ? 0 : (float) Math.min(NO2_HIT, lungs.active() * NO2_DAMAGE_PER_DOSE);
    }

    /** 结算了一次之后的肺。 */
    public static Lungs afterHit(Lungs lungs) {
        double paid = nitrousHit(lungs) / NO2_DAMAGE_PER_DOSE;
        return new Lungs(lungs.latent(), lungs.dueTick(), Math.max(0, lungs.active() - paid));
    }

    // ---- 酸雾：SO3 要用 98% 的浓酸吸收

    /** 吸收得最干净的酸浓度（质量分数）。 */
    public static final double BEST_ABSORBING_ACID = 0.98;
    /** 用清水吸收时成雾跑掉的比例。 */
    public static final double MIST_IN_WATER = 0.5;

    /**
     * 淋液是含硫酸 acidMassFraction 的酸时，本来该吸收下来的 SO3 里成酸雾穿塔而过的比例：
     * 清水 50%，65% 的室酸 17%，78% 的酸 10%，98% 的浓酸 0。
     */
    public static double mistFraction(double acidMassFraction) {
        double strength = Math.max(0, Math.min(BEST_ABSORBING_ACID, acidMassFraction));
        return MIST_IN_WATER * (1 - strength / BEST_ABSORBING_ACID);
    }

    private LateHazards() {}
}
