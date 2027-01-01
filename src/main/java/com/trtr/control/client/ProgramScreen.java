package com.trtr.control.client;

import static com.trtr.control.ControlModule.plain;

import com.trtr.control.ControlPayloads;
import com.trtr.control.Program;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * 程序卡的编辑界面：一行一步，左边三只按钮是三路输出，中间是走完这一步的条件，右边是走完去第几步。
 * 按一下加一，按住 Shift 减一。正在走的那一步衬着亮底。
 */
final class ProgramScreen extends ControlScreen {
    private static final int ROW = 14, LIST_Y = 52;

    private ItemStack card = ItemStack.EMPTY;
    private Program program = Program.EMPTY;

    ProgramScreen(BlockPos pos, CompoundTag data) {
        super(Component.translatable("block.trtr.programmable_controller"), pos, data);
    }

    private void read() {
        card = ItemStack.parseOptional(minecraft.level.registryAccess(), data.getCompound("card"));
        program = card.isEmpty() ? Program.EMPTY : Program.of(card);
    }

    @Override
    String layout() {
        read();
        StringBuilder key = new StringBuilder().append(data.getBoolean("on")).append(card.isEmpty()).append(data.getString("measure")).append(data.getInt("range")).append(';');
        for (Program.Step step : program.steps()) key.append(step.test().key()).append(step.value()).append(',').append(step.next()).append(';');
        return key.toString();
    }

    @Override
    protected void init() {
        super.init();
        read();
        addRenderableWidget(Button.builder(Component.translatable("menu.trtr.control.measure"), press -> send(ControlPayloads.MEASURE, 0, 1))
                .bounds(left + 8, top + 22, 80, 16).build());
        addRenderableWidget(Button.builder(Component.translatable("menu.trtr.control.rewind"), press -> send(ControlPayloads.REWIND, 0, 0))
                .bounds(left + 92, top + 22, 70, 16).build());
        addRenderableWidget(Button.builder(Component.literal(plain(data.getDouble("low")) + "–" + plain(data.getDouble("high"))), press -> send(ControlPayloads.RANGE, 0, 1))
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("menu.trtr.control.range_hint")))
                .bounds(left + 272, top + 22, 60, 16).build());
        if (card.isEmpty()) return;
        for (int index = 0; index < program.steps().size(); index++) {
            Program.Step step = program.steps().get(index);
            int row = index;
            int y = top + LIST_Y + index * ROW;
            for (int output = 0; output < Program.OUTPUTS; output++) {
                int which = output;
                addRenderableWidget(Button.builder(Component.literal(step.holds(output) ? String.valueOf(output + 1) : "·"),
                        press -> send(ControlPayloads.STEP_OUTPUT, row, which)).bounds(left + 28 + output * 15, y, 13, 13).build());
            }
            addRenderableWidget(Button.builder(Component.translatable("menu.trtr.control.test." + step.test().key()),
                    press -> send(ControlPayloads.STEP_TEST, row, by())).bounds(left + 76, y, 72, 13).build());
            addRenderableWidget(Button.builder(Component.literal(value(step)),
                    press -> send(ControlPayloads.STEP_VALUE, row, by())).bounds(left + 152, y, 50, 13).build());
            addRenderableWidget(Button.builder(Component.literal("→ " + (step.next() + 1)),
                    press -> send(ControlPayloads.STEP_NEXT, row, by())).bounds(left + 206, y, 40, 13).build());
            addRenderableWidget(Button.builder(Component.literal("×"),
                    press -> send(ControlPayloads.STEP_REMOVE, row, 0)).bounds(left + 250, y, 13, 13).build());
        }
        if (program.steps().size() < Program.MAX_STEPS) {
            addRenderableWidget(Button.builder(Component.translatable("menu.trtr.control.add_step"), press -> send(ControlPayloads.STEP_ADD, 0, 0))
                    .bounds(left + 28, top + LIST_Y + program.steps().size() * ROW, 120, 13).build());
        }
    }

    private String value(Program.Step step) {
        return switch (step.test()) {
            case WAIT -> plain(step.value()) + " s";
            case ABOVE, BELOW -> plain(step.value()) + " " + data.getString("unit");
            case INPUT -> "≥ " + plain(step.value());
            case ALWAYS -> "--";
        };
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        read();
        int at = data.getInt("at");
        g.drawString(font, Component.translatable("quantity.trtr." + data.getString("measure")), left + 168, top + 26,
                ControlClient.INK, false);
        if (!Double.isNaN(data.getDouble("reading"))) {
            g.drawString(font, String.format(java.util.Locale.ROOT, "%." + data.getInt("digits") + "f", data.getDouble("reading")) + " " + data.getString("unit"), left + 232, top + 26, ControlClient.INK, false);
        }
        if (card.isEmpty()) {
            g.drawWordWrap(font, Component.translatable("menu.trtr.control.no_card"), left + 28, top + LIST_Y + 4, WIDTH - 60, ControlClient.INK);
            return;
        }
        for (int index = 0; index < program.steps().size(); index++) {
            int y = top + LIST_Y + index * ROW;
            if (index == at) g.fill(left + 6, y - 1, left + WIDTH - 30, y + 14, 0xFFE4DCA8);
            g.drawString(font, (index + 1) + ".", left + 10, y + 3, ControlClient.INK, false);
        }
        int bottom = top + HEIGHT - 6;
        int y = top + LIST_Y + (program.steps().size() + 1) * ROW + 4;
        if (!program.isEmpty()) {
            g.drawString(font, Component.translatable("menu.trtr.control.at_step_short", at + 1, data.getInt("seconds")), left + 8, y, ControlClient.INK, false);
            g.drawString(font, Component.translatable("menu.trtr.control.rounds_short", data.getInt("rounds")), left + 120, y, ControlClient.INK, false);
            int[] inputs = data.getIntArray("inputs");
            if (inputs.length > 0) {
                g.drawString(font, Component.translatable("menu.trtr.control.input_is", inputs[0]), left + 210, y, ControlClient.INK, false);
            }
            y += 12;
        }
        text(g, ControlPayloads.texts(data, minecraft.level.registryAccess()), left + 8, y, WIDTH - 16, bottom, ControlClient.INK);
    }
}
