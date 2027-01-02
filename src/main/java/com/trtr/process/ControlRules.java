package com.trtr.process;

/**
 * 自动调节的规则（docs/052）：比例积分调节器算出的开度，和时间比例输出怎么分配通断。纯数值，不依赖 Minecraft。
 *
 * <p>用的是仪表行业一直用的写法（Ziegler 与 Nichols 1942 年那篇文章里就是这一套）：
 * 比例带 PB 是"输出从零走到满，测量值要差多少"，按量程的百分数记；积分时间 Ti 是"偏差不变时，积分部分
 * 要多久才再攒出一个比例部分那么多"，按秒记。两个数都是越小越急。
 */
public final class ControlRules {
    /** 比例带的上下限，%。太窄就是通断控制，太宽就不动了。 */
    public static final double MIN_BAND = 1, MAX_BAND = 200;
    /** 积分时间的上下限，s；0 表示不用积分（纯比例）。 */
    public static final double MAX_RESET = 600;
    /** 时间比例输出的周期，s。 */
    public static final int MIN_CYCLE = 2, MAX_CYCLE = 60;

    /**
     * 调节器此刻的两个状态：积分攒下的开度和上一次算出的开度。
     *
     * @param integral 积分攒下的那一份开度，0～1 之外也允许，由 {@link #step} 自己收住
     * @param output   开度，0～1
     */
    public record State(double integral, double output) {
        public static final State RESET = new State(0, 0);
    }

    /**
     * 往前算一秒。
     *
     * @param before   上一秒的状态
     * @param measured 测得的值
     * @param setpoint 设定值
     * @param span     量程（满量程减零点），偏差按它折算成百分数
     * @param band     比例带，%
     * @param reset    积分时间，s；0 表示纯比例
     * @param reverse  反作用：测量值高于设定值时开度才上去（冷库、放料），正作用相反（加热、进料）
     */
    public static State step(State before, double measured, double setpoint, double span, double band, double reset, boolean reverse) {
        double error = (reverse ? measured - setpoint : setpoint - measured) / Math.max(1e-9, span);
        double gain = 100 / Math.clamp(band, MIN_BAND, MAX_BAND);
        double integral = before.integral();
        // 积分饱和（windup）是真有的毛病：够不着设定值时积分一直攒，等够得着了就冲过头。所以只在输出没有顶住的
        // 那一侧继续攒；这叫条件积分，比不防的调节器好，但攒下的那一点还是看得出来。
        if (reset > 0) {
            double next = integral + gain * error / reset;
            boolean pushing = next > before.output() && before.output() >= 1 - 1e-9 || next < before.output() && before.output() <= 1e-9;
            if (!pushing) integral = Math.clamp(next, -1, 2);
        } else {
            integral = 0;
        }
        return new State(integral, Math.clamp(gain * error + integral, 0, 1));
    }

    /** 时间比例输出：周期 cycle 秒里，走到第 position 秒时触点通不通。 */
    public static boolean on(double output, int cycle, int position) {
        int seconds = (int) Math.round(output * cycle);
        return seconds > 0 && Math.floorMod(position, Math.max(1, cycle)) < seconds;
    }

    // ---- 旋钮转到几成是多少。比例带按倍数刻，积分时间开头刻得密：要紧的都在小的那一头。

    public static double band(double turn) {
        return Math.clamp(Math.rint(MIN_BAND * Math.pow(MAX_BAND / MIN_BAND, turn)), MIN_BAND, MAX_BAND);
    }

    public static double bandTurn(double band) {
        return Math.log(band / MIN_BAND) / Math.log(MAX_BAND / MIN_BAND);
    }

    /** 最左头是关掉积分。 */
    public static double reset(double turn) {
        double seconds = MAX_RESET * turn * turn;
        return seconds < 1 ? 0 : Math.rint(seconds / (seconds < 20 ? 1 : 5)) * (seconds < 20 ? 1 : 5);
    }

    public static double resetTurn(double reset) {
        return Math.sqrt(reset / MAX_RESET);
    }

    public static int cycle(double turn) {
        return (int) Math.rint(MIN_CYCLE + (MAX_CYCLE - MIN_CYCLE) * turn);
    }

    public static double cycleTurn(int cycle) {
        return (double) (cycle - MIN_CYCLE) / (MAX_CYCLE - MIN_CYCLE);
    }

    // ---- 顺序控制器（程序控制器）的条件

    /** 一步走完的条件。 */
    public enum Test {
        /** 等够这么多秒。 */
        WAIT,
        /** 读数大于等于这个数。 */
        ABOVE,
        /** 读数小于等于这个数。 */
        BELOW,
        /** 左面收到的红石强度大于等于这个数。 */
        INPUT,
        /** 不等：设好输出就走下一步。 */
        ALWAYS,
        /** 不等，只看一眼寄存器：数够了走它指的那一步，不够就走下一行。要存储板。 */
        REACHED;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * 这一步的条件满足了没有。
     *
     * @param value   条件里写的那个数
     * @param reading 此刻的读数；读不到是 NaN
     * @param inputs  输入的红石强度
     * @param seconds 这一步已经走了几秒
     */
    public static boolean satisfied(Test test, double value, double reading, int[] inputs, int seconds) {
        return switch (test) {
            case WAIT -> seconds >= value;
            case ABOVE -> !Double.isNaN(reading) && reading >= value;
            case BELOW -> !Double.isNaN(reading) && reading <= value;
            case INPUT -> inputs.length > 0 && inputs[0] >= value;
            case ALWAYS, REACHED -> true;
        };
    }

    private ControlRules() {}
}
