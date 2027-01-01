package com.trtr.haulage;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;

/**
 * 背在背上的收纳：草编挎包、背篓（docs/053）。东西存在物品自己的容器组件里，跟着它走。
 * 背上以后按 E 就看得见格子；拿在手里右键单独打开，潜行右键背上或换下。
 */
public final class PackItem extends Item {
    private static int largest;

    private final int slots;

    public PackItem(Properties properties, int slots) {
        super(properties);
        this.slots = slots;
        largest = Math.max(largest, slots);
    }

    public int slots() {
        return slots;
    }

    /** 最大的那种背包有几格：界面按它预留格子，两端一致。 */
    public static int largest() {
        return largest;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!(player instanceof ServerPlayer server)) return InteractionResultHolder.success(held);
        if (!player.isSecondaryUseActive()) {
            PackMenu.openHeld(server, hand);
            return InteractionResultHolder.consume(held);
        }
        ItemStack before = WornPack.get(player);
        WornPack.wear(player, held.copyAndClear());
        level.playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.PLAYERS, 1, 1);
        return InteractionResultHolder.consume(before);
    }

    /** 背包里不能再装背包，也不能装进潜影盒和收纳袋。 */
    @Override
    public boolean canFitInsideContainerItems() {
        return false;
    }

    @Override
    public void onDestroyed(ItemEntity entity) {
        ItemContainerContents inside = entity.getItem().set(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
        if (inside != null) ItemUtils.onContainerDestroyed(entity, inside.nonEmptyItemsCopy());
    }

    /** 没背着时露出筐口的前几样。 */
    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        int shown = 0, all = 0;
        for (ItemStack inside : stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems()) {
            if (all++ >= 5) continue;
            shown++;
            lines.add(Component.translatable("container.shulkerBox.itemCount", inside.getHoverName(), inside.getCount()).withStyle(ChatFormatting.GRAY));
        }
        if (all > shown) lines.add(Component.translatable("container.shulkerBox.more", all - shown).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
    }
}
