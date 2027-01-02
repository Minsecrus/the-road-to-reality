package com.trtr.town;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.water.Waters;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/**
 * 河水快漫岸了、已经漫进镇里了（docs/058、docs/021）：敲钟、告诉主人，居民往高处躲（{@link com.trtr.settler.Habits}）。
 * 河水由水模块算（{@link Waters#registerFlood}、{@link Waters#outlook}），这里不另记水账。
 */
public final class FloodWatch {
    /** 河水在这么多秒以内要漫岸，居民就开始躲水、敲钟报信（十分钟）。 */
    public static final double WARN_SECONDS = 600;
    private static final Map<Level, Set<Integer>> ALERTED = new WeakHashMap<>();

    public static void register() {
        Waters.registerFlood(FloodWatch::onFlood);
    }

    private static void onFlood(ServerLevel level, ChunkPos chunk, boolean begun, int deepest, long seconds) {
        int midX = chunk.getMiddleBlockX(), midZ = chunk.getMiddleBlockZ();
        for (Settlement settlement : SettlementData.get(level).all()) {
            int reach = settlement.radius() + 16;
            if (Math.abs(settlement.center().getX() - midX) > reach || Math.abs(settlement.center().getZ() - midZ) > reach) continue;
            Set<Integer> alerted = ALERTED.computeIfAbsent(level, key -> new HashSet<>());
            if (begun) {
                if (alerted.add(settlement.id())) ring(level, settlement, Component.translatable("message.trtr.town_flood", midX, midZ));
            } else if (!Waters.flooded(level, settlement.center())) {
                alerted.remove(settlement.id());
            }
        }
    }

    /** 告示牌巡查时问一声水情：快漫岸或已经漫岸就敲一回钟、报一回信；退下去再复位。 */
    static void check(ServerLevel level, Settlement settlement, Waters.Outlook outlook) {
        Set<Integer> alerted = ALERTED.computeIfAbsent(level, key -> new HashSet<>());
        boolean now = Waters.flooded(level, settlement.center()) || outlook != null && outlook.stage() >= 0;
        boolean soon = !now && outlook != null && outlook.seconds() <= WARN_SECONDS;
        if (now || soon) {
            if (alerted.add(settlement.id())) {
                Component note = now ? Component.translatable("message.trtr.town_flood", settlement.center().getX(), settlement.center().getZ())
                        : Component.translatable("message.trtr.town_flood_coming", Math.max(1, Math.round(outlook.seconds() / 60)));
                ring(level, settlement, note);
            }
        } else if (outlook == null || !Double.isFinite(outlook.seconds())) {
            alerted.remove(settlement.id());
        }
    }

    private static void ring(ServerLevel level, Settlement settlement, Component message) {
        level.playSound(null, settlement.center(), SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 3, 0.7F);
        TownModule.notify(level, settlement, message);
    }

    /** 脚下已经泡在漫岸的水里，或者照眼下的雨很快要漫上来。 */
    public static boolean threatened(ServerLevel level, BlockPos pos) {
        return Waters.flooded(level, pos) || Waters.floodIn(level, pos) <= WARN_SECONDS;
    }

    private FloodWatch() {}
}
