package com.trtr.water;

import com.trtr.block.Looks;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.InlineDevice;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 串在水管里治水的三样：砂滤器、软水器、生物滤池（docs/058 治水）。前后两面接管子，水从里面穿过去。
 * 空手右键看状况、取出攒下的泥；蹲下右键（或者给一下红石信号）冲洗；软水器拿盐右键装盐。
 */
public class TreatmentBlock extends Block implements EntityBlock, InlineDevice.Housing, Looks.Source {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;

    public enum Kind { SAND, ZEOLITE, STONES }

    final Kind kind;

    public TreatmentBlock(Kind kind, Properties properties) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(POWERED, false).setValue(Looks.FILL, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, POWERED, Looks.FILL);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
    }

    @Override
    public boolean opens(BlockState state, Direction side) {
        return side.getAxis() == state.getValue(FACING).getAxis();
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new TreatmentBlockEntity(pos, state);
    }

    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        return entity instanceof TreatmentBlockEntity treatment ? state.setValue(Looks.FILL, Looks.fill(treatment.shown(), 1)) : state;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof TreatmentBlockEntity treatment) || !treatment.takes(stack)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide()) return ItemInteractionResult.SUCCESS;
        if (treatment.insertItem(stack, false)) {
            stack.consume(1, player);
            level.playSound(null, pos, SoundEvents.SAND_PLACE, SoundSource.BLOCKS, 0.6F, 1);
        }
        player.displayClientMessage(treatment.status(), true);
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof TreatmentBlockEntity treatment) {
            if (player.isShiftKeyDown()) {
                treatment.wash();
            } else {
                for (ItemStack sludge = treatment.extractItem(64, false); !sludge.isEmpty(); sludge = treatment.extractItem(64, false)) KnappingMenu.give(player, sludge);
            }
            player.displayClientMessage(treatment.status(), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    /** 信号来了冲一次。 */
    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moved) {
        boolean powered = level.hasNeighborSignal(pos);
        if (level.isClientSide() || powered == state.getValue(POWERED)) return;
        level.setBlock(pos, state.setValue(POWERED, powered), UPDATE_CLIENTS);
        if (powered && level.getBlockEntity(pos) instanceof TreatmentBlockEntity treatment) treatment.wash();
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!next.is(this) && level.getBlockEntity(pos) instanceof TreatmentBlockEntity treatment) {
            for (ItemStack stack : treatment.empty()) Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
        }
        super.onRemove(state, level, pos, next, moved);
    }

    /** 上面敞着口，不往四周压一圈整块的暗影。 */
    @Override
    protected float getShadeBrightness(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        return 1;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }
}
