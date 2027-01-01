package com.trtr.process;

import com.trtr.chem.AlloySteel;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;

/**
 * 颚式破碎机的颚板（docs/017 高锰钢、docs/019 破碎）。装上带齿的颚板碎得快一倍，矿石一块块把它啃掉（{@link Wear#ground}），
 * 齿磨平了就报废。能碎多少块由分量和受冲击的硬度决定，硬一级耐用一倍：Mn ≥ 13% 的高锰钢越砸越硬，比低碳钢耐用好几倍。
 * 生铁（C ≥ 2%）的颚板硬但脆，崩得快。
 */
public final class JawPlates {
    /** 一副颚板用的金属，mol。 */
    public static final double PLATE_MOL = 20;
    /** 装着颚板时破碎速度的倍数。 */
    public static final double SPEED = 2;
    /** 碎一块矿用的功，J：1500 W 的破碎机一秒一块。 */
    public static final double CHUNK_JOULES = 1500;
    public static final double CAST_IRON_CARBON = 2;
    /** 生铁不是磨掉而是一片片崩掉，去得快四倍。 */
    private static final double CHIPPING = 4;
    /** 磨去四成，齿就平了。 */
    private static final double TEETH = 0.4;

    public static boolean castIron(Mixture metal) {
        return IronProperties.carbonPercent(metal) >= CAST_IRON_CARBON;
    }

    /** 碎一块矿啃掉这副颚板多少公斤。 */
    public static double chunkKg(Mixture metal) {
        boolean cast = castIron(metal);
        double hardness = cast ? CastIron.HARDNESS : AlloySteel.impactHardness(metal, IronProperties.Treatment.NONE, 0);
        return Wear.ground(Wear.JAW_KG_PER_KWH, CHUNK_JOULES, hardness) * (cast ? CHIPPING : 1);
    }

    /** 这副颚板一共能碎多少块矿。 */
    public static int life(Mixture metal) {
        return Math.max(1, (int) Math.round(TEETH * metal.totalMass() / 1000 / chunkKg(metal)));
    }

    public static int castIronLife() {
        return life(Steelmaking.standardPig(PLATE_MOL));
    }

    private JawPlates() {}
}
