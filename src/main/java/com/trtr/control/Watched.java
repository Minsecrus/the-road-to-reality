package com.trtr.control;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 装在控制屏上、事件记录仪看得见的东西：一只表、一盏灯、一台调节器。挨在一起的算一面屏，屏后是一条线槽，不用另外接线。
 */
public interface Watched {
    /** 铭牌上写着什么。 */
    Component plate();

    /** 此刻在刻度的百分之几；通断的东西通是 100、断是 0；不知道是 −1。 */
    byte shows();

    /** 只有通和断两样。 */
    default boolean contact() {
        return false;
    }

    /** 从 pos 起，挨着的一整面屏，近的在前。 */
    static List<BlockPos> wall(Level level, BlockPos pos) {
        List<BlockPos> found = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>(List.of(pos));
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(seen);
        while (!queue.isEmpty()) {
            BlockPos at = queue.poll();
            found.add(at);
            for (Direction side : Direction.values()) {
                BlockPos next = at.relative(side);
                if (level.isLoaded(next) && fits(level.getBlockState(next)) && seen.add(next)) queue.add(next);
            }
        }
        return found;
    }

    /** 拼得进屏里的。 */
    private static boolean fits(BlockState state) {
        return state.getBlock() instanceof WallBlock || state.getBlock() instanceof ControlBlock cabinet && cabinet.kind() != ControlBlock.Kind.POSITIONER;
    }
}
