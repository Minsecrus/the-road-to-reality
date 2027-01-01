package com.trtr.control.client;

import com.trtr.TRTR;
import com.trtr.signal.SignalModule;
import com.trtr.signal.SignalWireBlock;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** 客户端：仪表线的胶皮按它染的颜色画。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class SignalColours {
    @SubscribeEvent
    public static void onBlocks(RegisterColorHandlersEvent.Block event) {
        event.register((state, level, pos, layer) -> layer == 0 ? 0xFF000000 | state.getValue(SignalWireBlock.COLOUR).getTextureDiffuseColor() : -1,
                SignalModule.SIGNAL_WIRE.get());
    }

    @SubscribeEvent
    public static void onItems(RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> layer == 0 ? 0xFF000000 | SignalWireBlock.colour(stack).getTextureDiffuseColor() : -1, SignalModule.SIGNAL_WIRE.get());
    }

    private SignalColours() {}
}
