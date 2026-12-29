package com.trtr.compat.map.client;

import com.mojang.logging.LogUtils;
import com.trtr.compat.CompatWorldModule;
import com.trtr.compat.map.SiteMarkerPayload;
import com.trtr.process.SiteKinds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;

/**
 * 客户端：收到地点后记进装着的地图模组。仅客户端加载（只从收包处理里引用）。
 * 两个地图模组都装了就两边都记；都没装就什么也不做。
 */
public final class ClientSiteMarkers {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static boolean xaeroFailed;
    private static boolean journeyMapFailed;

    public static void receive(SiteMarkerPayload payload) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;
        BlockPos pos = payload.pos();
        String kind = SiteKinds.normalize(payload.kind());
        String label = payload.label().isBlank()
                ? SiteKinds.defaultLabel(I18n.get(SiteKinds.translationKey(kind)), pos.getX(), pos.getY(), pos.getZ())
                : payload.label();
        ResourceKey<Level> dimension = minecraft.level.dimension();

        if (!xaeroFailed && CompatWorldModule.loaded(CompatWorldModule.XAERO_MINIMAP)) {
            try {
                com.trtr.compat.xaero.XaeroWaypoints.add(pos, label, kind);
            } catch (Throwable error) {
                // Xaero has no public API; a future release may move these classes.
                xaeroFailed = true;
                LOGGER.warn("TRTR: Xaero's Minimap waypoints are unavailable with this Xaero version", error);
            }
        }
        if (!journeyMapFailed && CompatWorldModule.loaded(CompatWorldModule.JOURNEYMAP)) {
            try {
                com.trtr.compat.journeymap.JourneyMapWaypoints.add(pos, label, kind, dimension);
            } catch (Throwable error) {
                journeyMapFailed = true;
                LOGGER.warn("TRTR: JourneyMap waypoints are unavailable with this JourneyMap version", error);
            }
        }
    }

    private ClientSiteMarkers() {}
}
