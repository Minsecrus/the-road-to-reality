package com.trtr.steel;

import java.util.List;

import com.trtr.chem.Mixture;
import com.trtr.synthesis.LadleBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/** 出钢：炉口边上有钢包就先装进包里。 */
public final class Tapping {
    /** 把钢水倒进 places 里的第一只钢包，返回没地方去的那部分。 */
    public static Mixture into(Level level, List<BlockPos> places, Mixture steel, double temperatureK) {
        for (BlockPos pos : places) {
            if (steel.isEmpty() || !level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof LadleBlockEntity ladle)) continue;
            double total = steel.totalMoles(), taken = ladle.pour(steel, temperatureK);
            return taken >= total - 1e-6 ? Mixture.empty(temperatureK) : steel.scaled(1 - taken / total);
        }
        return steel;
    }

    private Tapping() {}
}
