package com.trtr.settler;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 一张抄书的讲台，跟聚落一起存盘：正在抄哪一本、抄了几页，后面排着什么。记在讲台名下而不是人名下，换一个抄书人接着写。
 * 进度只在他真的写了一页时才走，聚落停着的日子不会自己长出书来。
 */
public final class Desk {
    /** 一本要抄的书。ordered 是主人订的，否则是他自己挑的。 */
    public record Copy(ResourceLocation enchantment, int level, boolean ordered) {
        CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            tag.putString("enchantment", enchantment.toString());
            tag.putInt("level", level);
            tag.putBoolean("ordered", ordered);
            return tag;
        }

        @Nullable
        static Copy load(CompoundTag tag) {
            ResourceLocation id = ResourceLocation.tryParse(tag.getString("enchantment"));
            return id == null || tag.getInt("level") < 1 ? null : new Copy(id, tag.getInt("level"), tag.getBoolean("ordered"));
        }
    }

    private final BlockPos pos;
    private final List<Copy> orders = new ArrayList<>();
    @Nullable
    private Copy current;
    private double pages;
    /** 自己挑的那本抄到一半，主人的订单来了：先放在一边，纸墨已经用上了。 */
    @Nullable
    private Copy aside;
    private double asidePages;
    /** 自己挑书时上一次挑到哪一本，下一次从它后面接着数。 */
    @Nullable
    private ResourceLocation last;

    Desk(BlockPos pos) {
        this.pos = pos.immutable();
    }

    public BlockPos pos() {
        return pos;
    }

    public List<Copy> orders() {
        return Collections.unmodifiableList(orders);
    }

    void order(Copy copy) {
        orders.add(copy);
    }

    /**
     * 撤掉单子上的一本，说的是哪一本书，不是单子上的第几行。同一张讲台前站着两个玩家时，
     * 一个人撤过一本以后另一个人屏幕上的行号就错位了（界面每两秒才来问一次），按行撤会撤掉另一本。
     * 同样的一本订了两回，撤哪一回都一样。
     */
    void cancel(ResourceLocation enchantment, int level) {
        for (int i = 0; i < orders.size(); i++) {
            Copy copy = orders.get(i);
            if (copy.enchantment().equals(enchantment) && copy.level() == level) {
                orders.remove(i);
                return;
            }
        }
    }

    /** 正在抄的；没有是 null。 */
    @Nullable
    public Copy current() {
        return current;
    }

    /** 正在抄的这本写了几页。 */
    public double pages() {
        return pages;
    }

    @Nullable
    Copy aside() {
        return aside;
    }

    @Nullable
    ResourceLocation last() {
        return last;
    }

    /** 纸墨备齐，开始抄。主人订的从单子上划掉。 */
    public void begin(Copy copy, double written) {
        current = copy;
        pages = written;
        if (copy.ordered()) orders.remove(copy);
        else last = copy.enchantment();
    }

    void write(double count) {
        pages += count;
    }

    /** 自己挑的那本先放下。 */
    void setAside() {
        aside = current;
        asidePages = pages;
        current = null;
        pages = 0;
    }

    /** 放下的那本接着抄。 */
    void resume() {
        current = aside;
        pages = asidePages;
        aside = null;
    }

    void finish() {
        current = null;
        pages = 0;
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.put("pos", NbtUtils.writeBlockPos(pos));
        ListTag list = new ListTag();
        orders.forEach(copy -> list.add(copy.save()));
        tag.put("orders", list);
        if (current != null) tag.put("current", current.save());
        tag.putDouble("pages", pages);
        if (aside != null) tag.put("aside", aside.save());
        tag.putDouble("aside_pages", asidePages);
        if (last != null) tag.putString("last", last.toString());
        return tag;
    }

    static Desk load(CompoundTag tag) {
        Desk desk = new Desk(NbtUtils.readBlockPos(tag, "pos").orElse(BlockPos.ZERO));
        for (Tag each : tag.getList("orders", Tag.TAG_COMPOUND)) {
            Copy copy = Copy.load((CompoundTag) each);
            if (copy != null) desk.orders.add(copy);
        }
        if (tag.contains("current")) desk.current = Copy.load(tag.getCompound("current"));
        desk.pages = tag.getDouble("pages");
        if (tag.contains("aside")) desk.aside = Copy.load(tag.getCompound("aside"));
        desk.asidePages = tag.getDouble("aside_pages");
        if (tag.contains("last")) desk.last = ResourceLocation.tryParse(tag.getString("last"));
        return desk;
    }
}
