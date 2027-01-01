package com.trtr.process;

/**
 * 一件铸件里的毛病（{@link Soundness}），按档取，同一炉浇的几件才叠得到一起。
 *
 * @param shrink 缩孔占体积的千分之几
 * @param gas    气孔占体积的千分之几
 * @param crack  从孔里裂开了百分之几，100 是裂通了
 */
public record Flaw(int shrink, int gas, int crack) {
    public static final Flaw NONE = new Flaw(0, 0, 0);

    /** shrink、gas 是体积百分数。 */
    public static Flaw of(double shrink, double gas) {
        return new Flaw(graded(shrink), graded(gas), 0);
    }

    private static int graded(double percent) {
        return percent < 0.05 ? 0 : (int) Math.round(com.trtr.chem.Portions.preferred(percent * 10));
    }

    /** 空洞一共占体积的百分之几。 */
    public double voids() {
        return (shrink + gas) / 10.0;
    }

    public boolean broken() {
        return crack >= 100;
    }

    public Flaw cracked(int percent) {
        return new Flaw(shrink, gas, Math.min(100, percent));
    }
}
