package com.trtr.rockbreak;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.neoforge.attachment.AttachmentSyncHandler;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import org.jetbrains.annotations.Nullable;

/**
 * 区块附加数据（docs/023 四）：岩石损伤与温度，稀疏存储，只记非零的方块。
 * 另记本区块里玩家放置的岩石（不参与塌落）和正在烧的火源位置。
 * 键是 {@code BlockPos.asLong()}。
 */
public final class RockData {
    /** 一个岩石方块的状态。温度 0 表示常温。 */
    public static final class Cell {
        public float damage;
        public float temperature;
        public float peak;
        public boolean wedged;
        public int drill;
        /**
         * 发红的档（0～8，见 {@link #glowOf}）。服务端记的是上次同步出去的档，客户端是收到的档；不存档。
         * 火烧法"受热的方块显示发红裂纹"（docs/012 六）靠它画。
         */
        public int glow;

        boolean blank() {
            return damage <= 0 && temperature <= 0 && !wedged && drill <= 0;
        }

        public boolean hot() {
            return temperature > 0;
        }
    }

    /** 岩面开始透红的温度；到柴火的 900 K 是满档。 */
    public static final double GLOW_FROM_K = 600;
    public static final int GLOW_BANDS = 8;

    /** 温度对应的发红档：600 K 以下 0，之后每 37.5 K 一档，最多 8。 */
    public static int glowOf(double temperatureK) {
        if (temperatureK < GLOW_FROM_K) return 0;
        return (int) Math.min(GLOW_BANDS, 1 + (temperatureK - GLOW_FROM_K) / 37.5);
    }

    final Long2ObjectOpenHashMap<Cell> cells = new Long2ObjectOpenHashMap<>();
    final LongOpenHashSet placed = new LongOpenHashSet();
    final LongOpenHashSet fires = new LongOpenHashSet();

    @Nullable
    public Cell get(long pos) {
        return cells.get(pos);
    }

    public Cell getOrCreate(long pos) {
        return cells.computeIfAbsent(pos, key -> new Cell());
    }

    public void remove(long pos) {
        cells.remove(pos);
    }

    /** 清掉已经没有内容的记录。 */
    public void prune(long pos) {
        Cell cell = cells.get(pos);
        if (cell != null && cell.blank()) cells.remove(pos);
    }

    public int size() {
        return cells.size();
    }

    public boolean hasHeat() {
        if (!fires.isEmpty()) return true;
        for (Cell cell : cells.values()) {
            if (cell.hot()) return true;
        }
        return false;
    }

    public boolean isEmpty() {
        return cells.isEmpty() && placed.isEmpty() && fires.isEmpty();
    }

    // ---- 存档

    public static final IAttachmentSerializer<CompoundTag, RockData> SERIALIZER = new IAttachmentSerializer<>() {
        @Override
        public RockData read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
            RockData data = new RockData();
            long[] positions = tag.getLongArray("pos");
            int[] damage = tag.getIntArray("damage");
            int[] temperature = tag.getIntArray("temp");
            int[] peak = tag.getIntArray("peak");
            byte[] flags = tag.getByteArray("flags");
            for (int i = 0; i < positions.length; i++) {
                Cell cell = new Cell();
                if (i < damage.length) cell.damage = Float.intBitsToFloat(damage[i]);
                if (i < temperature.length) cell.temperature = Float.intBitsToFloat(temperature[i]);
                if (i < peak.length) cell.peak = Float.intBitsToFloat(peak[i]);
                if (i < flags.length) {
                    cell.wedged = (flags[i] & 0x80) != 0;
                    cell.drill = flags[i] & 0x7F;
                }
                if (!cell.blank()) data.cells.put(positions[i], cell);
            }
            data.placed.addAll(new LongOpenHashSet(tag.getLongArray("placed")));
            data.fires.addAll(new LongOpenHashSet(tag.getLongArray("fires")));
            return data;
        }

        @Override
        @Nullable
        public CompoundTag write(RockData data, HolderLookup.Provider provider) {
            if (data.isEmpty()) return null;
            int count = data.cells.size();
            long[] positions = new long[count];
            int[] damage = new int[count];
            int[] temperature = new int[count];
            int[] peak = new int[count];
            byte[] flags = new byte[count];
            int i = 0;
            for (Long2ObjectMap.Entry<Cell> entry : data.cells.long2ObjectEntrySet()) {
                Cell cell = entry.getValue();
                positions[i] = entry.getLongKey();
                damage[i] = Float.floatToIntBits(cell.damage);
                temperature[i] = Float.floatToIntBits(cell.temperature);
                peak[i] = Float.floatToIntBits(cell.peak);
                flags[i] = (byte) ((cell.wedged ? 0x80 : 0) | (cell.drill & 0x7F));
                i++;
            }
            CompoundTag tag = new CompoundTag();
            tag.putLongArray("pos", positions);
            tag.putIntArray("damage", damage);
            tag.putIntArray("temp", temperature);
            tag.putIntArray("peak", peak);
            tag.putByteArray("flags", flags);
            if (!data.placed.isEmpty()) tag.putLongArray("placed", data.placed.toLongArray());
            if (!data.fires.isEmpty()) tag.putLongArray("fires", data.fires.toLongArray());
            return tag;
        }
    };

    // ---- 同步：客户端只需要损伤值（算采掘速度）和发红的档（画红裂纹），温度和其余留在服务端

    static final AttachmentSyncHandler<RockData> SYNC = new AttachmentSyncHandler<>() {
        @Override
        public void write(RegistryFriendlyByteBuf buffer, RockData data, boolean initialSync) {
            int count = 0;
            for (Cell cell : data.cells.values()) {
                cell.glow = glowOf(cell.temperature);
                if (cell.damage > 0 || cell.glow > 0) count++;
            }
            if (count == 0 && initialSync) return;
            buffer.writeVarInt(count);
            for (Long2ObjectMap.Entry<Cell> entry : data.cells.long2ObjectEntrySet()) {
                if (entry.getValue().damage > 0 || entry.getValue().glow > 0) {
                    buffer.writeLong(entry.getLongKey());
                    buffer.writeFloat(entry.getValue().damage);
                    buffer.writeByte(entry.getValue().glow);
                }
            }
        }

        @Override
        public RockData read(IAttachmentHolder holder, RegistryFriendlyByteBuf buffer, @Nullable RockData previous) {
            RockData data = new RockData();
            int count = buffer.readVarInt();
            for (int i = 0; i < count; i++) {
                long pos = buffer.readLong();
                Cell cell = data.getOrCreate(pos);
                cell.damage = buffer.readFloat();
                cell.glow = buffer.readByte();
            }
            return data;
        }
    };
}
