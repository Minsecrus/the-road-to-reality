package com.trtr.scene.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

/**
 * 把一件物品的图标取成 16×16 个像素（0xAARRGGBB），好画进 {@link com.trtr.scene.SceneCanvas}：
 * 成分定的颜色照染，画进去以后能跟着窑温发红、能只烧成半截。方块取正面那一面。
 */
public final class ItemPictures {
    public static final int SIZE = 16;

    public static int[] of(ItemStack stack) {
        Minecraft minecraft = Minecraft.getInstance();
        BakedModel model = minecraft.getItemRenderer().getModel(stack, minecraft.level, null, 0);
        RandomSource random = RandomSource.create(42);
        List<BakedQuad> quads = new ArrayList<>(model.getQuads(null, null, random));
        quads.addAll(model.getQuads(null, Direction.SOUTH, random));
        int[] picture = new int[SIZE * SIZE];
        Set<String> laid = new HashSet<>();
        for (BakedQuad quad : quads) {
            if (quad.getDirection() != Direction.SOUTH || !laid.add(quad.getSprite().contents().name() + "#" + quad.getTintIndex())) continue;
            lay(picture, quad.getSprite(), quad.isTinted() ? minecraft.getItemColors().getColor(stack, quad.getTintIndex()) : -1);
        }
        if (laid.isEmpty()) lay(picture, model.getParticleIcon(), -1);
        return picture;
    }

    private static void lay(int[] picture, TextureAtlasSprite sprite, int tint) {
        int width = sprite.contents().width(), height = sprite.contents().height();
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int abgr = sprite.getPixelRGBA(0, x * width / SIZE, y * height / SIZE);
                if (abgr >>> 24 < 128) continue;
                int red = (abgr & 255) * (tint >> 16 & 255) / 255, green = (abgr >> 8 & 255) * (tint >> 8 & 255) / 255, blue = (abgr >> 16 & 255) * (tint & 255) / 255;
                picture[y * SIZE + x] = 0xFF000000 | red << 16 | green << 8 | blue;
            }
        }
    }

    private ItemPictures() {}
}
