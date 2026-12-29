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

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.isCanceled() || !(event.getLevel() instanceof ServerLevel level)) return;
        BlockState state = event.getState();
        UUID player = event.getPlayer().getUUID();
        if (state.is(SettlerModule.GATHERABLE) || state.is(SettlerModule.FIBRE_PLANTS)) {
            grant(level, player, Professions.GATHERER.id());
        } else if (state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state)) {
            grant(level, player, Professions.FARMER.id());
        } else if (state.is(BlockTags.LOGS)) {
            grant(level, player, Professions.WOODCUTTER.id());
        } else if (state.is(TRTRBlocks.CHARCOAL_HEAP.get())) {
            grant(level, player, Professions.CHARCOAL_BURNER.id());
        }
    }

    private Mastery() {}
}
