package com.trtr.component;

import java.util.List;

import com.trtr.chem.Heat;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceModel;
import com.trtr.process.FurnaceParams;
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

    /**
     * 参数 ↔ NBT，发给界面去试算。反应表写不进标签，读的人自己补。气温和进炉的风都按整数度记：天光一点点变，不值得每刻发一包。
     */
    public static CompoundTag write(FurnaceParams params) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("grate", params.grate());
        tag.putInt("stack", params.stackCells());
        tag.putInt("tiers", params.tiers());
        tag.putDouble("tightness", params.tightness());
        tag.putDouble("damper", params.damper());
        tag.putDouble("loss", params.lossWattsPerK());
        tag.putDouble("body", params.bodyJoulesPerK());
        tag.putBoolean("blast", params.blastAllowed());
        if (params.maxTargetK() < Double.POSITIVE_INFINITY) tag.putDouble("most", params.maxTargetK());
        tag.putDouble("rating", params.ratingK());
        tag.putInt("lining", params.lining().ordinal());
        tag.putDouble("open_air", params.openAirMol());
        tag.putDouble("closed_air", params.closedAirMol());
        tag.putInt("fuel", params.fuelCapacity());
        tag.putDouble("contents", params.contentsCapacityMol());
        tag.putInt("ambient", (int) Math.round(params.ambientK()));
        if (params.airK() != params.ambientK()) tag.putInt("air", (int) Math.round(params.airK()));
        return tag;
    }

    public static FurnaceParams.Builder params(CompoundTag tag) {
        FurnaceParams.Builder out = FurnaceParams.builder().grate(tag.getDouble("grate")).stack(tag.getInt("stack")).tiers(tag.getInt("tiers")).tightness(tag.getDouble("tightness"))
                .damper(tag.getDouble("damper")).loss(tag.getDouble("loss")).body(tag.getDouble("body")).blast(tag.getBoolean("blast"))
                .lining(tag.getDouble("rating"), com.trtr.multiblock.Cell.Lining.values()[tag.getInt("lining")]).air(tag.getDouble("open_air"), tag.getDouble("closed_air"))
                .fuelCapacity(tag.getInt("fuel")).contentsCapacity(tag.getDouble("contents")).ambient(tag.getInt("ambient"));
        if (tag.contains("most")) out.maxTarget(tag.getDouble("most"));
        return tag.contains("air") ? out.airAt(tag.getInt("air")) : out;
    }

    private FurnaceNbt() {}
}
