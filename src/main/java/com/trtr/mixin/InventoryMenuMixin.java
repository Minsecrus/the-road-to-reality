package com.trtr.mixin;

import com.trtr.haulage.BackSlot;
import com.trtr.haulage.PackSlot;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 按 E 的物品栏后面接上背部栏和背包的格子。两端在构造时就接好，格数恒定，所以原版的点击、同步和配方查看器照旧认得它，
 * 没背包时这些格子只是不可用。
 */
@Mixin(InventoryMenu.class)
abstract class InventoryMenuMixin extends AbstractContainerMenu {
    @Unique
    private static final int TRTR$MAIN = 9, TRTR$MAIN_END = 45;
    /** 背部栏的序号；没接上（别的模组的子类）时为 0。 */
    @Unique
    private int trtr$back;

    private InventoryMenuMixin(MenuType<?> type, int id) {
        super(type, id);
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void trtr$addPack(Inventory inventory, boolean server, Player owner, CallbackInfo info) {
        if ((Object) getClass() != InventoryMenu.class) return;
        trtr$back = slots.size();
        addSlot(new BackSlot(owner, 77, 44));
        for (PackSlot slot : PackSlot.all(owner)) addSlot(slot); // a method reference here would name the mixin class at run time
    }

    /** 背着包时，主物品栏 Shift 点一下进背包（背包本身先往背上放）；背包装不下再照原版在两排之间换。盔甲和盾牌仍先穿上。 */
    @Inject(method = "quickMoveStack", at = @At("HEAD"), cancellable = true)
    private void trtr$moveToPack(Player player, int index, CallbackInfoReturnable<ItemStack> info) {
        // the creative inventory clicks this menu on the client alone, with the pack out of sight: nothing may go in there
        if (trtr$back == 0 || index < TRTR$MAIN || index >= TRTR$MAIN_END || !slots.get(trtr$back).isActive()) return;
        Slot slot = slots.get(index);
        ItemStack stack = slot.getItem();
        EquipmentSlot worn = player.getEquipmentSlotForItem(stack);
        if (stack.isEmpty() || worn.getType() == EquipmentSlot.Type.HUMANOID_ARMOR && !slots.get(8 - worn.getIndex()).hasItem()
                || worn == EquipmentSlot.OFFHAND && !slots.get(TRTR$MAIN_END).hasItem()) {
            return;
        }
        ItemStack before = stack.copy();
        if (moveItemStackTo(stack, trtr$back, slots.size(), false)) info.setReturnValue(PackSlot.taken(slot, stack, before, player));
    }
}
