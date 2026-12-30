package com.trtr.lime;

import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 消化坑（docs/013 石灰）：水桶右键加水，生石灰右键投入（放热，周围 2 格烫伤），
 * 静置 5 分钟陈伏，空手取出石灰膏。
 */
public class SlakingPitBlock extends Block implements EntityBlock, com.trtr.block.Looks.Source {
    /** 敞口的坑，深 5 像素。 */
    private static final VoxelShape SHAPE = Shapes.join(Shapes.block(), Block.box(3, 11, 3, 13, 16, 13), BooleanOp.ONLY_FIRST);

    public SlakingPitBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(com.trtr.block.Looks.FILL, 0));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SlakingPitBlockEntity(pos, state);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        boolean bucket = stack.is(Items.WATER_BUCKET);
        boolean quicklime = stack.is(LimeModule.QUICKLIME.get());
        boolean slaked = stack.is(LimeModule.SLAKED_LIME.get());
        boolean fresh = stack.is(LimeModule.FRESH_LIME_PUTTY.get());
        if (!bucket && !quicklime && !slaked && !fresh) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS;
        }
        if (!(level.getBlockEntity(pos) instanceof SlakingPitBlockEntity pit)) {
            return ItemInteractionResult.FAIL;
        }
        if (bucket) {
            if (pit.addBucket()) {
                player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, new ItemStack(Items.BUCKET)));
                level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.8F, 1.0F);
            }
        } else if (fresh) {
            // 没陈伏够的石灰膏放回坑里接着陈伏（整坑重新计时）。
            if (pit.addFresh(level.getGameTime())) stack.consume(1, player);
        } else if (pit.addLime(Compositions.of(stack), level.getGameTime())) {
            stack.consume(1, player);
            if (quicklime) {
                Scald.at(level, pos);
            }
        } else {
            player.displayClientMessage(Component.translatable(pit.putty() >= SlakingPitBlockEntity.CAPACITY
                    ? "message.trtr.pit_full" : "message.trtr.pit_dry"), true);
            return ItemInteractionResult.CONSUME;
        }
        player.displayClientMessage(pit.status(level.getGameTime()), true);
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof SlakingPitBlockEntity pit) {
            if (pit.putty() > 0 && (pit.aged(level.getGameTime()) || player.isShiftKeyDown())) {
                KnappingMenu.give(player, pit.take(level.getGameTime()));
            }
            player.displayClientMessage(pit.status(level.getGameTime()), true);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof SlakingPitBlockEntity pit) {
            ItemStack rest = pit.take(level.getGameTime());
            if (!rest.isEmpty()) {
                net.minecraft.world.Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), rest);
            }
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<net.minecraft.world.level.block.Block, net.minecraft.world.level.block.state.BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(com.trtr.block.Looks.FILL);
    }

    /** 外观（docs/033）。 */
    @Override
    public net.minecraft.world.level.block.state.BlockState look(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.block.entity.BlockEntity entity) {
        if (!(entity instanceof SlakingPitBlockEntity pit)) {
            return state;
        }
        return state.setValue(com.trtr.block.Looks.FILL, Math.max(
                com.trtr.block.Looks.fill(pit.water(), SlakingPitBlockEntity.WATER_CAPACITY_MOL),
                com.trtr.block.Looks.fill(pit.putty(), SlakingPitBlockEntity.CAPACITY)));
    }
}
