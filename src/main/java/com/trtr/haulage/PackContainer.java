package com.trtr.haulage;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/** 玩家背上那只包的实时视图：改动立刻写回，包换下来以后不再写。没背包时是 0 格。（占位：收纳那一块合并时以它的实现为准。） */
public class PackContainer extends SimpleContainer {
    private final Player player;
    private final ItemStack basket;

    private PackContainer(Player player, ItemStack basket, NonNullList<ItemStack> items) {
        super(items.toArray(ItemStack[]::new));
        this.player = player;
        this.basket = basket;
    }

    public static PackContainer of(Player player) {
        ItemStack basket = BackBasketItem.worn(player);
        return new PackContainer(player, basket, basket.isEmpty() ? NonNullList.create() : BackBasketItem.contents(basket));
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return stillValid(player) && stack.canFitInsideContainerItems();
    }

    @Override
    public boolean stillValid(Player who) {
        return !basket.isEmpty() && BackBasketItem.worn(who) == basket;
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (basket != null && !player.level().isClientSide() && stillValid(player)) basket.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(getItems()));
    }
}
