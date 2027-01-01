package com.trtr.process;

/**
 * 机械动力的数值规则（docs/018 动力源、负载；docs/013 水力）。纯数值，不依赖 Minecraft。
 * 这里的功率都是额定转速下的；轴、齿轮、皮带和额定转速在 {@link Shafting}，结算在 com.trtr.network.PowerSettlement。
 */
public final class MechanicalPower {
    // —— 动力源（W）——
    public static final double CRANK_WATTS = Muscle.CRANKING;
    public static final double UNDERSHOT_WATTS = 400;
    public static final double OVERSHOT_WATTS_PER_HEAD = 400;
    /** 上击水轮最多利用 4 格落差，即 1600 W。 */
    public static final int OVERSHOT_MAX_HEAD = 4;
    /** 流量 = 引水槽上游 16 格内的水源方块数，封顶 8。 */
    public static final int FLOW_CAP = 8;
    public static final int FLOW_SEARCH = 16;
    public static final double WINDMILL_MAX_WATTS = 1200;

    // —— 负载（W）与产能 ——
    public static final double GRAVITY = 9.81;
    /**
     * 皮囊压足一程的功。小坩埚炉每分钟吹两三百升，压头按一千帕，风里约 5 W；皮褶、进气口的漏和抬起上板吃掉大半，
     * 压的人要出 15 W 左右，一程管五秒。手压、脚踩、凸轮顶，一样多的风费一样多的功。
     */
    public static final double BELLOWS_STROKE_JOULES = 75;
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
    public static final double PUMP_WATTS_PER_STAGE = 200;
    public static final int PUMP_STAGE_BLOCKS = 8;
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

    /** 下击水轮：轮底浸在流水里就是 400 W；封冻为零。 */
    public static double undershot(boolean inFlowingWater, boolean frozen) {
        return inFlowingWater && !frozen ? UNDERSHOT_WATTS : 0;
    }

    /** 上击水轮：每格落差 400 W，最多 4 格；再乘 流量 ÷ 8；封冻为零。 */
    public static double overshot(int headBlocks, int flow, boolean frozen) {
        if (frozen || headBlocks <= 0 || flow <= 0) return 0;
        int head = Math.min(headBlocks, OVERSHOT_MAX_HEAD);
        return OVERSHOT_WATTS_PER_HEAD * head * Math.min(flow, FLOW_CAP) / FLOW_CAP;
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

    /** 链泵：每 8 格扬程 200 W（不足 8 格按 8 格）。 */
    public static double pump(int headBlocks) {
        return headBlocks <= 0 ? 0 : PUMP_WATTS_PER_STAGE * stages(headBlocks, PUMP_STAGE_BLOCKS);
    }

    /** 提升机：把 kg 重的一件提上 heightBlocks 格，按重量乘高度算功。 */
    public static double hoist(int heightBlocks, double kg) {
        return Math.max(0, heightBlocks) * (HOIST_BUCKET_KG + kg) * 9.81 / HOIST_SECONDS / HOIST_EFFICIENCY;
    }

    private static int stages(int blocks, int perStage) {
        return (blocks + perStage - 1) / perStage;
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
