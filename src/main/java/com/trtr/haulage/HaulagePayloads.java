package com.trtr.haulage;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** 客户端 → 服务端：打开背上的背篓。 */
public final class HaulagePayloads {
    public record OpenBasket() implements CustomPacketPayload {
        public static final Type<OpenBasket> TYPE = new Type<>(HaulageModule.id("back_basket_open"));
        public static final StreamCodec<ByteBuf, OpenBasket> STREAM_CODEC = StreamCodec.unit(new OpenBasket());

        @Override
        public Type<OpenBasket> type() {
            return TYPE;
        }
    }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(OpenBasket.TYPE, OpenBasket.STREAM_CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                ItemStack basket = BackBasketItem.worn(player);
                if (!basket.isEmpty() && !player.isSpectator()) BackBasketItem.open(player, basket);
            }
        });
    }

    private HaulagePayloads() {}
}
