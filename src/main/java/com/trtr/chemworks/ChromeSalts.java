package com.trtr.chemworks;

import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.TRTRRecipes;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.Solubility;
import com.trtr.chem.Substance;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.module.Module;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 铬盐（docs/020 铬鞣）：
 *
 * <pre>
 * 碎铬铁矿 + 纯碱 → 铬料，入窑 ≥1300 K   4FeCr2O4 + 8Na2CO3 + 7O2 → 8Na2CrO4 + 2Fe2O3 + 8CO2
 * 水浸，得黄色的铬酸钠液，铁红沉底
 * 加硫酸，再加二氧化硫水（吸收塔）       2Na2CrO4 + 3SO2 + H2SO4 → 2Cr(OH)SO4 + 2Na2SO4，黄转绿
 * 蒸干刮出铬盐，投进清水鞣池，脱灰皮六小时鞣成
 * </pre>
 */
@Module
public final class ChromeSalts {
    public static final Substance SODIUM_CHROMATE = TRTRSubstances.defineIfAbsent("sodium_chromate", "Na2CrO4", 1065, Double.NaN, 0xf0d020, 2.70);
    public static final Substance CHROME_SULFATE = TRTRSubstances.defineIfAbsent("basic_chromium_sulfate", "Cr(OH)SO4",
            Double.NaN, Double.NaN, 0x3f7a4e, 2.50);
    public static final double ROAST_K = 1300;
    /** 一份铬盐的 Cr(OH)SO₄，mol；一池用一份。 */
    public static final double SALT_MOL = 2.0;

    public static final Reaction ROASTING = Reaction.of("chromite_roasting")
            .reactant(SynthesisSubstances.CHROMITE, 4).reactant(FluidSubstances.SODIUM_CARBONATE, 8).reactant(TRTRSubstances.OXYGEN, 7)
            .product(SODIUM_CHROMATE, 8).product(TRTRSubstances.HEMATITE, 2).product(TRTRSubstances.CARBON_DIOXIDE, 8)
            .condition(new Reaction.Condition(ROAST_K, Double.MAX_VALUE, null)).build();
    public static final Reaction REDUCTION = Reaction.of("chromate_reduction")
            .reactant(SODIUM_CHROMATE, 2).reactant(TRTRSubstances.SULFUR_DIOXIDE, 3).reactant(FluidSubstances.SULFURIC_ACID, 1)
            .product(CHROME_SULFATE, 2).product(FluidSubstances.SODIUM_SULFATE, 2).build();
    private static final ReactionRegistry KILN = new ReactionRegistry().register(ROASTING);
    private static final double EXCESS_AIR_MOL = 1.0e6;

    public static final DeferredItem<Item> CHROME_CHARGE = TRTRItems.ITEMS.registerItem("chrome_charge", Item::new);
    public static final DeferredItem<Item> CHROME_CLINKER = TRTRItems.ITEMS.registerItem("chrome_clinker", Item::new);
    public static final DeferredItem<Item> CHROME_SALT = TRTRItems.ITEMS.registerItem("chrome_salt", Item::new);

    /** 铬料：一份碎矿或精矿（含铬铁矿）加几份纯碱。碱不够的那部分矿焙不开，跟着渣走。 */
    public static final class Mixing extends CustomRecipe {
        public Mixing(CraftingBookCategory category) {
            super(category);
        }

        private static ItemStack result(CraftingInput input) {
            Mixture ore = null;
            Mixture soda = Mixture.empty(Heat.AMBIENT_K);
            for (ItemStack stack : input.items()) {
                if (stack.isEmpty()) continue;
                if (ore == null && (stack.is(TRTRItems.CRUSHED_ORE.get()) || stack.is(TRTRItems.ORE_CONCENTRATE.get()))) {
                    ore = Compositions.of(stack);
                } else if (stack.is(ChemWorksModule.SODA_ASH.get())) {
                    soda = soda.plusAll(Compositions.of(stack));
                } else {
                    return ItemStack.EMPTY;
                }
            }
            return ore == null || soda.isEmpty() || !ore.contains(SynthesisSubstances.CHROMITE) ? ItemStack.EMPTY
                    : Compositions.with(CHROME_CHARGE.get(), ore.plusAll(soda));
        }

        @Override public boolean matches(CraftingInput input, Level level) { return !result(input).isEmpty(); }
        @Override public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) { return result(input); }
        @Override public boolean canCraftInDimensions(int width, int height) { return width * height >= 2; }
        @Override public RecipeSerializer<?> getSerializer() { return MIXING.get(); }
    }

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<Mixing>> MIXING =
            TRTRRecipes.SERIALIZERS.register("chrome_charge_mixing", () -> new SimpleCraftingRecipeSerializer<>(Mixing::new));

    private static Mixture settled(Mixture charge, double temperatureK) {
        return KILN.settle(charge.atTemperature(temperatureK).plus(TRTRSubstances.OXYGEN, EXCESS_AIR_MOL))
                .filter(substance -> !substance.equals(TRTRSubstances.OXYGEN));
    }

    private static final java.util.Set<String> DESCRIBED = java.util.Set.of("chrome_charge", "chrome_clinker", "chrome_salt");

    public static void init(IEventBus modBus) {
        FluidReactions.append(REDUCTION);
        Solubility.register(SODIUM_CHROMATE, 84, 126);
        Solubility.register(CHROME_SULFATE, 70, 120);
        com.trtr.fluid.VesselBlockEntity.registerSolidForm(CHROME_SULFATE, CHROME_SALT, SALT_MOL);
        Compositions.registerDefault(stack -> stack.is(CHROME_SALT.get()) ? Mixture.of(Heat.AMBIENT_K, CHROME_SULFATE, SALT_MOL) : null);
        KilnRecipes.register(new KilnRecipes.Rule() {
            @Override
            public boolean accepts(ItemStack stack) {
                return stack.is(CHROME_CHARGE.get());
            }

            @Override
            public ItemStack result(ItemStack stack, double temperatureK) {
                Mixture after = settled(Compositions.of(stack), temperatureK).withoutGases().atTemperature(Heat.AMBIENT_K);
                return after.contains(SODIUM_CHROMATE)
                        ? Compositions.with(CHROME_CLINKER.get(), after).copyWithCount(stack.getCount()) : null;
            }
        });
        KilnRecipes.registerFiredListener((level, pos, before, after) -> {
            if (!before.is(CHROME_CHARGE.get()) || !(level instanceof ServerLevel server)) return;
            Mixture gas = settled(Compositions.of(before), ROAST_K).filter(TRTRSubstances.CARBON_DIOXIDE::equals).scaled(before.getCount());
            if (!gas.isEmpty()) com.trtr.fluid.Atmosphere.release(server, pos, gas);
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(ChromeSalts::tooltip);
    }

    private static void tooltip(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent event) {
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
        if (id.getNamespace().equals(TRTR.MODID) && DESCRIBED.contains(id.getPath())) {
            event.getToolTip().add(net.minecraft.network.chat.Component.translatable("tooltip.trtr." + id.getPath())
                    .withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }

    private ChromeSalts() {}
}
