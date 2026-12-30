package com.trtr.leadsilver;

import static com.trtr.chem.LeadSilverSubstances.*;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.TRTRRecipes;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.chem.Heat;
import com.trtr.chem.LeadAlloys;
import com.trtr.chem.LeadSilverSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.geology.GeologyModule;
import com.trtr.module.Module;
import com.trtr.process.Crucible;
import com.trtr.process.KilnRules;
import com.trtr.process.LeadSmelting;
import com.trtr.process.Weathering;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * M3d 铅、银、锌、汞（docs/013），以及 M3 支线里的绿矾油、胆水炼铜、硫。
 * 规则在 com.trtr.process（LeadSmelting、Cupellation、RetortRules、Cementation、Weathering、ChronicLoad）。
 */
@Module
public final class LeadSilverModule {
    /** 一瓶汞、一份硫磺、一份骨灰的量（mol）。 */
    public static final double MERCURY_FLASK_MOL = 10;
    public static final double SULFUR_MOL = 5;
    public static final double BONE_ASH_PER_CUPEL = 4;
    /** 骨头烧成骨灰的窑温（016 混合物表）。 */
    public static final double BONE_ASH_K = 900;

    private static DeferredItem<Item> item(String name) {
        return TRTRItems.ITEMS.registerItem(name, Item::new);
    }

    // ---- items
    public static final DeferredItem<Item> LEAD_INGOT = item("lead_ingot");
    /** 粗铅：带着银，成分随炉次。 */
    public static final DeferredItem<Item> CRUDE_LEAD = item("crude_lead");
    public static final DeferredItem<Item> LEAD_SHEET = item("lead_sheet");
    /** 焊料：铅锡合金，成分随炉次。 */
    public static final DeferredItem<Item> SOLDER = item("solder");
    /** 熔析饼：含银的铜和铅一起熔铸成的饼，放进铅锅里把带银的铅熔出来。 */
    public static final DeferredItem<Item> LIQUATION_CAKE = item("liquation_cake");
    public static final DeferredItem<Item> SILVER_BUTTON = item("silver_button");
    public static final DeferredItem<Item> SILVER_INGOT = item("silver_ingot");
    public static final DeferredItem<Item> ZINC_INGOT = item("zinc_ingot");
    public static final DeferredItem<Item> BRASS_INGOT = item("brass_ingot");
    public static final DeferredItem<Item> BONE_ASH = item("bone_ash");
    /** 密陀僧：一份 1.35 mol PbO（一份铅玻璃料的量）。灰吹炉边上耙出来的，铅釉、铅玻璃的铅源；加炭回炉还原成铅。 */
    public static final DeferredItem<Item> LITHARGE_ITEM = item("litharge");
    public static final double LITHARGE_MOL = 1.35;
    /** 汞齐：汞裹着矿里的金银。进蒸馏罐把汞蒸回去，剩下金银。成分随矿。 */
    public static final DeferredItem<Item> AMALGAM = item("amalgam");
    /** 黄铜件（阀芯、轴瓦、管接头）：一锭黄铜出两件，别的模块的阀门、仪表配方用它。 */
    public static final DeferredItem<Item> BRASS_FITTING = item("brass_fitting");
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<AmalgamationRecipe>> AMALGAMATION =
            TRTRRecipes.SERIALIZERS.register("amalgamation", () -> new SimpleCraftingRecipeSerializer<>(AmalgamationRecipe::new));
    public static final DeferredItem<Item> CUPEL = TRTRItems.ITEMS.registerItem("cupel", Item::new,
            new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> SPENT_CUPEL = TRTRItems.ITEMS.registerItem("spent_cupel", Item::new,
            new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> MERCURY_FLASK = TRTRItems.ITEMS.registerItem("mercury_flask", Item::new,
            new Item.Properties().stacksTo(16).craftRemainder(Items.GLASS_BOTTLE));
    public static final DeferredItem<Item> SULFUR = item("sulfur");
    public static final DeferredItem<Item> GREEN_VITRIOL = item("green_vitriol");
    public static final DeferredItem<CementationCrucibleItem> CEMENTATION_CRUCIBLE = TRTRItems.ITEMS.registerItem(
            "cementation_crucible", CementationCrucibleItem::new, new Item.Properties().stacksTo(1));

    // ---- blocks
    private static BlockBehaviour.Properties device(MapColor color, SoundType sound) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(2.0F).sound(sound).noOcclusion();
    }

    public static final DeferredBlock<LeadPanBlock> LEAD_PAN = TRTRBlocks.BLOCKS.register("lead_pan",
            () -> new LeadPanBlock(device(MapColor.METAL, SoundType.METAL)));
    public static final DeferredBlock<CupellationHearthBlock> CUPELLATION_HEARTH = TRTRBlocks.BLOCKS.register(
            "cupellation_hearth", () -> new CupellationHearthBlock(device(MapColor.COLOR_RED, SoundType.STONE)
                    .lightLevel(state -> state.getValue(CupellationHearthBlock.LIT) ? 13 : 0)));
    public static final DeferredBlock<RetortBlock> ZINC_RETORT = TRTRBlocks.BLOCKS.register("zinc_retort",
            () -> new RetortBlock(device(MapColor.COLOR_RED, SoundType.STONE)
                    .lightLevel(state -> state.getValue(RetortBlock.LIT) ? 13 : 0)));
    public static final DeferredBlock<WeatheringBedBlock> WEATHERING_BED = TRTRBlocks.BLOCKS.register("weathering_bed",
            () -> new WeatheringBedBlock(device(MapColor.WOOD, SoundType.WOOD).randomTicks()));

    public static final DeferredItem<BlockItem> LEAD_PAN_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(LEAD_PAN);
    public static final DeferredItem<BlockItem> CUPELLATION_HEARTH_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(CUPELLATION_HEARTH);
    public static final DeferredItem<BlockItem> ZINC_RETORT_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(ZINC_RETORT);
    public static final DeferredItem<BlockItem> WEATHERING_BED_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(WEATHERING_BED);

    // ---- block entities
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LeadPanBlockEntity>> LEAD_PAN_ENTITY =
            TRTRBlockEntities.TYPES.register("lead_pan", () -> BlockEntityType.Builder
                    .of(LeadPanBlockEntity::new, LEAD_PAN.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CupellationHearthBlockEntity>> CUPELLATION_HEARTH_ENTITY =
            TRTRBlockEntities.TYPES.register("cupellation_hearth", () -> BlockEntityType.Builder
                    .of(CupellationHearthBlockEntity::new, CUPELLATION_HEARTH.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RetortBlockEntity>> ZINC_RETORT_ENTITY =
            TRTRBlockEntities.TYPES.register("zinc_retort", () -> BlockEntityType.Builder
                    .of(RetortBlockEntity::new, ZINC_RETORT.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WeatheringBedBlockEntity>> WEATHERING_BED_ENTITY =
            TRTRBlockEntities.TYPES.register("weathering_bed", () -> BlockEntityType.Builder
                    .of(WeatheringBedBlockEntity::new, WEATHERING_BED.get()).build(null));

    // ---- recipes
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<BrassPackRecipe>> BRASS_PACK =
            TRTRRecipes.SERIALIZERS.register("brass_pack", () -> new SimpleCraftingRecipeSerializer<>(BrassPackRecipe::new));

    public static void init(IEventBus modBus) {
        LeadSilverSubstances.all();
        Toxicity.register(modBus);

        Crucible.setReactions(LeadSmelting.crucibleRegistry(Crucible.reactions()));
        for (var metal : new com.trtr.chem.Substance[] {LEAD, SILVER, ZINC, BETA_BRASS}) {
            Crucible.registerMetalPhase(metal);
        }
        // The liquidus hook is a single slot: take it after every module has had its turn at it.
        modBus.addListener(FMLCommonSetupEvent.class, event -> event.enqueueWork(() -> Crucible.setLiquidus(LeadAlloys::liquidus)));

        Compositions.registerDefault(LeadSilverModule::defaultComposition);
        CrucibleFurnaceBlockEntity.registerChargeable(LeadSilverModule::chargeable);
        CrucibleFurnaceBlockEntity.registerCastResult((shape, poured) ->
                shape == TRTRItems.CastShape.INGOT ? Castings.ingot(poured) : null);

        KilnRecipes.register(new Roast());
        KilnRecipes.register(new BoneAsh());
        KilnRecipes.register(new LeadCalcining());
        KilnRecipes.register(CementationCrucibleItem.KILN_RULE);
        KilnRecipes.registerFiredListener(Fumes::kilnFired);
    }

    /** 能从炉口装进坩埚的本模块物品；矿块要含铅、银才收，别的矿仍旧先敲碎。 */
    private static boolean chargeable(ItemStack stack) {
        if (stack.is(LEAD_INGOT.get()) || stack.is(CRUDE_LEAD.get()) || stack.is(SOLDER.get())
                || stack.is(LIQUATION_CAKE.get()) || stack.is(SILVER_BUTTON.get()) || stack.is(SILVER_INGOT.get())
                || stack.is(ZINC_INGOT.get()) || stack.is(BRASS_INGOT.get()) || stack.is(SPENT_CUPEL.get())
                || stack.is(LITHARGE_ITEM.get()) || stack.is(BRASS_FITTING.get())) {
            return true;
        }
        if (stack.is(GeologyModule.ORE_CHUNK.get())) {
            Mixture ore = Compositions.of(stack);
            return ore.contains(GALENA) || ore.contains(LITHARGE) || ore.contains(SILVER);
        }
        return false;
    }

    private static Mixture of(com.trtr.chem.Substance substance, double mol) {
        return Mixture.of(Heat.AMBIENT_K, substance, mol);
    }

    public static Mixture boneAsh(double portions) {
        return of(TRICALCIUM_PHOSPHATE, portions).plus(TRTRSubstances.CALCIUM_CARBONATE, 0.3 * portions);
    }

    /** 渗锌到顶的黄铜锭：10 mol 物质里锌占原子数的 28%。 */
    public static Mixture defaultBrass() {
        double zinc = Compositions.INGOT_MOL * 28.0 / 72.0;
        return of(TRTRSubstances.COPPER, Compositions.INGOT_MOL - zinc).plus(BETA_BRASS, zinc);
    }

    private static Mixture defaultComposition(ItemStack stack) {
        if (stack.is(LEAD_INGOT.get())) return of(LEAD, Compositions.INGOT_MOL);
        if (stack.is(LEAD_SHEET.get())) return of(LEAD, 2 * Compositions.INGOT_MOL);
        if (stack.is(CRUDE_LEAD.get())) return of(LEAD, Compositions.INGOT_MOL).plus(SILVER, 0.025);
        if (stack.is(SOLDER.get())) return of(LEAD, 4).plus(TRTRSubstances.TIN, 6);
        if (stack.is(SILVER_INGOT.get())) return of(SILVER, Compositions.INGOT_MOL);
        if (stack.is(ZINC_INGOT.get())) return of(ZINC, Compositions.INGOT_MOL);
        if (stack.is(BRASS_INGOT.get())) return defaultBrass();
        if (stack.is(BONE_ASH.get())) return boneAsh(1);
        if (stack.is(LITHARGE_ITEM.get())) return of(LITHARGE, LITHARGE_MOL);
        if (stack.is(BRASS_FITTING.get())) return defaultBrass().scaled(0.5);
        if (stack.is(CUPEL.get())) return boneAsh(BONE_ASH_PER_CUPEL);
        if (stack.is(MERCURY_FLASK.get())) return of(MERCURY, MERCURY_FLASK_MOL);
        if (stack.is(SULFUR.get())) return of(SULFUR_SUBSTANCE, SULFUR_MOL);
        if (stack.is(GREEN_VITRIOL.get())) return of(FERROUS_SULFATE, Weathering.VITRIOL_MOL);
        return null;
    }

    private static final com.trtr.chem.Substance SULFUR_SUBSTANCE = LeadSilverSubstances.SULFUR;

    public static boolean isOreItem(ItemStack stack) {
        return stack.is(GeologyModule.ORE_CHUNK.get()) || stack.is(TRTRItems.CRUSHED_ORE.get())
                || stack.is(TRTRItems.ORE_CONCENTRATE.get());
    }

    /** 炉甘石、朱砂、方铅矿、闪锌矿的矿块、碎矿、精矿进窑焙烧。含新硫化物的碎矿仍由选矿模块的规则先接。 */
    private static final class Roast implements KilnRecipes.Rule {
        @Override
        public boolean accepts(ItemStack stack) {
            return isOreItem(stack) && LeadSmelting.roastable(Compositions.of(stack));
        }

        @Override
        public ItemStack result(ItemStack stack, double temperatureK) {
            Mixture before = Compositions.of(stack);
            Mixture after = LeadSmelting.roast(before, temperatureK).solids();
            if (KilnRules.sameComposition(before, after)) {
                return null;
            }
            ItemStack fired = stack.copy();
            fired.set(TRTRComponents.COMPOSITION.get(), Composition.of(after));
            return fired;
        }
    }

    /** 骨头入窑 900 K 烧成骨灰。 */
    private static final class BoneAsh implements KilnRecipes.Rule {
        @Override
        public boolean accepts(ItemStack stack) {
            return stack.is(Items.BONE);
        }

        @Override
        public ItemStack result(ItemStack stack, double temperatureK) {
            return temperatureK >= BONE_ASH_K ? new ItemStack(BONE_ASH.get(), stack.getCount()) : null;
        }
    }

    /** 铅锭在窑里敞着烧成密陀僧（016 cupellation：2Pb + O2 → 2PbO，≥ 1170 K）：一锭 10 mol 出 7 份 1.35 mol 的。 */
    private static final class LeadCalcining implements KilnRecipes.Rule {
        @Override
        public boolean accepts(ItemStack stack) {
            return stack.is(LEAD_INGOT.get()) && stack.getCount() * LITHARGE_PER_INGOT <= 64;
        }

        @Override
        public ItemStack result(ItemStack stack, double temperatureK) {
            return temperatureK >= com.trtr.process.Cupellation.MIN_K
                    ? new ItemStack(LITHARGE_ITEM.get(), stack.getCount() * LITHARGE_PER_INGOT) : null;
        }
    }

    public static final int LITHARGE_PER_INGOT = (int) Math.floor(Compositions.INGOT_MOL / LITHARGE_MOL);

    public static String id(String path) {
        return TRTR.MODID + ":" + path;
    }

    private LeadSilverModule() {}
}
