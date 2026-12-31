package com.trtr.circuit.client;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;

import com.trtr.circuit.Board;
import com.trtr.circuit.CircuitBlock;
import com.trtr.circuit.Hookup;
import com.trtr.circuit.Parts;
import com.trtr.circuit.ReceiverBlockEntity;
import com.trtr.circuit.Trace;
import com.trtr.circuit.solve.Aerial;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** 示波器：左键在板子上点第一条线看哪里，右键点第二条；下面是荧光屏。旁边没有带板子的机器时看接着的电线。 */
public final class ScopeScreen extends MachineScreen {
    private static final int TUBE_X = 8, TUBE_Y = 150, TUBE_HEIGHT = 70;
    private static final int[] BEAM = {0xFF8CFFA8, 0xFFFFD36A};

    private final int[] probes = {-1, -1};
    private int base;
    private boolean lineOnly;
    private Trace trace;
    private CompletableFuture<Trace> sweeping;
    private String swept = "";

    public ScopeScreen(BlockPos pos, CompoundTag data) {
        super(Component.translatable("block.trtr.oscilloscope"), pos, data);
    }

    @Override
    protected void init() {
        super.init();
        addRenderableWidget(Button.builder(Component.translatable("menu.trtr.scope.base." + base), press -> {
            base = 1 - base;
            rebuildWidgets();
        }).bounds(left + 238, top + 20, 75, 16).build());
        if (view != null) {
            addRenderableWidget(Button.builder(Component.translatable(lineOnly ? "menu.trtr.scope.line" : "menu.trtr.scope.board"), press -> {
                lineOnly = !lineOnly;
                rebuildWidgets();
            }).bounds(left + 238, top + 38, 75, 16).build());
        }
    }

    @Override
    void update(CompoundTag data) {
        boolean had = view != null;
        super.update(data);
        if (view != null && probes[0] < 0) {
            probes[0] = view.board.point(Board.Terminal.AERIAL);
            probes[1] = view.board.point(Board.Terminal.OUTPUT_1);
        }
        for (int k = 0; view != null && k < 2; k++) if (probes[k] >= view.board.points()) probes[k] = view.board.point(Board.Terminal.AERIAL);
        if (had != (view != null)) {
            swept = "";
            rebuildWidgets();
        }
        sweep();
    }

    private boolean line() {
        return view == null || lineOnly;
    }

    /** 板子、旋钮、探头或时间档变了才重新扫。 */
    private void sweep() {
        double volts = data.getDouble("line_volts"), hertz = data.getDouble("line_hertz");
        String now = line() ? "line " + volts + " " + hertz : data.getCompound("board").hashCode() + " " + data.getDouble("available") + " " + data.getDouble("length") + " "
                + java.util.Arrays.toString(data.getIntArray("inputs")) + " " + probes[0] + " " + probes[1] + " " + base;
        if (now.equals(swept)) return;
        swept = now;
        if (line()) {
            sweeping = null;
            trace = Trace.line(volts, hertz);
            return;
        }
        Board it = view.board;
        CircuitBlock.Kind kind = CircuitBlock.Kind.valueOf(data.getString("machine"));
        double supply = Math.min(it.volts(), data.getDouble("available"));
        Aerial aerial = data.getDouble("length") > 0 ? new Aerial(data.getDouble("height"), data.getDouble("length")) : new Aerial(12, 30);
        ItemStack fitting = ItemStack.parseOptional(minecraft.level.registryAccess(), data.getCompound("fitting"));
        Hookup.Load load = ReceiverBlockEntity.load(fitting);
        int[] inputs = data.getIntArray("inputs").length == 3 ? data.getIntArray("inputs") : new int[3], points = probes.clone();
        int slow = base;
        sweeping = CompletableFuture.supplyAsync(() -> Trace.run(it, kind, supply, aerial, load, inputs, points, slow), Util.backgroundExecutor());
    }

    @Override
    public void tick() {
        super.tick();
        sweep();
        if (sweeping != null && sweeping.isDone()) {
            trace = sweeping.isCompletedExceptionally() ? null : sweeping.join();
            sweeping = null;
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (view != null && button < 2) {
            int point = view.pointAt(mouseX, mouseY);
            if (point >= 0) {
                probes[button] = point;
                sweep();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        CircuitClient.frame(g, left, top, WIDTH, HEIGHT);
        g.drawString(font, title, left + 8, top + 6, CircuitClient.INK, false);
        if (view != null) {
            view.render(g, font, null);
            for (int k = 0; k < 2; k++) BoardView.line(g, view.x(probes[k]) - 4, view.y(probes[k]), view.x(probes[k]) + 4, view.y(probes[k]), 8, BEAM[k] & 0xC0FFFFFF);
        } else {
            g.fill(left + 7, top + 18, left + 7 + BoardView.WIDTH, top + 18 + BoardView.HEIGHT, 0xFFA79F8D);
            g.drawWordWrap(font, Component.translatable("menu.trtr.scope.no_board"), left + 27, top + 66, BoardView.WIDTH - 40, CircuitClient.INK);
        }
        int x = left + TUBE_X, y = top + TUBE_Y, wide = 224;
        g.fill(x - 1, y - 1, x + wide + 1, y + TUBE_HEIGHT + 1, 0xFF3A362E);
        g.fill(x, y, x + wide, y + TUBE_HEIGHT, 0xFF0E1C14);
        for (int k = 1; k < 10; k++) g.fill(x + wide * k / 10, y, x + wide * k / 10 + 1, y + TUBE_HEIGHT, k == 5 ? 0xFF2F5A40 : 0xFF1B3526);
        for (int k = 1; k < 8; k++) g.fill(x, y + TUBE_HEIGHT * k / 8, x + wide, y + TUBE_HEIGHT * k / 8 + 1, k == 4 ? 0xFF2F5A40 : 0xFF1B3526);
        int side = left + 238;
        if (trace != null) {
            for (int channel = line() ? 0 : 1; channel >= 0; channel--) {
                double per = trace.perDivision(channel);
                for (int column = 0; column < Trace.COLUMNS; column++) {
                    if (Double.isInfinite(trace.low()[channel][column])) continue;
                    float high = level(y, trace.high()[channel][column], per), low = level(y, trace.low()[channel][column], per);
                    float from = x + (float) column * wide / Trace.COLUMNS;
                    g.pose().pushPose();
                    g.pose().translate(from, high - 0.5F, 0);
                    g.pose().scale((float) wide / Trace.COLUMNS, Math.max(1, low - high + 1), 1);
                    g.fill(0, 0, 1, 1, BEAM[channel]);
                    g.pose().popPose();
                }
                g.fill(side, top + TUBE_Y + 2 + channel * 12, side + 6, top + TUBE_Y + 8 + channel * 12, 0xFF1E1B17);
                g.fill(side + 1, top + TUBE_Y + 3 + channel * 12, side + 5, top + TUBE_Y + 7 + channel * 12, BEAM[channel]);
                g.drawString(font, Component.translatable("menu.trtr.scope.volts", Parts.si(per, "V")), side + 9, top + TUBE_Y + 1 + channel * 12, CircuitClient.INK, false);
            }
            g.drawString(font, Component.translatable("menu.trtr.scope.time", Parts.si(trace.span() / 10, "s")), side, top + TUBE_Y + 28, CircuitClient.INK, false);
        }
        if (line()) {
            double hertz = data.getDouble("line_hertz"), volts = data.getDouble("line_volts");
            text(g, List.of(hertz > 0 ? Component.translatable("menu.trtr.scope.ac", Parts.si(volts, "V"), String.format(Locale.ROOT, "%.1f", hertz))
                    : Component.translatable("menu.trtr.scope.dc", Parts.si(volts, "V"))), side, top + 62, 76, top + 145, CircuitClient.INK);
        } else {
            text(g, List.of(Component.translatable("menu.trtr.scope.hint")), side, top + 62, 76, top + 145, CircuitClient.INK);
        }
    }

    private static float level(int top, double volts, double per) {
        return (float) (top + TUBE_HEIGHT / 2.0 - Math.clamp(volts / per, -4, 4) * TUBE_HEIGHT / 8);
    }
}
