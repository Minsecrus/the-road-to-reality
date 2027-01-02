package com.trtr.power;

import java.util.List;

import com.trtr.block.OpenModel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** 滴油杯（{@link DripOilerBlockEntity}）：玻璃里的油看得见几成，空了的一眼认得出。比较器也读得到。 */
public final class DripOilerBlock extends Block implements EntityBlock {
    /** 玻璃里的油：0 空，3 满。 */
    public static final IntegerProperty OIL = IntegerProperty.create("oil", 0, 3);
    private static final VoxelShape SHAPE = Shapes.or(box(5, 4, 5, 11, 14, 11), box(7, 0, 7, 9, 4, 9), box(7, 14, 7, 9, 16, 9));

    public DripOilerBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(OIL, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(OIL);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return OpenModel.SHADE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new DripOilerBlockEntity(pos, state);
    }

    @Override
    @Nullable
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : (world, pos, now, entity) -> {
            if (entity instanceof DripOilerBlockEntity oiler) DripOilerBlockEntity.tick(world, pos, now, oiler);
        };
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        boolean oil = stack.is(com.trtr.engine.EngineModule.LUBRICANTS) || stack.getItem() instanceof com.trtr.petroleum.OilCanItem;
        if (!oil || !(level.getBlockEntity(pos) instanceof DripOilerBlockEntity oiler)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide()) {
            Component said = oiler.oil(player, stack);
            if (said != null) player.displayClientMessage(said, true);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof DripOilerBlockEntity oiler) player.displayClientMessage(oiler.status(), true);
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    /** 瓶里的油跟着走。 */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = super.getDrops(state, params);
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof DripOilerBlockEntity oiler) {
            for (ItemStack drop : drops) if (drop.is(asItem())) drop.applyComponents(oiler.collectComponents());
        }
        return drops;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof DripOilerBlockEntity oiler ? (int) Math.round(15 * oiler.oilMb() / DripOilerBlockEntity.BOTTLE_MB) : 0;
    }
}
