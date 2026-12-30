package com.trtr.ropeway.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.trtr.TRTR;
import com.trtr.ropeway.RopewayModule;
import com.trtr.ropeway.RopewayTowerBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;

/** 索道的画法（仅客户端）：主塔画出整根钢丝绳和挂在上面的吊斗。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class RopewayClient {
    private static final ModelResourceLocation BUCKET = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "block/cableway_bucket"));
    private static final ResourceLocation ROPE = ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "block/fire/steel");

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        event.register(BUCKET);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(RopewayModule.TOWER_ENTITY.get(), context -> new Renderer());
    }

    private static final class Renderer implements BlockEntityRenderer<RopewayTowerBlockEntity> {
        private static final float HALF = 0.04F;

        @Override
        public void render(RopewayTowerBlockEntity tower, float partialTick, PoseStack pose, MultiBufferSource buffers, int light,
                int overlay) {
            Level level = tower.getLevel();
            if (level == null || !tower.isHome() || tower.partner() == null) return;
            BlockPos from = tower.getBlockPos();
            BlockPos to = tower.partner();
            Vec3 origin = Vec3.atLowerCornerOf(from);
            pose.pushPose();
            rope(level, from, to, origin, tower.span(), pose, buffers);
            Vec3 at = RopewayTowerBlockEntity.ropePoint(from, to, tower.part(tower.shownTravel(partialTick)));
            Vec3 hook = at.subtract(origin);
            pose.translate(hook.x, hook.y, hook.z);
            pose.mulPose(Axis.YP.rotation((float) Mth.atan2(to.getX() - from.getX(), to.getZ() - from.getZ())));
            pose.translate(-0.5, -1, -0.5); // the hanger's sheaves run on the rope at the top centre of the model
            Minecraft minecraft = Minecraft.getInstance();
            minecraft.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(Sheets.cutoutBlockSheet()), null,
                    minecraft.getModelManager().getModel(BUCKET), 1, 1, 1,
                    LevelRenderer.getLightColor(level, BlockPos.containing(at.subtract(0, 0.5, 0))), OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }

        /** Two strips crossed along the sagging line, lit where they hang. */
        private static void rope(Level level, BlockPos from, BlockPos to, Vec3 origin, double span, PoseStack pose, MultiBufferSource buffers) {
            TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ROPE);
            VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
            int pieces = Math.max(4, Mth.ceil(span / 2));
            Vec3 side = new Vec3(to.getZ() - from.getZ(), 0, from.getX() - to.getX()).normalize().scale(HALF);
            Vec3 up = new Vec3(0, HALF, 0);
            Vec3 last = RopewayTowerBlockEntity.ropePoint(from, to, 0);
            int lastLight = LevelRenderer.getLightColor(level, BlockPos.containing(last));
            for (int piece = 1; piece <= pieces; piece++) {
                Vec3 next = RopewayTowerBlockEntity.ropePoint(from, to, (double) piece / pieces);
                int light = LevelRenderer.getLightColor(level, BlockPos.containing(next));
                strip(buffer, pose.last(), sprite, last.subtract(origin), next.subtract(origin), side, lastLight, light);
                strip(buffer, pose.last(), sprite, last.subtract(origin), next.subtract(origin), up, lastLight, light);
                last = next;
                lastLight = light;
            }
        }

        private static void strip(VertexConsumer buffer, PoseStack.Pose pose, TextureAtlasSprite sprite, Vec3 a, Vec3 b, Vec3 half,
                int lightA, int lightB) {
            corner(buffer, pose, a.subtract(half), sprite.getU(0), sprite.getV(0), lightA);
            corner(buffer, pose, b.subtract(half), sprite.getU(1), sprite.getV(0), lightB);
            corner(buffer, pose, b.add(half), sprite.getU(1), sprite.getV(0.1F), lightB);
            corner(buffer, pose, a.add(half), sprite.getU(0), sprite.getV(0.1F), lightA);
        }

        private static void corner(VertexConsumer buffer, PoseStack.Pose pose, Vec3 at, float u, float v, int light) {
            buffer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(0.55F, 0.55F, 0.58F, 1).setUv(u, v)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
        }

        @Override
        public AABB getRenderBoundingBox(RopewayTowerBlockEntity tower) {
            AABB box = new AABB(tower.getBlockPos());
            return tower.partner() == null ? box : box.minmax(new AABB(tower.partner())).inflate(1).expandTowards(0, -4, 0);
        }

        @Override
        public boolean shouldRenderOffScreen(RopewayTowerBlockEntity tower) {
            return true; // the line is seen when the tower's own section is not
        }

        @Override
        public int getViewDistance() {
            return 256;
        }
    }

    private RopewayClient() {}
}
