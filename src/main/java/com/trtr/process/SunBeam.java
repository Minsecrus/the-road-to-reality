package com.trtr.process;

/** 镜子传日光（docs/019 照明）：一段光路多长、每面镜子折损多少、照着的镜子多亮。 */
public final class SunBeam {
    /** 两面镜子之间最远多少格。 */
    public static final int REACH = 16;
    /** 直接照到日光的档数；每过一面镜子少一档。 */
    public static final int FULL = 5;

    /** 接到 incoming 档光的镜子再射出去的档数。 */
    public static int reflected(int incoming) {
        return Math.max(0, incoming - 1);
    }

    /** 照着的镜子发的光：最高档 15，最低档 11。 */
    public static int light(int beam) {
        return beam <= 0 ? 0 : 10 + Math.min(FULL, beam);
    }

    private SunBeam() {}
}
