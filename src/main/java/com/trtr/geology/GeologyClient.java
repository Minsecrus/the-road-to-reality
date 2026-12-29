package com.trtr.geology;

import com.trtr.TRTR;
import com.trtr.chem.Substance;
import com.trtr.component.Compositions;
import com.trtr.process.geo.Assay;
import com.trtr.process.geo.GeoSubstances;
import net.minecraft.client.renderer.item.CompassItemPropertyFunction;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CompassItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.LodestoneTracker;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;

/** 客户端：磁铁矿使罗盘偏转（docs/015 铁、找矿·磁针）；通用矿块按主矿物着色。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class GeologyClient {
    private static final int RESCAN_TICKS = 20;
    private static long scannedAt = Long.MIN_VALUE;
    private static BlockPos scannedFrom = BlockPos.ZERO;
    private static BlockPos magnetite;

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        // 接管原版罗盘的指针角度：磁石罗盘照旧；20 格内有磁铁矿时指向矿体；否则指向出生点。
        event.enqueueWork(() -> ItemProperties.register(Items.COMPASS, ResourceLocation.withDefaultNamespace("angle"),
                new CompassItemPropertyFunction((level, stack, entity) -> {
                    LodestoneTracker tracker = stack.get(DataComponents.LODESTONE_TRACKER);
                    if (tracker != null) {
                        return tracker.target().orElse(null);
                    }
                    BlockPos at = entity.blockPosition();
                    if (level.getGameTime() - scannedAt >= RESCAN_TICKS || at.distManhattan(scannedFrom) > 2) {
                        scannedAt = level.getGameTime();
                        scannedFrom = at;
                        magnetite = Prospecting.nearestMagnetite(level, at, Prospecting.MAGNET_RANGE).orElse(null);
                    }
                    return magnetite != null ? GlobalPos.of(level.dimension(), magnetite) : CompassItem.getSpawnPosition(level);
                })));
    }

    @SubscribeEvent
    public static void onItemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> {
            if (layer != 1) return -1;
            Assay.Result result = Assay.identify(Compositions.of(stack));
            if (result == null) return -1;
            Substance mineral = GeoSubstances.get(result.mineral());
            return 0xFF000000 | mineral.colorTint();
        }, GeologyModule.ORE_CHUNK.get());
    }

    private GeologyClient() {}
}
