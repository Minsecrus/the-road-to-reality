package com.trtr.knowledge;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.component.Composition;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * 化验单的内容：被化验物品的翻译键、它的成分、样品上系着的料签、在哪里什么时候化验的。不可变。
 * 样品系着签，单子上抄着同一张签，指得回那一批；没系的只知道化验的时间和地点。从前的单子没有后两项。
 */
public record AssayReport(String sample, Composition composition, Optional<Label> batch, Optional<Label> assayed) {
    public static final Codec<AssayReport> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("sample").forGetter(AssayReport::sample),
            Composition.CODEC.fieldOf("composition").forGetter(AssayReport::composition),
            Label.CODEC.optionalFieldOf("batch").forGetter(AssayReport::batch),
            Label.CODEC.optionalFieldOf("assayed").forGetter(AssayReport::assayed))
            .apply(instance, AssayReport::new));
    public static final StreamCodec<ByteBuf, AssayReport> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, AssayReport::sample, Composition.STREAM_CODEC, AssayReport::composition,
            ByteBufCodecs.optional(Label.STREAM_CODEC), AssayReport::batch, ByteBufCodecs.optional(Label.STREAM_CODEC), AssayReport::assayed,
            AssayReport::new);

    /** 在 bench 这张化验台上给 sample 出的单子。 */
    public static AssayReport of(net.minecraft.world.item.ItemStack sample, Composition composition, net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos bench) {
        return new AssayReport(sample.getDescriptionId(), composition, Optional.ofNullable(sample.get(KnowledgeModule.LABEL.get())),
                Optional.of(Label.write(level, bench, bench)));
    }
}
