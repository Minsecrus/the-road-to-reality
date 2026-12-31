package com.trtr.settler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import com.trtr.TRTR;
import com.trtr.process.ScribeRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.Filterable;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 抄书人（docs/048）：工位是一张诵经台（讲台），四周要有书架（{@link Library}）。从仓库取纸、墨、皮革，一页一页写，写满了就是一本附魔书，交回仓库。
 *
 * <ul>
 * <li>写什么：先照主人在讲台上订的（{@link ScribeDesk}）；没有订单，就在写得出的书里挨个数过去，仓库里没有的抄一本。</li>
 * <li>写得出什么：主人做成过的事（{@link ScribeBooks}）；写到几级、写得多快：书架（{@link ScribeRules}）。</li>
 * <li>进度记在讲台名下（{@link Desk}），只有真的写了一页才走，聚落停着的日子不算。</li>
 * </ul>
 * 正在抄的稿子摊在讲台上，看得见。"带徒弟"的凭据：主人背包里有过书。
 */
public final class ScribeJob extends Profession {
    public static final TagKey<Item> SHEETS = tag("scribe/sheets");
    public static final TagKey<Item> INK = tag("scribe/ink");
    public static final TagKey<Item> BINDING = tag("scribe/binding");
    private static final Predicate<ItemStack> SHEET = stack -> stack.is(SHEETS);
    private static final Predicate<ItemStack> INKS = stack -> stack.is(INK);
    private static final Predicate<ItemStack> COVER = stack -> stack.is(BINDING);
    private static final Predicate<ItemStack> MATERIAL = SHEET.or(INKS).or(COVER);
    /** 摊在讲台上的稿子的记号。 */
    private static final String DRAFT = "trtr_draft";

    ScribeJob() {
        super("scribe", 2);
    }

    private static TagKey<Item> tag(String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, path));
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(Blocks.LECTERN);
    }

    @Override
    public boolean proof(ItemStack stack) {
        return stack.is(Items.BOOK) || stack.is(ItemTags.BOOKSHELF_BOOKS);
    }

    @Override
    public Component objection(ServerLevel level, Settlement settlement, BlockPos station) {
        if (Settlements.residents(level, settlement).stream().anyMatch(other -> station.equals(other.workstation()))) {
            return Component.translatable("message.trtr.scribe_taken"); // one lectern, one pen
        }
        Library library = Library.around(level, station);
        return library.shelves() > 0 || !library.whole() ? null : Component.translatable("message.trtr.scribe_no_shelves", ScribeRules.REACH);
    }

    /** 一本 level 级的书用掉的东西。 */
    private static Need[] needs(Desk.Copy copy) {
        return new Need[] {new Need(SHEET, ScribeRules.SHEETS_PER_LEVEL * copy.level()), new Need(INKS, ScribeRules.INK_PER_LEVEL * copy.level()),
                new Need(COVER, ScribeRules.BINDING)};
    }

    /** 这本书现在写不写得出：手艺有，书架够。 */
    static boolean writable(ServerLevel level, Settlement settlement, Desk.Copy copy, int shelves) {
        ScribeBooks.Book book = ScribeBooks.books().get(copy.enchantment());
        Holder<Enchantment> enchantment = book == null ? null : ScribeBooks.enchantment(level.registryAccess(), copy.enchantment());
        return enchantment != null && copy.level() <= ScribeRules.highestLevel(shelves, ScribeBooks.costs(enchantment))
                && ScribeBooks.missing(level, settlement, book).isEmpty();
    }

    @Nullable
    private static Desk.Copy firstOrder(ServerLevel level, Settlement settlement, Desk desk, int shelves) {
        for (Desk.Copy order : desk.orders()) if (writable(level, settlement, order, shelves)) return order;
        return null;
    }

    /** 仓库里有的、别的讲台上正在抄的附魔书，各最高到第几级。 */
    private static Map<ResourceLocation, Integer> inHand(ServerLevel level, Settlement settlement) {
        Map<ResourceLocation, Integer> best = new HashMap<>();
        for (var handler : Store.handlers(level, settlement)) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                ItemStack stack = handler.getStackInSlot(slot);
                if (!stack.is(Items.ENCHANTED_BOOK)) continue;
                for (var entry : stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY).entrySet()) {
                    entry.getKey().unwrapKey().ifPresent(key -> best.merge(key.location(), entry.getIntValue(), Math::max));
                }
            }
        }
        for (Desk other : settlement.desks()) {
            if (other.current() != null) best.merge(other.current().enchantment(), other.current().level(), Math::max);
        }
        return best;
    }

    /** 没有订单：从上一本后面接着数，写得出、仓库里又没有（或者级数不如现在写得到的）的第一本。 */
    @Nullable
    private static Desk.Copy lacking(ServerLevel level, Settlement settlement, Desk desk, int shelves) {
        List<ResourceLocation> round = new ArrayList<>(ScribeBooks.books().keySet());
        Map<ResourceLocation, Integer> inHand = inHand(level, settlement);
        int from = round.indexOf(desk.last()) + 1;
        for (int index = 0; index < round.size(); index++) {
            ResourceLocation id = round.get((from + index) % round.size());
            Holder<Enchantment> enchantment = ScribeBooks.enchantment(level.registryAccess(), id);
            if (enchantment == null || !ScribeBooks.missing(level, settlement, ScribeBooks.books().get(id)).isEmpty()) continue;
            int best = ScribeRules.highestLevel(shelves, ScribeBooks.costs(enchantment));
            if (best > inHand.getOrDefault(id, 0)) return new Desk.Copy(id, best, false);
        }
        return null;
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        Settlement settlement = worker.settlement();
        if (settlement == null) return null;
        if (worker.carried(MATERIAL.negate()) > 0) {
            Task deposit = deposit(worker, level, MATERIAL);
            if (deposit != null) return deposit;
        }
        Library library = Library.around(level, station);
        if (!library.whole()) return null; // half the room is out of the running chunks: he would misjudge it
        if (library.shelves() == 0) {
            report(worker, level, "message.trtr.scribe_shelves_gone");
            return null;
        }
        Desk desk = settlement.openDesk(station);
        Desk.Copy order = firstOrder(level, settlement, desk, library.shelves());
        boolean ready = order != null && available(worker, level, needs(order));
        Desk.Copy current = desk.current();
        if (current != null && (current.ordered() || !ready || desk.aside() != null)) {
            return new Task(station, ScribeRules.PAGE_TICKS, () -> page(worker, level, station, desk));
        }
        if (current == null && !ready && desk.aside() != null) {
            return new Task(station, 20, () -> {
                desk.resume();
                settlement.setDirty();
                layOut(level, station, worker, desk.current());
            });
        }
        Desk.Copy next = order != null ? order : lacking(level, settlement, desk, library.shelves());
        if (next == null) {
            settled(worker);
            return worker.carriedCount() > 0 ? deposit(worker, level, stack -> false) : null;
        }
        Need[] needs = needs(next);
        if (!available(worker, level, needs)) {
            report(worker, level, "message.trtr.scribe_short");
            return null;
        }
        Task equip = equip(worker, level, MATERIAL, needs);
        if (equip != null) return equip;
        return new Task(station, 40, () -> {
            for (Need need : needs) if (worker.carried(need.what()) < need.count()) return;
            for (Need need : needs) for (int i = 0; i < need.count(); i++) worker.takeCarried(need.what());
            if (desk.current() != null) desk.setAside();
            desk.begin(next, 0);
            settlement.setDirty();
            settled(worker);
            layOut(level, station, worker, next);
        });
    }

    /** 写了一页。写满就装订好，揣在身上去交。 */
    private static void page(SettlerEntity worker, ServerLevel level, BlockPos station, Desk desk) {
        Settlement settlement = worker.settlement();
        Desk.Copy copy = desk.current();
        if (settlement == null || copy == null) return;
        Holder<Enchantment> enchantment = ScribeBooks.enchantment(level.registryAccess(), copy.enchantment());
        settlement.setDirty();
        if (enchantment == null) { // the mod it came from is gone
            desk.finish();
            clear(level, station);
            return;
        }
        if (!draftOn(level, station)) layOut(level, station, worker, copy);
        desk.write(ScribeRules.speed(Library.around(level, station).shelves()));
        level.playSound(null, station, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.6F, 1.0F);
        for (int i = 0; i < 4; i++) {
            BlockPos shelf = Library.anyShelf(level, station);
            // Count 0: the three numbers are the way the letter flies, from the shelf to the page.
            if (shelf != null) level.sendParticles(ParticleTypes.ENCHANT, station.getX() + 0.5, station.getY() + 1.8, station.getZ() + 0.5, 0,
                    shelf.getX() - station.getX(), shelf.getY() - station.getY() - 1.0, shelf.getZ() - station.getZ(), 1);
        }
        if (desk.pages() < ScribeRules.pages(enchantment.value().getMinCost(copy.level()))) return;
        desk.finish();
        clear(level, station);
        ItemStack book = ScribeBooks.copy(enchantment, copy.level());
        worker.carry(book);
        if (copy.ordered()) {
            Settlements.notify(level, settlement, Component.translatable("message.trtr.scribe_done", worker.getName(), Enchantment.getFullname(enchantment, copy.level())));
        }
    }

    // ---- 摊在讲台上的稿子

    /** 讲台上摊着的是抄书人的稿子，不是玩家自己放的书。 */
    static boolean draftOn(ServerLevel level, BlockPos station) {
        return level.getBlockEntity(station) instanceof LecternBlockEntity lectern
                && lectern.getBook().getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).contains(DRAFT);
    }

    static void layOut(ServerLevel level, BlockPos station, SettlerEntity worker, @Nullable Desk.Copy copy) {
        clear(level, station);
        BlockState state = level.getBlockState(station);
        Holder<Enchantment> enchantment = copy == null ? null : ScribeBooks.enchantment(level.registryAccess(), copy.enchantment());
        if (enchantment == null || !state.is(Blocks.LECTERN) || state.getValue(LecternBlock.HAS_BOOK)) return; // the owner's own book lies there: he writes on his knee
        ItemStack draft = new ItemStack(Items.WRITABLE_BOOK);
        CompoundTag mark = new CompoundTag();
        mark.putBoolean(DRAFT, true);
        draft.set(DataComponents.CUSTOM_DATA, CustomData.of(mark));
        draft.set(DataComponents.WRITABLE_BOOK_CONTENT, new WritableBookContent(List.of(Filterable.passThrough(
                Enchantment.getFullname(enchantment, copy.level()).getString() + "\n\n" + worker.getName().getString()))));
        LecternBlock.tryPlaceBook(worker, level, station, state, draft);
    }

    /** 收起稿子。 */
    static void clear(ServerLevel level, BlockPos station) {
        if (!draftOn(level, station) || !(level.getBlockEntity(station) instanceof LecternBlockEntity lectern)) return;
        lectern.setBook(ItemStack.EMPTY);
        LecternBlock.resetBookState(null, level, station, level.getBlockState(station), false);
    }
}
