package com.trtr.control.client;

import com.trtr.TRTR;
import com.trtr.control.ControlModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;

/** 自动控制的客户端一侧：各种仪表的柜面、摊开的记录纸。只在客户端加载。 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class ControlClient {
    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ControlModule.CONTROLLER_MENU.get(), ControllerScreen::new);
        event.register(ControlModule.SEQUENCER_MENU.get(), ProgramScreen::new);
        event.register(ControlModule.RECORDER_MENU.get(), RecorderScreen::new);
        event.register(ControlModule.HEAD_MENU.get(), HeadScreen::new);
        event.register(ControlModule.WALL_METER_MENU.get(), MeterScreen::new);
        event.register(ControlModule.EVENTS_MENU.get(), EventsScreen::new);
        event.register(ControlModule.LOAD_SWITCH_MENU.get(), LoadSwitchScreen::new);
        event.register(ControlModule.NUMERIC_MENU.get(), NumericScreen::new);
    }

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ControlModule.WALL_METER_ENTITY.get(), WallRenderer::new);
        event.registerBlockEntityRenderer(ControlModule.WALL_LAMP_ENTITY.get(), WallRenderer::new);
        event.registerBlockEntityRenderer(ControlModule.WALL_BUTTON_ENTITY.get(), WallRenderer::new);
        event.registerBlockEntityRenderer(ControlModule.WALL_SETTER_ENTITY.get(), WallRenderer::new);
        event.registerBlockEntityRenderer(ControlModule.EVENT_RECORDER_ENTITY.get(), WallRenderer::new);
        event.registerBlockEntityRenderer(ControlModule.ROBOT_ARM_ENTITY.get(), ArmRenderer::new);
    }

    @SubscribeEvent
    public static void registerModels(net.neoforged.neoforge.client.event.ModelEvent.RegisterAdditional event) {
        for (var part : ArmRenderer.parts()) event.register(part);
    }

    /** 摊开一张撕下来的记录纸；other 是另一只手里那张，没有就是 null。 */
    public static void read(com.trtr.control.Chart chart, com.trtr.control.Chart other) {
        Minecraft.getInstance().setScreen(new ChartScreen(chart, other));
    }

    /** 一块记录纸：底色和四分格。 */
    static void grid(GuiGraphics g, int x, int y, int wide, int high, int paper, int rule) {
        g.fill(x, y, x + wide, y + high, paper);
        for (int k = 1; k < 4; k++) {
            g.fill(x + wide * k / 4, y, x + wide * k / 4 + 1, y + high, rule);
            g.fill(x, y + high * k / 4, x + wide, y + high * k / 4 + 1, rule);
        }
    }

    /** 一条 0～100 的线画进图里；没读到的那几点留白，不连成一条掉到底的线。 */
    static void plot(GuiGraphics g, int x, int y, int wide, int high, byte[] values, int colour) {
        for (int k = 1; k < values.length; k++) {
            if (values[k - 1] < 0 || values[k] < 0) continue;
            int x0 = x + (k - 1) * (wide - 1) / (values.length - 1), x1 = x + k * (wide - 1) / (values.length - 1);
            int y0 = y + high - 1 - (high - 2) * Math.clamp(values[k - 1], 0, 100) / 100;
            int y1 = y + high - 1 - (high - 2) * Math.clamp(values[k], 0, 100) / 100;
            line(g, x0, y0, x1, y1, colour);
        }
    }

    /** 一条线。 */
    static void line(GuiGraphics g, int x0, int y0, int x1, int y1, int colour) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int k = 0; k <= steps; k++) {
            int x = x0 + (x1 - x0) * k / Math.max(1, steps);
            int y = y0 + (y1 - y0) * k / Math.max(1, steps);
            g.fill(x, y, x + 1, y + 1, colour);
        }
    }

    private ControlClient() {}
}
