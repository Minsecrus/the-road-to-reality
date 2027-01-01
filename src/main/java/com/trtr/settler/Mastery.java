package com.trtr.settler;

import java.util.UUID;

import com.trtr.TRTR;
import com.trtr.TRTRBlocks;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * "带徒弟"（docs/021 职业）：居民只会做聚落主人亲手做成过一次的工序。
 *
 * <p>户外四个职业靠本模块自己观察玩家的动作：捡散石、割草、挖黏土算采集；收成熟的作物算农夫；
 * 砍原木算樵夫；挖开烧成的炭堆算烧炭工。出窑和浇铸是把物品直接放进背包，没有事件可看，
 * 所以陶工和冶工用文明等级作粗门槛（等级 1 = 烧出过陶器，等级 2 = 浇出过铜工具），
 * 冶工另外要一张玩家自己录下的配料单。记录跟玩家走，存在主世界的 {@link SettlementData} 里。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class Mastery {
    public static boolean has(ServerLevel level, UUID player, String process) {
        return SettlementData.get(level.getServer().overworld()).hasMastered(player, process);
    }

    /** 记下这个玩家做成过某道工序。别的模块的职业也可以用它。 */
    public static boolean grant(ServerLevel level, UUID player, String process) {
        return SettlementData.get(level.getServer().overworld()).master(player, process);
    }

    /** 记给 pos 周围 radius 格内的每个真实玩家（设备自己完成的工序，如出窑）。 */
    public static void grantNear(ServerLevel level, net.minecraft.core.BlockPos pos, double radius, String process) {
        for (net.minecraft.server.level.ServerPlayer player : level.players()) {
            if (!(player instanceof net.neoforged.neoforge.common.util.FakePlayer)
                    && player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= radius * radius) {
                grant(level, player.getUUID(), process);
            }
        }
    }

    /**
     * 看一遍这个玩家的背包：哪个职业的凭据物（{@link Profession#proof}）在里面，就记他做成过那道工序。
     * 平时每两秒对每个在线玩家调一次；测试直接调用。
     */
    public static void scan(ServerLevel level, net.minecraft.world.entity.player.Player player) {
        for (Profession profession : Professions.all()) {
            if (has(level, player.getUUID(), profession.id())) continue;
            var inventory = com.trtr.haulage.Carried.of(player);
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                net.minecraft.world.item.ItemStack stack = inventory.getItem(slot);
                if (!stack.isEmpty() && profession.proof(stack)) {
                    grant(level, player.getUUID(), profession.id());
                    break;
                }
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player
                && !(player instanceof net.neoforged.neoforge.common.util.FakePlayer)
                && player.tickCount % 40 == 0) {
            scan(player.serverLevel(), player);
        }
    }

    /** 陶窑里一格物品烧成的那一刻（KilnRecipes 的监听）：旁边的玩家算烧过陶。 */
    static void onFired(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
            net.minecraft.world.item.ItemStack before, net.minecraft.world.item.ItemStack after) {
        if (level instanceof ServerLevel server) grantNear(server, pos, 16, Professions.POTTER.id());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) return;
        BlockState state = event.getState();
        UUID player = event.getPlayer().getUUID();
        if (Hands.isBorrowed(event.getPlayer())) return; // a settler's own digging teaches nobody
        if (state.is(SettlerModule.GATHERABLE) || state.is(SettlerModule.FIBRE_PLANTS)) {
            grant(level, player, Professions.GATHERER.id());
        } else if (state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state)) {
            grant(level, player, Professions.FARMER.id());
        } else if (state.is(BlockTags.LOGS)) {
            grant(level, player, Professions.WOODCUTTER.id());
        } else if (state.is(TRTRBlocks.CHARCOAL_HEAP.get())) {
            grant(level, player, Professions.CHARCOAL_BURNER.id());
        } else if (com.trtr.rockbreak.RockBreak.isNaturalRock(state) || com.trtr.rockbreak.RockBreak.isOre(state)) {
            grant(level, player, Professions.MINER.id());
        }
    }

    private Mastery() {}
}
