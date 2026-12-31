package com.trtr.circuit;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTRComponents;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 能装上电路板的元件：一件物品带着这个组件，电工台就认它，求解电路时按这里的数算。
 * 元件是谁做的无所谓：电阻、线圈、电容由电路模块做，电子管由真空模块做，晶体管由半导体模块做，
 * 数值都由造它的人从尺寸和材料算出来，不查表。
 *
 * <pre>
 * 种类            a                b                  c
 * RESISTOR        电阻，Ω
 * CAPACITOR       电容，F
 * INDUCTOR        电感，H          绕组电阻，Ω
 * DIODE           饱和电流，A      每 e 倍的电压，V   串联电阻，Ω     （矿石检波器、半导体二极管）
 * VACUUM_DIODE    导流系数，A/V^1.5                    灯丝功率，W
 * TRIODE          导流系数，A/V^1.5 放大系数 μ         灯丝功率，W
 * TRANSISTOR      电流放大系数 β   饱和电流，A        最大耗散，W      （NPN；PNP 的 a 取负）
 * </pre>
 */
public record Part(Kind kind, double a, double b, double c) {
    public enum Kind implements StringRepresentable {
        RESISTOR(2), CAPACITOR(2), INDUCTOR(2), DIODE(2), VACUUM_DIODE(2), TRIODE(3), TRANSISTOR(3);

        /** 要接线的脚数；灯丝不算，由机器供电。 */
        public final int pins;

        Kind(int pins) {
            this.pins = pins;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final Codec<Part> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            StringRepresentable.fromEnum(Kind::values).fieldOf("kind").forGetter(Part::kind),
            Codec.DOUBLE.optionalFieldOf("a", 0.0).forGetter(Part::a),
            Codec.DOUBLE.optionalFieldOf("b", 0.0).forGetter(Part::b),
            Codec.DOUBLE.optionalFieldOf("c", 0.0).forGetter(Part::c)).apply(instance, Part::new));
    public static final StreamCodec<ByteBuf, Part> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Part>> PART =
            TRTRComponents.COMPONENTS.registerComponentType("part", builder -> builder.persistent(CODEC).networkSynchronized(STREAM_CODEC));

    public static Part of(ItemStack stack) {
        return stack.get(PART.get());
    }

    public ItemStack on(ItemStack stack) {
        stack.set(PART.get(), this);
        return stack;
    }
}
