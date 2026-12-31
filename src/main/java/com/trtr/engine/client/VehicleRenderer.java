package com.trtr.engine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.trtr.TRTR;
import com.trtr.engine.EngineModule;
import com.trtr.engine.Lorry;
import com.trtr.engine.MotorVehicle;
import com.trtr.engine.Tractor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * 载货汽车和拖拉机：车身、农具、轮子各是一个方块模型（scripts/generate_x_engine_data.py），轮子按走过的路转，前轮跟着方向盘打角。
 * 模型的原点是 16×16 的方格，这里的尺寸都是像素，从车的中心量起，车头朝 -z。
 */
abstract class VehicleRenderer<T extends MotorVehicle> extends EntityRenderer<T> {
    private static final ModelResourceLocation LORRY_CAB = part("lorry_cab"), LORRY_BED = part("lorry_bed"),
            WHEEL = part("wheel"), WHEEL_BARE = part("wheel_bare"), TRACTOR = part("tractor"),
            DRIVE_WHEEL = part("drive_wheel"), DRIVE_WHEEL_BARE = part("drive_wheel_bare"), PLOUGH = part("plough"), REAPER = part("reaper");
    static final ModelResourceLocation LOCOMOTIVE = part("locomotive");
    static final ModelResourceLocation[] PARTS = {LORRY_CAB, LORRY_BED, WHEEL, WHEEL_BARE, TRACTOR, DRIVE_WHEEL, DRIVE_WHEEL_BARE, PLOUGH, REAPER, LOCOMOTIVE};

    private static ModelResourceLocation part(String name) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "block/engine_" + name));
    }

    VehicleRenderer(EntityRendererProvider.Context context, float shadow) {
        super(context);
        shadowRadius = shadow;
    }

    abstract void body(T vehicle, float partialTick, PoseStack pose, MultiBufferSource buffers, int light);

    @Override
    public void render(T vehicle, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        float hurt = vehicle.getHurtTime() - partialTick;
        if (hurt > 0) {
            float damage = Math.max(vehicle.getDamage() - partialTick, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(hurt) * hurt * damage / 60 * vehicle.getHurtDir()));
        }
        // the engine shakes the frame it is bolted to
        if (vehicle.running()) pose.translate(0, Mth.sin((vehicle.tickCount + partialTick) * 2.2F) * 0.006, 0);
        body(vehicle, partialTick, pose, buffers, light);
        pose.popPose();
        super.render(vehicle, yaw, partialTick, pose, buffers, light);
    }

    /** 模型格子的西北下角放在 (x, y, z) 像素处。 */
    static void draw(ModelResourceLocation part, double x, double y, double z, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.translate(x / 16, y / 16, z / 16);
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(Sheets.cutoutBlockSheet()), null,
                minecraft.getModelManager().getModel(part), 1, 1, 1, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
        pose.popPose();
    }

    /** 一只轮子，轮心在 (x, radius, z)；steer 是打的角，度。 */
    static void wheel(ModelResourceLocation part, double x, double radius, double z, float roll, float steer, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        pose.translate(x / 16, radius / 16, z / 16);
        pose.mulPose(Axis.YP.rotationDegrees(steer));
        if (x < 0) pose.mulPose(Axis.YP.rotationDegrees(180)); // the hub cap looks outwards on both sides
        float turn = (float) (roll * 16 / radius);
        pose.mulPose(Axis.XP.rotation(x < 0 ? turn : -turn));
        draw(part, -8, -8, -8, pose, buffers, light);
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(T vehicle) {
        return InventoryMenu.BLOCK_ATLAS;
    }

    static final class LorryRenderer extends VehicleRenderer<Lorry> {
        LorryRenderer(EntityRendererProvider.Context context) {
            super(context, 1.1F);
        }

        @Override
        void body(Lorry lorry, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
            draw(LORRY_CAB, -8, 0, -14, pose, buffers, light);
            draw(LORRY_BED, -8, 0, -2, pose, buffers, light);
            float roll = Mth.lerp(partialTick, lorry.rollBefore, lorry.roll);
            var wheel = lorry.tyres().isEmpty() ? WHEEL_BARE : WHEEL;
            for (int side : new int[] {-1, 1}) {
                wheel(wheel, side * 12, 7, -20, roll, lorry.steering(), pose, buffers, light);
                wheel(wheel, side * 12, 7, 17, roll, 0, pose, buffers, light);
            }
        }
    }

    static final class TractorRenderer extends VehicleRenderer<Tractor> {
        TractorRenderer(EntityRendererProvider.Context context) {
            super(context, 0.9F);
        }

        @Override
        void body(Tractor tractor, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
            draw(TRACTOR, -8, 0, -8, pose, buffers, light);
            float roll = Mth.lerp(partialTick, tractor.rollBefore, tractor.roll);
            boolean bare = tractor.tyres().isEmpty();
            for (int side : new int[] {-1, 1}) {
                wheel(bare ? WHEEL_BARE : WHEEL, side * 9, 7, -14, roll, tractor.steering(), pose, buffers, light);
                wheel(bare ? DRIVE_WHEEL_BARE : DRIVE_WHEEL, side * 11, 12, 9, roll, 0, pose, buffers, light);
            }
            double lift = tractor.lowered() ? 0 : 5;
            if (tractor.implement().is(EngineModule.TRACTOR_PLOUGH.get())) draw(PLOUGH, -8, lift, 20, pose, buffers, light);
            else if (tractor.implement().is(EngineModule.REAPER.get())) draw(REAPER, -8, lift, -40, pose, buffers, light);
        }
    }
}
