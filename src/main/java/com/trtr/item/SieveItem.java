package com.trtr.item;

import com.trtr.bronze.BronzeInteractions;
import com.trtr.geology.GeologyEvents;
import com.trtr.handwork.HandWork;
import com.trtr.handwork.RestingSieveBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

/**
 * 筛子（docs/012）：另一只手拿碎矿，对着水右键，按密度淘洗成精矿。另一只手没有料时搁进水里，
 * 倒进碎矿摇着洗（{@link RestingSieveBlock}）；在沙砾河床上照旧淘砂。
 */
public class SieveItem extends Item {
    public SieveItem(Properties properties) {
        super(properties);
    }

    public static boolean aimedAtWater(Level level, Player player) {
        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
        return hit.getType() == HitResult.Type.BLOCK && level.getFluidState(hit.getBlockPos()).is(FluidTags.WATER);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack sieve = player.getItemInHand(hand);
        if (!HandWork.WASH.takes(player.getItemInHand(HandWork.other(hand)))) {
            BlockPos water = restingPlace(level, player, hand);
            if (water == null) return InteractionResultHolder.pass(sieve);
            if (!level.isClientSide()) RestingSieveBlock.rest(level, water, player, sieve);
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
        }
        if (!aimedAtWater(level, player)) {
            if (!level.isClientSide()) {
                player.displayClientMessage(Component.translatable("message.trtr.sieve_needs_water"), true);
            }
            return InteractionResultHolder.fail(sieve);
        }
        return new InteractionResultHolder<>(HandWork.WASH.byHand(player, hand), player.getItemInHand(hand));
    }

    /**
     * 这一下会把筛子搁在哪格水里；不搁返回 null。沙砾河床上的水本来是淘砂的：身上带着要洗的料才搁下，潜行则反过来。
     */
    @Nullable
    public static BlockPos restingPlace(Level level, Player player, InteractionHand hand) {
        if (!(player.getItemInHand(hand).getItem() instanceof SieveItem) || HandWork.WASH.takes(player.getItemInHand(HandWork.other(hand)))) {
            return null;
        }
        BlockHitResult hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
        BlockPos water = hit.getBlockPos();
        if (hit.getType() != HitResult.Type.BLOCK || !level.getBlockState(water).is(Blocks.WATER) || !level.getBlockState(water.above()).isAir()
                || !player.getAbilities().mayBuild || !level.mayInteract(player, water)) {
            return null;
        }
        BlockHitResult bed = getPlayerPOVHitResult(level, player, ClipContext.Fluid.NONE);
        boolean placer = BronzeInteractions.overPlacerBed(level, water)
                || bed.getType() == HitResult.Type.BLOCK && GeologyEvents.isWetGravel(level, bed.getBlockPos());
        return placer && player.isSecondaryUseActive() == player.getInventory().hasAnyMatching(HandWork.WASH::takes) ? null : water;
    }

    @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
    @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
}
