package com.trtr.control.client;

import java.util.List;
import java.util.Locale;

import com.trtr.control.ControlMenu;
import com.trtr.control.ControlModule;
import com.trtr.control.Panel;
import com.trtr.scene.PanelArt;
import com.trtr.scene.client.SceneScreen;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * 仪表柜面的共同手法（docs/022）：旋钮抓着转，或者滚轮一格一格拨；横杆拖到哪档就是哪档；扳手、铭牌点一下换一下；
 * 手还捏着的时候先照手的位置画，松开了再听柜子的。部件号就是 {@link Panel} 里的动作。
 */
abstract class PanelScreen extends SceneScreen<ControlMenu> {
    static final int INK = 0xFF2E2A24, GLOW = 0xFF7CF7A0, RED = 0xFFFF8E78;
    /** 松手以后最多等这么久让柜子跟上。 */
    private static final int GRIP_MILLIS = 600;
    /** 拖着的时候最密隔这么久发一次。 */
    private static final int SEND_MILLIS = 80;

    private int gripped = -1, sent = -1;
    private double grip;
    private boolean holding;
    private long movedAt;

    PanelScreen(ControlMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    final CompoundTag data() {
        return menu.state();
    }

    final double read(String key) {
        return Panel.read(data(), key);
    }

    /** 读数在刻度上的几成。 */
    final double fraction(double value) {
        double low = data().getDouble("low"), high = data().getDouble("high");
        return (value - low) / Math.max(1e-9, high - low);
    }

    static Component say(String key, Object... args) {
        return Component.translatable("menu.trtr.control." + key, args);
    }

    /** 一处部件，说明用柜子那几样旋钮的词。 */
    final Part part(int what, int x, int y, int w, int h, String name) {
        return new Part(what, x, y, w, h, say(name)).noting(say(name + "_hint")).taking(this::taken);
    }

    final boolean taken(ItemStack stack) {
        return offered(stack);
    }

    /** 拿着它点柜面有用：和服务端 {@link Panel#takes} 一样的话，客户端只好再说一遍。 */
    boolean offered(ItemStack stack) {
        return false;
    }

    final Component quantity() {
        return Component.translatable("quantity.trtr." + data().getString("measure"));
    }

    final Component range() {
        return Component.literal(ControlModule.plain(data().getDouble("low")) + "–" + ControlModule.plain(data().getDouble("high")) + " " + data().getString("unit"));
    }

    final Component number(double value) {
        return Component.literal(Double.isNaN(value) ? "--" : String.format(Locale.ROOT, "%." + data().getInt("digits") + "f", value) + " " + data().getString("unit"));
    }

    final List<Component> lines() {
        return Panel.texts(data(), minecraft.level.registryAccess());
    }

    final void plates(GuiGraphics graphics, int x, int quantityY, int rangeX, int rangeY, int wide, int rangeWide) {
        fitted(graphics, quantity(), x + 4, quantityY + 5, wide - 8, .5, INK);
        fitted(graphics, range(), rangeX + 4, rangeY + 5, rangeWide - 8, .5, INK);
    }

    // ---- 抓着转、拖着走

    /** 画的时候用：手捏着的，或者刚松开、柜子还没跟上的，照手的位置；别的照 now。 */
    final double held(int what, double now) {
        if (gripped != what) return now;
        if (!holding && (Math.abs(now - grip) < .02 || net.minecraft.Util.getMillis() - movedAt > GRIP_MILLIS)) {
            gripped = -1;
            return now;
        }
        return grip;
    }

    /** 松手。 */
    final void let() {
        holding = false;
    }

    final void move(int what, double turn, boolean last) {
        gripped = what;
        grip = Math.clamp(turn, 0, 1);
        int value = (int) Math.round(1000 * grip);
        long now = net.minecraft.Util.getMillis();
        repaint();
        if (!last && (value == sent || now - movedAt < SEND_MILLIS)) return;
        movedAt = now;
        sent = value;
        send(what, Panel.TO, value);
    }

    /** 鼠标在这个部件上的位置合刻度的几成；不是拖的部件返回 NaN。 */
    abstract double turn(int what, double x, double y);

    /** 横杆有几档；不是横杆返回 0。 */
    int stops(int what) {
        return 0;
    }

    static double knob(int centreX, int centreY, double x, double y) {
        return PanelArt.turned(x - centreX, y - centreY);
    }

    @Override
    protected boolean press(Part part, int button, double x, double y) {
        ItemStack held = menu.getCarried();
        if (!held.isEmpty()) {
            if (offered(held)) send(part.id(), 0, 0); else bounce(held, part.x() + part.w() / 2, part.y() + part.h() / 2);
            return false;
        }
        if (!Double.isNaN(turn(part.id(), x, y)) && button == 0) {
            holding = true;
            drag(part, button, x, y);
            return true;
        }
        return click(part.id(), button);
    }

    /** 点一下不用拖的部件。 */
    boolean click(int what, int button) {
        send(what, 0, button == 1 ? -1 : 1);
        return false;
    }

    @Override
    protected void drag(Part part, int button, double x, double y) {
        move(part.id(), x, y, false);
    }

    @Override
    protected void release(Part part, int button, double x, double y) {
        holding = false;
        move(part.id(), x, y, true);
    }

    private void move(int what, double x, double y, boolean last) {
        int stops = stops(what);
        if (stops == 0) {
            move(what, turn(what, x, y), last);
            return;
        }
        int stop = (int) Math.round(turn(what, x, y) * (stops - 1));
        gripped = what;
        grip = stop;
        movedAt = net.minecraft.Util.getMillis();
        if (stop != sent || last) send(what, 0, stop);
        sent = last ? -1 : stop;
    }

    @Override
    protected boolean wheel(Part part, double amount) {
        if (stops(part.id()) > 0) return false;
        if (Double.isNaN(turn(part.id(), part.x(), part.y()))) return false;
        send(part.id(), 0, (int) Math.signum(amount) * (hasShiftDown() ? 10 : 1));
        return true;
    }

    /** 一秒一秒来的读数之间滑过去。 */
    static final class Glide {
        private double shown = Double.NaN, at;

        double to(double target, double t) {
            shown = Double.isNaN(shown) || Double.isNaN(target) || t < at ? target : shown + (target - shown) * Math.min(1, (t - at) * 3);
            at = t;
            return shown;
        }
    }
}
