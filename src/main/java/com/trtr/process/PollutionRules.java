package com.trtr.process;

import java.util.Set;

/**
 * 污染与环境的规则（docs/018「污染与环境」、015「环境后果」、ADR-014）。纯数值，不依赖 Minecraft。
 * 每个区块四个量：酸性气体、粉尘与金属烟、废水、固体废物。前三个由排放累积、按游戏日指数衰减；
 * 固体废物就是区块里废渣方块的个数，搬走就没有。另记两个附属量：粉尘里的铅和砷（慢性中毒用）、
 * 流进水里的肥分（藻华）。单位：气体和粉尘是 mol；废水是"废水当量"（见 {@link #wasteUnits}）；肥分是折成氮的 mol（{@link Nutrients#algae}）。
 * 后果都按"起点～满值"之间线性的严重度 0～1 折算，量降回起点以下后果就消失。
 */
public final class PollutionRules {
    /** 一个区块的污染量（已按时间衰减过的快照）。 */
    public record Load(double acidGas, double dust, double wastewater, double solidWaste,
            double lead, double arsenic, double nutrients, double mercury) {
        public static final Load CLEAN = new Load(0, 0, 0, 0, 0, 0, 0);

        /** 水里没有汞的。 */
        public Load(double acidGas, double dust, double wastewater, double solidWaste, double lead, double arsenic, double nutrients) {
            this(acidGas, dust, wastewater, solidWaste, lead, arsenic, nutrients, 0);
        }

        public Load plusAirborne(double acid, double dust, double lead, double arsenic) {
            return new Load(acidGas + acid, this.dust + dust, wastewater, solidWaste, this.lead + lead, this.arsenic + arsenic, nutrients, mercury);
        }

        public Load plusWastewater(double units) {
            return new Load(acidGas, dust, Math.max(0, wastewater + units), solidWaste, lead, arsenic, nutrients, mercury);
        }

        public Load plusNutrients(double amount) {
            return new Load(acidGas, dust, wastewater, solidWaste, lead, arsenic, nutrients + amount, mercury);
        }

        public Load plusMercury(double mol) {
            return new Load(acidGas, dust, wastewater, solidWaste, lead, arsenic, nutrients, Math.max(0, mercury + mol));
        }

        public Load withSolidWaste(double blocks) {
            return new Load(acidGas, dust, wastewater, blocks, lead, arsenic, nutrients, mercury);
        }

        public boolean clean() {
            return acidGas < ACID_ONSET && dust < DUST_ONSET && wastewater < WATER_ONSET
                    && nutrients < ALGAE_ONSET && solidWaste < SOLID_ONSET && mercury < MERCURY_ONSET;
        }
    }

    /** 排放物的归类。 */
    public enum Kind { ACID_GAS, DUST, NONE }

    // ---- 半衰期（游戏日）
    public static final double ACID_HALF_LIFE_DAYS = 1.5;
    public static final double DUST_HALF_LIFE_DAYS = 4;
    public static final double WATER_HALF_LIFE_DAYS = 3;
    public static final double NUTRIENT_HALF_LIFE_DAYS = 2;
    /** 汞沉在底泥里慢慢放，去得最慢。 */
    public static final double MERCURY_HALF_LIFE_DAYS = 12;
    public static final int TICKS_PER_DAY = 24000;

    // ---- 后果的起点与满值
    public static final double ACID_ONSET = 50;
    public static final double ACID_FULL = 500;
    public static final double DUST_ONSET = 5;
    public static final double DUST_FULL = 50;
    public static final double WATER_ONSET = 5;
    public static final double WATER_FULL = 50;
    /**
     * 一个区块的水面 256 m²，平均五米深，合 1280 m³。湖水总氮平常 0.35 mg/L，到 0.65 算富营养，过 1.2 就成了绿汤
     * （Nürnberg 1996 的分级），所以多出来的氮从 25 mol 起长藻，110 mol 满档。
     */
    public static final double ALGAE_ONSET = 25;
    public static final double ALGAE_FULL = 110;
    /** 水里的汞，mol：一只满电流的汞槽半个月到起点，一条母线的 26 只一天就到、八九天到满值。 */
    public static final double MERCURY_ONSET = 0.2;
    public static final double MERCURY_FULL = 3;
    /** 汞满值时鱼少一半，浇这水的作物少四成。 */
    public static final double MERCURY_FISH_LOSS = 0.5;
    public static final double MERCURY_CROP_LOSS = 0.4;
    /** 废渣方块超过这个数算"占地"。 */
    public static final double SOLID_ONSET = 64;

    /** 酸性气体满值时作物只剩四成。 */
    public static final double ACID_CROP_LOSS = 0.6;
    /** 用满值的废水灌溉，作物只剩一半。 */
    public static final double IRRIGATION_CROP_LOSS = 0.5;
    /** 酸性气体满值时裸铁生锈快到 4 倍。 */
    public static final double RUST_EXTRA = 3;
    /** 酸性气体满值时土壤 pH 低 1.5；废水灌溉满值时再低 1。 */
    public static final double ACID_SOIL_PH_DROP = 1.5;
    public static final double IRRIGATION_SOIL_PH_DROP = 1.0;
    /** 废水满值时水的 pH 从 7 降到 3.5。 */
    public static final double WATER_PH_DROP = 3.5;
    /** 藻华满值时鱼只剩三成。 */
    public static final double ALGAE_FISH_LOSS = 0.7;

    // ---- 来源
    /** 重金属每 mol 算 10 个废水当量。 */
    public static final double METAL_WASTE_WEIGHT = 10;
    /** 悬浮物（泥、矿粉）每 mol 算 0.1 个废水当量。 */
    public static final double SUSPENDED_WASTE_WEIGHT = 0.1;
    /** 每块淋湿的露天黄铁矿、煤矸石每游戏日流出的酸性矿水（废水当量）。 */
    public static final double DRAINAGE_PER_BLOCK_DAY = 6;
    /** 每块硫化物废渣每游戏日放出的 H2S（mol）。 */
    public static final double SULFIDE_GAS_PER_BLOCK_DAY = 2;
    /** 溶在水里会算进废水的重金属元素。 */
    public static final Set<String> HEAVY_METALS = Set.of("PB", "AS", "HG", "CU", "ZN", "CD", "CR", "NI", "SB");
    /** 到了空气里算酸性气体的物质。 */
    public static final Set<String> ACID_GASES = Set.of("sulfur_dioxide", "sulfur_trioxide", "hydrochloric_acid",
            "hydrogen_chloride", "nitric_acid", "nitrogen_dioxide", "nitric_oxide", "chlorine", "hydrogen_sulfide",
            "hydrogen_fluoride");

    // ---- 治理
    /** 一份石灰（生石灰、熟石灰、石灰膏各一件）中和的废水当量。 */
    public static final double LIME_UNITS = 25;
    /** 中和池每秒从所在区块的水里中和掉的废水当量（有石灰时）。 */
    public static final double POND_RATE = 1.0;
    /** 中和池里投硫磺，每秒从所在区块的水里沉下这么多汞，成硫化汞留在池底（Hg + S → HgS）。 */
    public static final double MERCURY_POND_RATE = 0.002;
    /** 沉淀池不加药，每秒只沉下这么多。 */
    public static final double SETTLING_RATE = 0.2;
    /** 尾矿在池里沉实要的秒数。 */
    public static final int TAILINGS_SETTLE_SECONDS = 120;
    /** 尾矿池的容量（件）。 */
    public static final int TAILINGS_POND_CAPACITY = 64;

    // ---- 扩散
    /** 晴天：源区块和下风向 1～3 个区块各得的份额。 */
    private static final double[] CLEAR_SHARES = {0.40, 0.30, 0.20, 0.10};
    /** 雨天：大半被雨洗下来落在近处，到不了第三个区块。 */
    private static final double[] RAIN_SHARES = {0.70, 0.20, 0.10, 0.0};
    /** 废水：进水的区块和下游两个区块。 */
    private static final double[] WATER_SHARES = {0.60, 0.25, 0.15};

    /** 盛行风向（风吹去的方向），每个世界一个，由种子决定。 */
    public enum Wind {
        NORTH(0, -1), NORTH_EAST(1, -1), EAST(1, 0), SOUTH_EAST(1, 1), SOUTH(0, 1), SOUTH_WEST(-1, 1), WEST(-1, 0),
        NORTH_WEST(-1, -1);

        public final int dx;
        public final int dz;

        Wind(int dx, int dz) {
            this.dx = dx;
            this.dz = dz;
        }

        public static Wind ofSeed(long seed) {
            long mixed = (seed ^ 0x9E3779B97F4A7C15L) * 0xBF58476D1CE4E5B9L;
            mixed ^= mixed >>> 31;
            return values()[(int) Math.floorMod(mixed, (long) values().length)];
        }
    }

    /** 0（起点以下）～1（满值以上），其间线性。 */
    public static double severity(double amount, double onset, double full) {
        return Math.max(0, Math.min(1, (amount - onset) / (full - onset)));
    }

    /** 过了 days 个游戏日之后还剩多少。 */
    public static double decay(double amount, double halfLifeDays, double days) {
        return days <= 0 ? amount : amount * Math.pow(0.5, days / halfLifeDays);
    }

    /** 整个区块过 days 天：三个累积量和附属量各按自己的半衰期衰减，固体废物不变。 */
    public static Load decay(Load load, double days) {
        return new Load(decay(load.acidGas(), ACID_HALF_LIFE_DAYS, days), decay(load.dust(), DUST_HALF_LIFE_DAYS, days),
                decay(load.wastewater(), WATER_HALF_LIFE_DAYS, days), load.solidWaste(),
                decay(load.lead(), DUST_HALF_LIFE_DAYS, days), decay(load.arsenic(), DUST_HALF_LIFE_DAYS, days),
                decay(load.nutrients(), NUTRIENT_HALF_LIFE_DAYS, days), decay(load.mercury(), MERCURY_HALF_LIFE_DAYS, days));
    }

    /** 气体和粉尘到了露天：源区块（下标 0）和下风向第 1～3 个区块各得的份额，和为 1。 */
    public static double[] windShares(boolean raining) {
        return (raining ? RAIN_SHARES : CLEAR_SHARES).clone();
    }

    /** 废水进了水：所在区块（下标 0）和下游两个区块的份额。没有下游（平地、死水）时全留在原地。 */
    public static double[] waterShares(boolean hasDownstream) {
        return hasDownstream ? WATER_SHARES.clone() : new double[] {1.0};
    }

    /** 排放物归类：登记在酸性气体表里的算酸性气体，常温下是固体的（升华物、烟尘）和含铅砷汞的算粉尘，其余不计。 */
    public static Kind classify(String substanceId, boolean solidAtAmbient, boolean toxicMetal) {
        if (ACID_GASES.contains(substanceId)) {
            return Kind.ACID_GAS;
        }
        return solidAtAmbient || toxicMetal ? Kind.DUST : Kind.NONE;
    }

    /** 一份液体倒掉算多少废水当量：强酸强碱的当量（取绝对值）+ 重金属 ×10 + 悬浮物 ×0.1。清水是 0。 */
    public static double wasteUnits(double acidEquivalents, double heavyMetalMol, double suspendedMol) {
        return Math.abs(acidEquivalents) + METAL_WASTE_WEIGHT * Math.max(0, heavyMetalMol)
                + SUSPENDED_WASTE_WEIGHT * Math.max(0, suspendedMol);
    }

    /** 尾矿是固体，里面的重金属只有一成会溶出来。 */
    public static final double TAILINGS_LEACH = 0.1;

    /** 一件尾矿丢进水里算多少废水当量：全部固体按悬浮物算，重金属按溶出的一成算。 */
    public static double tailingsUnits(double heavyMetalMol, double totalMol) {
        return wasteUnits(0, TAILINGS_LEACH * heavyMetalMol, totalMol);
    }

    /** 淋湿的露天黄铁矿、煤矸石在 seconds 秒里流出的酸性矿水。 */
    public static double drainage(int wetExposedBlocks, double seconds) {
        return wetExposedBlocks * DRAINAGE_PER_BLOCK_DAY * seconds * 20 / TICKS_PER_DAY;
    }

    /** 硫化物废渣在 seconds 秒里放出的 H2S（mol）。 */
    public static double sulfideGas(int blocks, double seconds) {
        return blocks * SULFIDE_GAS_PER_BLOCK_DAY * seconds * 20 / TICKS_PER_DAY;
    }

    // ---- 后果

    public static double acidSeverity(Load load) {
        return severity(load.acidGas(), ACID_ONSET, ACID_FULL);
    }

    public static double dustSeverity(Load load) {
        return severity(load.dust(), DUST_ONSET, DUST_FULL);
    }

    public static double waterSeverity(Load load) {
        return severity(load.wastewater(), WATER_ONSET, WATER_FULL);
    }

    public static double algaeSeverity(Load load) {
        return severity(load.nutrients(), ALGAE_ONSET, ALGAE_FULL);
    }

    public static double mercurySeverity(Load load) {
        return severity(load.mercury(), MERCURY_ONSET, MERCURY_FULL);
    }

    /** 从这水里来的鱼和水带几档汞：起点以下 0，往上 1～3。 */
    public static int mercuryLevel(Load load) {
        return load.mercury() < MERCURY_ONSET ? 0 : Math.max(1, (int) Math.ceil(3 * mercurySeverity(load) - 1e-9));
    }

    /** 作物产量的乘数：酸性气体的熏害，浇的是脏水时再乘一项。 */
    public static double cropFactor(Load load, boolean irrigated) {
        double factor = 1 - ACID_CROP_LOSS * acidSeverity(load);
        return irrigated ? factor * (1 - IRRIGATION_CROP_LOSS * waterSeverity(load)) * (1 - MERCURY_CROP_LOSS * mercurySeverity(load)) : factor;
    }

    /** 土壤 pH 的漂移（负数）：酸沉降，加上脏水灌溉。污染散了就漂回去。 */
    public static double soilPhShift(Load load, boolean irrigated) {
        double drop = ACID_SOIL_PH_DROP * acidSeverity(load) + (irrigated ? IRRIGATION_SOIL_PH_DROP * waterSeverity(load) : 0);
        return drop == 0 ? 0 : -drop;
    }

    /** 裸铁生锈速度的倍数（1 = 平常）。 */
    public static double rustFactor(Load load) {
        return 1 + RUST_EXTRA * acidSeverity(load);
    }

    /** 草叶枯黄的程度 0～3。 */
    public static int foliageStage(Load load) {
        return (int) Math.ceil(3 * acidSeverity(load) - 1e-9);
    }

    /** 水的 pH。 */
    public static double waterPh(Load load) {
        return 7 - WATER_PH_DROP * waterSeverity(load);
    }

    /** 鱼还剩几成（生成与上钩的概率）：废水、藻华、汞各扣一项。 */
    public static double fishFactor(Load load) {
        return (1 - waterSeverity(load)) * (1 - ALGAE_FISH_LOSS * algaeSeverity(load)) * (1 - MERCURY_FISH_LOSS * mercurySeverity(load));
    }

    /** 水色：0 清，1 发橙（酸性矿水、废水），2 发绿（藻华）。两样都有时看哪个重。 */
    public static int waterTint(Load load) {
        double waste = waterSeverity(load);
        double algae = algaeSeverity(load);
        return waste <= 0 && algae <= 0 ? 0 : waste >= algae ? 1 : 2;
    }

    // ---- 治理

    /** 池底铺了三合土，处理过的水不渗回地里：两种池子都快这么多倍。 */
    public static final double LINED_POND_FACTOR = 1.5;

    /** 中和池一秒：返回这一秒中和掉的废水当量（受池里剩的石灰和区块里的废水限制）。 */
    public static double neutralized(double limeUnits, double wastewater) {
        return neutralized(limeUnits, wastewater, false);
    }

    public static double neutralized(double limeUnits, double wastewater, boolean lined) {
        return Math.max(0, Math.min(POND_RATE * (lined ? LINED_POND_FACTOR : 1), Math.min(limeUnits, wastewater)));
    }

    /** 沉淀池一秒沉下的废水当量。 */
    public static double settled(double wastewater) {
        return settled(wastewater, false);
    }

    public static double settled(double wastewater, boolean lined) {
        return Math.max(0, Math.min(SETTLING_RATE * (lined ? LINED_POND_FACTOR : 1), wastewater));
    }

    /** 往中和池里倒一份废水当量为 units 的液体：石灰够就全部中和，不够的部分溢出去。返回 {用掉的石灰, 溢出的当量}。 */
    public static double[] pourIntoPond(double limeUnits, double units) {
        double used = Math.max(0, Math.min(limeUnits, units));
        return new double[] {used, units - used};
    }

    private PollutionRules() {}
    /** 在河里淘一次砂搅起的泥（015 环境后果：砂矿开采搅浑河水，下游鱼少），废水当量。五十筛到起点。 */
    public static final double PLACER_TURBIDITY = 0.1;
}
