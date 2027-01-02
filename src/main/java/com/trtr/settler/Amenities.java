package com.trtr.settler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.trtr.life.Provisions;
import com.trtr.process.SettlerRules;
import com.trtr.town.StandpipeBlockEntity;
import com.trtr.town.TownModule;
import com.trtr.water.Waters;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.levelgen.Heightmap;
import org.jetbrains.annotations.Nullable;

/** 居民每天要去的几个地方：打水的、睡觉的、看病的。扫一遍聚落记一分钟。 */
public final class Amenities {
    private static final int KEPT_TICKS = 1200;
    private static final int HEIGHT = 8;
    private static final Map<Settlement, Amenities> KNOWN = new WeakHashMap<>();

    /**
     * 一处打得到水的地方。
     *
     * @param at    人走到这儿
     * @param water 取的是哪一格水；公用水龙头的水在它自己肚子里，是 null
     */
    public record WaterPoint(BlockPos at, @Nullable BlockPos water) {
        /** 打 milliBuckets 水，返回打上来多少。seconds 是一次结多少秒的账：一桶一桶地打是这一秒的，补一整天的是一天的。 */
        double draw(ServerLevel level, double milliBuckets, double seconds) {
            if (!level.isLoaded(at)) return 0;
            if (water == null) return level.getBlockEntity(at) instanceof StandpipeBlockEntity tap ? tap.take(milliBuckets) : 0;
            return (seconds <= 1 ? Waters.draw(level, water, milliBuckets, at) : Waters.drawOver(level, water, milliBuckets, seconds, at)).waterMb();
        }

        boolean clean(ServerLevel level) {
            return water == null ? !(level.getBlockEntity(at) instanceof StandpipeBlockEntity tap) || tap.clean() : !Provisions.foul(level, water);
        }

        /** 此刻打得出一桶。 */
        boolean ready(ServerLevel level, double milliBuckets) {
            return level.isLoaded(at) && (water == null ? level.getBlockEntity(at) instanceof StandpipeBlockEntity tap && tap.volume() >= milliBuckets
                    : Waters.available(level, water, at) >= milliBuckets);
        }
    }

    private final long since;
    private final List<WaterPoint> water = new ArrayList<>();
    private final List<BlockPos> beds = new ArrayList<>();
    private final List<BlockPos> infirmaries = new ArrayList<>();

    private Amenities(long since) {
        this.since = since;
    }

    public List<WaterPoint> water() {
        return water;
    }

    public List<BlockPos> beds() {
        return beds;
    }

    public List<BlockPos> infirmaries() {
        return infirmaries;
    }

    public static Amenities of(ServerLevel level, Settlement settlement) {
        Amenities known = KNOWN.get(settlement);
        long now = level.getGameTime();
        if (known != null && now >= known.since && now - known.since < KEPT_TICKS) return known;
        Amenities found = survey(level, settlement, now);
        KNOWN.put(settlement, found);
        return found;
    }

    /** 下次用的时候重新看一遍：刚立了牌子、挖了井。 */
    public static void forget(Settlement settlement) {
        KNOWN.remove(settlement);
    }

    private static Amenities survey(ServerLevel level, Settlement settlement, long now) {
        Amenities found = new Amenities(now);
        BlockPos center = settlement.center(), brook = null;
        int radius = settlement.radius(), height = Math.min(radius, HEIGHT), open = 0;
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -height, -radius), center.offset(radius, height, radius))) {
            if (!level.isLoaded(pos)) continue;
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) continue;
            if (state.getBlock() instanceof BedBlock) {
                if (state.getValue(BedBlock.PART) == BedPart.HEAD && level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) > pos.getY() + 1) found.beds.add(pos.immutable());
            } else if (state.is(SettlerModule.WELL.get())) {
                // One that has run dry is still where they go: they stand there with empty pails.
                int depth = Facilities.wellDepth(level, pos);
                found.water.add(new WaterPoint(pos.immutable(), pos.below(Math.max(1, depth))));
            } else if (state.is(TownModule.STANDPIPE.get())) {
                found.water.add(new WaterPoint(pos.immutable(), null));
            } else if (state.is(SettlerModule.INFIRMARY_SIGN.get())) {
                found.infirmaries.add(pos.immutable());
            } else if (state.getFluidState().is(FluidTags.WATER) && state.getFluidState().isSource() && level.getBlockState(pos.above()).isAir()) {
                open++;
                if (brook == null || pos.distSqr(center) < brook.distSqr(center)) brook = pos.immutable();
            }
        }
        if (open >= SettlerRules.OPEN_WATER_CELLS && !Waters.salty(level, brook)) found.water.add(new WaterPoint(brook, brook));
        return found;
    }

    /** 从 from 去打水最近的一处：干净的在前；都打不上来返回 null。 */
    @Nullable
    WaterPoint nearest(ServerLevel level, BlockPos from, double milliBuckets) {
        return water.stream().filter(point -> point.ready(level, milliBuckets))
                .min(Comparator.comparing((WaterPoint point) -> !point.clean(level)).thenComparingDouble(point -> point.at().distSqr(from))).orElse(null);
    }

    /** 没自己去打的那几个人的水，由别人捎回来：这一天的水一起取。返回取到了多少。 */
    double fetch(ServerLevel level, double milliBuckets) {
        double got = 0;
        for (boolean clean : new boolean[] {true, false}) {
            for (WaterPoint point : water) {
                if (got >= milliBuckets - 1e-6) return got;
                if (point.clean(level) == clean) got += point.draw(level, milliBuckets - got, SettlerRules.SECONDS_PER_DAY);
            }
        }
        return got;
    }
}
