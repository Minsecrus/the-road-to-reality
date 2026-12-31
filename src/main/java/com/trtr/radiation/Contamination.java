package com.trtr.radiation;

import com.trtr.process.RadiationRules;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import org.jetbrains.annotations.Nullable;

/**
 * 地上的沾染：哪一格落了多少 MBq，挂在区块上，只记有的。自己衰变，读的时候才算；踩过去会沾在鞋上带走，
 * 泼水、下雨冲得掉，挖掉那一格也就没了。
 */
public final class Contamination {
    private static final double NEGLIGIBLE = 0.002;
    /** 一个区块至多记这么多格：再多就摊到已有的格子上。 */
    private static final int MAX_CELLS = 256;
    private static final int REACH = 4;

    /** 落下时的活度和时刻。 */
    record Spot(double fresh, long since) {
        double now(long time) {
            return RadiationRules.contaminationLeft(fresh, RadiationRules.days(time - since));
        }
    }

    public static final class Data {
        final Long2ObjectOpenHashMap<Spot> spots = new Long2ObjectOpenHashMap<>();
    }

    static final IAttachmentSerializer<CompoundTag, Data> SERIALIZER = new IAttachmentSerializer<>() {
        @Override
        public Data read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
            Data data = new Data();
            long[] cells = tag.getLongArray("cells"), since = tag.getLongArray("since"), fresh = tag.getLongArray("fresh");
            for (int i = 0; i < Math.min(cells.length, Math.min(since.length, fresh.length)); i++) {
                data.spots.put(cells[i], new Spot(Double.longBitsToDouble(fresh[i]), since[i]));
            }
            return data;
        }

        @Override
        @Nullable
        public CompoundTag write(Data data, HolderLookup.Provider provider) {
            if (data.spots.isEmpty()) return null;
            CompoundTag tag = new CompoundTag();
            tag.putLongArray("cells", data.spots.keySet().toLongArray());
            tag.putLongArray("since", data.spots.values().stream().mapToLong(Spot::since).toArray());
            tag.putLongArray("fresh", data.spots.values().stream().mapToLong(spot -> Double.doubleToRawLongBits(spot.fresh())).toArray());
            return tag;
        }
    };

    private static Data data(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
        return chunk == null ? null : chunk.getExistingData(RadiationModule.CONTAMINATION).orElse(null);
    }

    /** 这一格地面落了多少，MBq。 */
    public static double at(ServerLevel level, BlockPos pos) {
        Data data = data(level, pos);
        Spot spot = data == null ? null : data.spots.get(pos.asLong());
        return spot == null ? 0 : spot.now(level.getGameTime());
    }

    /** 往这一格落 megaBecquerels；负数是拿走。 */
    public static void add(ServerLevel level, BlockPos pos, double megaBecquerels) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()));
        if (chunk == null) return;
        Data data = megaBecquerels > 0 ? chunk.getData(RadiationModule.CONTAMINATION) : chunk.getExistingData(RadiationModule.CONTAMINATION).orElse(null);
        if (data == null) return;
        long key = pos.asLong();
        long now = level.getGameTime();
        if (data.spots.size() >= MAX_CELLS && !data.spots.containsKey(key)) {
            data.spots.values().removeIf(spot -> spot.now(now) < NEGLIGIBLE);
            if (data.spots.size() >= MAX_CELLS) key = data.spots.keySet().iterator().nextLong();
        }
        Spot old = data.spots.get(key);
        double total = (old == null ? 0 : old.now(now)) + megaBecquerels;
        if (total < NEGLIGIBLE) data.spots.remove(key);
        else data.spots.put(key, new Spot(total, now));
        chunk.setUnsaved(true);
    }

    /** 从 center 往四周撒开，落在各处的地面上。 */
    public static void scatter(ServerLevel level, BlockPos center, double megaBecquerels, int radius) {
        int pieces = 12;
        for (int i = 0; i < pieces; i++) {
            BlockPos.MutableBlockPos cursor = center.offset(level.random.nextInt(2 * radius + 1) - radius, 1, level.random.nextInt(2 * radius + 1) - radius).mutable();
            for (int drop = 0; drop < 8 && level.isLoaded(cursor) && level.getBlockState(cursor).getCollisionShape(level, cursor).isEmpty(); drop++) cursor.move(0, -1, 0);
            add(level, cursor, megaBecquerels / pieces);
        }
    }

    /** radius 格内最脏的一格，不到 least 的不算；没有返回 null。 */
    @Nullable
    public static BlockPos dirtiest(ServerLevel level, BlockPos center, int radius, double least) {
        BlockPos worst = null;
        double most = least;
        long now = level.getGameTime();
        for (int x = SectionPos.blockToSectionCoord(center.getX() - radius); x <= SectionPos.blockToSectionCoord(center.getX() + radius); x++) {
            for (int z = SectionPos.blockToSectionCoord(center.getZ() - radius); z <= SectionPos.blockToSectionCoord(center.getZ() + radius); z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                Data data = chunk == null ? null : chunk.getExistingData(RadiationModule.CONTAMINATION).orElse(null);
                if (data == null) continue;
                for (Long2ObjectMap.Entry<Spot> entry : data.spots.long2ObjectEntrySet()) {
                    BlockPos at = BlockPos.of(entry.getLongKey());
                    double here = entry.getValue().now(now);
                    if (here > most && at.closerThan(center, radius)) {
                        most = here;
                        worst = at;
                    }
                }
            }
        }
        return worst;
    }

    /** 泼一次水：这一格和四邻各冲掉一大半，水带着它散进土里。 */
    static void pour(ServerLevel level, BlockPos pos) {
        for (BlockPos near : BlockPos.betweenClosed(pos.offset(-1, -1, -1), pos.offset(1, 0, 1))) {
            double here = at(level, near);
            if (here > 0) add(level, near, -here * (1 - RadiationRules.POUR_LEAVES));
        }
    }

    /** 周围地上的沾染在这一点造成的剂量率，mSv/h。 */
    static double near(ServerLevel level, Vec3 point) {
        double total = 0;
        long now = level.getGameTime();
        for (int x = SectionPos.blockToSectionCoord(point.x - REACH); x <= SectionPos.blockToSectionCoord(point.x + REACH); x++) {
            for (int z = SectionPos.blockToSectionCoord(point.z - REACH); z <= SectionPos.blockToSectionCoord(point.z + REACH); z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                Data data = chunk == null ? null : chunk.getExistingData(RadiationModule.CONTAMINATION).orElse(null);
                if (data == null) continue;
                for (Long2ObjectMap.Entry<Spot> entry : data.spots.long2ObjectEntrySet()) {
                    double distance = point.distanceTo(Vec3.upFromBottomCenterOf(BlockPos.of(entry.getLongKey()), 1));
                    if (distance <= REACH + 1) {
                        total += RadiationRules.inverseSquare(entry.getValue().now(now) * RadiationRules.GROUND_PER_MBQ, distance);
                    }
                }
            }
        }
        return total;
    }

    private Contamination() {}
}
