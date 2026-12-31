package com.trtr.item;

import com.trtr.TRTRItems;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.process.OreDressing;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** 筛子（docs/012）：另一只手拿碎矿，对着水右键，按密度淘洗成精矿。 */
public class SieveItem extends Item {
    private static final int COOLDOWN = 10;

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
        ItemStack ore = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (!ore.is(TRTRItems.CRUSHED_ORE.get())) {
            return InteractionResultHolder.pass(sieve);
        }
        if (!aimedAtWater(level, player)) {
            if (!level.isClientSide()) {
                player.displayClientMessage(Component.translatable("message.trtr.sieve_needs_water"), true);
            }
            return InteractionResultHolder.fail(sieve);
        }
        if (level.isClientSide() || player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.sidedSuccess(sieve, level.isClientSide());
        }
        var washed = OreDressing.wash(Compositions.of(ore));
        ore.consume(1, player);
        KnappingMenu.give(player, Compositions.with(TRTRItems.ORE_CONCENTRATE.get(), washed));
        level.playSound(null, player.blockPosition(), SoundEvents.BUCKET_FILL, SoundSource.PLAYERS, 0.5F, 1.3F);
        sieve.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        player.getCooldowns().addCooldown(this, COOLDOWN);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
    @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
}
