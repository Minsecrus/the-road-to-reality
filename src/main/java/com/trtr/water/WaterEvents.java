package com.trtr.water;

import com.trtr.TRTR;
import com.trtr.compat.api.Climate;
import com.trtr.process.Floods;
import net.minecraft.core.BlockPos;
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
    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        WaterData data = WaterData.get(level);
        data.floods.tick(level, data);
        if (level.getGameTime() % 20 != 0) return;
        data.rivers.storm.step(rain(level), 1);
        data.rivers.season = season(level);
        for (ServerPlayer player : level.players()) {
            data.rivers.survey(player.getBlockX() >> 4, player.getBlockZ() >> 4);
            showCurrent(level, player);
        }
        Waters.grow(data);
        data.ground.step(data, level.getGameTime());
        data.dams.step(level, data);
        Standing.refill(level, data);
        if (level.getGameTime() % 1200 == 0) {
            data.ledger.tidy(level.getGameTime());
            data.pools.tidy(level.getGameTime());
            data.setDirty();
        }
    }

    /** 此刻的雨有多大。 */
    static double rain(ServerLevel level) {
        return level.isThundering() ? Floods.THUNDER : level.isRaining() ? 1 : 0;
    }

    private static final int CURRENT_SAMPLES = 4;
    private static final int CURRENT_RANGE = 12;

    /** 每升过了这么多克泥，河水看着就是黄的。 */
    private static final double MUDDY = 0.08;
    private static final net.minecraft.core.particles.DustParticleOptions MUD =
            new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.45F, 0.33F, 0.18F), 1.6F);
    private static final net.minecraft.core.particles.ParticleOptions DRIFT = new net.minecraft.core.particles.ItemParticleOption(
            net.minecraft.core.particles.ParticleTypes.ITEM, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK));

    /** 河面上看得出水往哪边流：玩家附近的河面漂过几道水纹，快慢就是流速。 */
    private static void showCurrent(ServerLevel level, ServerPlayer player) {
        int y = level.getSeaLevel() - 1;
        if (Math.abs(player.getBlockY() - y) > 2 * CURRENT_RANGE) return;
        var random = level.random;
        for (int i = 0; i < CURRENT_SAMPLES; i++) {
            BlockPos pos = new BlockPos(player.getBlockX() + random.nextInt(2 * CURRENT_RANGE + 1) - CURRENT_RANGE, y,
                    player.getBlockZ() + random.nextInt(2 * CURRENT_RANGE + 1) - CURRENT_RANGE);
            if (!Standing.isWater(level, pos) || !level.getBlockState(pos.above()).isAir()) continue;
            int[] way = Waters.direction(level, pos);
            if (way == null) continue;
            double speed = Waters.speed(level, pos) / 20 / Math.hypot(way[0], way[1]);
            // The flood shows before it comes: brown water first, and sticks and turf on it.
            if (com.trtr.process.WaterQuality.turbidity(Waters.sample(level, pos)) > MUDDY) {
                level.sendParticles(player, MUD, false, pos.getX() + 0.5, y + 0.95, pos.getZ() + 0.5, 4, 0.4, 0.02, 0.4, 0);
                if (random.nextInt(8) == 0) level.sendParticles(player, DRIFT, false, pos.getX() + 0.5, y + 1, pos.getZ() + 0.5, 3, 0.3, 0.02, 0.3, 0.02);
            }
            for (int part = 0; part < 3; part++) {
                level.sendParticles(player, net.minecraft.core.particles.ParticleTypes.FISHING, false, pos.getX() + 0.5 + way[0] * part * 0.4,
                        y + 0.95, pos.getZ() + 0.5 + way[1] * part * 0.4, 0, way[0] * speed, 0, way[1] * speed, 1);
            }
        }
    }

    /** 季节模组在时：冬天的雪攒在地上，夏天蒸发得多，春汛和秋水大。四季平均是一。 */
    private static double season(ServerLevel level) {
        if (Climate.get() == Climate.DEFAULT) return 1;
        double warmerK = Climate.seasonK(level, level.getSharedSpawnPos());
        return warmerK < -5 ? 0.6 : warmerK > 5 ? 0.8 : 1.3;
    }

    /** 坝被挖开、两岸被填高：马上重新看水涨得到哪里。 */
    @SubscribeEvent
    public static void onBreak(net.neoforged.neoforge.event.level.BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel level) WaterData.get(level).dams.disturbed(event.getPos());
    }

    @SubscribeEvent
    public static void onPlace(net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level) WaterData.get(level).dams.disturbed(event.getPos());
    }

    /**
     * 原版里两格水源夹着的地方会自己生出第三格，抽不干也用不完。河、海和通着它们的渠确实有水来补，照旧；
     * 别处的池子流进来多少才有多少。规则 trtrFiniteWater 关掉就全照原版。
     */
    @SubscribeEvent
    public static void onCreateSource(CreateFluidSourceEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.canConvert() && event.getFluidState().is(FluidTags.WATER)
                && WaterModule.finite(level) && (WaterData.get(level).dams.beside(event.getPos()) || WaterData.get(level).floods.beside(event.getPos()) || !Standing.replenishes(level, event.getPos()))) {
            event.setCanConvert(false);
        }
    }

    private WaterEvents() {}
}
