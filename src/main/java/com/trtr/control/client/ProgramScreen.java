package com.trtr.control.client;

import static com.trtr.scene.ProgramScene.*;

import java.util.ArrayList;
import java.util.List;

import com.trtr.control.ControlMenu;
import com.trtr.control.ControlModule;
import com.trtr.control.Panel;
import com.trtr.control.Program;
import com.trtr.control.ProgramCardItem;
import com.trtr.process.ControlRules;
import com.trtr.scene.ProgramScene;
import com.trtr.scene.SceneCanvas;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** 可编程控制器的柜面：画面见 {@link ProgramScene}。部件号是 动作 × 100 + 第几行，销孔再加 20 × 第几路。 */
public final class ProgramScreen extends PanelScreen {
    private static final int CARD = Panel.EJECT, READ = 99;

    private CompoundTag seen;
    private ItemStack card = ItemStack.EMPTY;
    private Program program = Program.EMPTY;

    public ProgramScreen(ControlMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    private void look() {
        if (seen == data()) return;
        seen = data();
        card = ItemStack.parseOptional(minecraft.level.registryAccess(), seen.getCompound("card"));
        program = Program.of(card);
    }

    @Override
    boolean offered(ItemStack stack) {
        return stack.getItem() instanceof ProgramCardItem || stack.is(ControlModule.MEMORY_BOARD.get()) || stack.is(com.trtr.electric.ElectricModule.DRY_CELL.get());
    }

    /** 寄存器里此刻的数。 */
    private int word(int register) {
        int[] words = data().getIntArray("words");
        return register < words.length ? words[register] : 0;
    }

    @Override
    protected void paint(SceneCanvas canvas, double t) {
        look();
        CompoundTag data = data();
        List<Row> rows = card.isEmpty() ? null : program.steps().stream().map(step -> new Row(step.outputs(), step.test().ordinal(), step.next(), step.op().ordinal(), step.register() + 1)).toList();
        int[] inputs = data.getIntArray("inputs");
        ProgramScene.paint(canvas, new View(rows, data.getInt("at"), data.getInt("outputs"), program.steps().size() < Program.MAX_STEPS, inputs.length > 0 && inputs[0] > 0,
                data.getBoolean("powered"), data.getBoolean("on"), data.getBoolean("memory"), data.getInt("cell") < 0 ? -1 : data.getInt("cell") / 100.0), t);
    }

    @Override
    protected void overlay(GuiGraphics graphics, double t) {
        fitted(graphics, quantity(), PLATE_X + 3, QUANTITY_Y + 5, 56, .5, INK);
        fitted(graphics, range(), PLATE_X + 3, RANGE_Y + 5, 56, .5, INK);
        fitted(graphics, number(read("reading")), PLATE_X + 5, READ_Y + 3, 52, 1, GLOW);
        int at = data().getInt("at");
        for (int row = 0; row < program.steps().size(); row++) {
            Program.Step step = program.step(row);
            if (step.test() == ControlRules.Test.ALWAYS) continue;
            String value = switch (step.test()) {
                case WAIT -> (row == at && data().getBoolean("powered") ? data().getInt("seconds") + "/" : "") + ControlModule.plain(step.value()) + " s";
                case INPUT -> "≥ " + ControlModule.plain(step.value());
                case REACHED -> word(step.register()) + "/" + ControlModule.plain(step.value());
                default -> ControlModule.plain(step.value()) + " " + data().getString("unit");
            };
            fitted(graphics, Component.literal(value), VALUE_X + 2, BOARD_Y + 3 + row * ROW, VALUE_W - 4, 1, row == at ? 0xFFFFE9B0 : 0xFFBFB39A);
        }
    }

    @Override
    protected List<Part> parts() {
        look();
        List<Part> parts = new ArrayList<>();
        parts.add(new Part(CARD, CARD_X, CARD_Y, CARD_W, CARD_H, say("card")).noting(say("card_hint")).holding(card).taking(this::taken));
        parts.add(new Part(Panel.MEMORY, CARD_X, BOARD_SLOT_Y, CARD_W, BOARD_SLOT_H, say("memory")).noting(memoryNote(data())).taking(this::taken));
        parts.add(part(Panel.MEASURE, PLATE_X, QUANTITY_Y, 62, 17, "measure"));
        parts.add(part(Panel.RANGE, PLATE_X, RANGE_Y, 62, 17, "range"));
        parts.add(new Part(READ, PLATE_X, READ_Y, 62, 14, say("reads")).noting(lines().toArray(Component[]::new)));
        parts.add(part(Panel.SWITCH, PLATE_X, LOW_Y - 2, 30, 22, "power"));
        for (int row = 0; row < program.steps().size(); row++) {
            int y = BOARD_Y + 1 + row * ROW;
            Program.Step step = program.step(row);
            parts.add(new Part(Panel.STEP_REMOVE * 100 + row, LAMP_X - 4, y, 17, ROW, say("step", row + 1)).noting(say("step_hint")));
            for (int peg = 0; peg < Program.OUTPUTS; peg++) {
                parts.add(new Part(Panel.STEP_OUTPUT * 100 + 20 * peg + row, PEG_X + peg * PEG_DX - 1, y, PEG_DX - 1, ROW, say("peg", peg + 1)).noting(say("peg_hint." + peg)));
            }
            parts.add(new Part(Panel.STEP_TEST * 100 + row, TEST_X - 2, y, 13, ROW, say("test." + step.test().key())).noting(say("test_hint")));
            if (step.test() != ControlRules.Test.ALWAYS) parts.add(new Part(Panel.STEP_VALUE * 100 + row, VALUE_X, y, VALUE_W, ROW, say("test." + step.test().key())).noting(say("value_hint")));
            parts.add(new Part(Panel.STEP_NEXT * 100 + row, NEXT_X - 4, y, 24, ROW, say("next", step.next() + 1)).noting(say(step.test() == ControlRules.Test.REACHED ? "next_reached" : "next_hint")));
            if (!data().getBoolean("memory")) continue;
            parts.add(new Part(Panel.STEP_OP * 100 + row, OP_X, y, 13, ROW, say("op." + step.op().key(), step.register() + 1)).noting(say("op_hint")));
            if (step.remembers()) parts.add(new Part(Panel.STEP_REGISTER * 100 + row, OP_X + 13, y, OP_W - 13, ROW, say("register", step.register() + 1, word(step.register()))).noting(say("register_hint")));
        }
        if (!card.isEmpty() && program.steps().size() < Program.MAX_STEPS) {
            parts.add(new Part(Panel.STEP_ADD * 100, NUMBER_X - 3, BOARD_Y + 1 + program.steps().size() * ROW, 112, ROW, say("add_step")));
        }
        return parts;
    }

    /** 存储板插槽的说明，数控柜上的那只也用它。 */
    static Component[] memoryNote(CompoundTag data) {
        List<Component> lines = new ArrayList<>();
        if (!data.getBoolean("memory")) return new Component[] {say("memory_none")};
        int cell = data.getInt("cell");
        lines.add(cell < 0 ? say("memory_no_cell") : say("memory_cell", cell));
        if (data.getBoolean("forgot")) lines.add(Component.translatable("message.trtr.control.forgot"));
        lines.add(say("memory_hint"));
        return lines.toArray(Component[]::new);
    }

    @Override
    double turn(int what, double x, double y) {
        return Double.NaN;
    }

    @Override
    boolean click(int what, int button) {
        int by = button == 1 ? -1 : 1, action = what / 100, row = what % 100;
        switch (action) {
            case 0 -> {
                if (what == Panel.SWITCH) send(what, 0, data().getBoolean("on") ? 0 : 1);
                else if (what != READ) send(what, 0, 1);
            }
            // the number of the step: the right button takes the row out, the left one does nothing by accident
            case Panel.STEP_REMOVE -> {
                if (button == 1) send(action, row, 0);
            }
            case Panel.STEP_OUTPUT -> send(action, row % 20, row / 20);
            default -> send(action, row, by * (hasShiftDown() && action == Panel.STEP_VALUE ? 10 : 1));
        }
        return false;
    }

    @Override
    protected boolean wheel(Part part, double amount) {
        int action = part.id() / 100;
        if (action != Panel.STEP_VALUE && action != Panel.STEP_NEXT && action != Panel.STEP_TEST && action != Panel.STEP_OP && action != Panel.STEP_REGISTER) return false;
        send(action, part.id() % 100, (int) Math.signum(amount) * (hasShiftDown() && action == Panel.STEP_VALUE ? 10 : 1));
        return true;
    }
}
