package com.trtr.bloomery;

import com.trtr.block.FacingShapes;
import com.trtr.forge.TongsItem;
import com.trtr.lime.FurnaceCoreBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 炉门（docs/013 竖炉）：砌在炉缸壁上的一块活砖。空手右键拆开或堵上；拆开时鼓风无效。
 * 拆开后用火钳夹出热铁坯（凉了可以空手拿）；拿捅渣的棍子对着拆开的炉门是扒炉，把炉里剩下的东西全扒出来。
 */
public class FurnaceDoorBlock extends Block {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;

    private static final FacingShapes OPEN_SHAPE = FacingShapes.of(FurnaceCoreBlock.mouth(3, 4, 13, 13, 7));

    public FurnaceDoorBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OPEN, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, OPEN);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(OPEN) ? OPEN_SHAPE.get(state.getValue(FACING)) : Shapes.block();
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        boolean tool = TongsItem.isTongs(stack) || BloomeryBlockEntity.isPoker(stack);
        if (!tool || !state.getValue(OPEN)) {
            return TuyereBlock.usePart(stack, level, pos, player, hand);
        }
        BloomeryBlockEntity furnace = BloomeryBlockEntity.find(level, pos);
        if (furnace == null) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS;
        }
        if (TongsItem.isTongs(stack)) {
            furnace.takeBloom(player, hand);
        } else {
            furnace.rakeOut(player, pos.relative(state.getValue(FACING)));
        }
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        BloomeryBlockEntity furnace = BloomeryBlockEntity.find(level, pos);
        // An open door with a bloom behind it: an empty hand reaches for the bloom first.
        if (state.getValue(OPEN) && furnace != null && furnace.hasBloom() && !player.isSecondaryUseActive()) {
            furnace.takeBloom(player, InteractionHand.MAIN_HAND);
            return InteractionResult.CONSUME;
        }
        swing(level, pos, state);
        if (furnace != null) {
            player.displayClientMessage(furnace.status(), true);
        }
        return InteractionResult.CONSUME;
    }

    /** 拆下这块活砖，或者堵回去。 */
    public static void swing(Level level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state.cycle(OPEN), 3);
        level.playSound(null, pos, SoundEvents.STONE_PLACE, SoundSource.BLOCKS, 0.8F, state.getValue(OPEN) ? 0.8F : 1.1F);
    }

    /** 模型不是实心立方体：不按整块给邻面压环境光暗影（见 {@link com.trtr.block.OpenModel}）。 */
    @Override
    protected float getShadeBrightness(net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}
