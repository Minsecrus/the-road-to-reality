package com.trtr.environment;

import com.trtr.chem.Solution;
import com.trtr.crafting.KnappingMenu;
import com.trtr.dressing.Grains;
import com.trtr.fluid.FluidItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 中和池、尾矿池的方块（docs/018 污染治理）。中和池：拿石灰右键投料，拿装着废液的容器右键倒进去；
 * 尾矿池：拿尾矿右键放入，空手右键取回沉实的。空手右键都报状态。
 */
public class PondBlock extends Block implements EntityBlock, com.trtr.block.Looks.Source, com.trtr.fluid.InlineDevice.Housing {
    /** 管子接在前后两面。 */
    private static final net.minecraft.world.level.block.state.properties.DirectionProperty FACING = net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
    /** 砖砌的池子，液面比池沿低 3 像素。 */
    private static final VoxelShape SHAPE = Shapes.join(Shapes.block(), box(2, 13, 2, 14, 16, 14), BooleanOp.ONLY_FIRST);

    public PondBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(com.trtr.block.Looks.FILL, 0).setValue(FACING, net.minecraft.core.Direction.NORTH));
    }

    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Override
    public boolean opens(BlockState state, net.minecraft.core.Direction side) {
        return side.getAxis() == state.getValue(FACING).getAxis();
    }

    @Override
    protected BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PondBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() || type != EnvironmentModule.POND_ENTITY.get() ? null
                : (tickLevel, pos, tickState, entity) -> PondBlockEntity.serverTick(tickLevel, pos, tickState, (PondBlockEntity) entity);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty() || !(level.getBlockEntity(pos) instanceof PondBlockEntity pond)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        boolean lime = pond.neutralizing() && stack.is(EnvironmentModule.NEUTRALIZING_LIME);
        boolean liquid = pond.neutralizing() && FluidItems.capacity(stack) > 0 && !FluidItems.content(stack).isEmpty();
        boolean tailings = !pond.neutralizing() && Grains.isTailings(stack);
        boolean sulfur = pond.neutralizing() && stack.is(com.trtr.leadsilver.LeadSilverModule.SULFUR.get());
        if (!lime && !liquid && !tailings && !sulfur) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS;
        }
        if (!level.mayInteract(player, pos)) {
            return ItemInteractionResult.FAIL;
        }
        if (lime || sulfur) {
            if (lime ? pond.addLime() : pond.addSulfur()) {
                stack.consume(1, player);
                level.playSound(null, pos, SoundEvents.SAND_PLACE, SoundSource.BLOCKS, 0.6F, 1.0F);
            } else {
                player.displayClientMessage(Component.translatable("message.trtr.pond_full"), true);
                return ItemInteractionResult.CONSUME;
            }
        } else if (liquid) {
            pond.pour(FluidItems.content(stack));
            if (!player.hasInfiniteMaterials()) {
                FluidItems.setContent(stack, Solution.EMPTY);
            }
            level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.6F, 1.0F);
        } else {
            int accepted = pond.addTailings(stack);
            if (accepted <= 0) {
                player.displayClientMessage(Component.translatable("message.trtr.pond_full"), true);
                return ItemInteractionResult.CONSUME;
            }
            stack.consume(accepted, player);
            level.playSound(null, pos, SoundEvents.MUD_PLACE, SoundSource.BLOCKS, 0.6F, 1.0F);
        }
        player.displayClientMessage(pond.status(), true);
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof PondBlockEntity pond) {
            var taken = new java.util.ArrayList<>(pond.takeTailings(false));
            taken.addAll(pond.dig(false));
            if (taken.isEmpty()) {
                player.displayClientMessage(pond.status(), true);
            } else {
                taken.forEach(stack -> KnappingMenu.give(player, stack));
                level.playSound(null, pos, SoundEvents.MUD_BREAK, SoundSource.BLOCKS, 0.6F, 1.0F);
            }
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof PondBlockEntity pond) {
            var all = new java.util.ArrayList<>(pond.takeTailings(true));
            all.addAll(pond.dig(true));
            for (ItemStack stack : all) {
                Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<net.minecraft.world.level.block.Block, net.minecraft.world.level.block.state.BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(com.trtr.block.Looks.FILL, FACING);
    }

    /** 外观。 */
    @Override
    public net.minecraft.world.level.block.state.BlockState look(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.block.entity.BlockEntity entity) {
        if (!(entity instanceof PondBlockEntity pond)) {
            return state;
        }
        return state.setValue(com.trtr.block.Looks.FILL, pond.neutralizing()
                ? com.trtr.block.Looks.fill(pond.lime(), PondBlockEntity.MAX_LIME)
                : com.trtr.block.Looks.fill(pond.tailingsCount(), com.trtr.process.PollutionRules.TAILINGS_POND_CAPACITY));
    }
}
