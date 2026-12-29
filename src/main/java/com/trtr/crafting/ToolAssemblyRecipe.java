package com.trtr.crafting;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.TRTRRecipes;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapedRecipePattern;

/**
 * 组装金属工具（docs/012、ADR-007）：工具头的成分与冷锻次数带到成品上，
 * 耐久上限在这一刻按成分算出并写入。
 */
public class ToolAssemblyRecipe extends ShapedRecipe {
    private final ItemStack output;

    public ToolAssemblyRecipe(String group, CraftingBookCategory category, ShapedRecipePattern pattern, ItemStack output,
            boolean showNotification) {
        super(group, category, pattern, output, showNotification);
        this.output = output;
    }

    private static final java.util.List<java.util.function.UnaryOperator<ItemStack>> FINISHERS =
            new java.util.concurrent.CopyOnWriteArrayList<>();

    /** 扩展点：模块在成品的组件写好之后再调整（例如按合金重算耐久）。按登记顺序依次调用。 */
    public static void registerFinisher(java.util.function.UnaryOperator<ItemStack> finisher) {
        FINISHERS.add(finisher);
    }

    /** 把一件工具头做成成品时应有的组件写到成品上。 */
    public static ItemStack finish(ItemStack tool, Mixture metal, int workHardening) {
        TRTRItems.CastShape shape = TRTRItems.CastShape.ofTool(tool);
        tool.set(TRTRComponents.COMPOSITION.get(), Composition.of(metal));
        if (workHardening > 0) {
            tool.set(TRTRComponents.WORK_HARDENING.get(), workHardening);
        }
        tool.set(DataComponents.MAX_DAMAGE, MaterialProperties.copperDurability(metal, shape == null ? 1.0 : shape.toolFactor()));
        for (var finisher : FINISHERS) {
            tool = finisher.apply(tool);
        }
        return tool;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack tool = super.assemble(input, registries);
        for (ItemStack ingredient : input.items()) {
            if (TRTRItems.CastShape.ofHead(ingredient) != null) {
                return finish(tool, Compositions.of(ingredient), Compositions.workHardening(ingredient));
            }
        }
        return tool;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return TRTRRecipes.TOOL_ASSEMBLY.get();
    }

    public static class Serializer implements RecipeSerializer<ToolAssemblyRecipe> {
        public static final MapCodec<ToolAssemblyRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.STRING.optionalFieldOf("group", "").forGetter(ShapedRecipe::getGroup),
                CraftingBookCategory.CODEC.fieldOf("category").orElse(CraftingBookCategory.MISC).forGetter(ShapedRecipe::category),
                ShapedRecipePattern.MAP_CODEC.forGetter(recipe -> recipe.pattern),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(recipe -> recipe.output),
                Codec.BOOL.optionalFieldOf("show_notification", true).forGetter(ShapedRecipe::showNotification)
        ).apply(instance, ToolAssemblyRecipe::new));
        public static final StreamCodec<RegistryFriendlyByteBuf, ToolAssemblyRecipe> STREAM_CODEC = StreamCodec.of(
                (buffer, recipe) -> {
                    buffer.writeUtf(recipe.getGroup());
                    buffer.writeEnum(recipe.category());
                    ShapedRecipePattern.STREAM_CODEC.encode(buffer, recipe.pattern);
                    ItemStack.STREAM_CODEC.encode(buffer, recipe.output);
                    buffer.writeBoolean(recipe.showNotification());
                },
                buffer -> new ToolAssemblyRecipe(buffer.readUtf(), buffer.readEnum(CraftingBookCategory.class),
                        ShapedRecipePattern.STREAM_CODEC.decode(buffer), ItemStack.STREAM_CODEC.decode(buffer),
                        buffer.readBoolean()));

        @Override public MapCodec<ToolAssemblyRecipe> codec() { return CODEC; }
        @Override public StreamCodec<RegistryFriendlyByteBuf, ToolAssemblyRecipe> streamCodec() { return STREAM_CODEC; }
    }
}
