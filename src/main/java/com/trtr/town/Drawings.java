package com.trtr.town;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

/** 全部测绘图，随存档。纸上只记第几号：一座厂房几千格，不该带在物品上满世界同步。 */
final class Drawings extends SavedData {
    private static final String NAME = "trtr_drawings";
    private static final Factory<Drawings> FACTORY = new Factory<>(Drawings::new, Drawings::load);

    private final Map<Integer, Drawing> all = new LinkedHashMap<>();
    private int last;

    static Drawings get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    @Nullable
    Drawing of(int id) {
        return all.get(id);
    }

    /** 照 a、b 两角之间此刻的样子画一张；里面没有人造的东西返回 null。 */
    @Nullable
    Drawing draw(ServerLevel level, BlockPos a, BlockPos b) {
        BlockPos low = BlockPos.min(a, b), high = BlockPos.max(a, b);
        List<Drawing.Cell> cells = Drawing.survey(level, low, high);
        if (cells.isEmpty()) return null;
        Drawing drawing = new Drawing(++last, new Vec3i(high.getX() - low.getX() + 1, high.getY() - low.getY() + 1, high.getZ() - low.getZ() + 1), cells);
        all.put(drawing.id(), drawing);
        setDirty();
        return drawing;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        all.values().forEach(drawing -> list.add(drawing.save()));
        tag.put("drawings", list);
        tag.putInt("last", last);
        return tag;
    }

    private static Drawings load(CompoundTag tag, HolderLookup.Provider registries) {
        Drawings drawings = new Drawings();
        for (Tag each : tag.getList("drawings", Tag.TAG_COMPOUND)) {
            Drawing drawing = Drawing.load((CompoundTag) each, registries.lookupOrThrow(Registries.BLOCK));
            drawings.all.put(drawing.id(), drawing);
        }
        drawings.last = tag.getInt("last");
        return drawings;
    }
}
