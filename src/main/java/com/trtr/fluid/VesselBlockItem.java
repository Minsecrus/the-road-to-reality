package com.trtr.fluid;

import com.trtr.chem.Solution;
import com.trtr.process.Brines;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 能拿在手里的容器（木桶、釉陶罐）：空着对水右键是舀满，海洋和海滩的水是海水（docs/016），别处是淡水；
 * 其余情况照常放置成方块，里面的液体跟着走。
 */
public class VesselBlockItem extends BlockItem {
    public VesselBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

    /** 这个位置的天然水。 */
    public static Solution naturalWater(Level level, BlockPos pos, double milliBuckets) {
        return salty(level, pos) ? Brines.seaWater(milliBuckets) : Solution.water(milliBuckets);
    }

    /** 海洋和海滩的水是海水。 */
    public static boolean salty(Level level, BlockPos pos) {
        var biome = level.getBiome(pos);
        return biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_BEACH);
    }

    private ItemStack scoop(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!FluidItems.content(held).isEmpty()) {
            return null;
        }
        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
        if (hit.getType() != HitResult.Type.BLOCK || !level.getFluidState(hit.getBlockPos()).is(FluidTags.WATER)
                || !level.mayInteract(player, hit.getBlockPos())) {
            return null;
        }
        if (level.isClientSide()) {
            return held;
        }
        ItemStack filled = held.copyWithCount(1);
        FluidItems.setContent(filled, naturalWater(level, hit.getBlockPos(), FluidItems.capacity(held)));
        level.playSound(null, player.blockPosition(), SoundEvents.BUCKET_FILL, SoundSource.PLAYERS, 1.0F, 1.0F);
        return ItemUtils.createFilledResult(held, player, filled);
    }

    /** 装着整桶清水的木桶用在合成里，空桶留下（{@link WaterPails}）。 */
    @Override
    public boolean hasCraftingRemainingItem(ItemStack stack) {
        return WaterPails.isWooden(stack) && WaterPails.full(stack);
    }

    @Override
    public ItemStack getCraftingRemainingItem(ItemStack stack) {
        return hasCraftingRemainingItem(stack) ? WaterPails.emptied(stack) : ItemStack.EMPTY;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player != null && !player.isShiftKeyDown()) {
            ItemStack result = scoop(context.getLevel(), player, context.getHand());
            if (result != null) {
                player.setItemInHand(context.getHand(), result);
                return InteractionResult.sidedSuccess(context.getLevel().isClientSide());
            }
        }
        return super.useOn(context);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack result = scoop(level, player, hand);
        return result == null ? InteractionResultHolder.pass(player.getItemInHand(hand))
                : InteractionResultHolder.sidedSuccess(result, level.isClientSide());
    }
}
