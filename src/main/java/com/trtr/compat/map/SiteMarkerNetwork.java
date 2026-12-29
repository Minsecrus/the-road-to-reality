package com.trtr.compat.map;

import java.util.concurrent.atomic.AtomicInteger;

import com.trtr.compat.api.MapMarkers;
import com.trtr.process.SiteKinds;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * 地图标记的网络一侧。地图模组的路径点都存在客户端，所以服务端只发一个小包，
 * 客户端收到后交给装着的地图模组（见 client.ClientSiteMarkers）。通道是可选的：没装本模组的客户端照常连接。
 */
public final class SiteMarkerNetwork {
    private static final AtomicInteger SENT = new AtomicInteger();

    public static final MapMarkers.Service SERVICE = new MapMarkers.Service() {
        @Override
        public void add(ServerPlayer player, BlockPos pos, String label, String kind) {
            if (player instanceof FakePlayer || player.connection == null || !player.connection.hasChannel(SiteMarkerPayload.TYPE)) {
                return;
            }
            String name = label.length() > 128 ? label.substring(0, 128) : label;
            PacketDistributor.sendToPlayer(player, new SiteMarkerPayload(pos.immutable(), name, SiteKinds.normalize(kind)));
            SENT.incrementAndGet();
        }

        @Override
        public String name() {
            return "network";
        }
    };

    public static void register(RegisterPayloadHandlersEvent event) {
        // The lambda body is only linked when a packet arrives, which only happens on a client.
        event.registrar("1").optional().playToClient(SiteMarkerPayload.TYPE, SiteMarkerPayload.STREAM_CODEC,
                (payload, context) -> com.trtr.compat.map.client.ClientSiteMarkers.receive(payload));
    }

    /** 已发出的标记包数（诊断和测试用）。 */
    public static int sent() {
        return SENT.get();
    }

    private SiteMarkerNetwork() {}
}
