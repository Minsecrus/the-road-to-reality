package com.trtr.organic;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 精馏柱的一节（docs/038）：砌在甑的正上方，一节摞一节，冷凝器架在柱顶那一节的旁边。
 * 没有方块实体：柱子只是甑的一部分，节数由甑来数（VesselBlockEntity.columnSections），
 * 分离的规则在 process.Fractionation。
 */
public class FractionatingColumnBlock extends Block {
    /** 筒身、上下法兰、侧面的视镜凸台。 */
    public static final VoxelShape SHAPE = Shapes.or(
            Block.box(3.5, 1, 3.5, 12.5, 15, 12.5),
            Block.box(2.5, 0, 2.5, 13.5, 1, 13.5),
            Block.box(2.5, 15, 2.5, 13.5, 16, 13.5));

    public FractionatingColumnBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}
