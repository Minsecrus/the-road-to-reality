package com.trtr.mixin;

import com.trtr.storage.Nearby;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 在工作台的配方书里点配方，身上缺的料从旁边的架子、箱子里取。 */
@Mixin(RecipeBookMenu.class)
abstract class RecipeBookMenuMixin {
    @Inject(method = "handlePlacement", at = @At("HEAD"))
    private void trtr$fetchFromShelves(boolean all, RecipeHolder<?> recipe, ServerPlayer player, CallbackInfo info) {
        Nearby.fetch(player, (RecipeBookMenu<?, ?>) (Object) this, recipe, all);
    }
}
