package com.trtr.scene.client;

import com.trtr.TRTR;
import com.trtr.scene.ShaftModule;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** 炉子和锅炉的界面登记。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class ShaftClient {
    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ShaftModule.BLOOMERY.get(), BloomeryScreen::new);
        event.register(ShaftModule.BLAST_FURNACE.get(), BlastScreen::new);
        event.register(ShaftModule.LIME_KILN.get(), LimeScreen::new);
        event.register(ShaftModule.STEEL_BATH.get(), BathScreen::new);
        event.register(ShaftModule.CELL.get(), CellScreen::new);
        event.register(ShaftModule.PILE.get(), PileScreen::new);
        event.register(ShaftModule.RECTIFYING_COLUMN.get(), RectifyScreen::new);
        event.register(ShaftModule.BOILER.get(), BoilerScreen::new);
    }

    private ShaftClient() {}
}
