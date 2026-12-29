package com.trtr.block;

import net.minecraft.world.level.block.Block;

/**
 * 模型没有把立方体铺满的方块的环境光遮蔽（docs/033 缺陷）。
 * 原版按“碰撞箱是不是整块”决定方块对邻面环境光的贡献：碰撞箱是整块、模型却是罐、架、机器的方块，
 * 会在周围的地面和墙上压出一圈整块方块才有的暗影。这类方块在自己的 {@code getShadeBrightness} 里返回 {@link #SHADE}。
 * 哪些方块属于这一类由客户端自检（docs/032，open_model_lit_as_full_cube）查出来。
 */
public final class OpenModel {
    /** 不遮蔽邻面的环境光，与原版玻璃、栅栏这类非整块方块相同。 */
    public static final float SHADE = 1.0F;

    /** 没有自己的类的方块（冷凝器的管排架）用这个。 */
    public static Block plain(Block.Properties properties) {
        return new Block(properties) {
            @Override
            protected float getShadeBrightness(net.minecraft.world.level.block.state.BlockState state,
                    net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) {
                return SHADE;
            }
        };
    }

    private OpenModel() {}
}
