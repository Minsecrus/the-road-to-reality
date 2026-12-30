package com.trtr.geology;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.trtr.TRTR;
import com.trtr.process.Freshness;
import com.trtr.process.SoilRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * 沼铁矿可再生（docs/013、015：每个游戏年长回来）。沼泽水里的亚铁遇氧沉成褐铁矿，挖掉的结壳底下慢慢又结一层。
 * 挖掉一块天然的沼铁结壳就记下这一格，过一个游戏年（四季，{@value #YEAR_DAYS} 个游戏日）后，
 * 这一格要是还是泥、土或水底，并且贴着水，就长回一块沼铁矿。记录随世界存档（{@link GeologyData}）。
 * 玩家自己放下的沼铁矿再挖掉，同样会长回来：结壳长在哪里只看水，不看来历。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class BogIronRegrowth {
    /** 一个游戏年：四季。 */
    public static final int YEAR_DAYS = 4 * SoilRules.SEASON_DAYS;
    public static final long YEAR_TICKS = (long) YEAR_DAYS * Freshness.TICKS_PER_DAY;
    /** 多久看一遍记录。 */
    private static final int CHECK_TICKS = 200;

    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD
                && event.getState().is(GeologyModule.ORES.get(com.trtr.process.geo.OreType.BOG_IRON).get())) {
            mined(level, event.getPos());
        }
    }

    /** 记下一块挖掉的沼铁结壳。 */
    public static void mined(ServerLevel level, BlockPos pos) {
        GeologyData.get(level).addRegrowth(pos.immutable(), level.getGameTime() + YEAR_TICKS);
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD
                && level.getGameTime() % CHECK_TICKS == 0) {
            regrow(level);
        }
    }

    /** 到期的记录：已加载的格子长回来或作废；没加载的留着，下次加载后再看。返回长回来的块数。 */
    public static int regrow(ServerLevel level) {
        return regrow(level, level.getGameTime());
    }

    /** 同上，按给定的游戏刻算到期（测试用）。 */
    public static int regrow(ServerLevel level, long now) {
        GeologyData data = GeologyData.get(level);
        if (data.regrowth.isEmpty()) return 0;
        List<Long> done = new ArrayList<>();
        int grown = 0;
        for (Map.Entry<Long, Long> entry : data.regrowth.entrySet()) {
            if (entry.getValue() > now) continue;
            BlockPos pos = BlockPos.of(entry.getKey());
            if (!level.isLoaded(pos)) continue;
            done.add(entry.getKey());
            if (canRegrow(level, pos)) {
                level.setBlock(pos, GeologyModule.ORES.get(com.trtr.process.geo.OreType.BOG_IRON).get().defaultBlockState(), Block.UPDATE_ALL);
                grown++;
            }
        }
        if (!done.isEmpty()) {
            done.forEach(data.regrowth::remove);
            data.setDirty();
        }
        return grown;
    }

    /** 这一格还是沼泽底：泥、土、黏土或水（挖开的坑灌了水），并且四邻或上方有水。 */
    public static boolean canRegrow(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.is(Blocks.WATER)) return true;
        if (!state.is(Blocks.MUD) && !state.is(BlockTags.DIRT) && !state.is(Blocks.CLAY) && !state.isAir()) return false;
        for (Direction side : Direction.values()) {
            if (side != Direction.DOWN && level.getFluidState(pos.relative(side)).is(FluidTags.WATER)) return true;
        }
        return false;
    }

    private BogIronRegrowth() {}
}
