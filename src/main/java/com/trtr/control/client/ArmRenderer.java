package com.trtr.control.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.trtr.TRTR;
import com.trtr.control.RobotArmBlockEntity;
import com.trtr.process.Manipulator;
import com.trtr.process.Manipulator.Grip;
import com.trtr.process.Manipulator.Pose;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * 机械手会动的那几节：肩膀转，大臂俯仰，套管和推杆一节一节伸出去，头上是夹具和它夹着的东西。
 * 模型里肩膀在方格正中、离地 {@link Manipulator#PIVOT} 格；套管、推杆、夹具的接头都在模型的 z = 8 那一面。
 */
final class ArmRenderer implements BlockEntityRenderer<RobotArmBlockEntity> {
    private static final ModelResourceLocation SHOULDER = part("robot_arm_shoulder"), BOOM = part("robot_arm_boom"), SLEEVE = part("robot_arm_sleeve"), ROD = part("robot_arm_rod");
    private static final ModelResourceLocation[] HANDS = new ModelResourceLocation[Grip.values().length];

    static {
        for (Grip grip : Grip.values()) HANDS[grip.ordinal()] = part("robot_arm_" + grip.key());
    }

    /** 大臂露在肩膀前头多长，夹具自己多长，格。 */
    private static final double BOOM_END = 12 / 16.0, HAND = 6 / 16.0;

    static ModelResourceLocation[] parts() {
        return new ModelResourceLocation[] {SHOULDER, BOOM, SLEEVE, ROD, HANDS[0], HANDS[1], HANDS[2]};
    }

    private static ModelResourceLocation part(String name) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "block/" + name));
    }

    ArmRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public void render(RobotArmBlockEntity arm, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Pose now = arm.pose(partialTick);
        int lit = arm.getLevel() == null ? light : LevelRenderer.getLightColor(arm.getLevel(), arm.getBlockPos().above());
        pose.pushPose();
        pose.translate(0.5, Manipulator.PIVOT, 0.5);
        pose.mulPose(Axis.YP.rotation((float) now.yaw()));
        draw(SHOULDER, pose, buffers, lit, -Manipulator.PIVOT, -0.5);
        pose.mulPose(Axis.XP.rotation((float) -now.pitch()));
        draw(BOOM, pose, buffers, lit, -Manipulator.PIVOT, -0.5);
        double end = now.length() - HAND, sleeve = BOOM_END + (end - (Manipulator.RETRACTED - HAND)) / 2;
        draw(SLEEVE, pose, buffers, lit, -0.5, sleeve - 0.5);
        draw(ROD, pose, buffers, lit, -0.5, end - 0.5);
        if (arm.grip() != null) draw(HANDS[arm.grip().ordinal()], pose, buffers, lit, -0.5, end - 0.5);
        if (!arm.inHand().isEmpty()) {
            pose.translate(0, 0, now.length() - 0.05);
            pose.scale(0.45F, 0.45F, 0.45F);
            Minecraft.getInstance().getItemRenderer().renderStatic(arm.inHand(), ItemDisplayContext.FIXED, lit, OverlayTexture.NO_OVERLAY, pose, buffers, arm.getLevel(), 0);
        }
        pose.popPose();
    }

    private static void draw(ModelResourceLocation part, PoseStack pose, MultiBufferSource buffers, int light, double up, double out) {
        Minecraft minecraft = Minecraft.getInstance();
        pose.pushPose();
        pose.translate(-0.5, up, out);
        minecraft.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(Sheets.cutoutBlockSheet()), null,
                minecraft.getModelManager().getModel(part), 1, 1, 1, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(RobotArmBlockEntity arm) {
        return new AABB(arm.getBlockPos()).inflate(Manipulator.REACH + 0.5);
    }
}
