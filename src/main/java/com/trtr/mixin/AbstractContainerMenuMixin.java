package com.trtr.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.trtr.haulage.PackContainer;
import com.trtr.haulage.PackSlot;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 背包的格子接在别的界面后面时，Shift 快移的去向。各个菜单自己的规则不动。 */
@Mixin(AbstractContainerMenu.class)
abstract class AbstractContainerMenuMixin {
    @Shadow
    @Final
    public NonNullList<Slot> slots;

    @Shadow
    protected abstract boolean moveItemStackTo(ItemStack stack, int from, int to, boolean reverse);

    /** 箱子一类的菜单往“后面全部格子”里放，背包也在其中：先补背包里同类的堆，再照原样放物品栏，满了才占背包的空格。 */
    @Inject(method = "moveItemStackTo", at = @At("HEAD"), cancellable = true)
    private void trtr$mainBeforePack(ItemStack stack, int from, int to, boolean reverse, CallbackInfoReturnable<Boolean> info) {
        int pack = PackSlot.firstIn(slots, from, to);
        if (pack <= from) return;
        boolean moved = ((PackSlot) slots.get(pack)).topUp(stack);
        if (!stack.isEmpty()) moved |= moveItemStackTo(stack, from, pack, reverse);
        if (!stack.isEmpty()) moved |= moveItemStackTo(stack, pack, to, false);
        info.setReturnValue(moved);
    }

    /**
     * 菜单自己搬不动的那一下。背包里的东西这个菜单用不上，就回物品栏；成品、盔甲要回物品栏而物品栏满了，就进背包。
     * 成品要整份放得下才搬：只搬一半，原料就对不上了。
     */
    @WrapOperation(method = "doClick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;quickMoveStack(Lnet/minecraft/world/entity/player/Player;I)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack trtr$lendAHand(AbstractContainerMenu menu, Player player, int index, Operation<ItemStack> original) {
        ItemStack moved = original.call(menu, player, index);
        Slot slot = slots.get(index);
        if (!moved.isEmpty() || !slot.hasItem() || PackSlot.isMain(slot, player)) return moved;
        ItemStack stack = slot.getItem(), before = stack.copy();
        int from, to;
        if (slot instanceof PackSlot) {
            from = PackSlot.firstMain(slots, player);
            to = from + 36;
        } else {
            from = PackSlot.firstIn(slots, 0, slots.size());
            to = slots.size();
            // the creative inventory clicks on the client alone, with the pack out of sight: nothing may go in there
            if (from < 0 || player.hasInfiniteMaterials() && !slots.get(from).isActive() || !PackContainer.of(player).fits(stack)) return moved;
        }
        if (from < 0 || !moveItemStackTo(stack, from, to, false)) return moved;
        slot.onQuickCraft(stack, before);
        return PackSlot.taken(slot, stack, before, player);
    }
}
