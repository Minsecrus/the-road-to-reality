package com.trtr.scene;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.crafting.KnappingPattern;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** 打了一半的燧石上留下的：照着哪种形状打，还剩哪些格，那一次撤销用掉了没有。没动过的燧石不带它，照样叠得起来。 */
public record Knapped(String shape, int mask, boolean undone) {
    public static final Codec<Knapped> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("shape").forGetter(Knapped::shape),
            Codec.INT.fieldOf("mask").forGetter(Knapped::mask),
            Codec.BOOL.optionalFieldOf("undone", false).forGetter(Knapped::undone)).apply(instance, Knapped::new));
    public static final StreamCodec<FriendlyByteBuf, Knapped> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, Knapped::shape, ByteBufCodecs.VAR_INT, Knapped::mask, ByteBufCodecs.BOOL, Knapped::undone, Knapped::new);

    public Knapped {
        mask &= KnappingPattern.FULL;
    }
}
