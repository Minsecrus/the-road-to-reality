package com.trtr.bloomery;

import com.trtr.block.FacingShapes;
import com.trtr.lime.FurnaceCoreBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 风口砖（docs/013 竖炉）：砌在炉缸一侧的壁上，孔朝外，风箱对着它。
 * 右键与出渣口一样：投料、火把点火、空手看炉况。
 */
public class TuyereBlock extends Block implements EntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;

    private static final FacingShapes SHAPE = FacingShapes.of(FurnaceCoreBlock.mouth(6, 5, 10, 9, 7));

    public TuyereBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE.get(state.getValue(FACING));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TuyereBlockEntity(pos, state);
    }

    /** 炉体部件上的通用操作：投料、点火。返回 PASS 表示这件物品与炉子无关。 */
    static ItemInteractionResult usePart(ItemStack stack, Level level, BlockPos pos, Player player, InteractionHand hand) {
        if (stack.isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!player.getAbilities().mayBuild || !level.mayInteract(player, pos)) {
            return ItemInteractionResult.FAIL;
        }
        BloomeryBlockEntity furnace = BloomeryBlockEntity.find(level, pos);
        if (furnace == null || !furnace.handles(stack)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS;
        }
        furnace.use(stack, player, hand);
        player.displayClientMessage(furnace.status(), true);
        return ItemInteractionResult.CONSUME;
    }

    static InteractionResult showStatus(Level level, BlockPos pos, Player player) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        BloomeryBlockEntity furnace = BloomeryBlockEntity.find(level, pos);
        if (furnace != null && !player.isShiftKeyDown() && furnace.open(player)) return InteractionResult.CONSUME;
        player.displayClientMessage(furnace == null ? Component.translatable("message.trtr.bloomery.no_furnace")
                : furnace.status(), true);
        return InteractionResult.CONSUME;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        return usePart(stack, level, pos, player, hand);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return showStatus(level, pos, player);
    }
}
