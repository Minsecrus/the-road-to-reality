package com.trtr.client;

import com.trtr.TRTR;
import com.trtr.block.Looks;
import com.trtr.life.LifeBlocks.TanningPitBlock;
import com.trtr.life.LifeModule;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/**
 * 客户端：敞口容器里的液面按方块状态的颜色类别染色（docs/033）。
 * 液面模型的 tintindex 是 0；颜色只看方块状态，不读方块实体，所以不需要另外同步。
 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class LooksClient {
    @SubscribeEvent
    public static void onBlockColors(RegisterColorHandlersEvent.Block event) {
        Block[] vessels = BuiltInRegistries.BLOCK.stream()
                .filter(block -> BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(TRTR.MODID)
                        && block.defaultBlockState().hasProperty(Looks.LIQUID))
                .toArray(Block[]::new);
        event.register((state, level, pos, layer) -> layer == 0 ? 0xFF000000 | state.getValue(Looks.LIQUID).color() : -1, vessels);
        event.register((state, level, pos, layer) -> layer == 0 ? 0xFF000000 | bath(state.getValue(TanningPitBlock.LIQUOR)) : -1,
                LifeModule.TANNING_PIT.get());
    }

    /** 鞣池里的液：清水、灰浆、树皮液、矾液。 */
    private static int bath(TanningPitBlock.Bath bath) {
        return switch (bath) {
            case LIME -> 0xD9D8C8;
            case BARK -> 0x6B4526;
            case ALUM -> 0xB8CCD6;
            case CHROME -> 0x3F7A5A;
            default -> Looks.Liquid.WATER.color();
        };
    }

    private LooksClient() {}
}
