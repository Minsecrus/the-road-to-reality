package com.trtr.component;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import net.minecraft.nbt.CompoundTag;

/** 方块实体存档用：混合物 ↔ NBT（物质 id → mol，不取整）。 */
public final class MixtureNbt {
    public static CompoundTag write(Mixture mixture) {
        CompoundTag tag = new CompoundTag();
        mixture.asMap().forEach((substance, amount) -> tag.putDouble(substance.id(), amount));
        return tag;
    }

    public static Mixture read(CompoundTag tag) {
        Mixture mixture = Mixture.empty(Heat.AMBIENT_K);
        for (String id : tag.getAllKeys()) {
            Substance substance = TRTRSubstances.byId(id);
            if (substance != null) {
                mixture = mixture.plus(substance, tag.getDouble(id));
            }
        }
        return mixture;
    }

    private MixtureNbt() {}
}
