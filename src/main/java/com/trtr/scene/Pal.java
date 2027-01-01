package com.trtr.scene;

/** 机器界面的配色。每组从暗到亮：描边、暗面、本色、亮面、高光。热的东西按温度盖上自身的红光。 */
public final class Pal {
    public static final int[] COAL = {0x15141a, 0x27272c, 0x474049, 0x797174};
    /** 虚影里的木炭。 */
    public static final int[] COAL_GHOST = {0x6b6068, 0x938791, 0xbcb0b8, 0xe5dbe0};
    public static final int[] EMBER = {0x4b1f22, 0xb42b1a, 0xff6a14, 0xffdf63};
    public static final int[] CINDER = {0x342327, 0x54403c, 0x7c6860, 0xb1957d};
    public static final int[] MALACHITE = {0x143035, 0x12655c, 0x42b080, 0xa2d580};
    /** 烧黑了的矿：氧化铜。 */
    public static final int[] BLACK_ORE = {0x17141a, 0x2a2429, 0x453b42, 0x6b5f66};
    public static final int[] GANGUE = {0x332a29, 0x5a4a45, 0x7b685d, 0x9a8677};
    public static final int[] SLAG = {0x2b1b1f, 0x4a3230, 0x76564a, 0x9c7a64};
    public static final int[] IRON = {0x172029, 0x35414a, 0x586970, 0x93a5a5, 0xdaddbd};
    public static final int[] BRASS = {0x432921, 0x754332, 0xaa6731, 0xe3a257, 0xffe097};
    public static final int[] TIMBER = {0x341d1a, 0x663622, 0xa1592e, 0xcd8040, 0xf3ba74};
    public static final int[] STEEL = {0x18232d, 0x284348, 0x376364, 0x578684, 0xabc4ac};
    public static final int[] FIRED = {0x381e23, 0x733226, 0xa9502d, 0xd9814a, 0xffbb76};
    public static final int[] RAW = {0x43302b, 0x78533d, 0xad8060, 0xcaa384, 0xebcb9e};
    public static final int[] COPPER = {0x5c2622, 0x943f29, 0xc06135, 0xec9151, 0xffe097};
    public static final int[] MOLTEN = {0x9c2813, 0xd94812, 0xf67c17, 0xffae25, 0xfff689};
    /** 范里的型腔。 */
    public static final int[] CAVITY = {0x281c1f, 0x39252b, 0x543127, 0x724133, 0x996141};
    public static final int[][] BRICKS = {{0x512928, 0x925039, 0xbf7451, 0xa85b3a}, {0x663127, 0xad5639, 0xd67d49, 0xba5c36},
            {0x5e302a, 0x874031, 0xbf6443, 0x9e4b35}, {0x6c322a, 0xa94c32, 0xcd6c3e, 0xa45c37}};
    /** 虚线和可放的位置。 */
    public static final int HINT = 0xffe3a4;

    private static final double[] FIRE_K = {700, 800, 1000, 1150, 1300, 1450, 1600};
    private static final int[] FIRE = {0x2a1216, 0x4d1213, 0xa3210f, 0xdc4f16, 0xf9912a, 0xffc95c, 0xfff0b8};

    public static int mix(int a, int b, double share) {
        int red = (int) Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * share);
        int green = (int) Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * share);
        int blue = (int) Math.round((a & 255) + ((b & 255) - (a & 255)) * share);
        return red << 16 | green << 8 | blue;
    }

    /** 这个温度的火色。分档的边界与 {@link com.trtr.chem.Heat.FireColor} 相同。 */
    public static int fire(double kelvin) {
        if (kelvin <= FIRE_K[0]) return FIRE[0];
        for (int i = 1; i < FIRE.length; i++) {
            if (kelvin <= FIRE_K[i]) return mix(FIRE[i - 1], FIRE[i], (kelvin - FIRE_K[i - 1]) / (FIRE_K[i] - FIRE_K[i - 1]));
        }
        return FIRE[FIRE.length - 1];
    }

    public static int[] hot(int[] colours, double kelvin) {
        return hot(colours, kelvin, 0.86);
    }

    /** 一样东西烧到这个温度的颜色；cap 是红光最多盖住本色多少，渣和炭比金属暗。 */
    public static int[] hot(int[] colours, double kelvin, double cap) {
        double share = Math.clamp((kelvin - 760) / 480, 0, cap);
        if (share <= 0) return colours;
        int[] out = new int[colours.length];
        for (int i = 0; i < out.length; i++) out[i] = mix(colours[i], fire(kelvin + (i - 2) * 130), share * (i == 0 ? 0.7 : 1));
        return out;
    }

    private Pal() {}
}
