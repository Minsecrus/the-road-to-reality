package com.trtr.cold;

import com.trtr.life.LifeModule;
import com.trtr.life.Perishables;
import com.trtr.process.Freshness;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 冷着的食物怎么记账。保质期按"制作日"算（{@link Freshness}），所以放冷不是让它变年轻，
 * 而是让过去的时间有一部分不算数：每冷一秒攒下 (1 − 1/倍数) 天的赊账，攒够整天就把制作日往后推一天。
 * 倍数由温度定（{@link com.trtr.process.Refrigeration#spoilageFactor}），冰窖就是这条标尺上 272 K 那一点。
 */
public final class ColdStorage {
    private static final String CREDIT = "trtrColdCredit";

    /** 把 seconds 秒的冷记在这只容器上。 */
    public static void chill(ServerLevel level, BlockEntity holder, Container container, double factor, double seconds) {
        if (factor <= 1 || seconds <= 0 || container.isEmpty()) {
            return;
        }
        var data = holder.getPersistentData();
        double credit = data.getDouble(CREDIT) + (1 - 1 / factor) * seconds * 20 / Freshness.TICKS_PER_DAY;
        int whole = (int) credit;
        if (whole > 0) {
            data.putDouble(CREDIT, credit - whole);
            advance(level, container, whole);
        } else {
            data.putDouble(CREDIT, credit);
        }
    }

    private static void advance(ServerLevel level, Container container, int days) {
        long today = Perishables.today(level);
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (Perishables.kind(stack) == null || !stack.has(LifeModule.MADE_DAY.get())) {
                continue;
            }
            long made = Perishables.madeDay(stack);
            if (made < today) stack.set(LifeModule.MADE_DAY.get(), Math.min(today, made + days));
        }
        container.setChanged();
    }

    private ColdStorage() {}
}
