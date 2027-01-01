package com.trtr.check;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.trtr.integration.StepProbe;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 服务器负载的采样器。只在 {@code -Dtrtr.sampler=true} 时装上，装上以后记三样：
 * 每刻的纳秒数、每台设备每一步的纳秒数（按类汇总）、每个网络每次结算的纳秒数（按网络和分量大小汇总）。
 * 设备和网络两张表的时间有重叠，不能相加：电解槽的化学就是在电网结算里跑的。
 * 不在发布的 jar 里（{@code src/gameTest}）；主代码那边只有 {@link StepProbe} 一个空挂钩。
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = com.trtr.TRTR.MODID)
public final class LoadSampler implements StepProbe.Probe {
    public static final boolean ON = Boolean.getBoolean("trtr.sampler");
    /** 最多攒这么多刻的样本（20 分钟），再多就只记统计量。 */
    private static final int MAX_SAMPLES = 24_000;

    private static LoadSampler current;

    private final String scenario;
    private final List<Phase> phases = new ArrayList<>();
    private Phase phase;
    private String base = "";
    private int minute;
    private long tickStarted;
    private final Map<Class<?>, long[]> steps = new HashMap<>();
    private final Map<String, long[]> nets = new HashMap<>();
    private final List<String> notes = new ArrayList<>();

    /** 一段时间里的每刻用时。 */
    public static final class Phase {
        final String name;
        final long[] nanos = new long[MAX_SAMPLES];
        int count;
        long dropped;
        long worst;
        long total;

        Phase(String name) {
            this.name = name;
        }

        void add(long value) {
            total += value;
            worst = Math.max(worst, value);
            if (count < nanos.length) nanos[count++] = value;
            else dropped++;
        }

        long ticks() {
            return count + dropped;
        }

        double meanMs() {
            return ticks() == 0 ? 0 : total / 1.0e6 / ticks();
        }

        double worstMs() {
            return worst / 1.0e6;
        }

        /** 排序后的分位数（只在攒下的样本里取）。 */
        double quantileMs(double q) {
            if (count == 0) return 0;
            long[] sorted = java.util.Arrays.copyOf(nanos, count);
            java.util.Arrays.sort(sorted);
            return sorted[Math.min(count - 1, (int) Math.floor(q * count))] / 1.0e6;
        }
    }

    private LoadSampler(String scenario) {
        this.scenario = scenario;
        phase("start");
    }

    /** 装上采样器。{@code -Dtrtr.sampler} 没开时返回 null。 */
    public static LoadSampler start(String scenario) {
        if (!ON) return null;
        LoadSampler sampler = new LoadSampler(scenario);
        current = sampler;
        StepProbe.set(sampler);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre event) -> sampler.tickStarted = System.nanoTime());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post event) -> {
            if (sampler.tickStarted == 0) return;
            // 每过一游戏分钟换一格，报告里就看得出涨没涨。
            if (sampler.phase.ticks() >= 1200) sampler.phase(sampler.base);
            sampler.phase.add(System.nanoTime() - sampler.tickStarted);
        });
        return sampler;
    }

    public static LoadSampler current() {
        return current;
    }

    /** 从这一刻起算一个新段落；前一段的统计留着。段落满一分钟自动续下一格。 */
    public void phase(String name) {
        if (!name.equals(base)) {
            base = name;
            minute = 0;
        }
        phase = new Phase(minute == 0 ? name : name + " +" + minute + "min");
        minute++;
        phases.add(phase);
    }

    /** 往报告里加一行自己的话。 */
    public void note(String line) {
        notes.add(line);
    }

    @Override
    public void stepped(Object device, long nanos) {
        long[] cell = steps.computeIfAbsent(device.getClass(), key -> new long[3]);
        cell[0]++;
        cell[1] += nanos;
        cell[2] = Math.max(cell[2], nanos);
    }

    @Override
    public void settled(String network, int size, long nanos) {
        long[] cell = nets.computeIfAbsent(network + " x" + size, key -> new long[3]);
        cell[0]++;
        cell[1] += nanos;
        cell[2] = Math.max(cell[2], nanos);
    }

    /** 眼下堆里用了多少 MB（先请一次 GC，量的是活着的对象）。 */
    public static long heapMb() {
        Runtime runtime = Runtime.getRuntime();
        System.gc();
        try {
            Thread.sleep(200);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
        System.gc();
        return (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024);
    }

    /** 存一次档要多少毫秒。 */
    public static long saveMs(MinecraftServer server) {
        long started = System.nanoTime();
        server.saveEverything(true, true, true);
        return (System.nanoTime() - started) / 1_000_000;
    }

    /** 这个世界此刻加载着多少区块、里面有多少个每刻运行的方块实体、堆里用了多少。 */
    public static String worldSize(ServerLevel level) {
        String stats = level.getWatchdogStats();
        int cut = stats.indexOf(", block_ticks");
        return "chunks " + level.getChunkSource().getLoadedChunksCount() + ", heap " + heapMb() + " MB, "
                + (cut < 0 ? stats : stats.substring(0, cut)).replaceAll("\\[[^\\]]*\\]", "");
    }

    /** 卸下采样器。 */
    public void stop() {
        StepProbe.set(null);
        current = null;
    }

    public List<String> lines() {
        List<String> out = new ArrayList<>();
        out.add("scenario\t" + scenario);
        out.add("phase\tticks\tmean_ms\tp50_ms\tp95_ms\tp99_ms\tmax_ms");
        for (Phase each : phases) {
            if (each.ticks() == 0) continue;
            out.add(String.format("TICK\t%s\t%d\t%.3f\t%.3f\t%.3f\t%.3f\t%.3f", each.name, each.ticks(), each.meanMs(),
                    each.quantileMs(0.50), each.quantileMs(0.95), each.quantileMs(0.99), each.worstMs()));
        }
        List<Map.Entry<Class<?>, long[]>> byTime = new ArrayList<>(steps.entrySet());
        byTime.sort(Comparator.comparingLong((Map.Entry<Class<?>, long[]> entry) -> entry.getValue()[1]).reversed());
        out.add("step\tcalls\ttotal_ms\tmean_us\tmax_us");
        for (Map.Entry<Class<?>, long[]> entry : byTime.subList(0, Math.min(20, byTime.size()))) {
            long[] cell = entry.getValue();
            out.add(String.format("STEP\t%s\t%d\t%.1f\t%.1f\t%.1f", entry.getKey().getSimpleName(), cell[0],
                    cell[1] / 1.0e6, cell[1] / 1000.0 / cell[0], cell[2] / 1000.0));
        }
        List<Map.Entry<String, long[]>> netsByTime = new ArrayList<>(nets.entrySet());
        netsByTime.sort(Comparator.comparingLong((Map.Entry<String, long[]> entry) -> entry.getValue()[1]).reversed());
        out.add("network\tcalls\ttotal_ms\tmean_us\tmax_us");
        for (Map.Entry<String, long[]> entry : netsByTime.subList(0, Math.min(20, netsByTime.size()))) {
            long[] cell = entry.getValue();
            out.add(String.format("NET\t%s\t%d\t%.1f\t%.1f\t%.1f", entry.getKey(), cell[0], cell[1] / 1.0e6,
                    cell[1] / 1000.0 / cell[0], cell[2] / 1000.0));
        }
        out.addAll(notes);
        return out;
    }

    // ---- 自己装自己卸：别的运行（展览馆的 soak）不管采样器，开服就开始记，关服前写出来。

    @net.neoforged.bus.api.SubscribeEvent(priority = net.neoforged.bus.api.EventPriority.HIGHEST)
    public static void onStarted(net.neoforged.neoforge.event.server.ServerStartedEvent event) {
        if (ON && current == null) start(System.getProperty("trtr.loadCheck", "server"));
    }

    @net.neoforged.bus.api.SubscribeEvent
    public static void onStopping(net.neoforged.neoforge.event.server.ServerStoppingEvent event) {
        LoadSampler sampler = current;
        if (sampler == null || sampler.written) return;
        sampler.note("SIZE\tend\t" + worldSize(event.getServer().overworld()));
        sampler.note("SAVE\tend\t" + saveMs(event.getServer()) + " ms");
        sampler.write(net.neoforged.fml.loading.FMLPaths.GAMEDIR.get(), "load-report.txt");
        sampler.stop();
    }

    private boolean written;

    public void write(Path dir, String name) {
        written = true;
        List<String> out = lines();
        out.forEach(line -> com.mojang.logging.LogUtils.getLogger().info("TRTR load: {}", line));
        try {
            Files.createDirectories(dir);
            Files.write(dir.resolve(name), out, StandardCharsets.UTF_8);
        } catch (Exception error) {
            com.mojang.logging.LogUtils.getLogger().warn("TRTR load: could not write {}", name, error);
        }
    }
}
