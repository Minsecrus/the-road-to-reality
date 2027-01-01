package com.trtr.control;

/**
 * 能停在任意开度上的东西：阀、汽门、油门、风门。执行机构（{@link PositionerBlockEntity}）只管把它拨到哪里，
 * 开到这里过多少水、进多少汽，由它自己算，账也归它自己记。
 *
 * <p>由方块实体实现；没有方块实体的方块由 {@link Throttles#register} 登记。
 */
public interface Throttled {
    /** 此刻开着几成，0 关死，1 全开。 */
    double opening();

    /** 拨到这个开度。只有几个档位的停在最近的一档上。 */
    void setOpening(double opening);

    /** 现在拨不拨得动：装了离心调速器的汽门归调速器管。 */
    default boolean free() {
        return true;
    }
}
