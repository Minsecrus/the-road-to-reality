package com.trtr.haulage.client;

import java.util.List;

import com.trtr.TRTR;
import com.trtr.haulage.BackSlot;
import com.trtr.haulage.PackLayout;
import com.trtr.haulage.PackSlot;
import com.trtr.haulage.WornPack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.DispenserScreen;
import net.minecraft.client.gui.screens.inventory.HopperScreen;
import net.minecraft.client.gui.screens.inventory.ShulkerBoxScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeUpdateListener;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * 容器界面右边的背包格子：物品栏（按 E）、工作台、箱子、熔炉……凡是带随身 36 格的都有，背上就在，卸下就收起来，
 * 位置由 {@link PackLayout} 算。界面自己放了 {@link ScrollSlots} 的，归它自己管，这里不插手。
 */
@EventBusSubscriber(modid = TRTR.MODID, value = Dist.CLIENT)
public final class PackPanel {
    /** JEI、EMI 至少要四列才肯露面，再加它自己的边。 */
    private static final int VIEWER = 80;
    /** 一列只有图标的状态效果连空隙多宽。 */
    private static final int EFFECTS = 34;

    private static AbstractContainerScreen<?> host;
    private static ScrollSlots grid;
    private static PackLayout layout;
    /** 上次排版时背包有几格。 */
    private static int size;

    // ---- 位置

    /** 界面排位置时问：左边该在哪里。没背包照原来的；配方书开着时原版已经挪过，也照原来的。 */
    public static int leftPos(AbstractContainerMenu menu, int width, int height, int imageWidth, int plain, boolean book) {
        PackLayout made = layout(menu, width, height, imageWidth, 0, book ? plain : -1);
        return made == null ? plain : made.left();
    }

    /** 这几种界面除了底图都跟着 leftPos 走，能往左让；别的（铁砧、附魔台、交易……）各按窗口正中算按钮，不挪。 */
    public static boolean slides(Screen screen) {
        return screen instanceof ContainerScreen || screen instanceof ShulkerBoxScreen || screen instanceof HopperScreen || screen instanceof DispenserScreen;
    }

    private static PackLayout layout(AbstractContainerMenu menu, int width, int height, int imageWidth, int imageHeight, int fixedLeft) {
        int slots = (int) packSlots(menu).stream().filter(PackSlot::exists).count();
        if (slots == 0) return null;
        return PackLayout.of(width, height, imageWidth, imageHeight, slots, fixedLeft, viewer() ? VIEWER : 0);
    }

    private static boolean viewer() {
        ModList mods = ModList.get();
        return mods.isLoaded("jei") || mods.isLoaded("emi") || mods.isLoaded("roughlyenoughitems");
    }

    private static List<PackSlot> packSlots(AbstractContainerMenu menu) {
        return menu.slots.stream().filter(slot -> slot instanceof PackSlot && !(slot instanceof BackSlot)).map(PackSlot.class::cast).toList();
    }

    private static boolean shown(Screen screen) {
        return screen == host && layout != null && layout.columns() > 0;
    }

    /** 背包那片占的地方，给配方查看器避让；没有返回 null。 */
    public static Rect2i area(Screen screen) {
        return shown(screen) ? new Rect2i(layout.x(), layout.y(), layout.width(), layout.height()) : null;
    }

    public static boolean covers(Screen screen, double x, double y) {
        return shown(screen) && x >= layout.x() && x < layout.x() + layout.width() && y >= layout.y() && y < layout.y() + layout.height();
    }

    // ---- 界面

    @SubscribeEvent
    public static void onInit(ScreenEvent.Init.Post event) {
        // in creative the inventory screen has already handed over to the creative one by now
        if (event.getScreen() != Minecraft.getInstance().screen || !(event.getScreen() instanceof AbstractContainerScreen<?> screen)
                || screen.children().stream().anyMatch(ScrollSlots.class::isInstance)) {
            return;
        }
        List<PackSlot> slots = packSlots(screen.getMenu());
        if (slots.isEmpty()) return;
        host = screen;
        grid = new ScrollSlots(host, slots);
        event.addListener(grid);
        size = grid.size();
        for (Slot slot : host.getMenu().slots) if (slot instanceof BackSlot back) back.place(back.x, back.y, true);
        arrange();
    }

    /** 配方书开合会改物品栏的位置，每帧跟一次。 */
    private static void arrange() {
        boolean free = host instanceof RecipeUpdateListener recipes ? !recipes.getRecipeBookComponent().isVisible() : slides(host);
        layout = layout(host.getMenu(), host.width, host.height, host.getXSize(), host.getYSize(), free ? -1 : host.getGuiLeft());
        if (shown(host)) {
            grid.place(layout.x() + PackLayout.PAD - host.getGuiLeft(), layout.y() + PackLayout.TITLE - host.getGuiTop(), layout.columns(), layout.visible());
        } else {
            grid.place(0, 0, 0, 0);
        }
    }

    @SubscribeEvent
    public static void onRender(ScreenEvent.Render.Pre event) {
        if (event.getScreen() != host) return;
        // putting a pack on or taking it off moves the whole inventory: let the screen lay itself out again
        if (grid.size() != size) host.resize(Minecraft.getInstance(), host.width, host.height);
        arrange();
    }

    @SubscribeEvent
    public static void onClose(ScreenEvent.Closing event) {
        if (event.getScreen() != host) return;
        for (Slot slot : host.getMenu().slots) if (slot instanceof PackSlot pack) pack.place(pack.x, pack.y, false);
        host = null;
        grid = null;
        layout = null;
    }

    @SubscribeEvent
    public static void onBackground(ContainerScreenEvent.Render.Background event) {
        AbstractContainerScreen<?> screen = event.getContainerScreen();
        if (screen != host) return;
        GuiGraphics graphics = event.getGuiGraphics();
        for (Slot slot : screen.getMenu().slots) {
            if (slot instanceof BackSlot) grid.drawCell(graphics, screen.getGuiLeft() + slot.x - 1, screen.getGuiTop() + slot.y - 1);
        }
        if (!shown(screen)) return;
        frame(graphics, layout.x(), layout.y(), layout.width(), layout.height());
        Font font = Minecraft.getInstance().font;
        String name = WornPack.get(Minecraft.getInstance().player).getHoverName().getString();
        graphics.drawString(font, font.plainSubstrByWidth(name, layout.width() - 2 * PackLayout.PAD),
                layout.x() + PackLayout.PAD + 1, layout.y() + 6, 0x404040, false);
    }

    /** 状态效果原来画在物品栏右边，改到左边。左边放不下就看右边还剩不剩地方，那里留给配方查看器的不占。 */
    @SubscribeEvent
    public static void onEffects(ScreenEvent.RenderInventoryMobEffects event) {
        if (!shown(event.getScreen())) return;
        int place = effects();
        event.setHorizontalOffset(place);
        event.setCompact(true);
        event.setCanceled(place < 0);
    }

    private static int effects() {
        int right = layout.x() + layout.width() + 2;
        return layout.left() >= EFFECTS ? layout.left() - EFFECTS : !viewer() && host.width - right >= EFFECTS ? right : -1;
    }

    /** 两边都放不下状态效果：让游戏画面右上角的图标照常露着。 */
    public static boolean hidesEffects(Screen screen) {
        return shown(screen) && effects() < 0;
    }

    /** 原版物品栏那种边框，从它的贴图上裁边拼出来，材质包换了也跟着换。 */
    static void frame(GuiGraphics graphics, int x, int y, int width, int height) {
        int[] across = {0, 4, 172}, down = {0, 4, 162};
        int[] wide = {4, width - 8, 4}, tall = {4, height - 8, 4};
        for (int row = 0, top = y; row < 3; top += tall[row++]) {
            for (int column = 0, left = x; column < 3; left += wide[column++]) {
                ResourceLocation texture = AbstractContainerScreen.INVENTORY_LOCATION;
                // the edges are plain along their length, so one pixel row or column is stretched; so is the fill at (4, 4)
                graphics.blit(texture, left, top, wide[column], tall[row], across[column], down[row],
                        column == 1 ? 1 : 4, row == 1 ? 1 : 4, 256, 256);
            }
        }
    }

    private PackPanel() {}
}
