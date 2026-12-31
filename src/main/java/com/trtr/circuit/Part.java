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
 * RELAY           吸上的电流，A    线圈电阻，Ω        线圈电感，H
 * CHIP            集成电路：没有这三个数，里面的板子和晶体管在组件 semiconductor.Chip 里
 * </pre>
 *
 * 脚的次序和电流怎么算（电压都对阴极或发射极，见 {@code circuit.solve.Device}）：
 *
 * <pre>
 * DIODE           阳、阴           I = a (e^(V/b) - 1)
 * VACUUM_DIODE    屏、阴           I = a V^1.5
 * TRIODE          屏、栅、阴       Ia = a (Va + μ Vg)^1.5；栅压为零时就是一只 a 相同的真空二极管。
 *                                  例：1920 年代的收信管 UV-201A，a = 6.3e-6，μ = 8，灯丝 1.25 W：
 *                                  屏压 90 V、栅压 -4.5 V 时 2.5 mA
 * TRANSISTOR      集、基、发       Ebers–Moll，kT/e = 25.7 mV：Ic = b (e^(Vbe/kT) - 1)，Ib = Ic / β
 * RELAY           线圈、线圈、公共、常开、常闭；电流掉到 a 的一半以下才放开
 * CHIP            板子的八个端子：天线、入1、入2、入3、电源、出1、出2、地
 * </pre>
 */
public record Part(Kind kind, double a, double b, double c) {
    public enum Kind implements StringRepresentable {
        RESISTOR(2), CAPACITOR(2), INDUCTOR(2), DIODE(2), VACUUM_DIODE(2), TRIODE(3), TRANSISTOR(3), RELAY(5), CHIP(8);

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
