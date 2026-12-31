package com.trtr;

import com.mojang.logging.LogUtils;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;

/**
 * 在 GitHub 的机器上，游戏测试两次停在两批之间：服务器照常走，下一条测试等着自己的区块开始走，一直等不到；没开始就不计时，
 * 所以也不会超时。本机限到四核跑了五次都没有复现。这里在同一批区块占着太久时把它们的状态写进日志，下次就知道卡在哪一步。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class StandstillWatch {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long QUIET_NANOS = 120_000_000_000L;

    private static LongOpenHashSet held = new LongOpenHashSet();
    private static long since = System.nanoTime();

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (!(event.getServer() instanceof GameTestServer server) || server.getTickCount() % 100 != 0) return;
        ServerLevel level = server.overworld();
        LongOpenHashSet now = new LongOpenHashSet(level.getForcedChunks());
        if (!now.equals(held) || now.isEmpty()) {
            held = now;
            since = System.nanoTime();
            return;
        }
        if (System.nanoTime() - since < QUIET_NANOS) return;
        since = System.nanoTime();
        LOGGER.warn("Game tests: the same {} chunks for two minutes; {} chunks loaded, {}", held.size(),
                level.getChunkSource().getLoadedChunksCount(), level.getChunkSource().gatherStats());
        for (long key : held) {
            ChunkPos pos = new ChunkPos(key);
            LOGGER.warn("  {}: entity ticking {}, entities loaded {}, {}", pos, level.isPositionEntityTicking(pos.getWorldPosition()),
                    level.areEntitiesLoaded(key), level.getChunkSource().getChunkDebugData(pos).replace('\n', ' '));
        }
    }

    private StandstillWatch() {}
}
