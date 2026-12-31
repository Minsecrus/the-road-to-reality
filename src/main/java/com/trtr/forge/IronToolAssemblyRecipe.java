package com.trtr.forge;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTRComponents;
import com.trtr.component.Compositions;
import com.trtr.crafting.ToolAssemblyRecipe;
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
 * 组装铁工具（docs/013、017）：工具头的成分、含碳分布、渣量、热处理、冷锻次数带到成品上，
 * 耐久上限在这一刻算出并写入。沿用铜工具的组装配方形式。
 */
public class IronToolAssemblyRecipe extends ToolAssemblyRecipe {
    private final ItemStack result;

    public IronToolAssemblyRecipe(String group, CraftingBookCategory category, ShapedRecipePattern pattern, ItemStack result,
            boolean showNotification) {
        super(group, category, pattern, result, showNotification);
        this.result = result;
    }

    /** 把工具头的材质写到成品上，并定下耐久。 */
    public static ItemStack finish(ItemStack tool, ItemStack head) {
        Workpieces.setComposition(tool, Compositions.of(head));
        Workpieces.copy(head, tool, ForgeComponents.CARBON.get());
        Workpieces.copy(head, tool, ForgeComponents.SLAG.get());
        Workpieces.copy(head, tool, ForgeComponents.TREATMENT.get());
        Workpieces.copy(head, tool, TRTRComponents.WORK_HARDENING.get());
        Workpieces.copy(head, tool, DataComponents.ENCHANTMENTS);
        ToolKind kind = ToolKind.ofTool(tool);
        tool.set(DataComponents.MAX_DAMAGE, Workpieces.durability(tool, kind == null ? 1.0 : kind.toolFactor()));
        float wear = head.getOrDefault(ForgeComponents.WEAR.get(), 0F);
        if (wear > 0) tool.setDamageValue((int) (tool.getMaxDamage() * Math.min(0.99F, wear)));
        return tool;
    }

    @Override
    public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
        ItemStack tool = result.copy();
        for (ItemStack ingredient : input.items()) {
            if (ToolKind.ofHead(ingredient) != null) {
                return finish(tool, ingredient);
            }
        }
        return tool;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ForgeModule.IRON_TOOL_ASSEMBLY.get();
    }

    public static class Serializer implements RecipeSerializer<IronToolAssemblyRecipe> {
        public static final MapCodec<IronToolAssemblyRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.STRING.optionalFieldOf("group", "").forGetter(ShapedRecipe::getGroup),
                CraftingBookCategory.CODEC.fieldOf("category").orElse(CraftingBookCategory.MISC).forGetter(ShapedRecipe::category),
                ShapedRecipePattern.MAP_CODEC.forGetter(recipe -> recipe.pattern),
                ItemStack.STRICT_CODEC.fieldOf("result").forGetter(recipe -> recipe.result),
                Codec.BOOL.optionalFieldOf("show_notification", true).forGetter(ShapedRecipe::showNotification)
        ).apply(instance, IronToolAssemblyRecipe::new));
        public static final StreamCodec<RegistryFriendlyByteBuf, IronToolAssemblyRecipe> STREAM_CODEC = StreamCodec.of(
                (buffer, recipe) -> {
                    buffer.writeUtf(recipe.getGroup());
                    buffer.writeEnum(recipe.category());
                    ShapedRecipePattern.STREAM_CODEC.encode(buffer, recipe.pattern);
                    ItemStack.STREAM_CODEC.encode(buffer, recipe.result);
                    buffer.writeBoolean(recipe.showNotification());
                },
                buffer -> new IronToolAssemblyRecipe(buffer.readUtf(), buffer.readEnum(CraftingBookCategory.class),
                        ShapedRecipePattern.STREAM_CODEC.decode(buffer), ItemStack.STREAM_CODEC.decode(buffer),
                        buffer.readBoolean()));

        @Override public MapCodec<IronToolAssemblyRecipe> codec() { return CODEC; }
        @Override public StreamCodec<RegistryFriendlyByteBuf, IronToolAssemblyRecipe> streamCodec() { return STREAM_CODEC; }
    }
}
