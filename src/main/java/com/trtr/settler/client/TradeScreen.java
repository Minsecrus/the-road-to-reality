package com.trtr.settler.client;

import java.util.List;
import java.util.Locale;

import com.trtr.settler.TradeMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 交易界面（仅客户端；docs/021 四）：上面两排是对方的货，点一格买一件；右边是"卖出"格和两个按钮；下面是自己的背包。
 * 没有贴图，底板和格子都是画出来的。价钱、余额都是服务端算好同步过来的，这里只显示。
 */
public final class TradeScreen extends AbstractContainerScreen<TradeMenu> {
    private static final int PANEL = 0xFFD1C9B8;
    private static final int EDGE = 0xFF25282B;
    private static final int WELL = 0xFF8B8478;
    private static final int TEXT = 0xFF2B2B2B;

    public TradeScreen(TradeMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 178;
        inventoryLabelY = 84;
    }

    @Override
    protected void init() {
        super.init();
        addRenderableWidget(Button.builder(Component.translatable("menu.trtr.trade.sell"),
                button -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, TradeMenu.SELL))
                .bounds(leftPos + 118, topPos + 50, 50, 14).build());
        addRenderableWidget(Button.builder(Component.translatable("menu.trtr.trade.change"),
                button -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, TradeMenu.CHANGE))
                .bounds(leftPos + 118, topPos + 66, 50, 14).build());
    }

    private static String money(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, EDGE);
        graphics.fill(leftPos + 1, topPos + 1, leftPos + imageWidth - 1, topPos + imageHeight - 1, PANEL);
        for (Slot slot : menu.slots) {
            graphics.fill(leftPos + slot.x - 1, topPos + slot.y - 1, leftPos + slot.x + 17, topPos + slot.y + 17, WELL);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, TEXT, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, TEXT, false);
        graphics.drawString(font, Component.translatable("menu.trtr.trade.balance", money(menu.balance())), 8, 60, TEXT, false);
        Component offer = !menu.open() ? Component.translatable("menu.trtr.trade.closed")
                : menu.sellingStack().isEmpty() ? Component.translatable("menu.trtr.trade.offer_hint")
                : menu.sellValue() > 0 ? Component.translatable("menu.trtr.trade.offer", money(menu.sellValue()))
                : Component.translatable("menu.trtr.trade.refused");
        graphics.drawString(font, offer, 8, 72, TEXT, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        List<Component> lines = super.getTooltipFromContainerItem(stack);
        if (hoveredSlot != null && hoveredSlot.index < TradeMenu.OFFERS) {
            lines.add(Component.translatable("menu.trtr.trade.price", money(menu.price(hoveredSlot.index))).withStyle(ChatFormatting.GOLD));
        }
        return lines;
    }

    @Override
    protected void slotClicked(Slot slot, int slotId, int mouseButton, ClickType type) {
        if (slot != null && slot.index < TradeMenu.OFFERS) {
            // The shelf: a click buys one. Nothing is picked up, so there is nothing to desync.
            if (slot.hasItem()) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, slot.index);
            return;
        }
        super.slotClicked(slot, slotId, mouseButton, type);
    }
}
