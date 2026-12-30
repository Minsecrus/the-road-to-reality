package com.trtr.component;

import com.trtr.TRTR;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;

/** 方程式的文字组件：用字体 trtr:chem，里面有带条件的反应箭头，其余字符沿用默认字体。 */
public final class ChemText {
    private static final ResourceLocation FONT = ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "chem");

    public static MutableComponent equation(String text) {
        return Component.literal(text).withStyle(style -> style.withFont(FONT));
    }

    private ChemText() {}
}
