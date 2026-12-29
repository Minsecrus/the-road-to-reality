package com.trtr.dressing;

import com.trtr.TRTR;
import com.trtr.component.Compositions;
import com.trtr.process.ProductForm;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** 客户端：尾矿按成分染色（规则同别的散料，见 {@link ProductForm#tintOfLoose}）。第 0 层是灰度的沙堆，第 1 层是描边和杂粒，不染。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class DressingClient {
    @SubscribeEvent
    public static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> layer == 0 ? 0xFF000000 | ProductForm.tintOfLoose(Compositions.of(stack)) : -1,
                DressingModule.TAILINGS.get());
    }

    private DressingClient() {}
}
