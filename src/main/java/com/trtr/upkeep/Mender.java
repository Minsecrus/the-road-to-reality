package com.trtr.upkeep;

import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** 动手修的人。每一下都是拿着东西右键，走的是玩家自己动手的那段代码，所以机器不用给工人另写一套修法。 */
public interface Mender {
    /**
     * 拿着合 held 的那样东西（null 是空手），对 at 这一格的 face 面右键一下；offhand 不是 null 时另一只手拿着合它的。
     * 身上没有、那边没理会，返回 false。
     */
    boolean click(BlockPos at, Direction face, @Nullable Predicate<ItemStack> held, @Nullable Predicate<ItemStack> offhand, boolean sneaking);

    /** 对一辆车右键一下。 */
    boolean click(Entity vehicle, Predicate<ItemStack> held);

    default boolean click(BlockPos at, Predicate<ItemStack> held) {
        return click(at, Direction.UP, held, null, false);
    }

    /** 敲、锉到头也就这么多下；再不行就是做法不对，别没完没了。 */
    int MOST_STROKES = 40;

    /** 一下一下地来，到 done 为止。 */
    static void until(BooleanSupplier done, Runnable stroke) {
        for (int strokes = 0; strokes < MOST_STROKES && !done.getAsBoolean(); strokes++) stroke.run();
    }
}
