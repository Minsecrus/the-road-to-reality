package com.trtr.civ;

/**
 * 文明等级的里程碑（docs/021 一）。每个里程碑把等级抬到对应的值。
 * 前三个由本模块根据玩家手里的东西自动触发；其余由实现那一段工艺的模块在条件达成时调用
 * {@link Civilization#reach}。
 */
public enum Milestone {
    /** 烧出第一窑陶器。 */
    FIRED_POTTERY(1),
    /** 浇出第一件铜工具。 */
    COPPER_TOOL(2),
    /** 铸出青铜（Sn ≥ 5%）。 */
    BRONZE(3),
    /** 锻成第一根熟铁条。 */
    WROUGHT_IRON(4),
    /** 淬成钢工具，并有一台水轮在转。两个条件都满足时由调用方触发。 */
    STEEL_AND_WATER(5),
    /** 蒸汽机带动负载。 */
    STEAM(6),
    /** 铅室或接触法产出硫酸。 */
    SULFURIC_ACID(7),
    /** 发电机供电的电解槽产出产品。 */
    ELECTROLYSIS(8),
    /** 自己炼的油带动了内燃机。 */
    PETROLEUM(9),
    /** 装着电子管或晶体管的板子让一台机器干成了活。 */
    ELECTRONICS(10),
    /** 反应堆的热带动了发电机。 */
    NUCLEAR(11);

    private final int level;

    Milestone(int level) {
        this.level = level;
    }

    /** 达成后的文明等级。 */
    public int level() {
        return level;
    }

    /** 把等级从 {@code level - 1} 抬到 {@code level} 的里程碑；0 级没有。 */
    public static Milestone ofLevel(int level) {
        for (Milestone milestone : values()) {
            if (milestone.level == level) return milestone;
        }
        return null;
    }
}
