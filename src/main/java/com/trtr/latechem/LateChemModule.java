package com.trtr.latechem;

import com.trtr.TRTRItems;
import com.trtr.TRTRRecipes;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.chem.MaterialProperties;
import com.trtr.process.Crucible;
import com.trtr.process.NobleMetals;
import com.trtr.process.Ores;
import com.trtr.process.geo.OreType;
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
        // 贵金属痕量跟着铜走：金、铂在坩埚里算金属相（银已由铅银模块登记）；够锭级的铜若带着贵金属，浇出的铜锭记着成分。
        Crucible.registerMetalPhase(ElectricSubstances.GOLD);
        Crucible.registerMetalPhase(ElectricSubstances.PLATINUM);
        CrucibleFurnaceBlockEntity.registerCastResult((shape, poured) -> shape == TRTRItems.CastShape.INGOT
                && MaterialProperties.isIngotGrade(poured) && NobleMetals.worthKeeping(poured)
                ? Compositions.with(Items.COPPER_INGOT, poured) : null);
    }

    /**
     * 不带成分组件的原版锭（战利品箱、行商、创造模式）：铁锭按一根没有记录的熟铁条算（10 mol 铁、0.05% 碳），
     * 金锭 10 mol 金。从铁条修出来的铁锭自己带着成分，不走这里。
     */
    private static Mixture defaultComposition(ItemStack stack) {
        if (stack.is(Items.IRON_INGOT)) return Workpieces.wroughtIron(Compositions.INGOT_MOL);
        if (stack.is(Items.GOLD_INGOT)) return Mixture.of(Heat.AMBIENT_K, ElectricSubstances.GOLD, Compositions.INGOT_MOL);
        // 原版粗铜是中品位的辉铜矿：按地质的成分表算（M2 的数加上贵金属痕量），不然中品位矿掉的粗铜没有痕量。
        if (stack.is(Items.RAW_COPPER)) return OreType.CHALCOCITE.composition(Ores.Grade.MEDIUM);
        return null;
    }

    private LateChemModule() {}
}
