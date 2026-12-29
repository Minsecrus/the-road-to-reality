package com.trtr.power;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 按朝向转好的外形。传入的外形以朝北为准，与方块模型的基准朝向一致。 */
public final class FacingShapes {
    private final Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);

    public FacingShapes(VoxelShape north) {
        VoxelShape shape = north;
        for (Direction facing : new Direction[] {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
            shapes.put(facing, shape);
            shape = clockwise(shape);
        }
    }

    public VoxelShape get(Direction facing) {
        return shapes.get(facing);
    }

    /** 俯视顺时针转 90°：朝北变朝东。 */
    public static VoxelShape clockwise(VoxelShape shape) {
        VoxelShape[] turned = {Shapes.empty()};
        shape.forAllBoxes((x0, y0, z0, x1, y1, z1) ->
                turned[0] = Shapes.or(turned[0], Shapes.box(1 - z1, y0, x0, 1 - z0, y1, x1)));
        return turned[0];
    }

    /** 掉头：正面朝着玩家的机器，FACING 记的是玩家面对的方向，模型和外形都要反过来。 */
    public static VoxelShape turnedAround(VoxelShape shape) {
        return clockwise(clockwise(shape));
    }
}
