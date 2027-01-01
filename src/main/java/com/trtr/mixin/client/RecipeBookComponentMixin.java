package com.trtr.mixin.client;

import com.trtr.haulage.client.PackPanel;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.world.inventory.RecipeBookMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 物品栏和工作台的横向位置都由配方书算；背着包时要给右边的格子让地方。 */
@Mixin(RecipeBookComponent.class)
abstract class RecipeBookComponentMixin {
    @Shadow
    protected RecipeBookMenu<?, ?> menu;
    @Shadow
    private int height;

    @Shadow
    public abstract boolean isVisible();

    @Inject(method = "updateScreenPosition", at = @At("RETURN"), cancellable = true)
    private void trtr$makeRoom(int width, int imageWidth, CallbackInfoReturnable<Integer> info) {
        info.setReturnValue(PackPanel.leftPos(menu, width, height, imageWidth, info.getReturnValueI(), isVisible()));
    }
}
