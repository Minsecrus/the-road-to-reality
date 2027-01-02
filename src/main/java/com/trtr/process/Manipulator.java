package com.trtr.process;

/**
 * 教一遍、照着做一遍的机械手（Unimate，1961）：底座转，大臂俯仰，伸缩杆进出，末端换夹具。液压推着走，力气大，不知道轻重，也看不见。
 *
 * <p>姿态用转角、俯仰和臂长记。走一趟分三段：先收臂放平，再转身，再伸出去，所以转身那一圈和伸出去那条线上都不能有东西。
 * 服务端算到哪里、客户端画到哪里，用的是同一条 {@link #along}。
 */
public final class Manipulator {
    /** 伸到底有多远，格。早年的液压机械手从转轴到夹具两米多；厂家的表没有查到，按这个量级取。 */
    public static final double REACH = 2.75;
    /** 收到底还有这么长，格。转轴的肩膀离地多高，格。 */
    public static final double RETRACTED = 1.0, PIVOT = 1.25;
    /** 转身多快，弧度每秒；伸缩多快，米每秒。也是按同一代机器的量级取的，没有查到原表。 */
    private static final double TURN = Math.toRadians(110), OUT = 0.76;
    /** 夹紧、松开、到位停稳要这么久，s。 */
    private static final double SETTLES = 0.5;
    /** 满速时臂端带得动这么重，kg；再重就得慢下来，不然停不住。 */
    private static final double BRISK_KG = 34;
    /** 油泵一直转着的功率，走动时另加的，W。一千六百公斤的机器，动起来多半在推自己。 */
    public static final double PUMP_WATTS = 1500, MOVING_WATTS = 3000;

    private static final double G = 9.81;

    /** 末端换的三种夹具。 */
    public enum Grip {
        /** 两片钢爪，油缸夹着：两千牛的力，钢对钢摩擦系数 0.15，两面，留一倍余量。多烫都夹得住。 */
        JAWS(2 * 0.15 * 2000 / 2 / G, 1500),
        /** 一只十五厘米的丁腈胶吸盘，真空六成：加速度大的留四倍余量（吸盘厂家的选型手册）。八十度以上胶就坏了。 */
        SUCTION(Math.PI * 0.075 * 0.075 * 60_000 / 4 / G, 353),
        /** 一只十五厘米的电磁铁，隔着氧化皮只有半个特斯拉：B²/2μ₀ 乘面积，留三倍余量。过了居里点就吸不住。 */
        MAGNET(0.25 / (2 * 4e-7 * Math.PI) * Math.PI * 0.075 * 0.075 / 3 / G, ForgeHeat.CURIE_K);

        /** 提得起多少千克；最烫多少 K。 */
        public final double kg, hottest;

        Grip(double kg, double hottest) {
            this.kg = kg;
            this.hottest = hottest;
        }

        /** 停了电还抓着：爪子的油缸锁着，吸盘漏气，磁铁没磁。 */
        public boolean holdsWithoutPower() {
            return this == JAWS;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * 一个姿态。
     *
     * @param yaw    转到哪边，弧度；0 朝南（+z），往东为正
     * @param pitch  抬起多少，弧度
     * @param length 从肩膀到夹具多长，格
     */
    public record Pose(double yaw, double pitch, double length) {
        public static final Pose REST = new Pose(0, 0, RETRACTED);

        /** 夹具在哪里，从肩膀算，格。 */
        public double[] tip(double share) {
            double flat = Math.cos(pitch) * length * share;
            return new double[] {Math.sin(yaw) * flat, Math.sin(pitch) * length * share, Math.cos(yaw) * flat};
        }
    }

    /** 够到从肩膀算 (x, y, z) 那一点的姿态。 */
    public static Pose to(double x, double y, double z) {
        double flat = Math.hypot(x, z);
        return new Pose(Math.atan2(x, z), Math.atan2(y, flat), Math.hypot(flat, y));
    }

    public static boolean reaches(Pose pose) {
        return pose.length <= REACH;
    }

    private static double turned(double from, double to) {
        return Math.IEEEremainder(to - from, 2 * Math.PI);
    }

    private static double[] legs(Pose from, Pose to) {
        double turn = Math.abs(turned(from.yaw, to.yaw));
        if (turn < 1e-6 && Math.abs(from.pitch - to.pitch) < 1e-6) return new double[] {0, 0, Math.abs(from.length - to.length) / OUT};
        return new double[] {Math.abs(from.length - RETRACTED) / OUT, turn / TURN, Math.abs(to.length - RETRACTED) / OUT};
    }

    /** 提着 kg 走这一趟要几秒。 */
    public static double seconds(Pose from, Pose to, double kg) {
        double[] legs = legs(from, to);
        return SETTLES + (legs[0] + legs[1] + legs[2]) * Math.max(1, kg / BRISK_KG);
    }

    /** 走到 share（0～1）时的姿态。 */
    public static Pose along(Pose from, Pose to, double share) {
        double[] legs = legs(from, to);
        double total = legs[0] + legs[1] + legs[2], s = Math.clamp(share, 0, 1) * total;
        if (total <= 0) return to;
        if (legs[0] + legs[1] == 0) return new Pose(to.yaw, to.pitch, from.length + (to.length - from.length) * s / legs[2]);
        if (s < legs[0]) {
            double k = s / legs[0];
            return new Pose(from.yaw, from.pitch * (1 - k), from.length + (RETRACTED - from.length) * k);
        }
        if (s < legs[0] + legs[1]) return new Pose(from.yaw + turned(from.yaw, to.yaw) * (s - legs[0]) / legs[1], 0, RETRACTED);
        double k = legs[2] <= 0 ? 1 : (s - legs[0] - legs[1]) / legs[2];
        return new Pose(to.yaw, to.pitch * k, RETRACTED + (to.length - RETRACTED) * k);
    }

    /** 走到 share 时在哪一段：0 正从原处收回来，1 在转身，2 正伸向下一处。 */
    public static int leg(Pose from, Pose to, double share) {
        double[] legs = legs(from, to);
        double s = share * (legs[0] + legs[1] + legs[2]);
        return s < legs[0] ? 0 : s < legs[0] + legs[1] ? 1 : 2;
    }

    private Manipulator() {}
}
