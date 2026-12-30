package com.trtr.settler;

import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 一种职业（docs/021 职业表）：一个建在现有方块接口上的小状态机。状态不记在工人身上，
 * 每次都从世界的样子重新判断下一步做什么（{@link #plan}），所以存档、换人、被打断都不会卡住。
 *
 * <p>别的模块继承它并调用 {@link Professions#register}。
 */
public abstract class Profession {
    /** 工人随身带到这么多件就先回仓库交货。 */
    protected static final int CARRY_LIMIT = 32;

    private final String id;
    private final int minLevel;

    protected Profession(String id, int minLevel) {
        this.id = id;
        this.minLevel = minLevel;
    }

    /**
     * 一步工作：走到 target，花 playerTicks（玩家做这个动作的用时，工人按效率折算）后执行 action。
     */
    public record Task(BlockPos target, int playerTicks, Runnable action) {}

    public final String id() {
        return id;
    }

    /** 指派这个职业所需的最低文明等级。 */
    public final int minLevel() {
        return minLevel;
    }

    public Component name() {
        return Component.translatable("profession.trtr." + id);
    }

    /** 这个方块是不是本职业的工位。 */
    public abstract boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state);

    /** 工位周围的工作半径（旗类职业用）。 */
    public int defaultRadius() {
        return 0;
    }

    /**
     * 聚落的主人是否亲手做成过这道工序（"带徒弟"）。默认看 {@link Mastery} 里的记录。
     */
    public boolean mastered(ServerLevel level, Settlement settlement) {
        return Mastery.has(level, settlement.owner(), id);
    }

    /**
     * "带徒弟"的凭据：主人背包里出现过这件东西，就算他亲手做成过这道工序（{@link Mastery} 每两秒看一次）。
     * 默认没有凭据物。
     */
    public boolean proof(ItemStack stack) {
        return false;
    }

    /** 下一步做什么；没事可做返回 null。 */
    @Nullable
    public abstract Task plan(SettlerEntity worker, ServerLevel level, BlockPos station);

    /** 工人离开这个工位时清理（默认不用）。 */
    public void release(SettlerEntity worker) {}

    // ---- 各职业共用的两步：回仓库交货、去仓库取料

    /** 把身上不属于 keep 的东西交进仓库；没有仓库或没有可交的返回 null。 */
    @Nullable
    protected static Task deposit(SettlerEntity worker, ServerLevel level, Predicate<ItemStack> keep) {
        Settlement settlement = worker.settlement();
        if (settlement == null || worker.carried(keep.negate()) == 0) return null;
        BlockPos flag = Store.nearestFlag(settlement, worker.blockPosition());
        return flag == null ? null : new Task(flag, 20, () -> worker.deposit(level, settlement, keep));
    }

    /** 从仓库取最多 count 件；仓库里没有返回 null。 */
    @Nullable
    protected static Task fetch(SettlerEntity worker, ServerLevel level, Predicate<ItemStack> filter, int count) {
        Settlement settlement = worker.settlement();
        if (settlement == null || count <= 0 || Store.count(level, settlement, filter) == 0) return null;
        BlockPos flag = Store.nearestFlag(settlement, worker.blockPosition());
        return flag == null ? null : new Task(flag, 20, () -> worker.fetch(level, settlement, filter, count));
    }
}
