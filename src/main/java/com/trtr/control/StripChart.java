package com.trtr.control;

import java.util.Arrays;

import com.trtr.measure.Gauge;
import net.minecraft.nbt.CompoundTag;

/**
 * 仪表里那卷记录纸：两支笔，各画满刻度的百分数。纸按自己的快慢往前走，读不到、没电、没人在的那一截留白。
 * 撕下来就是一张 {@link Chart}，纸从头走起。
 */
final class StripChart {
    /** 纸上的空白：不是 0，是那时不知道。 */
    static final byte BLANK = -1;

    private final byte[] pen, second;
    private int wrote;
    /** 最后一笔落在哪一刻。 */
    private long wroteAt = -1;
    /** 一点是多少秒。 */
    private int pace = 1;
    /** 离上一点过了几秒。 */
    private int waited;

    StripChart(int length) {
        pen = new byte[length];
        second = new byte[length];
        clear();
    }

    private void clear() {
        Arrays.fill(pen, BLANK);
        Arrays.fill(second, BLANK);
        wrote = 0;
    }

    int length() {
        return pen.length;
    }

    int pace() {
        return pace;
    }

    /** 换一档走纸速度：旧的一段和新的一段刻度不一样，接不上，换一张白纸。 */
    void pace(int seconds) {
        pace = Math.max(1, seconds);
        clear();
        wroteAt = -1;
    }

    static byte percent(double reading, Gauge dial) {
        return Double.isNaN(reading) ? BLANK : (byte) Math.clamp(Math.round(100 * (reading - dial.low()) / dial.span()), 0, 100);
    }

    /** 又过了一秒。离开了一阵，纸就空走那么长一截，看得出断在哪里。 */
    void write(long now, byte first, byte other) {
        long step = 20L * pace;
        if (++waited < pace && now - wroteAt < 2 * step) return;
        waited = 0;
        for (long gap = wroteAt < 0 ? 0 : Math.min(pen.length, (now - wroteAt) / step - 1); gap > 0; gap--) mark(BLANK, BLANK);
        wroteAt = now;
        mark(first, other);
    }

    private void mark(byte first, byte other) {
        pen[wrote] = first;
        second[wrote] = other;
        wrote = (wrote + 1) % pen.length;
    }

    byte[] pen() {
        return ordered(pen);
    }

    byte[] second() {
        return ordered(second);
    }

    /** 从最早到最新。 */
    private byte[] ordered(byte[] ring) {
        byte[] out = new byte[ring.length];
        for (int k = 0; k < out.length; k++) out[k] = ring[(wrote + k) % ring.length];
        return out;
    }

    boolean blank() {
        for (byte each : pen) if (each != BLANK) return false;
        for (byte each : second) if (each != BLANK) return false;
        return true;
    }

    /** 撕下来。 */
    void tear() {
        clear();
    }

    void save(CompoundTag tag) {
        tag.putByteArray("trend", pen());
        tag.putByteArray("opening", second());
        tag.putLong("wrote_at", wroteAt);
        tag.putInt("pace", pace);
    }

    void load(CompoundTag tag) {
        byte[] first = tag.getByteArray("trend"), other = tag.getByteArray("opening");
        if (first.length != pen.length || other.length != second.length) return;
        System.arraycopy(first, 0, pen, 0, pen.length);
        System.arraycopy(other, 0, second, 0, second.length);
        wrote = 0;
        wroteAt = tag.getLong("wrote_at");
        pace = Math.max(1, tag.getInt("pace"));
    }
}
