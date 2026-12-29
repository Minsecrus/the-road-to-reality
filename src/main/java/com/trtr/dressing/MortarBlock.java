package com.trtr.dressing;

import com.trtr.crafting.KnappingMenu;
import com.trtr.process.GrainSize;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 石臼（docs/019 破碎：细，小量）：拿碎矿、精矿或尾矿右键，一次舂细一份。整块矿要先敲碎。 */
public class MortarBlock extends Block {
    /** 石臼是空心的：臼口往里看得见臼窝。 */
    private static final VoxelShape SHAPE = Shapes.join(Block.box(2, 0, 2, 14, 10, 14), Block.box(4, 3.6, 4, 12, 10, 12),
            BooleanOp.ONLY_FIRST);
    private static final int COOLDOWN = 20;

    public MortarBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** 舂一份：返回细粒的同一种矿料；不收返回空。 */
    public static ItemStack grind(ItemStack stack) {
        return Grains.isMaterial(stack) ? Grains.crushed(stack, GrainSize.FINE) : ItemStack.EMPTY;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        boolean chunk = Grains.isChunk(stack);
        if (!chunk && !Grains.isMaterial(stack)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS;
        }
        if (player.getCooldowns().isOnCooldown(stack.getItem())) {
            return ItemInteractionResult.CONSUME;
        }
        ItemStack ground = grind(stack);
        if (ground.isEmpty()) {
            player.displayClientMessage(Component.translatable(
                    chunk ? "message.trtr.mortar_needs_crushed" : "message.trtr.mortar_fine_already"), true);
            return ItemInteractionResult.CONSUME;
        }
        player.getCooldowns().addCooldown(stack.getItem(), COOLDOWN);
        stack.shrink(1);
        KnappingMenu.give(player, ground);
        level.playSound(null, pos, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.5F, 1.2F);
        return ItemInteractionResult.CONSUME;
    }
}
