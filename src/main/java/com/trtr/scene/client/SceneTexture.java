package com.trtr.scene.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.trtr.TRTR;
import com.trtr.scene.SceneCanvas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/** 把画布送上显卡。界面关掉时要 close。 */
final class SceneTexture implements AutoCloseable {
    private static int made;
    private final SceneCanvas canvas;
    private final DynamicTexture texture;
    private final ResourceLocation id;

    SceneTexture(SceneCanvas canvas) {
        this.canvas = canvas;
        texture = new DynamicTexture(new NativeImage(canvas.width, canvas.height, false));
        id = ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "scene/" + made++);
        Minecraft.getInstance().getTextureManager().register(id, texture);
    }

    void upload() {
        NativeImage image = texture.getPixels();
        if (image == null) return;
        for (int y = 0, at = 0; y < canvas.height; y++) {
            for (int x = 0; x < canvas.width; x++, at++) {
                int argb = canvas.pixels[at];
                image.setPixelRGBA(x, y, argb & 0xFF00FF00 | argb >> 16 & 255 | (argb & 255) << 16); // the image keeps ABGR
            }
        }
        texture.upload();
    }

    void draw(GuiGraphics graphics, int x, int y) {
        graphics.blit(id, x, y, 0, 0, canvas.width, canvas.height, canvas.width, canvas.height);
    }

    @Override
    public void close() {
        Minecraft.getInstance().getTextureManager().release(id);
    }
}
