package com.trtr.chemworks;

import java.util.Set;
import java.util.function.Supplier;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.component.Compositions;
import com.trtr.life.LifeModule;
import com.trtr.life.Quern;
import com.trtr.module.Module;
import com.trtr.power.MachineBlock;
import com.trtr.power.PowerRecipes;
import com.trtr.process.CementRules;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * M4b 模块（docs/014 M4b）：水泥与混凝土（process.CementRules），硝田与硝石（process.NitreRules），
 * 硫酸的钟罩、铅室、接触法（process.AcidRules），盐酸与芒硝、硝酸、纯碱两条路线、苛化、漂白、
 * 化肥（process.SodaRules 与 chem.ChemWorksReactions）。溶液设备复用流体模块的容器。
 */
@Module
public final class ChemWorksModule {
    // ---- 物品
    /** 配好未磨的水泥生料；磨盘磨成生料粉才能进窑。 */
    public static final DeferredItem<Item> CEMENT_RAW_MIX = TRTRItems.ITEMS.registerItem("cement_raw_mix", Item::new);
    public static final DeferredItem<Item> CEMENT_RAW_MEAL = TRTRItems.ITEMS.registerItem("cement_raw_meal", Item::new);
    /** 熟料：带成分组件。 */
    public static final DeferredItem<Item> CEMENT_CLINKER = TRTRItems.ITEMS.registerItem("cement_clinker", Item::new);
    public static final DeferredItem<Item> GROUND_CLINKER = TRTRItems.ITEMS.registerItem("ground_clinker", Item::new);
    public static final DeferredItem<Item> CEMENT = TRTRItems.ITEMS.registerItem("cement", Item::new);
    public static final DeferredItem<Item> REINFORCING_BAR = TRTRItems.ITEMS.registerItem("reinforcing_bar", Item::new);

    // ---- M4b 酸与碱的物品
    /** 硝土：硝田的产物，淋洗出硝酸钙。 */
    public static final DeferredItem<Item> NITRE_DIRT = TRTRItems.ITEMS.registerItem("nitre_dirt", Item::new);
    /** 硝石：1 mol KNO3。 */
    public static final DeferredItem<Item> SALTPETER = TRTRItems.ITEMS.registerItem("saltpeter", Item::new);
    /** 芒硝（盐饼）：2 mol Na2SO4。 */
    public static final DeferredItem<Item> SALT_CAKE = TRTRItems.ITEMS.registerItem("salt_cake", Item::new);
    /** 黑灰料：芒硝 + 石灰石 + 煤粉，进窑 ≥1150 K。 */
    public static final DeferredItem<Item> BLACK_ASH_CHARGE = TRTRItems.ITEMS.registerItem("black_ash_charge", Item::new);
    /** 黑灰：纯碱与硫化钙的烧结块，浸取分开。 */
    public static final DeferredItem<Item> BLACK_ASH = TRTRItems.ITEMS.registerItem("black_ash", Item::new);
    public static final DeferredItem<Item> SODA_ASH = TRTRItems.ITEMS.registerItem("soda_ash", Item::new);
    public static final DeferredItem<Item> CAUSTIC_SODA = TRTRItems.ITEMS.registerItem("caustic_soda", Item::new);
    public static final DeferredItem<Item> BLEACHING_POWDER = TRTRItems.ITEMS.registerItem("bleaching_powder", Item::new);
    /** 铂网：接触法催化剂；通过的砷记在成分组件里，失活不可恢复。 */
    public static final DeferredItem<Item> PLATINUM_NET = TRTRItems.ITEMS.registerItem("platinum_net", Item::new,
            new Item.Properties().stacksTo(16));
    /** 钒触媒：V2O5，耐砷，活性 70%。 */
    public static final DeferredItem<Item> VANADIUM_CATALYST = TRTRItems.ITEMS.registerItem("vanadium_catalyst", Item::new,
            new Item.Properties().stacksTo(16));
    /** 钒渣：转炉吹含钒铁水倒出的渣，成分跟着这一炉。 */
    public static final DeferredItem<Item> VANADIUM_SLAG = TRTRItems.ITEMS.registerItem("vanadium_slag", Item::new);
    public static final DeferredItem<Item> GROUND_VANADIUM_SLAG = TRTRItems.ITEMS.registerItem("ground_vanadium_slag", Item::new);
    /** 提钒料：钒渣粉 + 纯碱，进窑 ≥1000 K。 */
    public static final DeferredItem<Item> VANADIUM_CHARGE = TRTRItems.ITEMS.registerItem("vanadium_charge", Item::new);
    /** 钒渣熟料：偏钒酸钠和铁红，水浸分开。 */
    public static final DeferredItem<Item> ROASTED_VANADIUM_SLAG = TRTRItems.ITEMS.registerItem("roasted_vanadium_slag", Item::new);

    // ---- 方块
    public static final DeferredBlock<MachineBlock> CEMENT_KILN = block("cement_kiln", () -> new CementKilnBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F).sound(SoundType.METAL).noOcclusion().forceSolidOn()));
    public static final DeferredBlock<Block> FORMWORK = block("formwork", () -> new Block(
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.8F).sound(SoundType.WOOD).ignitedByLava()));
    public static final DeferredBlock<FreshConcreteBlock> FRESH_CONCRETE = block("fresh_concrete",
            () -> new FreshConcreteBlock(fresh(), () -> ChemWorksModule.CAST_CONCRETE.get()));
    public static final DeferredBlock<FreshConcreteBlock> FRESH_REINFORCED_CONCRETE = block("fresh_reinforced_concrete",
            () -> new FreshConcreteBlock(fresh(), () -> ChemWorksModule.REINFORCED_CONCRETE.get()));
    public static final DeferredBlock<CastConcreteBlock> CAST_CONCRETE = block("cast_concrete",
            () -> new CastConcreteBlock(cast(3.0F, 9.0F), false));
    public static final DeferredBlock<CastConcreteBlock> REINFORCED_CONCRETE = block("reinforced_concrete",
            () -> new CastConcreteBlock(cast(5.0F, 20.0F), true));

    // ---- M4b 酸与碱的设备
    public static final DeferredBlock<DeviceBlock> NITRE_BED = block("nitre_bed", () -> new LookBlocks.NitreBed(
            BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).strength(0.8F).sound(SoundType.ROOTED_DIRT).noOcclusion(),
            () -> ChemWorksModule.NITRE_BED_ENTITY.get(), DeviceShapes.NITRE_BED));
    public static final DeferredBlock<DeviceBlock> BELL_JAR = block("bell_jar", () -> new DeviceBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.NONE).strength(0.5F).sound(SoundType.GLASS).noOcclusion(),
            () -> ChemWorksModule.BELL_JAR_ENTITY.get(), DeviceShapes.BELL_JAR));
    public static final DeferredBlock<com.trtr.lime.FurnaceCoreBlock> SULFUR_BURNER = block("sulfur_burner",
            () -> new SulfurBurnerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED)
                    .strength(2.0F).sound(SoundType.STONE).noOcclusion()
                    .lightLevel(state -> state.getValue(com.trtr.lime.FurnaceCoreBlock.LIT) ? 13 : 0),
                    () -> ChemWorksModule.SULFUR_BURNER_ENTITY.get()));
    public static final DeferredBlock<DeviceBlock> LEAD_CHAMBER = block("lead_chamber", () -> new FacingDeviceBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.0F).sound(SoundType.METAL).noOcclusion(),
            () -> ChemWorksModule.LEAD_CHAMBER_ENTITY.get(), DeviceShapes.LEAD_CHAMBER));
    /** 格洛弗塔：热炉气把 NOx 吹回铅室并浓缩酸；与盖吕萨克塔一起把硝耗降到 0.01。 */
    public static final DeferredBlock<Block> GLOVER_TOWER = block("glover_tower", () -> new RecoveryTowerBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.0F).sound(SoundType.METAL).noOcclusion(),
            DeviceShapes.GLOVER_TOWER));
    /** 盖吕萨克塔：浓酸吸收尾气里的 NOx。 */
    public static final DeferredBlock<Block> GAY_LUSSAC_TOWER = block("gay_lussac_tower", () -> new RecoveryTowerBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.0F).sound(SoundType.METAL).noOcclusion(),
            DeviceShapes.GAY_LUSSAC_TOWER));
    public static final DeferredBlock<DeviceBlock> CONTACT_CONVERTER = block("contact_converter", () -> new LookBlocks.Converter(
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5F).sound(SoundType.METAL).noOcclusion(),
            () -> ChemWorksModule.CONTACT_CONVERTER_ENTITY.get(), DeviceShapes.CONTACT_CONVERTER));
    public static final DeferredBlock<DeviceBlock> CARBONATING_TOWER = block("carbonating_tower", () -> new FacingDeviceBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_ORANGE).strength(1.5F).sound(SoundType.STONE).noOcclusion(),
            () -> ChemWorksModule.CARBONATING_TOWER_ENTITY.get(), DeviceShapes.CARBONATING_TOWER));
    public static final DeferredBlock<DeviceBlock> BLEACH_CHAMBER = block("bleach_chamber", () -> new FacingDeviceBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.0F).sound(SoundType.METAL).noOcclusion(),
            () -> ChemWorksModule.BLEACH_CHAMBER_ENTITY.get(), DeviceShapes.BLEACH_CHAMBER));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<NitreBedBlockEntity>> NITRE_BED_ENTITY =
            TRTRBlockEntities.TYPES.register("nitre_bed", () -> BlockEntityType.Builder
                    .of(NitreBedBlockEntity::new, NITRE_BED.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BellJarBlockEntity>> BELL_JAR_ENTITY =
            TRTRBlockEntities.TYPES.register("bell_jar", () -> BlockEntityType.Builder
                    .of(BellJarBlockEntity::new, BELL_JAR.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SulfurBurnerBlockEntity>> SULFUR_BURNER_ENTITY =
            TRTRBlockEntities.TYPES.register("sulfur_burner", () -> BlockEntityType.Builder
                    .of(SulfurBurnerBlockEntity::new, SULFUR_BURNER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LeadChamberBlockEntity>> LEAD_CHAMBER_ENTITY =
            TRTRBlockEntities.TYPES.register("lead_chamber", () -> BlockEntityType.Builder
                    .of(LeadChamberBlockEntity::new, LEAD_CHAMBER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ContactConverterBlockEntity>> CONTACT_CONVERTER_ENTITY =
            TRTRBlockEntities.TYPES.register("contact_converter", () -> BlockEntityType.Builder
                    .of(ContactConverterBlockEntity::new, CONTACT_CONVERTER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CarbonatingTowerBlockEntity>> CARBONATING_TOWER_ENTITY =
            TRTRBlockEntities.TYPES.register("carbonating_tower", () -> BlockEntityType.Builder
                    .of(CarbonatingTowerBlockEntity::new, CARBONATING_TOWER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BleachChamberBlockEntity>> BLEACH_CHAMBER_ENTITY =
            TRTRBlockEntities.TYPES.register("bleach_chamber", () -> BlockEntityType.Builder
                    .of(BleachChamberBlockEntity::new, BLEACH_CHAMBER.get()).build(null));

    public static final DeferredHolder<net.minecraft.world.item.crafting.RecipeSerializer<?>,
            net.minecraft.world.item.crafting.RecipeSerializer<CrystalsRecipe>> CHEM_CRYSTALS =
            com.trtr.TRTRRecipes.SERIALIZERS.register("chem_crystals",
                    () -> new net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<>(CrystalsRecipe::new));
    public static final DeferredHolder<net.minecraft.world.item.crafting.RecipeSerializer<?>,
            net.minecraft.world.item.crafting.RecipeSerializer<AssayReagentRecipe>> ASSAY_MIXING =
            com.trtr.TRTRRecipes.SERIALIZERS.register("assay_mixing",
                    () -> new net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<>(AssayReagentRecipe::new));

    public static final DeferredHolder<net.minecraft.world.item.crafting.RecipeSerializer<?>,
            net.minecraft.world.item.crafting.RecipeSerializer<VanadiumChargeRecipe>> VANADIUM_CHARGE_MIXING =
            com.trtr.TRTRRecipes.SERIALIZERS.register("vanadium_charge_mixing",
                    () -> new net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<>(VanadiumChargeRecipe::new));
    public static final DeferredHolder<net.minecraft.world.item.crafting.RecipeSerializer<?>,
            net.minecraft.world.item.crafting.RecipeSerializer<VanadiumCatalystRecipe>> VANADIUM_CATALYST_MIXING =
            com.trtr.TRTRRecipes.SERIALIZERS.register("vanadium_catalyst_mixing",
                    () -> new net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<>(VanadiumCatalystRecipe::new));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CementKilnBlockEntity>> CEMENT_KILN_ENTITY =
            TRTRBlockEntities.TYPES.register("cement_kiln", () -> BlockEntityType.Builder
                    .of(CementKilnBlockEntity::new, CEMENT_KILN.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FreshConcreteBlockEntity>> FRESH_CONCRETE_ENTITY =
            TRTRBlockEntities.TYPES.register("fresh_concrete", () -> BlockEntityType.Builder
                    .of(FreshConcreteBlockEntity::new, FRESH_CONCRETE.get(), FRESH_REINFORCED_CONCRETE.get()).build(null));

    /** 一块石膏岩磨出的石膏粉。 */
    public static final int GYPSUM_PER_ROCK = 10;

    /** 有一行用法提示的物品（tooltip.trtr.&lt;id&gt;）。 */
    private static final Set<String> HINTS = Set.of("cement_raw_mix", "cement_raw_meal", "cement_clinker", "ground_clinker",
            "cement_kiln", "formwork", "fresh_concrete", "fresh_reinforced_concrete", "cast_concrete", "reinforced_concrete",
            "nitre_dirt", "saltpeter", "salt_cake", "black_ash_charge", "black_ash", "soda_ash", "caustic_soda",
            "bleaching_powder", "platinum_net", "vanadium_catalyst", "vanadium_slag",
            "ground_vanadium_slag", "vanadium_charge", "roasted_vanadium_slag", "nitre_bed", "bell_jar",
            "sulfur_burner", "lead_chamber", "glover_tower", "gay_lussac_tower", "contact_converter",
            "carbonating_tower", "bleach_chamber");

    private static BlockBehaviour.Properties fresh() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(0.6F).sound(SoundType.MUD);
    }

    private static BlockBehaviour.Properties cast(float strength, float resistance) {
        return BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(strength, resistance).sound(SoundType.STONE);
    }

    private static <B extends Block> DeferredBlock<B> block(String name, Supplier<B> supplier) {
        DeferredBlock<B> block = TRTRBlocks.BLOCKS.register(name, supplier);
        TRTRItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    private static boolean isGypsumRock(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(GYPSUM_ROCK);
    }

    private static final ResourceLocation GYPSUM_ROCK = ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "gypsum_rock");

    /** M4b 物品的默认成分。 */
    private static com.trtr.chem.Mixture chemComposition(ItemStack stack) {
        if (stack.is(NITRE_DIRT.get())) return com.trtr.process.NitreRules.nitreDirt();
        if (stack.is(SALTPETER.get())) return of(com.trtr.chem.FluidSubstances.POTASSIUM_NITRATE, com.trtr.process.NitreRules.SALTPETER_MOL);
        if (stack.is(SALT_CAKE.get())) return of(com.trtr.chem.FluidSubstances.SODIUM_SULFATE, com.trtr.process.SodaRules.SALT_CAKE_MOL);
        if (stack.is(BLACK_ASH_CHARGE.get())) return com.trtr.process.SodaRules.blackAshCharge();
        if (stack.is(BLACK_ASH.get())) return com.trtr.process.SodaRules.blackAsh();
        if (stack.is(SODA_ASH.get())) return of(com.trtr.chem.FluidSubstances.SODIUM_CARBONATE, com.trtr.process.SodaRules.SODA_MOL);
        if (stack.is(CAUSTIC_SODA.get())) return of(com.trtr.chem.FluidSubstances.SODIUM_HYDROXIDE, com.trtr.process.SodaRules.CAUSTIC_MOL);
        if (stack.is(BLEACHING_POWDER.get())) return of(com.trtr.chem.ChemWorksSubstances.CALCIUM_HYPOCHLORITE, com.trtr.process.SodaRules.BLEACH_MOL)
                .plus(com.trtr.chem.FluidSubstances.CALCIUM_CHLORIDE, com.trtr.process.SodaRules.BLEACH_MOL);
        if (stack.is(PLATINUM_NET.get())) return of(com.trtr.chem.ChemWorksSubstances.PLATINUM, 0.1);
        if (stack.is(VANADIUM_CATALYST.get())) return of(com.trtr.chem.ChemWorksSubstances.VANADIUM_PENTOXIDE, com.trtr.process.VanadiumRules.CATALYST_MOL);
        // 生活模块的盐还没有成分：本模块补登，设备才认得它是 NaCl。
        if (stack.is(LifeModule.SALT.get())) return of(com.trtr.chem.FluidSubstances.SODIUM_CHLORIDE, com.trtr.process.SodaRules.SALT_MOL);
        return null;
    }

    private static com.trtr.chem.Mixture of(com.trtr.chem.Substance substance, double mol) {
        return com.trtr.chem.Mixture.of(com.trtr.chem.Heat.AMBIENT_K, substance, mol);
    }

    /** 陶窑：盐饼料与小苏打这类晶体在窑温下按 SodaRules 的干法表转变。 */
    private static final class CrystalsFiring implements com.trtr.crafting.KilnRecipes.Rule {
        @Override
        public boolean accepts(ItemStack stack) {
            if (!stack.is(com.trtr.fluid.FluidModule.CRYSTALS.get())) {
                return false;
            }
            com.trtr.chem.Mixture before = Compositions.of(stack);
            return !com.trtr.process.KilnRules.sameComposition(before, com.trtr.process.SodaRules.kilnFire(before, 1500));
        }

        @Override
        public ItemStack result(ItemStack stack, double temperatureK) {
            com.trtr.chem.Mixture before = Compositions.of(stack);
            com.trtr.chem.Mixture after = com.trtr.process.SodaRules.kilnFire(before, temperatureK);
            if (com.trtr.process.KilnRules.sameComposition(before, after)) {
                return null;
            }
            ItemStack fired = com.trtr.fluid.FluidItems.crystals(after);
            fired.setCount(stack.getCount());
            return fired;
        }
    }

    /** 陶窑：黑灰料 ≥1150 K 烧成黑灰。 */
    private static final class BlackAshFiring implements com.trtr.crafting.KilnRecipes.Rule {
        @Override
        public boolean accepts(ItemStack stack) {
            return stack.is(BLACK_ASH_CHARGE.get());
        }

        @Override
        public ItemStack result(ItemStack stack, double temperatureK) {
            com.trtr.chem.Mixture after = com.trtr.process.SodaRules.kilnFire(Compositions.of(stack), temperatureK);
            return after.contains(com.trtr.chem.FluidSubstances.SODIUM_CARBONATE)
                    ? new ItemStack(BLACK_ASH.get(), stack.getCount()) : null;
        }
    }

    /** 陶窑：提钒料 ≥1000 K 焙成熟料，成分跟着走。 */
    private static final class VanadiumRoasting implements com.trtr.crafting.KilnRecipes.Rule {
        @Override
        public boolean accepts(ItemStack stack) {
            return stack.is(VANADIUM_CHARGE.get());
        }

        @Override
        public ItemStack result(ItemStack stack, double temperatureK) {
            com.trtr.chem.Mixture after = com.trtr.process.VanadiumRules.roast(Compositions.of(stack), temperatureK);
            if (!after.contains(com.trtr.chem.ChemWorksSubstances.SODIUM_METAVANADATE)) {
                return null;
            }
            return Compositions.with(ROASTED_VANADIUM_SLAG.get(), after).copyWithCount(stack.getCount());
        }
    }

    /** 陶窑也能煅烧石灰石（lime_calcination 的发生地之一）；为索尔维提供可收集的 CO2。 */
    private static final class LimestoneFiring implements com.trtr.crafting.KilnRecipes.Rule {
        @Override
        public boolean accepts(ItemStack stack) {
            return com.trtr.lime.LimeModule.stoneOf(stack) != null;
        }

        @Override
        public ItemStack result(ItemStack stack, double temperatureK) {
            return com.trtr.lime.KilnHearthBlockEntity.result(stack, temperatureK);
        }
    }

    /** 窑里一格转变那一刻排出的气体（盐饼的 HCl、小苏打和石灰石的 CO2），沿气路走。 */
    private static void kilnFired(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos,
            ItemStack before, ItemStack after) {
        if (!(level instanceof net.minecraft.server.level.ServerLevel server)) {
            return;
        }
        com.trtr.chem.Mixture gases;
        if (before.is(com.trtr.fluid.FluidModule.CRYSTALS.get()) || before.is(BLACK_ASH_CHARGE.get())) {
            gases = com.trtr.process.SodaRules.kilnGases(Compositions.of(before), 1500).scaled(before.getCount());
        } else if (before.is(VANADIUM_CHARGE.get())) {
            gases = com.trtr.process.VanadiumRules.roastGases(Compositions.of(before), com.trtr.process.VanadiumRules.ROAST_K)
                    .scaled(before.getCount());
        } else if (com.trtr.lime.LimeModule.stoneOf(before) != null) {
            double carbonate = Compositions.of(before).amountOf(com.trtr.chem.TRTRSubstances.CALCIUM_CARBONATE)
                    - Compositions.of(after).amountOf(com.trtr.chem.TRTRSubstances.CALCIUM_CARBONATE);
            gases = com.trtr.chem.Mixture.of(com.trtr.chem.Heat.AMBIENT_K,
                    com.trtr.chem.TRTRSubstances.CARBON_DIOXIDE, Math.max(0, carbonate) * before.getCount());
        } else {
            return;
        }
        if (!gases.isEmpty()) {
            com.trtr.fluid.Atmosphere.release(server, pos, gases);
        }
    }

    public static void init(IEventBus modBus) {
        CementRules.all();
        com.trtr.chem.ChemWorksSubstances.all();
        com.trtr.chem.ChemWorksReactions.appendAqueous();
        com.trtr.knowledge.Notebook.registerReactions(com.trtr.chem.ChemWorksReactions.all());
        Compositions.registerDefault(ChemWorksModule::chemComposition);
        com.trtr.crafting.KilnRecipes.register(new CrystalsFiring());
        com.trtr.crafting.KilnRecipes.register(new BlackAshFiring());
        com.trtr.crafting.KilnRecipes.register(new VanadiumRoasting());
        com.trtr.crafting.KilnRecipes.register(new LimestoneFiring());
        com.trtr.crafting.KilnRecipes.registerFiredListener(ChemWorksModule::kilnFired);
        registerEconomy();
        Compositions.registerDefault(stack -> stack.is(CEMENT_RAW_MIX.get()) || stack.is(CEMENT_RAW_MEAL.get())
                ? CementRules.rawMix() : null);
        PowerRecipes.registerMilling(stack -> stack.is(CEMENT_RAW_MIX.get()) ? new ItemStack(CEMENT_RAW_MEAL.get()) : null);
        PowerRecipes.registerMilling(stack -> stack.is(CEMENT_CLINKER.get()) ? new ItemStack(GROUND_CLINKER.get()) : null);
        PowerRecipes.registerMilling(stack -> stack.is(VANADIUM_SLAG.get())
                ? Compositions.with(GROUND_VANADIUM_SLAG.get(), Compositions.of(stack)) : null);
        PowerRecipes.registerMilling(stack -> isGypsumRock(stack)
                ? new ItemStack(LifeModule.GYPSUM_POWDER.get(), GYPSUM_PER_ROCK) : null);
        Quern.register(() -> BuiltInRegistries.ITEM.get(GYPSUM_ROCK),
                () -> new ItemStack(LifeModule.GYPSUM_POWDER.get(), GYPSUM_PER_ROCK));
        modBus.addListener(RegisterCapabilitiesEvent.class, event -> event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK, CEMENT_KILN_ENTITY.get(), (entity, side) -> entity));
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, event -> {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
            if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
                event.getToolTip().add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
            }
        });
    }

    /** 价值路线与行商货物（docs/021；settler 模块的扩展点）。 */
    private static void registerEconomy() {
        java.util.Map<String, Double> none = java.util.Map.of();
        com.trtr.process.Economy.registerRoute(com.trtr.process.Economy.Route.of("chemworks/saltpeter",
                "trtr:saltpeter", 4, java.util.Map.of("trtr:manure", 2.0, "trtr:wood_ash", 2.0), 6, none, 4));
        com.trtr.process.Economy.registerRoute(com.trtr.process.Economy.Route.of("chemworks/black_powder",
                "trtr:black_powder", 8, java.util.Map.of("trtr:saltpeter", 6.0, "trtr:sulfur", 1.0,
                        "trtr:charcoal_powder", 1.0), 1, none, 4));
        com.trtr.process.Economy.registerRoute(com.trtr.process.Economy.Route.of("chemworks/salt_cake",
                "trtr:salt_cake", 1, java.util.Map.of("trtr:salt", 2.0, "trtr:sulfur", 1.0), 1,
                java.util.Map.of("minecraft:charcoal", 0.5), 7));
        com.trtr.process.Economy.registerRoute(com.trtr.process.Economy.Route.of("chemworks/soda_ash",
                "trtr:soda_ash", 2, java.util.Map.of("trtr:salt_cake", 1.0, "trtr:limestone", 0.25,
                        "minecraft:charcoal", 0.5), 1, java.util.Map.of("minecraft:charcoal", 1.0), 7));
        com.trtr.process.Economy.registerRoute(com.trtr.process.Economy.Route.of("chemworks/caustic_soda",
                "trtr:caustic_soda", 1, java.util.Map.of("trtr:soda_ash", 1.0, "trtr:slaked_lime", 0.1), 1,
                java.util.Map.of("minecraft:charcoal", 0.5), 7));
        com.trtr.process.Economy.registerRoute(com.trtr.process.Economy.Route.of("chemworks/bleaching_powder",
                "trtr:bleaching_powder", 9, java.util.Map.of("trtr:slaked_lime", 1.0, "trtr:salt", 4.0), 2,
                java.util.Map.of("minecraft:charcoal", 1.0), 7));
        com.trtr.settler.TraderGoods.register("trtr:platinum_net", 7, 1, 3.0);
        com.trtr.settler.TraderGoods.register("trtr:vanadium_catalyst", 7, 2, 2.0);
        com.trtr.settler.TraderGoods.register("trtr:saltpeter", 4, 16, com.trtr.process.TradeRules.DEFAULT_FREIGHT);
    }

    private ChemWorksModule() {}
}
