package com.trtr.ironworks;

import com.trtr.block.FacingShapes;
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
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 鼓风炉壁上的部件（docs/014）：风口、出铁口、出渣口砌在炉缸那一层的炉壁里，料钟盖在炉口正中。
 * 自己没有状态，操作都转给所属的炉缸。FACING 朝外（放置时朝向玩家）。
 */
public class FurnacePartBlock extends Block {
    public enum Part { TUYERE, TAP_HOLE, SLAG_NOTCH, BELL }

    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty LIT = BlockStateProperties.LIT;

    private final Part part;
    private final FacingShapes shape;

    public FurnacePartBlock(Properties properties, Part part) {
        super(properties);
        this.part = part;
        this.shape = FacingShapes.of(switch (part) {
            case TUYERE -> Outlines.TUYERE;
            case TAP_HOLE -> Outlines.TAP_HOLE;
            case SLAG_NOTCH -> Outlines.SLAG_NOTCH;
            case BELL -> Outlines.CHARGING_BELL;
        });
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LIT, false));
    }

    public Part part() {
        return part;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape.get(state.getValue(FACING));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (stack.isEmpty() || part != Part.BELL) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide()) {
            BlastFurnaceBlockEntity furnace = BlastFurnaceBlockEntity.owning(level, pos);
            if (furnace == null) {
                player.displayClientMessage(Component.translatable("message.trtr.blast_furnace.no_furnace"), true);
            } else {
                furnace.charge(stack, player);
                player.displayClientMessage(furnace.status(), true);
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        BlastFurnaceBlockEntity furnace = BlastFurnaceBlockEntity.owning(level, pos);
        if (furnace == null) {
            player.displayClientMessage(Component.translatable("message.trtr.blast_furnace.no_furnace"), true);
            return InteractionResult.CONSUME;
        }
        switch (part) {
            case TAP_HOLE -> player.displayClientMessage(furnace.tap(pos), true);
            case SLAG_NOTCH -> player.displayClientMessage(furnace.tapSlag(pos), true);
            default -> {
                if (player.isShiftKeyDown() || !com.trtr.scene.BlastMenu.open(player, furnace, pos)) player.displayClientMessage(furnace.status(), true);
            }
        }
        return InteractionResult.CONSUME;
    }
}
