package com.trtr.settler;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.trtr.life.LifeModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 仓库的簿子：谁要了哪些料、正来拿（预留），哪样东西要常备多少（常备牌）。东西本身还在箱子里，簿子上只写归谁。
 *
 * <ul>
 * <li><b>预留</b>：工人动身之前先把这一趟要的料整份记在自己名下，别人——别的工人、集市、车夫、玩家的工作台——就当它不在。
 * 一份料不会两个人各拿一半、谁都开不了工。拿到手就划掉，过了 {@link #HOLD} 刻没来拿也划掉。供货合同要的料不记在这里，照合同算（{@link Contracts}）。</li>
 * <li><b>常备</b>：挂在仓库旗上的牌子，写着什么东西、多少件。低于这个数，管事去补、回程的车去捎；高出来的才往外卖、往外运；
 * 照订单做这样东西的匠人，够数了就歇手。</li>
 * </ul>
 * 家里的旗合起来是一处仓库（site 为 null），外面每面旗自成一处（{@link Store}）。
 */
public final class Stockroom {
    /** 说好来拿，这么多刻没来就不留了（两分钟）。他还要的话，每次打算下一步时会续上。 */
    public static final int HOLD = 2400;

    /** 一笔预留。 */
    public static final class Claim {
        final UUID who;
        final Component name;
        @Nullable
        final BlockPos site;
        final ItemStack sample;
        int count;
        final long until;

        Claim(UUID who, Component name, @Nullable BlockPos site, ItemStack sample, int count, long until) {
            this.who = who;
            this.name = name;
            this.site = site;
            this.sample = sample.copyWithCount(1);
            this.count = count;
            this.until = until;
        }

        public UUID who() {
            return who;
        }

        public Component name() {
            return name;
        }

        public ItemStack sample() {
            return sample;
        }

        public int count() {
            return count;
        }
    }

    /** 一块常备牌。 */
    public record Card(@Nullable BlockPos site, ItemStack sample, int keep) {
        /** 同一种东西就算，成色差一点没关系；矿块、晶体这类全看里面是什么的，名字也要一样。 */
        boolean matches(ItemStack stack) {
            return stack.is(sample.getItem()) && (!sample.is(SettlerModule.PRICED_BY_CONTENTS) || sample.getItem().getName(sample).equals(stack.getItem().getName(stack)));
        }
    }

    /** 维修工要的一样备件：几件，给哪台机器。 */
    public record Want(ItemStack sample, int count, Component why) {}

    private record Posted(BlockPos board, @Nullable BlockPos site, Want want) {}

    private final List<Claim> claims = new ArrayList<>();
    /** 各处检修牌挂出来要的，修好了、不缺了就撤。 */
    private final List<Posted> posted = new ArrayList<>();
    private final List<Card> cards = new ArrayList<>();
    private final Runnable changed;

    Stockroom(Runnable changed) {
        this.changed = changed;
    }

    /** 是不是簿子上写的那样东西：食物不看哪天做的，日子过去它还是它。 */
    static boolean same(ItemStack a, ItemStack b) {
        if (!a.is(b.getItem())) return false;
        if (ItemStack.isSameItemSameComponents(a, b)) return true;
        if (!a.has(LifeModule.MADE_DAY.get()) && !b.has(LifeModule.MADE_DAY.get())) return false;
        ItemStack left = a.copy(), right = b.copy();
        left.remove(LifeModule.MADE_DAY.get());
        right.remove(LifeModule.MADE_DAY.get());
        return ItemStack.isSameItemSameComponents(left, right);
    }

    // ---- 预留

    public List<Claim> claims() {
        return List.copyOf(claims);
    }

    /** site 那处仓库里，除了 taker 以外的人留着的。 */
    List<Claim> others(@Nullable BlockPos site, @Nullable UUID taker, long now) {
        if (claims.removeIf(claim -> claim.until < now || claim.count <= 0)) changed.run();
        if (claims.isEmpty()) return List.of();
        return claims.stream().filter(claim -> Objects.equals(claim.site, site) && !claim.who.equals(taker)).toList();
    }

    /** who 重新说要这些：以前说的作废。 */
    void claim(UUID who, List<Claim> wanted) {
        claims.removeIf(claim -> claim.who.equals(who));
        claims.addAll(wanted);
        changed.run();
    }

    void release(UUID who) {
        if (claims.removeIf(claim -> claim.who.equals(who))) changed.run();
    }

    /** who 从 site 拿走了 count 件：他名下的划掉。 */
    void taken(UUID who, @Nullable BlockPos site, ItemStack stack, int count) {
        int left = count;
        for (Claim claim : claims) {
            if (left <= 0) break;
            if (!claim.who.equals(who) || !Objects.equals(claim.site, site) || !same(claim.sample, stack)) continue;
            int part = Math.min(left, claim.count);
            claim.count -= part;
            left -= part;
        }
        claims.removeIf(claim -> claim.count <= 0);
        changed.run();
    }

    // ---- 常备牌

    public List<Card> cards() {
        return List.copyOf(cards);
    }

    /** site 那处要留住、要补齐的：挂着的常备牌，和检修牌上要的备件。 */
    List<Card> cards(@Nullable BlockPos site) {
        List<Card> here = new ArrayList<>(cards.stream().filter(card -> Objects.equals(card.site(), site)).toList());
        for (Posted each : posted) {
            if (!Objects.equals(each.site, site)) continue;
            Card same = here.stream().filter(card -> card.matches(each.want.sample())).findFirst().orElse(null);
            if (same != null) here.remove(same);
            here.add(new Card(site, each.want.sample(), (same == null ? 0 : same.keep()) + each.want.count()));
        }
        return here;
    }

    /** board 那块检修牌此刻要的备件，换掉它上次要的；记在 store 那处仓库名下。 */
    public void want(BlockPos board, @Nullable Store store, List<Want> wants) {
        List<Posted> now = store == null ? List.of() : wants.stream().map(want -> new Posted(board.immutable(), store.site(), want)).toList();
        List<Posted> before = posted.stream().filter(each -> each.board.equals(board)).toList();
        boolean same = before.size() == now.size();
        for (int i = 0; i < now.size() && same; i++) {
            same = before.get(i).want.count() == now.get(i).want.count() && ItemStack.isSameItemSameComponents(before.get(i).want.sample(), now.get(i).want.sample());
        }
        if (same) return;
        posted.removeAll(before);
        posted.addAll(now);
        changed.run();
    }

    /** site 那处仓库里，检修牌在要的。 */
    List<Want> wants(@Nullable BlockPos site) {
        return posted.stream().filter(each -> Objects.equals(each.site, site)).map(Posted::want).toList();
    }

    /** 挂一块牌；这处仓库里同一样东西原来的牌换下来，返回换下的那块。 */
    @Nullable
    Card hang(Card card) {
        Card old = cards.stream().filter(each -> Objects.equals(each.site(), card.site()) && each.matches(card.sample())).findFirst().orElse(null);
        cards.remove(old);
        cards.add(card);
        changed.run();
        return old;
    }

    /** 摘下 site 那处最后挂的一块；没有返回 null。 */
    @Nullable
    Card unhang(@Nullable BlockPos site) {
        for (Card card : cards.reversed()) {
            if (!Objects.equals(card.site(), site)) continue;
            cards.remove(card);
            changed.run();
            return card;
        }
        return null;
    }

    // ---- 存档

    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        ListTag held = new ListTag();
        for (Claim claim : claims) {
            CompoundTag each = new CompoundTag();
            each.putUUID("who", claim.who);
            each.putString("name", Component.Serializer.toJson(claim.name, registries));
            if (claim.site != null) each.putLong("site", claim.site.asLong());
            each.put("sample", claim.sample.save(registries));
            each.putInt("count", claim.count);
            each.putLong("until", claim.until);
            held.add(each);
        }
        tag.put("claims", held);
        ListTag hung = new ListTag();
        for (Card card : cards) {
            CompoundTag each = new CompoundTag();
            if (card.site() != null) each.putLong("site", card.site().asLong());
            each.put("sample", card.sample().save(registries));
            each.putInt("keep", card.keep());
            hung.add(each);
        }
        tag.put("cards", hung);
        ListTag asked = new ListTag();
        for (Posted each : posted) {
            CompoundTag entry = new CompoundTag();
            entry.putLong("board", each.board.asLong());
            if (each.site != null) entry.putLong("site", each.site.asLong());
            entry.put("sample", each.want.sample().save(registries));
            entry.putInt("count", each.want.count());
            entry.putString("why", Component.Serializer.toJson(each.want.why(), registries));
            asked.add(entry);
        }
        tag.put("wants", asked);
        return tag;
    }

    void load(CompoundTag tag, HolderLookup.Provider registries) {
        for (Tag entry : tag.getList("claims", Tag.TAG_COMPOUND)) {
            CompoundTag each = (CompoundTag) entry;
            ItemStack sample = ItemStack.parseOptional(registries, each.getCompound("sample"));
            Component name = Component.Serializer.fromJson(each.getString("name"), registries);
            if (!sample.isEmpty()) claims.add(new Claim(each.getUUID("who"), name == null ? Component.empty() : name, site(each), sample, each.getInt("count"), each.getLong("until")));
        }
        for (Tag entry : tag.getList("cards", Tag.TAG_COMPOUND)) {
            CompoundTag each = (CompoundTag) entry;
            ItemStack sample = ItemStack.parseOptional(registries, each.getCompound("sample"));
            if (!sample.isEmpty()) cards.add(new Card(site(each), sample, each.getInt("keep")));
        }
        for (Tag entry : tag.getList("wants", Tag.TAG_COMPOUND)) {
            CompoundTag each = (CompoundTag) entry;
            ItemStack sample = ItemStack.parseOptional(registries, each.getCompound("sample"));
            Component why = Component.Serializer.fromJson(each.getString("why"), registries);
            if (!sample.isEmpty()) posted.add(new Posted(BlockPos.of(each.getLong("board")), site(each), new Want(sample, each.getInt("count"), why == null ? Component.empty() : why)));
        }
    }

    @Nullable
    private static BlockPos site(CompoundTag tag) {
        return tag.contains("site") ? BlockPos.of(tag.getLong("site")) : null;
    }
}
