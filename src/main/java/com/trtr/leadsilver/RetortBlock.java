package com.trtr.leadsilver;

import com.trtr.lime.FurnaceCoreBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 下行蒸馏罐（docs/013 M3d 锌、汞）。侧面是火膛：木柴、木炭当燃料；顶面是罐口：木炭从顶面放进去算炉料（还原剂）。
 */
public class RetortBlock extends FurnaceCoreBlock {
    /** 砖身高 14 像素，正面下方是放接收罐的龛；上面是罐盖。 */
    private static final double BODY = 14 / 16.0;
    private static final VoxelShape SHAPE = Shapes.or(Shapes.join(Block.box(0, 0, 0, 16, 14, 16), Block.box(4, 1, 0, 12, 6, 5),
            BooleanOp.ONLY_FIRST), Block.box(2, 14, 2, 14, 16, 14));

    public RetortBlock(Properties properties) {
        super(properties, SHAPE, () -> LeadSilverModule.ZINC_RETORT_ENTITY.get());
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        boolean onTop = hit.getDirection() == Direction.UP || hit.getLocation().y - pos.getY() > BODY + 1e-4;
        if (!onTop || !stack.is(Items.CHARCOAL)) {
            return super.useItemOn(stack, state, level, pos, player, hand, hit);
        }
        if (!player.getAbilities().mayBuild || !level.mayInteract(player, pos)) {
            return ItemInteractionResult.FAIL;
        }
        if (level.isClientSide()) {
            return ItemInteractionResult.SUCCESS;
        }
        if (level.getBlockEntity(pos) instanceof RetortBlockEntity retort) {
            if (retort.chargeItem(stack, player)) {
                level.playSound(null, pos, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.4F, 0.8F);
            }
            player.displayClientMessage(retort.status(), true);
        }
        return ItemInteractionResult.CONSUME;
    }
}
