package com.trtr.check;

import com.trtr.TRTR;
import java.lang.reflect.Field;
import net.minecraft.Util;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 测试服务器每刻剩多少空闲时间，照真服务器的样子封住。
 *
 * <p>测试服务器跑完一刻不等，立刻跑下一刻，可是每刻照样记五十毫秒，所以跑得越快，它越以为自己有空：跑了五万刻，就以为还空着四十多分钟。
 * 原版卸载区块时，碰上还被生成任务占着的区块就把它排回同一个队列，只要还有空就接着取（{@code ChunkMap.processUnloads}）；
 * 那个生成任务要等主线程往下走才做得完，于是主线程原地转到“空闲时间”用光为止。真服务器一刻最多空五十毫秒，转不起来。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class TestClock {
    /** 忙着的真服务器一刻也就剩这么多。 */
    private static final long SPARE_NANOS = 5_000_000;
    private static final Field NEXT_TICK;

    static {
        try {
            NEXT_TICK = MinecraftServer.class.getDeclaredField("nextTickTimeNanos");
            NEXT_TICK.setAccessible(true);
        } catch (ReflectiveOperationException error) {
            throw new ExceptionInInitializerError(error);
        }
    }

    @SubscribeEvent
    static void onTick(ServerTickEvent.Pre event) throws IllegalAccessException {
        if (!(event.getServer() instanceof GameTestServer server)) return;
        NEXT_TICK.setLong(server, Math.min(NEXT_TICK.getLong(server), Util.getNanos() + SPARE_NANOS));
    }

    private TestClock() {}
}
