package com.trtr.control;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.trtr.furnacegear.DamperBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** 某处那个方块的开度（{@link Throttled}）。 */
public final class Throttles {
    /** 这里有没有能拨的；没有返回 null。 */
    @FunctionalInterface
    public interface Finder {
        @Nullable
        Throttled find(Level level, BlockPos pos);
    }

    private static final List<Finder> FINDERS = new CopyOnWriteArrayList<>();

    /** 扩展点：没有方块实体、开度记在方块状态里的。 */
    public static void register(Finder finder) {
        FINDERS.add(finder);
    }

    static {
        register((level, pos) -> level.getBlockState(pos).getBlock() instanceof DamperBlock ? new Damper(level, pos) : null);
    }

    @Nullable
    public static Throttled at(Level level, BlockPos pos) {
        if (!level.isLoaded(pos)) return null;
        if (level.getBlockEntity(pos) instanceof Throttled throttled) return throttled;
        for (Finder finder : FINDERS) {
            Throttled found = finder.find(level, pos);
            if (found != null) return found;
        }
        return null;
    }

    /** 风门的闸板只有几个挂钩位，停在最近的一个上。 */
    private record Damper(Level level, BlockPos pos) implements Throttled {
        @Override
        public double opening() {
            return (double) level.getBlockState(pos).getValue(DamperBlock.SETTING) / DamperBlock.WIDE_OPEN;
        }

        @Override
        public void setOpening(double opening) {
            DamperBlock.set(level, pos, (int) Math.round(opening * DamperBlock.WIDE_OPEN));
        }
    }

    private Throttles() {}
}
