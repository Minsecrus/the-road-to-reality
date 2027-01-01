package com.trtr.mixin;

import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 滚动的格子要换位置；原版把坐标写成了 final。 */
@Mixin(Slot.class)
public interface SlotAccessor {
    @Mutable
    @Accessor("x")
    void trtr$setX(int x);

    @Mutable
    @Accessor("y")
    void trtr$setY(int y);
}
