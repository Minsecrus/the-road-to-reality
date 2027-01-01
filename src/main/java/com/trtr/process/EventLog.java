package com.trtr.process;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 事件记录仪的那卷记录：屏上每件仪表一道，一秒一点，越限、动作落在哪一刻另外记着。平时一直往前走；
 * 安安静静的时候忽然有一件报了警，那就是首发，从这里起再记 {@link #AFTER} 秒就停住，把出事前后这一段留着，等人来看过、按了复归再接着走。
 *
 * <p>真的故障录波器也是这样：触发前存着一截，触发后再录一截。几十盏灯一起亮，先亮的那一盏才说得出原因。
 */
public final class EventLog<K> {
    /** 留多长，秒；出事以后再录多长。前三分钟，后两分钟。 */
    public static final int LENGTH = 300, AFTER = 120;
    public static final byte BLANK = -1;

    /** 哪一刻动作（on）、哪一刻复原。 */
    public record Mark(long tick, boolean on) {}

    /** 一道。order 是出事以来它第几个动作，0 是没动过；同一刻动的算同一个名次。 */
    public static final class Lane {
        private final byte[] ring = new byte[LENGTH];
        private final List<Mark> marks = new ArrayList<>();
        private int order;
        private long since;

        private Lane() {
            Arrays.fill(ring, BLANK);
        }

        public int order() {
            return order;
        }

        /** 第一回动作是哪一刻。 */
        public long since() {
            return since;
        }

        public List<Mark> marks() {
            return List.copyOf(marks);
        }
    }

    private final Map<K, Lane> lanes = new LinkedHashMap<>();
    private int head;
    private long wroteAt = -1;
    /** 出事以后还要录几秒；没出事是 −1。 */
    private int left = -1;
    private int actedLast;
    private long lastOrderAt;

    /** 一秒一次：各道此刻在刻度的百分之几。不在 now 里的那道已经拆掉了。 */
    public void second(long tick, Map<K, Byte> now) {
        if (held()) return;
        if (left < 0) lanes.keySet().retainAll(now.keySet());
        for (long gap = wroteAt < 0 ? 0 : Math.min(LENGTH, (tick - wroteAt) / 20 - 1); gap > 0 && !held(); gap--) write(Map.of());
        wroteAt = tick;
        if (!held()) write(now);
        long oldest = tick - 20L * LENGTH;
        for (Lane lane : lanes.values()) {
            // the last one before the window still says how it stood when the window opens
            while (lane.marks.size() > 1 && lane.marks.get(1).tick < oldest) lane.marks.removeFirst();
        }
    }

    private void write(Map<K, Byte> now) {
        now.keySet().forEach(key -> lanes.computeIfAbsent(key, any -> new Lane()));
        lanes.forEach((key, lane) -> lane.ring[head] = now.getOrDefault(key, BLANK));
        head = (head + 1) % LENGTH;
        if (left > 0) left--;
    }

    /** 有一件报了警（on），或者复原了。返回事情是不是从它开始的；同一刻动的几件名次一样，只有先报来的那件算。 */
    public boolean alarm(K who, long tick, boolean on) {
        if (held()) return false;
        Lane lane = lanes.computeIfAbsent(who, any -> new Lane());
        lane.marks.add(new Mark(tick, on));
        if (!on || lane.order > 0) return false;
        boolean first = left < 0;
        if (first) left = AFTER;
        if (actedLast == 0 || tick != lastOrderAt) actedLast++;
        lastOrderAt = tick;
        lane.order = actedLast;
        lane.since = tick;
        return first;
    }

    /** 录满了，停在这里等人。 */
    public boolean held() {
        return left == 0;
    }

    /** 出过事，还没复归。 */
    public boolean triggered() {
        return left >= 0;
    }

    /** 人看过了：名次清掉，接着往下记。 */
    public void acknowledge() {
        left = -1;
        actedLast = 0;
        lanes.values().forEach(lane -> lane.order = 0);
    }

    /** 首发是谁；没有是 null。 */
    public K first() {
        for (Map.Entry<K, Lane> lane : lanes.entrySet()) if (lane.getValue().order == 1) return lane.getKey();
        return null;
    }

    public long firstAt() {
        K first = first();
        return first == null ? -1 : lanes.get(first).since;
    }

    /** 最右边那一点是哪一刻。 */
    public long wroteAt() {
        return wroteAt;
    }

    /** 各道，动作过的按先后在前，别的照屏上的次序在后。 */
    public List<Map.Entry<K, Lane>> lanes() {
        List<Map.Entry<K, Lane>> sorted = new ArrayList<>(lanes.entrySet());
        sorted.sort(Comparator.comparingInt(each -> each.getValue().order == 0 ? Integer.MAX_VALUE : each.getValue().order));
        return sorted;
    }

    /** 从最早到最新。 */
    public byte[] curve(Lane lane) {
        byte[] out = new byte[LENGTH];
        for (int k = 0; k < LENGTH; k++) out[k] = lane.ring[(head + k) % LENGTH];
        return out;
    }

    // ---- 存

    public int left() {
        return left;
    }

    public void restore(long wroteAt, int left) {
        this.wroteAt = wroteAt;
        this.left = left;
        head = 0;
    }

    public void restore(K who, byte[] curve, List<Mark> marks, int order, long since) {
        Lane lane = new Lane();
        if (curve.length == LENGTH) System.arraycopy(curve, 0, lane.ring, 0, LENGTH);
        lane.marks.addAll(marks);
        lane.order = order;
        lane.since = since;
        lanes.put(who, lane);
        if (order > actedLast) {
            actedLast = order;
            lastOrderAt = since;
        }
    }

    public void clear() {
        lanes.clear();
        actedLast = 0;
    }
}
