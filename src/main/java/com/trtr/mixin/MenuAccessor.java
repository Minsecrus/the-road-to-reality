package com.trtr.mixin;

import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 给已经造好的菜单接上背包的格子。 */
@Mixin(AbstractContainerMenu.class)
public interface MenuAccessor {
    @Invoker("addSlot")
    Slot trtr$addSlot(Slot slot);
}
