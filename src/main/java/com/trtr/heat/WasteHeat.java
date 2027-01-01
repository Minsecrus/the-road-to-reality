package com.trtr.heat;

import com.trtr.chem.Solution;
import com.trtr.process.Solutions;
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
    }

    /** 冷却水从河里过一趟热这么多度，电厂和船上都这么定：再热，鱼就活不成。 */
    public static final double RIVER_RISE_K = 10;

    /** at 这台设备这一秒有 joules 的热不要了，这股热有 kelvin 度。返回派上用场的那一份；其余进了水或空气。 */
    public static double shed(ServerLevel level, BlockPos at, double joules, double kelvin) {
        double used = offer(level, at, joules, kelvin), left = joules - used;
        for (Direction side : Direction.values()) {
            if (left <= 0) break;
            BlockPos next = at.relative(side);
            Solution cold = Waters.draw(level, next, left / (Solutions.SPECIFIC_HEAT * RIVER_RISE_K));
            if (cold.isEmpty() || cold.temperatureK() >= kelvin) continue;
            double rise = Math.min(kelvin - cold.temperatureK(), left / Solutions.heatCapacity(cold));
            Waters.discharge(level, next, cold.atTemperature(cold.temperatureK() + rise));
            left -= rise * Solutions.heatCapacity(cold);
        }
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

    private WasteHeat() {}
}
