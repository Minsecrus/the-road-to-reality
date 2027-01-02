package com.trtr.upkeep;

import java.util.List;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/**
 * 一处毛病：在哪儿，看得见听得见的是什么样，该做什么，要用什么，怎么做。
 *
 * <p>毛病一次只说一处，那一处要的东西一次说全。修好一处，别处的样子就变了（上了油就不冒烟，换了瓦才知道紧不紧），所以修完再问；
 * 可是停机之前就得知道备件、工具、油都齐了，不能拆开了才发现没有油，让机器干着开回去。
 *
 * @param kind    什么毛病，语言键 {@code sign.trtr.<kind>}
 * @param job     该做什么，语言键 {@code job.trtr.<job>}
 * @param first   动手之前还差的那一步；已经停了、空了的是 {@link First#NOTHING}
 * @param spares  备件、料和工具，一样都不能少；工具用完还回仓库
 * @param ticks   修多久，按世界的钟：一小时一千刻
 * @param repair  null 是别人修不了，只写给主人看
 */
public record Fault(BlockPos at, Component machine, String kind, String job, Urgency urgency, First first, List<Spare> spares, int ticks, @Nullable Repair repair) {
    /** 有多急。 */
    public enum Urgency {
        /** 贴着听棒、凑近了看才发觉：先备好料，等下回停机一起做。 */
        SOON,
        /** 站在旁边就看得见、听得见，再拖就坏。 */
        BAD,
        /** 已经停了。 */
        STOPPED
    }

    public enum First {
        NOTHING,
        /** 让轴停下来，让火熄掉。 */
        STOP,
        /** 放空，出完料。 */
        DRAIN
    }

    /** @param sample 仓里没有时挂出来要的样子 */
    public record Spare(Predicate<ItemStack> part, ItemStack sample, int count) {}

    /** 动手：一下一下右键，和玩家自己修是同一段代码。 */
    @FunctionalInterface
    public interface Repair {
        void by(Mender who);
    }

    public static Fault of(BlockEntity machine, String kind, String job, Urgency urgency, First first, int ticks, List<Spare> spares, @Nullable Repair repair) {
        return new Fault(machine.getBlockPos(), machine.getBlockState().getBlock().getName(), kind, job, urgency, first, spares, ticks, repair);
    }

    public static Fault of(Entity vehicle, String kind, String job, Urgency urgency, First first, int ticks, List<Spare> spares, @Nullable Repair repair) {
        return new Fault(vehicle.blockPosition(), vehicle.getDisplayName(), kind, job, urgency, first, spares, ticks, repair);
    }

    /** 看得见听得见的是什么样。 */
    public Component sign() {
        return Component.translatable("sign.trtr." + kind);
    }

    /** 该做什么。 */
    public Component task() {
        return Component.translatable("job.trtr." + job);
    }

    /** 转得好好的，不值得为它专门停一次机。 */
    public boolean waits() {
        return urgency == Urgency.SOON && first != First.NOTHING;
    }
}
