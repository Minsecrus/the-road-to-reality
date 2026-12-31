package com.trtr.circuit;

import com.trtr.life.FacingBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** 电工台：右键打开，装板子、做元件、照图纸翻做。 */
public class BenchBlock extends FacingBlock implements EntityBlock {
    public BenchBlock(Properties properties) {
        super(properties, Block.box(0, 0, 0, 16, 14, 16));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BenchBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof BenchBlockEntity bench) {
            player.openMenu(new SimpleMenuProvider((id, inventory, who) -> new BenchMenu(id, inventory, bench), Component.translatable("block.trtr.electrician_bench")));
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!state.is(next.getBlock()) && level.getBlockEntity(pos) instanceof BenchBlockEntity bench) Containers.dropContents(level, pos, bench.items);
        super.onRemove(state, level, pos, next, moved);
    }
}
