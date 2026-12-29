package com.trtr.knowledge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.component.Composition;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** 化验单的内容：被化验物品的翻译键与它的成分。不可变。 */
public record AssayReport(String sample, Composition composition) {
    public static final Codec<AssayReport> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("sample").forGetter(AssayReport::sample),
            Composition.CODEC.fieldOf("composition").forGetter(AssayReport::composition))
            .apply(instance, AssayReport::new));
    public static final StreamCodec<ByteBuf, AssayReport> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, AssayReport::sample, Composition.STREAM_CODEC, AssayReport::composition,
            AssayReport::new);
}
