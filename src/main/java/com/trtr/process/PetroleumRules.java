package com.trtr.process;

import java.util.Random;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.PetroleumSubstances;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;

/**
 * 石油从井口到油罐的规则（docs/039）。数值进、数值出，不碰 Minecraft。
 *
 * <p>真实依据写在每个常数旁边；为了玩法选的数都注明。井的几何：一格按一米到十米之间折中，
 * 压力梯度按格标定，让"清水钻正常地层够用、气顶要加重泥浆"这件事在游戏深度（几十格）下成立。
 */
public final class PetroleumRules {
    // —— 钻进 ——
    /** 旋转钻机的功率。1900 年代蒸汽旋转钻机是一两百马力；这里取 1.2 kW（为玩法选的数：
     * 四格水头的水轮带得动，蒸汽机带起来绰绰有余）。 */
    public static final double DERRICK_WATTS = 1200;
    /** 满功率钻一格要的秒数（Spindletop 打 300 m 用了几个月；按游戏节奏缩成几分钟一口井）。 */
    public static final double SINK_SECONDS_PER_BLOCK = 8;
    /** 没循环泥浆时岩屑堵钻：这个深度以内只是慢四倍，再深就卡死。 */
    public static final int DRY_HOLE_LIMIT = 10;
    public static final double DRY_FACTOR = 0.25;
    /** 一支钻杆接 8 格（钻杆一柱约 9 m）。 */
    public static final int BLOCKS_PER_PIPE = 8;
    /** 一只牙轮钻头磨 40 格。 */
    public static final int BLOCKS_PER_BIT = 40;
    /** 最深。 */
    public static final int MAX_DEPTH = 192;
    /** 泥浆池 / 原油罐容量，mB。 */
    public static final double MUD_TANK_MB = 4000;
    public static final double CRUDE_TANK_MB = 4000;
    /** 钻进每格耗这么多泥浆（带岩屑漏失）。 */
    public static final double MUD_MB_PER_BLOCK = 40;

    // —— 压力与泥浆 ——
    /**
     * 泥浆柱每格每单位比重压住 0.0968 atm（水柱 10.33 m / atm，一格按一米）。
     * 地层压力按格给梯度：正常地层取 0.09（略低于清水柱，所以清水也压得住）；
     * 油气藏超压，见 {@link Field#gradientAtm()}。
     */
    public static final double MUD_ATM_PER_BLOCK = 0.0968;
    /** 压井要比地层压力高出的余量（真实钻井的 trip margin 约 100~200 psi）。 */
    public static final double KILL_MARGIN = 1.05;
    /** 压井泥浆量：井筒容积的两倍。 */
    public static final double KILL_MB_PER_BLOCK = 2 * MUD_MB_PER_BLOCK;

    /** 泥浆比重 g/mL：水 + 悬着的黏土或重晶石粉，整体质量除以整体体积。 */
    public static double mudDensity(double waterMb, Mixture solids) {
        double volume = waterMb;
        double mass = waterMb;
        for (var entry : solids.asMap().entrySet()) {
            double density = entry.getKey().density();
            if (Double.isNaN(density) || density <= 0) continue;
            mass += entry.getKey().molarMass() * entry.getValue();
            volume += entry.getKey().molarMass() * entry.getValue() / density;
        }
        return volume <= 0 ? 1.0 : mass / volume;
    }

    /** 这个比重的泥浆在 depth 格的井底压住多少 atm。 */
    public static double mudPressureAtm(double density, int depth) {
        return density * MUD_ATM_PER_BLOCK * depth;
    }

    /** 钻开储层时泥浆压不压得住。 */
    public static boolean holdsBack(double mudDensity, int depth, Field field) {
        return mudPressureAtm(mudDensity, depth) >= field.gradientAtm() * depth - 1e-9;
    }

    /** 压死一口正在喷的井要的比重。 */
    public static double killDensity(Field field) {
        return field.gradientAtm() * KILL_MARGIN / MUD_ATM_PER_BLOCK;
    }

    // —— 油田 ——
    /** 油田的性子：石蜡基（宾夕法尼亚）、含硫重质（墨西哥湾）、富气（气顶大，超压）。 */
    public enum Character { PARAFFINIC, SOUR_HEAVY, GAS_RICH }

    /**
     * 一处油田。成分是每 mol 原油液相里的摩尔分数；伴生气按每 mol 液相带多少 mol 气给。
     *
     * @param gradientAtm 地层压力梯度，atm/格。正常静水是 0.0968；气顶把梯度顶高。
     * @param brineFraction 采出液里地层水（盐水）的体积分数。
     */
    public record Field(Character character, double gradientAtm, double gasPerMol, double sulfurFraction,
            double brineFraction) {

        /** 一份液相原油（不含盐水）：mol 总数 = moles。 */
        public Mixture crude(double moles, double temperatureK) {
            Mixture oil = Mixture.empty(temperatureK);
            for (var cut : cuts().asMap().entrySet()) {
                oil = oil.plus(cut.getKey(), cut.getValue() * moles);
            }
            return oil;
        }

        /** 液相的切分，总和为 1 mol。各段比例按性子变。 */
        public Mixture cuts() {
            Mixture base = Mixture.empty(Heat.AMBIENT_K);
            double heavy = character == Character.SOUR_HEAVY ? 1.6 : 1.0;
            double light = character == Character.GAS_RICH ? 1.3 : 1.0;
            base = base.plus(Oils.OCTANE, 0.24 * light);
            base = base.plus(Oils.DODECANE, 0.20);
            base = base.plus(Oils.HEXADECANE, 0.22);
            base = base.plus(PetroleumSubstances.ICOSANE, 0.14 * heavy);
            base = base.plus(PetroleumSubstances.PENTACOSANE, 0.08 * heavy);
            base = base.plus(PetroleumSubstances.BITUMEN, 0.05 * heavy);
            base = base.plus(PetroleumSubstances.BENZOTHIOPHENE, sulfurFraction);
            return base.scaled(1 / base.totalMoles());
        }

        /** 一份伴生气：每 mol 液相带 gasPerMol mol 气，按甲烷 6 : 乙烷 2 : 丙烷 1.5 : 丁烷 0.5 分。 */
        public Mixture gas(double liquidMoles, double temperatureK) {
            double total = gasPerMol * liquidMoles;
            Mixture gas = Mixture.empty(temperatureK);
            gas = gas.plus(PetroleumSubstances.METHANE, total * 0.60);
            gas = gas.plus(PetroleumSubstances.ETHANE, total * 0.20);
            gas = gas.plus(PetroleumSubstances.PROPANE, total * 0.15);
            gas = gas.plus(PetroleumSubstances.BUTANE, total * 0.05);
            if (character == Character.SOUR_HEAVY) {
                gas = gas.plus(PetroleumSubstances.HYDROGEN_SULFIDE, total * 0.04);
            }
            return gas;
        }
    }

    // 三种性子的地层压力梯度，atm/格（供 field 和查看器条目共用，不抄两遍）
    public static final double PARAFFINIC_GRADIENT = 0.105;
    public static final double SOUR_GRADIENT = 0.100;
    public static final double GAS_GRADIENT = 0.130;

    /** 这种性子的井要压住的泥浆比重。 */
    public static double holdingDensity(Character character) {
        double gradient = switch (character) {
            case PARAFFINIC -> PARAFFINIC_GRADIENT;
            case SOUR_HEAVY -> SOUR_GRADIENT;
            case GAS_RICH -> GAS_GRADIENT;
        };
        return gradient / MUD_ATM_PER_BLOCK;
    }

    /** 油田按 256 格一片定性子：同一片里的井见到同一种油。确定性：只看种子和片的坐标。 */
    public static Field field(long worldSeed, int blockX, int blockZ) {
        Random random = new Random(worldSeed ^ (long) Math.floorDiv(blockX, 256) * 341873128712L
                ^ (long) Math.floorDiv(blockZ, 256) * 132897987541L);
        Character character = Character.values()[random.nextInt(Character.values().length)];
        return switch (character) {
            // 正常压力略超静水；清黏土浆（比重 ~1.15）压得住。
            case PARAFFINIC -> new Field(character, PARAFFINIC_GRADIENT, 0.5, 0.004, 0.15 + 0.1 * random.nextDouble());
            // 重质含硫：压力正常，但硫高、沥青多。
            case SOUR_HEAVY -> new Field(character, SOUR_GRADIENT, 0.3, 0.030, 0.25 + 0.1 * random.nextDouble());
            // 气顶超压：要加重晶石的重泥浆（比重 ≥ 1.35）。
            case GAS_RICH -> new Field(character, GAS_GRADIENT, 1.2, 0.004, 0.10 + 0.1 * random.nextDouble());
        };
    }

    // —— 采出 ——
    /** 一块含油砂岩折合的原油液相，mol（约一桶半油；少而大，一处油藏够一个时代用）。 */
    public static final double OIL_MOL_PER_BLOCK = 28;
    /** 自喷产量，mB/s（满压时）；随采出衰减，衰竭后要磕头机。 */
    public static final double FLOW_MB_PER_SECOND = 25;
    /** 地层压力剩这个比例以下就不再自喷。 */
    public static final double FLOW_DIES_AT = 0.35;
    /** 磕头机的产量，mB/s。 */
    public static final double PUMP_MB_PER_SECOND = 10;
    /** 井喷每秒喷出的液相，mB——失控的 Spindletop 一天十万桶，这里取自喷的四倍。 */
    public static final double BLOWOUT_MB_PER_SECOND = 100;
    /** 井喷见明火的半径。 */
    public static final int IGNITION_RADIUS = 3;

    /** 自喷产量：压力随采空线性掉。 */
    public static double flowMbPerSecond(double extractedFraction) {
        double pressure = 1 - extractedFraction;
        return pressure <= FLOW_DIES_AT ? 0 : FLOW_MB_PER_SECOND * pressure;
    }

    /** 液相原油的体积，mB/mol（按各组分密度折算）。 */
    public static double crudeMbPerMol(Field field) {
        return Oils.volumeMb(field.cuts());
    }

    // —— 分离 ——
    /** 分离器的处理量，mB/s。 */
    public static final double SEPARATOR_MB_PER_SECOND = 100;

    /**
     * 井口分离：进来的采出液分成气（溶解气全闪蒸出来）、油层（油组分）、水层（盐水带悬浮物）。
     */
    public record Separated(Mixture gas, Mixture oil, Solution brine) {}

    public static Separated separate(Solution produced) {
        Mixture gas = Mixture.empty(produced.temperatureK());
        Mixture oil = Mixture.empty(produced.temperatureK());
        for (var entry : produced.solutes().asMap().entrySet()) {
            Substance substance = entry.getKey();
            if (substance.phaseAt(Math.max(produced.temperatureK(), Heat.AMBIENT_K)) == Substance.Phase.GAS) {
                gas = gas.plus(substance, entry.getValue());
            } else if (Oils.isOil(substance)) {
                oil = oil.plus(substance, entry.getValue());
            }
        }
        Mixture flashed = gas;
        Mixture skimmed = oil;
        Mixture salts = produced.solutes().filter(substance -> !flashed.contains(substance) && !skimmed.contains(substance));
        Solution brine = Solution.of(produced.waterMb(), salts, produced.suspended(), produced.temperatureK());
        return new Separated(gas, oil, brine);
    }

    // —— 用处 ——
    /** 煤油灯的油箱，mB；一次加一罐（250 mB），亮一整夜不止。 */
    public static final double LAMP_TANK_MB = 250;
    /** 煤油灯每分钟烧的煤油（真实的平芯灯约 25 mL/h；这里取快一点，让灯要人照看）。 */
    public static final double LAMP_MB_PER_MINUTE = 1.0;
    /** 煤油里的硫超过这个质量分数就冒黑烟熏玻璃罩：灯光降到 10，并放二氧化硫。 */
    public static final double LAMP_SULFUR_LIMIT = 0.005;
    /** 煤油取暖炉每分钟烧的油。 */
    public static final double HEATER_MB_PER_MINUTE = 4.0;
    /** 煤油炉烧到的温度：火焰约 1200 K，锅底拿到的少些——够蒸发、蒸馏，不够烧陶。 */
    public static final double HEATER_K = 900;

    /** 一罐润滑油给油壶装的次数（油壶一壶 250 mB，一次注一个轴承）。 */
    public static final int OIL_CAN_USES = 16;
    /** 注过油的轴承和齿轮损耗减半：滑动轴承从边界润滑到油膜润滑，摩擦系数差好几倍，传动件上折半。 */
    public static final double OILED_LOSS_FACTOR = 0.5;
    /** 一次注油管一个游戏日。 */
    public static final long OILED_TICKS = 24000;

    /** 燃油喷嘴每秒喂给锅炉的油，mB。 */
    public static final double BURNER_MB_PER_SECOND = 2.0;

    /** 煤油段的质量分数里硫的占比：拿一份溶液判断灯烧不烧得干净。 */
    public static double sulfurMassFraction(Mixture oil) {
        double mass = oil.totalMass();
        if (mass <= 0) return 0;
        return oil.amountOf(PetroleumSubstances.BENZOTHIOPHENE) * PetroleumSubstances.BENZOTHIOPHENE.molarMass() / mass;
    }

    /** 这份油算不算点灯的煤油：以煤油段为主，硫不超标。 */
    public static boolean lampKerosene(Mixture oil) {
        if (oil.isEmpty()) return false;
        return oil.amountOf(Oils.DODECANE) / oil.totalMoles() >= 0.8
                && sulfurMassFraction(oil) <= LAMP_SULFUR_LIMIT;
    }

    /** 煤油为主但硫超标：点得着，冒烟。 */
    public static boolean sourKerosene(Mixture oil) {
        return !oil.isEmpty() && oil.amountOf(Oils.DODECANE) / oil.totalMoles() >= 0.8 && !lampKerosene(oil);
    }

    /** 这份油算不算润滑油：润滑油段为主。 */
    public static boolean lubricant(Mixture oil) {
        return !oil.isEmpty() && oil.amountOf(PetroleumSubstances.ICOSANE) / oil.totalMoles() >= 0.6;
    }

    private PetroleumRules() {}
}
