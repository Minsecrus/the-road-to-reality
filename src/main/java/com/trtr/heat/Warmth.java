package com.trtr.heat;

import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.multiblock.FurnaceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** 热炉子边上有多暖和：挨着炉子、挨着它的烟囱晾东西，比风吹快得多。把架子围着窑和烟囱摆一圈，就是一间余热烘房。 */
public final class Warmth {
    /** 窑边的热气约六七十度：同样的水汽，饱和差是平常的二十来倍。 */
    private static final double BESIDE = 20;
    private static final double HOT_K = 500;
    /** 一组暖气片散到这么多，旁边的空气才有六七十度。 */
    private static final double DRIES_W = 2000;

    /** 旁边的热炉子、热烟囱给晾着的东西添多少，单位同 {@link com.trtr.fluid.Atmosphere#dryingPower}；没有是 0。 */
    public static double dryingBeside(Level level, BlockPos pos) {
        // A radiator beside the rack or under it: the same warm air, off waste steam.
        for (Direction side : Direction.values()) {
            if (side != Direction.UP && level.isLoaded(pos.relative(side)) && level.getBlockEntity(pos.relative(side)) instanceof SteamDevices.Radiator radiator && radiator.watts() > DRIES_W) return BESIDE;
        }
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos at = pos.relative(side);
            if (!level.isLoaded(at)) continue;
            BlockState state = level.getBlockState(at);
            while (state.is(KilnBlockEntity.CHIMNEY)) state = level.getBlockState(at = at.below());
            if (level.getBlockEntity(at) instanceof FurnaceBlockEntity furnace && furnace.furnace().exhaustK() > HOT_K) return BESIDE;
        }
        return 0;
    }

    private Warmth() {}
}
