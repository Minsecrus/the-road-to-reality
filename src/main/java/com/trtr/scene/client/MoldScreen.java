package com.trtr.scene.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import com.trtr.TRTRItems;
import com.trtr.TRTRItems.CastShape;
import com.trtr.crafting.MoldClay;
import com.trtr.crafting.MoldStroke;
import com.trtr.scene.MoldArt;
import com.trtr.scene.MoldMenu;
import com.trtr.scene.MoldScene;
import com.trtr.scene.SceneCanvas;
import com.trtr.scene.ScenePayloads;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 刻范界面：左键拖着刮，右键拖着（或拿起泥团）补，刮准了点一下取下。
 * 手一动就先画在自己的泥面上，抬手才把整笔送出去。服务端的泥面回来时以它为准，还没算进去的几笔再叠上去，所以连着刮不会闪。
 */
public final class MoldScreen extends SceneScreen<MoldMenu> {
    /** 送出去了、服务端还没算进去的一笔。 */
    private record Sent(int number, byte[] path, boolean fill) {}

    private static final List<String> STYLES = MoldMenu.STYLES.stream().map(CastShape::key).toList();
    /** 刮好以后，挪动不到这么远（画面像素）算是点了一下，不算又刮了一刀。 */
    private static final double CLICK = 4;

    private final Deque<Sent> sent = new ArrayDeque<>();
    private MoldClay clay = new MoldClay();
    private int seen = -1, strokes;
    private boolean patching;
    private MoldStroke live;
    private boolean fill;
    /** 刮好了的泥上按下去的地方：抬手前没挪开就是取下。 */
    private double[] pressedAt;
    private double mouseX, mouseY;

    public MoldScreen(MoldMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    // ---- 画

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (seen != menu.changes()) {
            seen = menu.changes();
            clay = menu.clay();
            sent.removeIf(stroke -> stroke.number() <= menu.lastStroke());
            for (Sent stroke : sent) clay.stroke(stroke.path(), stroke.fill());
            if (live != null) clay.stroke(live.bytes(), fill);
            if (!menu.hasBlank()) live = null;
            repaint();
        }
        this.mouseX = mouseX - (width - SceneCanvas.WIDTH) / 2;
        this.mouseY = mouseY - topPos;
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    protected void paint(SceneCanvas canvas, double t) {
        int spares = 0;
        for (Slot slot : menu.slots) if (slot.getItem().is(TRTRItems.MOLD_BLANK.get())) spares += slot.getItem().getCount();
        CastShape pattern = pressable(candidate());
        MoldScene.paint(canvas, new MoldScene.View(STYLES, menu.shape().key(), menu.hasBlank() ? clay : null,
                pattern == null ? null : pattern.key(), patching, spares));
    }

    /** 落点圈：一刀刮多宽、一团补多宽。 */
    @Override
    protected void overlay(GuiGraphics graphics, double t) {
        if (!menu.hasBlank() || hoveredPart() != MoldMenu.CLAY && live == null || !menu.getCarried().isEmpty()) return;
        boolean adding = live != null ? fill : patching;
        double r = (adding ? MoldClay.LUMP : MoldClay.SCRAPER) * MoldScene.CELL;
        for (int i = 0; i < 22; i++) {
            if (adding && i % 2 != 0) continue;
            int x = (int) Math.round(mouseX + Math.cos(i * Math.PI / 11) * r), y = (int) Math.round(mouseY + Math.sin(i * Math.PI / 11) * r);
            graphics.fill(x, y, x + 1, y + 1, adding ? 0xFFBFF0C8 : 0xFFFFF6D8);
        }
    }

    // ---- 部位

    @Override
    protected int next() {
        return !menu.hasBlank() || clay.fit(menu.outline()).good() ? MoldMenu.CLAY : -1;
    }

    @Override
    protected List<Part> parts() {
        List<Part> parts = new ArrayList<>();
        for (int i = 0; i < STYLES.size(); i++) {
            int[] tile = MoldScene.tile(i, STYLES.size());
            parts.add(new Part(MoldMenu.STYLE + i, 17, tile[0], 42, tile[1], Component.translatable(MoldMenu.STYLES.get(i).rawMold().getDescriptionId()))
                    .noting(text("style.note")));
        }
        ItemStack blank = new ItemStack(TRTRItems.MOLD_BLANK.get());
        MoldClay.Fit fit = clay.fit(menu.outline());
        Part slab = new Part(MoldMenu.CLAY, 76, 20, 176, 102, text("clay"));
        parts.add(!menu.hasBlank() ? slab.noting(text("empty.note")).taking(MoldScreen::isBlank)
                : fit.good() ? slab.holding(new ItemStack(menu.shape().rawMold())).noting(text("done.note"))
                        : slab.noting(text("clay.note", percent(fit.inside()), percent(fit.over()))).taking(stack -> pressable(stack) != null));
        parts.add(new Part(MoldMenu.SCRAPER, 268, 4, 62, 40, text("scraper")).noting(text("scraper.note")));
        parts.add(new Part(MoldMenu.LUMP, 268, 46, 62, 30, text("lump")).noting(text("lump.note")));
        parts.add(new Part(MoldMenu.PADDLE, 268, 78, 62, 26, text("paddle")).noting(text("paddle.note")));
        parts.add(new Part(MoldMenu.SPARE, 268, 106, 62, 40, text("spare")).noting(text("spare.note"))
                .holding(menu.carries(MoldScreen::isBlank) ? blank : ItemStack.EMPTY).taking(stack -> isBlank(stack) && !menu.hasBlank()));
        return parts;
    }

    private static Component text(String key, Object... with) {
        return Component.translatable("scene.trtr.mold." + key, with);
    }

    private static String percent(double share) {
        return Math.round(share * 100) + "%";
    }

    private static boolean isBlank(ItemStack stack) {
        return stack.is(TRTRItems.MOLD_BLANK.get());
    }

    /** 这样东西此刻能压出什么；泥上有刮痕、台上没有泥坯就压不了。 */
    private CastShape pressable(ItemStack stack) {
        CastShape shape = menu.hasBlank() && clay.untouched() ? CastShape.ofPattern(stack) : null;
        return shape != null && MoldArt.knows(shape.key()) ? shape : null;
    }

    // ---- 手

    @Override
    protected boolean press(Part part, int button, double x, double y) {
        lift();
        ItemStack carried = menu.getCarried();
        switch (part.id()) {
            case MoldMenu.SCRAPER -> patching = false;
            case MoldMenu.LUMP -> patching = true;
            case MoldMenu.CLAY -> {
                if (menu.hasBlank() && carried.isEmpty()) {
                    fill = button == 1 || patching;
                    if (button == 0 && clay.fit(menu.outline()).good()) pressedAt = new double[] {x, y}; else begin(x, y);
                    return true;
                }
                if (menu.hasBlank() && pressable(carried) == null) {
                    // a pattern wants smooth clay and a finished mould wants taking off first: point at what is in the way
                    bump(CastShape.ofPattern(carried) == null || clay.fit(menu.outline()).good() ? MoldMenu.CLAY : MoldMenu.PADDLE);
                    return false;
                }
                send(part.id(), button, 0);
            }
            case MoldMenu.SPARE -> {
                if (menu.hasBlank()) bump(MoldMenu.CLAY); else send(part.id(), button, 0);
            }
            default -> send(part.id(), button, 0);
        }
        repaint();
        return false;
    }

    @Override
    protected void drag(Part part, int button, double x, double y) {
        if (pressedAt != null && Math.hypot(x - pressedAt[0], y - pressedAt[1]) >= CLICK) {
            begin(pressedAt[0], pressedAt[1]);
            pressedAt = null;
        }
        if (live != null) move(x, y);
    }

    @Override
    protected void release(Part part, int button, double x, double y) {
        if (pressedAt != null) send(MoldMenu.CLAY, 0, 0);
        pressedAt = null;
        lift();
    }

    private void begin(double x, double y) {
        live = new MoldStroke(ScenePayloads.Act.MAX_DATA);
        move(x, y);
    }

    private void move(double x, double y) {
        double u = (x - MoldScene.GRID_X) / MoldScene.CELL, v = (y - MoldScene.GRID_Y) / MoldScene.CELL;
        if (!live.move(u, v, this::leg)) { // a very long stroke goes on in another packet
            MoldStroke rest = live.rest(this::leg);
            lift();
            live = rest;
            live.move(u, v, this::leg);
        }
        repaint();
    }

    private void leg(int x0, int y0, int x1, int y1) {
        clay.leg(x0, y0, x1, y1, fill);
    }

    /** 抬手：整笔送出去。 */
    private void lift() {
        if (live == null) return;
        Sent stroke = new Sent(++strokes, live.bytes(), fill);
        live = null;
        sent.add(stroke);
        send(MoldMenu.CLAY, fill ? 1 : 0, stroke.number(), stroke.path());
    }

    /** 拖到一半关界面，这一笔也算数。 */
    @Override
    public void onClose() {
        lift();
        super.onClose();
    }
}
