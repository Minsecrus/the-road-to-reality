package com.trtr.fit;

import java.util.function.Predicate;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * 会坏的东西自己说该修什么（docs/018 磨损与检修）。检修牌、维修工、提示都只问 {@link #due}，不替机器判断：冒烟可能是缺油，
 * 可能是歪了，也可能是瓦旷了，换错了白换。
 *
 * <p>一次只说一步，最急的那一步。做完再问，就是下一步：换了瓦，接着说该上油；没有了返回 null。
 */
public interface Serviced {
    /** 此刻最该做的一步；好好的返回 null。 */
    @Nullable
    Repair due();

    /** 有多急。 */
    enum Urgency {
        /** 贴着听棒、凑近了看才发觉：等下回停机一起做。 */
        SOON,
        /** 站在旁边就看得见、听得见，再拖就坏。 */
        BAD,
        /** 已经停了。 */
        STOPPED
    }

    /** 动手之前要先把它怎样。 */
    enum First {
        NOTHING,
        /** 停下来。 */
        STOP,
        /** 放空。 */
        DRAIN
    }

    /** 动手：要的东西在 hands 的主手里，走和玩家右键一样的那段代码。做成了返回 true。 */
    @FunctionalInterface
    interface Work {
        boolean by(Player hands);
    }

    /**
     * 一步活。
     *
     * @param sign   看得见听得见的是什么样
     * @param job    该做什么
     * @param part   要什么；什么也不要的（找正、敲一敲）没有东西合它
     * @param sample 那样东西的样子，挂出来要的时候给人看；什么也不要的是空的
     * @param count  要几件
     */
    record Repair(Component sign, Component job, Urgency urgency, First first, Predicate<ItemStack> part, ItemStack sample, int count, Work work) {
        /** 语言键 repair.trtr.sign.&lt;sign&gt; 和 repair.trtr.job.&lt;job&gt;。 */
        public static Repair of(String sign, String job, Urgency urgency, First first, Predicate<ItemStack> part, ItemStack sample, int count, Work work) {
            return new Repair(Component.translatable("repair.trtr.sign." + sign), Component.translatable("repair.trtr.job." + job), urgency, first, part, sample, count, work);
        }

        /** 空着手就能做的。 */
        public static Repair bare(String sign, String job, Urgency urgency, First first, Work work) {
            return of(sign, job, urgency, first, stack -> false, ItemStack.EMPTY, 0, work);
        }
    }

    /** 两步里急的那一步；一样急的先做 a。 */
    @Nullable
    static Repair worse(@Nullable Repair a, @Nullable Repair b) {
        return a == null ? b : b == null || a.urgency().compareTo(b.urgency()) >= 0 ? a : b;
    }

    /** 哪台机器该修、修什么、要什么，都问这一个方法；不会坏的、好好的返回 null。 */
    @Nullable
    static Repair due(@Nullable BlockEntity machine) {
        return machine instanceof Serviced serviced && !machine.isRemoved() ? serviced.due() : null;
    }
}
