package com.trtr.settler.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import com.trtr.process.ScribeRules;
import com.trtr.settler.ScribeBooks;
import com.trtr.settler.ScribeDesk;
import com.trtr.settler.ScribeDesk.Contents;
import com.trtr.settler.ScribeDesk.Entry;
import com.trtr.settler.ScribeDesk.Line;
import com.trtr.settler.ScribeDesk.Request;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.enchantment.Enchantment;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/**
 * 订书的界面（仅客户端；docs/048）：左边是能写的和还写不出的附魔，右边是选中那本的级数、书架、纸墨、几天、还差什么；
 * 下面是正在抄的一本和排着的单子，点一下撤掉。内容都由服务端发来，这里每两秒问一次。
 */
public final class ScribeScreen extends Screen {
    private static final int WIDTH = 318;
    private static final int HEIGHT = 218;
    private static final int LIST_X = 8;
    private static final int LIST_Y = 22;
    private static final int LIST_WIDTH = 104;
    private static final int ROW = 11;
    private static final int ROWS = 12;
    private static final int PANE_X = LIST_X + LIST_WIDTH + 12;
    private static final int PANE_WIDTH = WIDTH - PANE_X - 8;
    private static final int FOOT_Y = LIST_Y + ROWS * ROW + 6;
    private static final int TITLE = 0xFFFFE0C8;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int DIM = 0xFFA0A0A0;
    private static final int SHORT = 0xFFFF9A7A;
    private static final int GOOD = 0xFFB8D890;

    private Contents contents;
    private List<Entry> entries = List.of();
    @Nullable
    private ResourceLocation chosen;
    /** 想订第几级；0 是书架够得着的最高一级。 */
    private int wanted;
    private int scroll;
    private int age;

    private ScribeScreen(Contents contents) {
        super(Component.translatable("screen.trtr.scribe"));
        accept(contents);
    }

    /** 收到讲台的内容：界面开着就更新，要求打开才打开。 */
    public static void show(Contents contents) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof ScribeScreen screen && screen.contents.desk().equals(contents.desk())) {
            screen.accept(contents);
            screen.rebuildWidgets();
        } else if (contents.open()) {
            minecraft.setScreen(new ScribeScreen(contents));
        }
    }

    private void accept(Contents contents) {
        this.contents = contents;
        entries = new ArrayList<>(contents.entries());
        entries.sort(Comparator.comparing((Entry entry) -> !entry.missing().isEmpty())); // stable: what can be written first
        if (chosen == null && !entries.isEmpty()) chosen = entries.getFirst().enchantment();
    }

    /** 选中一本（自检用同一个入口）。 */
    public void choose(ResourceLocation enchantment, int level) {
        chosen = enchantment;
        wanted = level;
        for (int index = 0; index < entries.size(); index++) {
            if (entries.get(index).enchantment().equals(enchantment) && (index < scroll || index >= scroll + ROWS)) scroll = index;
        }
        clampScroll();
        rebuildWidgets();
    }

    private void clampScroll() {
        scroll = Mth.clamp(scroll, 0, Math.max(0, entries.size() - ROWS));
    }

    private int left() {
        return (width - WIDTH) / 2;
    }

    private int top() {
        return (height - HEIGHT) / 2;
    }

    @Nullable
    private static Holder<Enchantment> holder(ResourceLocation id) {
        var level = Minecraft.getInstance().level;
        return level == null ? null : ScribeBooks.enchantment(level.registryAccess(), id);
    }

    private static Component name(ResourceLocation id) {
        Holder<Enchantment> enchantment = holder(id);
        return enchantment == null ? Component.literal(id.toString()) : enchantment.value().description();
    }

    private static Component name(Line line) {
        Holder<Enchantment> enchantment = holder(line.enchantment());
        // Without the red of a curse or the grey of the vanilla tooltip.
        return enchantment == null ? Component.literal(line.enchantment().toString())
                : Component.literal(Enchantment.getFullname(enchantment, line.level()).getString());
    }

    @Nullable
    private Entry entry() {
        for (Entry entry : entries) if (entry.enchantment().equals(chosen)) return entry;
        return null;
    }

    private int best(Entry entry) {
        Holder<Enchantment> enchantment = holder(entry.enchantment());
        return enchantment == null ? 0 : ScribeRules.highestLevel(contents.shelves(), ScribeBooks.costs(enchantment));
    }

    /** 右边说的是第几级。 */
    private int level(Entry entry) {
        Holder<Enchantment> enchantment = holder(entry.enchantment());
        int most = enchantment == null ? 1 : enchantment.value().getMaxLevel();
        return wanted == 0 ? Math.max(1, best(entry)) : Mth.clamp(wanted, 1, most);
    }

    private void ask(Request.Act act, ResourceLocation enchantment, int number) {
        PacketDistributor.sendToServer(new Request(contents.desk(), act, enchantment, number));
    }

    @Override
    protected void init() {
        clampScroll();
        Entry entry = entry();
        if (entry != null) {
            Holder<Enchantment> enchantment = holder(entry.enchantment());
            int level = level(entry);
            int most = enchantment == null ? 1 : enchantment.value().getMaxLevel();
            if (most > 1) {
                button("<", left() + PANE_X, top() + LIST_Y - 2, 14, level > 1, () -> choose(entry.enchantment(), level - 1));
                button(">", left() + PANE_X + PANE_WIDTH - 14, top() + LIST_Y - 2, 14, level < most, () -> choose(entry.enchantment(), level + 1));
            }
            boolean can = entry.missing().isEmpty() && level <= best(entry) && contents.orders().size() < ScribeRules.MAX_ORDERS;
            addRenderableWidget(Button.builder(Component.translatable("screen.trtr.scribe.order"), pressed -> ask(Request.Act.ORDER, entry.enchantment(), level))
                    .bounds(left() + PANE_X, top() + FOOT_Y - 24, PANE_WIDTH, 16).build()).active = can;
        }
        int x = left() + LIST_X;
        int y = top() + FOOT_Y + 25;
        for (int index = 0; index < contents.orders().size(); index++) {
            Component label = Component.empty().append(name(contents.orders().get(index))).append(" ×");
            int size = font.width(label) + 8;
            if (x + size > left() + WIDTH - 8) {
                if (y > top() + FOOT_Y + 25) break;
                x = left() + LIST_X;
                y += 15;
            }
            int number = index;
            Button button = Button.builder(label, pressed -> ask(Request.Act.CANCEL,
                            contents.orders().get(number).enchantment(), contents.orders().get(number).level()))
                    .bounds(x, y, size, 14).tooltip(Tooltip.create(Component.translatable("screen.trtr.scribe.cancel"))).build();
            addRenderableWidget(button);
            x += size + 2;
        }
    }

    private void button(String label, int x, int y, int size, boolean active, Runnable act) {
        addRenderableWidget(Button.builder(Component.literal(label), pressed -> act.run()).bounds(x, y, size, 12).build()).active = active;
    }

    @Override
    public void tick() {
        if (++age % 40 == 0) ask(Request.Act.LOOK, ResourceLocation.withDefaultNamespace("look"), 0);
        if (minecraft.player != null && minecraft.player.distanceToSqr(contents.desk().getCenter()) > 64) onClose();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX > left() + PANE_X - 6 || scrollY == 0) return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        scroll -= (int) Math.signum(scrollY) * 2;
        clampScroll();
        return true;
    }

    private int rowAt(double mouseX, double mouseY) {
        if (mouseX < left() + LIST_X || mouseX >= left() + LIST_X + LIST_WIDTH || mouseY < top() + LIST_Y) return -1;
        int row = (int) (mouseY - top() - LIST_Y) / ROW;
        return row < ROWS && scroll + row < entries.size() ? scroll + row : -1;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int row = rowAt(mouseX, mouseY);
        if (row >= 0) {
            minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0F));
            choose(entries.get(row).enchantment(), 0);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawString(font, title, left() + LIST_X, top() + 7, TITLE, false);
        Component room = Component.translatable("screen.trtr.scribe.shelves", contents.shelves(), ScribeRules.FULL_LIBRARY);
        graphics.drawString(font, room, left() + WIDTH - 8 - font.width(room), top() + 7, DIM, false);
        list(graphics, mouseX, mouseY);
        Entry entry = entry();
        if (entry != null) pane(graphics, entry);
        foot(graphics);
    }

    private void list(GuiGraphics graphics, int mouseX, int mouseY) {
        int x = left() + LIST_X;
        int hovered = rowAt(mouseX, mouseY);
        for (int row = 0; row < ROWS && scroll + row < entries.size(); row++) {
            Entry entry = entries.get(scroll + row);
            int y = top() + LIST_Y + row * ROW;
            boolean here = entry.enchantment().equals(chosen);
            if (here || scroll + row == hovered) graphics.fill(x, y - 1, x + LIST_WIDTH - 4, y + ROW - 1, here ? 0xFF5A4630 : 0x605A4630);
            boolean can = entry.missing().isEmpty();
            String text = font.plainSubstrByWidth(name(entry.enchantment()).getString(), LIST_WIDTH - 30);
            graphics.drawString(font, text, x + 3, y, can ? TEXT : DIM, false);
            Component mark = can ? best(entry) > 0 ? Component.translatable("enchantment.level." + best(entry)) : Component.literal("–") : Component.empty();
            graphics.drawString(font, mark, x + LIST_WIDTH - 8 - font.width(mark), y, GOOD, false);
        }
        if (entries.size() > ROWS) {
            int track = ROWS * ROW;
            int size = Math.max(8, track * ROWS / entries.size());
            int from = top() + LIST_Y + (track - size) * scroll / (entries.size() - ROWS);
            graphics.fill(x + LIST_WIDTH, top() + LIST_Y, x + LIST_WIDTH + 2, top() + LIST_Y + track, 0xFF302418);
            graphics.fill(x + LIST_WIDTH, from, x + LIST_WIDTH + 2, from + size, 0xFF8A6A48);
        }
    }

    private static String days(double days) {
        return String.format(Locale.ROOT, days < 9.95 ? "%.1f" : "%.0f", days);
    }

    private void pane(GuiGraphics graphics, Entry entry) {
        Holder<Enchantment> enchantment = holder(entry.enchantment());
        if (enchantment == null) return;
        int level = level(entry);
        int x = left() + PANE_X;
        int y = top() + LIST_Y;
        Component heading = name(new Line(entry.enchantment(), level, true));
        graphics.drawString(font, heading, x + (PANE_WIDTH - font.width(heading)) / 2, y, TITLE, false);
        y += 15;
        int cost = enchantment.value().getMinCost(level);
        int need = ScribeRules.shelves(cost);
        y = line(graphics, Component.translatable("screen.trtr.scribe.need_shelves", need, contents.shelves()), x, y, contents.shelves() >= need ? TEXT : SHORT);
        int sheets = level * ScribeRules.SHEETS_PER_LEVEL;
        int ink = level * ScribeRules.INK_PER_LEVEL;
        y = line(graphics, Component.translatable("screen.trtr.scribe.cost", sheets, ink, ScribeRules.BINDING), x, y, TEXT);
        boolean stocked = contents.stock().sheets() >= sheets && contents.stock().ink() >= ink && contents.stock().binding() >= ScribeRules.BINDING;
        y = line(graphics, Component.translatable("screen.trtr.scribe.stock", contents.stock().sheets(), contents.stock().ink(), contents.stock().binding()),
                x, y, stocked ? DIM : SHORT);
        double output = contents.scribe().map(ScribeDesk.Hand::output).orElse(1F);
        y = line(graphics, Component.translatable("screen.trtr.scribe.days",
                days(ScribeRules.daysLeft(ScribeRules.pages(cost), Math.max(need, contents.shelves()), output))), x, y, TEXT);
        if (!entry.readBy().isEmpty()) {
            MutableComponent trades = Component.empty();
            for (String trade : entry.readBy()) {
                if (!trades.getSiblings().isEmpty()) trades.append(Component.translatable("message.trtr.list_comma"));
                trades.append(Component.translatable("profession.trtr." + trade));
            }
            y = line(graphics, Component.translatable("screen.trtr.scribe.read_by", trades), x, y, DIM);
        }
        if (entry.missing().isEmpty()) return;
        MutableComponent missing = Component.empty();
        for (String deed : entry.missing()) {
            if (!missing.getSiblings().isEmpty()) missing.append(Component.translatable("screen.trtr.scribe.and"));
            missing.append(Component.translatableWithFallback(deed, deed));
        }
        line(graphics, Component.translatable("screen.trtr.scribe.missing", missing), x, y + 2, SHORT);
    }

    private int line(GuiGraphics graphics, Component text, int x, int y, int color) {
        for (FormattedCharSequence part : font.split(text, PANE_WIDTH)) {
            graphics.drawString(font, part, x, y, color, false);
            y += 10;
        }
        return y + 1;
    }

    private void foot(GuiGraphics graphics) {
        int x = left() + LIST_X;
        int y = top() + FOOT_Y;
        graphics.fill(x, y - 4, left() + WIDTH - 8, y - 3, 0xFF5A4630);
        Component state;
        double share = 0;
        if (contents.scribe().isEmpty()) {
            state = Component.translatable("screen.trtr.scribe.nobody");
        } else if (contents.current().isEmpty()) {
            state = Component.translatable("screen.trtr.scribe.idle", contents.scribe().get().name());
        } else {
            ScribeDesk.Progress progress = contents.current().get();
            Holder<Enchantment> enchantment = holder(progress.line().enchantment());
            double pages = enchantment == null ? 1 : ScribeRules.pages(enchantment.value().getMinCost(progress.line().level()));
            share = Mth.clamp(progress.pages() / pages, 0, 1);
            state = Component.translatable("screen.trtr.scribe.writing", contents.scribe().get().name(), name(progress.line()),
                    days(ScribeRules.daysLeft(pages - progress.pages(), contents.shelves(), contents.scribe().get().output())));
        }
        graphics.drawString(font, font.substrByWidth(state, WIDTH - 16).getString(), x, y + 1, contents.scribe().isEmpty() ? SHORT : TEXT, false);
        graphics.fill(x, y + 13, left() + WIDTH - 8, y + 17, 0xFF302418);
        graphics.fill(x, y + 13, x + (int) ((WIDTH - 16) * share), y + 17, 0xFFC8963C);
        if (contents.orders().isEmpty()) {
            graphics.drawString(font, Component.translatable("screen.trtr.scribe.no_orders"), x, y + 28, DIM, false);
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(left() - 1, top() - 1, left() + WIDTH + 1, top() + HEIGHT + 1, 0xFF5A4630);
        graphics.fill(left(), top(), left() + WIDTH, top() + HEIGHT, 0xF0201810);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
