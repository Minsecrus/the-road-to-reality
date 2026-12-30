package com.trtr.process;

import com.trtr.chem.AlloySteel;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;

/**
 * 颚式破碎机的颚板（docs/017 高锰钢、docs/019 破碎）。装上带齿的颚板碎得快一倍，磨完为止；
 * 能碎多少块由受冲击的硬度决定，硬一级耐用一倍：Mn ≥ 13% 的高锰钢越砸越硬，比低碳钢耐用好几倍。
 * 生铁（C ≥ 2%）的颚板硬但脆，崩得快。
 */
public final class JawPlates {
    /** 一副颚板用的金属，mol。 */
    public static final double PLATE_MOL = 20;
    /** 装着颚板时破碎速度的倍数。 */
    public static final double SPEED = 2;
    /** 硬度 5 的钢碎这么多块。 */
    public static final int BASE_CHUNKS = 512;
    public static final double BASE_HARDNESS = 5;
    public static final double CAST_IRON_CARBON = 2;
    /** 生铁崩口：寿命打的折。 */
    public static final double CAST_IRON_LIFE = 0.25;

    public static boolean castIron(Mixture metal) {
        return IronProperties.carbonPercent(metal) >= CAST_IRON_CARBON;
    }

    /** 这副颚板一共能碎多少块矿。 */
    public static int life(Mixture metal) {
        return castIron(metal) ? castIronLife()
                : (int) Math.round(chunks(AlloySteel.impactHardness(metal, IronProperties.Treatment.NONE, 0)));
    }

    public static int castIronLife() {
        return (int) Math.round(CAST_IRON_LIFE * chunks(CastIron.HARDNESS));
    }

    private static double chunks(double hardness) {
        return BASE_CHUNKS * Math.pow(2, hardness - BASE_HARDNESS);
    }

    private JawPlates() {}
}
