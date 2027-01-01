package com.trtr.civ;

import com.trtr.TRTR;
import com.trtr.chem.Element;
import com.trtr.chem.MaterialProperties;
import com.trtr.component.Compositions;
import com.trtr.haulage.Carried;
import com.trtr.process.CivLedger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * 前三个里程碑的触发（docs/021 一）。判据和原版进度的"背包里有某物"一样：
 * 陶窑出窑、坩埚浇铸、组装都是把东西直接放进玩家背包，没有可监听的事件，所以每秒看一次背包；
 * 合成出来的另外在合成事件里立刻判。等级到 3 之后不再扫描。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class CivTriggers {
    /** 本模块能自动判定的最高里程碑。 */
    public static final Milestone HIGHEST_WIRED = Milestone.BRONZE;
    private static final int SCAN_INTERVAL = 20;

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && (player.tickCount + player.getId()) % SCAN_INTERVAL == 0) {
            scan(player);
        }
    }

    @SubscribeEvent
    public static void onCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Milestone proven = proves(event.getCrafting());
            if (proven != null) {
                Civilization.reach(player, proven);
            }
        }
    }

    /**
     * 看一遍背包，达成其中物品能证明的最高里程碑。
     *
     * @return 等级是否因此升高
     */
    public static boolean scan(ServerPlayer player) {
        if (player.isSpectator() || Civilization.level(player) >= HIGHEST_WIRED.level()) {
            return false;
        }
        Milestone best = null;
        Container inventory = Carried.of(player);
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            Milestone proven = proves(inventory.getItem(slot));
            if (proven != null && (best == null || proven.level() > best.level())) {
                best = proven;
            }
        }
        return best != null && Civilization.reach(player, best);
    }

    /** 这件物品能证明的最高里程碑；什么也证明不了返回 null。 */
    @Nullable
    public static Milestone proves(ItemStack stack) {
        if (stack.isEmpty()) {
            return null;
        }
        if (stack.is(CivModule.BRONZE_CASTINGS)
                && CivLedger.countsAsBronze(MaterialProperties.weightPercent(Compositions.of(stack), Element.SN))) {
            return Milestone.BRONZE;
        }
        if (stack.is(CivModule.COPPER_TOOLS)) {
            return Milestone.COPPER_TOOL;
        }
        if (stack.is(CivModule.FIRED_POTTERY)) {
            return Milestone.FIRED_POTTERY;
        }
        return null;
    }

    private CivTriggers() {}
}
