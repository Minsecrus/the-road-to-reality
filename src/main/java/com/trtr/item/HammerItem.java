package com.trtr.item;

import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/** 石锤（docs/012）：另一只手拿矿块则碎矿；拿铜工具头则冷锻。 */
public class HammerItem extends Item {
    private static final int COOLDOWN = 10;

    public HammerItem(Properties properties) {
        super(properties);
    }

    public static boolean isOreChunk(ItemStack stack) {
        return stack.is(TRTRItems.MALACHITE_CHUNK.get()) || stack.is(Items.RAW_COPPER)
                || stack.is(com.trtr.bronze.BronzeModule.TENNANTITE_CHUNK.get());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack hammer = player.getItemInHand(hand);
        InteractionHand otherHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack other = player.getItemInHand(otherHand);
        boolean ore = isOreChunk(other);
        boolean head = TRTRItems.CastShape.ofHead(other) != null;
        if (!ore && !head) {
            return InteractionResultHolder.pass(hammer);
        }
        if (level.isClientSide() || player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.sidedSuccess(hammer, level.isClientSide());
        }
        if (ore) {
            Mixture composition = Compositions.of(other);
            other.consume(1, player);
            KnappingMenu.give(player, Compositions.with(TRTRItems.CRUSHED_ORE.get(), composition));
            level.playSound(null, player.blockPosition(), SoundEvents.STONE_BREAK, SoundSource.PLAYERS, 0.8F, 0.9F);
        } else {
            Mixture metal = Compositions.of(other);
            int worked = Compositions.workHardening(other);
            if (worked >= MaterialProperties.copperWorkLimit(metal)) {
                // Worked past its limit: the piece cracks. The metal is not lost, it goes back to the crucible.
                player.setItemInHand(otherHand, Compositions.with(TRTRItems.CRUDE_COPPER.get(), metal));
                level.playSound(null, player.blockPosition(), SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.8F, 0.8F);
                player.displayClientMessage(Component.translatable("message.trtr.forge_cracked"), true);
            } else {
                other.set(TRTRComponents.WORK_HARDENING.get(), worked + 1);
                level.playSound(null, player.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.3F, 1.6F);
                player.displayClientMessage(Component.translatable("message.trtr.forge_progress", worked + 1,
                        MaterialProperties.copperWorkLimit(metal)), true);
            }
        }
        hammer.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
        player.getCooldowns().addCooldown(this, COOLDOWN);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }

    @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
    @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
}
