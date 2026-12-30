package com.trtr.haulage.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.trtr.TRTR;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.model.data.ModelData;

/** 用方块模型画实体的零件（模型由 scripts/generate_x_haulage_data.py 生成）。 */
final class BlockModels {
    static final ModelResourceLocation OX_CART = part("haulage_ox_cart");
    static final ModelResourceLocation CART_WHEEL = part("haulage_cart_wheel");
    static final ModelResourceLocation STEAM_LOCOMOTIVE = part("haulage_steam_locomotive");

    static final ModelResourceLocation[] ALL = {OX_CART, CART_WHEEL, STEAM_LOCOMOTIVE};

    private static ModelResourceLocation part(String name) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "block/" + name));
    }

    /** 画一个模型；姿态的原点是模型方格的西北下角，一格一单位。 */
    static void draw(ModelResourceLocation part, PoseStack pose, MultiBufferSource buffers, int light) {
        Minecraft minecraft = Minecraft.getInstance();
        minecraft.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(Sheets.cutoutBlockSheet()), null,
                minecraft.getModelManager().getModel(part), 1, 1, 1, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
    }

    private BlockModels() {}
}
