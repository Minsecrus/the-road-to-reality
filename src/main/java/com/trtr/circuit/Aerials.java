package com.trtr.circuit;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

import com.trtr.circuit.solve.Aerial;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

/** 从机器旁边的天线线出发，量整副天线：露在外面有多高，横着拉了多长，总共多少线。 */
public final class Aerials {
    private static final int MOST = 256;

    public static Aerial measure(Level level, BlockPos machine) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> open = new ArrayDeque<>();
        for (Direction side : Direction.values()) {
            BlockPos next = machine.relative(side);
            if (level.isLoaded(next) && level.getBlockState(next).is(CircuitModule.AERIAL_WIRE.get()) && seen.add(next)) open.add(next);
        }
        if (seen.isEmpty()) return Aerial.NONE;
        double top = 0;
        int upright = 1, flat = 0;
        while (!open.isEmpty()) {
            BlockPos at = open.poll();
            // Height above whatever the wire hangs over: a roof below it is as good as the ground, and under one there is no sky.
            top = Math.max(top, at.getY() + 0.5 - level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()));
            for (Direction side : Direction.values()) {
                BlockPos next = at.relative(side);
                if (seen.size() >= MOST || !level.isLoaded(next) || !level.getBlockState(next).is(CircuitModule.AERIAL_WIRE.get()) || !seen.add(next)) continue;
                open.add(next);
                if (side.getAxis() == Direction.Axis.Y) upright++;
                else flat++;
            }
        }
        // The current falls off towards the free end. With a long flat top it is still nearly whole up there.
        double effective = Math.max(0, top) * (0.5 * upright + flat) / (upright + flat);
        return new Aerial(effective, upright + flat);
    }

    private Aerials() {}
}
