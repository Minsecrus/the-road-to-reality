package com.trtr.process;

import com.trtr.chem.Heat;

/**
 * 热东西自己发的光。800 K 上下才看得见（Draper 点 798 K），往上由暗红、樱红、橙到黄白，
 * 节点温度与 {@link Heat.FireColor} 的火色分档相同，节点之间连续过渡。
 */
public final class Incandescence {
    private static final double[] KELVIN = {800, 1000, 1150, 1300, 1450, 1600};
    private static final int[] COLOUR = {0x74403a, 0xd0361e, 0xf4601c, 0xff9a2e, 0xffd468, 0xfff4cc};

    /** 看不看得见红。 */
    public static boolean visible(double temperatureK) {
        return Heat.FireColor.of(temperatureK) != Heat.FireColor.NONE;
    }

    /** 0xRRGGBB；还没发光的按刚见红算，先问 {@link #visible}。 */
    public static int colour(double temperatureK) {
        int last = KELVIN.length - 1;
        if (temperatureK <= KELVIN[0]) return COLOUR[0];
        for (int i = 0; i < last; i++) {
            if (temperatureK < KELVIN[i + 1]) {
                return ProductForm.blend(COLOUR[i], COLOUR[i + 1], (temperatureK - KELVIN[i]) / (KELVIN[i + 1] - KELVIN[i]));
            }
        }
        return COLOUR[last];
    }

    private Incandescence() {}
}
