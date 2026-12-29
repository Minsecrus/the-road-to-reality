package com.trtr.civ;

import com.trtr.process.CivLedger;
import net.minecraft.world.item.ItemStack;

/** "这件东西此刻能不能出现在世界里"的统一判据：战利品过滤和生物装备掉落共用。 */
public final class BannedLoot {
    /**
     * @param civLevel 世界的文明等级（{@link Civilization#level(net.minecraft.server.level.ServerLevel)}）
     */
    public static boolean isBanned(ItemStack stack, int civLevel) {
        if (stack.isEmpty()) {
            return false;
        }
        if (stack.is(CivModule.BANNED_ALWAYS)) {
            return true;
        }
        for (int until = CivLedger.MAX_LEVEL; until >= 1; until--) {
            if (!CivLedger.stillBanned(civLevel, until)) {
                break;
            }
            if (stack.is(CivModule.bannedUntil(until))) {
                return true;
            }
        }
        return false;
    }

    private BannedLoot() {}
}
