package com.trtr.check;

import com.trtr.TRTR;
import net.minecraft.Util;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * 测试服务器的表拨到正点。它不等下一刻，跑得比真实时间快，“这一刻还剩多少时间”就越攒越多，几千刻以后有好几分钟。
 * 原版卸载区块时，碰到还在生成的邻居就一直重试到这一刻的时间用完；正服至多五十毫秒，测试服就卡上十几分钟，看着像死了。
 * 每一刻开头把它拨回来，重试最多五十毫秒，生成的活也就轮得到做了。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class TestClock {
    private static final long TICK_NANOS = 50_000_000;

    @SubscribeEvent
    public static void onTick(ServerTickEvent.Pre event) {
        if (!(event.getServer() instanceof GameTestServer server)) return;
        ObfuscationReflectionHelper.setPrivateValue(MinecraftServer.class, server, Util.getNanos() + TICK_NANOS, "nextTickTimeNanos");
    }

    private TestClock() {}
}
