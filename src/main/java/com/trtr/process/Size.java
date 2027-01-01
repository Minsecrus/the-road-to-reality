package com.trtr.process;

/**
 * 一件零件上要和别人配合的那个尺寸做成了什么样，微米（docs/014 机床）。
 *
 * <p>分两样，因为补救的办法不同。尺寸多留了料，锉一锉、刮一刮就合上，只是费工；切过了头，料补不回来。
 * 不圆、不平是机床带给它的，换哪一件来配都漏、都晃，只有换一台准的机床再切一刀。
 *
 * @param spare 余量：比标准尺寸还多出的料，直径上算。轴粗了、孔小了都是正的；负的是切过头了，或者磨掉了
 * @param form  形状误差：不圆、锥、不平、齿不匀、螺距不匀，最高处和最低处差多少
 */
public record Size(int spare, int form) {
    public Size {
        form = Math.max(0, form);
    }

    /** 比标准尺寸还多 spare、形状误差 form 的一件；形状误差取到优先数（R10）的档上，同一台机床出来的才叠得到一起。 */
    public static Size of(double spare, double form) {
        return new Size((int) Math.round(spare), (int) Math.round(com.trtr.chem.Portions.preferred(Math.max(0, form))));
    }

    public Size withSpare(double spare) {
        return new Size((int) Math.round(spare), form);
    }
}
