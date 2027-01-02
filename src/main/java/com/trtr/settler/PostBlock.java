package com.trtr.settler;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.LeadItem;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** 一根立柱（系船柱、医馆牌、学堂牌）：只是个记号，功能由 {@link Facilities} 看周围决定。 */
public class PostBlock extends Block {
    private static final VoxelShape SHAPE = Block.box(5, 0, 5, 11, 16, 11);

    public PostBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** 系船柱带着原版的栅栏标签：牵着船或牲口空手右键，就拴在柱上。 */
    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (says(state) && player.getMainHandItem().isEmpty()) {
            if (level instanceof ServerLevel server) player.displayClientMessage(Facilities.explain(server, pos), true);
            return InteractionResult.sidedSuccess(level.isClientSide());
        }
        return level.isClientSide() || !state.is(BlockTags.FENCES) ? InteractionResult.PASS : LeadItem.bindPlayerMobs(player, level, pos);
    }

    /** 医馆牌、学堂牌：挂上就说算不算数，空手右键再问。 */
    private static boolean says(BlockState state) {
        return state.is(SettlerModule.INFIRMARY_SIGN.get()) || state.is(SettlerModule.SCHOOL_SIGN.get());
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (says(state) && level instanceof ServerLevel server && placer instanceof Player player) player.displayClientMessage(Facilities.explain(server, pos), true);
    }
}
