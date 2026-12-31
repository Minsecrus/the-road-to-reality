package com.trtr.haulage.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.trtr.haulage.Locomotive;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.phys.Vec3;

/** 机车：像原版矿车那样贴着轨道的弯和坡，车头朝同步过来的方向。 */
public final class LocomotiveRenderer extends EntityRenderer<Locomotive> {
    private final ModelResourceLocation model;

    public LocomotiveRenderer(EntityRendererProvider.Context context, ModelResourceLocation model) {
        super(context);
        this.model = model;
        shadowRadius = 0.8F;
    }

    @Override
    public void render(Locomotive engine, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        Vec3 way = Vec3.directionFromRotation(0, engine.frontYaw());
        double x = Mth.lerp(partialTick, engine.xOld, engine.getX());
        double y = Mth.lerp(partialTick, engine.yOld, engine.getY());
        double z = Mth.lerp(partialTick, engine.zOld, engine.getZ());
        Vec3 onTrack = engine.getPos(x, y, z);
        if (onTrack != null) {
            Vec3 one = engine.getPosOffs(x, y, z, 0.3);
            Vec3 other = engine.getPosOffs(x, y, z, -0.3);
            if (one == null) one = onTrack;
            if (other == null) other = onTrack;
            pose.translate(onTrack.x - x, (one.y + other.y) / 2 - y, onTrack.z - z);
            Vec3 along = one.subtract(other);
            if (along.lengthSqr() > 1e-6) way = along.dot(way) < 0 ? along.scale(-1) : along;
        }
        pose.mulPose(Axis.YP.rotationDegrees(270 - (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG)));
        pose.mulPose(Axis.XP.rotationDegrees((float) (Mth.atan2(way.y, way.horizontalDistance()) * Mth.RAD_TO_DEG)));
        float hurt = engine.getHurtTime() - partialTick;
        if (hurt > 0) {
            float damage = Math.max(engine.getDamage() - partialTick, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(hurt) * hurt * damage / 60 * engine.getHurtDir()));
        }
        pose.translate(-0.5, 0, -0.5);
        BlockModels.draw(model, pose, buffers, light);
        pose.popPose();
        super.render(engine, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(Locomotive engine) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
