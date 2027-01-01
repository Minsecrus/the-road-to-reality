package com.trtr.mixin.client;

import com.trtr.haulage.client.PackPanel;
import com.trtr.storage.StockNotes;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.world.entity.player.StackedContents;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 物品栏和工作台的横向位置都由配方书算；背着包时要给右边的格子让地方。 */
@Mixin(RecipeBookComponent.class)
abstract class RecipeBookComponentMixin {
    @Shadow
    protected RecipeBookMenu<?, ?> menu;
    @Shadow
    private int height;
    @Shadow
    @Final
    private StackedContents stackedContents;

    @Shadow
    public abstract boolean isVisible();

    /** 工作台旁边架上、箱里的料也算进“做得了”。 */
    @Inject(method = {"initVisuals", "updateStackedContents"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/inventory/RecipeBookMenu;fillCraftSlotsStackedContents(Lnet/minecraft/world/entity/player/StackedContents;)V"))
    private void trtr$countTheShelves(CallbackInfo info) {
        StockNotes.Notes notes = StockNotes.Seen.notes();
        if (notes.menu() != menu.containerId) return;
        for (ItemStack there : notes.materials()) stackedContents.accountSimpleStack(there);
    }

    @Inject(method = "updateScreenPosition", at = @At("RETURN"), cancellable = true)
    private void trtr$makeRoom(int width, int imageWidth, CallbackInfoReturnable<Integer> info) {
        info.setReturnValue(PackPanel.leftPos(menu, width, height, imageWidth, info.getReturnValueI(), isVisible()));
    }
}
