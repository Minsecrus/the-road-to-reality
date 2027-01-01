package com.trtr.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.trtr.TRTR;
import com.trtr.interaction.WorkSpots;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** 画能下手的部位（{@link WorkSpots}）：手够得着的格子每刻问一遍，准星指着的那处亮，旁边的淡。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class WorkSpotClient {
    /** 轮廓离开部位表面一点，免得和模型抢深度。 */
    private static final double LIFT = 0.004;

    private record Drawn(BlockPos pos, List<AABB> boxes, boolean aimed) {}

    private static List<Drawn> spots = List.of();

    @SubscribeEvent
    public static void onTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null || player.isSpectator() || !player.getAbilities().mayBuild) {
            spots = List.of();
            return;
        }
        BlockHitResult hit = minecraft.hitResult instanceof BlockHitResult block && block.getType() == HitResult.Type.BLOCK ? block : null;
        List<Drawn> found = new ArrayList<>();
        int reach = Mth.ceil(player.blockInteractionRange());
        BlockPos eye = BlockPos.containing(player.getEyePosition());
        for (BlockPos at : BlockPos.betweenClosed(eye.offset(-reach, -reach, -reach), eye.offset(reach, reach, reach))) {
            BlockState state = minecraft.level.getBlockState(at);
            if (!(state.getBlock() instanceof WorkSpots.Source source) || !player.canInteractWithBlock(at, 0)) continue;
            boolean aimed = hit != null && hit.getBlockPos().equals(at);
            VoxelShape spot = source.workSpot(state, minecraft.level, at, player,
                    aimed ? hit.getLocation().subtract(Vec3.atLowerCornerOf(at)) : null);
            if (spot != null && !spot.isEmpty()) found.add(new Drawn(at.immutable(), spot.toAabbs(), aimed));
        }
        WorkSpots.Spot place = WorkSpots.aim(minecraft.level, player, hit);
        if (place != null) found.add(new Drawn(place.pos(), place.shape().toAabbs(), true));
        spots = found;
    }

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || spots.isEmpty()) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.options.hideGui) return;
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        for (Drawn spot : spots) {
            pose.pushPose();
            pose.translate(spot.pos().getX() - camera.x, spot.pos().getY() - camera.y, spot.pos().getZ() - camera.z);
            for (AABB box : spot.boxes()) {
                LevelRenderer.renderLineBox(pose, lines, box.inflate(LIFT), 1F, 0.86F, 0.5F, spot.aimed() ? 0.9F : 0.35F);
            }
            pose.popPose();
        }
        buffers.endBatch(RenderType.lines());
    }

    private WorkSpotClient() {}
}
