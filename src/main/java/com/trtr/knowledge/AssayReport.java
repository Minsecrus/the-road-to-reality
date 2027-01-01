package com.trtr.knowledge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.component.Composition;
import com.trtr.measure.Stamps;
import com.trtr.process.NotebookData.Stamp;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** 化验单的内容：被化验物品的翻译键、它的成分、试样从哪里什么时候取的（没标的写化验台和化验的时间）。不可变。 */
public record AssayReport(String sample, Composition composition, Stamp stamp) {
    public static final Codec<AssayReport> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("sample").forGetter(AssayReport::sample),
            Composition.CODEC.fieldOf("composition").forGetter(AssayReport::composition),
            Stamps.CODEC.optionalFieldOf("stamp", Stamp.NONE).forGetter(AssayReport::stamp))
            .apply(instance, AssayReport::new));
    public static final StreamCodec<ByteBuf, AssayReport> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8, AssayReport::sample, Composition.STREAM_CODEC, AssayReport::composition, Stamps.STREAM_CODEC, AssayReport::stamp,
            AssayReport::new);

    /** 在 at 化验 sample 开出来的单子。 */
    public static AssayReport of(ItemStack sample, Composition composition, Level level, BlockPos at) {
        return new AssayReport(sample.getDescriptionId(), composition, stamp(sample, level, at));
    }

    /** 标过来历的试样写它的来历；没标的只能写化验的时候和地方。 */
    static Stamp stamp(ItemStack sample, Level level, BlockPos at) {
        return sample.getOrDefault(KnowledgeModule.SAMPLED.get(), Stamps.here(level, at, ""));
    }
}
