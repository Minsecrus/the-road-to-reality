package com.trtr.fluid;

import com.trtr.chem.Solution;
import com.trtr.process.PipeFlow;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 串在管路中间、让液体穿过去的设备（换热盘管、暖气片、砂滤器、软化器）。它自己不存液体，泵的水头穿得过去，
 * 所以一圈管子上可以串好几个，也可以分成几路并着。先存下来再放的设备（罐、塔、锅炉）不是它，那是 {@link LiquidPort}。
 *
 * <p>方块实体实现这个接口，方块实现 {@link Housing}，说管子接在哪两面。
 */
public interface InlineDevice {
    /** 里面的通道有多粗多滑。 */
    PipeFlow.Bore bore();

    /** 水头损失相当于这么多米同样粗的直管。堵死了返回无穷大。每秒都问，越堵越大的照实报。 */
    double metres();

    /**
     * 这一秒过去的液体出来是什么样：温度、成分可以变，体积不变。**只算，不改自己**：去处可能不收，那样就要重来。
     * 一路上有几个设备，后面的拿到的是前面的出来的样子。
     */
    Solution through(Solution liquid);

    /** 真的过去了：before 进来，after 出去。热、垢、泥的账在这里记。没有液体过的那一秒不叫它。 */
    default void passed(Solution before, Solution after) {}

    /** 装着串联设备的方块。 */
    interface Housing {
        /** 管子接不接得上 side 这一面。一个方块只有相对的或者拐弯的两面接得上。 */
        boolean opens(BlockState state, Direction side);
    }
}
