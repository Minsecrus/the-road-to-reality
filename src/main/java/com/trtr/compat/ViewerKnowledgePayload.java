package com.trtr.compat;

import java.util.HashMap;
import java.util.Map;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** 服务端 → 客户端：这位玩家笔记本里记着的反应（id → 方程式能否显示）。只在内容变了的时候发。 */
public record ViewerKnowledgePayload(Map<String, Boolean> reactions) implements CustomPacketPayload {
    public static final Type<ViewerKnowledgePayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("trtr", "viewer_knowledge"));

    public static final StreamCodec<ByteBuf, ViewerKnowledgePayload> STREAM_CODEC =
            ByteBufCodecs.<ByteBuf, String, Boolean, Map<String, Boolean>>map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.BOOL)
                    .map(ViewerKnowledgePayload::new, ViewerKnowledgePayload::reactions);

    @Override
    public Type<ViewerKnowledgePayload> type() {
        return TYPE;
    }
}
