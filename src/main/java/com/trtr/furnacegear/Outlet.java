package com.trtr.furnacegear;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** 机器的出料：先进容器，没有容器就掉在地上。 */
public final class Outlet {
    static IItemHandler container(Level level, BlockPos pos) {
        return level.isLoaded(pos) ? level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.UP) : null;
    }

    public static void give(Level level, BlockPos container, BlockPos ground, ItemStack stack) {
        IItemHandler handler = container(level, container);
        ItemStack left = handler == null ? stack : ItemHandlerHelper.insertItemStacked(handler, stack, false);
        if (!left.isEmpty()) Containers.dropItemStack(level, ground.getX() + 0.5, ground.getY() + 0.2, ground.getZ() + 0.5, left);
    }

    private Outlet() {}
}
