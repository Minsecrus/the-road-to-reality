package com.trtr.knowledge;

import com.trtr.TRTR;
import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** 笔记本的两个包：客户端按快捷键请求打开；服务端把内容发回去。内容只在打开时发送，平时不同步。 */
public final class NotebookPayloads {
    /** 客户端 → 服务端：请打开我的笔记本。 */
    public record OpenRequest() implements CustomPacketPayload {
        public static final Type<OpenRequest> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "notebook_open"));
        public static final StreamCodec<ByteBuf, OpenRequest> STREAM_CODEC = StreamCodec.unit(new OpenRequest());

        @Override
        public Type<OpenRequest> type() {
            return TYPE;
        }
    }

    /** 服务端 → 客户端：笔记本内容，收到即打开界面。 */
    public record Contents(CompoundTag data) implements CustomPacketPayload {
        public static final Type<Contents> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "notebook_contents"));
        public static final StreamCodec<ByteBuf, Contents> STREAM_CODEC =
                ByteBufCodecs.COMPOUND_TAG.map(Contents::new, Contents::data);

        @Override
        public Type<Contents> type() {
            return TYPE;
        }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(OpenRequest.TYPE, OpenRequest.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                Notebook.open(player);
            }
        });
        // The handler only ever runs on a client; the client class is not touched on a dedicated server.
        registrar.playToClient(Contents.TYPE, Contents.STREAM_CODEC,
                (payload, context) -> com.trtr.knowledge.client.KnowledgeClient.openNotebook(payload.data()));
    }

    private NotebookPayloads() {}
}
