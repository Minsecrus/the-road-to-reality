package com.trtr.mixin;

import com.trtr.haulage.PackSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 在工作台上 Shift 点背包里的东西，先进合成格，和点物品栏里的一样。 */
@Mixin(CraftingMenu.class)
abstract class CraftingMenuMixin extends AbstractContainerMenu {
    private CraftingMenuMixin(MenuType<?> type, int id) {
        super(type, id);
    }

    @Inject(method = "quickMoveStack", at = @At("HEAD"), cancellable = true)
    private void trtr$packToGrid(Player player, int index, CallbackInfoReturnable<ItemStack> info) {
        if (!(slots.get(index) instanceof PackSlot slot)) return;
        ItemStack stack = slot.getItem(), before = stack.copy();
        if (!stack.isEmpty() && moveItemStackTo(stack, 1, 10, false)) info.setReturnValue(PackSlot.taken(slot, stack, before, player));
    }
}
