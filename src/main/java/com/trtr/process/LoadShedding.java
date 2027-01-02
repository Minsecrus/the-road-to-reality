package com.trtr.process;

/**
 * 电不够的时候谁先让出来，够了以后谁先回来（低频减载）。
 *
 * <p>交流看频率：频率就是发电机的转速，带不动了先慢下来，全网一样慢，哪里都量得到，不用拉一根线去问电厂。
 * 调速器有一点静差，轻载时转得稍快，所以频率高出额定一点点，就是电厂还有富余（{@link EngineGoverning#DROOP}）。
 * 直流没有频率，只能看电压，看得出不够，看不出富余。
 *
 * <p>低过一条线、站不稳就断；回到另一条线上面、站得住够久才合。两条线要隔开，等的时间各级要错开：
 * 一起合上来，电厂又被拖下去。
 */
public final class LoadShedding {
    /** 表盘两头：交流 Hz，直流 V。 */
    public static final double HERTZ_LOW = 47, HERTZ_HIGH = 51, VOLTS_LOW = 50, VOLTS_HIGH = 120;
    public static final int SHORTEST = 1, LONGEST = 1800;

    /**
     * 几级用户现成的整定。真的电网分七八轮，每轮差零点几赫兹；这里取四级。
     * 一级到最后才断、先回来；四级是有富余才开的，抽水蓄能、充电、电解这些早一刻晚一刻都行的用它。
     *
     * <p>掉下去以后各级忍的时间也不一样（欠压脱扣器就是这样配合的）：缺得多的时候频率一秒就掉穿几条线，
     * 光靠线分不出先后，先断的那级得来得及把频率救回来。轴上飞轮越沉，掉得越慢，分得越清。秒数比真的长，因为电网一秒才算一次。
     */
    public enum Grade {
        FIRST(47.5, 48.5, 66, 80, 10, 5), SECOND(48.5, 49.3, 85, 95, 5, 30), THIRD(49.3, 49.8, 97, 104, 2, 120), SPARE(50.0, 50.1, 108, 109.5, 1, 300);

        public final double dropHertz, pickHertz, dropVolts, pickVolts;
        /** 掉下去以后忍几秒；回来以后站稳几秒。 */
        public final int patience, wait;

        Grade(double dropHertz, double pickHertz, double dropVolts, double pickVolts, int patience, int wait) {
            this.dropHertz = dropHertz;
            this.pickHertz = pickHertz;
            this.dropVolts = dropVolts;
            this.pickVolts = pickVolts;
            this.patience = patience;
            this.wait = wait;
        }
    }

    private boolean closed = true;
    private int low, good;

    public boolean closed() {
        return closed;
    }

    /** 已经站稳了几秒；没在等是 0。 */
    public int good() {
        return closed ? 0 : good;
    }

    /**
     * 过一秒。返回变了没有。
     *
     * @param reading 此刻的频率或者电压；没有电是 0
     * @param may     合得了：没有人按着它，也不是断了要等人来合
     */
    public boolean second(double reading, double drop, double pick, int patience, int wait, boolean may) {
        if (closed) {
            low = reading < drop ? low + 1 : 0;
            if (low < patience) return false;
            open();
            return true;
        }
        good = reading >= pick && reading > 0 ? good + 1 : 0;
        if (!may || good < wait) return false;
        close();
        return true;
    }

    public void open() {
        closed = false;
        low = good = 0;
    }

    public void close() {
        closed = true;
        low = good = 0;
    }

    public void restore(boolean closed, int good) {
        this.closed = closed;
        this.good = good;
        low = 0;
    }

    /** 旋钮转到几成是等多少秒：按倍数刻。 */
    public static int wait(double turn) {
        double seconds = SHORTEST * Math.pow((double) LONGEST / SHORTEST, turn);
        return (int) Math.clamp(Math.round(seconds < 20 ? seconds : seconds < 120 ? 5 * Math.rint(seconds / 5) : 30 * Math.rint(seconds / 30)), SHORTEST, LONGEST);
    }

    public static double waitTurn(int seconds) {
        return Math.log((double) seconds / SHORTEST) / Math.log((double) LONGEST / SHORTEST);
    }
}
