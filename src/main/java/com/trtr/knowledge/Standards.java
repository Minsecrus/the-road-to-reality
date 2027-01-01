package com.trtr.knowledge;

import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.measure.Quantity;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 不用仪器也知道真值的东西，拿来对仪器的零点。正在化的冰是 273.15 K（1742 年 Celsius 定温标用的就是它；热电偶的冷端至今也泡在冰水里），
 * 清水的比重是 1。拿仪器量它们一次就是一次校准，不另设操作。
 */
final class Standards {
    private static final double ICE_K = 273.15;

    /** 这里有没有这种量的标准；没有返回 NaN。 */
    static double known(Level level, BlockPos pos, Quantity quantity) {
        return switch (quantity) {
            case TEMPERATURE -> melting(level, pos) ? ICE_K : Double.NaN;
            case DENSITY -> level.getBlockEntity(pos) instanceof VesselBlockEntity vessel
                    ? vessel.solution().waterMb() > 0 && vessel.solution().solutes().isEmpty() && vessel.solution().suspended().isEmpty() ? 1 : Double.NaN
                    : level.getFluidState(pos).is(FluidTags.WATER) && !com.trtr.water.Waters.salty(level, pos) ? 1 : Double.NaN;
            default -> Double.NaN;
        };
    }

    static boolean isIce(BlockState state) {
        return state.is(BlockTags.ICE) || state.is(BlockTags.SNOW) || state.is(Blocks.POWDER_SNOW);
    }

    /** 冰天雪地里的冰比冰点还冷，做不了标准；暖和的地方冰面上总有一层水，正好停在冰点。 */
    private static boolean melting(Level level, BlockPos pos) {
        return isIce(level.getBlockState(pos)) && Atmosphere.ambientK(level, pos) >= ICE_K;
    }

    /** 冰雪的温度。 */
    static double iceK(Level level, BlockPos pos) {
        return Math.min(ICE_K, Atmosphere.ambientK(level, pos));
    }

    private Standards() {}
}
