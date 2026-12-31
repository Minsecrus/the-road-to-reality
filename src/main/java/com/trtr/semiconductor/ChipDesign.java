package com.trtr.semiconductor;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.circuit.Part;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.ItemStack;

/**
 * 一张电路图缩到硅片上要的东西：有几个什么元件，以及原来那块板子的数据（原样带着，芯片插上去时还给电路模块求解）。
 *
 * <p>接法（给电路模块）：在自己的 init 里调
 * <pre>ChipDesign.registerSource(stack -> 这件东西是一块接好线的板子 ? new ChipDesign(名字, 各种元件的个数, 总电阻, 总电容, 板子的存档) : null);</pre>
 * 掩模台收下这块板子，按它刻一套掩模（板子还给玩家）；做出来的芯片带着组件 {@link Chip}，里面有这份 design，
 * 和这一片上晶体管的实测参数 {@code transistor}（{@link Part} 的写法）。求解时把 board 里的元件换成它就行。
 *
 * @param ohms   全部电阻加起来，Ω
 * @param farads 全部电容加起来，F
 */
public record ChipDesign(String name, Map<Part.Kind, Integer> parts, double ohms, double farads, CompoundTag board) {
    public static final Codec<ChipDesign> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("name").forGetter(ChipDesign::name),
            Codec.unboundedMap(StringRepresentable.fromEnum(Part.Kind::values), Codec.INT).fieldOf("parts").forGetter(ChipDesign::parts),
            Codec.DOUBLE.optionalFieldOf("ohms", 0.0).forGetter(ChipDesign::ohms),
            Codec.DOUBLE.optionalFieldOf("farads", 0.0).forGetter(ChipDesign::farads),
            CompoundTag.CODEC.optionalFieldOf("board", new CompoundTag()).forGetter(ChipDesign::board)).apply(instance, ChipDesign::new));

    /** 一个平面晶体管连同隔离占的面积，二极管同；扩散电阻每千欧、氧化层电容每皮法占的面积；四周的焊盘。mm²，1960 年代初的线宽（约 10 µm）。 */
    private static final double TRANSISTOR_MM2 = 0.06;
    private static final double RESISTOR_MM2_PER_KOHM = 0.01;
    private static final double CAPACITOR_MM2_PER_PF = 0.003;
    private static final double PADS_MM2 = 1.0;
    /** 芯片上做得出来的电阻、电容有多大（总数）：再大就占满整片了。 */
    public static final double MAX_OHMS = 200_000;
    public static final double MAX_FARADS = 500e-12;

    public ChipDesign {
        EnumMap<Part.Kind, Integer> kept = new EnumMap<>(Part.Kind.class);
        parts.forEach((kind, count) -> {
            if (count > 0) kept.put(kind, count);
        });
        parts = java.util.Collections.unmodifiableMap(kept);
        board = board.copy();
    }

    public int count(Part.Kind kind) {
        return parts.getOrDefault(kind, 0);
    }

    /** 管芯面积，cm²。 */
    public double area() {
        double mm2 = PADS_MM2 + TRANSISTOR_MM2 * (count(Part.Kind.TRANSISTOR) + count(Part.Kind.DIODE))
                + RESISTOR_MM2_PER_KOHM * ohms / 1000 + CAPACITOR_MM2_PER_PF * farads * 1e12;
        return mm2 / 100;
    }

    /** 为什么缩不进硅片（译文键的末段）；缩得进去返回 null。线圈绕不进平面，电子管更不用说。 */
    public String refusal() {
        if (count(Part.Kind.TRANSISTOR) == 0) return "no_transistor";
        for (Part.Kind kind : parts.keySet()) {
            if (kind == Part.Kind.INDUCTOR) return "inductor";
            if (kind != Part.Kind.RESISTOR && kind != Part.Kind.CAPACITOR && kind != Part.Kind.DIODE && kind != Part.Kind.TRANSISTOR) return "tube";
        }
        if (ohms > MAX_OHMS) return "resistance";
        return farads > MAX_FARADS ? "capacitance" : null;
    }

    private static final List<Function<ItemStack, ChipDesign>> SOURCES = new CopyOnWriteArrayList<>();

    /** 扩展点：认出一种"画好了的电路"。不认返回 null。 */
    public static void registerSource(Function<ItemStack, ChipDesign> source) {
        SOURCES.add(source);
    }

    public static ChipDesign read(ItemStack stack) {
        for (var source : SOURCES) {
            ChipDesign design = source.apply(stack);
            if (design != null) return design;
        }
        return null;
    }
}
