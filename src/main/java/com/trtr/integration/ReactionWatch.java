package com.trtr.integration;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;

import com.trtr.chem.Reaction;
import com.trtr.chem.ReactionLog;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 把设备每一步里真的发生了的反应记给旁边的玩家（docs/035 第 4 节补：笔记本原来只记三处）。
 * 设备的公共步进入口用 {@link #step} 包一层：{@link ReactionLog} 攒下这一步 {@code Reaction.solve}
 * 走过的反应，交给登记的记录器（knowledge 模块装上：给 16 格内的玩家 {@code Notebook.causedReaction}）。
 * 同一台设备、同一个反应 {@value #COOLDOWN_SECONDS} 秒内只报一次，免得每秒刷。
 */
public final class ReactionWatch {
    public static final int COOLDOWN_SECONDS = 10;

    private static BiConsumer<ServerLevel, RecordedBatch> recorder;

    /** 一台设备这一步发生的反应。 */
    public record RecordedBatch(BlockPos pos, List<Reaction> reactions) {}

    private static final Map<BlockEntity, Map<Reaction, Long>> RECENT = new java.util.WeakHashMap<>();

    /** knowledge 模块把记录器装在这里；没装时只跑步进，不攒。 */
    public static void setRecorder(BiConsumer<ServerLevel, RecordedBatch> value) {
        recorder = value;
    }

    /** 不走步进的一次性事件（瓦斯爆炸、电石灯点着）直接报：事件本来就稀少，不去重。 */
    public static void near(ServerLevel level, BlockPos pos, Reaction... reactions) {
        BiConsumer<ServerLevel, RecordedBatch> sink = recorder;
        if (sink != null && reactions.length > 0) {
            sink.accept(level, new RecordedBatch(pos, List.of(reactions)));
        }
    }

    /** 跑设备的一步；把这一步里发生的反应报给记录器。设备步进的计时也在这里（{@link StepProbe}，docs/053）。 */
    public static void step(BlockEntity device, Runnable work) {
        long sample = StepProbe.enter();
        try {
            stepped(device, work);
        } finally {
            StepProbe.exit(device, sample);
        }
    }

    private static void stepped(BlockEntity device, Runnable work) {
        BiConsumer<ServerLevel, RecordedBatch> sink = recorder;
        Level level = device.getLevel();
        if (sink == null || !(level instanceof ServerLevel server) || server.players().isEmpty()) {
            work.run();
            return;
        }
        List<Reaction> happened = ReactionLog.collect(work);
        if (happened.isEmpty()) {
            return;
        }
        long now = server.getGameTime();
        Map<Reaction, Long> recent = RECENT.computeIfAbsent(device, key -> new IdentityHashMap<>());
        List<Reaction> fresh = happened.stream()
                .filter(reaction -> {
                    Long last = recent.get(reaction);
                    return last == null || now - last >= COOLDOWN_SECONDS * 20L;
                }).toList();
        if (fresh.isEmpty()) {
            return;
        }
        fresh.forEach(reaction -> recent.put(reaction, now));
        if (recent.size() > 64) {
            recent.entrySet().removeIf(entry -> now - entry.getValue() >= COOLDOWN_SECONDS * 20L);
        }
        sink.accept(server, new RecordedBatch(device.getBlockPos(), fresh));
    }

    private ReactionWatch() {}
}
