package com.trtr.compat;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.WeakHashMap;

import com.trtr.compat.recipes.ViewerKnowledge;
import com.trtr.knowledge.Notebook;
import com.trtr.process.NotebookData;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * 把"笔记本里有哪些反应"发给玩家自己的客户端，供 JEI、EMI 筛选"反应"类别（docs/028）。
 * 笔记本没有"新记了一条"的回调，所以每秒比一次，变了才发；通道是可选的，没装本模组的客户端照常连接。
 */
public final class ViewerKnowledgeSync {
    public static final int INTERVAL_TICKS = 20;

    private static final Map<ServerPlayer, Map<String, Boolean>> SENT = Collections.synchronizedMap(new WeakHashMap<>());

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(ViewerKnowledgePayload.TYPE, ViewerKnowledgePayload.STREAM_CODEC,
                (payload, context) -> context.enqueueWork(() -> ViewerKnowledge.receive(payload.reactions())));
    }

    /** 这位玩家的摘要：记下的每条反应，以及它的方程式此刻能否显示。 */
    public static Map<String, Boolean> snapshot(ServerPlayer player) {
        NotebookData data = Notebook.of(player);
        Map<String, Boolean> known = new LinkedHashMap<>();
        for (String id : data.reactions()) {
            known.put(id, KnowledgeGate.equationVisible(data, id));
        }
        return known;
    }

    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % INTERVAL_TICKS == 0) {
            sendIfChanged(player);
        }
    }

    /** 进服时立刻发一次，好让查看器第一次建条目时就有内容。 */
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            sendIfChanged(player);
        }
    }

    private static void sendIfChanged(ServerPlayer player) {
        if (player instanceof FakePlayer || player.connection == null
                || !player.connection.hasChannel(ViewerKnowledgePayload.TYPE)) {
            return;
        }
        Map<String, Boolean> now = snapshot(player);
        if (!now.equals(SENT.get(player))) {
            SENT.put(player, now);
            PacketDistributor.sendToPlayer(player, new ViewerKnowledgePayload(now));
        }
    }

    private ViewerKnowledgeSync() {}
}
