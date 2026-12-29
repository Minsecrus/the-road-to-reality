package com.trtr.block;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 按朝北的样子写一次轮廓，得到四个朝向的轮廓；转法与方块状态里的 y 旋转一致。 */
public final class FacingShapes {
    private final Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);

    private FacingShapes(VoxelShape north) {
        VoxelShape shape = north;
        for (Direction facing = Direction.NORTH; shapes.size() < 4; facing = facing.getClockWise()) {
            shapes.put(facing, shape);
            shape = clockwise(shape);
        }
    }

    public static FacingShapes of(VoxelShape north) {
        return new FacingShapes(north);
    }

    public VoxelShape get(Direction facing) {
        return shapes.get(facing);
    }

    private static VoxelShape clockwise(VoxelShape shape) {
        VoxelShape[] turned = {Shapes.empty()};
        shape.forAllBoxes((x0, y0, z0, x1, y1, z1) ->
                turned[0] = Shapes.or(turned[0], Shapes.box(1 - z1, y0, x0, 1 - z0, y1, x1)));
        return turned[0];
    }
}
