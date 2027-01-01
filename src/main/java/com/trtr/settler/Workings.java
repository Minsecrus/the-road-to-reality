package com.trtr.settler;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.trtr.TRTR;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * 邻镇把哪座矿床挖掉了几成。镇子自己的账里挖走一件就少一件（{@link Towns}），这里把它摊开给写矿的人看：
 * 区块生成在别的线程上，不能去碰存档，所以这是一份现成的、只换不改的表，任何线程都能问。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class Workings {
    private static final Map<ResourceKey<Level>, Map<Long, Double>> TAKEN = new ConcurrentHashMap<>();

    /** 种子是 seed 的那座矿床已经被挖掉了几成，0～1；没人挖过是 0。 */
    public static double taken(ResourceKey<Level> level, long seed) {
        return TAKEN.getOrDefault(level, Map.of()).getOrDefault(seed, 0.0);
    }

    static void publish(ServerLevel level) {
        Map<Long, Double> taken = new HashMap<>();
        for (Town town : SettlementData.get(level).towns()) {
            if (town.ledger == null) continue;
            town.ledger.lines().forEach(line -> {
                Town.Seam seam = town.seams.get(line.good());
                if (seam != null && seam.found() > 0) taken.merge(seam.deposit(), Math.clamp(1 - line.reserve() / seam.found(), 0, 1), (a, b) -> Math.min(1, a + b));
            });
        }
        if (taken.isEmpty()) TAKEN.remove(level.dimension());
        else TAKEN.put(level.dimension(), Map.copyOf(taken));
    }

    /** 世界一打开就把表摆好，赶在生成第一个区块之前。 */
    @SubscribeEvent
    public static void onLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) publish(level);
    }

    private Workings() {}
}
