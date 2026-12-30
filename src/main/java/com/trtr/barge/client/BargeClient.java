package com.trtr.barge.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.trtr.TRTR;
import com.trtr.barge.BargeEntity;
import com.trtr.barge.BargeModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;

/** 驳船的画法（仅客户端）：半条船的方块模型画两遍，前后对称；有货时舱口上堆着货。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class BargeClient {
    private static final ModelResourceLocation HULL = model("barge_half");
    private static final ModelResourceLocation LOAD = model("barge_half_load");

    private static ModelResourceLocation model(String name) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "block/" + name));
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(HULL);
        event.register(LOAD);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(BargeModule.BARGE.get(), Renderer::new);
    }

    private static final class Renderer extends EntityRenderer<BargeEntity> {
        // the mouth of the hold in the half model, in blocks from the middle of the barge
        private static final float HOLD_HALF_WIDTH = 11 / 16F;
        private static final float HOLD_LENGTH = 17 / 16F;
        private static final float HOLD_TOP = 11.9F / 16F;
        /** How far the hull rides above the entity's feet: the boat physics keep those 0.8 of a block under water, deeper than the deck. */
        private static final float RIDE_EMPTY = 0.55F;
        private static final float RIDE_LADEN = 0.42F;

        Renderer(EntityRendererProvider.Context context) {
            super(context);
            shadowRadius = 1.0F;
        }

        @Override
        public void render(BargeEntity barge, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
            pose.pushPose();
            if (barge.isInWater()) pose.translate(0, barge.laden() ? RIDE_LADEN : RIDE_EMPTY, 0);
            pose.mulPose(Axis.YP.rotationDegrees(-yaw));
            float hurt = barge.getHurtTime() - partialTick;
            if (hurt > 0) {
                float damage = Math.max(0, barge.getDamage() - partialTick);
                pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(hurt) * hurt * damage / 20 * barge.getHurtDir()));
            }
            for (int end = 0; end < 2; end++) {
                pose.pushPose();
                pose.translate(-0.5, 0, 0);
                draw(HULL, pose, buffers, light);
                if (barge.laden()) draw(LOAD, pose, buffers, light);
                pose.popPose();
                pose.mulPose(Axis.YP.rotationDegrees(180));
            }
            // as vanilla boats do: hides the water the hull displaces, seen down through the open hold
            VertexConsumer mask = buffers.getBuffer(RenderType.waterMask());
            mask.addVertex(pose.last(), -HOLD_HALF_WIDTH, HOLD_TOP, -HOLD_LENGTH);
            mask.addVertex(pose.last(), -HOLD_HALF_WIDTH, HOLD_TOP, HOLD_LENGTH);
            mask.addVertex(pose.last(), HOLD_HALF_WIDTH, HOLD_TOP, HOLD_LENGTH);
            mask.addVertex(pose.last(), HOLD_HALF_WIDTH, HOLD_TOP, -HOLD_LENGTH);
            pose.popPose();
            super.render(barge, yaw, partialTick, pose, buffers, light);
        }

        private static void draw(ModelResourceLocation model, PoseStack pose, MultiBufferSource buffers, int light) {
            Minecraft minecraft = Minecraft.getInstance();
            minecraft.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(Sheets.cutoutBlockSheet()), null,
                    minecraft.getModelManager().getModel(model), 1, 1, 1, light, OverlayTexture.NO_OVERLAY);
        }

        @Override
        public ResourceLocation getTextureLocation(BargeEntity barge) {
            return InventoryMenu.BLOCK_ATLAS;
        }
    }

    private BargeClient() {}
}
