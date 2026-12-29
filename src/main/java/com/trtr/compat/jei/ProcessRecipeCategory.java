package com.trtr.compat.jei;

import java.util.List;

import com.trtr.TRTR;
import com.trtr.compat.recipes.EntryLayout;
import com.trtr.compat.recipes.EntryText;
import com.trtr.compat.recipes.ProcessCategory;
import com.trtr.compat.recipes.ProcessEntry;
import com.trtr.compat.recipes.Stacks;
import com.trtr.compat.recipes.client.EntryDraw;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** 一个工艺类别在 JEI 里的样子：输入格、箭头、输出格，下面是条件文字。所有类别共用这一个实现。 */
public class ProcessRecipeCategory implements IRecipeCategory<ProcessEntry> {
    private final RecipeType<ProcessEntry> type;
    private final ProcessCategory category;
    private final IDrawable icon;
    private final IDrawable arrow;
    private final int rows;
    private final int lines;

    public ProcessRecipeCategory(RecipeType<ProcessEntry> type, ProcessCategory category, IGuiHelper gui, int rows, int lines) {
        this.type = type;
        this.category = category;
        this.icon = gui.createDrawableItemStack(Stacks.icon(category));
        this.arrow = gui.getRecipeArrow();
        this.rows = rows;
        this.lines = lines;
    }

    @Override
    public RecipeType<ProcessEntry> getRecipeType() {
        return type;
    }

    @Override
    public Component getTitle() {
        return EntryText.title(category);
    }

    @Override
    public IDrawable getIcon() {
        return icon;
    }

    @Override
    public int getWidth() {
        return EntryLayout.WIDTH;
    }

    @Override
    public int getHeight() {
        return EntryLayout.height(rows, lines);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder builder, ProcessEntry entry, IFocusGroup focuses) {
        for (int i = 0; i < entry.inputs().size(); i++) {
            List<ItemStack> stacks = Stacks.resolve(entry.inputs().get(i));
            builder.addInputSlot(EntryLayout.inputX(i) + 1, EntryLayout.inputY(i) + 1)
                    .setStandardSlotBackground().addItemStacks(stacks);
        }
        for (int i = 0; i < entry.outputs().size(); i++) {
            List<ItemStack> stacks = Stacks.resolve(entry.outputs().get(i));
            builder.addOutputSlot(EntryLayout.outputX(i) + 1, EntryLayout.outputY(i) + 1)
                    .setStandardSlotBackground().addItemStacks(stacks);
        }
    }

    @Override
    public void draw(ProcessEntry entry, IRecipeSlotsView slots, GuiGraphics graphics, double mouseX, double mouseY) {
        if (rows > 0) {
            arrow.draw(graphics, EntryLayout.ARROW_X, EntryLayout.arrowY(rows));
        }
        EntryDraw.draw(graphics, entry, 0, EntryLayout.textY(rows), lines);
    }

    @Override
    public ResourceLocation getRegistryName(ProcessEntry entry) {
        return ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "compat/" + category.key() + "/" + entry.id());
    }
}
