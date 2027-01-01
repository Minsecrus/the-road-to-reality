package com.trtr.fluid;

import com.trtr.chem.Solution;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * 液路上的一个端点（docs/027「管道、泵、阀」）：管道把液体送进它、从它那里取走。
 * 容器（{@link VesselBlockEntity}）是最普通的一种；别的模块的设备（铅室、碳化塔、洗涤塔、锅炉……）
 * 让自己的方块实体实现它，就能接管、槽、阀和泵，规则与容器之间的流动完全相同：
 * 自流只往低处，落差大、管子粗短就流得快；经过运转的泵不论高低（{@link FluidTransport}）。
 *
 * <p>进液：{@link #freeMb} 报还收得下多少，{@link #fill} 收下并返回实际收下的体积（不认的液体返回 0，
 * 这一秒就换下一个去处）。出液：{@link #outflowMb} 报这一秒愿意放出多少——工艺设备只放做好了的液体，
 * 没做好返回 0；要往外送的设备每秒在自己的步进里调一次 {@link FluidTransport#push}。只进不出的设备不用管出液的三个方法。
 */
public interface LiquidPort {
    /** 方块实体自带。 */
    Level getLevel();

    /** 方块实体自带。 */
    BlockPos getBlockPos();

    /** 还收得下的体积 mB。 */
    double freeMb();

    /** 收下一份液体，返回实际收下的体积 mB；调用者从来源里扣掉同样的体积。 */
    double fill(Solution incoming);

    /** 这一秒可以沿管道放出去的体积 mB。 */
    default double outflowMb() {
        return 0;
    }

    /** 里面的液面有多高（方块坐标的 y）：自流的劲从这里来。默认当作满的。 */
    default double headY() {
        return getBlockPos().getY() + (feedsLevel() ? 2 : 1);
    }

    /** 进水口有多高：管里的水头低于它就流不进来。默认从顶上进。 */
    default double inletY() {
        return getBlockPos().getY() + 1;
    }

    /** 自己带泵的设备（卤水井）：送得到与出口同高的去处；再高仍要管道泵。其余的只往低处流。 */
    default boolean feedsLevel() {
        return false;
    }

    /** 将要放出的那一份（不改变内容）。 */
    default Solution peek(double milliBuckets) {
        return Solution.EMPTY;
    }

    /** 放出至多 mB 的一份。 */
    default Solution drain(double milliBuckets) {
        return Solution.EMPTY;
    }

    /**
     * 架在容器正上方的设备（电解槽）对下面那只容器的出液说了算：返回 true 时容器这一秒不往管道里放液。
     * 进液不受影响。
     */
    interface Gate {
        boolean holdsLiquor(VesselBlockEntity vessel);
    }
}
