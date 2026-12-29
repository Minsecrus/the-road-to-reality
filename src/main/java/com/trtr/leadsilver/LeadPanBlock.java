package com.trtr.leadsilver;

import com.trtr.crafting.KnappingMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
 * 铅锅（docs/013 M3d）：架在篝火或炉子上的铁锅。铅 600 K 就熔，篝火够用。
 * 右键投料（方铅矿、焙砂、木炭、粗铅、锡锭、吃饱的灰皿、熔析饼）；空手舀出一锭；蹲下空手把锅刮干净。
 */
public class LeadPanBlock extends Block implements EntityBlock, com.trtr.block.Looks.Source {
    private static final VoxelShape SHAPE =
            Shapes.join(Block.box(1, 0, 1, 15, 6, 15), Block.box(3, 4, 3, 13, 6, 13), BooleanOp.ONLY_FIRST);

    public LeadPanBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(com.trtr.block.Looks.FILL, 0).setValue(com.trtr.block.Looks.MOLTEN, false));
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new LeadPanBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide() || type != LeadSilverModule.LEAD_PAN_ENTITY.get()) {
            return null;
        }
        return (world, pos, current, entity) -> LeadPanBlockEntity.serverTick(world, pos, (LeadPanBlockEntity) entity);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty() || !LeadPanBlockEntity.accepts(stack)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!player.getAbilities().mayBuild || !level.mayInteract(player, pos)) {
            return ItemInteractionResult.FAIL;
        }
        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof LeadPanBlockEntity pan) {
            if (pan.charge(stack)) {
                stack.consume(1, player);
                level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.4F, 0.8F);
            }
            player.displayClientMessage(pan.status(), true);
        }
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof LeadPanBlockEntity pan) {
            if (player.isShiftKeyDown()) {
                pan.scrape().forEach(stack -> KnappingMenu.give(player, stack));
            } else {
                ItemStack ingot = pan.ladle();
                if (!ingot.isEmpty()) {
                    KnappingMenu.give(player, ingot);
                    level.playSound(null, pos, SoundEvents.BUCKET_FILL_LAVA, SoundSource.BLOCKS, 0.5F, 1.4F);
                }
            }
            player.displayClientMessage(pan.status(), true);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof LeadPanBlockEntity pan) {
            pan.scrape().forEach(stack -> Block.popResource(level, pos, stack));
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<net.minecraft.world.level.block.Block, net.minecraft.world.level.block.state.BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(com.trtr.block.Looks.FILL, com.trtr.block.Looks.MOLTEN);
    }

    /** 外观（docs/033）。 */
    @Override
    public net.minecraft.world.level.block.state.BlockState look(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.block.entity.BlockEntity entity) {
        if (!(entity instanceof LeadPanBlockEntity pan)) {
            return state;
        }
        int fill = com.trtr.block.Looks.fill(pan.contents().totalMoles(), com.trtr.process.LeadSmelting.PAN_CAPACITY_MOL);
        return state.setValue(com.trtr.block.Looks.FILL, fill).setValue(com.trtr.block.Looks.MOLTEN, fill > 0 && pan.molten());
    }
}
