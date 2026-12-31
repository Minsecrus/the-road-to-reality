package com.trtr.radiation;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 夜光牌：贴在墙上、地上、顶上的一块小铁牌。 */
public class LuminousPlateBlock extends FaceAttachedHorizontalDirectionalBlock {
    private static final MapCodec<LuminousPlateBlock> CODEC = simpleCodec(LuminousPlateBlock::new);

    public LuminousPlateBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(FACE, AttachFace.WALL));
    }

    @Override
    protected MapCodec<LuminousPlateBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, FACE);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(FACE)) {
            case FLOOR -> box(3, 0, 3, 13, 1, 13);
            case CEILING -> box(3, 15, 3, 13, 16, 13);
            case WALL -> switch (state.getValue(FACING)) {
                case SOUTH -> box(3, 3, 0, 13, 13, 1);
                case WEST -> box(15, 3, 3, 16, 13, 13);
                case EAST -> box(0, 3, 3, 1, 13, 13);
                default -> box(3, 3, 15, 13, 13, 16);
            };
        };
    }
}
