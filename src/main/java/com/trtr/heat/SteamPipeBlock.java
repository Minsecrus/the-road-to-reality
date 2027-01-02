package com.trtr.heat;

import com.trtr.fluid.ConnectedBlock;
import com.trtr.process.PipeFlow;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * 汽管（docs/059）。细的走生汽：熟铁厚壁，五十毫米，锅炉直接往里送。粗的走乏汽：一百毫米，压力低、汽胀得大，非粗不可。
 * 两种不相通，中间要隔一台蒸汽机或者一只减压阀。光着的管子一路散热、一路凝水；右键包上毡，热只散一成。
 */
public class SteamPipeBlock extends ConnectedBlock {
    public static final BooleanProperty LAGGED = com.trtr.fluid.PipeBlock.LAGGED;
    private final boolean live;
    private final PipeFlow.Bore bore;

    public SteamPipeBlock(Properties properties, boolean live) {
        super(properties, live ? box(6, 6, 6, 10, 10, 10) : box(4, 4, 4, 12, 12, 12), side -> arm(side, live ? 2 : 4));
        this.live = live;
        this.bore = new PipeFlow.Bore(live ? 0.05 : 0.1, 100);
        registerDefaultState(defaultBlockState().setValue(LAGGED, false));
    }

    public boolean live() {
        return live;
    }

    public PipeFlow.Bore bore() {
        return bore;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LAGGED);
    }

    @Override
    protected boolean connects(LevelAccessor level, BlockPos neighbourPos, BlockState neighbour, Direction side) {
        return joins(level, neighbourPos, neighbour, side, live);
    }

    /** 走 live 这种汽的管子，往 side 迈一步碰到的 neighbour 接不接得上。 */
    static boolean joins(LevelAccessor level, BlockPos pos, BlockState neighbour, Direction side, boolean live) {
        if (neighbour.getBlock() instanceof SteamPipeBlock pipe) return pipe.live == live;
        if (neighbour.getBlock() instanceof SteamValveBlock) return true;
        BlockEntity entity = neighbour.hasBlockEntity() ? level.getBlockEntity(pos) : null;
        return entity instanceof SteamPort port ? port.joins(live, side.getOpposite()) : !live && entity instanceof WasteHeat.Taker taker && !taker.discards();
    }

    @Override
    protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        SteamMains.changed();
        return super.updateShape(state, side, neighbour, level, pos, neighbourPos);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moved) {
        super.onPlace(state, level, pos, old, moved);
        SteamMains.changed();
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        super.onRemove(state, level, pos, next, moved);
        if (!next.is(this) && level instanceof ServerLevel server) SteamMains.broken(server, pos);
        SteamMains.changed();
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return wrap(stack, state, level, pos, player);
    }

    /** 拿毡把管子包上。别的管子（{@link com.trtr.fluid.PipeBlock}）也用它。 */
    public static ItemInteractionResult wrap(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player) {
        if (!stack.is(com.trtr.life.LifeGaps.FELT.get()) || state.getValue(LAGGED)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!player.getAbilities().mayBuild || !level.mayInteract(player, pos)) return ItemInteractionResult.FAIL;
        if (!level.isClientSide()) {
            level.setBlock(pos, state.setValue(LAGGED, true), 3);
            level.playSound(null, pos, SoundEvents.WOOL_PLACE, SoundSource.BLOCKS, 0.8F, 1.0F);
            stack.consume(1, player);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) player.displayClientMessage(SteamMains.status(server, pos), true);
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
