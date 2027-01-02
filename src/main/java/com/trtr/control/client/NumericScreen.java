package com.trtr.control.client;

import static com.trtr.scene.NumericScene.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.trtr.control.ControlMenu;
import com.trtr.control.ControlModule;
import com.trtr.control.Panel;
import com.trtr.control.TapeItem;
import com.trtr.process.Numeric;
import com.trtr.scene.NumericScene;
import com.trtr.scene.SceneCanvas;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** 数控柜的柜面：画面见 {@link NumericScene}。一段一行的部件号是 动作 × 1000 + 第几段。 */
public final class NumericScreen extends PanelScreen {
    private static final int READ = 99, KEY_MILLIS = 160;
    private static final int[] KEY_ACTIONS = {Panel.HOME, Panel.TOUCH, Panel.DRY_RUN, Panel.SURVEY, Panel.START, Panel.HOLD};
    private static final String[] KEY_NAMES = {"home", "touch", "dry_run", "survey", "start", "hold"};

    private int from, pressed = -1;
    private long pressedAt;

    public NumericScreen(ControlMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    private ListTag program() {
        return data().getList("program", 10);
    }

    private ItemStack part(int row) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(program().getCompound(row).getString("part"))));
    }

    @Override
    boolean offered(ItemStack stack) {
        return stack.getItem() instanceof TapeItem || stack.is(Items.PAPER) && data().getCompound("tape").isEmpty() || stack.is(ControlModule.MEMORY_BOARD.get())
                || stack.is(com.trtr.electric.ElectricModule.DRY_CELL.get());
    }

    private double wheel() {
        return held(Panel.SETPOINT, data().getDouble("offset") / Numeric.WHEEL / 2 + .5);
    }

    @Override
    protected void paint(SceneCanvas canvas, double t) {
        CompoundTag data = data();
        boolean tape = !data.getCompound("tape").isEmpty(), running = data.getBoolean("running");
        int rows = tape || data.getBoolean("memory") ? program().size() : -1;
        from = Math.clamp(from, 0, Math.max(0, rows + 1 - ROWS));
        if (pressed >= 0 && net.minecraft.Util.getMillis() - pressedAt > KEY_MILLIS) pressed = -1;
        NumericScene.paint(canvas, new View(rows, from, data.getInt("at"), data.getBoolean("writes") && !running, tape, data.getInt("passes") / Numeric.TAPE_LIFE, data.getBoolean("memory"),
                data.getInt("cell") < 0 ? -1 : data.getInt("cell") / 100.0, running, data.getBoolean("powered"), data.getBoolean("on"),
                new boolean[] {data.getBoolean("homed"), data.getBoolean("touched"), data.getBoolean("cutter"), !data.getString("fault").equals("none")}, data.getBoolean("surveyed"), wheel(), pressed), t);
    }

    @Override
    protected void overlay(GuiGraphics graphics, double t) {
        fitted(graphics, Component.literal(String.format(Locale.ROOT, "%+.3f", (2 * wheel() - 1) * Numeric.WHEEL / 1000)), SHOWN_X + 3, SHOWN_Y + 4, SHOWN_W - 6, .5, GLOW);
        int at = data().getInt("at");
        for (int k = 0; k < ROWS && from + k < program().size(); k++) {
            int row = from + k, y = LIST_Y + 1 + k * ROW, count = program().getCompound(row).getInt("count");
            ItemStack part = part(row);
            graphics.renderFakeItem(part, ICON_X, y + 1);
            fitted(graphics, part.getHoverName(), NAME_X + 1, y + 6, NAME_W - 2, 0, row == at ? 0xFFFFE9B0 : 0xFFBFB39A);
            fitted(graphics, Component.literal(row == at ? data().getInt("done") + "/" + count : String.valueOf(count)), COUNT_X + 2, y + 6, COUNT_W - 4, 1, row == at ? 0xFFFFE9B0 : 0xFFBFB39A);
        }
    }

    @Override
    protected List<Part> parts() {
        CompoundTag data = data();
        List<Part> parts = new ArrayList<>();
        ItemStack tape = ItemStack.parseOptional(minecraft.level.registryAccess(), data.getCompound("tape"));
        parts.add(new Part(Panel.EJECT, TAPE_X, TAPE_Y, TAPE_W, TAPE_H, say("tape")).noting(say(tape.isEmpty() ? "tape_none" : data.getInt("passes") > Numeric.TAPE_LIFE / 2 ? "tape_worn" : "tape_hint")).holding(tape).taking(this::taken));
        parts.add(new Part(Panel.MEMORY, TAPE_X, MEMORY_Y, TAPE_W, MEMORY_H, say("memory")).noting(ProgramScreen.memoryNote(data)).taking(this::taken));
        parts.add(part(Panel.SWITCH, SWITCH_X - 2, SWITCH_Y - 1, 18, 22, "power"));
        parts.add(new Part(READ, LAMP_X - 6, LAMP_Y - 6, 62, 18, title).noting(lines().toArray(Component[]::new)));
        parts.add(new Part(Panel.SETPOINT, WHEEL_X - 17, WHEEL_Y - 16, 34, 34, say("offset")).noting(say("offset_hint")));
        for (int k = 0; k < ROWS && from + k < program().size(); k++) {
            int row = from + k, y = LIST_Y + 1 + k * ROW;
            parts.add(new Part(Panel.STEP_REMOVE * 1000 + row, LIST_X + 3, y, 16, ROW, say("block", row + 1)).noting(say("block_hint")));
            parts.add(new Part(Panel.STEP_TEST * 1000 + row, ICON_X - 1, y, NAME_W + 20, ROW, part(row).getHoverName()).noting(say("block_part")));
            parts.add(new Part(Panel.STEP_VALUE * 1000 + row, COUNT_X, y, COUNT_W, ROW, say("block_count")).noting(say("value_hint")));
        }
        int next = program().size() - from;
        if (data.getBoolean("writes") && !data.getBoolean("running") && next < ROWS) parts.add(new Part(Panel.STEP_ADD * 1000, LIST_X + 4, LIST_Y + 2 + next * ROW, LIST_W - 8, ROW - 2, say("add_block")));
        for (int k = 0; k < KEYS; k++) parts.add(new Part(KEY_ACTIONS[k], keyX(k), keyY(k), KEY_W, KEY_H, say("key." + KEY_NAMES[k])).noting(say("key." + KEY_NAMES[k] + "_hint")));
        return parts;
    }

    @Override
    double turn(int what, double x, double y) {
        return what == Panel.SETPOINT ? knob(WHEEL_X, WHEEL_Y, x, y) : Double.NaN;
    }

    @Override
    boolean click(int what, int button) {
        int by = button == 1 ? -1 : 1, action = what / 1000, row = what % 1000;
        if (action == 0) {
            for (int k = 0; k < KEYS; k++) {
                if (KEY_ACTIONS[k] != what) continue;
                pressed = k;
                pressedAt = net.minecraft.Util.getMillis();
                repaint();
            }
            if (what == Panel.SWITCH) send(what, 0, data().getBoolean("on") ? 0 : 1);
            else if (what != READ) send(what, 0, 1);
        } else if (action != Panel.STEP_REMOVE || button == 1) { // the number of a block: only the right button takes it out
            send(action, row, by * (hasShiftDown() && action == Panel.STEP_VALUE ? 10 : 1));
        }
        return false;
    }

    @Override
    protected boolean wheel(Part part, double amount) {
        int action = part.id() / 1000;
        if (action == Panel.STEP_VALUE) {
            send(action, part.id() % 1000, (int) Math.signum(amount) * (hasShiftDown() ? 10 : 1));
            return true;
        }
        if (action != 0) { // over the list the wheel runs the list
            from = Math.max(0, from - (int) Math.signum(amount));
            repaint();
            return true;
        }
        return super.wheel(part, amount);
    }
}
