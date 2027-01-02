package com.trtr.town;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import com.trtr.TRTR;
import com.trtr.process.TownRules;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * 哪里着火了（docs/021 灾后恢复）：火苗窜到聚落地界里的哪一格，居民就提着桶往哪里去（{@link com.trtr.settler.SettlerEntity} 的习惯里）。
 * 火自己会告诉四邻，所以不用满镇子去找；炉膛、营火里的火不算。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class FireWatch {
    private static final Map<Level, Map<Integer, Set<BlockPos>>> FIRES = new WeakHashMap<>();

    @SubscribeEvent
    public static void onNotify(BlockEvent.NeighborNotifyEvent event) {
        if (!(event.getState().getBlock() instanceof BaseFireBlock) || !(event.getLevel() instanceof ServerLevel level)) return;
        BlockPos pos = event.getPos();
        if (level.getBlockState(pos.below()).is(BlockTags.INFINIBURN_OVERWORLD)) return; // a hearth somebody lit on purpose
        Settlement settlement = SettlementData.get(level).at(pos);
        if (settlement == null) return;
        Set<BlockPos> fires = FIRES.computeIfAbsent(level, key -> new HashMap<>()).computeIfAbsent(settlement.id(), key -> new HashSet<>());
        if (fires.isEmpty()) {
            level.playSound(null, settlement.center(), SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 3, 0.8F);
            TownModule.notify(level, settlement, Component.translatable("message.trtr.town_fire", pos.getX(), pos.getY(), pos.getZ()));
        }
        fires.add(pos.immutable());
    }

    /** 聚落里此刻还烧着的火。 */
    public static List<BlockPos> burning(ServerLevel level, Settlement settlement) {
        Set<BlockPos> fires = FIRES.getOrDefault(level, Map.of()).get(settlement.id());
        if (fires == null || fires.isEmpty()) return List.of();
        fires.removeIf(pos -> level.isLoaded(pos) && !(level.getBlockState(pos).getBlock() instanceof BaseFireBlock));
        return List.copyOf(fires);
    }

    /** 一桶水泼在 at：这一圈的火都灭了。返回灭了几格。 */
    public static int douse(ServerLevel level, BlockPos at) {
        int out = 0, wide = TownRules.SPLASH;
        for (BlockPos near : BlockPos.betweenClosed(at.offset(-wide, -wide, -wide), at.offset(wide, wide, wide))) {
            if (!(level.getBlockState(near).getBlock() instanceof BaseFireBlock)) continue;
            level.removeBlock(near, false);
            out++;
        }
        level.playSound(null, at, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.7F, 1.2F);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.SPLASH, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 30, 0.8, 0.4, 0.8, 0.1);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, at.getX() + 0.5, at.getY() + 0.6, at.getZ() + 0.5, 6, 0.5, 0.2, 0.5, 0.02);
        return out;
    }

    private FireWatch() {}
}
