package com.trtr.handwork.client;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.trtr.TRTR;
import com.trtr.handwork.HandWork;
import com.trtr.handwork.HandworkBlockEntity;
import com.trtr.handwork.HandworkModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * 客户端：石面上的矿、筛里的料，都拿那件物品自己的样子平放着画，品位和成色跟背包里看到的一样。
 * 筛子连同里面的料由这里整只画，摇的时候一起晃。刮皮桩的样子全在方块状态里，不用画。
 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class HandworkClient {
    /** 摇一下晃多久，刻；比两下之间的四刻略长，连着摇就不停。 */
    private static final float SWAY_TICKS = 6;
    private static final float SWAY = 0.07F;
    private static final float THIN = 0.02F;
    /** 料搁在筛网上，刚好露出最厚的那层泥沙。 */
    private static final float IN_SIEVE = 13.5F / 16;

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(HandworkModule.ENTITY.get(), context -> new Renderer());
    }

    private static final class Renderer implements BlockEntityRenderer<HandworkBlockEntity> {
        @Override
        public void render(HandworkBlockEntity bench, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            Level level = bench.getLevel();
            if (level == null || bench.work() == HandWork.SCRAPE || bench.work() == HandWork.CHOP) return;
            long seed = bench.getBlockPos().asLong();
            pose.pushPose();
            if (bench.work() == HandWork.CRUSH) {
                heap(bench.raw(), 1, 0.12F, 0.2F, 0.3F, 0.8F, 0, 0.36F, seed, level, pose, buffers, light, overlay);
                struck(bench, seed, level, pose, buffers, light, overlay);
                heap(bench.done(), 0, 0.7F, 0.25F, 0.86F, 0.75F, 0, 0.36F, seed + 99, level, pose, buffers, light, overlay);
            } else {
                float since = level.getGameTime() - bench.strokeAt() + partialTick;
                if (since < SWAY_TICKS) {
                    float turn = (level.getGameTime() % 24000 + partialTick) * Mth.HALF_PI;
                    float wide = SWAY * (1 - since / SWAY_TICKS);
                    pose.translate(Mth.sin(turn) * wide, -Math.abs(Mth.cos(turn)) * wide * 0.5F, Mth.cos(turn) * wide);
                }
                Minecraft minecraft = Minecraft.getInstance();
                minecraft.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(Sheets.cutoutBlockSheet()), null,
                        minecraft.getBlockRenderer().getBlockModel(bench.getBlockState()), 1, 1, 1, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
                heap(bench.raw(), 0, 0.24F, 0.25F, 0.5F, 0.75F, IN_SIEVE, 0.34F, seed, level, pose, buffers, light, overlay);
                heap(bench.done(), 0, 0.6F, 0.25F, 0.76F, 0.75F, IN_SIEVE, 0.34F, seed + 99, level, pose, buffers, light, overlay);
            }
            pose.popPose();
        }

        /** 正在敲的那块：整块，裂成两半，再裂成四小块。 */
        private static void struck(HandworkBlockEntity bench, long seed, Level level, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            if (bench.raw().isEmpty()) return;
            ItemStack chunk = bench.raw().getFirst();
            int pieces = 1 << Integer.bitCount(bench.worked());
            float size = 0.46F / Mth.sqrt(pieces);
            for (int i = 0; i < pieces; i++) {
                double angle = Math.PI * 2 * i / pieces + 0.6;
                float out = pieces == 1 ? 0 : 0.15F;
                lay(chunk, 0.5F + out * (float) Math.cos(angle), 0, 0.5F + out * (float) Math.sin(angle), 70 * i, size,
                        (int) seed + i, level, pose, buffers, light, overlay);
            }
        }

        /** 一小堆：每多一倍多画一件，种类按堆里的先后分。skip：第一件另外画着。 */
        private static void heap(List<ItemStack> stacks, int skip, float x0, float z0, float x1, float z1, float y, float size, long seed,
                Level level, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            int count = stacks.stream().mapToInt(ItemStack::getCount).sum() - skip;
            if (count <= 0) return;
            int shown = 1 + Mth.log2(count);
            RandomSource random = RandomSource.create(seed);
            for (int i = 0; i < shown; i++) {
                int nth = skip + count * i / shown;
                int index = 0;
                while (nth >= stacks.get(index).getCount()) nth -= stacks.get(index++).getCount();
                lay(stacks.get(index), Mth.lerp(random.nextFloat(), x0, x1), y + THIN * i, Mth.lerp(random.nextFloat(), z0, z1),
                        random.nextFloat() * 360, size, (int) seed + i, level, pose, buffers, light, overlay);
            }
        }

        /** 平放一件物品，y 是它的底面。 */
        private static void lay(ItemStack stack, float x, float y, float z, float turn, float size, int seed, Level level, PoseStack pose,
                MultiBufferSource buffers, int light, int overlay) {
            pose.pushPose();
            pose.translate(x, y + size / 32, z);
            pose.mulPose(Axis.YP.rotationDegrees(turn));
            pose.mulPose(Axis.XP.rotationDegrees(90));
            pose.scale(size, size, size);
            Minecraft.getInstance().getItemRenderer().renderStatic(stack, ItemDisplayContext.FIXED, light, overlay, pose, buffers, level, seed);
            pose.popPose();
        }
    }

    private HandworkClient() {}
}
