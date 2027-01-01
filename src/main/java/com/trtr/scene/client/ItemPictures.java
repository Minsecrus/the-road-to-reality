package com.trtr.scene.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 把一件物品的图标画成像素（0xAARRGGBB），好放进 {@link com.trtr.scene.SceneCanvas}：成分定的颜色照染，
 * 放进去以后能跟着窑温发红、能只烧成半截。摆法和物品栏里的图标一样，立体的东西也是那个角度。
 */
public final class ItemPictures {
    /** 平面的图标一个贴图像素就是一点；立体的斜着看，细一倍才认得出。 */
    private static final int FLAT = 16, SOLID = 32;

    /** 正方形的一幅，边长 16 或 32。 */
    public static int[] of(ItemStack stack) {
        Minecraft minecraft = Minecraft.getInstance();
        BakedModel model = minecraft.getItemRenderer().getModel(stack, minecraft.level, null, 0);
        PoseStack pose = new PoseStack();
        model = model.applyTransform(ItemDisplayContext.GUI, pose, false);
        pose.translate(-0.5F, -0.5F, -0.5F);
        Picture picture = new Picture(model.isGui3d() ? SOLID : FLAT, pose.last().pose(), model.usesBlockLight());
        for (BakedModel pass : model.getRenderPasses(stack, false)) {
            for (int side = 0; side <= 6; side++) {
                for (BakedQuad quad : pass.getQuads(null, side == 6 ? null : Direction.from3DDataValue(side), RandomSource.create(42))) {
                    picture.add(quad, quad.isTinted() ? minecraft.getItemColors().getColor(stack, quad.getTintIndex()) : -1);
                }
            }
        }
        return picture.pixels;
    }

    /** 正投影，近的盖住远的。 */
    private static final class Picture {
        final int size;
        final int[] pixels;
        private final float[] depth;
        private final Matrix4f pose;
        private final boolean shaded;

        Picture(int size, Matrix4f pose, boolean shaded) {
            this.size = size;
            this.pose = pose;
            this.shaded = shaded;
            pixels = new int[size * size];
            depth = new float[size * size];
            Arrays.fill(depth, Float.NEGATIVE_INFINITY);
        }

        void add(BakedQuad quad, int tint) {
            int[] data = quad.getVertices();
            int stride = data.length / 4;
            float[][] corners = new float[4][];
            for (int i = 0; i < 4; i++) {
                int at = i * stride;
                Vector3f seen = pose.transformPosition(Float.intBitsToFloat(data[at]), Float.intBitsToFloat(data[at + 1]), Float.intBitsToFloat(data[at + 2]), new Vector3f());
                corners[i] = new float[] {(0.5F + seen.x) * size, (0.5F - seen.y) * size, seen.z, Float.intBitsToFloat(data[at + 4]), Float.intBitsToFloat(data[at + 5])};
            }
            // the icon's light: full on top, less on the sides, as on a block in the inventory
            float light = !shaded || !quad.isShade() ? 1 : switch (quad.getDirection()) {
                case UP -> 1;
                case DOWN -> 0.5F;
                case NORTH, SOUTH -> 0.8F;
                default -> 0.62F;
            };
            triangle(corners[0], corners[1], corners[2], quad.getSprite(), tint, light);
            triangle(corners[0], corners[2], corners[3], quad.getSprite(), tint, light);
        }

        private void triangle(float[] a, float[] b, float[] c, TextureAtlasSprite sprite, int tint, float light) {
            float area = (b[0] - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (b[1] - a[1]);
            if (Math.abs(area) < 1e-4F) return; // seen edge on
            int left = Math.max(0, (int) Math.min(a[0], Math.min(b[0], c[0]))), right = Math.min(size - 1, (int) Math.max(a[0], Math.max(b[0], c[0])));
            int top = Math.max(0, (int) Math.min(a[1], Math.min(b[1], c[1]))), bottom = Math.min(size - 1, (int) Math.max(a[1], Math.max(b[1], c[1])));
            for (int y = top; y <= bottom; y++) {
                for (int x = left; x <= right; x++) {
                    float px = x + 0.5F, py = y + 0.5F;
                    float v = ((px - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (py - a[1])) / area;
                    float w = ((b[0] - a[0]) * (py - a[1]) - (px - a[0]) * (b[1] - a[1])) / area;
                    float u = 1 - v - w;
                    if (u < -1e-4F || v < -1e-4F || w < -1e-4F) continue;
                    float near = u * a[2] + v * b[2] + w * c[2];
                    if (near < depth[y * size + x] - 1e-4F) continue;
                    int colour = sample(sprite, u * a[3] + v * b[3] + w * c[3], u * a[4] + v * b[4] + w * c[4]);
                    if (colour >>> 24 < 128) continue;
                    depth[y * size + x] = near;
                    pixels[y * size + x] = 0xFF000000 | channel(colour, tint >> 16, light) << 16 | channel(colour >> 8, tint >> 8, light) << 8
                            | channel(colour >> 16, tint, light);
                }
            }
        }

        private static int channel(int colour, int tint, float light) {
            return (int) ((colour & 255) * (tint & 255) / 255 * light);
        }

        /** 图集坐标换回这张贴图自己的像素，0xAABBGGRR。 */
        private static int sample(TextureAtlasSprite sprite, float u, float v) {
            int width = sprite.contents().width(), height = sprite.contents().height();
            int x = (int) ((u - sprite.getU0()) / (sprite.getU1() - sprite.getU0()) * width), y = (int) ((v - sprite.getV0()) / (sprite.getV1() - sprite.getV0()) * height);
            return sprite.getPixelRGBA(0, Math.clamp(x, 0, width - 1), Math.clamp(y, 0, height - 1));
        }
    }

    private ItemPictures() {}
}
