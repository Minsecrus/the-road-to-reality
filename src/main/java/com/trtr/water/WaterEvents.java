package com.trtr.water;

import com.trtr.TRTR;
import com.trtr.compat.api.Climate;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.block.CreateFluidSourceEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/** 水账每秒的一步：雨势、先勘察玩家附近的水系、给有来水的池子补水；还有“两格水源生出第三格”那条原版规则。 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class WaterEvents {
    /** 雨停以后河水退下去的时间尺度：现实里这么大的流域两三天，这里半天。 */
    private static final double RECESSION_SECONDS = 600;
    /** 没有雨时靠地下水维持的流量，占常年平均的几成；下透了雨能涨到三倍半。原版平均六分之一的时间在下雨，合起来正好是一。 */
    private static final double BASE_FLOW = 0.5, STORM_FLOW = 3.0;

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 20 != 0) return;
        WaterData data = WaterData.get(level);
        double raining = level.isRaining() ? 1 : 0;
        data.wetness += (raining - data.wetness) / RECESSION_SECONDS;
        data.rivers.weather = (BASE_FLOW + STORM_FLOW * data.wetness) * season(level);
        for (ServerPlayer player : level.players()) {
            data.rivers.survey(player.getBlockX() >> 4, player.getBlockZ() >> 4);
        }
        Waters.grow(data);
        Standing.refill(level, data);
        if (level.getGameTime() % 1200 == 0) {
            data.ledger.tidy(level.getGameTime());
            data.setDirty();
        }
    }

    /** 季节模组在时：冬天的雪攒在地上，夏天蒸发得多，春汛和秋水大。四季平均是一。 */
    private static double season(ServerLevel level) {
        if (Climate.get() == Climate.DEFAULT) return 1;
        double warmerK = Climate.seasonK(level, level.getSharedSpawnPos());
        return warmerK < -5 ? 0.6 : warmerK > 5 ? 0.8 : 1.3;
    }

    /**
     * 原版里两格水源夹着的地方会自己生出第三格，抽不干也用不完。河、海和通着它们的渠确实有水来补，照旧；
     * 别处的池子流进来多少才有多少。规则 trtrFiniteWater 关掉就全照原版。
     */
    @SubscribeEvent
    public static void onCreateSource(CreateFluidSourceEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.canConvert() && event.getFluidState().is(FluidTags.WATER)
                && WaterModule.finite(level) && !Standing.replenishes(level, event.getPos())) {
            event.setCanConvert(false);
        }
    }

    private WaterEvents() {}
}
