package com.trtr.showcase;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * What the world remembers about its exhibition: where it stands, which layout it was built with, what is on show and
 * which blocks every rig is made of. Later runs diff against this to add what was registered since, and the audit
 * compares the rigs with it.
 */
public final class ShowcaseData extends SavedData {
    public static final String NAME = "trtr_showcase";
    public static final Factory<ShowcaseData> FACTORY = new Factory<>(ShowcaseData::new, ShowcaseData::load);

    /** One block a rig was built of, for the audit. */
    public record RigBlock(long pos, String block, String rig) {}

    private BlockPos origin;
    private int layoutVersion;
    private final TreeSet<String> exhibited = new TreeSet<>();
    private final Map<String, Integer> galleryDepth = new LinkedHashMap<>();
    private final Map<String, List<RigBlock>> rigBlocks = new LinkedHashMap<>();
    private final Map<String, List<String>> hallIds = new LinkedHashMap<>();

    public static ShowcaseData get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    public BlockPos origin() {
        return origin;
    }

    public void setOrigin(BlockPos origin) {
        this.origin = origin;
        setDirty();
    }

    public int layoutVersion() {
        return layoutVersion;
    }

    public void setLayoutVersion(int version) {
        this.layoutVersion = version;
        setDirty();
    }

    /** Registry ids (blocks and items) that have been put on show. */
    public TreeSet<String> exhibited() {
        return exhibited;
    }

    public int galleryDepth(Hall hall) {
        return galleryDepth.getOrDefault(hall.key(), 0);
    }

    public void setGalleryDepth(Hall hall, int depth) {
        galleryDepth.put(hall.key(), depth);
        setDirty();
    }

    public List<RigBlock> rigBlocks(Hall hall) {
        return rigBlocks.computeIfAbsent(hall.key(), key -> new ArrayList<>());
    }

    /** The ids shown in a hall the last time it was built. */
    public List<String> hallIds(Hall hall) {
        return hallIds.computeIfAbsent(hall.key(), key -> new ArrayList<>());
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        if (origin != null) tag.putLong("origin", origin.asLong());
        tag.putInt("layout_version", layoutVersion);
        ListTag ids = new ListTag();
        exhibited.forEach(id -> ids.add(StringTag.valueOf(id)));
        tag.put("exhibited", ids);
        CompoundTag halls = new CompoundTag();
        for (Hall hall : Hall.values()) {
            CompoundTag one = new CompoundTag();
            one.putInt("gallery_depth", galleryDepth(hall));
            ListTag shown = new ListTag();
            hallIds(hall).forEach(id -> shown.add(StringTag.valueOf(id)));
            one.put("ids", shown);
            ListTag rigs = new ListTag();
            for (RigBlock block : rigBlocks(hall)) {
                CompoundTag entry = new CompoundTag();
                entry.putLong("pos", block.pos());
                entry.putString("block", block.block());
                entry.putString("rig", block.rig());
                rigs.add(entry);
            }
            one.put("rig_blocks", rigs);
            halls.put(hall.key(), one);
        }
        tag.put("halls", halls);
        return tag;
    }

    private static ShowcaseData load(CompoundTag tag, HolderLookup.Provider registries) {
        ShowcaseData data = new ShowcaseData();
        if (tag.contains("origin")) data.origin = BlockPos.of(tag.getLong("origin"));
        data.layoutVersion = tag.getInt("layout_version");
        for (Tag id : tag.getList("exhibited", Tag.TAG_STRING)) data.exhibited.add(id.getAsString());
        CompoundTag halls = tag.getCompound("halls");
        for (Hall hall : Hall.values()) {
            if (!halls.contains(hall.key())) continue;
            CompoundTag one = halls.getCompound(hall.key());
            data.galleryDepth.put(hall.key(), one.getInt("gallery_depth"));
            for (Tag id : one.getList("ids", Tag.TAG_STRING)) data.hallIds(hall).add(id.getAsString());
            for (Tag raw : one.getList("rig_blocks", Tag.TAG_COMPOUND)) {
                CompoundTag entry = (CompoundTag) raw;
                data.rigBlocks(hall).add(new RigBlock(entry.getLong("pos"), entry.getString("block"), entry.getString("rig")));
            }
        }
        return data;
    }
}
