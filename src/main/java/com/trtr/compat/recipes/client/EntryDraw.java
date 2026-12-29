package com.trtr.compat.recipes.client;

import java.util.ArrayList;
import java.util.List;

import com.trtr.compat.recipes.EntryLayout;
import com.trtr.compat.recipes.EntryText;
import com.trtr.compat.recipes.ProcessEntry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * 条件文字的折行与绘制，JEI 与 EMI 插件共用。只在客户端加载：除了这两个插件，没有别的类引用它。
 */
public final class EntryDraw {
    public static final int TEXT_COLOR = 0xFF404040;

    /** 按本机玩家此刻的信息层次生成并折行。 */
    public static List<FormattedCharSequence> wrapped(ProcessEntry entry) {
        Minecraft minecraft = Minecraft.getInstance();
        Font font = minecraft.font;
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (Component line : EntryText.lines(entry, minecraft.player)) {
            lines.addAll(font.split(line, EntryLayout.WIDTH));
        }
        return lines;
    }

    public static int lineCount(ProcessEntry entry) {
        return wrapped(entry).size();
    }

    /** 从 (x, y) 起逐行画，最多 maxLines 行。 */
    public static void draw(GuiGraphics graphics, ProcessEntry entry, int x, int y, int maxLines) {
        Font font = Minecraft.getInstance().font;
        List<FormattedCharSequence> lines = wrapped(entry);
        for (int i = 0; i < lines.size() && i < maxLines; i++) {
            graphics.drawString(font, lines.get(i), x, y + i * EntryLayout.LINE_HEIGHT, TEXT_COLOR, false);
        }
    }

    private EntryDraw() {}
}
