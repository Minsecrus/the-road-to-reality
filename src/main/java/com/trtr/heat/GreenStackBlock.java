package com.trtr.heat;

import com.trtr.TRTRBlocks;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.block.entity.FirewoodStackBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

/** 码着晾的湿柴垛：断面深，干到一半变浅；干透了就是一垛木柴。拿火把也点得着，只是先冒一阵白汽。 */
public class GreenStackBlock extends Block implements EntityBlock {
    public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    /** 干了一半。 */
    public static final BooleanProperty HALF = BooleanProperty.create("half_dry");

    public GreenStackBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.Z).setValue(HALF, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS, HALF);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(AXIS, context.getHorizontalDirection().getAxis());
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new GreenStackBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() || type != HeatModule.GREEN_STACK_ENTITY.get() ? null
                : (there, pos, now, entity) -> GreenStackBlockEntity.serverTick(there, pos, (GreenStackBlockEntity) entity);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!FirewoodStackBlock.isTorch(stack)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!player.getAbilities().mayBuild || !level.mayInteract(player, pos)) return ItemInteractionResult.FAIL;
        if (!level.isClientSide()) ignite(level, pos, state);
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    /** 点着：带着剩下的水变成烧着的柴堆。 */
    public static void ignite(Level level, BlockPos pos, BlockState state) {
        double water = level.getBlockEntity(pos) instanceof GreenStackBlockEntity green ? green.waterKg() : 0;
        BlockState stack = TRTRBlocks.FIREWOOD_STACK.get().defaultBlockState().setValue(FirewoodStackBlock.AXIS, state.getValue(AXIS));
        level.setBlock(pos, stack, 3);
        if (level.getBlockEntity(pos) instanceof FirewoodStackBlockEntity heap) heap.wet(water);
        FirewoodStackBlock.ignite(level, pos, stack);
    }

    @Override
    protected float getShadeBrightness(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}
