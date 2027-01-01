package com.trtr.control.client;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.trtr.control.EventRecorderBlockEntity;
import com.trtr.control.WallBlock;
import com.trtr.control.WallMeterBlockEntity;
import com.trtr.control.WallMimicBlockEntity;
import com.trtr.control.WallPanelBlockEntity;
import com.trtr.control.WallSetterBlockEntity;
import com.trtr.scene.PanelArt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * 控制屏面上会动的那几样：表头的针和两只红针、手操器的把手、每块铭牌上的字。别的都是方块模型。
 * 坐标以一格的十六分之一计，原点在面的左下角，z 朝着人。
 */
final class WallRenderer implements BlockEntityRenderer<WallPanelBlockEntity> {
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("textures/misc/white.png");
    /** 铭牌上写得下的地方：十六分之一格。 */
    private static final float PLATE_W = 9.6F, PLATE_H = 2.4F, PLATE_Y = 2.5F;
    /** 离这么远就不画字了，看不清也费。 */
    private static final double READABLE = 24;
    private static final int INK = 0xFF2E2A24, RED = 0xFFB0281C;

    private final Font font;

    WallRenderer(BlockEntityRendererProvider.Context context) {
        font = context.getFont();
    }

    @Override
    public void render(WallPanelBlockEntity panel, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (panel instanceof WallMimicBlockEntity || panel.getLevel() == null) return;
        Direction facing = panel.getBlockState().getValue(WallBlock.FACING);
        int lit = LevelRenderer.getLightColor(panel.getLevel(), panel.getBlockPos().relative(facing));
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        pose.translate(-0.5, 0, 0.5);
        pose.scale(1 / 16F, 1 / 16F, 1 / 16F);
        boolean near = Vec3.atCenterOf(panel.getBlockPos()).closerThan(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), READABLE);
        Component plate = panel.plate();
        int ink = INK;
        switch (panel) {
            case WallMeterBlockEntity meter -> {
                hand(pose, buffers, lit, meter.needle(), 6.9F, 0.35F, 0.05F, 0xFF1D1B1E);
                if (meter.lowLimit() > 0) hand(pose, buffers, lit, (float) meter.lowLimit(), 7.9F, 0.3F, 0.03F, 0xFFD24A36);
                if (meter.highLimit() < 1) hand(pose, buffers, lit, (float) meter.highLimit(), 7.9F, 0.3F, 0.03F, 0xFFD24A36);
                if (near) {
                    text(pose, buffers, lit, Component.literal(PanelArt.engraved(meter.from())), 2.3F, 7.6F, 2.6F, 1.1F, 0, INK);
                    text(pose, buffers, lit, Component.literal(PanelArt.engraved(meter.to())), 11.1F, 7.6F, 2.6F, 1.1F, 1, INK);
                    text(pose, buffers, lit, Component.literal(meter.unit()), 6, 10.4F, 4, 1.3F, 0.5F, INK);
                }
            }
            case WallSetterBlockEntity setter -> {
                float at = Mth.lerp((float) setter.wanted(), (float) WallSetterBlockEntity.BOTTOM * 16 + 0.5F, (float) WallSetterBlockEntity.TOP * 16 - 0.5F);
                quad(pose, buffers, lit, 4.5F, at - 0.9F, 11.5F, at + 0.9F, 0.3F, 0xFF24262C);
                quad(pose, buffers, lit, 4.9F, at - 0.5F, 11.1F, at + 0.5F, 0.32F, 0xFF565A64);
                quad(pose, buffers, lit, 4.9F, at - 0.1F, 11.1F, at + 0.1F, 0.34F, 0xFFF3EFE2);
            }
            case EventRecorderBlockEntity recorder -> {
                if (!recorder.headline().isEmpty()) {
                    plate = Component.literal(recorder.headline());
                    ink = RED;
                } else {
                    plate = panel.getBlockState().getBlock().getName();
                }
            }
            default -> { }
        }
        if (near) plate(pose, buffers, lit, plate, ink);
        pose.popPose();
    }

    /** 铭牌：一行写得下就写一行，写不下分两行，再写不下就缩小。 */
    private void plate(PoseStack pose, MultiBufferSource buffers, int light, Component words, int ink) {
        int wide = font.width(words);
        if (wide == 0) return;
        float scale = PLATE_H / font.lineHeight;
        if (wide * scale <= PLATE_W * 1.35F) {
            text(pose, buffers, light, words, 8 - PLATE_W / 2, PLATE_Y, PLATE_W, PLATE_H, 0.5F, ink);
            return;
        }
        List<FormattedCharSequence> lines = font.split(words, Math.max(40, wide / 2 + 12));
        float high = PLATE_H / Math.max(2, lines.size());
        for (int k = 0; k < lines.size(); k++) line(pose, buffers, light, lines.get(k), 8 - PLATE_W / 2, PLATE_Y + PLATE_H / 2 - high * (k + 0.5F), PLATE_W, high, 0.5F, ink);
    }

    private void text(PoseStack pose, MultiBufferSource buffers, int light, Component words, float x, float y, float wide, float high, float align, int ink) {
        line(pose, buffers, light, words.getVisualOrderText(), x, y, wide, high, align, ink);
    }

    /** 一行字，竖着居中在 y，放进 wide × high。 */
    private void line(PoseStack pose, MultiBufferSource buffers, int light, FormattedCharSequence words, float x, float y, float wide, float high, float align, int ink) {
        int needed = Math.max(1, font.width(words));
        float scale = Math.min(high / font.lineHeight, wide / needed);
        pose.pushPose();
        pose.translate(x + (wide - needed * scale) * align, y + scale * font.lineHeight / 2F, 0.06F);
        pose.scale(scale, -scale, scale);
        font.drawInBatch(words, 0, 0, ink, false, pose.last().pose(), buffers, Font.DisplayMode.POLYGON_OFFSET, 0, light);
        pose.popPose();
    }

    /** 表盘上的一根针：支点在面的 (8, 5.3)，一百度的扇形，0 在左。 */
    private static void hand(PoseStack pose, MultiBufferSource buffers, int light, float at, float length, float wide, float z, int colour) {
        pose.pushPose();
        pose.translate(8, 5.3F, 0);
        pose.mulPose(Axis.ZP.rotationDegrees((0.5F - at) * 100));
        quad(pose, buffers, light, -wide / 2, length > 7.5F ? length - 2.2F : 0.4F, wide / 2, length, z, colour);
        pose.popPose();
    }

    private static void quad(PoseStack pose, MultiBufferSource buffers, int light, float x0, float y0, float x1, float y1, float z, int colour) {
        VertexConsumer out = buffers.getBuffer(RenderType.entitySolid(WHITE));
        PoseStack.Pose at = pose.last();
        float[][] corners = {{x0, y0, 0, 1}, {x1, y0, 1, 1}, {x1, y1, 1, 0}, {x0, y1, 0, 0}};
        for (float[] corner : corners) {
            out.addVertex(at, corner[0], corner[1], z).setColor(colour).setUv(corner[2], corner[3]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(at, 0, 0, 1);
        }
    }

    @Override
    public int getViewDistance() {
        return 48;
    }
}
