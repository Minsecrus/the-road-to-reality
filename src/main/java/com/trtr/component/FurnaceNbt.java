package com.trtr.component;

import java.util.List;

import com.trtr.chem.Heat;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceModel;
import net.minecraft.nbt.CompoundTag;

/** 炉子模型 ↔ NBT：存盘用它，发给界面去画、去试算（{@link com.trtr.process.FurnaceTrial}）也用它，所以两边是同一座炉子。 */
public final class FurnaceNbt {
    public static CompoundTag write(FurnaceModel furnace) {
        CompoundTag model = new CompoundTag();
        model.putDouble("temperature", furnace.temperature());
        model.putDouble("left", furnace.left());
        model.putBoolean("lit", furnace.isLit());
        model.putDouble("wind", furnace.blastMol());
        model.putDouble("lining_lost", furnace.liningWear());
        if (furnace.burning() != null) {
            model.putString("burning", furnace.burning().id());
        }
        CompoundTag bed = new CompoundTag();
        furnace.fuelBed().forEach((fuel, count) -> bed.putInt(fuel.id(), count));
        model.put("fuel", bed);
        CompoundTag burnt = new CompoundTag();
        furnace.burntCounts().forEach((fuel, count) -> burnt.putInt(fuel.id(), count));
        model.put("burnt", burnt);
        model.put("contents", MixtureNbt.write(furnace.contents()));
        model.put("ware", MixtureNbt.write(furnace.ware()));
        net.minecraft.nbt.ListTag tiers = new net.minecraft.nbt.ListTag();
        for (int tier = 1; tier < furnace.tiers(); tier++) {
            CompoundTag each = new CompoundTag();
            each.putDouble("temperature", furnace.temperature(tier));
            each.put("ware", MixtureNbt.write(furnace.ware(tier)));
            tiers.add(each);
        }
        if (!tiers.isEmpty()) model.put("tiers", tiers);
        return model;
    }

    /** 把 furnace 变成标签里的样子。 */
    public static void read(CompoundTag model, FurnaceModel furnace) {
        // An unknown fuel from a newer version is treated as burnt out.
        FurnaceFuel burning = model.contains("burning") ? FurnaceFuel.byId(model.getString("burning")) : null;
        double temperature = model.contains("temperature") ? model.getDouble("temperature") : Heat.AMBIENT_K;
        double lining = model.contains("lining_lost") ? model.getDouble("lining_lost") : com.trtr.process.Wear.brick(model.getDouble("lining_wear"), 0); // once counted in kelvin-seconds
        if (model.contains("left")) {
            furnace.restore(temperature, burning, model.getDouble("left"), model.getBoolean("lit"), model.getDouble("wind"), lining);
        } else { // saved before the furnace kept its account in joules
            furnace.restore(temperature, burning, model.getInt("burn_left"), model.getBoolean("lit"), model.getInt("blast"), lining);
        }
        for (FurnaceFuel fuel : List.copyOf(furnace.fuelBed().keySet())) {
            furnace.setFuel(fuel, 0);
        }
        CompoundTag bed = model.getCompound("fuel");
        for (String id : bed.getAllKeys()) {
            FurnaceFuel fuel = FurnaceFuel.byId(id);
            if (fuel != null) furnace.setFuel(fuel, bed.getInt(id));
        }
        CompoundTag burnt = model.getCompound("burnt");
        for (String id : burnt.getAllKeys()) {
            FurnaceFuel fuel = FurnaceFuel.byId(id);
            if (fuel != null) furnace.setBurnt(fuel, burnt.getInt(id));
        }
        furnace.setContents(MixtureNbt.read(model.getCompound("contents")));
        furnace.recallWare(MixtureNbt.read(model.getCompound("ware")));
        net.minecraft.nbt.ListTag tiers = model.getList("tiers", net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int tier = 1; tier <= tiers.size(); tier++) {
            CompoundTag each = tiers.getCompound(tier - 1);
            furnace.recallWare(tier, MixtureNbt.read(each.getCompound("ware")), each.getDouble("temperature"));
        }
    }

    private FurnaceNbt() {}
}
