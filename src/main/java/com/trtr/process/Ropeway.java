package com.trtr.process;

/** 索道的数值规则（docs/018 固体物流）。纯数值，不依赖 Minecraft。 */
public final class Ropeway {
    public static final int MIN_SPAN = 8;
    public static final int MAX_SPAN = 128;
    /** 一卷钢丝绳够架这么多格。 */
    public static final int BLOCKS_PER_COIL = 16;
    /** 空拖缆绳和滑轮：每 16 格 100 W。重车上坡另按提升机算。 */
    public static final double WATTS_PER_COIL = 100;
    /** 满速时吊斗每秒走的格数。 */
    public static final double SPEED = 4;
    /** 吊斗的格数；两头站上的进料、出料仓也各是这么多格。 */
    public static final int BUCKET_SLOTS = 9;
    /** 没装满的吊斗等这么多秒就走；回程的空斗只等两秒。 */
    public static final int DWELL_SECONDS = 10;
    public static final int EMPTY_DWELL_SECONDS = 2;
    /** 缆绳中点的垂度占跨度的比例。 */
    public static final double SAG = 0.02;

    public static int coils(double span) {
        return (int) Math.ceil(span / BLOCKS_PER_COIL - 1e-9);
    }

    private static final double GRAVITY = 9.81;

    /**
     * 满速时要的功率：拖动缆绳的一份，加上把吊斗里的货提上去的一份（重量 × 每秒升高）。货往下走时这一份是负的：
     * 货重、坡陡，拖着缆绳还有剩，就反过来带着轴转，剩多少还多少。
     *
     * @param climb 这一趟要升的格数；下坡是负的
     * @param kg    吊斗里的货重
     */
    public static double watts(double span, int climb, double kg) {
        return WATTS_PER_COIL * coils(span) + kg * GRAVITY * SPEED * climb / Math.max(1, span);
    }

    /** 离一头 part（0～1）处，缆绳比两头的连线低多少格。 */
    public static double sag(double span, double part) {
        return 4 * SAG * span * part * (1 - part);
    }

    private Ropeway() {}
}
