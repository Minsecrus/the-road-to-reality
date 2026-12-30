package com.trtr.process;

/**
 * 岩石损伤池（docs/019 一、docs/007）。纯数值规则：一切破岩方法都往同一个 D（0～100）里加，
 * D 到 100 方块碎裂，D 不回落。
 */
public final class RockDamage {
    public static final double BROKEN = 100.0;

    /** 019 方法表的作用强度。 */
    public static final double HAMMER_STRIKE = 0.5;
    public static final double WOODEN_WEDGE = 6.0;
    public static final double IRON_WEDGE = 12.0;
    public static final double DRILL_STRIKE = 4.0;
    public static final double PNEUMATIC_DRILL_PER_SECOND = 20.0;

    /** 铁楔沿一排炮眼开裂：从下楔的那个眼往两边各带动这么多个眼。 */
    public static final int WEDGE_ROW = 3;
    /** 风钻每 4 刻一击（每秒 5 击），合 20/秒。 */
    public static final int PNEUMATIC_STRIKE_TICKS = 4;
    public static final double PNEUMATIC_STRIKE = PNEUMATIC_DRILL_PER_SECOND * PNEUMATIC_STRIKE_TICKS / 20.0;
    /** 风钻每击耗的压缩空气，mol（一罐 200 mol 够钻 400 秒）。 */
    public static final double PNEUMATIC_AIR_PER_STRIKE = 0.1;
    /** 风钻打一个炮眼顶钢钎几下。 */
    public static final int PNEUMATIC_HOLE_STRIKES = 5;
    /** 木楔只能打进已有的裂纹里。 */
    public static final double WEDGE_MIN_DAMAGE = 25.0;
    /** 打一个炮眼要锤击的次数。 */
    public static final int DRILL_HOLE_STRIKES = 20;

    /** 抗力 R = 岩石硬度²（石头 16，花岗岩 49）。 */
    public static double resistance(double hardness) {
        return hardness * hardness;
    }

    /** 一次作用加的损伤：强度 ÷ R × 100。 */
    public static double increment(double strength, double hardness) {
        if (strength <= 0) return 0;
        return strength / resistance(hardness) * 100.0;
    }

    /** 作用之后的 D，封顶 100。 */
    public static double apply(double damage, double strength, double hardness) {
        return Math.min(BROKEN, damage + increment(strength, hardness));
    }

    public static boolean broken(double damage) {
        return damage >= BROKEN - 1e-6;
    }

    /** 可见阶段：0 完整，1 细纹（≥25），2 裂纹（≥50），3 龟裂（≥75）。 */
    public static int stage(double damage) {
        if (damage >= 75) return 3;
        if (damage >= 50) return 2;
        if (damage >= 25) return 1;
        return 0;
    }

    /** 普通采掘的速度再乘 1 + D ÷ 50。 */
    public static double speedMultiplier(double damage) {
        return 1.0 + Math.max(0, Math.min(BROKEN, damage)) / 50.0;
    }

    /** 从 D 起，要多少次同样的作用才碎。 */
    public static int actionsToBreak(double damage, double strength, double hardness) {
        double step = increment(strength, hardness);
        if (step <= 0) return Integer.MAX_VALUE;
        return (int) Math.ceil((BROKEN - damage) / step - 1e-9);
    }

    private RockDamage() {}
}
