package com.trtr.haulage.client;

import java.util.List;

import com.trtr.haulage.PackLayout;
import com.trtr.haulage.PackSlot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * 能滚动的一片背包格子，任何容器界面都能放。格子本身仍是菜单里的 {@link PackSlot}，所以拖放、Shift 快移、双击归拢、
 * 数字键都由原版处理；这个部件只管画格底和滚动条、收滚轮和拖动，并把滚出视野的格子收起来。用法：
 *
 * <pre>{@code
 * // 菜单的构造（两端都走）：
 * PackSlot.all(inventory.player).forEach(this::addSlot);
 *
 * // 界面的 init()，每次改窗口大小都会重来：
 * pack = addRenderableWidget(new ScrollSlots(this, packSlots));
 * pack.place(x, y, columns, visibleRows);      // 相对界面左上角，第一格格底的左上角
 * }</pre>
 *
 * 宽度用 {@code PackLayout.gridWidth(columns, scrolls)} 算。没背包时 {@link #isEmpty()} 为真，什么都不画；背上、换包不用重建。
 * 换一套界面的配色，覆写 {@link #drawCell} 和 {@link #drawBar}。界面关闭前不用收尾。
 */
public class ScrollSlots implements Renderable, GuiEventListener, NarratableEntry {
    private static final ResourceLocation CELL_SPRITE = ResourceLocation.withDefaultNamespace("container/slot");
    private static final int CELL = PackLayout.CELL;

    private final AbstractContainerScreen<?> screen;
    private final List<PackSlot> slots;
    private int x, y, columns = 9, visible = 1, scroll;
    private boolean dragging;

    public ScrollSlots(AbstractContainerScreen<?> screen, List<PackSlot> slots) {
        this.screen = screen;
        this.slots = List.copyOf(slots);
        arrange();
    }

    /** 摆在哪里、几列、一次看见几行。坐标相对界面左上角；{@code columns} 为 0 时整片收起。 */
    public void place(int x, int y, int columns, int visible) {
        this.x = x;
        this.y = y;
        this.columns = columns;
        this.visible = visible;
        arrange();
    }

    /** 当前背包有几格。 */
    public int size() {
        return slots.isEmpty() ? 0 : Math.min(slots.size(), slots.getFirst().container.getContainerSize());
    }

    public boolean isEmpty() {
        return columns == 0 || size() == 0;
    }

    private int maxScroll() {
        return isEmpty() ? 0 : Math.max(0, PackLayout.rows(size(), columns) - visible);
    }

    /** 滚到第几行在最上面。 */
    public void scrollTo(int row) {
        scroll = Mth.clamp(row, 0, maxScroll());
        arrange();
    }

    private void arrange() {
        scroll = Mth.clamp(scroll, 0, maxScroll());
        for (int index = 0; index < slots.size(); index++) {
            int row = columns == 0 ? -1 : index / columns - scroll;
            boolean shown = row >= 0 && row < visible;
            slots.get(index).place(shown ? x + index % columns * CELL + 1 : -CELL, shown ? y + row * CELL + 1 : -CELL, shown);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (dragging && Minecraft.getInstance().mouseHandler.isLeftPressed()) drag(mouseY);
        else dragging = false;
        arrange();
        int left = screen.getGuiLeft(), top = screen.getGuiTop();
        for (PackSlot slot : slots) if (slot.isActive()) drawCell(graphics, left + slot.x - 1, top + slot.y - 1);
        if (maxScroll() > 0) drawBar(graphics, barLeft(), top + y, visible * CELL, thumbTop(), thumbHeight());
    }

    /** 一格的格底，18×18。 */
    protected void drawCell(GuiGraphics graphics, int x, int y) {
        graphics.blitSprite(CELL_SPRITE, x, y, CELL, CELL);
    }

    /** 滚动条：槽宽 6，滑块从 {@code thumb} 起高 {@code thumbHeight}。 */
    protected void drawBar(GuiGraphics graphics, int x, int y, int height, int thumb, int thumbHeight) {
        graphics.fill(x, y, x + 6, y + height, 0xFF373737);
        graphics.fill(x + 1, y + 1, x + 6, y + height, 0xFF8B8B8B);
        graphics.fill(x, thumb, x + 6, thumb + thumbHeight, 0xFF555555);
        graphics.fill(x, thumb, x + 5, thumb + thumbHeight - 1, 0xFFFFFFFF);
        graphics.fill(x + 1, thumb + 1, x + 5, thumb + thumbHeight - 1, 0xFFC6C6C6);
    }

    private int barLeft() {
        return screen.getGuiLeft() + x + columns * CELL + PackLayout.BAR - 6;
    }

    private int thumbHeight() {
        return Math.max(12, visible * CELL * visible / (visible + maxScroll()));
    }

    private int thumbTop() {
        return screen.getGuiTop() + y + (visible * CELL - thumbHeight()) * scroll / Math.max(1, maxScroll());
    }

    private void drag(double mouseY) {
        double travel = visible * CELL - thumbHeight();
        scrollTo((int) Math.round((mouseY - screen.getGuiTop() - y - thumbHeight() / 2.0) / travel * maxScroll()));
    }

    @Override
    public boolean isMouseOver(double mouseX, double mouseY) {
        double dx = mouseX - screen.getGuiLeft() - x, dy = mouseY - screen.getGuiTop() - y;
        return !isEmpty() && dx >= 0 && dx < PackLayout.gridWidth(columns, maxScroll() > 0) && dy >= 0 && dy < visible * CELL;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0 || maxScroll() == 0 || !isMouseOver(mouseX, mouseY) || mouseX < barLeft()) return false;
        dragging = true;
        drag(mouseY);
        return true;
    }

    /** 一格滚轮走一行。 */
    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (maxScroll() == 0 || !isMouseOver(mouseX, mouseY)) return false;
        scrollTo(scroll - (int) Math.signum(scrollY));
        return true;
    }

    @Override
    public void setFocused(boolean focused) {}

    @Override
    public boolean isFocused() {
        return false;
    }

    @Override
    public NarrationPriority narrationPriority() {
        return NarrationPriority.NONE;
    }

    @Override
    public void updateNarration(NarrationElementOutput output) {}
}
