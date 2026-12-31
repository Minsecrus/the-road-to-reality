package com.trtr.integration;

import com.trtr.TRTR;
import com.trtr.block.RunningState;
import com.trtr.dressing.DressingModule;
import com.trtr.ironworks.DeviceBlock;
import com.trtr.ironworks.IronworksModule;
import com.trtr.life.Protection;
import com.trtr.multiblock.MasonryScan;
import com.trtr.power.PowerModule;
import com.trtr.process.ProtectionRules.Hazard;
import com.trtr.settler.SettlerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 热炉膛、铁水和转着的重型机械伤人。只罚凭常识料得到的事，伤得轻、来得及走开、不烧东西；
 * 居民懂得避开，不受伤。游戏规则 trtrMachineHazards 整个关掉。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class MachineHazards {
    public static final GameRules.Key<GameRules.BooleanValue> RULE =
            GameRules.register("trtrMachineHazards", GameRules.Category.MISC, GameRules.BooleanValue.create(true));

    /** 炉膛热到这个温度就烫人；到第二个温度，靠炉底的三分之一烫得更重。 */
    private static final double HOT_K = 400;
    private static final double FIERCE_K = 1000;
    /** 站在炉口边上的提醒，同一个人隔这么久才再说一次。 */
    private static final int WARN_TICKS = 300;
    private static final String WARNED = "trtr_shaft_warned";

    public static boolean enabled(ServerLevel level) {
        return level.getGameRules().getBoolean(RULE);
    }

    /** 自由砌筑的炉子每秒一次：膛里的活物挨烫，炉口边上的玩家得到提醒。 */
    public static void hotShaft(ServerLevel level, MasonryScan scan, double temperatureK) {
        if (temperatureK < HOT_K || !scan.valid() || !enabled(level)) return;
        AABB shaft = null; // the cavity itself: the bounds of the scan take in the walls
        for (MasonryScan.Pos cell : scan.interior()) {
            AABB box = new AABB(new BlockPos(cell.x(), cell.y(), cell.z()));
            shaft = shaft == null ? box : shaft.minmax(box);
        }
        if (shaft == null) return;
        for (LivingEntity body : level.getEntitiesOfClass(LivingEntity.class, shaft.inflate(1, 1, 1), LivingEntity::isAlive)) {
            BlockPos at = body.blockPosition();
            if (scan.interior().contains(new MasonryScan.Pos(at.getX(), at.getY(), at.getZ()))) {
                if (body instanceof SettlerEntity) continue;
                boolean low = at.getY() - shaft.minY < Math.max(1, scan.height() / 3);
                float damage = low && temperatureK >= FIERCE_K ? 2 : 1;
                body.hurt(level.damageSources().hotFloor(), (float) (damage * (1 - 0.5 * Protection.reduces(body, Hazard.SPARKS))));
                if (body instanceof Player player) player.displayClientMessage(Component.translatable("message.trtr.in_hot_shaft"), true);
            } else if (body instanceof Player player && scan.openTop() && at.getY() >= shaft.maxY) {
                long now = level.getGameTime();
                if (now >= player.getPersistentData().getLong(WARNED)) {
                    player.getPersistentData().putLong(WARNED, now + WARN_TICKS);
                    player.displayClientMessage(Component.translatable("message.trtr.hot_shaft_below"), true);
                }
            }
        }
    }

    /** 站在 below 上这一秒受的伤；没有危险返回 0。 */
    public static float underfoot(BlockState below) {
        if (below.is(IronworksModule.SAND_BED.get())) return below.getValue(DeviceBlock.LIT) ? 1 : 0;
        boolean heavy = below.is(DressingModule.JAW_CRUSHER.get()) || below.is(PowerModule.STAMP_MILL.get()) || below.is(PowerModule.TRIP_HAMMER.get())
                || below.is(PowerModule.SAW.get()) || below.is(IronworksModule.ROLLING_MILL.get());
        return heavy && below.getValue(RunningState.RUNNING) ? 2 : 0;
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.tickCount % 20 != 0 || !player.onGround() || !(player.level() instanceof ServerLevel level)) return;
        BlockState below = level.getBlockState(player.getOnPos());
        float damage = underfoot(below);
        if (damage <= 0 || !enabled(level)) return;
        if (below.is(IronworksModule.SAND_BED.get())) {
            player.hurt(level.damageSources().hotFloor(), (float) (damage * (1 - Protection.reduces(player, Hazard.HOT_GROUND))));
            player.displayClientMessage(Component.translatable("message.trtr.on_hot_iron"), true);
        } else {
            player.hurt(level.damageSources().generic(), damage);
            player.displayClientMessage(Component.translatable("message.trtr.on_running_machine"), true);
        }
    }

    private MachineHazards() {}
}
