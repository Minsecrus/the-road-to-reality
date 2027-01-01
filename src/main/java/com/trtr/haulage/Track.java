package com.trtr.haulage;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** 顺着轨道往前看：从哪一格、朝哪一头出去，下一格在哪里。道岔照它此刻扳到的那一边走。 */
public final class Track {
    /** 站在 rail 这格上，朝 heading 那一头走。 */
    public record Step(BlockPos rail, Direction heading) {
        public Step back() {
            return new Step(rail, heading.getOpposite());
        }
    }

    @Nullable
    static RailShape shape(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.getBlock() instanceof BaseRailBlock rail ? rail.getRailDirection(state, level, pos, null) : null;
    }

    /** 这种轨的两个口。 */
    static Direction[] exits(RailShape shape) {
        return switch (shape) {
            case NORTH_SOUTH, ASCENDING_NORTH, ASCENDING_SOUTH -> new Direction[] {Direction.NORTH, Direction.SOUTH};
            case EAST_WEST, ASCENDING_EAST, ASCENDING_WEST -> new Direction[] {Direction.EAST, Direction.WEST};
            case SOUTH_EAST -> new Direction[] {Direction.SOUTH, Direction.EAST};
            case SOUTH_WEST -> new Direction[] {Direction.SOUTH, Direction.WEST};
            case NORTH_WEST -> new Direction[] {Direction.NORTH, Direction.WEST};
            case NORTH_EAST -> new Direction[] {Direction.NORTH, Direction.EAST};
        };
    }

    private static boolean rises(RailShape shape, Direction to) {
        return shape == RailShape.ASCENDING_EAST && to == Direction.EAST || shape == RailShape.ASCENDING_WEST && to == Direction.WEST
                || shape == RailShape.ASCENDING_NORTH && to == Direction.NORTH || shape == RailShape.ASCENDING_SOUTH && to == Direction.SOUTH;
    }

    /** 下一格；轨道断了、到头了是 null。没加载的地方也是 null，除非 reading：把那里读进来看。 */
    @Nullable
    public static Step next(Level level, Step at, boolean reading) {
        RailShape shape = shape(level, at.rail());
        if (shape == null) return null;
        BlockPos out = at.rail().relative(at.heading());
        if (rises(shape, at.heading())) out = out.above();
        if (!reading && !level.isLoaded(out)) return null;
        RailShape there = shape(level, out);
        if (there == null) there = shape(level, out = out.below());
        if (there == null) return null;
        Direction[] exits = exits(there);
        Direction back = at.heading().getOpposite();
        // Coming up onto a slope from its lower end, or a curve from either arm: out by the other end.
        return exits[0] == back ? new Step(out, exits[1]) : exits[1] == back ? new Step(out, exits[0]) : null;
    }

    /** 这辆车此刻朝 way 走，会从哪一头出去；不在轨上是 null。 */
    @Nullable
    public static Step under(AbstractMinecart cart, Vec3 way) {
        BlockPos rail = cart.getCurrentRailPosition();
        RailShape shape = shape(cart.level(), rail);
        if (shape == null) return null;
        Direction[] exits = exits(shape);
        double first = way.x * exits[0].getStepX() + way.z * exits[0].getStepZ(), second = way.x * exits[1].getStepX() + way.z * exits[1].getStepZ();
        return new Step(rail, first >= second ? exits[0] : exits[1]);
    }

    private Track() {}
}
