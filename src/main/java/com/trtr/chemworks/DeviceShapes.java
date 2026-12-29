package com.trtr.chemworks;

import java.util.EnumMap;
import java.util.Map;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 化工设备的外形（正面朝北）。与 scripts/generate_m4b_chemworks_data.py 里的模型同步：改了模型的盒子，这里也要改，
 * 游戏测试 deviceShapesFollowTheirModels 核对两边的外廓。
 */
final class DeviceShapes {
    /** 两侧和背面接气管的短管。 */
    private static final VoxelShape STUBS = Shapes.or(Block.box(0, 6, 6, 16, 10, 10), Block.box(6, 6, 8, 10, 10, 16));

    static final VoxelShape NITRE_BED = Shapes.join(
            Shapes.or(Block.box(1, 0, 1, 15, 10, 15), Block.box(0, 0, 0, 2, 11, 2), Block.box(14, 0, 0, 16, 11, 2),
                    Block.box(0, 0, 14, 2, 11, 16), Block.box(14, 0, 14, 16, 11, 16)),
            Block.box(2, 9, 2, 14, 11, 14), BooleanOp.ONLY_FIRST);
    static final VoxelShape BELL_JAR = Shapes.or(Block.box(2, 0, 2, 14, 1, 14), Block.box(3, 1, 3, 13, 10, 13),
            Block.box(4, 10, 4, 12, 12, 12), Block.box(6, 12, 6, 10, 15, 10));
    static final VoxelShape LEAD_CHAMBER = Shapes.block();
    static final VoxelShape GLOVER_TOWER = Shapes.or(STUBS, Block.box(1, 0, 1, 15, 3, 15), Block.box(2, 3, 2, 14, 16, 14),
            Block.box(1, 12, 1, 15, 14, 15));
    static final VoxelShape GAY_LUSSAC_TOWER = Shapes.or(STUBS, Block.box(2, 0, 2, 14, 2, 14), Block.box(3, 2, 3, 13, 14, 13),
            Block.box(5, 14, 5, 11, 15, 11), Block.box(6, 15, 6, 10, 16, 10), Block.box(6, 3, 0, 10, 13, 3));
    static final VoxelShape CONTACT_CONVERTER = Shapes.or(STUBS, Block.box(3, 0, 3, 5, 3, 5), Block.box(11, 0, 3, 13, 3, 5),
            Block.box(3, 0, 11, 5, 3, 13), Block.box(11, 0, 11, 13, 3, 13), Block.box(1, 3, 5, 15, 13, 11),
            Block.box(2, 3, 2, 14, 13, 14), Block.box(5, 3, 1, 11, 13, 15), Block.box(4, 13, 4, 12, 14, 12),
            Block.box(5, 14, 5, 11, 15, 11), Block.box(6, 15, 6, 10, 16, 10));
    static final VoxelShape CARBONATING_TOWER = Shapes.or(STUBS, Block.box(1, 0, 1, 15, 2, 15), Block.box(3, 2, 3, 13, 16, 13),
            Block.box(5, 2, 0, 11, 4, 3));
    static final VoxelShape BLEACH_CHAMBER = Shapes.or(Block.box(0, 0, 0, 16, 13, 16), Block.box(0, 13, 3, 16, 14, 13),
            Block.box(0, 14, 6, 16, 15, 10));
    /** 炉口是空的，盛硫磺的铁盘在里面。 */
    static final VoxelShape SULFUR_BURNER = Shapes.or(
            Shapes.join(Block.box(0, 0, 0, 16, 13, 16), Block.box(3, 3, 0, 13, 10, 7), BooleanOp.ONLY_FIRST),
            Block.box(4, 3, 1, 12, 4, 6), Block.box(2, 13, 2, 14, 14, 14), Block.box(5, 14, 5, 11, 16, 11));
    static final VoxelShape CEMENT_KILN = Shapes.or(Block.box(2, 2, 0, 14, 14, 2), Block.box(2, 0, 1, 5, 2, 15),
            Block.box(11, 0, 1, 14, 2, 15), Block.box(2, 2, 11, 14, 14, 13), Block.box(3, 3, 2, 13, 13, 15),
            Block.box(0, 5, 7, 16, 11, 9), Block.box(3, 1, 7, 13, 15, 9), Block.box(5, 0, 7, 11, 16, 9),
            Block.box(6, 6, 15, 10, 10, 16), Block.box(5, 12, 12, 11, 16, 16));

    /** 北向的外形绕竖轴转到四个朝向。 */
    static Map<Direction, VoxelShape> facings(VoxelShape north) {
        Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);
        VoxelShape current = north;
        for (Direction direction : new Direction[] {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
            shapes.put(direction, current);
            VoxelShape[] turned = {Shapes.empty()};
            current.forAllBoxes((x0, y0, z0, x1, y1, z1) ->
                    turned[0] = Shapes.or(turned[0], Shapes.box(1 - z1, y0, x0, 1 - z0, y1, x1)));
            current = turned[0].optimize();
        }
        return shapes;
    }

    private DeviceShapes() {}
}
