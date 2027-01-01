package com.trtr.mixin;

import com.trtr.haulage.PackSlot;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 打开箱子、熔炉、铁砧……时，背包的格子也跟过来。这里是服务端，赶在第一次发送内容之前；客户端在界面构造时做同一件事。 */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
    @Inject(method = "initMenu", at = @At("HEAD"))
    private void trtr$attachPack(AbstractContainerMenu menu, CallbackInfo info) {
        PackSlot.attach(menu, (ServerPlayer) (Object) this);
    }
}
