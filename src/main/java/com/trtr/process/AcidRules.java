package com.trtr.process;

import com.trtr.chem.ChemWorksSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.LeadSilverSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;

/**
 * 硫酸的四种方法（docs/014 M4b「硫酸」）：绿矾干馏在铅银模块；这里是钟罩法、铅室法、接触法的数值，
 * 以及硫磺炉、焙烧炉的炉气。浓度上限由容器的腐蚀矩阵另行强制（铅 ≥78% 蚀穿）。
 */
public final class AcidRules {
    // —— 硫磺炉与焙烧炉 ——
    /** 每秒烧掉的硫 mol。 */
    public static final double SULFUR_MOL_PER_SECOND = 1.0;
    /** 每秒焙烧的黄铁矿 mol。 */
    public static final double PYRITE_MOL_PER_SECOND = 0.5;
    /** 硫点燃的温度（sulfur_combustion）。 */
    public static final double SULFUR_IGNITION_K = 520;
    /** 黄铁矿焙烧的温度（pyrite_roasting）。 */
    public static final double PYRITE_ROASTING_K = 700;
    /** 黄铁矿带的砷：每 mol FeS2 随炉气跑出的 As2O3（docs/014：炉气带砷和粉尘）。 */
    public static final double ARSENIC_PER_PYRITE = 0.02;

    /** 硫烧成二氧化硫放的热，J/mol。 */
    public static final double SULFUR_JOULES = -com.trtr.chem.ChemWorksReactions.SULFUR_COMBUSTION.absorbsJoules();
    /** 黄铁矿焙烧放的热，J/mol FeS2。 */
    public static final double PYRITE_JOULES = -Roasting.PYRITE_ROASTING.absorbsJoules() / 4;
    /** 炉气里二氧化硫占一成上下（硫酸厂的常例），所以烧 1 mol 硫要进 10 mol 空气；黄铁矿的铁也要氧，要 21 mol。 */
    public static final double SULFUR_AIR_MOL = 10, PYRITE_AIR_MOL = 21;

    /** 一秒的炉气与残渣。 */
    public record Burn(Mixture residue, Mixture gas) {}

    /** 烧一秒：硫成 SO2；黄铁矿成 SO2 + 铁红（留在炉里）+ 砷尘。 */
    public static Burn burnStep(Mixture charge, double temperatureK) {
        Mixture residue = charge;
        Mixture gas = Mixture.empty(temperatureK);
        if (temperatureK >= SULFUR_IGNITION_K) {
            double sulfur = Math.min(charge.amountOf(LeadSilverSubstances.SULFUR), SULFUR_MOL_PER_SECOND);
            if (sulfur > 0) {
                com.trtr.chem.ReactionLog.record(com.trtr.chem.ChemWorksReactions.SULFUR_COMBUSTION);
                residue = residue.plus(LeadSilverSubstances.SULFUR, -sulfur);
                gas = gas.plus(TRTRSubstances.SULFUR_DIOXIDE, sulfur);
            }
        }
        if (temperatureK >= PYRITE_ROASTING_K) {
            double pyrite = Math.min(residue.amountOf(LeadSilverSubstances.PYRITE), PYRITE_MOL_PER_SECOND);
            if (pyrite > 0) {
                // 4FeS2 + 11O2 -> 2Fe2O3 + 8SO2，铁红留在炉底；微量砷随烟走。
                residue = residue.plus(LeadSilverSubstances.PYRITE, -pyrite)
                        .plus(TRTRSubstances.HEMATITE, pyrite / 2);
                gas = gas.plus(TRTRSubstances.SULFUR_DIOXIDE, 2 * pyrite)
                        .plus(com.trtr.chem.BronzeSubstances.ARSENIC_TRIOXIDE, ARSENIC_PER_PYRITE * pyrite);
            }
        }
        return new Burn(residue, gas);
    }

    // —— 钟罩法 ——
    /** 一炉：一份硫磺（5 mol）加一件硝石（1 mol），水封里得 2 mol 稀酸，其余的硫成 SO2 跑掉。 */
    public static final double BELL_SULFUR_MOL = 5;
    public static final double BELL_NITRE_MOL = 1;
    public static final double BELL_ACID_MOL = 2;
    public static final int BELL_SECONDS = 10;
    /** 水封至少要这么多水，酸才算稀的。 */
    public static final double BELL_MIN_WATER_MB = 250;

    // —— 铅室法 ——
    /** 不设回收塔：每 mol 酸耗硝石 0.1 mol，氮氧化物随尾气跑掉。 */
    public static final double NITRE_PER_ACID = 0.1;
    /** 格洛弗塔 + 盖吕萨克塔都在：降到 0.01。 */
    public static final double NITRE_PER_ACID_RECOVERED = 0.01;
    /** 铅室每秒最多转化的 SO2 mol。 */
    public static final double CHAMBER_MOL_PER_SECOND = 2;
    /** 室酸的浓度上限（质量分数）。 */
    public static final double CHAMBER_ACID_FRACTION = 0.65;

    /** 铅室一秒的结果。 */
    public record Chamber(Solution acid, double acidMadeMol, double nitreUsedMol, double noxLostMol) {}

    /** 这份室酸还能装下多少 mol 新酸而不超过 65%（SO2 + NO2 + H2O → H2SO4 + NO，耗水 1 mol/mol）。 */
    public static double chamberRoomMol(Solution acid) {
        double acidMass = FluidSubstances.SULFURIC_ACID.molarMass();
        double waterMass = Solution.WATER_MOLAR_MASS;
        double present = acid.solutes().amountOf(FluidSubstances.SULFURIC_ACID);
        double total = acid.waterMb() + acid.solutes().totalMass();
        double f = CHAMBER_ACID_FRACTION;
        // (present + x)·M ≤ f·(total + x·M − x·m_w)
        double numerator = f * total - present * acidMass;
        double denominator = acidMass - f * (acidMass - waterMass);
        return Math.max(0, numerator / denominator);
    }

    /**
     * 铅室一秒：喷着水雾的室壁上 SO2 被 NO2 氧化成酸，NO 遇空气回到 NO2。
     * 硝石是 NOx 的来源：没有回收塔时按 0.1 mol/mol 消耗并以 NO2 随尾气跑掉（棕烟）。
     */
    public static Chamber chamberStep(Solution acid, double so2Mol, double nitreMol, boolean glover, boolean gayLussac) {
        double perAcid = glover && gayLussac ? NITRE_PER_ACID_RECOVERED : NITRE_PER_ACID;
        double waterMol = acid.waterMb() / Solution.WATER_MOLAR_MASS;
        double made = Math.min(Math.min(so2Mol, CHAMBER_MOL_PER_SECOND),
                Math.min(waterMol, Math.min(nitreMol / perAcid, chamberRoomMol(acid))));
        if (made <= 1e-9) {
            return new Chamber(acid, 0, 0, 0);
        }
        com.trtr.chem.ReactionLog.record(com.trtr.chem.ChemWorksReactions.CHAMBER_OXIDATION);
        com.trtr.chem.ReactionLog.record(com.trtr.chem.ChemWorksReactions.NITRIC_OXIDE_OXIDATION);
        Solution out = acid.withWater(acid.waterMb() - made * Solution.WATER_MOLAR_MASS)
                .plusSolute(FluidSubstances.SULFURIC_ACID, made);
        return new Chamber(out, made, made * perAcid, made * perAcid);
    }

    // —— 接触法 ——
    public static final double CONTACT_MIN_K = 700;
    public static final double CONTACT_MAX_K = 900;
    /** 转化器每秒最多处理的 SO2 mol（满活性时）。 */
    public static final double CONTACT_MOL_PER_SECOND = 2;
    public static final double PLATINUM_ACTIVITY = 1.0;
    /** 钒催化剂耐砷，活性 70%。 */
    public static final double VANADIUM_ACTIVITY = 0.7;
    /** 铂每通过 1 mol 砷失活 5%，不可恢复。 */
    public static final double PLATINUM_POISON_PER_MOL = 0.05;

    public static boolean inWindow(double temperatureK) {
        return temperatureK >= CONTACT_MIN_K && temperatureK <= CONTACT_MAX_K;
    }

    /** 铂的剩余活性：1 − 0.05 × 通过的砷 mol，不低于 0。 */
    public static double platinumActivity(double arsenicPassedMol) {
        return Math.max(0, PLATINUM_ACTIVITY - PLATINUM_POISON_PER_MOL * arsenicPassedMol);
    }

    /** 这一秒转化的 SO2 mol（2SO2 + O2 → 2SO3，空气里的氧随抽随有）。 */
    public static double contactStep(double so2Mol, double temperatureK, double activity) {
        if (!inWindow(temperatureK) || activity <= 0) {
            return 0;
        }
        double converted = Math.min(so2Mol, CONTACT_MOL_PER_SECOND * activity);
        if (converted > 1e-9) com.trtr.chem.ReactionLog.record(com.trtr.chem.ChemWorksReactions.CONTACT_OXIDATION);
        return converted;
    }

    /** 浓缩的参考分界（由腐蚀矩阵强制）：铅锅到 78% 为止，再浓换玻璃甑。 */
    public static final double LEAD_PAN_LIMIT = Solution.CONCENTRATED_SULFURIC;

    /** 一份常温稀酸。 */
    public static Solution diluteAcid(double waterMb, double acidMol) {
        return Solution.of(waterMb, Mixture.of(Heat.AMBIENT_K, FluidSubstances.SULFURIC_ACID, acidMol), Heat.AMBIENT_K);
    }

    /** 给定质量分数的室酸（水按差额补齐）。 */
    public static Solution acidOfFraction(double acidMol, double fraction) {
        double acidMass = acidMol * FluidSubstances.SULFURIC_ACID.molarMass();
        double waterMb = acidMass / fraction - acidMass;
        return Solution.of(waterMb, Mixture.of(Heat.AMBIENT_K, FluidSubstances.SULFURIC_ACID, acidMol), Heat.AMBIENT_K);
    }

    static {
        // 触发物质与溶解度登记。
        ChemWorksSubstances.all();
    }

    private AcidRules() {}
}
