package com.trtr.rockbreak;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.trtr.TRTR;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * 受热的岩石显示发红裂纹（docs/012 六 火烧法第 1 步）。服务端按 {@link RockData#glowOf} 同步发红的档；
 * 这里在每个露在空气里的面上画一层自发光的裂纹，档越高越亮。纹样是 {@code trtr:textures/block/rock_glow.png}。
 * 只画玩家周围 3 个区块里的；只经过编译，没有在客户端里跑过。
 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class RockGlowClient {
    public static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "textures/block/rock_glow.png");
    private static final int CHUNK_RADIUS = 3;
    /** 离面这么远画，免得和方块本身抢深度。 */
    private static final float LIFT = 0.002F;

    @SubscribeEvent
    public static void onRender(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft minecraft = Minecraft.getInstance();
        ClientLevel level = minecraft.level;
        if (level == null || minecraft.player == null) return;
        Vec3 camera = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer consumer = null;
        int cx = minecraft.player.chunkPosition().x, cz = minecraft.player.chunkPosition().z;
        BlockPos.MutableBlockPos near = new BlockPos.MutableBlockPos();
        for (int x = cx - CHUNK_RADIUS; x <= cx + CHUNK_RADIUS; x++) {
            for (int z = cz - CHUNK_RADIUS; z <= cz + CHUNK_RADIUS; z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                RockData data = chunk == null ? null : chunk.getExistingDataOrNull(RockBreakModule.ROCK_DATA.get());
                if (data == null) continue;
                for (Long2ObjectMap.Entry<RockData.Cell> entry : data.cells.long2ObjectEntrySet()) {
                    int glow = entry.getValue().glow;
                    if (glow <= 0) continue;
                    BlockPos pos = BlockPos.of(entry.getLongKey());
                    if (consumer == null) consumer = buffers.getBuffer(RenderType.eyes(TEXTURE));
                    pose.pushPose();
                    pose.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
                    for (Direction side : Direction.values()) {
                        near.setWithOffset(pos, side);
                        if (!level.getBlockState(near).isSolidRender(level, near)) face(consumer, pose.last(), side, glow);
                    }
                    pose.popPose();
                }
            }
        }
        if (consumer != null) buffers.endBatch(RenderType.eyes(TEXTURE));
    }

    /** 一个面上的四个顶点；颜色按档从暗红到橙红。 */
    private static void face(VertexConsumer consumer, PoseStack.Pose pose, Direction side, int glow) {
        float share = glow / (float) RockData.GLOW_BANDS;
        int red = (int) (120 + 135 * share), green = (int) (20 + 90 * share * share), blue = 10, alpha = 255;
        float lo = -LIFT, hi = 1 + LIFT;
        float[][] corners = switch (side) {
            case UP -> new float[][] {{0, hi, 0}, {0, hi, 1}, {1, hi, 1}, {1, hi, 0}};
            case DOWN -> new float[][] {{0, lo, 1}, {0, lo, 0}, {1, lo, 0}, {1, lo, 1}};
            case NORTH -> new float[][] {{1, 1, lo}, {1, 0, lo}, {0, 0, lo}, {0, 1, lo}};
            case SOUTH -> new float[][] {{0, 1, hi}, {0, 0, hi}, {1, 0, hi}, {1, 1, hi}};
            case WEST -> new float[][] {{lo, 1, 0}, {lo, 0, 0}, {lo, 0, 1}, {lo, 1, 1}};
            case EAST -> new float[][] {{hi, 1, 1}, {hi, 0, 1}, {hi, 0, 0}, {hi, 1, 0}};
        };
        float[][] uv = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
        for (int i = 0; i < 4; i++) {
            consumer.addVertex(pose, corners[i][0], corners[i][1], corners[i][2]).setColor(red, green, blue, alpha)
                    .setUv(uv[i][0], uv[i][1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                    .setNormal(pose, side.getStepX(), side.getStepY(), side.getStepZ());
        }
    }

    private RockGlowClient() {}
}
