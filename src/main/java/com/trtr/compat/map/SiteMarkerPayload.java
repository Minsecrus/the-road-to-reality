package com.trtr.compat.map;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** 服务端 → 客户端：在地图上记一个地点。label 为空表示用种类名加坐标。 */
public record SiteMarkerPayload(BlockPos pos, String label, String kind) implements CustomPacketPayload {
    public static final Type<SiteMarkerPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("trtr", "site_marker"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SiteMarkerPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, SiteMarkerPayload::pos,
            ByteBufCodecs.stringUtf8(128), SiteMarkerPayload::label,
            ByteBufCodecs.stringUtf8(32), SiteMarkerPayload::kind,
            SiteMarkerPayload::new);

    @Override
    public Type<SiteMarkerPayload> type() {
        return TYPE;
    }
}
