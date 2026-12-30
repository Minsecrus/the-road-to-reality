package com.trtr.rockbreak;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 木支柱（docs/019 二）：撑住正上方的顶板和它的四邻。可以一根接一根立高。潮湿处会腐朽，涂焦油后不腐。 */
public class TimberPropBlock extends Block {
    /** 圆木柱，底下垫板，顶上柱帽。 */
    private static final VoxelShape SHAPE = Shapes.or(Block.box(5, 1, 5, 11, 14, 11), Block.box(3, 0, 5, 13, 1, 11),
            Block.box(2, 14, 4.5, 14, 16, 11.5));

    public TimberPropBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(TimberRot.TARRED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(TimberRot.TARRED);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected boolean isRandomlyTicking(BlockState state) {
        return !state.getValue(TimberRot.TARRED);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        TimberRot.randomTick(state, level, pos, random);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        return TimberRot.tar(stack, state, level, pos, player);
    }
}
