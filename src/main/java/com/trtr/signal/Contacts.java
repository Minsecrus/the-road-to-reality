package com.trtr.signal;

import com.trtr.process.CurrentLoop;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 开关设备上的那几个接线端：顶上一对辅助触点，说自己动作了没有；别的面接上仪表线就是听命令的。
 * 控制回路自带一节电池，主回路没电的时候照样报得出来、叫得动。
 */
public final class Contacts {
    /** 顶上的触点此刻合不合。状态一变就叫一次，线那头的灯当场就知道。 */
    public static void tell(Level level, BlockPos pos, boolean closed) {
        if (!(level instanceof ServerLevel server)) return;
        SignalLines lines = SignalLines.get(server);
        if (meets(server, pos, Direction.UP)) lines.set(pos, Direction.UP, SignalLines.Terminal.contact(closed));
        else lines.detach(pos, Direction.UP);
    }

    /** 除了顶上，哪一面的线那头有触点合着。每秒问一次，顺便把端子接上；线那头一动作还会当场叫 {@link SignalLines.Listener}。 */
    public static boolean told(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel server)) return false;
        boolean told = false;
        for (Direction side : Direction.values()) if (side != Direction.UP) told |= told(server, pos, side);
        return told;
    }

    /** 这一面听着的触点合着没有。线那头不是触点，是一只送读数的表，线上有电流也不算数。 */
    public static boolean told(ServerLevel level, BlockPos pos, Direction side) {
        SignalLines lines = SignalLines.get(level);
        if (!meets(level, pos, side)) {
            lines.detach(pos, side);
            return false;
        }
        lines.set(pos, side, SignalLines.Terminal.receiver(true));
        return lines.milliamps(pos, side) > CurrentLoop.DEAD_MA && lines.others(pos, side).stream().anyMatch(face -> lines.role(face) == SignalLines.Role.CONTACT);
    }

    /** 这一面外头有仪表线，或者别的表的端子。 */
    public static boolean meets(Level level, BlockPos pos, Direction side) {
        BlockPos next = pos.relative(side);
        if (!level.isLoaded(next)) return true;
        BlockState state = level.getBlockState(next);
        return state.getBlock() instanceof SignalWireBlock || state.getBlock() instanceof SignalPort device && device.port(state, side.getOpposite());
    }

    private Contacts() {}
}
