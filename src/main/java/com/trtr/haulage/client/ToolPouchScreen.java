package com.trtr.haulage.client;

import com.trtr.haulage.ToolPouchMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** 工具袋的 9 格界面：沿用背包同款底框，清爽直观。 */
final class ToolPouchScreen extends AbstractContainerScreen<ToolPouchMenu> {
    private static final ResourceLocation CELL_SPRITE = ResourceLocation.withDefaultNamespace("container/slot");

    ToolPouchScreen(ToolPouchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 132;
        inventoryLabelY = 39;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        PackPanel.frame(graphics, leftPos, topPos, imageWidth, imageHeight);
        for (Slot slot : menu.slots) {
            if (slot.isActive()) {
                graphics.blitSprite(CELL_SPRITE, leftPos + slot.x - 1, topPos + slot.y - 1, 18, 18);
            }
        }
    }
}
