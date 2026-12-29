package com.trtr.clientcheck;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** 客户端自检用的三个界面：占位（带世界里的标注）、物品表、提示框表。都不进发布的 jar。 */
final class CheckScreens {
    record Label(Vec3 position, List<String> lines) {}

    record Cell(ItemStack stack, String caption) {}

    /** 把一行字按像素宽度折成几行（按字符折，id 里没有空格）。 */
    static List<String> wrap(Font font, String text, int width, int maxLines) {
        List<String> lines = new ArrayList<>();
        String rest = text;
        while (!rest.isEmpty() && lines.size() < maxLines) {
            String head = font.plainSubstrByWidth(rest, width);
            if (head.isEmpty()) break;
            lines.add(head);
            rest = rest.substring(head.length());
        }
        return lines;
    }

    /**
     * 在世界里时始终开着的空界面：有界面开着，游戏就不会去抓鼠标。它不画背景，只把标注投影到屏幕上。
     */
    static final class HoldScreen extends Screen {
        private List<Label> labels = List.of();
        private String caption = "";

        HoldScreen() {
            super(Component.literal("trtr client check"));
        }

        void show(String caption, List<Label> labels) {
            this.caption = caption;
            this.labels = List.copyOf(labels);
        }

        @Override
        public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            // 不模糊、不压暗：截图要的就是后面的世界。
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            Minecraft minecraft = Minecraft.getInstance();
            Camera camera = minecraft.gameRenderer.getMainCamera();
            Matrix4f projection = minecraft.gameRenderer.getProjectionMatrix(ClientCheck.FOV);
            Quaternionf view = camera.rotation().conjugate(new Quaternionf());
            var pose = graphics.pose();
            for (Label label : labels) {
                Vec3 offset = label.position().subtract(camera.getPosition());
                Vector3f eye = view.transform(new Vector3f((float) offset.x, (float) offset.y, (float) offset.z));
                Vector4f clip = new Vector4f(eye, 1.0F).mul(projection);
                if (clip.w <= 0.05F) continue;
                float x = (clip.x / clip.w * 0.5F + 0.5F) * width;
                float y = (1.0F - (clip.y / clip.w * 0.5F + 0.5F)) * height;
                pose.pushPose();
                pose.translate(x, y, 0);
                pose.scale(0.5F, 0.5F, 1.0F);
                int line = 0;
                for (String text : label.lines()) {
                    int textWidth = font.width(text);
                    graphics.fill(-textWidth / 2 - 2, line * 10 - 1, textWidth / 2 + 2, line * 10 + 9, 0xC0101418);
                    graphics.drawString(font, text, -textWidth / 2, line * 10, line == 0 ? 0xFFFFFFFF : 0xFFFFE08A, false);
                    line++;
                }
                pose.popPose();
            }
            if (!caption.isEmpty()) {
                graphics.fill(0, 0, font.width(caption) + 8, 12, 0xC0101418);
                graphics.drawString(font, caption, 4, 2, 0xFFFFFFFF, false);
            }
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public boolean shouldCloseOnEsc() {
            return false;
        }
    }

    /** 物品表：每格一件物品（放大两倍）和它的 id。 */
    static final class ItemSheetScreen extends Screen {
        static final int CELL_WIDTH = 45;
        static final int CELL_HEIGHT = 57;
        static final int TOP = 14;
        private final String caption;
        private final List<Cell> cells;

        ItemSheetScreen(String caption, List<Cell> cells) {
            super(Component.literal(caption));
            this.caption = caption;
            this.cells = cells;
        }

        static int columns(int width) {
            return Math.max(1, width / CELL_WIDTH);
        }

        static int rows(int height) {
            return Math.max(1, (height - TOP) / CELL_HEIGHT);
        }

        @Override
        public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            graphics.fill(0, 0, width, height, 0xFFC6C6C6);
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            renderBackground(graphics, mouseX, mouseY, partialTick);
            graphics.drawString(font, caption, 4, 3, 0xFF202020, false);
            int columns = columns(width);
            var pose = graphics.pose();
            for (int index = 0; index < cells.size(); index++) {
                Cell cell = cells.get(index);
                int x = index % columns * CELL_WIDTH;
                int y = TOP + index / columns * CELL_HEIGHT;
                graphics.fill(x + 5, y + 1, x + 5 + 34, y + 1 + 34, 0xFF8B8B8B);
                pose.pushPose();
                pose.translate(x + 6, y + 2, 0);
                // 三个方向等比放大：否则法线被压扁，方块物品的光照会偏暗。
                pose.scale(2.0F, 2.0F, 2.0F);
                graphics.renderItem(cell.stack(), 0, 0);
                graphics.renderItemDecorations(font, cell.stack(), 0, 0);
                pose.popPose();
                pose.pushPose();
                pose.translate(x + 1, y + 37, 0);
                pose.scale(0.5F, 0.5F, 1.0F);
                int line = 0;
                for (String text : wrap(font, cell.caption(), (CELL_WIDTH - 2) * 2, 4)) {
                    graphics.drawString(font, text, 0, line * 9, 0xFF202020, false);
                    line++;
                }
                pose.popPose();
            }
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public boolean shouldCloseOnEsc() {
            return false;
        }
    }

    /** 提示框表：四件物品各带完整的提示框，一行一件。 */
    static final class TooltipSheetScreen extends Screen {
        private final String caption;
        private final List<ItemStack> stacks;

        TooltipSheetScreen(String caption, List<ItemStack> stacks) {
            super(Component.literal(caption));
            this.caption = caption;
            this.stacks = stacks;
        }

        @Override
        public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            graphics.fill(0, 0, width, height, 0xFF4A4F55);
        }

        @Override
        public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            renderBackground(graphics, mouseX, mouseY, partialTick);
            graphics.drawString(font, caption, 4, 3, 0xFFFFFFFF, false);
            // 一列四行：提示框太宽时原版会把它往左挪，并排放会互相盖住。
            int rows = 4;
            for (int index = 0; index < stacks.size(); index++) {
                int x = 4;
                int y = 18 + index * ((height - 18) / rows);
                graphics.renderItem(stacks.get(index), x, y);
                graphics.renderTooltip(font, stacks.get(index), x + 10, y + 14);
                graphics.flush();
            }
        }

        @Override
        public boolean isPauseScreen() {
            return false;
        }

        @Override
        public boolean shouldCloseOnEsc() {
            return false;
        }
    }

    private CheckScreens() {}
}
