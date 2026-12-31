package com.trtr.dressing;

import com.trtr.crafting.KnappingMenu;
import com.trtr.item.SieveItem;
import com.trtr.process.Dressing;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 淘金盘（docs/019 重选：97% / 10%，只适合极重矿物，慢）：另一只手拿矿料，对着水右键。
 * 分界在 6.0，只有金、锡石、方铅矿这样的留得住；淘掉的随水走了。
 */
public class PanItem extends Item {
    public static final int COOLDOWN = 40;

    public PanItem(Properties properties) {
        super(properties);
    }

    /** 淘一份：返回精矿；什么也没留下返回空。 */
    public static ItemStack pan(ItemStack material) {
        Dressing.Feed feed = Grains.feed(material);
        return Grains.concentrate(Dressing.gravity(feed, Dressing.Gravity.PAN).concentrate(), feed.grain());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack pan = player.getItemInHand(hand);
        ItemStack ore = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (!Grains.isMaterial(ore)) {
            return InteractionResultHolder.pass(pan);
        }
        if (!SieveItem.aimedAtWater(level, player)) {
            if (!level.isClientSide()) {
                player.displayClientMessage(Component.translatable("message.trtr.sieve_needs_water"), true);
            }
            return InteractionResultHolder.fail(pan);
        }
        if (level.isClientSide() || player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.sidedSuccess(pan, level.isClientSide());
        }
        ItemStack panned = pan(ore);
        Emissions.foul(level, player.blockPosition(), com.trtr.process.PollutionRules.PLACER_TURBIDITY);
        ore.consume(1, player);
        if (panned.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.trtr.pan_barren"), true);
        } else {
            KnappingMenu.give(player, panned);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.BUCKET_FILL, SoundSource.PLAYERS, 0.5F, 1.5F);
        pan.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        player.getCooldowns().addCooldown(this, COOLDOWN);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
    @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
}
