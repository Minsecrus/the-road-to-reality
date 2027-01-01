package com.trtr.scene;

import java.util.ArrayList;
import java.util.List;

import com.trtr.chem.Mixture;
import com.trtr.component.MixtureNbt;
import com.trtr.ironworks.BlastFurnaceBlockEntity;
import com.trtr.ironworks.FurnacePartBlock;
import com.trtr.process.BlastFurnaceRules.Burden;
import com.trtr.process.BlastTrial;
import com.trtr.process.Describing;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * 高炉此刻的样子：界面画它，试算从它往下推。
 *
 * @param column   料柱，从下往上
 * @param basicity 刚流下来的渣的碱度，还没有渣是 NaN
 * @param state    {@link BlastFurnaceBlockEntity#stateKey}
 * @param refusal  此刻捅开出铁口流不出来的道理，流得出是空的
 * @param bell     砌了料钟；bellNear 是站在这里够得着它，floorNear 是够得着炉缸那一层
 * @param lowK     手边的仪器读出的炉缸温度，没有仪器是 0
 */
public record BlastState(int height, List<Burden> column, double ironMol, double slagMol, double basicity, String state, boolean lit, boolean frozen, boolean warming,
        double hearthK, double ratio, double blastK, int tuyeres, boolean bell, boolean tapHole, boolean notch, boolean flare, Component refusal, boolean bellNear,
        boolean floorNear, int lowK, int highK) {
    public static final BlastState NONE = new BlastState(7, List.of(), 0, 0, Double.NaN, "unbuilt", false, false, false, 293, 0, 293, 1, true, true, true, false,
            Component.empty(), true, true, 0, 0);

    public static BlastState of(BlastFurnaceBlockEntity furnace, Player viewer) {
        BlockPos bell = furnace.part(FurnacePartBlock.Part.BELL), tap = furnace.part(FurnacePartBlock.Part.TAP_HOLE);
        Component refusal = tap == null ? null : furnace.refusesTap(tap);
        Describing.FireReading reading = com.trtr.knowledge.Senses.fire(viewer, furnace.temperature());
        boolean read = reading.kind() != Describing.FireKind.COLOUR, slag = furnace.hearthSlag().totalMoles() > 1e-6;
        return new BlastState(furnace.height(), furnace.column(), furnace.hearthIronMol(), furnace.hearthSlag().totalMoles(), slag ? furnace.lastResult().basicity() : Double.NaN,
                furnace.stateKey(), furnace.isLit(), furnace.frozen(), furnace.isLit() && !furnace.blownIn(), furnace.temperature(), furnace.blastNow(), furnace.blastK(),
                furnace.tuyereCount(), bell != null, tap != null, furnace.part(FurnacePartBlock.Part.SLAG_NOTCH) != null,
                bell != null && furnace.getLevel().getBlockState(bell).getValue(FurnacePartBlock.LIT), refusal == null ? Component.empty() : refusal,
                bell != null && near(viewer, bell), near(viewer, furnace.getBlockPos()), read ? reading.lowK() : 0, read ? reading.highK() : 0);
    }

    /** 站在这里伸手（拿着长铲、钩子）够得着。炉子高，站在地上够不着料钟的就得爬上去。 */
    static boolean near(Player who, BlockPos part) {
        return !(who instanceof ServerPlayer) || who.canInteractWithBlock(part, 4);
    }

    // ---- 标签

    public CompoundTag write(net.minecraft.core.HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("height", height);
        ListTag layers = new ListTag();
        for (Burden layer : column) {
            CompoundTag entry = new CompoundTag();
            entry.put("ore", MixtureNbt.write(layer.ore()));
            entry.put("coke", MixtureNbt.write(layer.coke()));
            entry.put("flux", MixtureNbt.write(layer.flux()));
            layers.add(entry);
        }
        tag.put("column", layers);
        tag.putDouble("iron", ironMol);
        tag.putDouble("slag", slagMol);
        tag.putDouble("basicity", Double.isNaN(basicity) ? -1 : basicity); // a tag holding NaN never equals itself
        tag.putString("state", state);
        tag.putBoolean("lit", lit);
        tag.putBoolean("frozen", frozen);
        tag.putBoolean("warming", warming);
        tag.putDouble("hearth", hearthK);
        tag.putDouble("ratio", Math.round(ratio * 50) / 50.0); // the shaft hunts a little: not worth a packet
        tag.putDouble("blast", Math.round(blastK));
        tag.putInt("tuyeres", tuyeres);
        tag.putBoolean("bell", bell);
        tag.putBoolean("tap_hole", tapHole);
        tag.putBoolean("notch", notch);
        tag.putBoolean("flare", flare);
        tag.putString("refusal", Component.Serializer.toJson(refusal, registries));
        tag.putBoolean("bell_near", bellNear);
        tag.putBoolean("floor_near", floorNear);
        tag.putInt("low", lowK);
        tag.putInt("high", highK);
        return tag;
    }

    public static BlastState read(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        if (tag.isEmpty()) return NONE;
        List<Burden> column = new ArrayList<>();
        for (Tag each : tag.getList("column", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) each;
            column.add(new Burden(MixtureNbt.read(entry.getCompound("ore")), MixtureNbt.read(entry.getCompound("coke")), MixtureNbt.read(entry.getCompound("flux"))));
        }
        Component refusal = Component.Serializer.fromJson(tag.getString("refusal"), registries);
        return new BlastState(tag.getInt("height"), column, tag.getDouble("iron"), tag.getDouble("slag"), tag.getDouble("basicity") < 0 ? Double.NaN : tag.getDouble("basicity"), tag.getString("state"), tag.getBoolean("lit"),
                tag.getBoolean("frozen"), tag.getBoolean("warming"), tag.getDouble("hearth"), tag.getDouble("ratio"), tag.getDouble("blast"), tag.getInt("tuyeres"), tag.getBoolean("bell"),
                tag.getBoolean("tap_hole"), tag.getBoolean("notch"), tag.getBoolean("flare"), refusal == null ? Component.empty() : refusal, tag.getBoolean("bell_near"),
                tag.getBoolean("floor_near"), tag.getInt("low"), tag.getInt("high"));
    }

    // ---- 读出来的

    public double capacityMol() {
        return height * BlastFurnaceBlockEntity.LAYER_MOL;
    }

    public double columnMol() {
        double total = 0;
        for (Burden layer : column) total += layer.all().totalMoles();
        return total;
    }

    /** 再加上手里这几份料以后的料柱；装不下几份就少几份。 */
    public List<Burden> with(Mixture piece, int kind, int pieces) {
        List<Burden> more = new ArrayList<>(column);
        for (int i = 0; i < pieces && BlastFurnaceBlockEntity.stack(more, piece, kind, capacityMol()); i++);
        return more;
    }

    public BlastTrial.Plan trial(List<Burden> burden, Mixture coke, Mixture flux) {
        return BlastTrial.plan(burden, ratio > 0 ? blastK : Math.max(blastK, 293), height, ratio, coke, flux, Math.max(0, BlastFurnaceBlockEntity.HEARTH_IRON_MOL - ironMol),
                Math.max(0, BlastFurnaceBlockEntity.HEARTH_SLAG_MOL - slagMol));
    }
}
