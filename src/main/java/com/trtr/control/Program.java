package com.trtr.control;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTRComponents;
import com.trtr.process.ControlRules;
import com.trtr.process.Registers;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 程序卡上记的一张步序表：每一步按住哪几路输出，什么条件走完，走完去第几步。整张表跟着卡走，拔下来带到别处照样是这张表。
 *
 * <p>能写的只有这些：按住输出、比大小、等秒数、跳到某一步。没有嵌套，至多
 * {@value #MAX_STEPS} 步。这是 1969 年 Modicon 084 那一类机器干的活——它接替的是凸轮鼓式程序器，
 * 也就是一圈凸轮按顺序合上几路触点。柜子里插了存储板，一步走完时还能数一个数、记一个读数，够数了跳到别处
 * （{@link com.trtr.process.Registers}，七十年代中期的机器）；数在板上，不在卡上，卡拔走不带走它。
 */
public record Program(List<Step> steps) {
    /** 至多这么多步。十二步够走完"进料、升温、保温、出料"再带两步联锁。 */
    public static final int MAX_STEPS = 12;
    /** 三路输出、一路输入。 */
    public static final int OUTPUTS = 3, INPUTS = 1;

    /**
     * 一步。
     *
     * @param outputs 按住哪几路输出，每一位一路
     * @param test    什么条件算走完
     * @param value   条件里的那个数
     * @param next     走完去第几步，从 0 数
     * @param op       走完时对寄存器做什么
     * @param register 哪一个寄存器，从 0 数；条件 REACHED 看的也是它
     */
    public record Step(int outputs, ControlRules.Test test, double value, int next, Registers.Op op, int register) {
        public Step(int outputs, ControlRules.Test test, double value, int next) {
            this(outputs, test, value, next, Registers.Op.NONE, 0);
        }

        private static final Codec<Registers.Op> OP = Codec.STRING.xmap(key -> java.util.Arrays.stream(Registers.Op.values())
                .filter(op -> op.key().equals(key)).findFirst().orElse(Registers.Op.NONE), Registers.Op::key);

        /** 条件按名字存，加一种条件不会把旧卡读错。 */
        private static final Codec<ControlRules.Test> TEST = Codec.STRING.xmap(Step::test, ControlRules.Test::key);

        public static final Codec<Step> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.optionalFieldOf("outputs", 0).forGetter(Step::outputs),
                TEST.optionalFieldOf("test", ControlRules.Test.WAIT).forGetter(Step::test),
                Codec.DOUBLE.optionalFieldOf("value", 0.0).forGetter(Step::value),
                Codec.INT.optionalFieldOf("next", 0).forGetter(Step::next),
                OP.optionalFieldOf("op", Registers.Op.NONE).forGetter(Step::op),
                Codec.INT.optionalFieldOf("register", 0).forGetter(Step::register)).apply(instance, Step::new));

        private static ControlRules.Test test(String key) {
            for (ControlRules.Test test : ControlRules.Test.values()) {
                if (test.key().equals(key)) return test;
            }
            return ControlRules.Test.WAIT;
        }

        public boolean holds(int output) {
            return (outputs & 1 << output) != 0;
        }

        public Step toggle(int output) {
            return new Step(outputs ^ 1 << output, test, value, next, op, register);
        }

        public Step with(ControlRules.Test test) {
            return new Step(outputs, test, value, next, op, register);
        }

        public Step with(double value) {
            return new Step(outputs, test, value, next, op, register);
        }

        public Step to(int next) {
            return new Step(outputs, test, value, next, op, register);
        }

        public Step doing(Registers.Op op, int register) {
            return new Step(outputs, test, value, next, op, register);
        }

        /** 用得着寄存器：没有存储板的柜子走不了这一步。 */
        public boolean remembers() {
            return op != Registers.Op.NONE || test == ControlRules.Test.REACHED;
        }
    }

    public static final Program EMPTY = new Program(List.of());

    public static final Codec<Program> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Step.CODEC.listOf().fieldOf("steps").forGetter(Program::steps)).apply(instance, Program::new));
    public static final StreamCodec<ByteBuf, Program> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Program>> PROGRAM = TRTRComponents.COMPONENTS
            .registerComponentType("program", builder -> builder.persistent(CODEC).networkSynchronized(STREAM_CODEC));

    public Program {
        steps = List.copyOf(steps.size() > MAX_STEPS ? steps.subList(0, MAX_STEPS) : steps);
    }

    public static Program of(ItemStack stack) {
        Program program = stack.get(PROGRAM.get());
        return program == null ? EMPTY : program;
    }

    public ItemStack on(ItemStack stack) {
        stack.set(PROGRAM.get(), this);
        return stack;
    }

    public boolean isEmpty() {
        return steps.isEmpty();
    }

    /** 第 index 步；没有这一步返回 null。 */
    public Step step(int index) {
        return index < 0 || index >= steps.size() ? null : steps.get(index);
    }

    /** 末尾添一步：条件是等一秒，走完去下一步（最后一步回到第一步）。 */
    public Program added() {
        if (steps.size() >= MAX_STEPS) return this;
        List<Step> next = new ArrayList<>(steps);
        next.add(new Step(0, ControlRules.Test.WAIT, 1, 0));
        // 原来的最后一步本来跳回开头，现在接上新的这一步。
        if (next.size() > 1 && next.get(next.size() - 2).next() == 0) {
            Step last = next.get(next.size() - 2);
            next.set(next.size() - 2, last.to(next.size() - 1));
        }
        return new Program(next);
    }

    public Program removed(int index) {
        if (step(index) == null) return this;
        List<Step> next = new ArrayList<>(steps);
        next.remove(index);
        for (int k = 0; k < next.size(); k++) {
            Step step = next.get(k);
            int to = step.next() > index ? step.next() - 1 : step.next();
            if (to >= next.size()) to = 0;
            next.set(k, step.to(to));
        }
        return new Program(next);
    }

    public Program with(int index, Step step) {
        if (step(index) == null) return this;
        List<Step> next = new ArrayList<>(steps);
        next.set(index, step);
        return new Program(next);
    }
}
