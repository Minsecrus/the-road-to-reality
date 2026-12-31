package com.trtr.settler;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import com.trtr.process.WatchRules;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

/**
 * 一口值班钟和守它的班子，跟聚落一起存盘。人在哪儿、谁在值、为什么断了都记在这里，
 * 所以钟和人的区块都没加载时照样知道该叫谁起来（{@link Watches}）。
 */
public final class Watch {
    private static final long NEVER = Long.MIN_VALUE / 2;

    /** 值班断了的原因，译文键 {@code watch_stop.trtr.<名字>}。 */
    public enum Stop {
        /** 上一班的人要睡觉，没有别人。 */
        RELIEF,
        FOOD, PAY, BED,
        /** 聚落不全在这一片里，钟旁边又没有床。 */
        BUNK,
        SICK, GONE,
        /** 接连几个小时没人打钟。 */
        CLOCK;

        public String key() {
            return "watch_stop.trtr." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    static final class Man {
        final UUID id;
        /** 最近站过的一班。 */
        long last = NEVER;
        /** 最近一次看见他在哪儿：叫班时加载的就是这里。 */
        BlockPos at;
        /** 上次当值没打上钟，或者人找不着：没有玩家在场就不再指望他。 */
        boolean strayed;

        Man(UUID id, BlockPos at) {
            this.id = id;
            this.at = at.immutable();
        }
    }

    final BlockPos post;
    final List<Man> men = new ArrayList<>();
    @Nullable
    UUID onDuty;
    /** {@link #onDuty} 站的是第几班。 */
    long shift = NEVER;
    /** 哪一班叫过、没叫到人。 */
    long called = NEVER;
    /** 为什么断着；null 是在值，或者正在换班。 */
    @Nullable
    Stop why;
    /** 说的是谁。 */
    @Nullable
    UUID about;
    /** 已经告诉过主人的原因；开始值班的消息说过没有。 */
    @Nullable
    Stop told;
    boolean announced;
    /** 钟旁边有几张给班子睡的带顶的床，排在前面的人先睡（{@link Watches#countBunks}）。 */
    int bunks;

    // ---- 不存档
    /** 多少刻没人打钟；当值的人多少刻找不着；断了以后多少刻不再看。 */
    int quiet;
    int missing;
    int pause;
    boolean struck;

    Watch(BlockPos post) {
        this.post = post.immutable();
    }

    public BlockPos post() {
        return post;
    }

    @Nullable
    public UUID onDuty() {
        return onDuty;
    }

    @Nullable
    public Stop why() {
        return why;
    }

    @Nullable
    Man man(@Nullable UUID id) {
        for (Man man : men) if (man.id.equals(id)) return man;
        return null;
    }

    /** 他在钟旁边有床。 */
    boolean bunks(UUID id) {
        for (int i = 0; i < Math.min(bunks, men.size()); i++) if (men.get(i).id.equals(id)) return true;
        return false;
    }

    /** 这一班歇够了的人，歇得最久的在前。 */
    List<Man> rested(long shift) {
        return men.stream().filter(man -> WatchRules.rested(man.last, shift)).sorted(Comparator.comparingLong(man -> man.last)).toList();
    }

    void take(Man man, long shift) {
        onDuty = man.id;
        this.shift = man.last = shift;
        why = null;
        about = null;
        quiet = missing = 0;
        struck = false;
    }

    void stop(Stop why, @Nullable UUID about) {
        onDuty = null;
        this.why = why;
        this.about = about;
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.put("post", NbtUtils.writeBlockPos(post));
        ListTag crew = new ListTag();
        for (Man man : men) {
            CompoundTag line = new CompoundTag();
            line.putUUID("id", man.id);
            line.putLong("last", man.last);
            line.put("at", NbtUtils.writeBlockPos(man.at));
            line.putBoolean("strayed", man.strayed);
            crew.add(line);
        }
        tag.put("men", crew);
        if (onDuty != null) tag.putUUID("on_duty", onDuty);
        tag.putLong("shift", shift);
        tag.putLong("called", called);
        if (why != null) tag.putString("why", why.name());
        if (about != null) tag.putUUID("about", about);
        if (told != null) tag.putString("told", told.name());
        tag.putBoolean("announced", announced);
        tag.putInt("bunks", bunks);
        return tag;
    }

    static Watch load(CompoundTag tag) {
        Watch watch = new Watch(NbtUtils.readBlockPos(tag, "post").orElse(BlockPos.ZERO));
        for (Tag each : tag.getList("men", Tag.TAG_COMPOUND)) {
            CompoundTag line = (CompoundTag) each;
            Man man = new Man(line.getUUID("id"), NbtUtils.readBlockPos(line, "at").orElse(watch.post));
            man.last = line.getLong("last");
            man.strayed = line.getBoolean("strayed");
            watch.men.add(man);
        }
        if (tag.hasUUID("on_duty")) watch.onDuty = tag.getUUID("on_duty");
        watch.shift = tag.getLong("shift");
        watch.called = tag.getLong("called");
        if (tag.contains("why")) watch.why = Stop.valueOf(tag.getString("why"));
        if (tag.hasUUID("about")) watch.about = tag.getUUID("about");
        if (tag.contains("told")) watch.told = Stop.valueOf(tag.getString("told"));
        watch.announced = tag.getBoolean("announced");
        watch.bunks = tag.getInt("bunks");
        return watch;
    }
}
