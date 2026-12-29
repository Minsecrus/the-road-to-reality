package com.trtr.latechem;

import com.trtr.TRTRRecipes;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.forge.Workpieces;
import com.trtr.module.Module;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 后期化学的补缺（docs/014、016、030）：原版锭的默认成分、阳极泥里的铂与王水回收、迪肯法、
 * 电解槽的槽压、几种危险物的后果。规则在 com.trtr.process 与 com.trtr.chem 的 LateChem* 类。
 */
@Module
public final class LateChemModule {
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<IngotTrimRecipe>> INGOT_TRIM =
            TRTRRecipes.SERIALIZERS.register("ingot_trim", () -> new SimpleCraftingRecipeSerializer<>(IngotTrimRecipe::new));

    public static void init(IEventBus modBus) {
        Compositions.registerDefault(LateChemModule::defaultComposition);
    }

    /**
     * 不带成分组件的原版锭（战利品箱、行商、创造模式）：铁锭按一根没有记录的熟铁条算（10 mol 铁、0.05% 碳），
     * 金锭 10 mol 金。从铁条修出来的铁锭自己带着成分，不走这里。
     */
    private static Mixture defaultComposition(ItemStack stack) {
        if (stack.is(Items.IRON_INGOT)) return Workpieces.wroughtIron(Compositions.INGOT_MOL);
        if (stack.is(Items.GOLD_INGOT)) return Mixture.of(Heat.AMBIENT_K, ElectricSubstances.GOLD, Compositions.INGOT_MOL);
        return null;
    }

    private LateChemModule() {}
}
