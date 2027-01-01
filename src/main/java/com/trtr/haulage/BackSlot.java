package com.trtr.haulage;

import com.mojang.datafixers.util.Pair;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;

/** 背部栏，紧挨着副手栏；背包整只放上、拿下。 */
public final class BackSlot extends PackSlot {
    private static final ResourceLocation EMPTY = HaulageModule.id("item/empty_back_slot");

    public BackSlot(Player player, int x, int y) {
        super(new WornPack.Place(player), 0, x, y);
        place(x, y, !player.level().isClientSide());
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        return container.canPlaceItem(0, stack);
    }

    @Override
    public Pair<ResourceLocation, ResourceLocation> getNoItemIcon() {
        return Pair.of(InventoryMenu.BLOCK_ATLAS, EMPTY);
    }
}
