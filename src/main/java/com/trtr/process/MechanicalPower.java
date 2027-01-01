package com.trtr.process;

/**
 * 机械动力的数值规则（docs/018 动力源、负载；docs/013 水力）。纯数值，不依赖 Minecraft。
 * 这里的功率都是额定转速下的；轴、齿轮、皮带和额定转速在 {@link Shafting}，结算在 com.trtr.network.PowerSettlement。
 */
public final class MechanicalPower {
    // —— 动力源（W）——
    public static final double CRANK_WATTS = Muscle.CRANKING;
    // 水轮的出力 = 流量 × 落差，见 WaterScale。
    public static final double WINDMILL_MAX_WATTS = 1200;

    // —— 负载（W）与产能 ——
    public static final double GRAVITY = 9.81;
    /** 常温常压下一 mol 空气的体积，m³。 */
    public static final double AIR_M3_PER_MOL = 0.0241;
    /**
     * 皮囊压足一程的功：一程的风（{@link FurnaceModel#STROKE_MOL}）乘一千帕的压头，皮褶、进气口的漏和抬起上板再吃掉三成。
     * 五秒一程合七十多瓦，正是一个人一天到晚出得了的力。手压、脚踩、凸轮顶，一样多的风费一样多的功。
     */
    public static final double BELLOWS_STROKE_JOULES = FurnaceModel.STROKE_MOL * AIR_M3_PER_MOL * 1000 / 0.7;
    /** 松开以后配重把皮囊拉开有多快，m/s²：张足三十厘米约半秒，再快皮褶要兜风。 */
    public static final double BELLOWS_RETURN = 2;
    /** 锤头，公斤。水力长柄锤的锤头五十到三百公斤。木匠刻的凸轮轴一圈两锤、每分钟三十转，正好一秒一锤、三百瓦。 */
    public static final double TRIP_HAMMER_KG = 102;
    /** 顶足了落下来，抵手锤几锤。 */
    public static final double TRIP_HAMMER_FORCE = 2;
    /** 一根捣杆连铁头，公斤：康沃尔的捣矿机用三百磅上下的。一圈两下、每分钟三十转是四百瓦，四下碎一块矿。 */
    public static final double STAMP_KG = 136;
    public static final double STAMP_MILL_SECONDS = 4;
    public static final double MILLSTONE_WATTS = 300;
    public static final double MILLSTONE_SECONDS = 4;
    public static final double SAW_WATTS = 300;
    public static final double SAW_SECONDS = 6;
    /** 水力锯一根原木出 6 块板，手工 4 块。 */
    public static final int SAW_PLANKS = 6;
    public static final int HAND_PLANKS = 4;
    /** 老式活塞泵、链泵：轴上的功有六成进到水里；填料、活塞环和链条的摩擦另算，空转也有。 */
    public static final double PUMP_EFFICIENCY = 0.6;
    public static final double PUMP_FRICTION_WATTS = 20;
    public static final int PUMP_MB_PER_SECOND = 100;
    public static final double HOIST_SECONDS = 2;
    /** 吊斗和那一截没配重的绳，kg；绳轮和导轨吃掉三成。一件一公斤多的货提十米，约 300 W。 */
    public static final double HOIST_BUCKET_KG = 3;
    public static final double HOIST_EFFICIENCY = 0.7;
    /** 带式输送机（docs/018）：每 16 格一段 100 W，每秒 1 件。 */
    public static final double CONVEYOR_WATTS_PER_STAGE = 100;
    public static final int CONVEYOR_STAGE_BLOCKS = 16;
    public static final double CONVEYOR_SECONDS = 1;

    /** 输送机走 lengthBlocks 格要的功率。 */
    public static double conveyor(int lengthBlocks) {
        return CONVEYOR_WATTS_PER_STAGE * Math.max(1, (lengthBlocks + CONVEYOR_STAGE_BLOCKS - 1) / CONVEYOR_STAGE_BLOCKS);
    }

    // —— 人与牲畜 ——
    /** 摇一秒曲柄、压一下踩一下风箱，累多少（疲劳值）。踩一脚送的风和手压一下一样多，腿的效率高，人就省些力气。 */
    public static final float CRANK_EXHAUSTION_PER_SECOND = Muscle.exhaustion(CRANK_WATTS, Muscle.Limb.ARMS);
    public static final float BELLOWS_HAND_EXHAUSTION = Muscle.exhaustion(BELLOWS_STROKE_JOULES, Muscle.Limb.ARMS);
    public static final float BELLOWS_TREADLE_EXHAUSTION = Muscle.exhaustion(BELLOWS_STROKE_JOULES, Muscle.Limb.LEGS);
    /** 一份小麦让一头牛干活的秒数；干草块是 9 份。力气大的牲口吃得也多。 */
    public static final int FODDER_SECONDS_PER_WHEAT = 300;
    public static final int FODDER_CAPACITY_SECONDS = 9 * FODDER_SECONDS_PER_WHEAT * 2;

    public enum Weather {
        CLEAR(0.5), RAIN(0.8), THUNDER(1.0);

        private final double wind;

        Weather(double wind) {
            this.wind = wind;
        }

        public double wind() {
            return wind;
        }
    }

    /** 高度系数：海平面（Y 63）0.4，高 64 格到顶；低处不低于 0.2（风车停转靠"不开阔"，不靠海拔）。 */
    public static double heightFactor(int y) {
        return Math.max(0.2, Math.min(1, 0.4 + 0.6 * (y - 63) / 64.0));
    }

    /**
     * 风车：0～1200 W。
     *
     * @param openness 开阔程度 0～1（周围无遮挡的比例；看不到天为 0）
     * @param gust     阵风 0～1，随时间缓慢起伏
     */
    public static double windmill(int y, Weather weather, double openness, double gust) {
        double clampedGust = Math.max(0, Math.min(1, gust));
        double clampedOpen = Math.max(0, Math.min(1, openness));
        return WINDMILL_MAX_WATTS * heightFactor(y) * weather.wind() * clampedOpen * (0.6 + 0.4 * clampedGust);
    }

    /** 一台泵每秒把 {@link #PUMP_MB_PER_SECOND} 提 headBlocks 格要的功率：8 格约 200 W，越高越费，矮的人手也摇得动。 */
    public static double pump(double headBlocks) {
        return headBlocks <= 0 ? 0 : PUMP_FRICTION_WATTS + WaterScale.watts(PUMP_MB_PER_SECOND, headBlocks) / PUMP_EFFICIENCY;
    }

    /** 提升机：把 kg 重的一件提上 heightBlocks 格，按重量乘高度算功。 */
    public static double hoist(int heightBlocks, double kg) {
        return Math.max(0, heightBlocks) * (HOIST_BUCKET_KG + kg) * 9.81 / HOIST_SECONDS / HOIST_EFFICIENCY;
    }

    /**
     * 一台按周期出活的机器以额定转速的 ratio 倍干一秒：进度加 ratio，满一个周期出一件。
     * 返回 {新进度, 完成件数}。
     */
    public static double[] advance(double progress, double ratio, double periodSeconds) {
        double total = progress + ratio;
        int done = (int) Math.floor(total / periodSeconds + 1e-9);
        return new double[] {Math.max(0, total - done * periodSeconds), done};
    }

    private MechanicalPower() {}
}
