package com.trtr.process;

import com.trtr.chem.AlloySteel;
import com.trtr.chem.CopperAlloy;
import com.trtr.chem.Element;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;

/**
 * 东西怎么用坏，只有这一处算（docs/018 磨损与检修）。一个会损耗的部位有一份还能失去的料，失去到头就报废；
 * 失去得多快由它此刻受的载荷、滑过的路、材料多硬、有没有油算出来，设备自己不另定寿命。
 *
 * <pre>
 * 滑动   轴瓦、活塞环、丝杠、电刷 磨去的体积 = k × 载荷 × 滑过的路 ÷ 硬度（Archard 1953），k 由油膜定
 * 啃料   颚板、钢球            磨去的重量跟着破碎用的功走（Bond 1963）
 * 炉衬   砖                    超过耐温的度数，和相克的渣
 * 电弧   触点                  拨一下烧掉一点
 * </pre>
 *
 * 坩埚按受过几次急冷急热算（{@link Crucible}），容器按壁材和里面的液体怎么反应算（{@link Corrosion}），锅炉结的是水垢，那是多出来的不是磨掉的。
 * 机器的寿命按世界的钟算，和电灯一样：一天二十分钟，跑一秒顶真机跑 {@link #CLOCK} 秒。
 */
public final class Wear {
    /** 玩家的一秒合世界里的多少秒。 */
    public static final double CLOCK = 3600 / MedicineRules.SECONDS_PER_HOUR;

    // ---- 多硬

    /** 纯铜是 3 级，轴瓦的磨损都和它比。 */
    public static final double COPPER = CopperAlloy.BASE_HARDNESS;

    /**
     * 本模组的硬度一级差一倍，换成压痕硬度：退火的铜 3 级约 1 GPa，淬火的工具钢 6 级约 8 GPa。
     */
    public static double pascals(double hardness) {
        return 1e9 * Math.pow(2, hardness - 3);
    }

    /** 工程陶瓷（氧化铝、碳化硅）：共价/离子键，压痕硬度远高于钢。 */
    public static boolean ceramic(Mixture material) {
        double total = material.totalMass();
        if (total <= 0) return false;
        double alumina = material.amountOf(com.trtr.chem.ElectricSubstances.ALUMINA) * com.trtr.chem.ElectricSubstances.ALUMINA.molarMass();
        double sic = material.amountOf(com.trtr.chem.LateChemSubstances.SILICON_CARBIDE) * com.trtr.chem.LateChemSubstances.SILICON_CARBIDE.molarMass();
        return alumina + sic >= 0.5 * total;
    }

    /** 这份材料此刻多硬，级。工程陶瓷（碳化硅 7.5 级 ≈ 23 GPa、氧化铝 7.0 级 ≈ 16 GPa）、铜合金、生铁、钢各按各的公式。 */
    public static double hardness(Mixture metal) {
        if (ceramic(metal)) {
            double total = metal.totalMass();
            double sic = metal.amountOf(com.trtr.chem.LateChemSubstances.SILICON_CARBIDE) * com.trtr.chem.LateChemSubstances.SILICON_CARBIDE.molarMass();
            return total > 0 && sic >= 0.5 * total ? 7.5 : 7.0;
        }
        if (metal.weightPercent(Element.FE) < 50) return CopperAlloy.hardness(metal, 0);
        return IronProperties.carbonPercent(metal) >= JawPlates.CAST_IRON_CARBON ? CastIron.HARDNESS
                : AlloySteel.hardness(metal, IronProperties.Treatment.NONE, 0);
    }

    // ---- 滑动

    /**
     * Archard 的 k，量级取 Rabinowicz《Friction and Wear of Materials》里不同金属配对的表：干磨 1e-4，抹了油脂的 1e-6，
     * 油膜撑得开的 1e-7。
     */
    public static final double DRY = 1e-4, GREASED = 1e-6, FLOODED = 1e-7;
    /** 摩擦系数：干的、抹油脂的、有油膜的。 */
    public static final double DRY_FRICTION = 0.25, GREASED_FRICTION = 0.08, FLOODED_FRICTION = 0.04;
    /** 瓦热到这里就软了：巴氏合金一百八十度往上抹掉，橡木到两百度也焦了。 */
    public static final double SOFTENS_K = 450;
    /** 软了的瓦磨得快几倍。 */
    private static final double SOFTENED = 4;
    /** 摩擦的热从轴承座散出去：外壳比瓦面大二十倍，每平方米每度带走 15 W。好好的轴承满载也就比屋里热四五十度。 */
    private static final double COOLING = 300;

    /** 油膜断了几成（0 是好好的，1 是全干）时的 k。断得越多，两边的金属碰得越多，按数量级走。 */
    public static double coefficient(boolean flooded, double dryness) {
        double film = flooded ? FLOODED : GREASED;
        return film * Math.pow(DRY / film, clamp(dryness));
    }

    public static double friction(boolean flooded, double dryness) {
        double film = flooded ? FLOODED_FRICTION : GREASED_FRICTION;
        return film + (DRY_FRICTION - film) * clamp(dryness);
    }

    /** 比压 pascals、每秒滑 speed 米的一副瓦，转久了比周围热几度。 */
    public static double warming(double friction, double pascals, double speed) {
        return friction * pascals * speed / COOLING;
    }

    /**
     * 玩家的一秒里磨掉多厚，米。
     *
     * @param k       {@link #coefficient}
     * @param gpa     软的那一边的压痕硬度，Pa（{@link #pascals}）
     * @param pascals 比压
     * @param speed   滑动速度，m/s
     * @param kelvin  瓦的温度
     */
    public static double rubbed(double k, double gpa, double pascals, double speed, double kelvin) {
        return k * pascals * speed * CLOCK / gpa * (kelvin > SOFTENS_K ? SOFTENED : 1);
    }

    /** 电刷：弹簧把它压在换向器上，20 kPa；换向器的表面每秒走十米上下（额定转速时）；磨短两厘米半，弹簧就够不着了。 */
    private static final double BRUSH_PASCALS = 2e4, BRUSH_SPEED = 10, BRUSH_METRES = 0.025;
    /** 石墨的压痕硬度，Pa。 */
    private static final double GRAPHITE_PASCALS = 0.3e9;

    /**
     * 额定转速转一秒，电刷磨掉几成。铜丝扎的刷子是干铜蹭干铜，几个星期就磨完一副，1880 年代的电机房天天要修；
     * 1889 年起换成炭的，石墨自己就是油，k 和抹了油脂的金属一样，能用几千个钟头。
     */
    public static double brush(boolean carbon) {
        return (carbon ? rubbed(GREASED, GRAPHITE_PASCALS, BRUSH_PASCALS, BRUSH_SPEED, 300)
                : rubbed(DRY, pascals(COPPER), BRUSH_PASCALS, BRUSH_SPEED, 300)) / BRUSH_METRES;
    }

    // ---- 啃料

    /**
     * 破碎机、磨机每用掉一度电，啃料的钢磨去多少公斤。Bond 1963 年由几百座厂子的账归纳：颚板 (Ai + 0.22) ÷ 11 磅每度，
     * 钢球 0.35 (Ai − 0.015)^0.33 磅每度；含石英的矿石磨蚀指数 Ai 约 0.45。
     */
    public static final double JAW_KG_PER_KWH = 0.028, BALL_KG_PER_KWH = 0.12;
    /** 热轧：一吨材磨掉一公斤上下的铸铁轧辊，轧一吨用八十度电。 */
    public static final double ROLL_KG_PER_KWH = 0.0125;
    /** 上面的数说的是这一级的钢；硬一级少磨一半。 */
    private static final double LINER_HARDNESS = 5;

    /** 啃一份料用 joules 焦，磨掉多少公斤钢。 */
    public static double ground(double kgPerKwh, double joules, double hardness) {
        return kgPerKwh * joules * CLOCK / 3.6e6 * Math.pow(2, LINER_HARDNESS - hardness);
    }

    /**
     * 刀刃在它该用的切削速度上撑多少秒：车间的老规矩，一把刀磨一次用一个班，八小时（泰勒的切削试验把它定得更短，
     * 换来切得更快）。高速钢切得快，撑的时间一样，所以一把刀出的活多。
     */
    public static final double EDGE_SECONDS = 8 * 3600 / CLOCK;

    // ---- 炉衬

    /** 相克的炉料每秒有百分之一碰得到砖，溶掉一样多的砖；每超过耐温一度，软下来淌走的也按这个数算。 */
    private static final double BRICK_RATE = 0.01;

    /** 一秒里炉衬少了多少，mol：overK 是超过砖的耐温多少度，attackMol 是炉里净多出来的、和它相克的酸或碱。 */
    public static double brick(double overK, double attackMol) {
        return BRICK_RATE * (Math.max(0, overK) + Math.max(0, attackMol));
    }

    // ---- 电弧

    /**
     * 继电器拨一下，触点的银烧掉许可的几分之几。为了好玩定的数：周期十秒一天到晚地跑，大约八小时换一次。
     * 真机的触点确实是这样消耗的（电寿命常在十万次上下），只是慢得多。
     */
    public static final double PER_SWITCHING = 1.0 / 6000;

    static double clamp(double share) {
        return Math.max(0, Math.min(1, share));
    }

    private Wear() {}
}
