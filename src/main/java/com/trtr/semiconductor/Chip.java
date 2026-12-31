package com.trtr.semiconductor;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTRComponents;
import com.trtr.circuit.Part;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 封好的集成电路：图纸，和这一片上晶体管实测的参数。电路模块读它，见 {@link ChipDesign}。 */
public record Chip(ChipDesign design, Part transistor) {
    public static final Codec<Chip> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ChipDesign.CODEC.fieldOf("design").forGetter(Chip::design),
            Part.CODEC.fieldOf("transistor").forGetter(Chip::transistor)).apply(instance, Chip::new));
    public static final StreamCodec<ByteBuf, Chip> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Chip>> CHIP = TRTRComponents.COMPONENTS
            .registerComponentType("chip", builder -> builder.persistent(CODEC).networkSynchronized(STREAM_CODEC));
}
