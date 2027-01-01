package com.trtr.process;

import com.trtr.process.SteamRules.Boiler;
import com.trtr.process.SteamRules.Engine;

/**
 * 蒸汽机的调速和锅炉的自动给水（docs/014 蒸汽）。纯数值。
 *
 * <pre>
 * 没有调速器   汽门开度是手定的（100%、75%、50%、25%）：
 *              停着时顶得出额定扭矩的两倍，越快汽越跟不上，两倍转速时没劲；开度小就按开度打折
 *              耗汽 = 满负荷耗汽 × 开度，不管带多少负载；负荷不到开度的 3/4，轴就转过 125%
 *              连续超速 60 秒，脱扣停车，要人去复位
 * 离心调速器   汽门跟着轴速走：转到额定转速开始关，快 0.5% 就全关。转速于是稳在额定上，耗汽 = 出的功
 * 大气式       靠喷水旋塞自己走冲程，没有汽门可调，不用调速器
 *
 * 给水泵       装在锅炉上，挨着水（水方块，或装着水的流体容器）。浮子：水位低于 50% 开泵，到 90% 停；
 *              每秒 10 mB；汽压要有额定的 5% 才打得进水，每 mB 用掉 2 kJ 的汽
 *              从水方块抽的是硬水；从容器抽的水溶了纯碱就是软水
 * </pre>
 */
public final class EngineGoverning {
    public static final double RACING_SPEED = 1.25;
    public static final int RACE_SECONDS = 60;
    /** 调速器的静差：空载比满载快这么多。瓦特的重球摆要差百分之几，十九世纪末加了弹簧的做得到百分之半，发电才用得上。 */
    public static final double DROOP = 0.005;
    /** 汽门、油门全关了还被轴带着转：活塞的摩擦、压气、鼓风反过来拖着轴，约额定扭矩的一成。 */
    public static final double DRAGGING = 0.1;
    /** 蒸汽机停着时汽缸里是满压的汽，顶得出额定扭矩的两倍。 */
    public static final double STEAM_STALL = 2;
    public static final double[] THROTTLES = {1.0, 0.75, 0.5, 0.25};

    public static final double FEED_ON_FRACTION = 0.5;
    public static final double FEED_OFF_FRACTION = 0.9;
    public static final double FEED_MB_PER_SECOND = 10;
    public static final double FEED_OVERSHOOT_FRACTION = 0.01;
    public static final double FEED_JOULES_PER_MB = 2000;
    public static final double FEED_MIN_PRESSURE_FRACTION = 0.05;

    /** 大气式没有汽门可调；其余的机器不装调速器就得手定汽门。 */
    public static boolean needsGovernor(Engine engine) {
        return engine != Engine.ATMOSPHERIC;
    }

    /** 手定汽门的下一档。 */
    public static double nextThrottle(double throttle) {
        for (int i = 0; i < THROTTLES.length; i++) {
            if (Math.abs(THROTTLES[i] - throttle) < 1e-6) return THROTTLES[(i + 1) % THROTTLES.length];
        }
        return THROTTLES[0];
    }

    /**
     * 机器此刻使得出的扭矩，占额定扭矩的比例；轴转得比调速器许的还快，就是负的。
     *
     * @param speed 转速比额定转速
     * @param stall 慢转时最多使得出额定的几倍
     */
    public static double torque(boolean governed, double throttle, double speed, double stall) {
        double full = Math.max(0, Math.min(stall, 2 - speed));
        return governed ? Math.max(-DRAGGING, Math.min(full, (1 + DROOP - speed) / DROOP)) : clamp(throttle) * full;
    }

    /**
     * 这一秒进了多少汽（多少油气），占满负荷的比例。调速器只放够用的；手定的汽门慢转时按冲程进，转起来以后就是门缝里过得去的那么多。
     *
     * @param torque 使出的扭矩占额定的比例
     */
    public static double steamFraction(boolean governed, double throttle, double speed, double torque) {
        return governed ? clamp(torque * speed) : clamp(throttle) * (speed < 1 ? (2 - speed) * speed : 1);
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }

    /** 超速保险：轴连着飞车 {@link #RACE_SECONDS} 秒就脱扣，要人去复位。 */
    public static final class Trip {
        private int racingSeconds;
        private boolean tripped;

        public int racingSeconds() { return racingSeconds; }
        public boolean tripped() { return tripped; }

        /** 过一秒，轴速是额定的 speed 倍。返回这一秒是否脱扣。 */
        public boolean step(double speed) {
            if (tripped) return false;
            racingSeconds = speed > RACING_SPEED ? racingSeconds + 1 : 0;
            if (racingSeconds < RACE_SECONDS) return false;
            tripped = true;
            racingSeconds = 0;
            return true;
        }

        public void reset() {
            tripped = false;
            racingSeconds = 0;
        }

        public void restore(int racingSeconds, boolean tripped) {
            this.racingSeconds = racingSeconds;
            this.tripped = tripped;
        }
    }

    /** 浮子开关：低于 50% 开泵，到 90% 停，中间保持原样。 */
    public static boolean pumping(boolean wasPumping, double waterFraction) {
        if (waterFraction < FEED_ON_FRACTION) return true;
        if (waterFraction >= FEED_OFF_FRACTION) return false;
        return wasPumping;
    }

    /** 这一秒给水泵想打多少水，mB：泵开着、汽压够，打到停泵水位为止。 */
    public static double feedWanted(Boiler boiler, boolean pumping) {
        if (!pumping || boiler.gaugeAtm() < boiler.tier().ratedGaugeAtm() * FEED_MIN_PRESSURE_FRACTION) {
            return 0;
        }
        // a little past the stop mark, so that the float really drops out instead of hovering at it
        double room = SteamRules.WATER_CAPACITY_MB * (FEED_OFF_FRACTION + FEED_OVERSHOOT_FRACTION) - boiler.waterMb();
        double affordable = boiler.steamJoules() / FEED_JOULES_PER_MB;
        return Math.max(0, Math.min(FEED_MB_PER_SECOND, Math.min(room, affordable)));
    }

    /** 把 mb 的水打进锅炉，用掉相应的汽。返回实际打进去的量。 */
    public static double feed(Boiler boiler, double mb, boolean soft) {
        double taken = boiler.addWater(mb, soft);
        boiler.bleed(taken * FEED_JOULES_PER_MB);
        return taken;
    }

    private EngineGoverning() {}
}
