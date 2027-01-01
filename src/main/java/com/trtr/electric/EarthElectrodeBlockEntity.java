package com.trtr.electric;

import com.trtr.network.ElectricSupply;
import com.trtr.process.Conductors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 接地极：一根包铜的钢棒打进地里。网上有一根，这张网就算接了地，各台机器的铁壳顺着线里那根地线都连到它上面：
 * 绝缘漏了，电走地线回去，不从人身上过，也才量得出漏了多少、让漏电继电器动得起来。
 *
 * <p>管不管用看土：湿黏土里一根就够，干沙、岩石上几十根也不行。多打几根，并起来就小。
 */
public class EarthElectrodeBlockEntity extends ElectricBlockEntity {
    public enum Kind { EARTH_ELECTRODE }

    /** 土会干会湿，隔这么多刻重新看一眼。 */
    private static final int LOOK_TICKS = 100;
    /** 棒子穿过几格土。 */
    private static final int DEPTH = 2;

    private double ohms = Double.NaN;
    private long lookedAt;

    public EarthElectrodeBlockEntity(BlockPos pos, BlockState state) {
        super(ElectricModule.EARTH_ELECTRODE_ENTITY.get(), pos, state);
    }

    @Override
    public boolean accepts(ElectricSupply supply) {
        return true;
    }

    @Override
    public double earthOhms() {
        if (level == null) return Double.POSITIVE_INFINITY;
        long now = level.getGameTime();
        if (Double.isNaN(ohms) || now - lookedAt >= LOOK_TICKS || now < lookedAt) {
            lookedAt = now;
            double siemens = 0;
            for (int depth = 1; depth <= DEPTH; depth++) siemens += Conductors.rodSiemens(ohmMetres(level, worldPosition.below(depth)), 1.0 / DEPTH);
            ohms = siemens <= 0 ? Double.POSITIVE_INFINITY : 1 / siemens;
        }
        return ohms;
    }

    /**
     * 这一格土的电阻率，Ω·m。电在土里靠水里的盐走，所以先看是什么土，再看湿不湿。
     * 数取 IEEE 142 和各家接地手册里的常见值：黏土、烂泥几十，壤土一百上下，沙和砾石上千，岩石几千。
     */
    static double ohmMetres(Level level, BlockPos pos) {
        if (!level.isLoaded(pos)) return 100;
        BlockState state = level.getBlockState(pos);
        if (state.getFluidState().is(FluidTags.WATER)) return 30;
        if (state.isAir()) return Double.POSITIVE_INFINITY;
        double dry = state.is(Blocks.CLAY) || state.is(Blocks.MUD) || state.is(Blocks.MUDDY_MANGROVE_ROOTS) ? 40
                : state.is(BlockTags.DIRT) || state.is(Blocks.FARMLAND) || state.is(Blocks.DIRT_PATH) ? 100
                : state.is(BlockTags.SAND) || state.is(Blocks.GRAVEL) ? 1000 : 3000;
        return dry * (wet(level, pos) ? 0.3 : 1);
    }

    private static boolean wet(Level level, BlockPos pos) {
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            if (level.isLoaded(next) && level.getFluidState(next).is(FluidTags.WATER)) return true;
        }
        return level.isRaining() && level.isRainingAt(pos.above(2));
    }

    @Override
    public Component status() {
        return Component.translatable("message.trtr.earth." + (earthOhms() < 10 ? "good" : earthOhms() < 100 ? "fair" : "poor"));
    }
}
