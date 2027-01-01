package com.trtr.knowledge.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.trtr.chem.Notation;
import com.trtr.chem.Reaction;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.ChemText;
import com.trtr.component.Composition;
import com.trtr.knowledge.Descriptor;
import com.trtr.knowledge.Notebook;
import com.trtr.knowledge.SubstanceNotes;
import com.trtr.process.InfoLevel;
import com.trtr.process.NotebookData;
import com.trtr.process.NotebookData.Chapter;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.FormattedCharSequence;

/**
 * 笔记本界面（docs/022 四）：只读，按章分页。只有记过东西的章才出现；没发现的条目不显示也不占位。
 * 化学式和方程式只在做过相关化验之后出现。
 */
public class NotebookScreen extends Screen {
    private static final int WIDTH = 318;
    private static final int HEIGHT = 200;
    private static final int LINES_PER_PAGE = 13;
    private static final int LINE_HEIGHT = 10;

    private final NotebookData data;
    private final List<Chapter> chapters;
    private Chapter chapter;
    private int page;
    private List<FormattedCharSequence> lines = List.of();

    public NotebookScreen(NotebookData data) {
        super(Component.translatable("screen.trtr.notebook"));
        this.data = data;
        this.chapters = data.chapters();
        this.chapter = chapters.isEmpty() ? null : chapters.getFirst();
    }

    private int left() {
        return (width - WIDTH) / 2;
    }

    private int top() {
        return (height - HEIGHT) / 2;
    }

    private int pages() {
        return Math.max(1, (lines.size() + LINES_PER_PAGE - 1) / LINES_PER_PAGE);
    }

    @Override
    protected void init() {
        lines = chapter == null ? List.of() : wrap(entries(chapter));
        page = Math.min(page, pages() - 1);
        int x = left() + 8;
        int natural = chapters.stream().mapToInt(each -> font.width(chapterName(each)) + 8).sum();
        double shrink = Math.min(1, (WIDTH - 16.0) / natural); // too long for the page in some languages: the names scroll in their buttons
        for (Chapter each : chapters) {
            Component label = chapterName(each);
            int buttonWidth = (int) ((font.width(label) + 8) * shrink) - 2;
            Button button = Button.builder(label, pressed -> {
                chapter = each;
                page = 0;
                rebuildWidgets();
            }).bounds(x, top() + 20, buttonWidth, 16).build();
            button.active = each != chapter;
            addRenderableWidget(button);
            x += buttonWidth + 2;
        }
        Button previous = Button.builder(Component.literal("<"), pressed -> {
            page--;
            rebuildWidgets();
        }).bounds(left() + 8, top() + HEIGHT - 22, 20, 16).build();
        previous.active = page > 0;
        Button next = Button.builder(Component.literal(">"), pressed -> {
            page++;
            rebuildWidgets();
        }).bounds(left() + WIDTH - 28, top() + HEIGHT - 22, 20, 16).build();
        next.active = page < pages() - 1;
        addRenderableWidget(previous);
        addRenderableWidget(next);
    }

    private static Component chapterName(Chapter chapter) {
        return Component.translatable("screen.trtr.notebook.chapter." + chapter.name().toLowerCase(Locale.ROOT));
    }

    private List<FormattedCharSequence> wrap(List<Component> entries) {
        List<FormattedCharSequence> wrapped = new ArrayList<>();
        for (Component entry : entries) {
            wrapped.addAll(font.split(entry, WIDTH - 20));
        }
        return wrapped;
    }

    private List<Component> entries(Chapter chapter) {
        List<Component> entries = new ArrayList<>();
        switch (chapter) {
            case SUBSTANCES -> {
                for (String id : data.substances()) {
                    MutableComponent line = Component.translatable("substance.trtr." + id).withStyle(ChatFormatting.WHITE);
                    Substance substance = TRTRSubstances.byId(id);
                    if (data.knowsFormula(id) && substance != null) {
                        line.append(Component.literal("  " + Notation.formula(substance.formula())).withStyle(ChatFormatting.AQUA));
                    }
                    entries.add(line);
                    for (String property : data.propertiesOf(id)) {
                        entries.add(Component.literal("  ").append(SubstanceNotes.text(property))
                                .withStyle(ChatFormatting.GRAY));
                    }
                }
            }
            case REACTIONS -> {
                for (String id : data.reactions()) {
                    entries.add(Component.translatableWithFallback("reaction.trtr." + id, id).withStyle(ChatFormatting.WHITE));
                    Reaction reaction = Notebook.reaction(id);
                    if (reaction != null && data.equationVisible(substanceIds(reaction))) {
                        entries.add(ChemText.equation("  " + Notation.equation(reaction)).withStyle(ChatFormatting.AQUA));
                    }
                }
            }
            case CHARGES -> {
                boolean numbers = Descriptor.level(minecraft == null ? null : minecraft.player).atLeast(InfoLevel.MEASUREMENT);
                for (NotebookData.Charge charge : data.charges()) {
                    entries.add(Component.translatable("screen.trtr.notebook.charge",
                            Component.translatable("block.trtr." + charge.device()), charge.seconds(),
                            Component.translatableWithFallback("fire.trtr." + charge.peakColour(), charge.peakColour()))
                            .withStyle(ChatFormatting.WHITE));
                    for (Component line : Descriptor.composition(new Composition(charge.charge()),
                            numbers ? InfoLevel.MEASUREMENT : InfoLevel.DESCRIPTION)) {
                        entries.add(Component.literal("  ").append(line));
                    }
                    if (!charge.product().equals("none")) {
                        MutableComponent product = Component.translatable("screen.trtr.notebook.product",
                                Component.translatable("tooltip.trtr.copper." + charge.product()));
                        if (numbers) {
                            product.append(Component.literal(String.format(Locale.ROOT, "  %.0f%%", charge.purityPercent())));
                        }
                        entries.add(Component.literal("  ").append(product).withStyle(ChatFormatting.GOLD));
                    }
                }
            }
            case SHEETS -> {
                for (NotebookData.Sheet sheet : data.sheets()) {
                    entries.add(Component.translatable("screen.trtr.notebook.sheet", Component.translatable(sheet.device()), sheet.seconds())
                            .withStyle(ChatFormatting.WHITE));
                    for (NotebookData.Reading step : sheet.steps()) {
                        entries.add(Component.literal("  ").append(Notebook.render(step.key(), step.args())).withStyle(ChatFormatting.GRAY));
                    }
                }
            }
            case SITES -> {
                for (NotebookData.Site site : data.sites()) {
                    entries.add(Component.translatable("screen.trtr.notebook.site",
                            Component.translatable("block.trtr." + site.type()), site.x(), site.y(), site.z(), site.dimension())
                            .withStyle(ChatFormatting.WHITE));
                }
            }
            case READINGS -> {
                for (NotebookData.Reading reading : data.readings()) {
                    entries.add(Component.translatable("screen.trtr.notebook.reading",
                            Component.translatable("instrument.trtr." + reading.instrument()),
                            Notebook.render(reading.key(), reading.args())).withStyle(ChatFormatting.WHITE));
                    if (reading.stamp().known()) {
                        entries.add(Component.literal("  ").append(com.trtr.measure.Stamps.text(reading.stamp())).withStyle(ChatFormatting.GRAY));
                    }
                }
            }
            case CRAFTS -> {
                for (NotebookData.Craft craft : data.crafts()) {
                    entries.add(Component.translatableWithFallback(craft.text(), craft.text()).withStyle(ChatFormatting.WHITE));
                    if (!craft.books().isEmpty()) {
                        entries.add(Component.literal("  ").append(Notebook.render("screen.trtr.notebook.craft",
                                List.of(String.join("|", craft.books())))).withStyle(ChatFormatting.GRAY));
                    }
                }
            }
        }
        return entries;
    }

    private static List<String> substanceIds(Reaction reaction) {
        List<String> ids = new ArrayList<>();
        reaction.reactants().keySet().forEach(substance -> ids.add(substance.id()));
        reaction.products().keySet().forEach(substance -> ids.add(substance.id()));
        return ids;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawString(font, title, left() + 8, top() + 7, 0xFFE0C8, false);
        if (chapter == null) {
            graphics.drawString(font, Component.translatable("screen.trtr.notebook.empty"), left() + 8, top() + 44, 0xA0A0A0, false);
            return;
        }
        int y = top() + 42;
        for (int index = page * LINES_PER_PAGE; index < Math.min(lines.size(), (page + 1) * LINES_PER_PAGE); index++) {
            graphics.drawString(font, lines.get(index), left() + 10, y, 0xFFFFFF, false);
            y += LINE_HEIGHT;
        }
        Component pageText = Component.literal((page + 1) + " / " + pages());
        graphics.drawString(font, pageText, left() + (WIDTH - font.width(pageText)) / 2, top() + HEIGHT - 18, 0xA0A0A0, false);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(left() - 1, top() - 1, left() + WIDTH + 1, top() + HEIGHT + 1, 0xFF5A4630);
        graphics.fill(left(), top(), left() + WIDTH, top() + HEIGHT, 0xF0201810);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
