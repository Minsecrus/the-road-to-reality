package com.trtr.heat;

import com.trtr.water.Waters;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

/**
 * 余热的去处（docs/057 热）。冷凝器、水套、烟道、渣、乏汽不要的热都从这里交出去：先给挨着的、收得下的设备
 * （{@link Taker}，此刻是装着液体的容器），再给挨着的天然水，剩下的散进空气。要用热的设备实现 Taker 就接得上，
 * 出热的一方不必认识它。
 */
public final class WasteHeat {
    /** 收得下别人不要的热的设备。 */
    public interface Taker {
        /** 有一股 kelvin 度的热，这一秒至多给 joules；返回收下的。热只往低处走：比它还热的不收。 */
        double takeHeat(double joules, double kelvin);

        /** 收了热只是扔掉（冷却塔）：不要的热可以给它，值钱的乏汽不送去，乏汽管也不接它。 */
        default boolean discards() {
            return false;
        }
    }

    /** at 这台设备这一秒有 joules 的热不要了，这股热有 kelvin 度。返回派上用场的那一份；其余进了水或空气。 */
    public static double shed(ServerLevel level, BlockPos at, double joules, double kelvin) {
        double used = offer(level, at, joules, kelvin);
        BlockPos water = used < joules ? Waters.beside(level, at) : null;
        if (water != null && Waters.temperatureK(level, water) < kelvin) Waters.heat(level, water, joules - used);
        return used;
    }

    /** 只问挨着的设备要不要，返回它们收下的；没人要的还在出热的一方手里。 */
    public static double offer(ServerLevel level, BlockPos at, double joules, double kelvin) {
        double left = joules;
        for (Direction side : Direction.values()) {
            if (left <= 0) break;
            BlockPos next = at.relative(side);
            if (level.isLoaded(next) && level.getBlockEntity(next) instanceof Taker taker) left -= taker.takeHeat(left, kelvin);
        }
        return joules - left;
    }

    /**
     * 把 at 这台设备里 kelvin 度的东西凉一凉：壁后面有凉的东西接着就凉得快——挨着的河、池，冷却塔，装着凉水的缸。
     * capacity 是它的热容，J/K，wattsPerK 是这面壁传热的本事。返回带走的焦耳；没有东西接就是 0，只好自己慢慢散。
     */
    public static double chill(ServerLevel level, BlockPos at, double kelvin, double capacity, double wattsPerK) {
        double reach = capacity * (1 - Math.exp(-wattsPerK / capacity));
        BlockPos water = Waters.beside(level, at);
        double waterK = water == null ? Double.NaN : Waters.temperatureK(level, water);
        if (water != null && waterK < kelvin) {
            double joules = reach * (kelvin - waterK);
            Waters.heat(level, water, joules);
            return joules;
        }
        return offer(level, at, reach * Math.max(0, kelvin - com.trtr.fluid.Atmosphere.wetBulbK(level, at)), kelvin);
    }

    private WasteHeat() {}
}
