package com.trtr.haulage.client;

import com.trtr.haulage.PackLayout;
import com.trtr.haulage.PackMenu;
import com.trtr.mixin.SlotAccessor;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** 背包单独的界面：左边随身 36 格和背部栏，右边背包，滚动查看。 */
final class PackScreen extends AbstractContainerScreen<PackMenu> {
    private static final int CELL = PackLayout.CELL, PAD = PackLayout.PAD, TITLE = PackLayout.TITLE, GAP = 6;
    /** 随身四行连中间的缝。 */
    private static final int MAIN = 4 * CELL + 4;

    private ScrollSlots grid;
    /** 排版时背包有几格。 */
    private int size;

    PackScreen(PackMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void init() {
        int left = PAD + 9 * CELL + GAP;
        grid = new ScrollSlots(this, menu.packSlots());
        size = grid.size();
        int columns = 9;
        while (columns > 1 && left + PackLayout.gridWidth(columns, true) + PAD > width) columns--;
        int rows = PackLayout.rows(Math.max(1, size), columns), visible = PackLayout.visible(rows, height);
        imageWidth = left + PackLayout.gridWidth(columns, rows > visible) + PAD;
        imageHeight = Math.max(TITLE + visible * CELL, TITLE + CELL + GAP + MAIN) + PAD;
        super.init();

        int top = imageHeight - PAD - MAIN;
        for (int slot = 0; slot < 36; slot++) {
            int row = slot < 9 ? 3 : slot / 9 - 1;
            put(menu.mainSlots().get(slot), PAD + slot % 9 * CELL, top + row * CELL + (slot < 9 ? 4 : 0));
        }
        menu.backSlot().place(PAD + 1, TITLE + 1, menu.backSlot().exists());
        addRenderableWidget(grid).place(left, TITLE, columns, visible);
    }

    /** 在这里换上大小不同的背包，重新排一遍。 */
    @Override
    protected void containerTick() {
        if (grid.size() != size) resize(minecraft, width, height);
    }

    /** 开它的那个键也能关上它。 */
    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (!HaulageClient.OPEN_PACK.matches(key, scanCode)) return super.keyPressed(key, scanCode, modifiers);
        onClose();
        return true;
    }

    private static void put(Slot slot, int x, int y) {
        ((SlotAccessor) slot).trtr$setX(x + 1);
        ((SlotAccessor) slot).trtr$setY(y + 1);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        PackPanel.frame(graphics, leftPos, topPos, imageWidth, imageHeight);
        for (Slot slot : menu.mainSlots()) grid.drawCell(graphics, leftPos + slot.x - 1, topPos + slot.y - 1);
        grid.drawCell(graphics, leftPos + menu.backSlot().x - 1, topPos + menu.backSlot().y - 1);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, 0x404040, false);
    }
}
