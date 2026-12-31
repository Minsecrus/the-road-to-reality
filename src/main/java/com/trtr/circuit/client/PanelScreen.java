package com.trtr.circuit.client;

import java.util.ArrayList;
import java.util.List;

import com.trtr.circuit.Board;
import com.trtr.circuit.CircuitPayloads;
import com.trtr.circuit.Parts;
import com.trtr.circuit.TransmitterBlockEntity;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * 机器的前面板：里面那块板子，板上每个可调的元件一只旋钮，此刻的情形；收音机有抄报的簿子，发射机有打字的一行和一只电键。
 */
public final class PanelScreen extends MachineScreen {
    private static final int MOST_KNOBS = 6;

    private EditBox text;
    private boolean pressing;
    private final List<Knob> knobs = new ArrayList<>();

    public PanelScreen(BlockPos pos, CompoundTag data) {
        super(Component.translatable("block.trtr." + data.getString("machine").toLowerCase(java.util.Locale.ROOT)), pos, data);
    }

    private boolean transmitter() {
        return data.getString("machine").endsWith("TRANSMITTER");
    }

    private boolean receiver() {
        return data.getString("machine").endsWith("RECEIVER");
    }

    private ItemStack stack(String key) {
        return ItemStack.parseOptional(minecraft.level.registryAccess(), data.getCompound(key));
    }

    @Override
    protected void init() {
        super.init();
        knobs.clear();
        if (view != null) {
            Board it = view.board;
            for (int part = 0; part < it.parts().size() && knobs.size() < MOST_KNOBS; part++) {
                if (Parts.adjustable(it.parts().get(part).stack())) knobs.add(addRenderableWidget(new Knob(part, knobs.size())));
            }
        }
        if (!data.getString("machine").equals("CRYSTAL_RECEIVER")) {
            boolean on = data.getBoolean("on");
            addRenderableWidget(Button.builder(Component.translatable(on ? "menu.trtr.panel.on" : "menu.trtr.panel.off"),
                    press -> send(CircuitPayloads.SWITCH, 0, data.getBoolean("on") ? 0 : 1, "")).bounds(left + 238, top + 3, 75, 14).build());
        }
        if (transmitter()) {
            String typed = text == null ? "" : text.getValue();
            text = addRenderableWidget(new EditBox(font, left + 8, top + HEIGHT - 22, 224, 16, Component.translatable("menu.trtr.panel.text")));
            text.setMaxLength(TransmitterBlockEntity.LONGEST);
            text.setValue(typed);
            text.setHint(Component.translatable("menu.trtr.panel.text").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
            addRenderableWidget(Button.builder(Component.translatable("menu.trtr.panel.send"), press -> sendText()).bounds(left + 238, top + HEIGHT - 22, 37, 16).build());
            addRenderableWidget(new Button.Builder(Component.translatable("menu.trtr.panel.key"), press -> { }).bounds(left + 276, top + HEIGHT - 22, 37, 16)
                    .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("menu.trtr.panel.key_hint"))).build());
        }
    }

    private void sendText() {
        if (text.getValue().isBlank()) return;
        send(CircuitPayloads.TEXT, 0, 0, text.getValue());
        text.setValue("");
    }

    /** 面板上有哪些按钮、旋钮由它定：变了才重新摆，不然打字打到一半会丢了光标。 */
    private String layout() {
        StringBuilder key = new StringBuilder().append(data.getBoolean("on"));
        if (view != null) for (Board.Placed placed : view.board.parts()) key.append(placed.stack().getItem()).append(';');
        return key.toString();
    }

    @Override
    void update(CompoundTag data) {
        String before = layout();
        boolean fresh = data != this.data;
        super.update(data);
        if (fresh && !layout().equals(before)) rebuildWidgets();
        else if (view != null) knobs.forEach(Knob::follow);
    }

    /** 板上一个可调元件的旋钮。 */
    private final class Knob extends AbstractSliderButton {
        private final int part;
        private boolean held;

        Knob(int part, int row) {
            super(left + 238, top + 20 + row * 20, 75, 18, Component.empty(), view.board.parts().get(part).setting());
            this.part = part;
            updateMessage();
        }

        /** 服务端说它拧到哪里了；手还按着就不跟。 */
        void follow() {
            if (held || part >= view.board.parts().size()) return;
            value = view.board.parts().get(part).setting();
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            Board.Placed placed = view.board.parts().get(part);
            var shown = Parts.effective(placed.stack(), (float) value);
            setMessage(Component.literal(switch (shown.kind()) {
                case RESISTOR -> Parts.si(shown.a(), "Ω");
                case CAPACITOR -> Parts.si(shown.a(), "F");
                case INDUCTOR -> Parts.si(shown.a(), "H");
                default -> Math.round(value * 100) + "%";
            }));
        }

        @Override
        protected void applyValue() {
            held = true;
        }

        @Override
        public void onRelease(double mouseX, double mouseY) {
            super.onRelease(mouseX, mouseY);
            held = false;
            send(CircuitPayloads.KNOB, part, (float) value, "");
        }

        @Override
        public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
            value = Math.clamp(value + Math.signum(scrollY) * (hasShiftDown() ? 0.002 : 0.01), 0, 1);
            updateMessage();
            send(CircuitPayloads.KNOB, part, (float) value, "");
            return true;
        }

        @Override
        public void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
            super.renderWidget(g, mouseX, mouseY, partialTick);
            g.pose().pushPose();
            g.pose().translate(getX() + 1, getY() + 1, 0);
            g.renderItem(view.board.parts().get(part).stack(), 0, 0);
            g.pose().popPose();
        }
    }

    // ---- the key is held down with the mouse

    private boolean onKey(double mouseX, double mouseY) {
        return transmitter() && mouseX >= left + 276 && mouseX < left + 313 && mouseY >= top + HEIGHT - 22 && mouseY < top + HEIGHT - 6;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && onKey(mouseX, mouseY)) {
            pressing = true;
            send(CircuitPayloads.KEY, 0, 1, "");
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void release() {
        if (pressing) send(CircuitPayloads.KEY, 0, 0, "");
        pressing = false;
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        release();
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public void removed() {
        release();
        super.removed();
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (text != null && text.isFocused() && (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER)) {
            sendText();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        CircuitClient.frame(g, left, top, WIDTH, HEIGHT);
        g.drawString(font, title, left + 8, top + 6, CircuitClient.INK, false);
        if (view != null) {
            view.render(g, font, null);
        } else {
            g.fill(left + 7, top + 18, left + 7 + BoardView.WIDTH, top + 18 + BoardView.HEIGHT, 0xFFA79F8D);
            boolean spark = data.getString("machine").equals("SPARK_TRANSMITTER");
            g.drawWordWrap(font, Component.translatable(spark ? "menu.trtr.panel.bare_spark" : "menu.trtr.panel.empty"), left + 27, top + 66, BoardView.WIDTH - 40, CircuitClient.INK);
        }
        int y = top + 150, bottom = top + HEIGHT - (transmitter() ? 26 : 6);
        int wide = receiver() ? 150 : 300;
        text(g, CircuitPayloads.texts(data, minecraft.level.registryAccess()), left + 8, y, wide, bottom, CircuitClient.INK);
        if (receiver()) {
            g.fill(left + 162, y - 1, left + 313, bottom, 0xFFF3ECD8);
            g.fill(left + 162, y - 1, left + 163, bottom, 0xFFB04A3A);
            List<Component> log = new ArrayList<>();
            if (!data.getString("line").isEmpty()) log.add(Component.literal(data.getString("line") + "_"));
            for (var entry : data.getList("log", 8)) log.add(Component.literal(entry.getAsString()));
            if (log.isEmpty()) log.add(Component.translatable("menu.trtr.panel.no_log"));
            text(g, log, left + 167, y + 2, 144, bottom, 0xFF33302A);
        }
        int x = left + 238;
        ItemStack fitting = stack("fitting"), cell = stack("cell");
        if (!fitting.isEmpty()) g.renderItem(fitting, x, top + 129);
        if (!cell.isEmpty()) {
            g.renderItem(cell, x + 20, top + 129);
            g.renderItemDecorations(font, cell, x + 20, top + 129);
        }
        if (data.getDouble("length") > 0) {
            BoardView.small(g, font, Component.translatable("menu.trtr.panel.aerial", String.format(java.util.Locale.ROOT, "%.0f", data.getDouble("height")),
                    String.format(java.util.Locale.ROOT, "%.0f", data.getDouble("length"))).getString(), x + 56, top + 133, 0.75F, CircuitClient.INK, false);
        }
    }
}
