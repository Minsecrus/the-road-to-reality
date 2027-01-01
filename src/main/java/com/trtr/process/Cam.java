package com.trtr.process;

import com.trtr.network.TorqueCurve;

/**
 * 凸轮轴上的一圈木凸块（docs/018 机械动力）：几块、多高、楔在哪个方位。每块转过来就把锤尾、捣杆、风箱板顶起一次，
 * 顶到头松开，让它自己落回去。一圈顶几次由块数定，一下多大由高度定，和邻居错开多少由方位定。
 *
 * <pre>
 * 凸块顶着走的角度   θ = 升程 ÷ 臂长
 * 留给它落回去的     (2π ÷ 块数 − θ) ÷ 转速
 * </pre>
 *
 * 轴太快、块太密，还没落到底又被顶起来：锤敲不着砧，风箱吸不满风。
 *
 * @param lobes 一圈几块凸块，1～{@link #MOST_LOBES}
 * @param lift  升程几档，1～{@link #LIFTS}，一档 {@link #STEP}
 * @param turn  楔在轴的第几个方位，0～{@link #PLACES}−1
 */
public record Cam(int lobes, int lift, int turn) {
    /** 卯眼开在轴的四面上，所以一圈最多四块。 */
    public static final int MOST_LOBES = 4;
    public static final int LIFTS = 3;
    /** 一档升程，米。 */
    public static final double STEP = 0.1;
    public static final double FULL_LIFT = LIFTS * STEP;
    /** 轴上刨出八个面，每转一个面错开八分之一圈。 */
    public static final int PLACES = 8;
    /** 凸块尖端划过的圆的半径，米：θ 弧度顶起 θ 乘它这么高。 */
    private static final double ARM = 0.35;
    /** 木匠做出来的样子：两块对着，顶足三十厘米。 */
    public static final Cam PLAIN = new Cam(2, LIFTS, 0);

    public Cam {
        lobes = Math.clamp(lobes, 1, MOST_LOBES);
        lift = Math.clamp(lift, 1, LIFTS);
        turn = Math.floorMod(turn, PLACES);
    }

    public Cam withNextLobes() {
        return new Cam(lobes % MOST_LOBES + 1, lift, turn);
    }

    public Cam withNextLift() {
        return new Cam(lobes, lift == 1 ? LIFTS : lift - 1, turn);
    }

    public Cam turnedOn() {
        return new Cam(lobes, lift, turn + 1);
    }

    /** 两次顶起之间转过的角度。 */
    private double pitch() {
        return 2 * Math.PI / lobes;
    }

    /** 升程，米。 */
    public double height() {
        return lift * STEP;
    }

    /**
     * 松开以后来得及落回去多高，米。
     *
     * @param returning 落回去的加速度，m/s²：锤头和捣杆是重力，风箱板靠配重拉
     */
    public double drop(double speed, double returning) {
        if (speed <= 0) return height();
        double seconds = Math.max(0, pitch() - height() / ARM) / speed;
        return Math.min(height(), 0.5 * returning * seconds * seconds);
    }

    /** 落得到底：锤头敲得着砧。 */
    public boolean lands(double speed, double returning) {
        return drop(speed, returning) >= height() - 1e-9;
    }

    /** 顶着 newtons 的重量转，平均到一圈里的扭矩。落不到底的，下一次也少顶一截。 */
    public TorqueCurve torque(double newtons, double returning) {
        return speed -> newtons * drop(speed, returning) / pitch();
    }

    /**
     * 轴从 from 转到 to（rad，不折回），站在轴周围 side 方位上的那根杆被顶了几次。
     * 同一圈凸块带着对面两根杆，它们自然一先一后。
     */
    public int lifts(double from, double to, double side) {
        double offset = turn * 2 * Math.PI / PLACES - side;
        return (int) Math.max(0, Math.floor((to + offset) / pitch()) - Math.floor((from + offset) / pitch()));
    }
}
