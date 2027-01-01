package com.trtr.measure;

/**
 * 一件仪器怎么把真值变成读数（docs/022）。纯数值，不依赖 Minecraft。
 *
 * <p>误差分两样。每次读都不一样的那一份（{@link #scatter}）靠多读几次看得出来；整件仪器偏向一边的那一份（零点偏差，
 * 记在仪器自己身上）多读几次也看不出来，要拿一个知道真值的东西去对：冰水正好 273.15 K，清水的比重正好 1。
 *
 * @param low     量程下限
 * @param high    量程上限
 * @param step    最小分度，读数取整到它
 * @param scatter 重复读数的标准差
 * @param bias    没校准时零点偏差的标准差
 */
public record Gauge(double low, double high, double step, double scatter, double bias) {
    /** 读到了什么。 */
    public enum State {
        /** 指在量程里。 */
        READS,
        /** 顶到了下限、上限：只知道比它低、比它高。 */
        BELOW, ABOVE,
        /** 那里没有东西可量，或者线断了。和读到 0 是两回事。 */
        NOTHING
    }

    /** 一次读数。没读到时 value 是 NaN；顶到头时是那一头的刻度。 */
    public record Reading(State state, double value, double step) {
        public static final Reading NOTHING = new Reading(State.NOTHING, Double.NaN, 1);

        public boolean missing() {
            return state == State.NOTHING;
        }
    }

    public double span() {
        return high - low;
    }

    /**
     * 量一次。
     *
     * @param truth 真值；NaN 是量不到
     * @param zero  这件仪器的零点偏差
     * @param noise 这一次的运气，标准正态分布里抽的一个数
     */
    public Reading read(double truth, double zero, double noise) {
        if (Double.isNaN(truth)) return Reading.NOTHING;
        double shown = rounded(truth + zero + scatter * noise);
        if (shown < low) return new Reading(State.BELOW, low, step);
        if (shown > high) return new Reading(State.ABOVE, high, step);
        return new Reading(State.READS, shown, step);
    }

    /** 取整到最小分度。 */
    public double rounded(double value) {
        return Math.round(value / step) * step;
    }

    /** 做工粗细：粗的分度、误差都大几倍，精的减半。finest 是再精也分不出的最小分度。 */
    public Gauge made(double factor, double finest) {
        return new Gauge(low, high, Math.max(finest, step * factor), scatter * factor, bias * factor);
    }

    /** 写读数要几位小数：1 K 的分度不写小数，0.01 的写两位。 */
    public static int decimals(double step) {
        int digits = 0;
        while (digits < 6 && Math.abs(step * Math.pow(10, digits) - Math.rint(step * Math.pow(10, digits))) > 1e-6) digits++;
        return digits;
    }

    /** 按分度写成数字。 */
    public static String write(double value, double step) {
        return Double.isNaN(value) ? "--" : String.format(java.util.Locale.ROOT, "%." + decimals(step) + "f", value);
    }
}
