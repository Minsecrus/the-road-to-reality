package com.trtr.integration;

import org.jetbrains.annotations.Nullable;

/**
 * 给设备步进和网络结算计时的挂钩（docs/053）。平时没有装探针，{@link #enter} 只读一个字段就返回 0，
 * 不取时刻、不分配对象；装上以后每一步的纳秒数交给探针。
 *
 * <p>探针本身在 {@code src/gameTest} 里（{@code com.trtr.check.LoadSampler}），不进发布的 jar：
 * 这里只留一个空挂钩，和 {@link ReactionWatch#setRecorder} 一样。
 */
public final class StepProbe {
    /** 收时间的一方。 */
    public interface Probe {
        /** 一台设备走完一步用了多少纳秒。 */
        void stepped(Object device, long nanos);

        /** 一个网络结算一秒用了多少纳秒；size 是这个连通分量里的节点数。 */
        void settled(String network, int size, long nanos);
    }

    private static volatile Probe probe;

    /** 装上探针；传 null 卸下。 */
    public static void set(@Nullable Probe value) {
        probe = value;
    }

    public static boolean on() {
        return probe != null;
    }

    /** 开始计时。没装探针时返回 0，调用方照常干活。 */
    public static long enter() {
        return probe == null ? 0L : System.nanoTime();
    }

    /** 结束计时；enter 返回 0 时什么也不做。 */
    public static void exit(Object device, long started) {
        if (started == 0L) {
            return;
        }
        Probe sink = probe;
        if (sink != null) {
            sink.stepped(device, System.nanoTime() - started);
        }
    }

    /** 结束一个网络的结算计时。 */
    public static void exit(String network, int size, long started) {
        if (started == 0L) {
            return;
        }
        Probe sink = probe;
        if (sink != null) {
            sink.settled(network, size, System.nanoTime() - started);
        }
    }

    private StepProbe() {}
}
