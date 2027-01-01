package com.trtr.handwork;

import com.mojang.serialization.MapCodec;
import com.trtr.block.Looks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/**
 * 搁在水里的筛子（docs/056）：拿筛子右键水面放下，倒进碎矿，空手摇。泥沙一层层淡下去，矿粒留在筛里。
 * 它就是那件物品，耐久记在方块实体里；整只连同里面的东西由客户端的渲染器画，摇的时候一起晃。
 */
public class RestingSieveBlock extends HandworkBlock implements SimpleWaterloggedBlock, Looks.Source {
    public static final MapCodec<RestingSieveBlock> CODEC = simpleCodec(RestingSieveBlock::new);
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    /** 筛里还有几成泥沙；0 是没有待洗的料。 */
    public static final IntegerProperty SILT = IntegerProperty.create("silt", 0, HandWork.PARTS);
    public static final VoxelShape SHAPE = Block.box(1, 11, 1, 15, 15.5, 15);
    private static final VoxelShape INSIDE = Block.box(2, 12, 2, 14, 15, 14);
    private static final VoxelShape WASHED = Block.box(8, 12, 2, 14, 15, 14);

    public RestingSieveBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(WATERLOGGED, false).setValue(SILT, 0));
    }

    @Override
    protected MapCodec<RestingSieveBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WATERLOGGED, SILT);
    }

    @Override
    public HandWork work() {
        return HandWork.WASH;
    }

    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        HandworkBlockEntity bench = (HandworkBlockEntity) entity;
        return state.setValue(SILT, bench.raw().isEmpty() ? 0 : HandWork.PARTS - Integer.bitCount(bench.worked()));
    }

    @Override
    VoxelShape spot(BlockState state, HandworkBlockEntity bench, HandworkBlockEntity.Act act, @Nullable Vec3 aim) {
        return switch (act) {
            case WORK -> SHAPE;
            case TAKE -> WASHED;
            default -> INSIDE;
        };
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbor, LevelAccessor level, BlockPos pos,
            BlockPos neighborPos) {
        if (state.getValue(WATERLOGGED)) level.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        return super.updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        return level.getBlockEntity(pos) instanceof HandworkBlockEntity bench ? bench.sieve().copy() : ItemStack.EMPTY;
    }

    /** 把手里的筛子搁到这格水里。 */
    public static void rest(Level level, BlockPos water, Player player, ItemStack held) {
        level.setBlock(water, HandworkModule.RESTING_SIEVE.get().defaultBlockState().setValue(WATERLOGGED, true), Block.UPDATE_ALL);
        if (level.getBlockEntity(water) instanceof HandworkBlockEntity bench) bench.rest(player, held);
    }
}
