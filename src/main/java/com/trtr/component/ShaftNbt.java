package com.trtr.component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.trtr.chem.Heat;
import com.trtr.process.ShaftFurnace;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** 块炼炉的料柱 ↔ NBT：存盘用它，发给界面去画、去试算（{@link com.trtr.process.BloomeryTrial}）也用它，所以两边是同一炉料。 */
public final class ShaftNbt {
    public static CompoundTag write(ShaftFurnace shaft) {
        CompoundTag data = new CompoundTag();
        ListTag layers = new ListTag();
        for (ShaftFurnace.Layer layer : shaft.layers()) {
            CompoundTag entry = new CompoundTag();
            entry.put("solids", MixtureNbt.write(layer.solids()));
            entry.putDouble("reducibility", layer.reducibility());
            entry.putDouble("temperature", layer.temperatureK());
            entry.putInt("fuel", layer.fuel());
            entry.putInt("ore", layer.ore());
            entry.putInt("flux", layer.flux());
            layers.add(entry);
        }
        data.put("layers", layers);
        data.put("bloom", MixtureNbt.write(shaft.rawBloom()));
        data.put("melt", MixtureNbt.write(shaft.melt()));
        data.put("slag", MixtureNbt.write(shaft.slag()));
        data.putInt("progress", shaft.progress());
        data.putDouble("iron_charged", shaft.ironCharged());
        data.putDouble("iron_taken", shaft.ironTaken());
        data.putDouble("cast_tapped", shaft.castIronTapped());
        data.putInt("descents", shaft.descents());
        CompoundTag blast = new CompoundTag();
        shaft.blastTimers().forEach((tuyere, seconds) -> blast.putInt(Long.toString(tuyere), seconds));
        data.put("blast", blast);
        return data;
    }

    /** 把 shaft 变成标签里的样子。 */
    public static void read(CompoundTag data, ShaftFurnace shaft) {
        List<ShaftFurnace.Layer> layers = new ArrayList<>();
        for (Tag element : data.getList("layers", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) element;
            layers.add(new ShaftFurnace.Layer(MixtureNbt.read(entry.getCompound("solids")),
                    entry.contains("reducibility") ? entry.getDouble("reducibility") : 1,
                    entry.contains("temperature") ? entry.getDouble("temperature") : Heat.AMBIENT_K,
                    entry.getInt("fuel"), entry.getInt("ore"), entry.getInt("flux")));
        }
        Map<Long, Integer> blast = new HashMap<>();
        CompoundTag timers = data.getCompound("blast");
        for (String key : timers.getAllKeys()) {
            try {
                blast.put(Long.parseLong(key), timers.getInt(key));
            } catch (NumberFormatException ignored) {
                // A malformed key from a hand-edited save: drop that timer.
            }
        }
        shaft.restore(layers, MixtureNbt.read(data.getCompound("bloom")), MixtureNbt.read(data.getCompound("melt")),
                MixtureNbt.read(data.getCompound("slag")), data.getInt("progress"), data.getDouble("iron_charged"),
                data.getDouble("iron_taken"), data.getDouble("cast_tapped"), data.getInt("descents"), blast);
    }

    private ShaftNbt() {}
}
