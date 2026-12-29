package com.trtr.fluid;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.chem.Heat;
import com.trtr.chem.Solution;
import com.trtr.component.Composition;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * 数据组件 {@code trtr:fluid}（docs/023）：物品容器里的溶液。水 mB、溶质表、悬浮物表、温度。
 * 不可变；水量取整到 0.01 mB、温度到 0.1 K、物质的量到 0.001 mol，内容相同的容器可以堆叠。
 */
public record FluidContent(double waterMb, Composition solutes, Composition suspended, double temperatureK) {
    public static final Codec<FluidContent> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("water").forGetter(FluidContent::waterMb),
            Composition.CODEC.optionalFieldOf("solutes", Composition.EMPTY).forGetter(FluidContent::solutes),
            Composition.CODEC.optionalFieldOf("suspended", Composition.EMPTY).forGetter(FluidContent::suspended),
            Codec.DOUBLE.optionalFieldOf("temperature", Heat.AMBIENT_K).forGetter(FluidContent::temperatureK)
    ).apply(instance, FluidContent::new));
    public static final StreamCodec<ByteBuf, FluidContent> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE, FluidContent::waterMb,
            Composition.STREAM_CODEC, FluidContent::solutes,
            Composition.STREAM_CODEC, FluidContent::suspended,
            ByteBufCodecs.DOUBLE, FluidContent::temperatureK,
            FluidContent::new);

    public FluidContent {
        waterMb = Math.max(0, Math.round(waterMb * 100.0) / 100.0);
        temperatureK = Math.round(temperatureK * 10.0) / 10.0;
    }

    public static FluidContent of(Solution solution) {
        // Rounded so that the item never holds more volume than was scooped (process.ContainerRounding).
        solution = com.trtr.process.ContainerRounding.stored(solution);
        return new FluidContent(solution.waterMb(), Composition.of(solution.solutes()),
                Composition.of(solution.suspended()), solution.temperatureK());
    }

    public Solution toSolution() {
        return Solution.of(waterMb, solutes.toMixture(), suspended.toMixture(), temperatureK);
    }
}
