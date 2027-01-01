package com.trtr.electric;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.fluid.FluidContent;
import com.trtr.chem.Solution;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * 数据组件 {@code trtr:cell_contents}：拆下来的电池里还有什么。铅酸电池存着的电和灌过的酸，丹尼尔电池隔筒里的溶液。
 * 电量取整到 0.1 kJ，搬来搬去的几块还叠得起来。
 */
public record CellContents(double joules, boolean filled, FluidContent liquid) {
    public static final Codec<CellContents> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.optionalFieldOf("joules", 0.0).forGetter(CellContents::joules),
            Codec.BOOL.optionalFieldOf("filled", false).forGetter(CellContents::filled),
            FluidContent.CODEC.optionalFieldOf("liquid", FluidContent.of(Solution.EMPTY)).forGetter(CellContents::liquid))
            .apply(instance, CellContents::new));
    public static final StreamCodec<ByteBuf, CellContents> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, CellContents::joules, ByteBufCodecs.BOOL, CellContents::filled,
            FluidContent.STREAM_CODEC, CellContents::liquid, CellContents::new);

    public CellContents {
        joules = Math.floor(joules / 100) * 100;
    }
}
