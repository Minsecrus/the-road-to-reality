package com.trtr.heat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 接在汽管上的设备（docs/059）：锅炉、蓄汽器往里送，蒸汽机、暖气片、减压阀从里取，疏水器放掉凝下来的水。方块实体实现它，
 * 挨着汽管就接上了；每秒在自己的步进末尾叫一声 {@link SteamMains#second}，整张网就走一秒。
 *
 * <p>live 分两种管：真的是走生汽的细管，假的是走乏汽的粗管。汽按潜热记，J；压力是绝对压力，atm。
 */
public interface SteamPort {
    Level getLevel();

    BlockPos getBlockPos();

    /** 这种管接不接得上；side 是从设备看过去管子在哪一面。 */
    boolean joins(boolean live, Direction side);

    /** 供汽：压力、这一秒至多给得出多少。 */
    record Supply(double atm, double joules) {}

    /** 用汽：压力至少 atm 才进得来，这一秒至多要 joules；wattsPerK 大于零的是一面冷的壁，凝多少看汽比 coldK 热多少。 */
    record Demand(double atm, double joules, double wattsPerK, double coldK) {}

    /** 往网里送汽的报上来；不送的返回 null。 */
    @Nullable
    default Supply supplies(boolean live) {
        return null;
    }

    /** 真的送出去了这么多，送进一个 atm 的网里。没人要的那一秒也叫，joules 是零。 */
    default void supplied(boolean live, double joules, double atm) {}

    /** 要汽的报上来；不要的返回 null。 */
    @Nullable
    default Demand demands(boolean live) {
        return null;
    }

    /** 真的来了这么多，来的时候 atm。管里没汽的那一秒也叫。 */
    default void delivered(boolean live, double joules, double atm) {}

    /** 汽在里面凝成水、水流回汽管里（暖气片、盘管）；把汽整个带走的（蒸汽机）是假的。 */
    default boolean drains() {
        return false;
    }

    /** 装在汽管上放水的：这一秒还接得下多少凝水，mB。 */
    default double drainRoom() {
        return 0;
    }

    /** 放出来的凝水；水是一百度，后面有 atm 的汽顶着。 */
    default void drained(double milliBuckets, double atm) {}
}
