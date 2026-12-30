package com.trtr.haulage.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.trtr.haulage.BackBasketItem;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** 背在背上的背篓：物品模型挂在躯干后面。 */
final class BackBasketLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private final ItemRenderer items;

    BackBasketLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, ItemRenderer items) {
        super(parent);
        this.items = items;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing,
            float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
        ItemStack basket = BackBasketItem.worn(player);
        if (basket.isEmpty() || player.isInvisible()) return;
        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        // the body's origin is at the neck, y downwards, the back towards +z
        pose.translate(0, 0.36, 0.31);
        pose.mulPose(Axis.XP.rotationDegrees(180));
        pose.scale(0.78F, 0.78F, 0.78F);
        items.renderStatic(player, basket, ItemDisplayContext.NONE, false, pose, buffers, player.level(), light,
                OverlayTexture.NO_OVERLAY, player.getId());
        pose.popPose();
    }
}
