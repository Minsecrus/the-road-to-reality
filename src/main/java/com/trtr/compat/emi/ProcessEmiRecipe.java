package com.trtr.compat.emi;

import java.util.ArrayList;
import java.util.List;

import com.trtr.TRTR;
import com.trtr.compat.recipes.EntryLayout;
import com.trtr.compat.recipes.ProcessEntry;
import com.trtr.compat.recipes.Slot;
import com.trtr.compat.recipes.Stacks;
import com.trtr.compat.recipes.client.EntryDraw;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.WidgetHolder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** 一条工艺在 EMI 里的样子；排版与 JEI 的相同（{@link EntryLayout}）。 */
public class ProcessEmiRecipe implements EmiRecipe {
    private final EmiRecipeCategory category;
    private final ProcessEntry entry;
    private final List<EmiIngredient> inputs = new ArrayList<>();
    private final List<EmiIngredient> outputSlots = new ArrayList<>();
    private final List<EmiStack> outputs = new ArrayList<>();

    public ProcessEmiRecipe(EmiRecipeCategory category, ProcessEntry entry) {
        this.category = category;
        this.entry = entry;
        for (Slot slot : entry.inputs()) {
            inputs.add(ingredient(slot, null));
        }
        for (Slot slot : entry.outputs()) {
            outputSlots.add(ingredient(slot, outputs));
        }
    }

    private static EmiIngredient ingredient(Slot slot, List<EmiStack> collect) {
        List<EmiStack> stacks = new ArrayList<>();
        for (ItemStack stack : Stacks.resolve(slot)) {
            stacks.add(EmiStack.of(stack));
        }
        if (collect != null) collect.addAll(stacks);
        return stacks.size() == 1 ? stacks.get(0) : EmiIngredient.of(stacks);
    }

    @Override
    public EmiRecipeCategory getCategory() {
        return category;
    }

    @Override
    public ResourceLocation getId() {
        // EMI's convention for recipes that do not exist in the recipe manager: a path starting with "/".
        return ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "/compat/" + entry.category().key() + "/" + entry.id());
    }

    @Override
    public List<EmiIngredient> getInputs() {
        return inputs;
    }

    @Override
    public List<EmiStack> getOutputs() {
        return outputs;
    }

    @Override
    public int getDisplayWidth() {
        return EntryLayout.WIDTH;
    }

    @Override
    public int getDisplayHeight() {
        return EntryLayout.height(EntryLayout.rows(entry), EntryDraw.lineCount(entry));
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        int rows = EntryLayout.rows(entry);
        for (int i = 0; i < inputs.size(); i++) {
            widgets.addSlot(inputs.get(i), EntryLayout.inputX(i), EntryLayout.inputY(i));
        }
        for (int i = 0; i < outputSlots.size(); i++) {
            widgets.addSlot(outputSlots.get(i), EntryLayout.outputX(i), EntryLayout.outputY(i)).recipeContext(this);
        }
        if (rows > 0) {
            widgets.addTexture(EmiTexture.EMPTY_ARROW, EntryLayout.ARROW_X, EntryLayout.arrowY(rows));
        }
        int lines = EntryDraw.lineCount(entry);
        widgets.addDrawable(0, EntryLayout.textY(rows), EntryLayout.WIDTH, lines * EntryLayout.LINE_HEIGHT,
                (graphics, mouseX, mouseY, delta) -> EntryDraw.draw(graphics, entry, 0, 0, lines));
    }
}
