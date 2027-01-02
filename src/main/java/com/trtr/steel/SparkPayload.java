package com.trtr.steel;

import com.trtr.TRTR;
import com.trtr.process.Residuals.Sign;
import com.trtr.process.Residuals.Stream;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** 服务端 → 客户端：有人在砂轮上蹭了一下。从 from 往 yaw 那边飞，是什么火花；怎么画由客户端按 {@link SparkPicture} 来。 */
public record SparkPayload(float x, float y, float z, float yaw, int stream, int signs) implements CustomPacketPayload {
    public static final Type<SparkPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "sparks"));
    private static final StreamCodec<FriendlyByteBuf, SparkPayload> STREAM_CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, SparkPayload::x, ByteBufCodecs.FLOAT, SparkPayload::y,
            ByteBufCodecs.FLOAT, SparkPayload::z, ByteBufCodecs.FLOAT, SparkPayload::yaw, ByteBufCodecs.VAR_INT, SparkPayload::stream, ByteBufCodecs.VAR_INT, SparkPayload::signs, SparkPayload::new);

    static SparkPayload of(Vec3 from, double yaw, Stream stream, java.util.Set<Sign> signs) {
        int mask = 0;
        for (Sign sign : signs) mask |= 1 << sign.ordinal();
        return new SparkPayload((float) from.x, (float) from.y, (float) from.z, (float) yaw, stream.ordinal(), mask);
    }

    public java.util.Set<Sign> shown() {
        java.util.Set<Sign> shown = java.util.EnumSet.noneOf(Sign.class);
        for (Sign sign : Sign.values()) if ((signs & 1 << sign.ordinal()) != 0) shown.add(sign);
        return shown;
    }

    @Override
    public Type<SparkPayload> type() {
        return TYPE;
    }

    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, STREAM_CODEC, (payload, context) -> SparkClient.begin(payload));
    }
}
