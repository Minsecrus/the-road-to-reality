package com.trtr.process;

/**
 * 陶窑的四格坯在窑口里摆在哪（像素，一格 16；窑口朝北，从外面看第 0 格在最左）。
 * 世界里和界面里照同一份摆；窑口的洞在 scripts/generate_m2_data.py 的 kiln 里挖。
 */
public final class KilnShelf {
    /** 窑床的高度，每件画多大。 */
    public static final double FLOOR = 6, SIZE = 3.2;

    /** 第 slot 格中心的 x。 */
    public static double x(int slot) {
        return 11.75 - 2.5 * slot;
    }

    /** 离正面多深：一前一后错开，挨着的两件也分得出边。 */
    public static double z(int slot) {
        return slot % 2 == 0 ? 1.6 : 2.2;
    }

    private KilnShelf() {}
}
