package com.trtr.client;

import com.trtr.TRTR;
import com.trtr.stockpile.PileBlockEntity;
import com.trtr.stockpile.PileLooks;
import com.trtr.stockpile.StockpileModule;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** 客户端：散料堆按最上面那件料的颜色染灰度贴图；颜色由服务端算好随方块实体送来。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class PileClient {
    @SubscribeEvent
    public static void onBlockColors(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, layer) -> layer != 0 ? -1 : 0xFF000000
                | (level != null && pos != null && level.getBlockEntity(pos) instanceof PileBlockEntity pile ? pile.colour() : PileLooks.PLAIN),
                StockpileModule.BULK_PILE.get());
    }

    private PileClient() {}
}
