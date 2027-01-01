package com.trtr.control;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTRComponents;
import com.trtr.measure.Quantity;
import com.trtr.measure.Stamps;
import com.trtr.process.NotebookData.Stamp;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 撕下来的一张记录纸（组件 {@code trtr:chart}）：量的什么、刻度从多少到多少、一点几秒、在哪里、撕下来是什么时候。
 * 两支笔的点子写成字符串，空格是留白。
 *
 * @param setpoint 设定值那条线；没有是 NaN
 * @param stamp    撕下来的时间和被量的那台设备
 */
public record Chart(Quantity quantity, double low, double high, double setpoint, int pace, String pen, String second, Stamp stamp) {
    private static final Codec<Quantity> QUANTITY = Codec.STRING.xmap(name -> Quantity.valueOf(name.toUpperCase(java.util.Locale.ROOT)),
            quantity -> quantity.name().toLowerCase(java.util.Locale.ROOT));
    public static final Codec<Chart> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            QUANTITY.fieldOf("quantity").forGetter(Chart::quantity),
            Codec.DOUBLE.fieldOf("low").forGetter(Chart::low),
            Codec.DOUBLE.fieldOf("high").forGetter(Chart::high),
            Codec.DOUBLE.optionalFieldOf("setpoint", Double.NaN).forGetter(Chart::setpoint),
            Codec.INT.optionalFieldOf("pace", 1).forGetter(Chart::pace),
            Codec.STRING.fieldOf("pen").forGetter(Chart::pen),
            Codec.STRING.optionalFieldOf("second", "").forGetter(Chart::second),
            Stamps.CODEC.optionalFieldOf("stamp", Stamp.NONE).forGetter(Chart::stamp)).apply(instance, Chart::new));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Chart>> CHART = TRTRComponents.COMPONENTS.registerComponentType(
            "chart", builder -> builder.persistent(CODEC).networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(CODEC)).cacheEncoding());

    private static final int SHIFT = '!';

    static String ink(byte[] points) {
        StringBuilder text = new StringBuilder(points.length);
        for (byte point : points) text.append(point < 0 ? ' ' : (char) (SHIFT + point));
        return text.toString();
    }

    /** 点子，满刻度的百分数，留白是 -1。 */
    public static byte[] points(String ink) {
        byte[] points = new byte[ink.length()];
        for (int k = 0; k < points.length; k++) points[k] = ink.charAt(k) == ' ' ? StripChart.BLANK : (byte) Math.clamp(ink.charAt(k) - SHIFT, 0, 100);
        return points;
    }

    /** 这张纸上画到过的最低和最高，按刻度折回原来的量；一点也没画是 null。 */
    public double[] extremes() {
        int least = 101, most = -1;
        for (byte point : points(pen)) {
            if (point < 0) continue;
            least = Math.min(least, point);
            most = Math.max(most, point);
        }
        return most < 0 ? null : new double[] {low + (high - low) * least / 100, low + (high - low) * most / 100};
    }

    /** 整张纸有多少秒。 */
    public int seconds() {
        return pen.length() * pace;
    }
}
