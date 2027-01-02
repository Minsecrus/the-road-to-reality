package com.trtr.process;

import com.trtr.chem.IronProperties;

/**
 * 一块钢做得了什么（docs/014 钢的热处理）：同一条淬火回火的曲线，各样用处要的是上面不同的一段。只读表面多硬、芯子多硬、多韧，
 * 不另给钢分等级。
 *
 * <pre>
 * 刀刃   要硬，脆一点不怕           高碳钢淬火，回到淡黄到紫
 * 弹簧   里外都硬，还不能脆         中高碳钢淬火，回到蓝
 * 轴     经得住来回弯               中碳钢调质（淬火，回到灰色以上），或者渗碳
 * 齿轮   外面硬，里面砸不断         低碳钢渗碳淬火
 * 钢轨   耐磨，又不能断             中高碳钢轧完空冷，不淬
 * 装甲   面上硬，背后韧             渗碳淬火
 * </pre>
 */
public enum SteelUse {
    EDGE, SPRING, SHAFT, GEAR, RAIL, ARMOUR;

    public boolean suits(double surface, double core, double toughness, boolean hardened, double carbon) {
        return switch (this) {
            case EDGE -> surface >= 6.8 && toughness >= 0.5;
            case SPRING -> core >= 6 && surface <= 7.1 && toughness >= 0.8;
            case SHAFT -> IronProperties.endurance(surface) >= 1.3 && toughness >= 0.9;
            case GEAR -> surface >= 6.8 && toughness >= 0.85;
            case RAIL -> !hardened && carbon >= 0.5 && carbon <= 0.9 && toughness >= 0.9;
            case ARMOUR -> surface >= 6.5 && toughness >= 0.8;
        };
    }

    /**
     * 弹簧撑得住几成的劲：从里到外都在使劲，看芯子的硬度。没淬硬的一压就塌下去，回不来；淬了不回火的压几下就断，剩下的圈撑不住。
     * 1 是淬火、回到蓝。
     */
    public static double spring(double core, double toughness) {
        return Math.min(1, IronProperties.endurance(core) / IronProperties.endurance(6)) * Math.min(1, toughness / 0.8);
    }

    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    /** 车刀、刨刀的刃撑多久，是淬得正好的几成：软一级少撑九成，脆的崩口。 */
    public static double edge(double hardness, double toughness) {
        return Math.min(1, Math.pow(10, hardness - 6.5)) * Math.min(1, toughness / 0.5);
    }
}
