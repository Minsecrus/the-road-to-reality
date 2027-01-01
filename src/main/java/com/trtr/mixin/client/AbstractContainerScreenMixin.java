package com.trtr.mixin.client;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.trtr.haulage.PackSlot;
import com.trtr.haulage.client.PackPanel;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 任何带随身 36 格的界面旁边都能有背包那片格子（{@link PackPanel}）。 */
@Mixin(AbstractContainerScreen.class)
abstract class AbstractContainerScreenMixin extends Screen {
    @Shadow
    @Final
    protected AbstractContainerMenu menu;
    @Shadow
    protected int imageWidth;
    @Shadow
    protected int leftPos;

    private AbstractContainerScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void trtr$attachPack(AbstractContainerMenu opened, Inventory inventory, Component title, CallbackInfo info) {
        PackSlot.attach(opened, inventory.player);
    }

    /** 箱子一类的界面往左让。带配方书的由配方书让（{@link RecipeBookComponentMixin}）。 */
    @Inject(method = "init", at = @At("TAIL"))
    private void trtr$makeRoom(CallbackInfo info) {
        if (PackPanel.slides(this)) leftPos = PackPanel.leftPos(menu, width, height, imageWidth, leftPos, false);
    }

    /** 这几种界面的底图按窗口正中画，不看 leftPos：跟着挪过去。 */
    @WrapOperation(method = "renderBackground", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;renderBg(Lnet/minecraft/client/gui/GuiGraphics;FII)V"))
    private void trtr$slideBackground(AbstractContainerScreen<?> screen, GuiGraphics graphics, float partialTick, int mouseX, int mouseY, Operation<Void> original) {
        int moved = PackPanel.slides(this) ? leftPos - (width - imageWidth) / 2 : 0;
        graphics.pose().pushPose();
        graphics.pose().translate(moved, 0, 0);
        original.call(screen, graphics, partialTick, mouseX - moved, mouseY);
        graphics.pose().popPose();
    }

    /** 手上拿着东西点在背包那片的边框上，不算点到窗外，免得扔出去。 */
    @WrapOperation(method = {"mouseClicked", "mouseReleased"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/inventory/AbstractContainerScreen;hasClickedOutside(DDIII)Z"))
    private boolean trtr$packIsInside(AbstractContainerScreen<?> screen, double x, double y, int left, int top, int button, Operation<Boolean> original) {
        return original.call(screen, x, y, left, top, button) && !PackPanel.covers(screen, x, y);
    }
}
