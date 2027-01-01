package com.trtr.process;

import java.util.Map;

/**
 * 井下渗水的规则（docs/019「排水」、docs/058 地下水）：低于地下水位的岩面，每秒渗出来的水同它在水位下多深成正比（Darcy 定律）。
 */
public final class MineWater {
    /**
     * 一个岩面在水位下每深一米，每秒渗进来多少，mB。裂隙岩石的渗透系数取 7×10⁻⁷ m/s，水位要隔十来米才降得下来
     * （Freeze、Cherry 表 2.2 的中间值）：三十二格深处一面一分钟 10 mB。
     */
    public static final double ROCK_FACE = WaterScale.mbPerSecond(7e-7 / 10);
    /** 含水层（砂岩、砾岩、溶蚀的石灰岩）透水好，是普通裂隙岩的三倍；隔水层（页岩、板岩、黏土）只有四分之一。 */
    public static final double AQUIFER_FACTOR = 3.0;
    public static final double AQUITARD_FACTOR = 0.25;
    /** 离天然地面这么多格以内，石头是风化松动的，土是松的。 */
    public static final int WEATHERED = 12;
    /**
     * 浅处的一面土石：谷地里的土，和山坡上风化的石头。水位离得近，降得快，所以比深处大得多。
     * 为玩法选的数：按壤土该再大几倍，那样随便挖一口井筒就要淹，这里取的是砌得马虎的井壁那么多。
     */
    public static final double LOOSE_FACE = 0.08, WEATHERED_FACE = 0.02;
    /** 砂和砾石：挖井要找的就是它。 */
    public static final double SAND_FACE = 5 * LOOSE_FACE;
    public static final int BUCKET_MB = 1000;

    // —— 螺旋泵、活塞泵组、斜井绞车、压缩空气、溶采与弗拉施法 ——
    /** 阿基米德螺旋：每级 8 格，一台只管一级。 */
    public static final int SCREW_STAGE_BLOCKS = 8;
    /** 活塞泵组：泵杆一路接下去，多级接力，最深这么多格；每秒的水量是链泵的两倍。 */
    public static final int PISTON_MAX_DEPTH = 128;
    public static final double PISTON_MB_PER_SECOND = 200;

    /** 活塞泵组的功率：和链泵一个算法，水多一倍。 */
    public static double pistonWatts(double head) {
        return MechanicalPower.pump(head) * PISTON_MB_PER_SECOND / MechanicalPower.PUMP_MB_PER_SECOND;
    }

    /**
     * 缸不圆 form 微米，提 head 格高的水还剩几成没从活塞边上漏回去。水压把皮碗撑开贴在缸壁上，跟得上一毫米；
     * 再宽的缝，水照 √(2gh) 冲下去（缝口收缩，打六折）。
     */
    public static double pistonKept(double form, int head) {
        return Fits.kept(form, 1000, 0.6 * 1000 * Math.sqrt(2 * 9.81 * Math.max(1, head)), PISTON_MB_PER_SECOND / 1000);
    }

    /** 斜井绞车一次拉一辆车，最远这么多格；功率同提升机（每 10 格高差 300 W）。 */
    public static final int INCLINE_REACH = 32;
    /** 斜井绞车的绳速，m/s：早年的矿山斜坡每秒一两米，绳鼓半径三十厘米、每分钟三十转正是这个数。 */
    public static final double INCLINE_SPEED = 1;
    /** 绳鼓、天轮和绳子自己吃掉两成。 */
    public static final double DRUM_EFFICIENCY = 0.8;
    /** 车轮在木轨、铁轨上滚的阻力，占重量的百分之二。 */
    private static final double ROLLING = 0.02;

    /** 绳子拉着 kg 重的车要多大劲，N；斜坡是四十五度的。 */
    public static double ropePull(double kg, boolean slope) {
        return kg * 9.81 * (slope ? Math.sqrt(0.5) * (1 + ROLLING) : ROLLING);
    }

    /** 空压机：4 kW 每秒压 0.5 mol（约 7 atm，8 kJ/mol）；一只储气罐 200 mol（018 钢瓶）。 */
    public static final double AIR_COMPRESSOR_WATTS = 4000;
    public static final double AIR_MOL_PER_SECOND = 0.5;
    /**
     * 缸不圆 form 微米，压进罐里的气还剩几成。铁环跟得上零点一毫米；八个大气压的空气从缝里漏，每平方米每秒约 66 kmol，
     * 一圈里只有压到头的那十分之一时间顶着这么高的压力。
     */
    public static double compressorKept(double form) {
        return Fits.kept(form, 100, 66_000 * 0.1, AIR_MOL_PER_SECOND);
    }

    public static final double AIR_RECEIVER_MOL = 200;
    /** 风钻的风管够得着的距离。 */
    public static final int AIR_HOSE_BLOCKS = 16;

    /** 钻井：每 5 秒进一格，300 W，最深 64 格。 */
    public static final double WELL_SINK_WATTS = 300;
    public static final double WELL_SINK_SECONDS = 5;
    public static final int WELL_MAX_DEPTH = 64;
    /** 手打冲击钻：五下进一格。 */
    public static final double HAND_BORE_PER_STRIKE = 0.2;
    /** 手打和机打一格费一样多的功，摊到一下上。 */
    public static final double HAND_BORE_JOULES = WELL_SINK_WATTS * WELL_SINK_SECONDS * HAND_BORE_PER_STRIKE;
    /** 溶采：常温饱和卤水每桶水溶 6.16 mol NaCl（36 g/100 g）；一块岩盐 28 mol；每秒注 100 mB。 */
    public static final double BRINE_MOL_PER_BUCKET = 6.16;
    public static final double SALT_MOL_PER_BLOCK = 28;
    public static final double WELL_WATER_MB_PER_SECOND = 100;
    public static final double WELL_TANK_MB = 4000;
    /** 弗拉施法：每 mol 硫要 400 mB 过热水（每吨硫十来吨水）和 0.5 mol 压缩空气；锅炉表压不低于 3 atm；一块自然硫 10 mol；满产每秒 1.25 mol。 */
    public static final double FRASCH_WATER_MB_PER_MOL = 400;
    public static final double FRASCH_AIR_PER_MOL = 0.5;
    public static final double FRASCH_GAUGE_ATM = 3;
    public static final double SULFUR_MOL_PER_BLOCK = 10;
    public static final double FRASCH_MOL_PER_SECOND = 1.25;
    public static final double SULFUR_ITEM_MOL = 5;

    /**
     * 一座矿每秒渗进来多少。levels：高度 → {那一层采空了几格, 那一层的岩面每米水位差透过来多少}；
     * 水面以上的岩面按自己的深度算，淹在水里的按水面算；水面到了 table 就不再进水。
     */
    public static double inflow(Map<Integer, double[]> levels, double table, double water) {
        double total = 0;
        for (Map.Entry<Integer, double[]> level : levels.entrySet()) {
            total += level.getValue()[1] * Math.max(0, table - Math.max(level.getKey() + 0.5, water));
        }
        return total;
    }

    /** 没人抽水，水面从 from 涨到 to 要几秒；涨不到那么高是无穷大。 */
    public static double floodSeconds(Map<Integer, double[]> levels, double table, double from, double to) {
        double seconds = 0;
        for (double water = from; water < to - 1e-9;) {
            double next = Math.min(to, Math.floor(water + 1e-9) + 1);
            double[] level = levels.get((int) Math.floor(water + 1e-9));
            if (level != null && level[0] > 0) {
                double inflow = inflow(levels, table, (water + next) / 2);
                if (inflow <= 0) return Double.POSITIVE_INFINITY;
                seconds += level[0] * (next - water) * BUCKET_MB / inflow;
            }
            water = next;
        }
        return seconds;
    }

    /** 水要不要往外排：出水口（平硐口）不高于这一格，水自己流走。 */
    public static boolean drains(int cellY, int outletY) {
        return outletY <= cellY;
    }

    /** 每秒 inflow mB 的水提 head 格所需的功率，W（按链泵）。 */
    public static double pumpWatts(double inflow, double head) {
        if (inflow <= 0 || head <= 0) return 0;
        return inflow / MechanicalPower.PUMP_MB_PER_SECOND * MechanicalPower.pump(head);
    }

    private MineWater() {}
}
