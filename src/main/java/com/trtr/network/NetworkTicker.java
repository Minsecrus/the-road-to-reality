package com.trtr.network;

import com.trtr.TRTR;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** 驱动全部网络的每秒结算。 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class NetworkTicker {
    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        // The clock stands still under /tick freeze, and a network due at that moment would be due again every tick.
        if (event.getLevel().isClientSide() || !event.getLevel().tickRateManager().runsNormally()) return;
        for (NetworkType<?, ?> type : NetworkType.all()) {
            type.tick(event.getLevel());
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof net.minecraft.world.level.Level level) {
            for (NetworkType<?, ?> type : NetworkType.all()) {
                type.forget(level);
            }
        }
    }

    private NetworkTicker() {}
}
