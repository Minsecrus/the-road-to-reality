package com.trtr.grid.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.trtr.TRTR;
import com.trtr.component.Compositions;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.grid.GridModule;
import com.trtr.grid.LineEnd;
import com.trtr.grid.LineSpan;
import com.trtr.grid.SupportBlockEntity;
import com.trtr.process.PowerLines;
import com.trtr.process.ProductForm;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/**
 * 架空线的画法（仅客户端）。每根线是一条总是面对镜头的窄带，一段一个四边形；算好的点留着，两秒才重取一次光照。
 * 离得远了带子按距离加宽，始终有一像素多，隔几百格也看得见。
 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class GridClient {
    private static final ResourceLocation WIRE = ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "block/fire/steel");
    private static final int RELIGHT_TICKS = 40;
    /** 线的半宽，格；带冰的更粗。远处的半宽按距离乘这个数（70° 视角、1080 行时一像素约合距离的 0.0013）。 */
    private static final double HALF = 0.025, PER_BLOCK = 0.0009;

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(GridModule.SUPPORT_ENTITY.get(), context -> new Renderer());
    }

    /** 线卷是拿什么金属拉的就是什么颜色。 */
    @SubscribeEvent
    public static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> {
            Mixture metal = Compositions.of(stack);
            return layer != 0 ? -1 : 0xFF000000 | (metal.isEmpty() ? TRTRSubstances.COPPER.colorTint() : ProductForm.tintOfMetal(metal));
        }, GridModule.CONDUCTOR_COIL.get(), GridModule.STEEL_CORED_COIL.get());
    }

    /** 一根线上的点，相对支架所在的方块。 */
    private record Path(Vec3[] points, int[] light, float[] colour, double half) {}

    private record Drawn(List<Path> paths, long relight) {}

    private static float[] rgb(int colour) {
        return new float[] {(colour >> 16 & 255) / 255F, (colour >> 8 & 255) / 255F, (colour & 255) / 255F};
    }

    /** 新线的本色；热了发暗红，裹了冰发白。 */
    private static float[] colour(LineSpan.View span) {
        float[] own = rgb(switch (span.conductor()) {
            case COPPER -> 0x8A5C3C;
            case ALUMINIUM -> 0xB9BEC4;
            case STEEL_CORED -> 0x9AA0A8;
            case IRON -> 0x5E5A58;
        });
        float[] toward = rgb(span.ice() > 0 ? 0xE8F2FA : 0xC03A1C);
        float share = span.ice() > 0 ? 0.4F + 0.2F * span.ice() : Math.max(0, span.heat() - 1) * 0.35F;
        for (int i = 0; i < 3; i++) own[i] = Mth.lerp(share, own[i], toward[i]);
        return own;
    }

    private static final class Renderer implements BlockEntityRenderer<SupportBlockEntity> {
        @Override
        public void render(SupportBlockEntity support, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            Level level = support.getLevel();
            if (level == null || support.views().isEmpty()) return;
            Drawn drawn = support.drawn instanceof Drawn kept ? kept : null;
            if (drawn == null || Math.abs(drawn.relight() - RELIGHT_TICKS / 2 - level.getGameTime()) > RELIGHT_TICKS / 2) {
                support.drawn = drawn = new Drawn(paths(level, support), level.getGameTime() + RELIGHT_TICKS);
            }
            if (drawn.paths().isEmpty()) return;
            Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition().subtract(Vec3.atLowerCornerOf(support.getBlockPos()));
            TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(WIRE);
            VertexConsumer buffer = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
            for (Path path : drawn.paths()) ribbon(buffer, pose.last(), sprite, path, eye);
        }

        /** 每档只由一头画：先系的那头不在客户端时由另一头画。 */
        private static List<Path> paths(Level level, SupportBlockEntity support) {
            List<Path> paths = new ArrayList<>();
            BlockPos here = support.getBlockPos();
            for (LineSpan.View span : support.views()) {
                BlockPos first = span.a().pos();
                if (!first.equals(here) && level.getBlockEntity(first) instanceof SupportBlockEntity) continue;
                float[] colour = colour(span);
                double half = HALF + 0.02 * span.ice();
                for (LineEnd.Strand strand : LineEnd.strands(span.a(), span.b())) {
                    if (span.down()) {
                        paths.add(path(level, here, fallen(level, strand.from(), strand.to()), colour, half));
                        paths.add(path(level, here, fallen(level, strand.to(), strand.from()), colour, half));
                    } else {
                        paths.add(path(level, here, hanging(strand, span.heat(), span.ice()), colour, half));
                    }
                }
                if (span.earthed()) paths.add(path(level, here, hanging(LineEnd.earthWire(span.a(), span.b()), 0, span.ice()), rgb(0x55585E), HALF * 0.7));
            }
            return paths;
        }

        private static Vec3[] hanging(LineEnd.Strand strand, int heat, int ice) {
            int pieces = Mth.clamp(Mth.ceil(strand.span() / 3), 8, 40);
            Vec3[] points = new Vec3[pieces + 1];
            for (int i = 0; i <= pieces; i++) points[i] = strand.at((double) i / pieces, heat, ice);
            return points;
        }

        /** 断线的半边：从瓷瓶上垂下来，拖在地上。 */
        private static Vec3[] fallen(Level level, Vec3 from, Vec3 to) {
            double reach = from.distanceTo(to) * 0.45;
            int pieces = Mth.clamp(Mth.ceil(reach), 6, 60);
            Vec3 along = new Vec3(to.x - from.x, 0, to.z - from.z).normalize();
            Vec3[] points = new Vec3[pieces + 1];
            for (int i = 0; i <= pieces; i++) {
                double out = reach * i / pieces;
                Vec3 at = from.add(along.scale(out));
                double ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(at.x), Mth.floor(at.z)) + 0.04;
                points[i] = new Vec3(at.x, i == 0 ? from.y : Math.max(Math.min(ground, from.y), from.y - 2.5 * out), at.z);
            }
            return points;
        }

        private static Path path(Level level, BlockPos here, Vec3[] points, float[] colour, double half) {
            int[] light = new int[points.length];
            Vec3 origin = Vec3.atLowerCornerOf(here);
            Vec3[] local = new Vec3[points.length];
            for (int i = 0; i < points.length; i++) {
                light[i] = LevelRenderer.getLightColor(level, BlockPos.containing(points[i]));
                local[i] = points[i].subtract(origin);
            }
            return new Path(local, light, colour, half);
        }

        private static void ribbon(VertexConsumer buffer, PoseStack.Pose pose, TextureAtlasSprite sprite, Path path, Vec3 eye) {
            Vec3[] points = path.points();
            Vec3 before = side(points[0], points[1], eye, path.half());
            for (int i = 1; i < points.length; i++) {
                Vec3 after = side(points[i], points[Math.min(i + 1, points.length - 1)].subtract(points[i - 1]).add(points[i]), eye, path.half());
                corner(buffer, pose, points[i - 1].subtract(before), sprite.getU(0), sprite.getV(0), path.light()[i - 1], path.colour());
                corner(buffer, pose, points[i].subtract(after), sprite.getU(1), sprite.getV(0), path.light()[i], path.colour());
                corner(buffer, pose, points[i].add(after), sprite.getU(1), sprite.getV(0.1F), path.light()[i], path.colour());
                corner(buffer, pose, points[i - 1].add(before), sprite.getU(0), sprite.getV(0.1F), path.light()[i - 1], path.colour());
                before = after;
            }
        }

        /** 垂直于线、也垂直于视线的半宽。 */
        private static Vec3 side(Vec3 at, Vec3 next, Vec3 eye, double half) {
            Vec3 view = eye.subtract(at);
            Vec3 side = next.subtract(at).cross(view);
            double length = side.length();
            return length < 1e-6 ? new Vec3(0, half, 0) : side.scale(Math.max(half, PER_BLOCK * view.length()) / length);
        }

        private static void corner(VertexConsumer buffer, PoseStack.Pose pose, Vec3 at, float u, float v, int light, float[] colour) {
            buffer.addVertex(pose, (float) at.x, (float) at.y, (float) at.z).setColor(colour[0], colour[1], colour[2], 1).setUv(u, v)
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 1, 0);
        }

        @Override
        public AABB getRenderBoundingBox(SupportBlockEntity support) {
            AABB box = new AABB(support.getBlockPos());
            for (LineSpan.View span : support.views()) {
                box = box.minmax(new AABB(span.a().pos())).minmax(new AABB(span.b().pos()));
            }
            return support.views().isEmpty() ? box : box.inflate(2).expandTowards(0, -8, 0);
        }

        @Override
        public boolean shouldRenderOffScreen(SupportBlockEntity support) {
            return true; // the wires are seen when the pole's own section is not
        }

        @Override
        public int getViewDistance() {
            return 512;
        }
    }

    private GridClient() {}
}
