package com.trtr.component;

import java.util.ArrayList;
import java.util.List;

import com.trtr.chem.Heat;
import com.trtr.process.BlastFurnaceRules.Burden;
import com.trtr.process.BlastHearth;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** 高炉炉膛 ↔ NBT：存盘用它，发给界面去画、去试算也用它。 */
public final class BlastNbt {
    public static void write(BlastHearth hearth, CompoundTag tag) {
        ListTag layers = new ListTag();
        for (Burden layer : hearth.column()) {
            CompoundTag entry = new CompoundTag();
            entry.put("ore", MixtureNbt.write(layer.ore()));
            entry.put("coke", MixtureNbt.write(layer.coke()));
            entry.put("flux", MixtureNbt.write(layer.flux()));
            layers.add(entry);
        }
        tag.put("column", layers);
        tag.put("iron", MixtureNbt.write(hearth.iron()));
        tag.put("hearth_slag", MixtureNbt.write(hearth.slag()));
        tag.putBoolean("blast_lit", hearth.lit());
        tag.putBoolean("frozen", hearth.frozen());
        tag.putBoolean("blown", hearth.blown());
        tag.putDouble("hearth_k", hearth.hearthK());
    }

    public static void read(CompoundTag tag, BlastHearth hearth) {
        List<Burden> column = new ArrayList<>();
        for (Tag each : tag.getList("column", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) each;
            column.add(new Burden(MixtureNbt.read(entry.getCompound("ore")), MixtureNbt.read(entry.getCompound("coke")), MixtureNbt.read(entry.getCompound("flux"))));
        }
        boolean blown = tag.contains("blow_in") ? tag.getInt("blow_in") >= 120 : tag.getBoolean("blown"); // saved when blowing in was a count of seconds
        hearth.restore(column, MixtureNbt.read(tag.getCompound("iron")), MixtureNbt.read(tag.getCompound("hearth_slag")), tag.getBoolean("blast_lit"), tag.getBoolean("frozen"), blown,
                tag.contains("hearth_k") ? tag.getDouble("hearth_k") : Heat.AMBIENT_K);
    }

    private BlastNbt() {}
}
