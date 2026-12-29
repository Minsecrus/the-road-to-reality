package com.trtr.process;

import com.trtr.process.SteamRules.Boiler;
import com.trtr.process.SteamRules.Engine;

/**
 * 蒸汽机的调速和锅炉的自动给水（docs/014 蒸汽）。纯数值。
 *
 * <pre>
 * 没有调速器   汽门开度是手定的（100%、75%、50%、25%）：
 *              轴上能出的功率 = 额定 × 开度；耗汽 = 满负荷耗汽 × 开度，不管带多少负载
 *              转速趋向 2 − 负荷 ÷ 开度（负荷 = 开度时为额定转速；空载时两倍）
 *              负荷比开度大：功率不够，机器按比例慢下来；负荷不到开度的 3/4：超速（>125%）
 *              连续超速 60 秒，脱扣停车，要人去复位
 * 离心调速器   汽门跟着负荷走：耗汽 = 满负荷耗汽 × 负荷；转速在 100%（满载）～104%（空载）之间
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
    /** 调速器的静差：空载比满载快这么多。 */
    public static final double DROOP = 0.04;
    /** 转速每秒向平衡点靠近的比例（飞轮和机器的惯量）。 */
    public static final double SPEED_RATE = 0.2;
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

    /** 轴上能出的功率占额定的比例。 */
    public static double powerFraction(boolean governed, double throttle) {
        return governed ? 1 : clamp(throttle);
    }

    /** 这一秒的耗汽占满负荷耗汽的比例。load 是负荷占额定功率的比例。 */
    public static double steamFraction(boolean governed, double throttle, double load) {
        return governed ? clamp(load) : clamp(throttle);
    }

    /** 平衡转速（额定 = 1）。 */
    public static double settledSpeed(boolean governed, double throttle, double load) {
        if (governed) {
            return 1 + DROOP * (1 - clamp(load));
        }
        double open = clamp(throttle);
        return open <= 0 ? 0 : Math.max(0, Math.min(2, 2 - Math.max(0, load) / open));
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }

    /** 一台机器的转速。 */
    public static final class Speed {
        private double speed;
        private int racingSeconds;
        private boolean tripped;

        public double speed() { return speed; }
        public int racingSeconds() { return racingSeconds; }
        public boolean tripped() { return tripped; }
        public boolean racing() { return speed > RACING_SPEED; }

        /** 转一秒。返回这一秒是否脱扣。 */
        public boolean step(boolean governed, double throttle, double load) {
            if (tripped) {
                speed = 0;
                return false;
            }
            speed += (settledSpeed(governed, throttle, load) - speed) * SPEED_RATE;
            racingSeconds = racing() ? racingSeconds + 1 : 0;
            if (racingSeconds >= RACE_SECONDS) {
                tripped = true;
                speed = 0;
                racingSeconds = 0;
                return true;
            }
            return false;
        }

        /** 没汽、没锅炉：停下来。 */
        public void stop() {
            speed = 0;
            racingSeconds = 0;
        }

        public void reset() {
            tripped = false;
            racingSeconds = 0;
        }

        public void restore(double speed, int racingSeconds, boolean tripped) {
            this.speed = speed;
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
