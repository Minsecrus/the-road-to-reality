package com.trtr.multiblock;

/**
 * 扫描器眼里的一格（docs/018 自由砌筑、docs/025）。纯数据，不依赖 Minecraft。
 *
 * @param kind     这一格是什么
 * @param ratingK  壁材耐温（只对 WALL 有意义）
 * @param lining   壁材酸碱性
 * @param mortared 是否砂浆砌筑（已硬化）
 */
public record Cell(Kind kind, double ratingK, Lining lining, boolean mortared) {
    public enum Kind {
        /** 可被内膛占据的空格（空气、火）。 */
        OPEN,
        /** 合格壁材：带耐温等级。 */
        WALL,
        /** 壁上的开口部件（炉门、观火孔、风口）：挡住洪泛，计入开口数。 */
        OPENING,
        /** 不合格的实心方块：没有耐温等级。 */
        SOLID
    }

    public enum Lining { NEUTRAL, ACIDIC, BASIC }

    public static final Cell OPEN = new Cell(Kind.OPEN, 0, Lining.NEUTRAL, false);
    public static final Cell SOLID = new Cell(Kind.SOLID, 0, Lining.NEUTRAL, false);
    /** 漏斗：实心、不是壁；架在敞口的窑口上时不算堵，气从旁边走，料从它下去。 */
    public static final Cell HOPPER = new Cell(Kind.SOLID, 1, Lining.NEUTRAL, false);
    public static final Cell OPENING = new Cell(Kind.OPENING, 0, Lining.NEUTRAL, false);
    /** 核心部件自身、砌在壁上的风门：算作壁，但不拉低耐温、不影响砂浆与酸碱判定。 */
    public static final Cell CORE = new Cell(Kind.WALL, Double.POSITIVE_INFINITY, Lining.NEUTRAL, true);

    public static Cell wall(double ratingK, Lining lining, boolean mortared) {
        return new Cell(Kind.WALL, ratingK, lining, mortared);
    }

    public static Cell wall(RefractoryTier tier, Lining lining, boolean mortared) {
        return wall(tier.ratingK(), lining, mortared);
    }

    public boolean isHopper() {
        return kind == Kind.SOLID && ratingK == 1;
    }

    public boolean isCore() {
        return kind == Kind.WALL && Double.isInfinite(ratingK);
    }
}
