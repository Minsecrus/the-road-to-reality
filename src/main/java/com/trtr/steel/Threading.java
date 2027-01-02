package com.trtr.steel;

import java.util.List;

import com.trtr.fit.Parts;
import com.trtr.process.Threads;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;

/** 丝锥板牙、丝扣管、气管、阀门上记着的螺纹（{@link Threads}）。 */
public final class Threading {
    /** 螺纹接口承得住多少格水头：十六个大气压，焊接钢管按公称压力 1.6 兆帕算。 */
    public static final int MAX_HEAD = 160;

    public static List<Integer> threads(ItemStack stack) {
        return stack.getOrDefault(SteelModule.THREAD.get(), List.of());
    }

    public static ItemStack with(ItemStack stack, List<Integer> threads) {
        stack.set(SteelModule.THREAD.get(), List.copyOf(threads));
        return stack;
    }

    /** 车床照自己那根丝杠车出来的丝锥板牙。 */
    public static void mark(ItemStack taps, ItemStack screw) {
        var size = Parts.size(screw);
        with(taps, List.of(Threads.cut(size.form(), Math.round(size.spare()) * 1000 + Math.round(size.form()))));
    }

    private static List<Integer> at(BlockGetter level, BlockPos pos) {
        net.minecraft.world.level.block.entity.BlockEntity fitting = level.getBlockState(pos).hasBlockEntity() ? level.getBlockEntity(pos) : null;
        return fitting == null ? List.of() : fitting.components().getOrDefault(SteelModule.THREAD.get(), List.of());
    }

    /** 这一格的接口车了螺纹。 */
    public static boolean threaded(BlockGetter level, BlockPos pos) {
        return !at(level, pos).isEmpty();
    }

    /** 这两格管路拧不拧得到一起；有一头没车螺纹的（法兰、承插口，旧存档里的管子）总接得上。水和气走到接不上的地方就过不去。 */
    public static boolean joined(BlockGetter level, BlockPos one, BlockPos other) {
        return Threads.mate(at(level, one), at(level, other));
    }

    private Threading() {}
}
