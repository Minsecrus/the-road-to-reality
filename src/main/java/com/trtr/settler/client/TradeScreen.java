package com.trtr.settler.client;

import java.util.List;
import java.util.Locale;

import com.trtr.TRTR;
import com.trtr.process.TradeRules;
import com.trtr.settler.TradeMenu;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 交易界面（仅客户端；docs/021 四）：上面是对方的货架，每格下面一张价签，点一格买一件；中间是"卖出"格、它值多少、账上余额和两个按钮；
 * 下面是自己的背包。底图由 scripts/paint_settlement_group_textures.py 绘制，格子框的位置与 {@link TradeMenu} 一致（有游戏测试核对）。
 * 价钱、余额都是服务端算好同步过来的，这里只显示。
 */
public final class TradeScreen extends AbstractContainerScreen<TradeMenu> {
    private static final ResourceLocation BACKGROUND = ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "textures/gui/container/trade.png");
    private static final int TEXT = 0xFF404040;
    private static final int PRICE = 0xFF4A3218;
    private static final int TOO_DEAR = 0xFFB02020;
    private static final int WORTH = 0xFF2E6B1F;
    /** 卖出格右边那块文字的左边和宽度；再往右是按钮。 */
    private static final int NOTE_X = 32;
    private static final int NOTE_WIDTH = 84;

    private Button sell;
    private Button change;
    private Button previous;
    private Button next;

    public TradeScreen(TradeMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 219;
        inventoryLabelY = 126;
    }

    @Override
    protected void init() {
        super.init();
        sell = addRenderableWidget(Button.builder(Component.translatable("menu.trtr.trade.sell"),
                button -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, TradeMenu.SELL))
                .bounds(leftPos + 118, topPos + 85, 51, 16).tooltip(Tooltip.create(Component.translatable("menu.trtr.trade.sell_hint"))).build());
        change = addRenderableWidget(Button.builder(Component.translatable("menu.trtr.trade.change"),
                button -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, TradeMenu.CHANGE))
                .bounds(leftPos + 118, topPos + 104, 51, 16).tooltip(Tooltip.create(Component.translatable("menu.trtr.trade.change_hint"))).build());
        // More than twelve kinds of goods: turn the page with the two small buttons at the top, or the wheel.
        previous = addRenderableWidget(Button.builder(Component.literal("<"), button -> turn(TradeMenu.PREVIOUS))
                .bounds(leftPos + 118, topPos + 4, 12, 12).tooltip(Tooltip.create(Component.translatable("menu.trtr.trade.page_hint"))).build());
        next = addRenderableWidget(Button.builder(Component.literal(">"), button -> turn(TradeMenu.NEXT))
                .bounds(leftPos + 157, topPos + 4, 12, 12).tooltip(Tooltip.create(Component.translatable("menu.trtr.trade.page_hint"))).build());
        enableButtons();
    }

    private void turn(int button) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (menu.pages() > 1 && scrollY != 0) {
            turn(scrollY > 0 ? TradeMenu.PREVIOUS : TradeMenu.NEXT);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        enableButtons();
    }

    private void enableButtons() {
        sell.active = menu.open() && menu.sellValue() > 0;
        change.active = menu.open() && !menu.own() && menu.balance() > 0;
        previous.visible = next.visible = menu.pages() > 1;
        previous.active = menu.page() > 0;
        next.active = menu.page() < menu.pages() - 1;
    }

    private static String money(double value) {
        return String.format(Locale.ROOT, value < 10000 ? "%.2f" : "%.0f", value);
    }

    /** 价签只有四个字宽：1.25、12.5、125、1250、12k。准确的价钱在提示框里。 */
    private static String tag(double price) {
        if (price < 9.995) return String.format(Locale.ROOT, "%.2f", price);
        if (price < 99.95) return String.format(Locale.ROOT, "%.1f", price);
        if (price < 9999.5) return String.format(Locale.ROOT, "%.0f", price);
        return String.format(Locale.ROOT, price < 999500 ? "%.0fk" : "%.0fM", price / (price < 999500 ? 1000 : 1000000));
    }

    private boolean affordable(int offer) {
        return menu.own() || TradeRules.canAfford(menu.balance(), menu.price(offer));
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(BACKGROUND, leftPos, topPos, 0, 0, imageWidth, imageHeight);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        if (menu.pages() > 1) {
            String page = (menu.page() + 1) + "/" + menu.pages();
            graphics.drawString(font, page, 144 - font.width(page) / 2, 6, TEXT, false);
        }
        for (int index = 0; index < TradeMenu.OFFERS; index++) {
            Slot slot = menu.getSlot(index);
            if (!slot.hasItem()) continue;
            String price = tag(menu.price(index));
            graphics.drawString(font, price, slot.x + 8 - font.width(price) / 2, slot.y + 19, affordable(index) ? PRICE : TOO_DEAR, false);
        }
        graphics.drawString(font, menu.own() ? Component.translatable("menu.trtr.trade.own")
                : Component.translatable("menu.trtr.trade.balance", money(menu.balance())), NOTE_X, 86, TEXT, false);
        boolean wanted = menu.open() && menu.sellValue() > 0;
        Component note = !menu.open() ? Component.translatable("menu.trtr.trade.closed")
                : menu.sellingStack().isEmpty() ? Component.translatable("menu.trtr.trade.offer_hint")
                : wanted ? Component.translatable("menu.trtr.trade.offer", money(menu.sellValue()))
                : Component.translatable("menu.trtr.trade.refused");
        graphics.drawWordWrap(font, note, NOTE_X, 97, NOTE_WIDTH, wanted ? WORTH : TEXT);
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
            lines.add(!menu.open() ? Component.translatable("menu.trtr.trade.closed").withStyle(ChatFormatting.RED)
                    : affordable(hoveredSlot.index) ? Component.translatable("menu.trtr.trade.buy_hint").withStyle(ChatFormatting.GRAY)
                    : Component.translatable("menu.trtr.trade.too_dear").withStyle(ChatFormatting.RED));
        } else if (hoveredSlot != null && hoveredSlot.index == TradeMenu.OFFERS) {
            lines.add((menu.sellValue() > 0 ? Component.translatable("menu.trtr.trade.offer", money(menu.sellValue()))
                    : Component.translatable("menu.trtr.trade.refused")).withStyle(ChatFormatting.GOLD));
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
