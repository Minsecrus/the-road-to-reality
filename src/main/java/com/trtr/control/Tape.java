package com.trtr.control;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTRComponents;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;

/** 一条加工纸带：一段一段写着做什么零件、做几件。纸带每读一遍磨一点，passes 是读过多少遍；抄一条新的从头算。 */
public record Tape(List<Line> lines, int passes) {
    /** 一段：做哪一样，做几件。 */
    public record Line(Item part, int count) {
        public static final Codec<Line> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("part").forGetter(Line::part),
                Codec.INT.optionalFieldOf("count", 1).forGetter(Line::count)).apply(instance, Line::new));
    }

    public static final Tape BLANK = new Tape(List.of(), 0);

    public static final Codec<Tape> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Line.CODEC.listOf().fieldOf("lines").forGetter(Tape::lines),
            Codec.INT.optionalFieldOf("passes", 0).forGetter(Tape::passes)).apply(instance, Tape::new));
    public static final StreamCodec<ByteBuf, Tape> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Tape>> TAPE = TRTRComponents.COMPONENTS
            .registerComponentType("machining_tape", builder -> builder.persistent(CODEC).networkSynchronized(STREAM_CODEC));

    public Tape {
        lines = List.copyOf(lines);
    }

    public static Tape of(ItemStack stack) {
        Tape tape = stack.get(TAPE.get());
        return tape == null ? BLANK : tape;
    }

    public ItemStack on(ItemStack stack) {
        stack.set(TAPE.get(), this);
        return stack;
    }

    public boolean isEmpty() {
        return lines.isEmpty();
    }

    public Line line(int index) {
        return index < 0 || index >= lines.size() ? null : lines.get(index);
    }

    public Tape read() {
        return new Tape(lines, passes + 1);
    }

    /** 新打的一条：内容一样，没磨过。 */
    public Tape fresh() {
        return new Tape(lines, 0);
    }

    public Tape added(Item part) {
        List<Line> next = new ArrayList<>(lines);
        next.add(new Line(part, 1));
        return new Tape(next, passes);
    }

    public Tape removed(int index) {
        if (line(index) == null) return this;
        List<Line> next = new ArrayList<>(lines);
        next.remove(index);
        return new Tape(next, passes);
    }

    public Tape with(int index, Line line) {
        if (line(index) == null) return this;
        List<Line> next = new ArrayList<>(lines);
        next.set(index, line);
        return new Tape(next, passes);
    }
}
