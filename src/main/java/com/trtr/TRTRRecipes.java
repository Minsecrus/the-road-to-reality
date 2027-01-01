package com.trtr;

import com.trtr.crafting.ToolAssemblyRecipe;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class TRTRRecipes {
    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, TRTR.MODID);
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ToolAssemblyRecipe>> TOOL_ASSEMBLY =
            SERIALIZERS.register("tool_assembly", ToolAssemblyRecipe.Serializer::new);
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<com.trtr.crafting.RecastRecipe>> RECAST =
            SERIALIZERS.register("recast", com.trtr.crafting.RecastRecipe.Serializer::new);
    private TRTRRecipes() {}
}
