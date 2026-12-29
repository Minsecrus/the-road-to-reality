package com.trtr.block;

import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 皮风箱（docs/012）：出风口朝向坩埚炉，右键压一次给 5 秒鼓风。 */
public class BellowsBlock extends Block {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 10, 15);
    private static final float EXHAUSTION = 0.1F;

    public BellowsBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    /** 出风口朝玩家面对的方向：站在风箱后面，对着炉子放。 */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        Direction facing = state.getValue(FACING);
        BlockPos target = pos.relative(facing);
        level.playSound(null, pos, SoundEvents.PHANTOM_FLAP, SoundSource.BLOCKS, 0.6F, 0.6F);
        if (level.getBlockEntity(target) instanceof CrucibleFurnaceBlockEntity furnace) {
            furnace.pump();
            player.causeFoodExhaustion(EXHAUSTION);
            ((ServerLevel) level).sendParticles(furnace.isLit() ? ParticleTypes.FLAME : ParticleTypes.POOF,
                    target.getX() + 0.5 - facing.getStepX() * 0.55, target.getY() + 0.3,
                    target.getZ() + 0.5 - facing.getStepZ() * 0.55, 3, 0.05, 0.05, 0.05, 0.01);
            player.displayClientMessage(furnace.status(), true);
        } else {
            player.displayClientMessage(Component.translatable("message.trtr.bellows_no_furnace"), true);
        }
        return InteractionResult.CONSUME;
    }
}
