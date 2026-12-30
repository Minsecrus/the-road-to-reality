package com.trtr.knowledge;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import com.trtr.TRTR;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.process.Instrument;
import com.trtr.process.SteamRules;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 警告（docs/022 六）：危险状态（水位低、压力高、CO、缺氧、瓦斯）在**有对应仪器时**显示在动作栏；没有仪器只有感官提示。
 * 每个玩家每 2 秒问一遍登记的来源，取第一条。来源自己判断仪器在不在（{@link InstrumentReach}，或设备上装没装表）。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class Warnings {
    /** 一个警告来源：此刻没有要报的返回空。 */
    public interface Source {
        Optional<Component> warning(ServerLevel level, ServerPlayer player, Set<Instrument> reach);
    }

    public static final int INTERVAL_TICKS = 40;
    /** 锅炉的表这么多格以内看得见。 */
    public static final int GAUGE_RANGE = 8;
    /** 水位表：低于四成报警。压力表：超过额定报警（安全阀 1.1 倍起跳，1.5 倍爆炸）。 */
    public static final double LOW_WATER = 0.4;
    public static final double HIGH_PRESSURE = 1.0;

    private static final List<Source> SOURCES = new CopyOnWriteArrayList<>();

    public static void register(Source source) {
        SOURCES.add(source);
    }

    static void bootstrap() {
        register(Warnings::boiler);
    }

    /** 此刻该给这个玩家看的警告；没有返回空。 */
    public static Optional<Component> current(ServerPlayer player) {
        Set<Instrument> reach = InstrumentReach.of(player);
        for (Source source : SOURCES) {
            Optional<Component> warning = source.warning(player.serverLevel(), player, reach);
            if (warning.isPresent()) return warning;
        }
        return Optional.empty();
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % INTERVAL_TICKS != 0) return;
        current(player).ifPresent(text -> player.displayClientMessage(text.copy().withStyle(ChatFormatting.RED), true));
    }

    /** 这口锅炉该报什么（装了水位表才知道水位，装了压力表才知道压力）。 */
    public static Optional<Component> boilerWarning(BoilerBlockEntity entity) {
        SteamRules.Boiler boiler = entity.boiler();
        if (!boiler.lit()) return Optional.empty();
        if (entity.hasWaterGauge() && boiler.waterFraction() < LOW_WATER) {
            return Optional.of(Component.translatable("warning.trtr.boiler_water",
                    String.format(Locale.ROOT, "%.0f", boiler.waterFraction() * 100)));
        }
        if (entity.hasPressureGauge() && boiler.gaugeAtm() > boiler.tier().ratedGaugeAtm() * HIGH_PRESSURE) {
            return Optional.of(Component.translatable("warning.trtr.boiler_pressure",
                    String.format(Locale.ROOT, "%.1f", boiler.gaugeAtm()), String.format(Locale.ROOT, "%.1f", boiler.tier().ratedGaugeAtm())));
        }
        return Optional.empty();
    }

    private static Optional<Component> boiler(ServerLevel level, ServerPlayer player, Set<Instrument> reach) {
        BlockPos at = player.blockPosition();
        ChunkPos low = new ChunkPos(at.offset(-GAUGE_RANGE, 0, -GAUGE_RANGE));
        ChunkPos high = new ChunkPos(at.offset(GAUGE_RANGE, 0, GAUGE_RANGE));
        for (int x = low.x; x <= high.x; x++) {
            for (int z = low.z; z <= high.z; z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (BlockEntity entity : chunk.getBlockEntities().values()) {
                    if (entity instanceof BoilerBlockEntity boiler && entity.getBlockPos().closerThan(at, GAUGE_RANGE)) {
                        Optional<Component> warning = boilerWarning(boiler);
                        if (warning.isPresent()) return warning;
                    }
                }
            }
        }
        return Optional.empty();
    }

    private Warnings() {}
}
