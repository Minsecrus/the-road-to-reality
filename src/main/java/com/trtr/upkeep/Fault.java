package com.trtr.upkeep;

import java.util.List;
import java.util.function.Predicate;

import com.trtr.settler.SettlerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 一台机器、一辆车上的一处毛病：在哪儿，是什么，看得见听得见的是什么样，要用什么修。
 *
 * @param urgency 大的先修：转不了的 3，冒烟、咯噔响的 2，快不行了的 1
 * @param spares  备件、料和工具，一样都不能少；工具用完还回仓库
 * @param stop    修之前先得停下来
 * @param ticks   修多久，按世界的钟：一小时一千刻
 * @param repair  null 是维修工修不了，只写在牌子上给主人看
 */
public record Fault(BlockPos at, Component machine, Component sign, int urgency, List<Spare> spares, boolean stop, int ticks, @Nullable Repair repair) {
    /** @param sample 仓里没有时挂出来要的样子 */
    public record Spare(Predicate<ItemStack> part, ItemStack sample, int count) {}

    /** 动手修：料在 worker 身上，走和玩家一样的那段代码。 */
    @FunctionalInterface
    public interface Repair {
        void fix(ServerLevel level, SettlerEntity worker);
    }
}
