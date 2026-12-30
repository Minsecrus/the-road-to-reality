package com.trtr.dressing;

import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.process.Dressing;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 分拣台（docs/019 手选）：拿整块矿右键，得到"选过的矿块"，去掉 30% 的脉石，矿物损失 2%。
 * 每块矿只能选一次，碎了的不能选。挑出的废石攒在台上，每选三块掉出一块散石（可以摆回地上成堆）。
 */
public class SortingTableBlock extends Block {
    /** 台上攒着的废石，三份凑成一块散石。 */
    public static final IntegerProperty WASTE = IntegerProperty.create("waste", 0, 2);
    private static final VoxelShape SHAPE = Shapes.or(Block.box(0, 9.5, 0, 16, 12.5, 16), Block.box(1, 0, 1, 3, 9.5, 3),
            Block.box(13, 0, 1, 15, 9.5, 3), Block.box(1, 0, 13, 3, 9.5, 15), Block.box(13, 0, 13, 15, 9.5, 15));

    public SortingTableBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(WASTE, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WASTE);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** 手选一块矿：返回选过的矿块；不是整块矿或已经选过返回空。 */
    public static ItemStack pick(ItemStack chunk) {
        if (!Grains.isChunk(chunk) || Grains.handPicked(chunk)) {
            return ItemStack.EMPTY;
        }
        Dressing.Split split = Dressing.handPick(Compositions.of(chunk));
        ItemStack picked = chunk.copyWithCount(1);
        picked.set(TRTRComponents.COMPOSITION.get(), Composition.of(split.concentrate()));
        picked.set(DressingModule.HAND_PICKED.get(), true);
        return picked;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        boolean chunk = Grains.isChunk(stack);
        if (!chunk && !Grains.isMaterial(stack)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS;
        }
        ItemStack picked = pick(stack);
        if (picked.isEmpty()) {
            player.displayClientMessage(Component.translatable(
                    chunk ? "message.trtr.sorting_already" : "message.trtr.sorting_needs_chunk"), true);
            return ItemInteractionResult.CONSUME;
        }
        stack.shrink(1);
        KnappingMenu.give(player, picked);
        int waste = state.getValue(WASTE) + 1;
        if (waste > 2) {
            waste = 0;
            if (!dump(level, pos)) Block.popResource(level, pos.above(), new ItemStack(TRTRItems.LOOSE_STONE.get()));
        }
        level.setBlock(pos, state.setValue(WASTE, waste), 3);
        level.playSound(null, pos, SoundEvents.STONE_HIT, SoundSource.BLOCKS, 0.6F, 1.1F);
        return ItemInteractionResult.CONSUME;
    }

    /** 挑出来的废石堆在台子旁边：先往已有的废石堆上加一层，没有就在空着的一侧起一堆。没地方返回 false。 */
    public static boolean dump(Level level, BlockPos table) {
        com.trtr.rockbreak.RubbleBlock dump = DressingModule.WASTE_DUMP.get();
        for (net.minecraft.core.Direction side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            BlockPos pos = table.relative(side);
            BlockState there = level.getBlockState(pos);
            if (there.is(dump) && there.getValue(com.trtr.rockbreak.RubbleBlock.LAYERS) < com.trtr.rockbreak.RubbleBlock.MAX_LAYERS) {
                level.setBlock(pos, dump.withLayers(there.getValue(com.trtr.rockbreak.RubbleBlock.LAYERS) + 1), 3);
                return true;
            }
        }
        for (net.minecraft.core.Direction side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            BlockPos pos = table.relative(side);
            if (level.getBlockState(pos).isAir() && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), net.minecraft.core.Direction.UP)) {
                level.setBlock(pos, dump.withLayers(1), 3);
                return true;
            }
        }
        return false;
    }
}
