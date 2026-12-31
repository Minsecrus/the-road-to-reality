package com.trtr.settler;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.trtr.crafting.KnappingMenu;
import com.trtr.process.SettlerRules;
import com.trtr.process.TradeRules;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 交易界面背后的菜单（docs/021 四"集市：价格显示、交易界面"；行商）。对手是一位行商，或者一个集市摊位背后的公共仓库。
 *
 * <ul>
 * <li>上面是对方的货（一页 {@value #OFFERS} 种，格子里的数量是存量）：点一下买一件，钱从账上扣。行商牵来的牲口也在里面，
 * 买下就牵到手里（{@link Livestock}）。</li>
 * <li>把东西放进"卖出"格，按"卖出"：行商按本地价收下；集市上是放进公共仓库（放不下就不收），按本地价记账。</li>
 * <li>"找零"：把账上的余额换成小钱（盐、布、铜环，标签 {@code trtr:settler/small_change}）拿走，从值钱的找起，
 * 对方手头有多少找多少，找不开的零头留在账上（{@link TradeRules#change}）。</li>
 * </ul>
 * 账（docs/021 六）：聚落的建立者和授权名单里的人用聚落的公账；别人用自己在这个聚落的私账，
 * 而且集市要到人口 {@link SettlerRules#MARKET_POPULATION} 才对外人开张。价钱都在服务端算，客户端只显示。
 */
public class TradeMenu extends AbstractContainerMenu {
    public static final int OFFERS = 12;
    /** 按钮号：0～11 买这一页的第几种货，{@value #SELL} 卖出，{@value #CHANGE} 找零。 */
    public static final int SELL = 100;
    public static final int CHANGE = 101;
    /** 货不止 {@value #OFFERS} 种时翻页。 */
    public static final int PREVIOUS = 102;
    public static final int NEXT = 103;
    /** 集市最多摆这么多种。 */
    private static final int STALL_KINDS = 4 * OFFERS;
    private static final int DATA = 2 * OFFERS + 7;
    private static final int BALANCE = 2 * OFFERS;
    private static final int SELL_VALUE = 2 * OFFERS + 2;
    private static final int OPEN = 2 * OFFERS + 4;
    private static final int PAGE = 2 * OFFERS + 5;
    private static final int PAGES = 2 * OFFERS + 6;
    private static final double REACH = 8.0;

    private final Container offers = new SimpleContainer(OFFERS);
    private final SimpleContainer selling = new SimpleContainer(1);
    private final ContainerData data;
    private final Player player;
    @Nullable
    private final Settlement settlement;
    @Nullable
    private final SettlerEntity trader;
    @Nullable
    private final BlockPos stall;
    /** 集市这一面：格子对应的是仓库里的哪种物品。 */
    private final List<ItemStack> stallGoods = new ArrayList<>();

    /** 客户端。 */
    public TradeMenu(int id, Inventory inventory) {
        this(id, inventory, null, null, null, new SimpleContainerData(DATA));
    }

    private TradeMenu(int id, Inventory inventory, @Nullable Settlement settlement, @Nullable SettlerEntity trader,
            @Nullable BlockPos stall, ContainerData data) {
        super(SettlerModule.TRADE_MENU.get(), id);
        this.player = inventory.player;
        this.settlement = settlement;
        this.trader = trader;
        this.stall = stall;
        this.data = data;
        // Where the slots stand is painted into textures/gui/container/trade.png (trade_background in the settlement painter).
        for (int index = 0; index < OFFERS; index++) {
            addSlot(new Slot(offers, index, 10 + index % 6 * 28, 18 + index / 6 * 32) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }

                @Override
                public boolean mayPickup(Player who) {
                    return false;
                }
            });
        }
        addSlot(new Slot(selling, 0, 10, 88));
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, column + row * 9 + 9, 8 + column * 18, 137 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) {
            addSlot(new Slot(inventory, column, 8 + column * 18, 195));
        }
        addDataSlots(data);
        refresh();
    }

    /** 和行商做买卖。 */
    public static TradeMenu withTrader(int id, Inventory inventory, Settlement settlement, SettlerEntity trader) {
        return new TradeMenu(id, inventory, settlement, trader, null, new SimpleContainerData(DATA));
    }

    /** 在集市摊位上和公共仓库做买卖。 */
    public static TradeMenu atStall(int id, Inventory inventory, Settlement settlement, BlockPos stall) {
        return new TradeMenu(id, inventory, settlement, null, stall.immutable(), new SimpleContainerData(DATA));
    }

    public static void openTrader(ServerPlayer player, Settlement settlement, SettlerEntity trader) {
        player.openMenu(new SimpleMenuProvider((id, inventory, ignored) -> withTrader(id, inventory, settlement, trader),
                Component.translatable("menu.trtr.trade.trader")));
    }

    public static void openStall(ServerPlayer player, Settlement settlement, BlockPos stall) {
        player.openMenu(new SimpleMenuProvider((id, inventory, ignored) -> atStall(id, inventory, settlement, stall),
                Component.translatable("menu.trtr.trade.stall")));
    }

    // ---- 两端都读的数（服务端写进 data，客户端显示）

    private static int cents(double value) {
        return Double.isFinite(value) ? (int) Math.min(Integer.MAX_VALUE / 2, Math.round(Math.max(0, value) * 100)) : 0;
    }

    private void put(int index, double value) {
        int cents = cents(value);
        data.set(index, cents >> 15);
        data.set(index + 1, cents & 0x7fff);
    }

    private double read(int index) {
        return ((data.get(index) << 15) | (data.get(index + 1) & 0x7fff)) / 100.0;
    }

    /** 第 index 种货的单价。 */
    public double price(int index) {
        return read(2 * index);
    }

    /** 这个玩家账上的余额。 */
    public double balance() {
        return read(BALANCE);
    }

    /** "卖出"格里的东西值多少；对方不收是 0。 */
    public double sellValue() {
        return read(SELL_VALUE);
    }

    /** 这个玩家此刻能不能在这里做买卖（集市对外人要到 30 人）。 */
    public boolean open() {
        return data.get(OPEN) == 1;
    }

    /** 第几页（从 0 起）、一共几页。 */
    public int page() {
        return data.get(PAGE);
    }

    public int pages() {
        return Math.max(1, data.get(PAGES));
    }

    public ItemStack offer(int index) {
        return offers.getItem(index);
    }

    public ItemStack sellingStack() {
        return selling.getItem(0);
    }

    // ---- 服务端

    private ServerLevel level() {
        return (ServerLevel) player.level();
    }

    private boolean permitted() {
        if (settlement == null) return false;
        return trader != null ? settlement.canManage(player)
                : settlement.canManage(player) || settlement.population() >= SettlerRules.MARKET_POPULATION;
    }

    /** 重算货架、价钱和余额。每次买卖之后、以及每刻广播之前调用。 */
    public void refresh() {
        if (settlement == null || player.level().isClientSide()) return;
        ServerLevel level = level();
        stallGoods.clear();
        if (trader == null) {
            // The stall: the kinds of thing in the communal store that have a price.
            Map<Object, ItemStack> kinds = new LinkedHashMap<>();
            for (var handler : Store.handlers(level, settlement)) {
                for (int slot = 0; slot < handler.getSlots(); slot++) {
                    ItemStack stack = handler.getStackInSlot(slot);
                    if (stack.isEmpty() || stack.is(SettlerModule.COIN.get())) continue;
                    // Books are told apart by what is written in them.
                    Object kind = stack.is(net.minecraft.world.item.Items.ENCHANTED_BOOK) ? stack.getComponentsPatch() : stack.getItem();
                    ItemStack seen = kinds.get(kind);
                    if (seen != null) {
                        seen.setCount(Math.min(seen.getMaxStackSize(), seen.getCount() + stack.getCount()));
                    } else if (kinds.size() < STALL_KINDS && Double.isFinite(Prices.local(level, settlement, stack))) {
                        kinds.put(kind, stack.copy());
                    }
                }
            }
            stallGoods.addAll(kinds.values());
        }
        int pages = Math.max(1, ((trader != null ? trader.offers().size() : stallGoods.size()) + OFFERS - 1) / OFFERS);
        int page = Math.min(data.get(PAGE), pages - 1);
        data.set(PAGE, page);
        data.set(PAGES, pages);
        for (int slot = 0; slot < OFFERS; slot++) {
            int index = page * OFFERS + slot;
            ItemStack shown = ItemStack.EMPTY;
            double price = 0;
            if (trader != null) {
                if (index < trader.offers().size() && !trader.offers().get(index).stack().isEmpty()) {
                    SettlerEntity.Offer offer = trader.offers().get(index);
                    shown = offer.stack().copy();
                    price = Trading.price(level, settlement, offer);
                }
            } else if (index < stallGoods.size()) {
                shown = stallGoods.get(index).copy();
                price = Prices.local(level, settlement, shown);
            }
            offers.setItem(slot, shown);
            put(2 * slot, price);
        }
        put(BALANCE, settlement.balance(player.getUUID()));
        put(SELL_VALUE, valueOf(selling.getItem(0)));
        data.set(OPEN, permitted() ? 1 : 0);
    }

    /** 对方肯为这一叠出多少；不收是 NaN。 */
    private double valueOf(ItemStack stack) {
        if (stack.isEmpty() || settlement == null) return Double.NaN;
        ServerLevel level = level();
        double unit = stack.is(SettlerModule.COIN.get()) ? Coins.value(stack, Settlements.civLevel(level, settlement))
                : Prices.local(level, settlement, stack);
        return Double.isFinite(unit) && unit > 0 ? unit * stack.getCount() : Double.NaN;
    }

    @Override
    public void broadcastChanges() {
        refresh();
        super.broadcastChanges();
    }

    @Override
    public boolean clickMenuButton(Player who, int button) {
        if (who.level().isClientSide() || settlement == null || !stillValid(who) || !permitted()) return false;
        boolean done = button == SELL ? sell() : button == CHANGE ? change() : button == PREVIOUS || button == NEXT ? turn(button)
                : button >= 0 && button < OFFERS && buy(page() * OFFERS + button);
        refresh();
        broadcastChanges();
        return done;
    }

    private boolean turn(int button) {
        int page = page() + (button == NEXT ? 1 : -1);
        if (page < 0 || page >= pages()) return false;
        data.set(PAGE, page);
        return true;
    }

    private boolean buy(int index) {
        ServerLevel level = level();
        double balance = settlement.balance(player.getUUID());
        if (trader != null) {
            if (index >= trader.offers().size()) return false;
            SettlerEntity.Offer offer = trader.offers().get(index);
            if (Livestock.typeOf(offer.stack()) != null) return Trading.buyAnimal(level, settlement, trader, offer, player) != null;
            double price = Trading.price(level, settlement, offer);
            if (offer.stack().isEmpty() || !TradeRules.canAfford(balance, price)) return false;
            settlement.addBalance(player.getUUID(), -price);
            KnappingMenu.give(player, offer.stack().split(1));
            return true;
        }
        if (index >= stallGoods.size()) return false;
        ItemStack kind = stallGoods.get(index);
        double price = Prices.local(level, settlement, kind);
        if (!TradeRules.canAfford(balance, price)) return false;
        List<ItemStack> taken = Store.take(level, settlement, stack -> ItemStack.isSameItemSameComponents(stack, kind), 1);
        if (taken.isEmpty()) return false;
        settlement.addBalance(player.getUUID(), -price);
        KnappingMenu.give(player, taken.get(0));
        return true;
    }

    private boolean sell() {
        ItemStack stack = selling.getItem(0);
        double value = valueOf(stack);
        if (!Double.isFinite(value)) return false;
        if (trader == null) {
            // The stall takes it into the communal store; what does not fit is not bought.
            ItemStack rest = Store.insert(level(), settlement, stack.copy());
            int sold = stack.getCount() - rest.getCount();
            if (sold <= 0) return false;
            value = value * sold / stack.getCount();
            selling.setItem(0, rest);
        } else {
            selling.setItem(0, ItemStack.EMPTY);
        }
        settlement.addBalance(player.getUUID(), value);
        return true;
    }

    /** 把余额找成小钱。行商从自己的钱袋里找，集市从公共仓库里找。 */
    private boolean change() {
        ServerLevel level = level();
        int civ = Settlements.civLevel(level, settlement);
        Container till = trader != null ? trader.till() : null;
        Map<String, Double> values = new LinkedHashMap<>();
        Map<String, Integer> available = new LinkedHashMap<>();
        Map<String, ItemStack> samples = new LinkedHashMap<>();
        java.util.function.Consumer<ItemStack> count = stack -> {
            if (stack.isEmpty() || !stack.is(SettlerModule.SMALL_CHANGE)) return;
            double value = Prices.base(stack, civ);
            if (!Double.isFinite(value) || value <= 0) return;
            String id = Store.id(stack);
            values.put(id, value);
            available.merge(id, stack.getCount(), Integer::sum);
            samples.putIfAbsent(id, stack.copyWithCount(1));
        };
        if (till != null) {
            for (int slot = 0; slot < till.getContainerSize(); slot++) count.accept(till.getItem(slot));
        } else {
            for (var handler : Store.handlers(level, settlement)) {
                for (int slot = 0; slot < handler.getSlots(); slot++) count.accept(handler.getStackInSlot(slot));
            }
        }
        TradeRules.Change change = TradeRules.change(settlement.balance(player.getUUID()), values, available);
        if (change.pieces().isEmpty()) return false;
        double paid = 0;
        for (Map.Entry<String, Integer> piece : change.pieces().entrySet()) {
            ItemStack sample = samples.get(piece.getKey());
            int given = 0;
            if (till != null) {
                for (int slot = 0; slot < till.getContainerSize() && given < piece.getValue(); slot++) {
                    if (ItemStack.isSameItemSameComponents(till.getItem(slot), sample)) {
                        given += till.removeItem(slot, piece.getValue() - given).getCount();
                    }
                }
            } else {
                for (ItemStack taken : Store.take(level, settlement, stack -> ItemStack.isSameItemSameComponents(stack, sample), piece.getValue())) {
                    given += taken.getCount();
                }
            }
            if (given > 0) {
                KnappingMenu.give(player, sample.copyWithCount(given));
                paid += given * values.get(piece.getKey());
            }
        }
        settlement.addBalance(player.getUUID(), -paid);
        return paid > 0;
    }

    @Override
    public ItemStack quickMoveStack(Player who, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem() || index < OFFERS) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        int sellSlot = OFFERS;
        if (index == sellSlot) {
            if (!moveItemStackTo(stack, sellSlot + 1, slots.size(), true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, sellSlot, sellSlot + 1, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
        return original;
    }

    @Override
    public void removed(Player who) {
        super.removed(who);
        if (!who.level().isClientSide()) clearContainer(who, selling);
    }

    @Override
    public boolean stillValid(Player who) {
        if (settlement == null) return true; // client
        if (trader != null) return trader.isAlive() && trader.distanceToSqr(who) <= REACH * REACH;
        return stall != null && who.level().getBlockState(stall).is(SettlerModule.MARKET_STALL.get())
                && who.distanceToSqr(stall.getX() + 0.5, stall.getY() + 0.5, stall.getZ() + 0.5) <= REACH * REACH;
    }
}
