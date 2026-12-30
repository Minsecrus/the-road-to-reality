package com.trtr.geology;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.fluid.FluidItems;
import com.trtr.process.geo.GeoSubstances;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 盐泉（docs/015：岩盐的地表迹象）。岩盐层、盐丘上方的地面上渗出来的一小洼卤水，边上结着白霜。
 * 空手看一眼就知道下面有盐；拿空的陶罐、木桶来舀，得到一罐卤水（每升 5 mol 盐），煮干就是盐。舀不完。
 */
public class SaltSpringBlock extends Block {
    /** 泉水的浓度，mol/L：略低于常温饱和（6.16）。 */
    public static final double BRINE_MOL_PER_LITRE = 5.0;
    private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 2, 15);

    public SaltSpringBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** 这只容器舀满的一份卤水。 */
    public static Solution brine(int capacityMb) {
        return Solution.of(capacityMb, Mixture.of(Heat.AMBIENT_K, GeoSubstances.get("sodium_chloride"),
                capacityMb / 1000.0 * BRINE_MOL_PER_LITRE), Heat.AMBIENT_K);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        int capacity = FluidItems.capacity(stack);
        if (capacity <= 0 || !FluidItems.content(stack).isEmpty()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide()) {
            ItemStack filled = stack.copyWithCount(1);
            FluidItems.setContent(filled, brine(capacity));
            stack.consume(1, player);
            com.trtr.crafting.KnappingMenu.give(player, filled);
            level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.8F, 0.9F);
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide()) player.displayClientMessage(Component.translatable("message.trtr.salt_spring"), true);
        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }
}
