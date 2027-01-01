package com.trtr.mixin.client;

import com.trtr.haulage.PackSlot;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** 点击包里最多报 128 格的变化，多了会断线。换一只大背包一下子变的格子可能不止这些：背包的不报，服务端自己会发来。 */
@Mixin(MultiPlayerGameMode.class)
abstract class MultiPlayerGameModeMixin {
    @ModifyArg(method = "handleInventoryMouseClick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/protocol/game/ServerboundContainerClickPacket;<init>(IIIILnet/minecraft/world/inventory/ClickType;Lnet/minecraft/world/item/ItemStack;Lit/unimi/dsi/fastutil/ints/Int2ObjectMap;)V"))
    private Int2ObjectMap<ItemStack> trtr$leaveOutPack(Int2ObjectMap<ItemStack> changed) {
        var slots = Minecraft.getInstance().player.containerMenu.slots;
        if (changed.size() > 128) changed.keySet().removeIf(index -> slots.get(index) instanceof PackSlot);
        return changed;
    }
}
