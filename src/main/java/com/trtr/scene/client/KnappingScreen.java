package com.trtr.scene.client;

import java.util.ArrayList;
import java.util.List;

import com.trtr.TRTRItems;
import com.trtr.crafting.KnappingMenu;
import com.trtr.crafting.KnappingPattern;
import com.trtr.scene.KnapScene;
import com.trtr.scene.MoldScene;
import com.trtr.scene.SceneCanvas;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.gui.GuiGraphics;

/** 打制燧石的界面：左键点一下敲一片，按着沿边拖过去就一片片敲下来，拖的时候不碰要留下的格。手法和刻范台（{@link MoldScreen}）一样。 */
public final class KnappingScreen extends SceneScreen<KnappingMenu> {
    private double mouseX, mouseY;
    /** 拖着的时候最后敲的那一格；−1 是没在敲。 */
    private int struck = -1;
    private int drawn = -2;

    public KnappingScreen(KnappingMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.mouseX = mouseX - (width - SceneCanvas.WIDTH) / 2.0;
        this.mouseY = mouseY - topPos;
        int now = aimed() * 64 + Integer.bitCount(menu.mask());
        if (now != drawn) repaint(); // the edge under the hammer follows the hand
        drawn = now;
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    private int aimed() {
        return menu.hasMaterial() && menu.getCarried().isEmpty() ? KnapScene.cellAt(mouseX, mouseY) : -1;
    }

    @Override
    protected void paint(SceneCanvas canvas, double t) {
        List<KnappingMenu.Shape> shapes = KnappingMenu.shapes();
        List<Boolean> open = new ArrayList<>();
        for (int i = 0; i < shapes.size(); i++) open.add(menu.leaves(i));
        int spares = 0;
        for (Slot slot : menu.slots) if (KnappingMenu.isFlint(slot.getItem())) spares += slot.getItem().getCount();
        KnapScene.paint(canvas, t, new KnapScene.View(shapes.stream().map(KnappingMenu.Shape::mask).toList(), open, menu.shapeIndex(), menu.hasMaterial() ? menu.mask() : 0,
                menu.made() >= 0 && menu.made() < shapes.size() ? shapes.get(menu.made()).mask() : 0, aimed(), menu.carries(KnappingMenu::isUndoTool), menu.canUndo(), spares));
    }

    // ---- 部位

    @Override
    protected int next() {
        return !menu.hasMaterial() ? KnappingMenu.STONE : menu.scrap() ? KnappingMenu.CHIPS : -1;
    }

    @Override
    protected List<Part> parts() {
        List<Part> parts = new ArrayList<>();
        List<KnappingMenu.Shape> shapes = KnappingMenu.shapes();
        for (int i = 0; i < shapes.size(); i++) {
            int[] tile = MoldScene.tile(i, shapes.size());
            parts.add(new Part(KnappingMenu.STYLE + i, 17, tile[0], 42, tile[1], shapes.get(i).result().get().getHoverName())
                    .noting(say(menu.leaves(i) ? "style.note" : "style.gone")));
        }
        int side = KnapScene.CELL * KnappingPattern.SIZE;
        boolean ruined = menu.hasMaterial() && KnappingPattern.ruined(menu.mask(), menu.shape().mask());
        parts.add(new Part(KnappingMenu.STONE, KnapScene.STONE_X - 5, KnapScene.STONE_Y - 5, side + 10, side + 10, say("stone"))
                .noting(say(!menu.hasMaterial() ? "empty.note" : menu.scrap() ? "scrap.note" : ruined ? "ruined.note" : "stone.note"))
                .taking(stack -> KnappingMenu.isFlint(stack) && !menu.hasMaterial()));
        parts.add(new Part(KnappingMenu.HAMMER, 268, 4, 62, 40, say("hammer")).noting(say("hammer.note")));
        parts.add(new Part(KnappingMenu.HORN, 268, 46, 62, 30, say("horn")).noting(say(!menu.carries(KnappingMenu::isUndoTool) ? "horn.none" : menu.undoSpent() ? "horn.spent" : "horn.note")));
        parts.add(new Part(KnappingMenu.CHIPS, 268, 78, 62, 26, say("chips")).noting(say("chips.note")));
        parts.add(new Part(KnappingMenu.SPARE, 268, 106, 62, 40, say("spare")).noting(say("spare.note"))
                .holding(menu.carries(KnappingMenu::isFlint) ? new ItemStack(TRTRItems.FLINT.get()) : ItemStack.EMPTY).taking(stack -> KnappingMenu.isFlint(stack) && !menu.hasMaterial()));
        return parts;
    }

    private static Component say(String key) {
        return Component.translatable("scene.trtr.knapping." + key);
    }

    // ---- 手

    @Override
    protected boolean press(Part part, int button, double x, double y) {
        switch (part.id()) {
            case KnappingMenu.STONE -> {
                if (!menu.hasMaterial()) {
                    send(KnappingMenu.SPARE, 0, 0);
                    return false;
                }
                if (!menu.getCarried().isEmpty() || button != 0) return false;
                if (KnappingPattern.ruined(menu.mask(), menu.shape().mask())) { // no more to be had of this shape: a smaller one, or the heap of chips
                    bump(menu.scrap() ? KnappingMenu.CHIPS : firstOpen());
                    return false;
                }
                struck = KnapScene.cellAt(x, y);
                if (struck >= 0) send(KnappingMenu.STONE, 0, struck);
                return true;
            }
            case KnappingMenu.SPARE -> {
                if (menu.hasMaterial()) bump(KnappingMenu.STONE); else send(part.id(), button, 0);
            }
            case KnappingMenu.HAMMER -> { }
            default -> send(part.id(), button, 0);
        }
        return false;
    }

    private int firstOpen() {
        for (int i = 0; i < KnappingMenu.shapes().size(); i++) if (menu.leaves(i)) return KnappingMenu.STYLE + i;
        return KnappingMenu.CHIPS;
    }

    /** 沿着边拖：经过的、露在外面又不用留的，一格一下。 */
    @Override
    protected void drag(Part part, int button, double x, double y) {
        int cell = KnapScene.cellAt(x, y);
        if (part.id() != KnappingMenu.STONE || cell < 0 || cell == struck || !menu.hasMaterial()) return;
        if ((menu.shape().mask() & 1 << cell) != 0 || !KnappingPattern.canChip(menu.mask(), cell)) return;
        struck = cell;
        send(KnappingMenu.STONE, 0, cell);
    }

    @Override
    protected void release(Part part, int button, double x, double y) {
        struck = -1;
    }
}
