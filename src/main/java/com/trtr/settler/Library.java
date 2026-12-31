package com.trtr.settler;

import com.trtr.network.NetworkType;
import com.trtr.process.ScribeRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * 一张讲台四周的书架（{@link ScribeRules#REACH} 格以内）。算不算书架、一架顶几架，问的是原版附魔台问的那个数，
 * 别的模组的书架照样算；中间隔着东西不要紧，这是一间书房，不是一圈法阵。
 *
 * @param shelves 几架书
 * @param whole 四周的区块都在运转，数全了。有一块停着就别去看它，也别凭数出来的几架下结论
 */
public record Library(int shelves, boolean whole) {
    public static Library around(ServerLevel level, BlockPos desk) {
        float power = 0;
        boolean whole = true;
        for (BlockPos pos : BlockPos.betweenClosed(desk.offset(-ScribeRules.REACH, -ScribeRules.REACH_DOWN, -ScribeRules.REACH),
                desk.offset(ScribeRules.REACH, ScribeRules.REACH_UP, ScribeRules.REACH))) {
            if (!NetworkType.awake(level, pos)) whole = false;
            else power += level.getBlockState(pos).getEnchantPowerBonus(level, pos);
        }
        return new Library((int) power, whole);
    }

    /** 四周随便一架书：写字的时候字从那儿飞过来。没挑着返回 null。 */
    @org.jetbrains.annotations.Nullable
    static BlockPos anyShelf(ServerLevel level, BlockPos desk) {
        for (int tries = 0; tries < 24; tries++) {
            BlockPos pos = desk.offset(level.random.nextInt(2 * ScribeRules.REACH + 1) - ScribeRules.REACH,
                    level.random.nextInt(ScribeRules.REACH_DOWN + ScribeRules.REACH_UP + 1) - ScribeRules.REACH_DOWN,
                    level.random.nextInt(2 * ScribeRules.REACH + 1) - ScribeRules.REACH);
            if (NetworkType.awake(level, pos) && level.getBlockState(pos).getEnchantPowerBonus(level, pos) > 0) return pos;
        }
        return null;
    }
}
