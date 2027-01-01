package com.trtr.storage;

import java.util.Optional;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * 周转箱上的标签。写着人名的是他的工具箱，里面的东西只归他领；没写人名的是封签：哪天在哪儿封的（就是批号），送到哪儿去。
 *
 * @param holder 归谁用；封签没有
 * @param name   人名，或者箱子自己的名字（送去哪儿写在这里）
 */
public record ToteLabel(Optional<UUID> holder, Component name, long day, BlockPos from) {
    public static final Codec<ToteLabel> CODEC = RecordCodecBuilder.create(fields -> fields.group(
            UUIDUtil.CODEC.optionalFieldOf("holder").forGetter(ToteLabel::holder),
            ComponentSerialization.CODEC.fieldOf("name").forGetter(ToteLabel::name),
            Codec.LONG.fieldOf("day").forGetter(ToteLabel::day),
            BlockPos.CODEC.fieldOf("from").forGetter(ToteLabel::from)).apply(fields, ToteLabel::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, ToteLabel> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), ToteLabel::holder,
            ComponentSerialization.STREAM_CODEC, ToteLabel::name,
            ByteBufCodecs.VAR_LONG, ToteLabel::day,
            BlockPos.STREAM_CODEC, ToteLabel::from, ToteLabel::new);

    public boolean sealed() {
        return holder.isEmpty();
    }

    public Component text() {
        return sealed() ? Component.translatable("tooltip.trtr.tote.sealed", name, day, from.getX(), from.getZ())
                : Component.translatable("tooltip.trtr.tote.holder", name);
    }
}
