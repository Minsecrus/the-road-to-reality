package com.trtr.engine;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** 客户端 → 服务端：放下或提起拖拉机的农具。 */
public final class EnginePayloads {
    public record Implement() implements CustomPacketPayload {
        public static final Type<Implement> TYPE = new Type<>(EngineModule.id("tractor_implement"));
        public static final StreamCodec<ByteBuf, Implement> STREAM_CODEC = StreamCodec.unit(new Implement());

        @Override
        public Type<Implement> type() {
            return TYPE;
        }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(Implement.TYPE, Implement.STREAM_CODEC, (payload, context) -> {
            if (context.player().getVehicle() instanceof Tractor tractor && tractor.getFirstPassenger() == context.player()) tractor.lower(!tractor.lowered());
        });
    }

    private EnginePayloads() {}
}
