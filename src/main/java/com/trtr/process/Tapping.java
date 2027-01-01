package com.trtr.process;

/**
 * 割脂、割胶（docs/020 林木）。纯规则：一棵树的脂道、乳管里攒着多少，割一刀流出来多少，割多了树怎么伤。
 * 云杉的松脂和橡胶树的胶乳是同一条规律，只是快慢不同，所以只写一遍。
 *
 * <p>三个量。<b>存量</b>：脂道里的压力、乳管里的胶乳，割一刀放掉，过几天慢慢攒回来，所以刀割得太勤，一刀比一刀少。
 * <b>长势</b>：树的元气，每割一刀伤一点，不割就慢慢养回来；长势低了割面就干（橡胶园叫“死皮”），再割下去树就死了。
 * <b>树龄</b>：树越粗割面越长，流得越多；太嫩的树割了伤得重。
 *
 * <p>时间都按土地的钟：一季当一年（{@link SoilRules#SEASON_DAYS}），所以一个游戏日是现实的三个月，一天只有二百来刻。
 */
public final class Tapping {
    /** 一年多少刻：一季的游戏日。 */
    public static final double YEAR_TICKS = SoilRules.SEASON_DAYS * 24000.0;
    /** 现实的一天合多少刻。 */
    public static final double DAY_TICKS = YEAR_TICKS / 365;

    /** 长势低于这里，割面就干了，割下去不出东西：橡胶园的死皮，松脂的割面结痂。 */
    public static final double DRY_BELOW = 0.4;
    /** 长势低到这里，树死了。 */
    public static final double DEAD_BELOW = 0.1;
    /** 没有记录的树（天然林里的）按这么大算：成材的老树。 */
    public static final double OLD_YEARS = 60;

    /**
     * 两种树。
     *
     * @param mature      长到多少年割面够长，再老也不多
     * @param youngest    不到这个年纪的树太细，割了伤得加倍（橡胶树要干围五十厘米，约六七年；松树胸径二十厘米以上，约十五年）
     * @param refillDays  割一刀以后存量攒回六成三要几天（一个时间常数）
     * @param perCut      存量满、树成材、天气合适时一刀能接多少：松脂千克，胶乳毫升
     * @param woundPerCut 一刀伤掉的长势
     * @param healPerYear 不割时一年养回缺的那一份的几成
     * @param flowDays    割下去以后流进杯里要几天（一个时间常数）：松脂慢慢渗，胶乳几个钟头就滴完
     */
    public enum Kind {
        /**
         * 松脂：割一道新口，脂从口里渗几天就结住，一周一刀（美国南方松脂业的惯例）。一棵松树一季割三十来刀，
         * 得松脂两三公斤，一刀约 0.1 kg。每刀都剥掉一条树皮，一面割四五年就要歇。
         */
        RESIN(25, 15, 7, 0.1, 0.002, 0.5, 2),
        /**
         * 胶乳：橡胶树半螺旋割线隔天一刀（S/2 d/2），一刀约 150 mL 胶乳（干胶三成多）。乳管要两三天才涨回来，
         * 天天割就是过割，死皮率成倍上升；四五年割完一面树皮，换一面，老面的皮七八年长回来。
         */
        LATEX(12, 6, 2.5, 150, 0.001, 0.5, 0.15);

        final double mature;
        final double youngest;
        final double refillDays;
        final double perCut;
        final double woundPerCut;
        final double healPerYear;
        final double flowDays;

        Kind(double mature, double youngest, double refillDays, double perCut, double woundPerCut, double healPerYear, double flowDays) {
            this.mature = mature;
            this.youngest = youngest;
            this.refillDays = refillDays;
            this.perCut = perCut;
            this.woundPerCut = woundPerCut;
            this.healPerYear = healPerYear;
            this.flowDays = flowDays;
        }

        public double perCut() {
            return perCut;
        }
    }

    /**
     * 一棵割着的树。reserve 是存量（满是 1），vigour 是长势，at 是这两样记到的时刻（游戏刻）。
     */
    public record Tree(double reserve, double vigour, long at) {
        public static final Tree FRESH = new Tree(1, 1, Long.MIN_VALUE);

        /** 过到 now：存量往满里攒，长势往 1 里养；死了的不再长。 */
        public Tree settle(Kind kind, long now) {
            if (at == Long.MIN_VALUE || now <= at) return at == Long.MIN_VALUE ? new Tree(reserve, vigour, now) : this;
            if (dead()) return new Tree(0, vigour, now);
            double ticks = now - at;
            double filled = 1 - (1 - reserve) * Math.exp(-ticks / (kind.refillDays * DAY_TICKS));
            double healed = 1 - (1 - vigour) * Math.exp(-kind.healPerYear * ticks / YEAR_TICKS);
            return new Tree(filled, healed, now);
        }

        public boolean dry() {
            return vigour < DRY_BELOW;
        }

        public boolean dead() {
            return vigour < DEAD_BELOW;
        }
    }

    /** 割下去还没流进杯里的 pending，过了 ticks 刻流进去多少。 */
    public static double flowed(Kind kind, double pending, double ticks) {
        return ticks <= 0 ? 0 : pending * (1 - Math.exp(-ticks / (kind.flowDays * DAY_TICKS)));
    }

    /** 杯里从 have 攒到 want 还要多少刻；永远攒不到返回 -1。 */
    public static double ticksUntil(Kind kind, double have, double pending, double want) {
        if (have >= want) return 0;
        if (have + pending < want) return -1;
        return -kind.flowDays * DAY_TICKS * Math.log(1 - (want - have) / pending);
    }

    /** 割一刀：流出来多少，割完以后这棵树什么样。 */
    public record Cut(double amount, Tree after) {}

    /**
     * 在 now 割一刀。ageYears 是树龄，flow 是天气给的快慢（{@link #resinFlow}、{@link #latexFlow}）。
     * 割面干了也照样伤树，只是什么也不流。
     */
    public static Cut cut(Kind kind, Tree tree, long now, double ageYears, double flow) {
        Tree settled = tree.settle(kind, now);
        if (settled.dead()) return new Cut(0, settled);
        double size = Math.min(1, ageYears / kind.mature);
        double running = settled.dry() ? 0 : (settled.vigour() - DRY_BELOW) / (1 - DRY_BELOW);
        double amount = kind.perCut * size * settled.reserve() * running * flow;
        double wound = kind.woundPerCut * (ageYears < kind.youngest ? 2 : 1);
        return new Cut(amount, new Tree(0, Math.max(0, settled.vigour() - wound), now));
    }

    /**
     * 松脂要热才流：脂道里的树脂在二十五度以上最稀，十度以下几乎不动（松脂业只在四月到十月割）。
     */
    public static double resinFlow(double airK) {
        return Math.max(0, Math.min(1, (airK - 283) / 15));
    }

    /**
     * 胶乳在凉、潮的清晨流得最多，太阳一晒乳管收缩，流不了多久就凝在割口上，所以割胶工凌晨摸黑上山。
     * 湿度 0～1。
     */
    public static double latexFlow(double airK, double humidity) {
        double cool = airK < 291 ? 0.5 : airK < 299 ? 1 : Math.max(0.4, 1 - (airK - 299) / 15);
        return cool * (0.5 + 0.6 * Math.max(0, Math.min(1, humidity)));
    }

    private Tapping() {}
}
