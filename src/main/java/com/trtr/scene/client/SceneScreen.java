package com.trtr.scene.client;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import com.trtr.haulage.PackLayout;
import com.trtr.haulage.PackSlot;
import com.trtr.haulage.client.ScrollSlots;
import com.trtr.scene.Pal;
import com.trtr.scene.SceneCanvas;
import com.trtr.scene.SceneMenu;
import com.trtr.scene.ScenePayloads;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 机器界面的客户端一半：上面 344×150 一幅画，下面是随身 36 格，背着包再加一片能滚动的格子。
 * 子类给出画法 {@link #paint} 和能下手的部位 {@link #parts}，其余规矩在这里（docs/022 什么时候用文字）：
 * <ul>
 * <li>物品格和放着物品的部位，悬停弹名称；别的部位只亮四角，不弹字。
 * <li>拿着东西，或者指着格子里的东西，能放它的部位亮起四角。
 * <li>表盘和标尺平时只有指针，按住查看键才把读数写在旁边（{@link #reading}）。
 * <li>按住查看键才解释指着的那一处，按下 Shift 收起解释。什么也没指着，就解释眼下该先动的那一处（{@link #next}），它的四角也自己亮。
 * </ul>
 * 逻辑画面最小 320×240：能操作的都画在中间 320 里（两边各留 {@link #MARGIN}），窄窗口只裁掉墙和地板。
 */
public abstract class SceneScreen<M extends SceneMenu> extends AbstractContainerScreen<M> {
    public static final int MARGIN = 12;
    private static final int PACK_HEIGHT = 84, CELL = 18, VISIBLE_ROWS = 4;
    private static final int FRAME_MILLIS = 66;

    /**
     * 一处能下手的部位，坐标是画面里的像素。item 是放在那里的东西（弹名称），没有就给 EMPTY。
     * title 和 note 只在按住查看键时出现。accepts 是此刻放得进来的东西。
     */
    public record Part(int id, int x, int y, int w, int h, ItemStack item, Component title, List<Component> note, Predicate<ItemStack> accepts) {
        public Part(int id, int x, int y, int w, int h, Component title) {
            this(id, x, y, w, h, ItemStack.EMPTY, title, List.of(), stack -> false);
        }

        public Part holding(ItemStack stack) {
            return new Part(id, x, y, w, h, stack, title, note, accepts);
        }

        public Part noting(Component... lines) {
            return new Part(id, x, y, w, h, item, title, List.of(lines), accepts);
        }

        public Part taking(Predicate<ItemStack> wanted) {
            return new Part(id, x, y, w, h, item, title, note, wanted);
        }

        boolean covers(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    protected final SceneCanvas canvas = new SceneCanvas();
    private SceneTexture texture;
    private List<Part> parts = List.of();
    private Part hovered, pressed;
    private long paintedAt, openedAt = net.minecraft.Util.getMillis();
    private ScrollSlots grid;
    /** 上次排版时背包有几格。 */
    private int packSize;
    private int bumped = -1;
    private long bumpedUntil;
    private ItemStack rejected = ItemStack.EMPTY;
    private long rejectedAt;
    private int rejectX, rejectY;

    protected SceneScreen(M menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    // ---- 子类要给的

    /** 画一帧。每秒十五帧左右，画布没有清空，先把背景画满。t 是界面开着的秒数。 */
    protected abstract void paint(SceneCanvas canvas, double t);

    /** 此刻能下手的部位。后面的压在前面的上面。 */
    protected abstract List<Part> parts();

    /** 画在画布之上的东西：件数、物品图标。坐标已经平移到画面左上角。 */
    protected void overlay(GuiGraphics graphics, double t) {}

    /** 按下一个部位。默认发给服务端；要拖动的部位覆盖这里并返回 true，之后的拖动和松开会接着送来。 */
    protected boolean press(Part part, int button, double x, double y) {
        send(part.id(), button, 0);
        return false;
    }

    protected void drag(Part part, int button, double x, double y) {}

    protected void release(Part part, int button, double x, double y) {}

    /** 在部位上滚轮；用掉了返回 true。 */
    protected boolean wheel(Part part, double amount) {
        return false;
    }

    // ---- 给子类用的

    protected final void send(int part, int button, int arg) {
        send(part, button, arg, new byte[0]);
    }

    protected final void send(int part, int button, int arg, byte[] data) {
        PacketDistributor.sendToServer(new ScenePayloads.Act(menu.containerId, part, button, hasShiftDown(), arg, data));
    }

    /** 指着的部位；没有返回 −1。 */
    protected final int hoveredPart() {
        return hovered == null ? -1 : hovered.id();
    }

    /** 拿在手上的，没拿就是指着的那格里的：画预览用。 */
    protected final ItemStack candidate() {
        if (!menu.getCarried().isEmpty()) return menu.getCarried();
        return hoveredSlot != null ? hoveredSlot.getItem() : ItemStack.EMPTY;
    }

    /** 让一个部位闪一下四角：问题出在那里。 */
    protected final void bump(int part) {
        bumped = part;
        bumpedUntil = net.minecraft.Util.getMillis() + 1000;
    }

    /** 放不进去的东西落到 (x, y) 弹开：不弹字也看得出满了。 */
    protected final void bounce(ItemStack stack, int x, int y) {
        rejected = stack.copyWithCount(1);
        rejectedAt = net.minecraft.Util.getMillis();
        rejectX = x;
        rejectY = y;
    }

    /** 件数，右下角对齐到 (x, y)；missing 是还缺几件，前面带加号。 */
    protected final void count(GuiGraphics graphics, int number, int x, int y, boolean missing) {
        String text = missing ? "+" + number : String.valueOf(number);
        graphics.drawString(font, text, x - font.width(text), y - 8, missing ? 0xFFFFE7A8 : 0xFFFFF5DA, true);
    }

    /** 一行字写进 wide 这么宽的地方：写不下就整行缩小，不伸出框，也不截断。align 是 0 靠左、0.5 居中、1 靠右。 */
    protected final void fitted(GuiGraphics graphics, Component text, double x, double y, int wide, double align, int colour) {
        int needed = font.width(text);
        float scale = needed <= wide ? 1 : (float) wide / needed;
        graphics.pose().pushPose();
        graphics.pose().translate(x + Math.round((wide - needed * scale) * align), y + (1 - scale) * font.lineHeight / 2, 0);
        graphics.pose().scale(scale, scale, 1);
        graphics.drawString(font, text, 0, 0, colour, false);
        graphics.pose().popPose();
    }

    /**
     * 表盘、标尺上指着的读数，居中写在 x。指针已经说了的，平时不再写一遍，又挤又重复；按住查看键，画面里的一齐写出来。
     * 没有指针可看的数（件数、推子的档、数字窗）不归这里，照常写着。
     */
    protected final void reading(GuiGraphics graphics, Component text, int x, int y) {
        if (!SceneKeys.inspecting()) return;
        int wide = font.width(text), left = Math.clamp(x - wide / 2, MARGIN + 2, SceneCanvas.WIDTH - MARGIN - 2 - wide), top = Math.clamp(y, 2, SceneCanvas.HEIGHT - 10);
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 200); // above the icons drawn in the scene
        graphics.fill(left - 2, top - 2, left + wide + 1, top + 9, 0xE0261E21);
        graphics.drawString(font, text, left, top, 0xFFFFF5DA, false);
        graphics.pose().popPose();
    }

    /** 手边的仪器读出的温度；火色卡只给得出一段，没有仪器是 0，就没有数。 */
    protected static Component degrees(int lowK, int highK) {
        return Component.literal((lowK == highK ? "" : lowK + "–") + highK + " K");
    }

    /** 半透明的物品图标：这里还缺它。 */
    protected static void ghost(GuiGraphics graphics, ItemStack stack, int x, int y) {
        graphics.renderFakeItem(stack, x, y);
        graphics.fill(RenderType.guiGhostRecipeOverlay(), x, y, x + 16, y + 16, 0x70FFFFFF);
    }

    /** 下一帧就重画，不等那十五分之一秒：手在画面上拖着的时候用。 */
    protected final void repaint() {
        paintedAt = 0;
    }

    protected final double seconds() {
        return (net.minecraft.Util.getMillis() - openedAt) / 1000.0;
    }

    /**
     * 这会儿该先动哪一处（部位号），没有非动不可的是 −1。手空着、鼠标没指着什么的时候，那一处的四角自己一明一暗；
     * 这时按住查看键，说的就是它。第一次打开的人从那里下手。
     */
    protected int next() {
        return -1;
    }

    private Part nextPart() {
        if (!menu.getCarried().isEmpty() || pressed != null || hoveredSlot != null && hoveredSlot.hasItem()) return null;
        int id = next();
        return id < 0 ? null : parts.stream().filter(part -> part.id() == id).findFirst().orElse(null);
    }

    // ---- 版面

    private int packColumns() {
        return width >= 352 ? 9 : 7;
    }

    private int sceneX() {
        return (width - SceneCanvas.WIDTH) / 2;
    }

    @Override
    protected void init() {
        if (grid == null) grid = new PackGrid(this, menu.slots.stream().filter(PackSlot.class::isInstance).map(PackSlot.class::cast).toList());
        packSize = grid.size();
        int columns = packColumns();
        imageWidth = packSize == 0 ? 172 : 170 + columns * CELL + PackLayout.BAR + 4;
        imageHeight = SceneCanvas.HEIGHT + PACK_HEIGHT;
        super.init();
        place();
        grid.place(170, SceneCanvas.HEIGHT + 4, columns, VISIBLE_ROWS);
        addRenderableWidget(grid);
        if (texture == null) texture = new SceneTexture(canvas);
        paintedAt = 0;
    }

    private void place() {
        int top = SceneCanvas.HEIGHT + 5;
        for (int index = 0; index < SceneMenu.CARRIED; index++) {
            Slot slot = menu.slots.get(index);
            boolean hotbar = index >= SceneMenu.ROWS;
            slot.x = 6 + index % 9 * CELL;
            slot.y = hotbar ? top + 58 : top + index / 9 * CELL;
        }
    }

    /** 背包那片，配色跟着画面走。滚动、拖动和换包都由 {@link ScrollSlots} 管。 */
    private static final class PackGrid extends ScrollSlots {
        PackGrid(AbstractContainerScreen<?> screen, List<PackSlot> slots) {
            super(screen, slots);
        }

        @Override
        protected void drawCell(GuiGraphics graphics, int x, int y) {
            cell(graphics, x, y);
        }

        @Override
        protected void drawBar(GuiGraphics graphics, int x, int y, int height, int thumb, int thumbHeight) {
            graphics.fill(x, y, x + 6, y + height, 0xFF261E21);
            graphics.fill(x + 1, thumb + 1, x + 5, thumb + thumbHeight - 1, 0xFFD9B889);
        }
    }

    private static void cell(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y, x + CELL, y + CELL, 0xFFD9B889);
        graphics.fill(x, y, x + CELL - 1, y + CELL - 1, 0xFF261E21);
        graphics.fill(x + 1, y + 1, x + CELL - 1, y + CELL - 1, 0xFF655349);
    }

    // ---- 画

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (grid.size() != packSize) rebuildWidgets(); // a pack put on or taken off
        parts = parts();
        hovered = partAt(mouseX, mouseY);
        mouseAt(mouseX - sceneX(), mouseY - topPos);
        super.render(graphics, mouseX, mouseY, partialTick);
        explain(graphics, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        long now = net.minecraft.Util.getMillis();
        if (now - paintedAt >= FRAME_MILLIS) {
            paintedAt = now;
            paint(canvas, seconds());
            texture.upload();
        }
        int x = sceneX();
        graphics.enableScissor(Math.max(0, x), topPos, Math.min(width, x + SceneCanvas.WIDTH), topPos + SceneCanvas.HEIGHT);
        texture.draw(graphics, x, topPos);
        graphics.pose().pushPose();
        graphics.pose().translate(x, topPos, 0);
        overlay(graphics, seconds());
        bounceNow(graphics, now);
        ItemStack candidate = candidate();
        for (Part part : parts) {
            if (part == hovered || part == pressed || part.id() == bumped && now < bumpedUntil || !candidate.isEmpty() && part.accepts().test(candidate)) corners(graphics, part);
        }
        Part next = hovered == null ? nextPart() : null;
        if (next != null && (SceneKeys.inspecting() || seconds() % 1.6 < 0.8)) corners(graphics, next);
        graphics.pose().popPose();
        graphics.disableScissor();
        pack(graphics);
    }

    private void bounceNow(GuiGraphics graphics, long now) {
        double u = (now - rejectedAt) / 800.0;
        if (rejected.isEmpty() || u >= 1) return;
        double hit = 0.35, x = u < hit ? rejectX : rejectX - (u - hit) / (1 - hit) * 62;
        double y = u < hit ? rejectY - 34 * (1 - u / hit) : rejectY - Math.sin(Math.min(1, (u - hit) / 0.4) * Math.PI) * 20 + Math.max(0, u - 0.6) * 120;
        graphics.renderFakeItem(rejected, (int) x - 8, (int) y - 8);
    }

    private static void corners(GuiGraphics graphics, Part part) {
        int x0 = part.x() + 1, y0 = part.y() + 1, x1 = part.x() + part.w() - 1, y1 = part.y() + part.h() - 1, arm = 5, colour = 0xFFFFE19A;
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 200); // above the icons drawn in the scene
        for (int pass = 0; pass < 2; pass++) {
            int d = pass == 0 ? 1 : 0, c = pass == 0 ? 0xB0261E21 : colour;
            graphics.fill(x0 + d, y0 + d, x0 + arm + d, y0 + 1 + d, c);
            graphics.fill(x0 + d, y0 + d, x0 + 1 + d, y0 + arm + d, c);
            graphics.fill(x1 - arm + d, y0 + d, x1 + d, y0 + 1 + d, c);
            graphics.fill(x1 - 1 + d, y0 + d, x1 + d, y0 + arm + d, c);
            graphics.fill(x0 + d, y1 - 1 + d, x0 + arm + d, y1 + d, c);
            graphics.fill(x0 + d, y1 - arm + d, x0 + 1 + d, y1 + d, c);
            graphics.fill(x1 - arm + d, y1 - 1 + d, x1 + d, y1 + d, c);
            graphics.fill(x1 - 1 + d, y1 - arm + d, x1 + d, y1 + d, c);
        }
        graphics.pose().popPose();
    }

    private void pack(GuiGraphics graphics) {
        int x = leftPos, y = topPos + SceneCanvas.HEIGHT;
        graphics.fill(x, y, x + imageWidth, y + PACK_HEIGHT, 0xFF261E21);
        graphics.fill(x + 1, y + 1, x + imageWidth - 1, y + PACK_HEIGHT - 1, 0xFF97816A);
        graphics.fill(x + 1, y + 1, x + imageWidth - 1, y + 2, 0xFFD9B889);
        for (Slot slot : menu.slots.subList(0, SceneMenu.CARRIED)) cell(graphics, x + slot.x - 1, topPos + slot.y - 1);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        // 炉名和"物品栏"三个字都看得见，不写。
    }

    /** 悬停弹什么、什么时候弹：见类说明。 */
    private void explain(GuiGraphics graphics, int mouseX, int mouseY) {
        boolean asked = SceneKeys.inspecting() && !hasShiftDown() && menu.getCarried().isEmpty();
        if (hoveredSlot != null && hoveredSlot.hasItem()) {
            if (!menu.getCarried().isEmpty()) return;
            ItemStack stack = hoveredSlot.getItem();
            if (asked) graphics.renderTooltip(font, getTooltipFromContainerItem(stack), stack.getTooltipImage(), stack, mouseX, mouseY);
            else graphics.renderTooltip(font, stack.getHoverName(), mouseX, mouseY);
            return;
        }
        Part part = hovered == null && asked ? nextPart() : hovered;
        if (part == null || pressed != null) return;
        if (!asked) {
            if (!part.item().isEmpty() && menu.getCarried().isEmpty()) graphics.renderTooltip(font, part.item().getHoverName(), mouseX, mouseY);
            return;
        }
        List<FormattedCharSequence> lines = new ArrayList<>();
        lines.add((part.item().isEmpty() ? part.title() : part.item().getHoverName()).getVisualOrderText());
        for (Component line : part.note()) lines.addAll(font.split(line.copy().withStyle(ChatFormatting.GRAY), 190));
        int tipX = hovered != null ? mouseX : sceneX() + part.x() + part.w() / 2;
        int tipY = hovered != null ? mouseY : topPos + Math.max(24, part.y() + part.h() / 2);
        graphics.renderTooltip(font, lines, tipX, tipY);
    }

    // ---- 鼠标

    /** 每帧一次：鼠标在画面的哪里。要跟着鼠标画点什么的界面用。 */
    protected void mouseAt(double x, double y) {
    }

    private Part partAt(double mouseX, double mouseY) {
        double x = mouseX - sceneX(), y = mouseY - topPos;
        if (y < 0 || y >= SceneCanvas.HEIGHT) return null;
        for (int i = parts.size() - 1; i >= 0; i--) if (parts.get(i).covers(x, y)) return parts.get(i);
        return null;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        Part part = partAt(mouseX, mouseY);
        if (part != null && (button == 0 || button == 1)) {
            if (press(part, button, mouseX - sceneX(), mouseY - topPos)) pressed = part;
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (pressed != null) {
            drag(pressed, button, mouseX - sceneX(), mouseY - topPos);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (pressed != null) {
            Part part = pressed;
            pressed = null;
            release(part, button, mouseX - sceneX(), mouseY - topPos);
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        Part part = partAt(mouseX, mouseY);
        return part != null && wheel(part, vertical) || super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    /** 画面里没有部件的地方也不算"外面"：拿着东西点空了不会扔到地上。 */
    @Override
    protected boolean hasClickedOutside(double mouseX, double mouseY, int left, int top, int button) {
        double x = mouseX - sceneX(), y = mouseY - topPos;
        boolean scene = x >= 0 && x < SceneCanvas.WIDTH && y >= 0 && y < SceneCanvas.HEIGHT;
        return !scene && super.hasClickedOutside(mouseX, mouseY, left, top, button);
    }

    @Override
    public void removed() {
        super.removed();
        if (texture != null) {
            texture.close();
            texture = null;
        }
    }

    /** 标尺、件数一类共用的颜色。 */
    protected static int hint() {
        return 0xFF000000 | Pal.HINT;
    }
}
