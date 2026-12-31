package com.trtr.semiconductor.client;

import com.trtr.TRTR;
import com.trtr.semiconductor.Dopant;
import com.trtr.semiconductor.Samples;
import com.trtr.semiconductor.SemiconductorModule;
import com.trtr.semiconductor.Wafer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** 客户端：硅片按氧化层的厚度上色（薄膜干涉，车间里就是看颜色估厚度的），掺杂丸按元素上色。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class SemiconductorClient {
    /** 垂直看下去的颜色，每五十纳米一档：Pliskin, Conrad 1964 的比色表。 */
    private static final int[] OXIDE = {0x8a93a0, 0xb8a078, 0x5a4a78, 0x6a86c8, 0xb8c8d0, 0xe8d890, 0xd0a060, 0x9a4a80, 0x5a60b0, 0x58a898, 0x90c070, 0xd8c870};

    @SubscribeEvent
    public static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> {
            if (layer != 0) return -1;
            Wafer wafer = Samples.wafer(stack);
            if (wafer == null) return 0xFF000000 | OXIDE[0];
            if (wafer.work().metal()) return 0xFFE4E8EC;
            if (wafer.work().resist() != 0) return 0xFFC87838;
            return 0xFF000000 | OXIDE[(int) Math.min(OXIDE.length - 1, Math.round(wafer.surface().oxide() / 50))];
        }, SemiconductorModule.SILICON_WAFER.get());
        event.register((stack, layer) -> {
            Dopant dopant = stack.get(SemiconductorModule.DOPANT.get());
            if (layer != 0 || dopant == null) return -1;
            return 0xFF000000 | switch (dopant) {
                case BORON -> 0xD8D0C0;
                case GALLIUM -> 0xA8B8D0;
                case INDIUM -> 0xC8CCD8;
                case PHOSPHORUS -> 0xD05A3A;
                case ARSENIC -> 0x8A9A5A;
                case METAL -> 0x606060;
            };
        }, SemiconductorModule.DOPING_PELLET.get());
    }

    private SemiconductorClient() {}
}
