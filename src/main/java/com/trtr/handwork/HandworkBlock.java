package com.trtr.handwork;

import com.trtr.interaction.WorkSpots;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** 手工活的工位：点一下的事都交给方块实体，打掉时上面的东西原样掉出来。 */
public abstract class HandworkBlock extends BaseEntityBlock implements WorkSpots.Source {
    protected HandworkBlock(Properties properties) {
        super(properties);
    }

    public abstract HandWork work();

    /** 这一下落在哪一份上；默认挨个做。 */
    int nextPart(BlockState state, int worked, Vec3 at) {
        return Integer.numberOfTrailingZeros(~worked);
    }

    /** 放料、干活、取成品时各亮哪个部位。 */
    abstract VoxelShape spot(BlockState state, HandworkBlockEntity bench, HandworkBlockEntity.Act act, @Nullable Vec3 aim);

    @Override
    @Nullable
    public VoxelShape workSpot(BlockState state, Level level, BlockPos pos, Player player, @Nullable Vec3 aim) {
        if (!(level.getBlockEntity(pos) instanceof HandworkBlockEntity bench)) return null;
        for (InteractionHand hand : InteractionHand.values()) {
            HandworkBlockEntity.Act act = bench.act(player, hand);
            if (act == null) continue;
            return act == HandworkBlockEntity.Act.TAKE_BACK || act == HandworkBlockEntity.Act.LIFT ? null : spot(state, bench, act, aim);
        }
        return null;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (!player.getAbilities().mayBuild || !level.mayInteract(player, pos)) return ItemInteractionResult.FAIL;
        return level.getBlockEntity(pos) instanceof HandworkBlockEntity bench
                && bench.use(player, hand, hit.getLocation().subtract(Vec3.atLowerCornerOf(pos)))
                ? ItemInteractionResult.sidedSuccess(level.isClientSide()) : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof HandworkBlockEntity bench) {
            for (ItemStack stack : bench.empty()) popResource(level, pos, stack);
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new HandworkBlockEntity(pos, state);
    }
}
