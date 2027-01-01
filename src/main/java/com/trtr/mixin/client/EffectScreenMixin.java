package com.trtr.mixin.client;

import com.trtr.haulage.client.PackPanel;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.EffectRenderingInventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 界面里画不下状态效果时，别把游戏画面右上角的那份也藏起来。 */
@Mixin(EffectRenderingInventoryScreen.class)
abstract class EffectScreenMixin {
    @Inject(method = "canSeeEffects", at = @At("RETURN"), cancellable = true)
    private void trtr$noRoomForEffects(CallbackInfoReturnable<Boolean> info) {
        if (info.getReturnValueZ() && PackPanel.hidesEffects((Screen) (Object) this)) info.setReturnValue(false);
    }
}
