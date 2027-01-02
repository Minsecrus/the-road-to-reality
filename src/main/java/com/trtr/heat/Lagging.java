package com.trtr.heat;

import com.trtr.TRTR;
import com.trtr.cold.ColdRooms;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 保温：炉子、缸、罐外面贴一层不传热的东西，那一面就几乎不散热。热的地方用烧出来满是气孔的保温砖；
 * 冷库那种夹着炭末的木板怕烧，只管得了温水以下。
 */
public final class Lagging {
    /** 烧得起的保温层。 */
    public static final TagKey<Block> HOT = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "heat/lagging"));
    /** 贴着保温层的一面还散几成：轻质保温砖的导热系数 0.15～0.3 W/(m·K)，一层砖厚，只有光壁的一成上下。 */
    private static final double LEFT = 0.1;
    /** 木板夹炭末贴在比这更热的东西上就焦了。 */
    private static final double CHARS_K = 420;

    /** 里面 kelvin 度的一格设备，壁上散的热还剩几成。 */
    public static double bare(Level level, BlockPos pos, double kelvin) {
        double open = 0;
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            if (!level.isLoaded(next)) { // never pull a chunk in just to feel its wall
                open++;
                continue;
            }
            BlockState state = level.getBlockState(next);
            open += state.is(HOT) || kelvin < CHARS_K && state.is(ColdRooms.INSULATION) ? LEFT : 1;
        }
        return open / Direction.values().length;
    }

    /** 六面里贴着保温层的有几成。 */
    public static double share(Level level, BlockPos pos, double kelvin) {
        return (1 - bare(level, pos, kelvin)) / (1 - LEFT);
    }

    private Lagging() {}
}
