package com.trtr.client;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.block.CrucibleFurnaceBlock;
import com.trtr.block.KilnBlock;
import com.trtr.block.Looks;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.process.ChargeLook;
import com.trtr.process.KilnShelf;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.model.pipeline.VertexConsumerWrapper;

/**
 * 客户端：揭开盖的坩埚里的炉料、陶窑窑口里的坯。炉体、柴火、灰和火色在方块状态里，这两样不在：
 * 炉料是矿、渣、炭、金属按任意比例混着，金属又各有各的颜色；四格坯各是各的东西、各烧到各的一步。
 * 写进方块状态要和朝向、火色相乘，几千种还说不准。服务端只在看上去变了时才发一次
 * （{@link CrucibleFurnaceBlockEntity#look()}、{@link KilnBlockEntity#shown()}）。
 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class FurnaceContents {
    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(TRTRBlockEntities.CRUCIBLE_FURNACE.get(), context -> new Pot());
        event.registerBlockEntityRenderer(TRTRBlockEntities.KILN.get(), context -> new Mouth());
    }

    private static final class Pot implements BlockEntityRenderer<CrucibleFurnaceBlockEntity> {
        @Override
        public void render(CrucibleFurnaceBlockEntity furnace, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            BlockState state = furnace.getBlockState();
            if (state.getValue(CrucibleFurnaceBlock.OPEN)) charge(furnace.look(), state.getValue(Looks.HEAT), pose, buffers, light);
        }
    }

    private static final class Mouth implements BlockEntityRenderer<KilnBlockEntity> {
        @Override
        public void render(KilnBlockEntity kiln, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            BlockState state = kiln.getBlockState();
            ware(kiln.shown(), state.getValue(KilnBlock.FACING), state.getValue(Looks.HEAT), pose, buffers, light, kiln.getLevel());
        }
    }

    /** 坩埚里的炉料。姿态的原点是方块的西北下角，一格一单位。 */
    public static void charge(ChargeLook look, int heat, PoseStack pose, MultiBufferSource buffers, int light) {
        List<ChargeLook.Box> boxes = look.boxes(heat);
        if (boxes.isEmpty()) return;
        VertexConsumer buffer = buffers.getBuffer(Sheets.cutoutBlockSheet());
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        for (ChargeLook.Box box : boxes) {
            TextureAtlasSprite sprite = atlas.apply(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "block/fire/" + box.texture()));
            for (Direction side : Direction.values()) {
                if (side != Direction.DOWN && (side == Direction.UP || !box.topOnly())) face(buffer, pose.last(), box, side, sprite, light);
            }
        }
    }

    private static void face(VertexConsumer buffer, PoseStack.Pose pose, ChargeLook.Box box, Direction side, TextureAtlasSprite sprite, int light) {
        float x0 = (float) box.x0() / 16, y0 = (float) box.y0() / 16, z0 = (float) box.z0() / 16;
        float x1 = (float) box.x1() / 16, y1 = (float) box.y1() / 16, z1 = (float) box.z1() / 16;
        // 从面外看去，左上、左下、右下、右上。
        float[][] corners = switch (side) {
            case NORTH -> new float[][] {{x1, y1, z0}, {x1, y0, z0}, {x0, y0, z0}, {x0, y1, z0}};
            case SOUTH -> new float[][] {{x0, y1, z1}, {x0, y0, z1}, {x1, y0, z1}, {x1, y1, z1}};
            case WEST -> new float[][] {{x0, y1, z0}, {x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}};
            case EAST -> new float[][] {{x1, y1, z1}, {x1, y0, z1}, {x1, y0, z0}, {x1, y1, z0}};
            default -> new float[][] {{x0, y1, z0}, {x0, y1, z1}, {x1, y1, z1}, {x1, y1, z0}};
        };
        double wide = side.getAxis() == Direction.Axis.X ? box.z1() - box.z0() : box.x1() - box.x0();
        double tall = side == Direction.UP ? box.z1() - box.z0() : box.y1() - box.y0();
        boolean whole = box.texels() == 0;
        float u0 = (float) box.u() / 16, v0 = (float) box.v() / 16;
        float u1 = whole ? 1 : Math.min(1, u0 + (float) (wide * box.texels() / 16));
        float v1 = whole ? 1 : Math.min(1, v0 + (float) (tall * box.texels() / 16));
        float[][] at = {{u0, v0}, {u0, v1}, {u1, v1}, {u1, v0}};
        // 自己发光的面不分明暗：法线一律朝上。
        float nx = box.glow() ? 0 : side.getStepX(), ny = box.glow() ? 1 : side.getStepY(), nz = box.glow() ? 0 : side.getStepZ();
        for (int i = 0; i < 4; i++) {
            buffer.addVertex(pose, corners[i][0], corners[i][1], corners[i][2]).setColor(0xFF000000 | box.tint())
                    .setUv(sprite.getU(at[i][0]), sprite.getV(at[i][1])).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(box.glow() ? LightTexture.FULL_BRIGHT : light).setNormal(pose, nx, ny, nz);
        }
    }

    /** 窑口里的坯，照实物画，与窑同温：烧红了跟着发亮，凉下来一起褪。姿态的原点是方块的西北下角。 */
    public static void ware(List<ItemStack> ware, Direction facing, int heat, PoseStack pose, MultiBufferSource buffers, int light, Level level) {
        MultiBufferSource glowing = heat < 2 ? buffers : type -> new Hot(buffers.getBuffer(type), heat);
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - facing.toYRot()));
        pose.translate(-0.5, 0, -0.5);
        float size = (float) KilnShelf.SIZE / 16;
        for (int slot = 0; slot < ware.size(); slot++) {
            if (ware.get(slot).isEmpty()) continue;
            pose.pushPose();
            pose.translate(KilnShelf.x(slot) / 16, KilnShelf.FLOOR / 16 + size / 2, KilnShelf.z(slot) / 16);
            pose.scale(size, size, size);
            Minecraft.getInstance().getItemRenderer().renderStatic(ware.get(slot), ItemDisplayContext.FIXED,
                    heat < 2 ? light : LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, glowing, level, slot);
            pose.popPose();
        }
        pose.popPose();
    }

    /** 把画出来的颜色往热色偏。顶点色只能压暗，所以热色先提到最亮，只取它的色相。 */
    private static final class Hot extends VertexConsumerWrapper {
        private final float[] keep = new float[3];

        Hot(VertexConsumer parent, int heat) {
            super(parent);
            int glow = ChargeLook.glow(heat);
            float most = Math.max(glow >> 16 & 255, Math.max(glow >> 8 & 255, glow & 255));
            for (int i = 0; i < 3; i++) keep[i] = (float) (1 + ((glow >> 16 - 8 * i & 255) / most - 1) * 0.75 * ChargeLook.glowShare(heat));
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            return super.setColor(Math.round(r * keep[0]), Math.round(g * keep[1]), Math.round(b * keep[2]), a);
        }
    }

    private FurnaceContents() {}
}
