package com.trtr.lime;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** 石灰浆（docs/013 石灰）：对着墙右键刷白。砖、石、木板各有一种刷白的方块；刷在耕地上改土由生活模块接。 */
public class LimewashItem extends Item {
    public LimewashItem(Properties properties) {
        super(properties);
    }

    /** 这种墙刷白后是什么；刷不了返回 null。 */
    public static Block washed(BlockState state) {
        if (state.is(Blocks.BRICKS) || state.is(LimeModule.MORTARED_BRICKS.get())) return LimeModule.WHITEWASHED_BRICKS.get();
        if (state.is(Blocks.STONE) || state.is(Blocks.COBBLESTONE) || state.is(Blocks.STONE_BRICKS)
                || state.is(Blocks.PACKED_MUD) || state.is(Blocks.MUD_BRICKS) || state.is(LimeModule.TABBY.get())) {
            return LimeModule.WHITEWASHED_STONE.get();
        }
        if (state.is(BlockTags.PLANKS)) return LimeModule.WHITEWASHED_PLANKS.get();
        return null;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        Block target = washed(level.getBlockState(pos));
        if (target == null) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide()) {
            level.setBlock(pos, target.defaultBlockState(), 3);
            level.playSound(null, pos, SoundEvents.MUD_PLACE, SoundSource.BLOCKS, 0.6F, 1.4F);
            if (context.getPlayer() == null || !context.getPlayer().hasInfiniteMaterials()) {
                context.getItemInHand().shrink(1);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide());
    }
}
