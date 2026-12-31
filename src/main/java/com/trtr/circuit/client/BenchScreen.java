package com.trtr.circuit.client;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.trtr.circuit.BenchBlockEntity;
import com.trtr.circuit.BenchMenu;
import com.trtr.circuit.Board;
import com.trtr.circuit.Making;
import com.trtr.circuit.Part;
import com.trtr.circuit.Parts;
import com.trtr.circuit.Trial;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 电工台。“装板”一页：从背包拿起元件，点一下板子就放下，右键转方向；从一个接线柱拖到另一个就是一根线；
 * 点元件把它拿回手里，右键剪线；滚轮拧旋钮。右边选当哪种机器试，线就按电压上色，元件旁边写着电流。
 * “做元件”一页：拨匝数、直径、面积，数值跟着变，按一下就做。
 */
public final class BenchScreen extends AbstractContainerScreen<BenchMenu> {
    private static final int BOARD_X = 7, BOARD_Y = 18, SIDE_X = 238, SIDE_WIDTH = 75;

    private boolean making;
    private Trial.Use use;
    private final int[] levels = new int[3];
    private BoardView view;
    private ItemStack seen = ItemStack.EMPTY;
    private Trial trial;
    private CompletableFuture<Trial> trying;
    private int turn;
    private int dragFrom = -1;
    private Making.Recipe recipe = Making.COIL.nearest(50, 8, 0);
    private final List<Button> boardButtons = new ArrayList<>(), kindButtons = new ArrayList<>();
    private Button make;

    public BenchScreen(BenchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = BenchMenu.WIDTH;
        imageHeight = BenchMenu.HEIGHT;
        titleLabelY = 6;
        inventoryLabelY = -100;
    }

    private void send(int button) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button);
    }

    private Button button(Component text, int x, int y, int width, String hint, Button.OnPress press) {
        Button made = Button.builder(text, press).bounds(leftPos + x, topPos + y, width, 14).build();
        if (hint != null) made.setTooltip(Tooltip.create(Component.translatable("menu.trtr.bench." + hint)));
        return addRenderableWidget(made);
    }

    @Override
    protected void init() {
        super.init();
        boardButtons.clear();
        kindButtons.clear();
        button(Component.translatable("menu.trtr.bench.board"), SIDE_X, 3, 37, null, press -> page(false)).active = making;
        button(Component.translatable("menu.trtr.bench.parts"), SIDE_X + 38, 3, 37, null, press -> page(true)).active = !making;
        if (making) {
            initMaking();
            return;
        }
        boardButtons.add(button(Component.literal("-"), SIDE_X, 19, 14, "volts_hint", press -> tap(-1)));
        boardButtons.add(button(Component.literal("+"), SIDE_X + SIDE_WIDTH - 14, 19, 14, "volts_hint", press -> tap(1)));
        boardButtons.add(button(tryLabel(), SIDE_X, 35, SIDE_WIDTH, "try_hint", press -> {
            Trial.Use[] all = Trial.Use.values();
            use = use == null ? all[0] : use.ordinal() + 1 < all.length ? all[use.ordinal() + 1] : null;
            seen = ItemStack.EMPTY;
            press.setMessage(tryLabel());
        }));
        boardButtons.add(button(Component.translatable("menu.trtr.bench.draw"), 198, 153, 38, "draw_hint", press -> send(BenchMenu.DRAW)));
        boardButtons.add(button(Component.translatable("menu.trtr.bench.build"), 237, 153, 38, "build_hint", press -> send(BenchMenu.BUILD)));
        boardButtons.add(button(Component.translatable("menu.trtr.bench.clear"), 276, 153, 37, "clear_hint", press -> send(BenchMenu.CLEAR)));
    }

    private Component tryLabel() {
        return Component.translatable("menu.trtr.bench.try." + (use == null ? "none" : use.key()));
    }

    /** 直接翻到“做元件”，或当 use 那种机器试（自检拍照用）。 */
    public void show(boolean making, Trial.Use use) {
        this.use = use;
        seen = ItemStack.EMPTY;
        page(making);
    }

    private void page(boolean making) {
        this.making = making;
        rebuildWidgets();
    }

    private void tap(int step) {
        Board board = menu.board();
        if (board == null) return;
        int at = 0;
        for (int k = 0; k < Board.TAPS.length; k++) if (Math.abs(Board.TAPS[k] - board.volts()) < Math.abs(Board.TAPS[at] - board.volts())) at = k;
        send(BenchMenu.with(BenchMenu.VOLTS, Math.clamp(at + step, 0, Board.TAPS.length - 1)));
    }

    // ---- making parts

    private void initMaking() {
        for (Making kind : Making.values()) {
            int k = kind.ordinal();
            Button made = button(Component.empty(), BOARD_X + 4 + k * 31, 24, 28, null, press -> {
                recipe = kind.clamped(kind.axes[0].values().length / 2, 0, 0);
                rebuildWidgets();
            });
            made.setHeight(20);
            made.setTooltip(Tooltip.create(new ItemStack(kind.item()).getHoverName()));
            made.active = kind != recipe.kind();
            kindButtons.add(made);
        }
        for (int axis = 0; axis < recipe.kind().axes.length; axis++) addRenderableWidget(new Knob(axis));
        make = button(Component.translatable("menu.trtr.bench.make"), 198, 153, 77, null, press -> send(BenchMenu.with(BenchMenu.MAKE, recipe.packed())));
    }

    /** 做元件时的一个旋钮：只停在现成的值上。 */
    private final class Knob extends AbstractSliderButton {
        private final int axis;

        Knob(int axis) {
            super(leftPos + BOARD_X + 8, topPos + 52 + axis * 24, 150, 18, Component.empty(), 0);
            this.axis = axis;
            value = (double) recipe.knob(axis) / Math.max(1, recipe.kind().axes[axis].values().length - 1);
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.translatable("part.trtr.axis." + recipe.kind().axes[axis].key(), Parts.knob(recipe, axis)));
        }

        @Override
        protected void applyValue() {
            int last = recipe.kind().axes[axis].values().length - 1;
            recipe = recipe.with(axis, (int) Math.round(value * last));
            value = (double) recipe.knob(axis) / Math.max(1, last);
        }

        /** 滚轮一格一格地拨。 */
        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            int last = recipe.kind().axes[axis].values().length - 1;
            recipe = recipe.with(axis, Math.clamp(recipe.knob(axis) + (int) Math.signum(scrollY), 0, last));
            value = (double) recipe.knob(axis) / Math.max(1, last);
            updateMessage();
            return true;
        }
    }

    // ---- state

    @Override
    protected void containerTick() {
        super.containerTick();
        ItemStack now = menu.boardStack();
        if (now != seen) {
            boolean same = ItemStack.matches(now, seen);
            seen = now;
            if (!same) {
                Board board = menu.board();
                view = board == null ? null : new BoardView(board, leftPos + BOARD_X, topPos + BOARD_Y);
                trying = null;
                if (board == null || use == null || board.kind() == Board.Kind.COPPER_CLAD) {
                    trial = null;
                } else {
                    Trial.Use as = use;
                    int[] given = levels.clone();
                    trying = CompletableFuture.supplyAsync(() -> Trial.run(board, as, given), Util.backgroundExecutor());
                }
            }
        }
        if (trying != null && trying.isDone()) {
            trial = trying.isCompletedExceptionally() ? null : trying.join();
            trying = null;
        }
        if (!making && boardButtons.size() == 6) {
            boolean any = menu.board() != null;
            for (Button button : boardButtons) button.active = any;
            boardButtons.get(4).active = any && menu.design() != null;
        }
        if (make != null && making) make.active = Making.affords(minecraft.player, recipe.kind().cost(recipe));
    }

    /** 试出来的结果，只在它说的就是这块板子时用。 */
    private Trial shown() {
        return trial != null && view != null && trial.amperes().length == view.board.parts().size() && trial.volts().length == view.board.points() ? trial : null;
    }

    private boolean onBoard(double mouseX, double mouseY) {
        return !making && view != null && mouseX >= view.left && mouseX < view.left + BoardView.WIDTH && mouseY >= view.top && mouseY < view.top + BoardView.HEIGHT;
    }

    private Board.Placed carried(double mouseX, double mouseY) {
        ItemStack held = menu.getCarried();
        int[] cell = view.cellAt(mouseX, mouseY);
        return cell == null || Part.of(held) == null ? null : new Board.Placed(held.copyWithCount(1), cell[0], cell[1], turn, 0.5F);
    }

    // ---- mouse

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!onBoard(mouseX, mouseY)) return super.mouseClicked(mouseX, mouseY, button);
        Board board = view.board;
        boolean holding = Part.of(menu.getCarried()) != null;
        int part = view.partAt(mouseX, mouseY), point = view.pointAt(mouseX, mouseY);
        if (button == 1) {
            if (holding) {
                turn = turn + 1 & 3;
            } else {
                int wire = view.wireAt(mouseX, mouseY);
                if (wire >= 0) send(BenchMenu.with(BenchMenu.CUT, wire));
                else if (part >= 0) send(BenchMenu.with(BenchMenu.PICK, part));
            }
            return true;
        }
        if (button != 0) return true;
        if (use == Trial.Use.CONTROL && point >= board.kind().grid() && !holding) {
            int input = board.terminal(point).ordinal() - Board.Terminal.INPUT_1.ordinal();
            if (input >= 0 && input < 3 && hasShiftDown()) {
                levels[input] = levels[input] == 0 ? 15 : 0;
                seen = ItemStack.EMPTY;
                return true;
            }
        }
        if (holding) {
            Board.Placed placed = carried(mouseX, mouseY);
            if (placed != null && board.fits(placed)) send(BenchMenu.place(placed.x(), placed.y(), placed.turn()));
        } else if (part >= 0 && (point < 0 || board.terminal(point) == null && nearerBody(part, point, mouseX, mouseY))) {
            turn = board.parts().get(part).turn();
            send(BenchMenu.with(BenchMenu.PICK, part));
        } else if (point >= 0) {
            dragFrom = point;
        }
        return true;
    }

    private boolean nearerBody(int part, int point, double mouseX, double mouseY) {
        Board.Placed placed = view.board.parts().get(part);
        int centre = view.board.point(placed.x(), placed.y());
        return Math.hypot(mouseX - view.x(centre), mouseY - view.y(centre)) <= Math.hypot(mouseX - view.x(point), mouseY - view.y(point)) + 1;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        return dragFrom >= 0 || onBoard(mouseX, mouseY) && button == 0 || super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (dragFrom >= 0) {
            int to = view == null ? -1 : view.pointAt(mouseX, mouseY);
            if (to >= 0 && to != dragFrom) send(BenchMenu.wire(dragFrom, to));
            dragFrom = -1;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (onBoard(mouseX, mouseY) && scrollY != 0) {
            int part = view.partAt(mouseX, mouseY);
            if (part >= 0 && Parts.adjustable(view.board.parts().get(part).stack())) {
                int now = Math.round(view.board.parts().get(part).setting() * 100), step = hasShiftDown() ? 1 : 5;
                send(BenchMenu.knob(part, Math.clamp(now + (scrollY > 0 ? step : -step), 0, 100)));
            } else if (Part.of(menu.getCarried()) != null) {
                turn = turn + (scrollY > 0 ? 1 : 3) & 3;
            }
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_R && Part.of(menu.getCarried()) != null) {
            turn = turn + 1 & 3;
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    // ---- drawing

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        CircuitClient.frame(g, leftPos, topPos, imageWidth, imageHeight);
        for (Slot slot : menu.slots) CircuitClient.slot(g, leftPos + slot.x, topPos + slot.y);
        if (menu.getSlot(1).getItem().isEmpty()) {
            g.renderFakeItem(new ItemStack(Items.PAPER), leftPos + 178, topPos + 174);
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            g.fill(leftPos + 178, topPos + 174, leftPos + 194, topPos + 190, 0xB09F9786);
            g.pose().popPose();
        }
        if (making) {
            renderMaking(g);
            return;
        }
        if (view == null) {
            g.fill(leftPos + BOARD_X, topPos + BOARD_Y, leftPos + BOARD_X + BoardView.WIDTH, topPos + BOARD_Y + BoardView.HEIGHT, 0xFFA79F8D);
            g.drawWordWrap(font, Component.translatable("menu.trtr.bench.empty"), leftPos + BOARD_X + 20, topPos + BOARD_Y + 50, BoardView.WIDTH - 40, CircuitClient.INK);
            return;
        }
        Board design = menu.design();
        view.render(g, font, shown());
        if (design != null && design.kind().columns <= view.board.kind().columns && design.kind().rows <= view.board.kind().rows) {
            for (Board.Placed placed : design.parts()) if (view.board.fits(placed)) view.footprint(g, placed);
        }
        if (dragFrom >= 0) BoardView.line(g, view.x(dragFrom), view.y(dragFrom), mouseX, mouseY, 1.7F, 0xFFFFFFFF);
        if (onBoard(mouseX, mouseY)) {
            Board.Placed placed = carried(mouseX, mouseY);
            if (placed != null) view.ghost(g, placed);
            else {
                int point = view.pointAt(mouseX, mouseY);
                if (point >= 0) BoardView.line(g, view.x(point) - 3, view.y(point), view.x(point) + 3, view.y(point), 6, 0x80FFFFFF);
            }
        }
        renderSide(g);
    }

    private void renderSide(GuiGraphics g) {
        int x = leftPos + SIDE_X, y = topPos + 22;
        g.drawCenteredString(font, Parts.si(view.board.volts(), "V"), x + SIDE_WIDTH / 2, y, 0xFFFFF2C8);
        Trial now = shown();
        y = topPos + 53;
        if (now != null && now.curve().length > 0) {
            CircuitClient.graph(g, x, y, SIDE_WIDTH, 40, now.curve());
            BoardView.small(g, font, now.from(), x + 16, y + 42, 0.75F, CircuitClient.INK, false);
            BoardView.small(g, font, now.to(), x + SIDE_WIDTH - 16, y + 42, 0.75F, CircuitClient.INK, false);
            y += 53;
        }
        Component note = trying != null ? Component.translatable("menu.trtr.bench.trying") : use == null ? Component.translatable("menu.trtr.bench.help")
                : view.board.kind() == Board.Kind.COPPER_CLAD ? Component.translatable("menu.trtr.bench.copper") : use == Trial.Use.CONTROL ? inputs() : Component.empty();
        text(g, List.of(note), x, y, SIDE_WIDTH, topPos + 150);
        if (now != null) text(g, now.lines(), leftPos + 198, topPos + 171, 116, topPos + HEIGHT_LIMIT);
        else text(g, List.of(hint()), leftPos + 198, topPos + 171, 116, topPos + HEIGHT_LIMIT);
    }

    private static final int HEIGHT_LIMIT = 232;

    private Component inputs() {
        return Component.translatable("menu.trtr.bench.inputs", levels[0], levels[1], levels[2]);
    }

    /** 台上缺什么，说一句。 */
    private Component hint() {
        Board design = menu.design();
        if (design == null) return Component.translatable(menu.getSlot(1).getItem().isEmpty() ? "menu.trtr.bench.paper_hint" : "menu.trtr.bench.drawable");
        if (!view.board.parts().isEmpty()) return Component.empty();
        if (!BenchBlockEntity.suits(design, view.board.kind())) return Component.translatable("menu.trtr.bench.too_small");
        if (view.board.kind() == Board.Kind.COPPER_CLAD) return Component.translatable("menu.trtr.bench.traceable");
        ItemStack missing = minecraft.player.hasInfiniteMaterials() ? ItemStack.EMPTY : BenchBlockEntity.missing(design, minecraft.player.getInventory());
        return missing.isEmpty() ? Component.translatable("menu.trtr.bench.buildable")
                : Component.translatable("menu.trtr.bench.missing", missing.getHoverName(), Parts.describe(Part.of(missing)));
    }

    /** 几段话按宽度折行，从 y 往下写，写到 bottom 为止。小号字。 */
    private void text(GuiGraphics g, List<Component> lines, int x, int y, int width, int bottom) {
        float scale = 0.75F;
        for (Component line : lines) {
            for (FormattedCharSequence row : font.split(line, (int) (width / scale))) {
                if (y + 7 > bottom) return;
                g.pose().pushPose();
                g.pose().translate(x, y, 0);
                g.pose().scale(scale, scale, 1);
                g.drawString(font, row, 0, 0, CircuitClient.INK, false);
                g.pose().popPose();
                y += 8;
            }
            y += 2;
        }
    }

    private void renderMaking(GuiGraphics g) {
        int x = leftPos + BOARD_X, y = topPos + BOARD_Y;
        g.fill(x, y, x + BoardView.WIDTH, y + BoardView.HEIGHT, 0xFFB7AF9E);
        ItemStack made = recipe.kind().stack(recipe, 1);
        g.pose().pushPose();
        g.pose().translate(x + 170, y + 36, 0);
        g.pose().scale(2.5F, 2.5F, 1);
        g.renderItem(made, 0, 0);
        g.pose().popPose();
        g.drawString(font, made.getHoverName().copy().append(made.getCount() > 1 ? " ×" + made.getCount() : ""), x + 8, y + 104, CircuitClient.INK, false);
        g.drawString(font, Parts.describe(Part.of(made)), x + 8, y + 115, 0xFF1F5E68, false);
        int row = topPos + 24;
        g.drawString(font, Component.translatable("menu.trtr.bench.cost"), leftPos + SIDE_X, row, CircuitClient.INK, false);
        for (Making.Cost cost : recipe.kind().cost(recipe)) {
            row += 18;
            int have = Making.count(minecraft.player, cost.tag());
            ItemStack[] shown = net.minecraft.world.item.crafting.Ingredient.of(cost.tag()).getItems();
            if (shown.length > 0) g.renderItem(shown[(int) (Util.getMillis() / 1500 % shown.length)], leftPos + SIDE_X, row - 5);
            boolean enough = have >= cost.count() || minecraft.player.hasInfiniteMaterials();
            g.drawString(font, cost.count() + " (" + have + ")", leftPos + SIDE_X + 20, row, enough ? 0xFF2E6B1F : 0xFFB02020, false);
        }
        text(g, List.of(Component.translatable("menu.trtr.bench.making." + recipe.kind().getSerializedName())), leftPos + 198, topPos + 171, 116, topPos + HEIGHT_LIMIT);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, titleLabelX, titleLabelY, CircuitClient.INK, false);
        if (making) {
            for (Making kind : Making.values()) {
                Button button = kindButtons.get(kind.ordinal());
                g.renderItem(new ItemStack(kind.item()), button.getX() - leftPos + 6, button.getY() - topPos + 2);
            }
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
        if (onBoard(mouseX, mouseY) && menu.getCarried().isEmpty() && dragFrom < 0) boardTooltip(g, mouseX, mouseY);
    }

    private void boardTooltip(GuiGraphics g, int mouseX, int mouseY) {
        Trial now = shown();
        int part = view.partAt(mouseX, mouseY), point = view.pointAt(mouseX, mouseY);
        List<Component> lines = new ArrayList<>();
        if (part >= 0) {
            Board.Placed placed = view.board.parts().get(part);
            lines.add(placed.stack().getHoverName());
            lines.add(Parts.describe(placed.part()).withStyle(ChatFormatting.DARK_AQUA));
            if (Parts.adjustable(placed.stack())) lines.add(Component.translatable("menu.trtr.bench.knob", Math.round(placed.setting() * 100)).withStyle(ChatFormatting.GRAY));
            if (now != null) {
                MutableComponent line = Component.translatable("menu.trtr.bench.current", Parts.si(now.amperes()[part], "A")).withStyle(ChatFormatting.YELLOW);
                lines.add(now.pulled()[part] ? line.append(Component.translatable("menu.trtr.bench.pulled")) : line);
            }
        } else if (point >= 0) {
            Board.Terminal terminal = view.board.terminal(point);
            if (terminal != null) {
                lines.add(Component.translatable("terminal.trtr." + terminal.key()));
                lines.add(Component.translatable("terminal.trtr." + terminal.key() + ".hint").withStyle(ChatFormatting.GRAY));
            }
            if (now != null && !Double.isNaN(now.volts()[point])) lines.add(Component.literal(Parts.si(now.volts()[point], "V")).withStyle(ChatFormatting.YELLOW));
        }
        if (!lines.isEmpty()) g.renderComponentTooltip(font, lines, mouseX, mouseY);
    }
}
