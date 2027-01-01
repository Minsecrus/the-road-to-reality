package com.trtr.process;

import java.util.Map;

import com.trtr.chem.Mixture;
import com.trtr.chem.Portions;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;

/**
 * 物品容器里的溶液记到多细（docs/027 组件 trtr:fluid）：水 0.01 mB、温度 0.1 K，物质的量和别的物品一样细（{@link Portions#QUANTUM}）。
 *
 * <p>各项分别四舍五入会让记下来的体积比舀起来的多一点。
 * 满满一桶 1000 mB 的浆液于是记成 1000.02 mB，倒进同样 1000 mB 的空滤布架倒不完，桶里剩下 0.02 mB，
 * 下一次右键成了"倒回去"而不是"舀"。所以多出来的体积从水里扣掉：记下来的体积不超过舀起来的。
 */
public final class ContainerRounding {
    public static final double WATER_STEP_MB = 0.01;
    /** 剩下不到这么多水、溶质也不到这么多的，只够沾湿容器壁，算空的。 */
    public static final double EMPTY_BELOW_MB = 0.5, EMPTY_BELOW_MOL = 0.001;

    private static Mixture rounded(Mixture mixture, double temperatureK) {
        Mixture result = Mixture.empty(temperatureK);
        for (Map.Entry<Substance, Double> entry : mixture.asMap().entrySet()) {
            result = result.plus(entry.getKey(), Portions.rounded(entry.getValue()));
        }
        return result;
    }

    /** 这份溶液写进物品组件后是什么：各项取整，体积不超过原来的。 */
    public static Solution stored(Solution solution) {
        double temperature = Math.round(solution.temperatureK() * 10.0) / 10.0;
        Mixture solutes = rounded(solution.solutes(), temperature);
        Mixture suspended = rounded(solution.suspended(), temperature);
        double water = Math.round(solution.waterMb() / WATER_STEP_MB) * WATER_STEP_MB;
        Solution stored = Solution.of(water, solutes, suspended, temperature);
        double excess = stored.volumeMb() - solution.volumeMb();
        if (excess > 1e-9 && water > 0) {
            water = Math.max(0, Math.floor((water - excess) / WATER_STEP_MB + 1e-6) * WATER_STEP_MB);
            stored = Solution.of(water, solutes, suspended, temperature);
        }
        return stored;
    }

    /** 倒剩下的这点东西还算不算有内容。 */
    public static boolean empty(Solution solution) {
        Solution stored = stored(solution);
        return stored.volumeMb() < EMPTY_BELOW_MB && stored.solutes().totalMoles() < EMPTY_BELOW_MOL;
    }

    private ContainerRounding() {}
}
