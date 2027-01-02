package com.trtr.component;

import com.trtr.chem.Heat;
import com.trtr.process.ElectrolyticCell;
import net.minecraft.nbt.CompoundTag;

/** 电解槽里的一切 ↔ NBT：存盘用它，发给界面去画、去试算也用它。 */
public final class CellNbt {
    public static void write(ElectrolyticCell cell, CompoundTag tag) {
        tag.put("anode", MixtureNbt.write(cell.anode()));
        tag.put("bath", MixtureNbt.write(cell.bath()));
        tag.put("deposit", MixtureNbt.write(cell.deposit()));
        tag.put("slime", MixtureNbt.write(cell.slime()));
        tag.putDouble("temperature", cell.temperatureK());
        tag.putDouble("caustic", cell.caustic());
        tag.putDouble("mercury", cell.mercury());
        tag.putDouble("plated", cell.plated());
    }

    /** hung 是电镀槽里挂着工件；工件自己另存。 */
    public static void read(CompoundTag tag, ElectrolyticCell cell, boolean hung) {
        cell.restore(MixtureNbt.read(tag.getCompound("anode")), MixtureNbt.read(tag.getCompound("bath")), MixtureNbt.read(tag.getCompound("deposit")),
                MixtureNbt.read(tag.getCompound("slime")), tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K, tag.getDouble("caustic"), tag.getDouble("mercury"),
                tag.getDouble("plated"), hung);
    }

    private CellNbt() {}
}
