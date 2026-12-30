package com.trtr.haulage.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.trtr.haulage.OxCart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;

/** 牛车：车身绕车轴俯仰，两只轮子按走过的路转。 */
final class OxCartRenderer extends EntityRenderer<OxCart> {
    OxCartRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 0.9F;
    }

    @Override
    public void render(OxCart cart, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        float hurt = cart.getHurtTime() - partialTick;
        if (hurt > 0) {
            float damage = Math.max(cart.getDamage() - partialTick, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(hurt) * hurt * damage / 60 * cart.getHurtDir()));
        }
        pose.translate(0, 0.75, 0);
        // the axle is the origin now
        float turn = -Mth.lerp(partialTick, cart.wheelAngleBefore, cart.wheelAngle);
        for (float side : new float[] {-0.6875F, 0.6875F}) {
            pose.pushPose();
            pose.translate(side, 0, 0);
            pose.mulPose(Axis.XP.rotation(turn));
            pose.translate(-0.5, -0.5, -0.5);
            BlockModels.draw(BlockModels.CART_WHEEL, pose, buffers, light);
            pose.popPose();
        }
        pose.mulPose(Axis.XP.rotationDegrees(-cart.getViewXRot(partialTick)));
        pose.translate(-0.5, -0.75, -18 / 16.0);
        BlockModels.draw(BlockModels.OX_CART, pose, buffers, light);
        pose.popPose();
        super.render(cart, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(OxCart cart) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
