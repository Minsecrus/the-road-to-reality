package com.trtr.environment;

import com.trtr.process.PollutionRules;
import com.trtr.process.PollutionRules.Load;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import org.jetbrains.annotations.Nullable;

/**
 * 一个区块的污染状态（docs/023 区块附加数据）。衰减是惰性的：只记上次结算的游戏刻，读的时候按经过的天数折算，
 * 所以没有人读写的区块不花任何每刻开销。读写一律走 {@link Pollution}。
 */
public final class PollutionData {
    /** 低于这个量就当作没有，区块不再落盘。 */
    private static final double NEGLIGIBLE = 1e-4;
    static final long NEVER = Long.MIN_VALUE;

    Load load = Load.CLEAN;
    /** load 是在这个游戏刻的值。 */
    long stamp = NEVER;
    /** 上次清点废渣、酸水的游戏刻。 */
    long surveyed = NEVER;

    /** 结算到 now：按经过的游戏日衰减。时间倒退（/time 不影响游戏刻，但以防万一）时只重置时间戳。 */
    Load settle(long now) {
        if (stamp != NEVER && now > stamp) {
            load = PollutionRules.decay(load, (now - stamp) / (double) PollutionRules.TICKS_PER_DAY);
        }
        stamp = now;
        return load;
    }

    boolean isEmpty() {
        return load.acidGas() < NEGLIGIBLE && load.dust() < NEGLIGIBLE && load.wastewater() < NEGLIGIBLE
                && load.nutrients() < NEGLIGIBLE && load.mercury() < NEGLIGIBLE && load.solidWaste() <= 0;
    }

    public static final IAttachmentSerializer<CompoundTag, PollutionData> SERIALIZER = new IAttachmentSerializer<>() {
        @Override
        public PollutionData read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
            PollutionData data = new PollutionData();
            data.load = new Load(tag.getDouble("acid_gas"), tag.getDouble("dust"), tag.getDouble("wastewater"),
                    tag.getDouble("solid_waste"), tag.getDouble("lead"), tag.getDouble("arsenic"),
                    // 旧存档的肥分是 0～100 的肥力点，按一点氮折成 mol
                    tag.contains("nutrients") ? tag.getDouble("nutrients") / 100 * com.trtr.process.SoilRules.HOLDS.n() : tag.getDouble("nutrients_mol"),
                    tag.getDouble("mercury"));
            data.stamp = tag.contains("stamp") ? tag.getLong("stamp") : NEVER;
            return data;
        }

        @Override
        @Nullable
        public CompoundTag write(PollutionData data, HolderLookup.Provider provider) {
            if (data.isEmpty()) {
                return null;
            }
            CompoundTag tag = new CompoundTag();
            tag.putDouble("acid_gas", data.load.acidGas());
            tag.putDouble("dust", data.load.dust());
            tag.putDouble("wastewater", data.load.wastewater());
            tag.putDouble("solid_waste", data.load.solidWaste());
            tag.putDouble("lead", data.load.lead());
            tag.putDouble("arsenic", data.load.arsenic());
            tag.putDouble("nutrients_mol", data.load.nutrients());
            tag.putDouble("mercury", data.load.mercury());
            if (data.stamp != NEVER) {
                tag.putLong("stamp", data.stamp);
            }
            return tag;
        }
    };
}
