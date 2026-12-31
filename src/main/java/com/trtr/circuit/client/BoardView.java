package com.trtr.circuit.client;

import com.mojang.math.Axis;
import com.trtr.circuit.Board;
import com.trtr.circuit.Part;
import com.trtr.circuit.Parts;
import com.trtr.circuit.Trial;
import com.trtr.circuit.Wiring;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** 一块板子画在屏幕上：底板、接线柱、端子、线、元件；试过以后线的颜色是电压，元件旁边是电流。鼠标指着什么也问它。 */
public final class BoardView {
    public static final int WIDTH = 226, HEIGHT = 128;
    private static final int GRID_WIDTH = 176, GRID_HEIGHT = 110, GRID_X = 25, GRID_Y = 11;
    private static final int[] INSULATION = {0xFFB5442E, 0xFF2E6FB5, 0xFF3C8B45, 0xFFC79A2B, 0xFF7A4FA0, 0xFF3A3A3A};

    public final Board board;
    public final int left, top;
    public final float pitch;
    private final float x0, y0;

    public BoardView(Board board, int left, int top) {
        this.board = board;
        this.left = left;
        this.top = top;
        Board.Kind kind = board.kind();
        pitch = Math.min((float) GRID_WIDTH / (kind.columns - 1), (float) GRID_HEIGHT / (kind.rows - 1));
        x0 = left + GRID_X + (GRID_WIDTH - pitch * (kind.columns - 1)) / 2;
        y0 = top + GRID_Y + (GRID_HEIGHT - pitch * (kind.rows - 1)) / 2;
    }

    public float x(int point) {
        Board.Terminal terminal = board.terminal(point);
        return terminal == null ? x0 + point % board.kind().columns * pitch : terminal.left ? left + 11 : left + WIDTH - 11;
    }

    public float y(int point) {
        Board.Terminal terminal = board.terminal(point);
        return terminal == null ? y0 + point / board.kind().columns * pitch : top + 16 + terminal.height * (HEIGHT - 23);
    }

    // ---- what the mouse is on

    /** 鼠标底下的点；没有是 -1。 */
    public int pointAt(double mouseX, double mouseY) {
        double reach = Math.min(5, pitch * 0.4), best = reach * reach;
        int found = -1;
        for (int point = 0; point < board.points(); point++) {
            double limit = board.terminal(point) != null ? 49 : best;
            double dx = mouseX - x(point), dy = mouseY - y(point), square = dx * dx + dy * dy;
            if (square <= limit) {
                best = Math.min(best, square);
                found = point;
            }
        }
        return found;
    }

    /** 鼠标底下的格子 {x, y}；不在板上返回 null。 */
    public int[] cellAt(double mouseX, double mouseY) {
        int column = Math.round((float) (mouseX - x0) / pitch), row = Math.round((float) (mouseY - y0) / pitch);
        return column < 0 || row < 0 || column >= board.kind().columns || row >= board.kind().rows ? null : new int[] {column, row};
    }

    private float icon() {
        return Math.clamp(pitch * 1.05F, 12, 20);
    }

    public int partAt(double mouseX, double mouseY) {
        double half = icon() / 2;
        for (int part = board.parts().size() - 1; part >= 0; part--) {
            Board.Placed placed = board.parts().get(part);
            if (Math.abs(mouseX - x0 - placed.x() * pitch) <= half && Math.abs(mouseY - y0 - placed.y() * pitch) <= half) return part;
        }
        return -1;
    }

    public int wireAt(double mouseX, double mouseY) {
        for (int k = board.wires().size() - 1; k >= 0; k--) {
            Board.Wire wire = board.wires().get(k);
            double ax = x(wire.a()), ay = y(wire.a()), bx = x(wire.b()) - ax, by = y(wire.b()) - ay, square = bx * bx + by * by;
            double t = square == 0 ? 0 : Math.clamp(((mouseX - ax) * bx + (mouseY - ay) * by) / square, 0, 1);
            if (Math.hypot(mouseX - ax - t * bx, mouseY - ay - t * by) < 2.5) return k;
        }
        return -1;
    }

    // ---- drawing

    public static void line(GuiGraphics g, float x1, float y1, float x2, float y2, float width, int color) {
        g.pose().pushPose();
        g.pose().translate(x1, y1, 0);
        g.pose().mulPose(Axis.ZP.rotation((float) Math.atan2(y2 - y1, x2 - x1)));
        g.pose().scale((float) Math.hypot(x2 - x1, y2 - y1), width, 1);
        g.pose().translate(0, -0.5F, 0);
        g.fill(0, 0, 1, 1, color);
        g.pose().popPose();
    }

    private static void dot(GuiGraphics g, float x, float y, float size, int color) {
        line(g, x - size / 2, y, x + size / 2, y, size, color);
    }

    static void small(GuiGraphics g, Font font, String text, float x, float y, float scale, int color, boolean shadow) {
        g.pose().pushPose();
        g.pose().translate(x - font.width(text) * scale / 2, y, 210); // over the item pictures
        g.pose().scale(scale, scale, 1);
        g.drawString(font, text, 0, 0, color, shadow);
        g.pose().popPose();
    }

    private int voltageColor(Trial trial, int point) {
        double volts = trial.volts()[point];
        if (Double.isNaN(volts)) return 0xFF808080;
        double share = Math.clamp(volts / Math.max(1, board.volts()), -1, 1);
        // Earth green-blue, the full supply red, below earth violet.
        int red = (int) (60 + 180 * Math.max(0, share) + 60 * Math.max(0, -share)), green = (int) (130 * (1 - Math.abs(share)) + 40), blue = (int) (190 * (1 - Math.max(0, share)) + 20);
        return 0xFF000000 | Math.min(255, red) << 16 | Math.min(255, green) << 8 | Math.min(255, blue);
    }

    public void render(GuiGraphics g, Font font, Trial trial) {
        background(g);
        for (int point = 0; point < board.kind().grid(); point++) {
            dot(g, x(point), y(point), Math.min(3, pitch / 5), board.kind() == Board.Kind.WOODEN ? 0xFF8A7A52 : board.kind() == Board.Kind.CHASSIS ? 0xFF5B6066 : 0xFFD9C07A);
        }
        for (Board.Terminal terminal : Board.Terminal.values()) {
            int point = board.point(terminal);
            dot(g, x(point), y(point), 9, 0xFF4A3A1A);
            dot(g, x(point), y(point), 7, trial == null ? 0xFFD8AE4A : voltageColor(trial, point));
            small(g, font, Component.translatable("terminal.trtr." + terminal.key()).getString(), x(point), y(point) - 14, 1, 0xFFF4EBD0, true);
        }
        for (Board.Placed placed : board.parts()) leads(g, placed, 0xFF9FA4A8);
        for (int k = 0; k < board.parts().size(); k++) {
            for (int j = 0; j < k; j++) {
                Board.Placed a = board.parts().get(j), b = board.parts().get(k);
                if (Wiring.coupling(a, b) != 0) coupled(g, a, b);
            }
        }
        boolean printed = board.kind() == Board.Kind.PRINTED || board.kind() == Board.Kind.COPPER_CLAD;
        for (int k = 0; k < board.wires().size(); k++) {
            Board.Wire wire = board.wires().get(k);
            int color = trial != null ? voltageColor(trial, wire.a()) : printed ? board.kind() == Board.Kind.PRINTED ? 0xFFD98A4E : 0xFF1E1A16
                    : INSULATION[(wire.a() * 7 + wire.b()) % INSULATION.length];
            float ax = x(wire.a()), ay = y(wire.a()), bx = x(wire.b()), by = y(wire.b());
            if (!printed) line(g, ax, ay + 0.6F, bx, by + 0.6F, 2.4F, 0x60000000);
            line(g, ax, ay, bx, by, 1.7F, color);
            dot(g, ax, ay, 3.4F, color);
            dot(g, bx, by, 3.4F, color);
        }
        for (int part = 0; part < board.parts().size(); part++) {
            Board.Placed placed = board.parts().get(part);
            if (trial != null && trial.over() == part) dot(g, x0 + placed.x() * pitch, y0 + placed.y() * pitch, icon() + 4, 0x90FF4020);
            body(g, placed.stack(), x0 + placed.x() * pitch, y0 + placed.y() * pitch);
            pins(g, font, placed);
            if (Parts.adjustable(placed.stack())) gauge(g, placed);
            if (trial != null && Math.abs(trial.amperes()[part]) > 1e-9) {
                small(g, font, Parts.si(Math.abs(trial.amperes()[part]), "A"), x0 + placed.x() * pitch, y0 + placed.y() * pitch + icon() / 2 - 2, 0.5F, 0xFFFFF27A, true);
            }
        }
    }

    private void background(GuiGraphics g) {
        int face = switch (board.kind()) {
            case WOODEN -> 0xFFB48A55;
            case CHASSIS -> 0xFF8D9399;
            case COPPER_CLAD -> 0xFFC4784A;
            case PRINTED -> 0xFF6B4426;
        };
        g.fill(left, top, left + WIDTH, top + HEIGHT, 0xFF2B241B);
        g.fill(left + 1, top + 1, left + WIDTH - 1, top + HEIGHT - 1, 0xFF4B4234);
        int x1 = left + 21, x2 = left + WIDTH - 21;
        g.fill(x1, top + 3, x2, top + HEIGHT - 3, face);
        g.fill(x1, top + 3, x2, top + 4, 0x40FFFFFF);
        g.fill(x1, top + HEIGHT - 4, x2, top + HEIGHT - 3, 0x50000000);
        if (board.kind() == Board.Kind.WOODEN) {
            for (int y = top + 9; y < top + HEIGHT - 5; y += 9) g.fill(x1 + 3 + y * 7 % 40, y, x2 - 4 - y * 13 % 60, y + 1, 0x18000000);
        }
    }

    private void leads(GuiGraphics g, Board.Placed placed, int color) {
        float cx = x0 + placed.x() * pitch, cy = y0 + placed.y() * pitch;
        for (int pin = 0; pin < Parts.of(placed.stack()).kind().pins; pin++) {
            int[] at = placed.pin(pin);
            line(g, cx, cy, x0 + at[0] * pitch, y0 + at[1] * pitch, 1.2F, color);
            dot(g, x0 + at[0] * pitch, y0 + at[1] * pitch, 2.6F, 0xFFD6DBDF);
        }
    }

    /** 互相耦合的两只线圈之间画几道虚线。 */
    private void coupled(GuiGraphics g, Board.Placed a, Board.Placed b) {
        float ax = x0 + a.x() * pitch, ay = y0 + a.y() * pitch, bx = x0 + b.x() * pitch, by = y0 + b.y() * pitch;
        for (int k = 0; k < 5; k++) {
            float t = (k + 0.5F) / 5;
            dot(g, ax + (bx - ax) * t + (by == ay ? 0 : 5), ay + (by - ay) * t + (by == ay ? 5 : 0), 1.4F, 0xFFFFE9A0);
        }
    }

    private void body(GuiGraphics g, ItemStack stack, float cx, float cy) {
        float size = icon() / 16;
        g.pose().pushPose();
        g.pose().translate(cx - 8 * size, cy - 8 * size, 0);
        g.pose().scale(size, size, 1);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
    }

    /** 三只脚以上的元件，每只脚旁边写它是什么。 */
    private void pins(GuiGraphics g, Font font, Board.Placed placed) {
        String[] names = switch (Parts.of(placed.stack()).kind()) {
            case TRIODE -> new String[] {"A", "G", "K"};
            case TRANSISTOR -> new String[] {"C", "B", "E"};
            case RELAY -> new String[] {"~", "~", "C", "NO", "NC"};
            case CHIP -> new String[] {"A", "1", "2", "3", "+", "O1", "O2", "E"};
            case DIODE, VACUUM_DIODE -> new String[] {"+", "-"};
            default -> new String[0];
        };
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        for (int pin = 0; pin < names.length; pin++) {
            int[] at = placed.pin(pin);
            small(g, font, names[pin], x0 + at[0] * pitch + 3.5F, y0 + at[1] * pitch + 1, 0.5F, 0xFFFFFFFF, true);
        }
        g.pose().popPose();
    }

    /** 旋钮拧到哪里：元件底下一条小刻度。 */
    private void gauge(GuiGraphics g, Board.Placed placed) {
        float half = icon() / 2, cx = x0 + placed.x() * pitch, y = y0 + placed.y() * pitch - half - 1.5F;
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        line(g, cx - half, y, cx + half, y, 2, 0xFF202020);
        line(g, cx - half, y, cx - half + 2 * half * placed.setting(), y, 1.2F, 0xFF7FE0FF);
        g.pose().popPose();
    }

    /** 手里的元件还没放下，跟着鼠标画个影子。 */
    public void ghost(GuiGraphics g, Board.Placed placed) {
        boolean fits = board.fits(placed);
        leads(g, placed, fits ? 0xA0FFFFFF : 0xA0FF5040);
        dot(g, x0 + placed.x() * pitch, y0 + placed.y() * pitch, icon() + 2, fits ? 0x5060FF60 : 0x60FF3020);
    }

    /** 图纸上的一件：空着的位置，淡淡画出来。 */
    public void footprint(GuiGraphics g, Board.Placed placed) {
        leads(g, placed, 0x60FFFFFF);
        dot(g, x0 + placed.x() * pitch, y0 + placed.y() * pitch, icon(), 0x38FFFFFF);
    }
}
