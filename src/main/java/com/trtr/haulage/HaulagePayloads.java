package com.trtr.haulage;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** 客户端 → 服务端：打开背着的背包。 */
public final class HaulagePayloads {
    public record OpenPack() implements CustomPacketPayload {
        public static final Type<OpenPack> TYPE = new Type<>(HaulageModule.id("back_basket_open"));
        public static final StreamCodec<ByteBuf, OpenPack> STREAM_CODEC = StreamCodec.unit(new OpenPack());

        @Override
        public Type<OpenPack> type() {
            return TYPE;
        }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(OpenPack.TYPE, OpenPack.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) PackMenu.openWorn(player);
        });
    }

    private HaulagePayloads() {}
}
