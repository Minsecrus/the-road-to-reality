package com.trtr.settler;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.trtr.haulage.Carried;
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
 * 交易界面背后的菜单（docs/021 四"集市：价格显示、交易界面"；行商）。对面是谁由 {@link Dealer} 说：行商、自家集市、邻镇的摊位。
 *
 * <ul>
 * <li>上面是对方的货（一页 {@value #OFFERS} 种，格子里的数量是存量）：点一下买一件，钱从账上扣。行商牵来的牲口也在里面，
 * 买下就牵到手里（{@link Livestock}）。</li>
 * <li>把东西放进"卖出"格，按"卖出"：对方按报的价收下，收不完的留在格子里。</li>
 * <li>"找零"：把账上的余额换成小钱（铸币，或者标签 {@code trtr:settler/small_change} 里的盐、布、铜环）拿走，从值钱的找起，
 * 对方手头有多少找多少，找不开的零头留在账上（{@link TradeRules#change}）。</li>
 * </ul>
 * 价钱都在服务端算，客户端只显示。
 */
public class TradeMenu extends AbstractContainerMenu {
    public static final int OFFERS = 12;
    /** 按钮号：0～11 买这一页的第几种货，{@value #SELL} 卖出，{@value #CHANGE} 找零。 */
    public static final int SELL = 100;
    public static final int CHANGE = 101;
    /** 货不止 {@value #OFFERS} 种时翻页。 */
    public static final int PREVIOUS = 102;
    public static final int NEXT = 103;
    private static final int DATA = 2 * OFFERS + 7;
    private static final int BALANCE = 2 * OFFERS;
    private static final int SELL_VALUE = 2 * OFFERS + 2;
    private static final int OPEN = 2 * OFFERS + 4;
    private static final int PAGE = 2 * OFFERS + 5;
    private static final int PAGES = 2 * OFFERS + 6;

    private final Container offers = new SimpleContainer(OFFERS);
    private final SimpleContainer selling = new SimpleContainer(1);
    private final ContainerData data;
    private final Player player;
    /** 客户端没有。 */
    @Nullable
    private final Dealer dealer;

    /** 客户端。 */
    public TradeMenu(int id, Inventory inventory) {
        this(id, inventory, null, new SimpleContainerData(DATA));
    }

    private TradeMenu(int id, Inventory inventory, @Nullable Dealer dealer, ContainerData data) {
        super(SettlerModule.TRADE_MENU.get(), id);
        this.player = inventory.player;
        this.dealer = dealer;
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

    private static ServerLevel level(Inventory inventory) {
        return (ServerLevel) inventory.player.level();
    }

    /** 和行商做买卖。 */
    public static TradeMenu withTrader(int id, Inventory inventory, Settlement settlement, SettlerEntity trader) {
        return new TradeMenu(id, inventory, new Dealer.Trader(level(inventory), settlement, trader), new SimpleContainerData(DATA));
    }

    /** 在集市摊位上和公共仓库做买卖。 */
    public static TradeMenu atStall(int id, Inventory inventory, Settlement settlement, BlockPos stall) {
        return new TradeMenu(id, inventory, new Dealer.Stall(level(inventory), settlement, stall.immutable()), new SimpleContainerData(DATA));
    }

    /** 在邻镇的摊位上和他们做买卖。 */
    public static TradeMenu abroad(int id, Inventory inventory, Town town, BlockPos stall) {
        return new TradeMenu(id, inventory, new Dealer.Abroad(level(inventory), town, stall.immutable(), inventory.player.getUUID()), new SimpleContainerData(DATA));
    }

    public static void openTrader(ServerPlayer player, Settlement settlement, SettlerEntity trader) {
        player.openMenu(new SimpleMenuProvider((id, inventory, ignored) -> withTrader(id, inventory, settlement, trader),
                Component.translatable("menu.trtr.trade.trader")));
    }

    public static void openStall(ServerPlayer player, Settlement settlement, BlockPos stall) {
        player.openMenu(new SimpleMenuProvider((id, inventory, ignored) -> atStall(id, inventory, settlement, stall),
                Component.translatable("menu.trtr.trade.stall")));
    }

    static void openAbroad(ServerPlayer player, Town town, BlockPos stall) {
        player.openMenu(new SimpleMenuProvider((id, inventory, ignored) -> abroad(id, inventory, town, stall),
                Component.translatable("menu.trtr.trade.abroad")));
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
        return data.get(OPEN) != 0;
    }

    /** 对面是自己家的仓库，拿放不算钱。 */
    public boolean own() {
        return data.get(OPEN) == 2;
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

    /** 重算货架、价钱和余额。每次买卖之后、以及每刻广播之前调用。 */
    public void refresh() {
        if (dealer == null || player.level().isClientSide()) return;
        List<ItemStack> goods = dealer.shelf();
        int pages = Math.max(1, (goods.size() + OFFERS - 1) / OFFERS);
        int page = Math.min(data.get(PAGE), pages - 1);
        data.set(PAGE, page);
        data.set(PAGES, pages);
        for (int slot = 0; slot < OFFERS; slot++) {
            int index = page * OFFERS + slot;
            boolean there = index < goods.size() && !goods.get(index).isEmpty();
            offers.setItem(slot, there ? goods.get(index).copy() : ItemStack.EMPTY);
            put(2 * slot, there ? dealer.ask(index) : 0);
        }
        put(BALANCE, dealer.balance(player));
        put(SELL_VALUE, selling.isEmpty() ? 0 : dealer.bid(selling.getItem(0)));
        data.set(OPEN, !dealer.open(player) ? 0 : dealer.own(player) ? 2 : 1);
    }

    @Override
    public void broadcastChanges() {
        refresh();
        super.broadcastChanges();
    }

    @Override
    public boolean clickMenuButton(Player who, int button) {
        if (who.level().isClientSide() || dealer == null || !stillValid(who) || !dealer.open(player)) return false;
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
        List<ItemStack> goods = dealer.shelf();
        return index < goods.size() && !goods.get(index).isEmpty() && dealer.buy(index, player);
    }

    private boolean sell() {
        ItemStack stack = selling.getItem(0);
        if (stack.isEmpty() || !dealer.sell(stack, player)) return false;
        selling.setItem(0, stack.isEmpty() ? ItemStack.EMPTY : stack);
        return true;
    }

    /** 把余额找成小钱：对方手里有什么找什么。 */
    private boolean change() {
        Map<String, Double> values = new LinkedHashMap<>();
        Map<String, Integer> available = new LinkedHashMap<>();
        Map<String, ItemStack> samples = new LinkedHashMap<>();
        dealer.change().forEach(stack -> {
            boolean coin = stack.is(SettlerModule.COIN.get());
            if (stack.isEmpty() || !coin && !stack.is(SettlerModule.SMALL_CHANGE)) return;
            double value = dealer.worth(stack);
            if (!Double.isFinite(value) || value <= 0) return;
            String id = Store.id(stack) + (coin ? stack.getComponentsPatch() : ""); // coins are told apart by their metal
            values.put(id, value);
            available.merge(id, stack.getCount(), Integer::sum);
            samples.putIfAbsent(id, stack.copyWithCount(1));
        });
        TradeRules.Change change = TradeRules.change(dealer.balance(player), values, available);
        int handed = 0;
        for (Map.Entry<String, Integer> piece : change.pieces().entrySet()) {
            ItemStack sample = samples.get(piece.getKey());
            int given = dealer.pay(sample, piece.getValue(), values.get(piece.getKey()), player);
            for (int left = given; left > 0; left -= sample.getMaxStackSize()) {
                Carried.give(player, sample.copyWithCount(Math.min(left, sample.getMaxStackSize())));
            }
            handed += given;
        }
        return handed > 0;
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
        return dealer == null || dealer.near(who); // the client has no dealer
    }
}
