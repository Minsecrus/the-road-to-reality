package com.trtr.steel;

import java.util.List;

import com.trtr.fit.Parts;
import com.trtr.process.Threads;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;

/** 丝锥板牙、丝扣管上记着的螺纹（{@link Threads}）。 */
public final class Threading {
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
        return level.getBlockEntity(pos) instanceof ScrewedPipeBlockEntity pipe ? pipe.components().getOrDefault(SteelModule.THREAD.get(), List.of()) : List.of();
    }

    /** 这两格管路拧不拧得到一起；有一头不是丝扣管的总接得上。液体走到接不上的地方就过不去。 */
    public static boolean joined(BlockGetter level, BlockPos one, BlockPos other) {
        return Threads.mate(at(level, one), at(level, other));
    }

    private Threading() {}
}
