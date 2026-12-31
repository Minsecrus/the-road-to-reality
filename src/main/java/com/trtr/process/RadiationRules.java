package com.trtr.process;

/**
 * 放射性、屏蔽和剂量（docs/045）。纯数值。
 *
 * <p>时间：<b>游戏里一分钟当真实的一天</b>（一秒 24 分钟，一个游戏日 20 天）。半衰期和受照都按这一把尺折算：
 * 氡 3.8 天就是 3.8 分钟，站在每小时 1 mSv 的地方一秒受 0.4 mSv。镭 1600 年，在这里等于不衰减。
 *
 * <p>长度：一格一米。源的强弱用"一米外每小时多少毫希"表示，近了按平方反比变大，中间的东西按面密度减弱。
 */
public final class RadiationRules {
    /** 真实的一天是游戏里多少秒（为玩而定，全模块只有这一把尺）。 */
    public static final double SECONDS_PER_DAY = 60;
    public static final double HOURS_PER_SECOND = 24 / SECONDS_PER_DAY;
    public static final double TICKS_PER_DAY = SECONDS_PER_DAY * 20;

    /** 半衰期（天）：IAEA 核素表。 */
    public static final double RADON_DAYS = 3.82;
    public static final double IODINE_131_DAYS = 8.02;
    public static final double PHOSPHORUS_32_DAYS = 14.3;
    public static final double COBALT_60_DAYS = 5.27 * 365.25;
    public static final double CAESIUM_137_DAYS = 30.1 * 365.25;

    /** 过了 days 天还剩几成。 */
    public static double remaining(double days, double halfLifeDays) {
        return days <= 0 ? 1 : Math.pow(0.5, days / halfLifeDays);
    }

    public static double days(long ticks) {
        return Math.max(0, ticks) / TICKS_PER_DAY;
    }

    // ---- 源的强弱，一米外 mSv/h

    /** 1 mg 镭（连同它的子体，隔 0.5 mm 铂）：伽马常数 8.25 R·cm²/(h·mg)，一米外 0.825 mR/h。 */
    public static final double RADIUM_PER_MG = 0.00825;
    /** 1 GBq 钴 60：伽马常数 0.35 mSv·m²/(h·GBq)。 */
    public static final double COBALT_PER_GBQ = 0.35;
    /** 与铀平衡的镭：每克铀 0.34 μg（238U 与 226Ra 半衰期之比）。 */
    public static final double RADIUM_MG_PER_MOL_URANIUM = 0.34e-3 * 238.03;
    /** 一块富铀矿 4.5 mol 铀，带 0.1 mol 钡（process.geo.OreType）：每 mol 含镭重晶石有多少毫克镭。 */
    public static final double RADIUM_MG_PER_MOL_BARIUM = RADIUM_MG_PER_MOL_URANIUM * 4.5 / 0.1;
    /** 刚提出来的铀自己几乎不放伽马（它的子体留在尾矿里）：一米外比同量的矿弱得多，取五十分之一。 */
    public static final double PURE_URANIUM_FACTOR = 0.02;
    /** 埋在矿层里的一格矿：贴着百分之一品位的矿壁约 50 μSv/h（铀矿辐射防护手册的经验值），一面墙十来格，一格摊几微希。 */
    public static final double ORE_BLOCK = 0.008;
    /** 贴在身上的东西离身体算这么远，格。 */
    public static final double POCKET = 0.5;

    /** 没有遮挡时，strength 的源在 distance 格外的剂量率，mSv/h。 */
    public static double inverseSquare(double strength, double distance) {
        double r = Math.max(POCKET, distance);
        return strength / (r * r);
    }

    // ---- 屏蔽

    /** 宽束伽马的有效减弱系数，cm²/g：1 MeV 上下窄束约 0.07，散射的又补回来一些。 */
    public static final double ATTENUATION = 0.05;

    /** 穿过 metres 米密度 density（g/cm³）的东西还剩几成。 */
    public static double transmission(double density, double metres) {
        return Math.exp(-ATTENUATION * density * metres * 100);
    }

    // ---- 氡

    /** 富矿的一面每秒放出多少氡，Bq：百分之一上下品位的矿壁每平方米约 5 Bq/s。 */
    public static final double RADON_PER_FACE = 5;
    /** 每 kBq/m³ 的氡（子体平衡因子 0.4）每小时给人多少 mSv：ICRP 137 号的换算系数。 */
    public static final double RADON_DOSE = 0.0067;

    /**
     * 井下空气里的氡过一个游戏秒，kBq/m³。换气按真实的分钟算：通了风，氡来不及攒。
     *
     * @param exchangePerMinute 每分钟换掉的空气比例（{@link MineAir#exchangePerMinute}）
     */
    public static double radonStep(double kiloBecquerels, int faces, int cells, double exchangePerMinute) {
        double loss = Math.log(2) / (RADON_DAYS * 86400) - Math.log(1 - Math.min(0.99, Math.max(0, exchangePerMinute))) / 60;
        double steady = cells <= 0 ? 0 : RADON_PER_FACE * faces / cells / loss / 1000;
        return steady + (kiloBecquerels - steady) * Math.exp(-loss * 86400 / SECONDS_PER_DAY);
    }

    // ---- 剂量

    /** 工人一年的限值，mSv：1957 年起通行的 5 rem。 */
    public static final double ANNUAL_LIMIT = 50;
    /** 折到一个游戏日（二十天）的份额，取整。 */
    public static final double DAILY_LIMIT = 3;
    /** 急性效应的分档，mSv（ICRP 第 41 号；真人在几千毫希以上会死，这里不致死）。 */
    public enum Stage {
        NONE(0),
        /** 化验血才看得出来：只提醒。 */
        BLOOD(100),
        /** 乏力、没胃口。 */
        TIRED(500),
        /** 恶心、呕吐、虚弱。 */
        SICK(1000),
        /** 躺着才行。 */
        SEVERE(2500);

        public final double from;

        Stage(double from) {
            this.from = from;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static Stage stage(double dose) {
        Stage found = Stage.NONE;
        for (Stage stage : Stage.values()) if (dose >= stage.from) found = stage;
        return found;
    }

    /** 身体里记着的上限：再多照也只到这里，几个游戏日总能养好（为玩而定）。 */
    public static final double BODY_LIMIT = 6000;
    /** 身体修复的半衰期，天：真人约一个月。 */
    public static final double REPAIR_DAYS = 28;
    /** 躺在医馆里、有人照料，快几倍（为玩而定）。 */
    public static final double NURSED = 4;

    /** 养一秒之后还剩多少没修好的剂量。 */
    public static double repaired(double dose, boolean nursed) {
        double left = dose * Math.pow(0.5, (nursed ? NURSED : 1) / (REPAIR_DAYS * SECONDS_PER_DAY));
        return left < 0.05 ? 0 : left;
    }

    // ---- 沾染：单位取 MBq，铀矿尘、镭、裂变产物都折成它

    /** 身上沾着 1 MBq 每小时给自己多少 mSv（皮肤约 1 mSv/h，加上吃进、吸进的）。 */
    public static final double BODY_DOSE_PER_MBQ = 1.5;
    /** 地上的 1 MBq 在一米外，mSv/h。 */
    public static final double GROUND_PER_MBQ = 0.02;
    /** 踩一脚带走地上的几成；站进水里每秒洗掉几成。 */
    public static final double PICK_UP = 0.02;
    public static final double WASH_PER_SECOND = 0.12;
    /** 一罐水冲一下，地上留下几成。 */
    public static final double POUR_LEAVES = 0.25;
    /** 裂变产物的沾染：八成是碘这样短命的，其余是铯、锶。 */
    public static final double SHORT_LIVED = 0.8;

    public static double contaminationLeft(double fresh, double days) {
        return fresh * (SHORT_LIVED * remaining(days, IODINE_131_DAYS) + (1 - SHORT_LIVED) * remaining(days, CAESIUM_137_DAYS));
    }

    // ---- 仪器

    /** 天然本底，mSv/h。 */
    public static final double BACKGROUND = 0.0001;
    /** 玻璃管计数器每 mSv/h 每秒数多少下：G-M 管典型 20 计数/秒 每 10 μSv/h。 */
    public static final double COUNTS_PER_MSV_H = 2000;
    /** 管子每数一下要歇约 100 μs：再强也数不过来，读数顶在这里（mSv/h）。 */
    public static final double DEAD_SECONDS = 1e-4;

    /** 管子每秒数到多少下：太强时数漏。 */
    public static double counts(double milliSievertsPerHour) {
        double real = (BACKGROUND + Math.max(0, milliSievertsPerHour)) * COUNTS_PER_MSV_H;
        return real / (1 + real * DEAD_SECONDS);
    }

    /** 从计数率倒推剂量率；接近顶头时标不出来，返回正无穷。 */
    public static double fromCounts(double countsPerSecond) {
        double left = 1 - countsPerSecond * DEAD_SECONDS;
        return left < 0.05 ? Double.POSITIVE_INFINITY : countsPerSecond / left / COUNTS_PER_MSV_H;
    }

    /** 验电器的金箔从全开到合拢要多少秒：空气电离出来的电荷把它放掉。干燥天气没有源也只能撑一刻钟（为玩而定）。 */
    public static double leafSeconds(double milliSievertsPerHour) {
        return 900 / (1 + Math.max(0, milliSievertsPerHour) / 0.002);
    }

    /** 底片黑到看得出、黑透各要多少 mSv。 */
    public static final double FILM_FOGS = 0.1;
    public static final double FILM_BLACK = 5000;

    /** 底片的黑度分档 0（清）～5（全黑），每档十倍。 */
    public static int fogging(double dose) {
        return dose < FILM_FOGS ? 0 : (int) Math.min(5, 1 + Math.floor(Math.log10(dose / FILM_FOGS) + 1e-9));
    }

    private RadiationRules() {}
}
