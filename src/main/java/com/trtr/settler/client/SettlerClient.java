package com.trtr.settler.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.trtr.TRTR;
import com.trtr.settler.Plight;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FastColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * 居民的渲染（仅客户端）：借用原版玩家模型，一张灰度的简单贴图按居民的衣色染色。
 * 贴图 {@code trtr:textures/entity/settler.png} 是 64×64 的玩家皮肤布局，尚未绘制。
 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class SettlerClient {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "textures/entity/settler.png");

    @SubscribeEvent
    public static void registerScreens(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent event) {
        event.register(SettlerModule.TRADE_MENU.get(), TradeScreen::new);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(SettlerModule.SETTLER.get(), Renderer::new);
    }

    /** 玩家模型，渲染时把颜色乘上居民的衣色。 */
    private static final class Model extends PlayerModel<SettlerEntity> {
        /** 病人的脸色。 */
        private static final int PALE = 0xffd4dcb4;
        private int tint = 0xffffffff;

        Model(ModelPart root) {
            super(root, false);
        }

        @Override
        public void setupAnim(SettlerEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw,
                float headPitch) {
            super.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
            tint = FastColor.ARGB32.opaque(entity.tint());
            if (entity.plight() == Plight.SICK) tint = FastColor.ARGB32.average(tint, PALE);
        }

        @Override
        public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color) {
            super.renderToBuffer(pose, buffer, light, overlay, FastColor.ARGB32.multiply(color, tint));
        }
    }

    private static final class Renderer extends HumanoidMobRenderer<SettlerEntity, Model> {
        Renderer(EntityRendererProvider.Context context) {
            super(context, new Model(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        }

        @Override
        public ResourceLocation getTextureLocation(SettlerEntity entity) {
            return TEXTURE;
        }

        /** 屋里没火的人冻得发抖。 */
        @Override
        protected boolean isShaking(SettlerEntity entity) {
            return super.isShaking(entity) || entity.plight() == Plight.COLD;
        }
    }

    private SettlerClient() {}
}
