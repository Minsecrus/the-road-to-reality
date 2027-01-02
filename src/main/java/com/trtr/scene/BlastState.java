package com.trtr.scene;

import com.trtr.chem.Mixture;
import com.trtr.component.BlastNbt;
import com.trtr.ironworks.BlastFurnaceBlockEntity;
import com.trtr.ironworks.FurnacePartBlock;
import com.trtr.process.BlastHearth;
import com.trtr.process.BlastTrial;
import com.trtr.process.Describing;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * 高炉此刻的样子：界面画它，试算从它往下推。
 *
 * @param hearth   炉膛，抄出来的一份，不要改它；setup 是这座炉子和它此刻的风
 * @param basicity 刚流下来的渣的碱度，还没有渣是 NaN
 * @param state    {@link BlastFurnaceBlockEntity#stateKey}
 * @param refusal  此刻捅开出铁口流不出来的道理，流得出是空的
 * @param bell     砌了料钟；bellNear 是站在这里够得着它，floorNear 是够得着炉缸那一层
 * @param lowK     手边的仪器读出的炉缸温度，没有仪器是 0
 */
public record BlastState(BlastHearth hearth, BlastTrial.Setup setup, double basicity, String state, int tuyeres, boolean bell, boolean tapHole, boolean notch, boolean flare, Component refusal, boolean bellNear,
        boolean floorNear, int lowK, int highK) {
    public static final BlastState NONE = new BlastState(new BlastHearth(), new BlastTrial.Setup(0, 293, 7, 1e5, 293), Double.NaN, "unbuilt", 1, true, true, true, false,
            Component.empty(), true, true, 0, 0);

    public static BlastState of(BlastFurnaceBlockEntity furnace, Player viewer) {
        BlockPos bell = furnace.part(FurnacePartBlock.Part.BELL), tap = furnace.part(FurnacePartBlock.Part.TAP_HOLE);
        Component refusal = tap == null ? null : furnace.refusesTap(tap);
        Describing.FireReading reading = com.trtr.knowledge.Senses.fire(viewer, furnace.temperature());
        boolean read = reading.kind() != Describing.FireKind.COLOUR, slag = furnace.hearthSlag().totalMoles() > 1e-6;
        return new BlastState(furnace.hearth(), new BlastTrial.Setup(furnace.blastNow(), furnace.blastK(), furnace.height(), furnace.params().bodyJoulesPerK(), furnace.ambientK()),
                slag ? furnace.lastResult().basicity() : Double.NaN, furnace.stateKey(), furnace.tuyereCount(), bell != null, tap != null, furnace.part(FurnacePartBlock.Part.SLAG_NOTCH) != null,
                bell != null && furnace.getLevel().getBlockState(bell).getOptionalValue(FurnacePartBlock.LIT).orElse(false), refusal == null ? Component.empty() : refusal,
                bell != null && near(viewer, bell), near(viewer, furnace.getBlockPos()), read ? reading.lowK() : 0, read ? reading.highK() : 0);
    }

    /** 站在这里伸手（拿着长铲、钩子）够得着。炉子高，站在地上够不着料钟的就得爬上去。 */
    static boolean near(Player who, BlockPos part) {
        return !(who instanceof ServerPlayer) || who.canInteractWithBlock(part, 4);
    }

    // ---- 标签

    public CompoundTag write(net.minecraft.core.HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        BlastNbt.write(hearth, tag);
        tag.putInt("height", setup.height());
        tag.putDouble("body", setup.bodyJoulesPerK());
        tag.putInt("ambient", (int) Math.round(setup.ambientK()));
        tag.putDouble("ratio", Math.round(setup.ratio() * 50) / 50.0); // the shaft hunts a little: not worth a packet
        tag.putDouble("blast", Math.round(setup.blastK()));
        tag.putDouble("basicity", Double.isNaN(basicity) ? -1 : basicity); // a tag holding NaN never equals itself
        tag.putString("state", state);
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
        BlastHearth hearth = new BlastHearth();
        BlastNbt.read(tag, hearth);
        Component refusal = Component.Serializer.fromJson(tag.getString("refusal"), registries);
        return new BlastState(hearth, new BlastTrial.Setup(tag.getDouble("ratio"), tag.getDouble("blast"), tag.getInt("height"), tag.getDouble("body"), tag.getInt("ambient")),
                tag.getDouble("basicity") < 0 ? Double.NaN : tag.getDouble("basicity"), tag.getString("state"), tag.getInt("tuyeres"), tag.getBoolean("bell"),
                tag.getBoolean("tap_hole"), tag.getBoolean("notch"), tag.getBoolean("flare"), refusal == null ? Component.empty() : refusal, tag.getBoolean("bell_near"),
                tag.getBoolean("floor_near"), tag.getInt("low"), tag.getInt("high"));
    }

    // ---- 读出来的

    public double capacityMol() {
        return setup.height() * BlastHearth.LAYER_MOL;
    }

    public boolean lit() {
        return hearth.lit();
    }

    public boolean frozen() {
        return hearth.frozen();
    }

    public double ratio() {
        return setup.ratio();
    }

    /** 再加上手里这几份料以后的炉膛；装不下几份就少几份。 */
    public BlastHearth with(Mixture piece, int kind, int pieces) {
        BlastHearth more = hearth.copy();
        for (int i = 0; i < pieces && more.charge(piece, kind, capacityMol()); i++);
        return more;
    }

    public BlastTrial.Plan trial(BlastHearth burden, Mixture coke, Mixture flux) {
        return BlastTrial.plan(burden, setup, coke, flux);
    }
}
