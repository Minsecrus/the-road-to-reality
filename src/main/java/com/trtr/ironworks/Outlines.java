package com.trtr.ironworks;

import com.trtr.lime.FurnaceCoreBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 本模块各方块朝北时的轮廓（像素）：跟着 scripts/ironworks_models.py 里的模型走，小零件从略。 */
final class Outlines {
    // ---- 砌在炉墙里的部件：整格挖出炉口
    static final VoxelShape BEEHIVE_OVEN = FurnaceCoreBlock.mouth(4, 1, 12, 12, 2);
    static final VoxelShape BYPRODUCT_OVEN = FurnaceCoreBlock.mouth(4, 2, 12, 13, 2);
    static final VoxelShape BLAST_FURNACE_HEARTH = FurnaceCoreBlock.mouth(6, 7, 10, 10, 4);
    static final VoxelShape TUYERE = FurnaceCoreBlock.mouth(6, 6, 10, 10, 6);
    static final VoxelShape TAP_HOLE = FurnaceCoreBlock.mouth(4, 1, 12, 6, 2);
    static final VoxelShape SLAG_NOTCH = FurnaceCoreBlock.mouth(6, 6, 10, 10, 4);
    static final VoxelShape HOT_BLAST_STOVE = FurnaceCoreBlock.mouth(4, 4, 12, 12, 2);
    static final VoxelShape PUDDLING_FURNACE = FurnaceCoreBlock.mouth(4, 5, 12, 11, 2);
    static final VoxelShape CRUCIBLE_STEEL_FURNACE = FurnaceCoreBlock.mouth(5, 3, 11, 7, 3);
    static final VoxelShape OPEN_HEARTH = FurnaceCoreBlock.mouth(1, 5, 15, 10, 2);

    // ---- 料钟、铸床、料堆
    static final VoxelShape CHARGING_BELL = Shapes.or(box(0, 0, 0, 16, 1.5, 16), Shapes.join(box(1, 1.5, 1, 15, 12.5, 15),
            box(3.5, 6, 3.5, 12.5, 12.5, 12.5), BooleanOp.ONLY_FIRST), box(0, 12.5, 7, 16, 15.5, 9));
    static final VoxelShape SAND_BED = Shapes.join(Shapes.block(),
            Shapes.or(box(5, 12, 0, 11, 16, 16), box(3, 12, 4, 13, 16, 12)), BooleanOp.ONLY_FIRST);
    static final VoxelShape HEAP = Shapes.or(box(0, 0, 0, 16, 13, 16), box(1, 13, 1, 15, 14, 15), box(2, 14, 2, 14, 15, 14),
            box(4, 15, 4, 12, 16, 12));

    // ---- 转炉与锅炉
    static final VoxelShape CONVERTER = Shapes.or(box(0, 0, 2, 16, 1, 14), box(0, 1, 4, 2, 10, 12), box(14, 1, 4, 16, 10, 12),
            box(2.5, 1, 2.5, 13.5, 11, 13.5), box(4, 11, 4, 12, 15.5, 12), box(6, 1, 0, 10, 3, 3));
    static final VoxelShape COPPER_BOILER = Shapes.or(box(0, 0, 0, 16, 7, 16), box(1, 7, 1, 15, 11, 15), box(2, 11, 2, 14, 13, 14),
            box(4, 13, 4, 12, 16, 12));
    static final VoxelShape IRON_BOILER = Shapes.or(box(1, 0, 1, 15, 5, 15), box(1, 5, 1, 15, 14.5, 15.75), box(5.5, 14.5, 6.5, 10.5, 16, 11.5));
    static final VoxelShape STEEL_BOILER = Shapes.or(box(0, 0, 0, 16, 11, 16), box(0, 11, 4.5, 16, 16, 9.5), box(6, 11, 10.5, 11, 16, 14.5));

    // ---- 机器
    static final VoxelShape PISTON_BLOWER = Shapes.or(box(0, 0, 1, 16, 2, 15), box(3, 2, 3.5, 13, 10.5, 14.5), box(1, 2, 8, 15, 15.75, 10),
            box(5, 2, 0, 11, 8, 4));
    static final VoxelShape ROLLING_MILL = Shapes.or(box(0, 0, 1, 16, 1.5, 15), box(1.5, 1.5, 3.5, 14.5, 14.5, 12.5),
            box(4.5, 1.5, 1, 11.5, 6.75, 15), box(1.5, 14.5, 6, 14.5, 16, 10));
    static final VoxelShape ATMOSPHERIC_ENGINE = Shapes.or(box(0, 0, 2, 16, 2.25, 14), box(0.5, 2.25, 4, 8, 8.75, 12),
            box(8, 2.25, 4, 10, 13, 12), box(0.5, 11, 7, 16, 16, 9), box(12.5, 2.25, 6.5, 16, 11, 9.5));
    static final VoxelShape WATT_ENGINE = Shapes.or(box(0, 0, 1, 16, 2, 15), box(0, 2, 4.5, 7, 9.25, 11.5), box(6.75, 2, 6.5, 9.25, 13, 9.5),
            box(1.5, 12.5, 7, 14.5, 15.5, 9), box(9, 2, 6.5, 16, 9, 11.25), box(6, 2, 2, 11, 7, 5.5));
    static final VoxelShape HIGH_PRESSURE_ENGINE = Shapes.or(box(0, 0, 1, 16, 2.5, 15), box(0.5, 2.5, 5, 7, 10.5, 11),
            box(7, 2.5, 4, 16, 10.5, 14), box(2.5, 10.5, 6.5, 5, 16, 9.5));
    static final VoxelShape COMPOUND_ENGINE = Shapes.or(box(0, 0, 1, 16, 2, 15), box(0.5, 2, 2.5, 15.5, 10, 13.5), box(1, 10, 4, 15, 15.5, 12.25));
    static final VoxelShape STEAM_TURBINE = Shapes.or(box(0, 0, 1, 16, 2, 15), box(1, 2, 2, 15, 13, 14), box(3.5, 13, 6, 7.5, 15.75, 10));
    static final VoxelShape TREADLE_LATHE = Shapes.or(box(1, 0, 4, 15, 8, 12.5), box(0, 8, 4, 16, 9.5, 12.5), box(1, 9.5, 5, 14.5, 13.5, 11.5));
    static final VoxelShape BORING_MILL = Shapes.or(box(0, 0, 1, 16, 4, 15), box(0, 4, 3.5, 16, 13.5, 12.5));
    static final VoxelShape SCREW_LATHE = Shapes.or(box(0.5, 0, 4, 15.5, 6, 13), box(0, 6, 4, 16, 8.5, 13), box(0, 8.5, 4, 16, 13, 12.5),
            box(0.5, 4.5, 2, 15.5, 9, 4));
    static final VoxelShape PLANER = Shapes.or(box(3, 0, 0, 13, 6.5, 16), box(1, 0, 7, 15, 15.5, 12), box(6, 6.5, 3, 10, 13.75, 7));
    static final VoxelShape GRINDER = Shapes.or(box(2, 0, 3, 14, 6, 14), box(0.5, 6, 2, 15.5, 7, 9), box(3.5, 6, 6, 12.5, 14, 14));

    private static VoxelShape box(double x0, double y0, double z0, double x1, double y1, double z1) {
        return Block.box(x0, y0, z0, x1, y1, z1);
    }

    private Outlines() {}
}
