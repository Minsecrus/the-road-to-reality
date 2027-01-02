package com.trtr.ironworks;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.TRTRRecipes;
import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.Workpieces;
import com.trtr.lime.FurnaceCoreBlock;
import com.trtr.module.Module;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.power.MachineBlock;
import com.trtr.ordnance.OrdnanceModule;
import com.trtr.process.Carburising.Profile;
import com.trtr.process.CastIron;
import com.trtr.process.CastForm;
import com.trtr.process.Coking;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.MachineTools;
import com.trtr.process.SlagChemistry;
import com.trtr.process.SteamRules;
import com.trtr.process.Steelmaking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * M4a 铁水与蒸汽（docs/014）：焦炭、鼓风炉、铸铁、炼钢、轧制、蒸汽、机床。
 * 规则在 com.trtr.process（Coking、BlastFurnaceRules、CastIron、Steelmaking、Rolling、SteamRules、MachineTools），
 * 物质和反应在 com.trtr.chem.IronworksChemistry。炼出的钢是锻造模块的铁条物品，带成分和含碳分布。
 */
@Module
public final class IronworksModule {
    // ---- properties
    private static BlockBehaviour.Properties stone(MapColor color, float strength) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(strength, 6.0F).sound(SoundType.STONE);
    }

    private static BlockBehaviour.Properties furnace(MapColor color) {
        return stone(color, 2.5F).noOcclusion().lightLevel(com.trtr.block.FireGlow::light);
    }

    private static BlockBehaviour.Properties iron() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5F, 6.0F).sound(SoundType.METAL)
                .noOcclusion().forceSolidOn();
    }

    private static BlockBehaviour.Properties wood() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5F).sound(SoundType.WOOD)
                .noOcclusion().forceSolidOn();
    }

    private static <B extends Block> DeferredBlock<B> block(String name, Supplier<B> supplier) {
        DeferredBlock<B> block = TRTRBlocks.BLOCKS.register(name, supplier);
        TRTRItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    @SafeVarargs
    private static <E extends BlockEntity> DeferredHolder<BlockEntityType<?>, BlockEntityType<E>> entity(String name,
            BlockEntityType.BlockEntitySupplier<E> factory, Supplier<? extends Block>... blocks) {
        return TRTRBlockEntities.TYPES.register(name, () -> {
            Block[] valid = new Block[blocks.length];
            for (int i = 0; i < blocks.length; i++) valid[i] = blocks[i].get();
            return BlockEntityType.Builder.of(factory, valid).build(null);
        });
    }

    private static DeferredItem<Item> item(String name) {
        return TRTRItems.ITEMS.registerItem(name, Item::new);
    }

    // ---- coke
    public static final DeferredItem<Item> COKE = item("coke");
    /** 煤沥青：副产焦炉的焦油在容器里沉底，空手刮出来。碳阳极、电极的黏结剂（标签 trtr:materials/pitch）。 */
    public static final DeferredItem<Item> COAL_TAR_PITCH = item("coal_tar_pitch");
    /** 一块煤沥青的物质的量。coal_tar 改以 C18H12 记（docs/038）后减半，一炉焦的沥青块数大致不变。 */
    public static final double PITCH_TAR_MOL = 0.5;
    public static final DeferredBlock<CoalHeapBlock> COAL_HEAP = block("coal_heap",
            () -> new CoalHeapBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(1.0F)
                    .sound(SoundType.GRAVEL).noOcclusion().lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 7 : 0)));
    public static final DeferredBlock<Block> COKED_HEAP = TRTRBlocks.BLOCKS.register("coked_heap",
            () -> new CokedHeapBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(1.0F).sound(SoundType.GRAVEL)
                    .noOcclusion()));
    public static final DeferredItem<net.minecraft.world.item.BlockItem> COKED_HEAP_ITEM =
            TRTRItems.ITEMS.registerSimpleBlockItem(COKED_HEAP);
    public static final DeferredBlock<FurnaceCoreBlock> BEEHIVE_OVEN = block("beehive_oven",
            () -> new LookBlocks.CokeOven(furnace(MapColor.COLOR_RED), Outlines.BEEHIVE_OVEN));
    public static final DeferredBlock<FurnaceCoreBlock> BYPRODUCT_OVEN = block("byproduct_oven",
            () -> new LookBlocks.CokeOven(furnace(MapColor.TERRACOTTA_YELLOW), Outlines.BYPRODUCT_OVEN));

    // ---- refractories
    public static final DeferredItem<Item> RAW_SILICA_BRICK = item("raw_silica_brick");
    public static final DeferredItem<Item> SILICA_BRICK = item("silica_brick");
    public static final DeferredItem<Item> RAW_DOLOMITE_BRICK = item("raw_dolomite_brick");
    public static final DeferredItem<Item> DOLOMITE_BRICK = item("dolomite_brick");
    /** 硅砖：2000 K，强酸性。 */
    public static final DeferredBlock<Block> SILICA_BRICKS = block("silica_bricks", () -> new Block(stone(MapColor.QUARTZ, 3.0F)));
    /** 白云石砖：2100 K，碱性。 */
    public static final DeferredBlock<Block> DOLOMITE_BRICKS =
            block("dolomite_bricks", () -> new Block(stone(MapColor.TERRACOTTA_WHITE, 3.0F)));

    // ---- blast furnace
    /** 生铁就是块炼炉模块的生铁块（每块 10 mol 铁）；鼓风炉出的带成分组件。 */
    public static final DeferredItem<Item> PIG_IRON_ITEM = com.trtr.bloomery.BloomeryModule.PIG_IRON;
    public static final DeferredItem<Item> SPIEGELEISEN = item("spiegeleisen");
    public static final DeferredItem<Item> BLAST_FURNACE_SLAG = item("blast_furnace_slag");
    public static final DeferredBlock<FurnaceCoreBlock> BLAST_FURNACE_HEARTH = block("blast_furnace_hearth",
            () -> new FurnaceCoreBlock(furnace(MapColor.TERRACOTTA_YELLOW), Outlines.BLAST_FURNACE_HEARTH,
                    () -> IronworksModule.BLAST_FURNACE_ENTITY.get()));
    public static final DeferredBlock<FurnacePartBlock> BLAST_TUYERE = block("blast_tuyere",
            () -> new FurnacePartBlock(stone(MapColor.METAL, 3.0F).noOcclusion(), FurnacePartBlock.Part.TUYERE));
    public static final DeferredBlock<FurnacePartBlock> IRON_TAP_HOLE = block("iron_tap_hole",
            () -> new FurnacePartBlock(stone(MapColor.TERRACOTTA_YELLOW, 3.0F).noOcclusion(), FurnacePartBlock.Part.TAP_HOLE));
    public static final DeferredBlock<FurnacePartBlock> SLAG_NOTCH = block("slag_notch",
            () -> new FurnacePartBlock(stone(MapColor.TERRACOTTA_YELLOW, 3.0F).noOcclusion(), FurnacePartBlock.Part.SLAG_NOTCH));
    public static final DeferredBlock<FurnacePartBlock> CHARGING_BELL = block("charging_bell",
            () -> new FurnacePartBlock(iron().lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 14 : 0),
                    FurnacePartBlock.Part.BELL));
    public static final DeferredBlock<DeviceBlock> HOT_BLAST_STOVE = block("hot_blast_stove",
            () -> new DeviceBlock(furnace(MapColor.COLOR_RED), Outlines.HOT_BLAST_STOVE, HotBlastStoveBlockEntity::new, false));
    public static final DeferredBlock<MachineBlock> PISTON_BLOWER = block("piston_blower",
            () -> new FacingMachineBlock(iron(), Outlines.PISTON_BLOWER, false, PistonBlowerBlockEntity::new));

    // ---- founding
    public static final DeferredItem<Item> MOLDING_SAND = item("molding_sand");
    public static final DeferredItem<Item> MOLDING_FLASK = item("molding_flask");
    public static final DeferredItem<PatternItem> WOODEN_PATTERN = TRTRItems.ITEMS.registerItem("wooden_pattern",
            PatternItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> SAND_MOLD = TRTRItems.ITEMS.registerItem("sand_mold", Item::new,
            new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> CAST_IRON_POT = item("cast_iron_pot");
    public static final DeferredItem<Item> FIRE_GRATE = item("fire_grate");
    public static final DeferredItem<Item> GEAR_BLANK = item("gear_blank");
    public static final DeferredItem<Item> MILL_ROLL = item("mill_roll");
    public static final DeferredItem<Item> ROUGH_CYLINDER = item("rough_cylinder");
    public static final DeferredItem<Item> MACHINE_FRAME = item("machine_frame");
    /** 颚板：生铁在铸床上浇，钢在钢包里浇；寿命按成分算（process.JawPlates），记在 max_damage 组件上。 */
    public static final DeferredItem<Item> JAW_PLATE = TRTRItems.ITEMS.registerItem("jaw_plate", Item::new,
            new Item.Properties().durability(com.trtr.process.JawPlates.castIronLife()).setNoRepair());
    public static final DeferredBlock<DeviceBlock> SAND_BED = block("sand_bed",
            () -> new LookBlocks.SandBed(BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(0.8F).sound(SoundType.SAND).noOcclusion()
                    .lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 9 : 0)));
    /** 砂型或木模上的铸件种类（CastForm 的 key）。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> MOLD_KIND =
            TRTRComponents.COMPONENTS.registerComponentType("sand_mold_kind",
                    builder -> builder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));
    /** 砂型上扎着几只冒口（process.Soundness）。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> RISERS =
            TRTRComponents.COMPONENTS.registerComponentType("risers",
                    builder -> builder.persistent(com.mojang.serialization.Codec.INT).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.VAR_INT));
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<SandMoldRecipe>> SAND_MOLD_RECIPE =
            TRTRRecipes.SERIALIZERS.register("sand_mold", () -> new SimpleCraftingRecipeSerializer<>(SandMoldRecipe::new));

    // ---- steelmaking
    public static final DeferredItem<Item> RABBLE = TRTRItems.ITEMS.registerItem("rabble", Item::new,
            new Item.Properties().durability(600));
    public static final DeferredItem<Item> SAMPLING_SPOON = TRTRItems.ITEMS.registerItem("sampling_spoon", Item::new,
            new Item.Properties().stacksTo(1));
    public static final DeferredBlock<FurnaceCoreBlock> PUDDLING_FURNACE = block("puddling_furnace",
            () -> new FurnaceCoreBlock(furnace(MapColor.COLOR_RED), Outlines.PUDDLING_FURNACE,
                    () -> IronworksModule.PUDDLING_FURNACE_ENTITY.get()));
    public static final DeferredBlock<FurnaceCoreBlock> CRUCIBLE_STEEL_FURNACE = block("crucible_steel_furnace",
            () -> new FurnaceCoreBlock(furnace(MapColor.TERRACOTTA_YELLOW), Outlines.CRUCIBLE_STEEL_FURNACE,
                    () -> IronworksModule.CRUCIBLE_STEEL_ENTITY.get()));
    public static final DeferredBlock<DeviceBlock> ACID_CONVERTER = block("acid_converter",
            () -> new DeviceBlock(iron().lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 15 : 0),
                    Outlines.CONVERTER, ConverterBlockEntity::new, false));
    public static final DeferredBlock<DeviceBlock> BASIC_CONVERTER = block("basic_converter",
            () -> new DeviceBlock(iron().lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 15 : 0),
                    Outlines.CONVERTER, ConverterBlockEntity::new, false));
    public static final DeferredBlock<FurnaceCoreBlock> OPEN_HEARTH = block("open_hearth",
            () -> new FurnaceCoreBlock(furnace(MapColor.QUARTZ), Outlines.OPEN_HEARTH,
                    () -> IronworksModule.OPEN_HEARTH_ENTITY.get()));

    // ---- rolling
    public static final DeferredItem<Item> ANGLE_IRON = item("angle_iron");
    public static final DeferredItem<Item> I_BEAM = item("i_beam");
    public static final DeferredItem<Item> STEEL_RAIL = item("steel_rail");
    public static final DeferredBlock<MachineBlock> ROLLING_MILL = block("rolling_mill",
            () -> new FacingMachineBlock(iron(), Outlines.ROLLING_MILL, true, RollingMillBlockEntity::new));
    /** 带式输送机（docs/018 负载表）：每 16 格 100 W、每秒 1 件。 */
    /** 皮带面是一整块、离地半格（走得上去），下面是两副支腿。 */
    private static final net.minecraft.world.phys.shapes.VoxelShape CONVEYOR_SHAPE = net.minecraft.world.phys.shapes.Shapes.or(
            Block.box(0, 4, 0, 16, 8, 16), Block.box(0, 0, 3, 16, 4, 5), Block.box(0, 0, 11, 16, 4, 13));
    public static final DeferredBlock<MachineBlock> CONVEYOR_BELT = block("conveyor_belt",
            () -> new MachineBlock(iron(), CONVEYOR_SHAPE, ConveyorBlockEntity::new));

    // ---- steam
    public static final DeferredItem<Item> SAFETY_VALVE = item("safety_valve");
    public static final DeferredItem<Item> PRESSURE_GAUGE = item("pressure_gauge");
    public static final DeferredItem<Item> WATER_GAUGE = item("water_gauge");
    /** 离心调速器（装在蒸汽机上）和给水泵（装在锅炉上）：docs/014 蒸汽，规则在 process.EngineGoverning。 */
    public static final DeferredItem<Item> CENTRIFUGAL_GOVERNOR = item("centrifugal_governor");
    public static final DeferredItem<Item> BOILER_FEED_PUMP = item("boiler_feed_pump");
    /** 洗煤和矸石（docs/019 洗煤）：烟煤过跳汰机，规则在 process.CoalWashing。 */
    public static final DeferredItem<Item> WASHED_COAL = item("washed_coal");
    public static final DeferredItem<Item> COAL_REFUSE = item("coal_refuse");
    public static final DeferredBlock<DeviceBlock> COPPER_BOILER = boiler("copper_boiler", Outlines.COPPER_BOILER);
    public static final DeferredBlock<DeviceBlock> IRON_BOILER = boiler("iron_boiler", Outlines.IRON_BOILER);
    public static final DeferredBlock<DeviceBlock> STEEL_BOILER = boiler("steel_boiler", Outlines.STEEL_BOILER);
    public static final DeferredBlock<MachineBlock> ATMOSPHERIC_ENGINE = engine("atmospheric_engine", Outlines.ATMOSPHERIC_ENGINE);
    public static final DeferredBlock<MachineBlock> WATT_ENGINE = engine("watt_engine", Outlines.WATT_ENGINE);
    public static final DeferredBlock<MachineBlock> HIGH_PRESSURE_ENGINE = engine("high_pressure_engine", Outlines.HIGH_PRESSURE_ENGINE);
    public static final DeferredBlock<MachineBlock> COMPOUND_ENGINE = engine("compound_engine", Outlines.COMPOUND_ENGINE);
    public static final DeferredBlock<MachineBlock> STEAM_TURBINE = engine("steam_turbine", Outlines.STEAM_TURBINE);

    private static DeferredBlock<DeviceBlock> boiler(String name, VoxelShape north) {
        return block(name, () -> new LookBlocks.Boiler(iron().lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 10 : 0),
                north));
    }

    private static DeferredBlock<MachineBlock> engine(String name, VoxelShape north) {
        return block(name, () -> new FacingMachineBlock(iron(), north, true, SteamEngineBlockEntity::new));
    }

    // ---- machine tools
    public static final DeferredItem<Item> TURNED_BUSHING = item("turned_bushing");
    public static final DeferredItem<Item> CRUDE_LEAD_SCREW = item("crude_lead_screw");
    public static final DeferredItem<Item> LEAD_SCREW = item("lead_screw");
    public static final DeferredItem<Item> PRECISION_LEAD_SCREW = item("precision_lead_screw");
    /** 螺旋弹簧：车床上绕成，绕完是软的，要淬火、回到蓝才撑得住（process.SteelUse#spring）。 */
    public static final DeferredItem<Item> STEEL_SPRING = TRTRItems.ITEMS.registerItem("steel_spring", com.trtr.forge.TreatedPart::new);
    public static final DeferredItem<Item> STEEL_SHAFT = TRTRItems.ITEMS.registerItem("steel_shaft", com.trtr.forge.TreatedPart::new);
    public static final DeferredItem<Item> BORED_CYLINDER = item("bored_cylinder");
    public static final DeferredItem<Item> CUT_GEAR = TRTRItems.ITEMS.registerItem("cut_gear", com.trtr.forge.TreatedPart::new);
    public static final DeferredItem<Item> MACHINED_FRAME = item("machined_frame");
    public static final DeferredItem<Item> BEARING = item("bearing");
    public static final DeferredItem<Item> VALVE_GEAR = item("valve_gear");
    public static final DeferredBlock<MachineBlock> TREADLE_LATHE = tool("treadle_lathe", true, Outlines.TREADLE_LATHE);
    public static final DeferredBlock<MachineBlock> BORING_MILL = tool("boring_mill", false, Outlines.BORING_MILL);
    public static final DeferredBlock<MachineBlock> SCREW_LATHE = tool("screw_lathe", false, Outlines.SCREW_LATHE);
    public static final DeferredBlock<MachineBlock> PLANER = tool("planer", false, Outlines.PLANER);
    public static final DeferredBlock<MachineBlock> GRINDER = tool("grinder", false, Outlines.GRINDER);

    private static DeferredBlock<MachineBlock> tool(String name, boolean wooden, VoxelShape north) {
        return block(name, () -> new FacingMachineBlock(wooden ? wood() : iron(), north, true, MachineToolBlockEntity::new));
    }

    // ---- block entities
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CokeOvenBlockEntity>> COKE_OVEN_ENTITY =
            entity("ironworks_coke_oven", CokeOvenBlockEntity::new, BEEHIVE_OVEN, BYPRODUCT_OVEN);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BlastFurnaceBlockEntity>> BLAST_FURNACE_ENTITY =
            entity("ironworks_blast_furnace", BlastFurnaceBlockEntity::new, BLAST_FURNACE_HEARTH);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HotBlastStoveBlockEntity>> HOT_BLAST_STOVE_ENTITY =
            entity("hot_blast_stove", HotBlastStoveBlockEntity::new, HOT_BLAST_STOVE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PistonBlowerBlockEntity>> PISTON_BLOWER_ENTITY =
            entity("piston_blower", PistonBlowerBlockEntity::new, PISTON_BLOWER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SandBedBlockEntity>> SAND_BED_ENTITY =
            entity("sand_bed", SandBedBlockEntity::new, SAND_BED);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PuddlingFurnaceBlockEntity>> PUDDLING_FURNACE_ENTITY =
            entity("puddling_furnace", PuddlingFurnaceBlockEntity::new, PUDDLING_FURNACE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CrucibleSteelBlockEntity>> CRUCIBLE_STEEL_ENTITY =
            entity("crucible_steel_furnace", CrucibleSteelBlockEntity::new, CRUCIBLE_STEEL_FURNACE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ConverterBlockEntity>> CONVERTER_ENTITY =
            entity("ironworks_converter", ConverterBlockEntity::new, ACID_CONVERTER, BASIC_CONVERTER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<OpenHearthBlockEntity>> OPEN_HEARTH_ENTITY =
            entity("open_hearth", OpenHearthBlockEntity::new, OPEN_HEARTH);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RollingMillBlockEntity>> ROLLING_MILL_ENTITY =
            entity("rolling_mill", RollingMillBlockEntity::new, ROLLING_MILL);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ConveyorBlockEntity>> CONVEYOR_ENTITY =
            entity("conveyor_belt", ConveyorBlockEntity::new, CONVEYOR_BELT);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BoilerBlockEntity>> BOILER_ENTITY =
            entity("ironworks_boiler", BoilerBlockEntity::new, COPPER_BOILER, IRON_BOILER, STEEL_BOILER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SteamEngineBlockEntity>> STEAM_ENGINE_ENTITY =
            entity("steam_engine", SteamEngineBlockEntity::new, ATMOSPHERIC_ENGINE, WATT_ENGINE, HIGH_PRESSURE_ENGINE,
                    COMPOUND_ENGINE, STEAM_TURBINE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MachineToolBlockEntity>> MACHINE_TOOL_ENTITY =
            entity("machine_tool", MachineToolBlockEntity::new, TREADLE_LATHE, BORING_MILL, SCREW_LATHE, PLANER, GRINDER);

    // ---- tags
    /** 生铁：块炼炉模块的生铁块和本模块的镜铁。 */
    public static final TagKey<Item> PIG_IRON = itemTag("materials/pig_iron");
    public static final TagKey<Item> COKE_TAG = itemTag("materials/coke");

    public static TagKey<Item> itemTag(String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, path));
    }

    // ---- items and compositions

    public static boolean isPig(ItemStack stack) {
        return stack.is(PIG_IRON_ITEM.get()) || stack.is(SPIEGELEISEN.get()) || stack.is(PIG_IRON);
    }

    public static boolean isCoke(ItemStack stack) {
        return stack.is(COKE.get()) || stack.is(COKE_TAG);
    }

    /** 标准铸铁：C 4%、Si 1%、P 0.1%。没有成分组件的铸件按它算（生铁块的默认成分由块炼炉模块给）。 */
    public static Mixture defaultPig() {
        return Steelmaking.pig(Steelmaking.INGOT_FE_MOL, 4.0, 1.0, 0, 0.1).atTemperature(Heat.AMBIENT_K);
    }

    /** 没有记录的钢件：一根条料的中碳钢，含碳 0.45%。 */
    private static Mixture mediumSteel() {
        return IronProperties.withCarbonPercent(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.IRON, Compositions.INGOT_MOL), 0.45);
    }

    private static Mixture defaultComposition(ItemStack stack) {
        if (stack.is(COKE.get())) return Coking.coke();
        if (stack.is(COAL_TAR_PITCH.get())) return Mixture.of(Heat.AMBIENT_K, IronworksChemistry.COAL_TAR, PITCH_TAR_MOL);
        if (stack.is(SPIEGELEISEN.get())) return Steelmaking.spiegel();
        if (stack.is(Items.COAL)) return Coking.coal();
        if (stack.is(WASHED_COAL.get())) return com.trtr.process.CoalWashing.washedCoal();
        if (stack.is(COAL_REFUSE.get())) return com.trtr.process.CoalWashing.refuse();
        // 没有记录的零件（旧存档、行商）：从没有记录的毛坯上切下来就是这个样子。
        if (stack.is(TURNED_BUSHING.get())) return Compositions.plainCopper(MachineTools.BUSHING_KEPT * MachineTools.BUSHING_MOL);
        if (isScrew(stack)) return Workpieces.wroughtIron(MachineTools.SCREW_KEPT * Compositions.INGOT_MOL);
        if (stack.is(STEEL_SPRING.get())) return mediumSteel().scaled(MachineTools.SPRING_KEPT);
        if (stack.is(STEEL_SHAFT.get())) return mediumSteel().scaled(MachineTools.SHAFT_KEPT);
        if (stack.is(BEARING.get())) return mediumSteel().scaled(MachineTools.SHAFT_KEPT * MachineTools.BEARING_KEPT);
        if (stack.is(VALVE_GEAR.get())) return mediumSteel().scaled(MachineTools.VALVE_KEPT);
        if (stack.is(BORED_CYLINDER.get())) return defaultPig().scaled(CastForm.CYLINDER.ingots() * MachineTools.CYLINDER_KEPT);
        if (stack.is(CUT_GEAR.get())) return defaultPig().scaled(CastForm.GEAR_BLANK.ingots() * MachineTools.GEAR_KEPT);
        if (stack.is(MACHINED_FRAME.get())) return defaultPig().scaled(CastForm.FRAME.ingots() * MachineTools.FRAME_KEPT);
        CastForm casting = castingOf(stack);
        if (casting != null) return defaultPig().scaled(casting.ingots() / (double) casting.count());
        return null;
    }

    /** 一锭生铁；含锰 8% 以上的是镜铁。 */
    public static ItemStack pigIngot(Mixture mixture) {
        Item item = IronProperties.metalWeightPercent(mixture, Element.MN) >= 8 ? SPIEGELEISEN.get() : PIG_IRON_ITEM.get();
        return Compositions.with(item, mixture.atTemperature(Heat.AMBIENT_K).withoutGases());
    }

    /** 一摊铁水凝成的生铁：整锭的零头摊进每一锭里，一点不丢。 */
    /** 炉料拆成一块块的东西：炉子拆了，料柱掉在地上，都还装得回去。烧掉一截的那一批，零头的焦不算一块。 */
    public static List<ItemStack> burden(com.trtr.process.BlastFurnaceRules.Burden batch) {
        List<ItemStack> out = new java.util.ArrayList<>();
        int lumps = (int) Math.max(1, Math.round(batch.ore().totalMoles() / com.trtr.process.BlastFurnaceRules.standardOre().totalMoles()));
        if (batch.ore().totalMoles() > 0.01) {
            ItemStack ore = Compositions.with(com.trtr.TRTRItems.CRUSHED_ORE.get(), batch.ore().scaled(1.0 / lumps));
            ore.setCount(lumps);
            out.add(ore);
        }
        double carbon = batch.coke().amountOf(TRTRSubstances.CARBON);
        boolean ashes = batch.coke().totalMoles() > carbon + 1e-6; // charcoal leaves none
        ItemStack fuel = new ItemStack(ashes ? COKE.get() : net.minecraft.world.item.Items.CHARCOAL);
        int pieces = (int) Math.floor(carbon / Compositions.of(fuel).amountOf(TRTRSubstances.CARBON) + 1e-6);
        for (; pieces > 0; pieces -= fuel.getMaxStackSize()) out.add(fuel.copyWithCount(Math.min(pieces, fuel.getMaxStackSize())));
        Mixture stone = com.trtr.process.LimeRules.limestone();
        int stones = (int) Math.floor(batch.flux().amountOf(TRTRSubstances.CALCIUM_CARBONATE) / stone.amountOf(TRTRSubstances.CALCIUM_CARBONATE) + 1e-6);
        if (stones > 0) out.add(new ItemStack(com.trtr.lime.LimeModule.LIMESTONE_ITEM.get(), stones));
        else if (batch.flux().totalMoles() > 0.01) out.add(com.trtr.bloomery.BloomeryModule.withComposition(com.trtr.bloomery.BloomeryModule.LIME_FLUX.get(), batch.flux()));
        return out;
    }

    public static List<ItemStack> pigs(Mixture metal) {
        double iron = IronProperties.ironMol(metal);
        return iron < 1e-3 ? List.of() : pieces(metal, Math.max(1, (int) Math.floor(iron / Steelmaking.INGOT_FE_MOL + 1e-9)), IronworksModule::pigIngot);
    }

    /** 倒出来的炼钢渣、搅炼渣：凝成大小差不多的几块，带着成分和热。 */
    public static List<ItemStack> slagPieces(Mixture slag, double temperatureK, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        if (slag.totalMoles() < 1e-3) return List.of();
        int count = Math.max(1, (int) Math.round(slag.totalMoles() / BlastFurnaceBlockEntity.SLAG_ITEM_MOL));
        List<ItemStack> lumps = pieces(slag, count, each -> Compositions.with(BLAST_FURNACE_SLAG.get(), each.atTemperature(Heat.AMBIENT_K)));
        lumps.forEach(stack -> Workpieces.hot(stack, temperatureK, level, pos));
        return lumps;
    }

    /** 漏在地上、凝在炉里的钢铁：一块一块的碎铁，成分原样，回炉就是料。 */
    public static List<ItemStack> skulls(Mixture metal) {
        double iron = IronProperties.ironMol(metal);
        return iron < 1e-3 ? List.of() : pieces(metal, Math.max(1, (int) Math.round(iron / Steelmaking.INGOT_FE_MOL)), IronworksModule::chips);
    }

    private static List<ItemStack> pieces(Mixture whole, int count, java.util.function.Function<Mixture, ItemStack> form) {
        ItemStack one = form.apply(whole.scaled(1.0 / count));
        List<ItemStack> out = new ArrayList<>();
        for (int left = count; left > 0; left -= one.getMaxStackSize()) out.add(one.copyWithCount(Math.min(left, one.getMaxStackSize())));
        return out;
    }

    /** 铸件对应的物品（生铁锭除外：它按成分分生铁和镜铁）。 */
    public static Item castingItem(CastForm casting) {
        return switch (casting) {
            case PIG -> PIG_IRON_ITEM.get();
            case GRATE -> FIRE_GRATE.get();
            case POT -> CAST_IRON_POT.get();
            case PIPE -> com.trtr.fluid.FluidModule.CAST_IRON_PIPE.get().asItem();
            case GEAR_BLANK -> GEAR_BLANK.get();
            case ROLL -> MILL_ROLL.get();
            case CYLINDER -> ROUGH_CYLINDER.get();
            case FRAME -> MACHINE_FRAME.get();
            case ANVIL -> ForgeModule.IRON_ANVIL_ITEM.get();
            case JAW_PLATE -> JAW_PLATE.get();
            case CANNON -> OrdnanceModule.CANNON_CASTING.get();
            case CANNON_BALL -> OrdnanceModule.CANNON_BALL.get();
            case RAIL_CHAIR -> OrdnanceModule.RAIL_CHAIR.get();
            default -> throw new IllegalArgumentException(casting + " is cast in clay: TRTRItems.CastShape knows its items");
        };
    }

    /** 这件物品是哪种铸件（只认本模块登记的铸件物品）。 */
    public static CastForm castingOf(ItemStack stack) {
        if (stack.is(FIRE_GRATE.get())) return CastForm.GRATE;
        if (stack.is(CAST_IRON_POT.get())) return CastForm.POT;
        if (stack.is(GEAR_BLANK.get())) return CastForm.GEAR_BLANK;
        if (stack.is(MILL_ROLL.get())) return CastForm.ROLL;
        if (stack.is(ROUGH_CYLINDER.get())) return CastForm.CYLINDER;
        if (stack.is(MACHINE_FRAME.get())) return CastForm.FRAME;
        if (stack.is(JAW_PLATE.get())) return CastForm.JAW_PLATE;
        if (stack.is(OrdnanceModule.CANNON_CASTING.get())) return CastForm.CANNON;
        if (stack.is(OrdnanceModule.CANNON_BALL.get())) return CastForm.CANNON_BALL;
        if (stack.is(OrdnanceModule.RAIL_CHAIR.get())) return CastForm.RAIL_CHAIR;
        return null;
    }

    /** 铸出来的物品，带着这一份铁水的成分和重量（灰口白口看它），和里面的空洞。 */
    public static ItemStack castItem(CastForm casting, Mixture metal, com.trtr.process.Flaw flaw) {
        ItemStack made = castItem(casting, metal);
        if (casting == CastForm.PIG || made.getItem() instanceof net.minecraft.world.item.BlockItem) return made; // laid as blocks, nothing asks them
        if (casting == CastForm.JAW_PLATE) {
            int life = made.getOrDefault(net.minecraft.core.component.DataComponents.MAX_DAMAGE, 1);
            made.set(net.minecraft.core.component.DataComponents.MAX_DAMAGE, Math.max(1, (int) Math.round(life * com.trtr.process.Soundness.keeps(flaw.voids())))); // it breaks from the holes
        }
        return Castings.with(made, flaw);
    }

    public static ItemStack castItem(CastForm casting, Mixture metal) {
        Mixture each = metal.scaled(1.0 / casting.count()).atTemperature(Heat.AMBIENT_K).withoutGases();
        if (casting == CastForm.PIG) {
            return pigIngot(each);
        }
        ItemStack stack = new ItemStack(castingItem(casting), casting.count());
        stack.set(TRTRComponents.COMPOSITION.get(), com.trtr.component.Composition.of(each));
        if (casting == CastForm.JAW_PLATE) {
            stack.set(net.minecraft.core.component.DataComponents.MAX_DAMAGE, com.trtr.process.JawPlates.life(each));
        }
        return stack;
    }

    /** 干透的砂型，不带冒口。 */
    public static ItemStack sandMold(CastForm casting) {
        return sandMold(casting, 0);
    }

    public static ItemStack sandMold(CastForm casting, int risers) {
        ItemStack stack = new ItemStack(SAND_MOLD.get());
        stack.set(MOLD_KIND.get(), casting.key());
        if (risers > 0) stack.set(RISERS.get(), risers);
        return stack;
    }

    public static CastForm moldKind(ItemStack stack) {
        String key = stack.get(MOLD_KIND.get());
        return key == null ? null : CastForm.byKey(key);
    }

    /**
     * 把一炉钢浇成钢锭：锻造模块的铁条，每根 10 mol 铁，带成分、均匀的含碳分布和夹渣量；热的。最前面几根是锭头，
     * 里头有缩管（process.SteelCasting），回炉或者做不受力的东西；沸腾钢锭头少，可是每根都有气孔。
     * 碳和合金差一点就是另一种钢，所以照原样平分，不取档；不足一根的余料是最后一块碎铁。ambientK 是它们凉下来时周围的气温。
     */
    public static List<ItemStack> steelBars(Mixture steel, double temperatureK, long gameTime, double ambientK) {
        return steelBars(steel, temperatureK, gameTime, ambientK, false);
    }

    /** 同上；hotTop 锭模上加了保温帽。 */
    public static List<ItemStack> steelBars(Mixture steel, double temperatureK, long gameTime, double ambientK, boolean hotTop) {
        List<ItemStack> bars = new ArrayList<>();
        double iron = IronProperties.ironMol(steel);
        int count = (int) Math.floor(iron / Steelmaking.INGOT_FE_MOL + 1e-9);
        steel = steel.atTemperature(Heat.AMBIENT_K).withoutGases();
        boolean even = count > 0 && iron - count * Steelmaking.INGOT_FE_MOL < 0.1; // 差一点点就是整数：摊匀，不留一粒屑
        Mixture each = count <= 0 ? steel.scaled(0) : steel.scaled(even ? 1.0 / count : Steelmaking.INGOT_FE_MOL / iron);
        for (ItemStack end : even ? List.<ItemStack>of() : skulls(steel.minus(each.scaled(count)))) {
            Workpieces.setTemperature(end, temperatureK, gameTime, ambientK);
            bars.add(end);
        }
        if (count <= 0) {
            return bars;
        }
        int heads = com.trtr.process.SteelCasting.heads(each, count, hotTop);
        for (int left = count - heads; left > 0; left -= 64) bars.add(steelBar(each, com.trtr.process.SteelCasting.body(each), Math.min(64, left), temperatureK, gameTime, ambientK));
        for (int left = heads; left > 0; left -= 64) bars.add(steelBar(each, com.trtr.process.SteelCasting.head(), Math.min(64, left), temperatureK, gameTime, ambientK));
        return bars;
    }

    /** count 根热钢条，每根的成分是 each，里头的空洞是 flaw。 */
    public static ItemStack steelBar(Mixture each, com.trtr.process.Flaw flaw, int count, double temperatureK, long gameTime, double ambientK) {
        ItemStack stack = new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get(), count);
        Workpieces.setComposition(stack, each.atTemperature(Heat.AMBIENT_K).withoutGases());
        Workpieces.setCarbon(stack, Profile.uniform(IronProperties.carbonPercent(each)));
        Workpieces.setSlag(stack, IronProperties.slagPercent(each));
        Workpieces.setTemperature(stack, temperatureK, gameTime, ambientK);
        return Castings.with(stack, flaw);
    }

    /** 能装进炼钢炉的铁料：生铁、镜铁、锻造模块的铁件。返回一件的成分，不是铁料返回 null。 */
    public static Mixture ironCharge(ItemStack stack) {
        if (isPig(stack) || Workpieces.isPiece(stack)) {
            Mixture mixture = freeCarbon(Compositions.of(stack));
            return IronProperties.ironMol(mixture) > 0 ? mixture : null;
        }
        return null;
    }

    /** 炼钢的规则把碳记作单质；别的模块记成渗碳体（Fe3C）的，拆成 3Fe + C 再进炉。 */
    public static Mixture freeCarbon(Mixture mixture) {
        com.trtr.chem.Substance cementite = TRTRSubstances.byId("cementite");
        double amount = cementite == null ? 0 : mixture.amountOf(cementite);
        return amount <= 0 ? mixture
                : mixture.plus(cementite, -amount).plus(TRTRSubstances.IRON, 3 * amount).plus(TRTRSubstances.CARBON, amount);
    }

    // ---- machine tool recipes

    /** 一件毛坯上了机床变成什么：零件，和切下来的屑。两样加起来就是那块毛坯，成分也一样。 */
    public record Machined(ItemStack part, List<ItemStack> chips) {
        static final Machined NOTHING = new Machined(ItemStack.EMPTY, List.of());
    }

    /** 一样活：出什么零件，零件留下毛坯重量的几成。 */
    public record Job(Item part, double kept) {}

    /**
     * 这件毛坯在这台机床上做得成什么；第一样是不另外挑的时候做的。料不行的（{@link #refusal}）不列。
     * 磨床还能把车过、镗过的零件再磨一遍：只去掉高出来的那一点，所以毛坯上要留着磨量。
     */
    public static List<Job> jobs(MachineTools.Tool tool, ItemStack input) {
        List<Job> jobs = new ArrayList<>();
        if (input.isEmpty() || refusal(tool, input) != null) return jobs;
        boolean steel = Workpieces.isBar(input) && cleanSteel(input);
        switch (tool) {
            case TREADLE_LATHE, SCREW_LATHE -> {
                if (isCopperStock(input)) jobs.add(new Job(TURNED_BUSHING.get(), MachineTools.BUSHING_KEPT * MachineTools.BUSHING_MOL / Compositions.of(input).totalMoles()));
                if (Workpieces.isBar(input)) jobs.add(new Job(tool == MachineTools.Tool.SCREW_LATHE ? LEAD_SCREW.get() : CRUDE_LEAD_SCREW.get(), MachineTools.SCREW_KEPT));
                // A shaft is bent at every turn, and the threads of slag in wrought iron are where it cracks: melted steel only.
                if (steel) jobs.add(new Job(STEEL_SHAFT.get(), MachineTools.SHAFT_KEPT));
                if (steel) jobs.add(new Job(STEEL_SPRING.get(), MachineTools.SPRING_KEPT));
                // The lathe cuts its own lead screw's pitch on them: every shop its own thread, until the screws are true.
                if (steel && tool == MachineTools.Tool.SCREW_LATHE) jobs.add(new Job(com.trtr.steel.SteelModule.TAPS_AND_DIES.get(), MachineTools.SCREW_KEPT));
            }
            case BORING_MILL -> {
                if (input.is(ROUGH_CYLINDER.get())) jobs.add(new Job(BORED_CYLINDER.get(), MachineTools.CYLINDER_KEPT));
                if (input.is(BORED_CYLINDER.get())) jobs.add(new Job(BORED_CYLINDER.get(), MachineTools.FINISHING_KEPT));
                // The barrel keeps its iron: how much powder it stands depends on it (process.Gunnery).
                if (input.is(OrdnanceModule.CANNON_CASTING.get())) jobs.add(new Job(OrdnanceModule.CANNON_BARREL.get(), MachineTools.BARREL_KEPT));
            }
            case PLANER -> {
                if (input.is(GEAR_BLANK.get())) jobs.add(new Job(CUT_GEAR.get(), MachineTools.GEAR_KEPT));
                if (input.is(MACHINE_FRAME.get())) jobs.add(new Job(MACHINED_FRAME.get(), MachineTools.FRAME_KEPT));
                if (input.is(com.trtr.steel.SteelModule.DIE_BLANK.get())) jobs.add(new Job(com.trtr.steel.SteelModule.FORGING_DIE.get(), MachineTools.DIE_KEPT));
            }
            case GRINDER -> {
                if (isBlunt(input)) jobs.add(new Job(input.getItem(), MachineTools.FINISHING_KEPT));
                if (input.is(STEEL_SHAFT.get())) jobs.add(new Job(BEARING.get(), MachineTools.BEARING_KEPT));
                if (Workpieces.isPlate(input)) jobs.add(new Job(VALVE_GEAR.get(), MachineTools.VALVE_KEPT));
                com.trtr.fit.Parts.Feature feature = com.trtr.fit.Parts.feature(input);
                if (feature != null && !input.is(ROUGH_CYLINDER.get())) jobs.add(new Job(input.getItem(), MachineTools.FINISHING_KEPT));
            }
        }
        return jobs;
    }

    /** 这只弹簧撑得住几成的劲。没有记录的（行商、旧存档）当作淬得正好。 */
    public static double springHolds(ItemStack spring) {
        return !spring.has(com.trtr.TRTRComponents.COMPOSITION.get()) ? 1 : com.trtr.process.SteelUse.spring(Workpieces.coreHardness(spring), Workpieces.toughness(spring, false));
    }

    /** 这台机床做得出的全部零件：数控的纸带上照这张单子挑。 */
    public static List<Item> parts(MachineTools.Tool tool) {
        return switch (tool) {
            case TREADLE_LATHE -> List.of(TURNED_BUSHING.get(), CRUDE_LEAD_SCREW.get(), STEEL_SHAFT.get(), STEEL_SPRING.get());
            case SCREW_LATHE -> List.of(STEEL_SHAFT.get(), STEEL_SPRING.get(), TURNED_BUSHING.get(), LEAD_SCREW.get(), com.trtr.steel.SteelModule.TAPS_AND_DIES.get());
            case BORING_MILL -> List.of(BORED_CYLINDER.get(), OrdnanceModule.CANNON_BARREL.get());
            case PLANER -> List.of(CUT_GEAR.get(), MACHINED_FRAME.get(), com.trtr.steel.SteelModule.FORGING_DIE.get());
            case GRINDER -> List.of(BEARING.get(), VALVE_GEAR.get(), STEEL_SHAFT.get(), TURNED_BUSHING.get(),
                    com.trtr.arms.ArmsModule.CERAMIC_BUSHING.get(), LEAD_SCREW.get(), CUT_GEAR.get());
        };
    }

    /** 挑 wanted 那样活；没挑，或者这件毛坯做不了它，就是第一样。什么都做不了返回 null。 */
    @org.jetbrains.annotations.Nullable
    public static Job job(MachineTools.Tool tool, ItemStack input, @org.jetbrains.annotations.Nullable Item wanted) {
        List<Job> jobs = jobs(tool, input);
        for (Job job : jobs) if (job.part() == wanted) return job;
        return jobs.isEmpty() ? null : jobs.getFirst();
    }

    /** 做一件：零件带着切出来的尺寸，屑在旁边。丝杠够准的就是精密丝杠。 */
    public static Machined machining(MachineTools.Tool tool, ItemStack input, @org.jetbrains.annotations.Nullable Item wanted, com.trtr.process.Size size) {
        Job job = job(tool, input, wanted);
        if (job == null) return Machined.NOTHING;
        if (tool == MachineTools.Tool.GRINDER && isBlunt(input)) return sharpened(input);
        Item part = isScrew(new ItemStack(job.part())) && job.part() != CRUDE_LEAD_SCREW.get()
                ? size.form() <= MachineTools.PRECISE_SCREW ? PRECISION_LEAD_SCREW.get() : LEAD_SCREW.get() : job.part();
        Machined made = cut(input, part, job.kept());
        if (com.trtr.fit.Parts.feature(made.part()) != null) com.trtr.fit.Parts.sized(made.part(), size);
        if (made.part().is(com.trtr.steel.SteelModule.FORGING_DIE.get())) com.trtr.steel.Dies.sunk(input, made.part());
        return made;
    }

    /** 这件毛坯的料不行：返回语言键 message.trtr.machine_tool.&lt;后缀&gt; 的后缀；料没问题（或者根本不是这台机床的活）返回 null。 */
    @org.jetbrains.annotations.Nullable
    public static String refusal(MachineTools.Tool tool, ItemStack input) {
        // The stone does not mind how hard it is; an edge of steel does.
        if (tool != MachineTools.Tool.GRINDER && Workpieces.treatment(input).hardened() && Workpieces.hardness(input) > MachineTools.CUTTABLE) return "too_hard";
        if (tool == MachineTools.Tool.BORING_MILL || tool == MachineTools.Tool.PLANER) {
            return castingOf(input) != null && !CastIron.machinable(Compositions.of(input)) ? "white_iron" : null;
        }
        // 阀面要磨得密不透汽：熟铁里一丝一丝的渣磨不平，要熔炼过的钢。
        return tool == MachineTools.Tool.GRINDER && Workpieces.isPlate(input) && !cleanSteel(input) ? "needs_steel" : null;
    }

    /** 熔炼过的钢：含碳够、几乎没有渣。 */
    public static boolean cleanSteel(ItemStack stack) {
        return com.trtr.process.Rolling.steelGirder(Workpieces.carbon(stack).mean(), Workpieces.slag(stack));
    }

    /** 车轴套的铜料：铜锭、青铜锭、黄铜锭，粗铜够干净的也行。 */
    private static boolean isCopperStock(ItemStack stack) {
        return (stack.is(Items.COPPER_INGOT) || stack.is(com.trtr.TRTRItems.CRUDE_COPPER.get()) || stack.is(com.trtr.bronze.BronzeModule.BRONZE_INGOT.get())
                || stack.is(com.trtr.leadsilver.LeadSilverModule.BRASS_INGOT.get())) && MachineTools.bushingStock(Compositions.of(stack));
    }

    /** 切一件：零件留下毛坯重量的 kept，其余是屑。铁屑是碎铁，能进平炉、转炉和坩埚钢炉；铜屑回坩埚。 */
    private static Machined cut(ItemStack blank, Item part, double kept) {
        Mixture stock = Compositions.of(blank).withoutGases();
        Mixture made = stock.scaled(kept);
        ItemStack piece = Compositions.ingot(part, made);
        Castings.with(piece, Castings.flaw(blank)); // the cutter goes round the holes, it does not fill them
        // Cutting cold leaves the steel as it was treated; a case goes off with the first cut, unless it is only ground.
        if (!com.trtr.fit.FitModule.LIMIT_GAUGE.get().equals(part)) Workpieces.setTreatment(piece, Workpieces.treatment(blank));
        if (blank.is(part) && blank.has(com.trtr.forge.ForgeComponents.CARBON.get())) piece.set(com.trtr.forge.ForgeComponents.CARBON.get(), Workpieces.carbon(blank));
        return new Machined(piece, List.of(chips(stock.minus(made))));
    }

    /** 钝了的车刀，磨床上磨一道就又快了。 */
    public static boolean isBlunt(ItemStack stack) {
        return com.trtr.forge.ToolKind.ofHead(stack) == com.trtr.forge.ToolKind.CHISEL && Workpieces.wear(stack) > 0;
    }

    /** 磨快一把刀：刃口让进去一点，还是那块钢、那样的热处理。 */
    private static Machined sharpened(ItemStack blunt) {
        ItemStack keen = blunt.copyWithCount(1);
        Workpieces.setWear(keen, 0);
        Mixture steel = Compositions.of(blunt);
        Workpieces.setComposition(keen, steel.scaled(MachineTools.FINISHING_KEPT));
        return new Machined(keen, List.of(chips(steel.minus(Compositions.of(keen)))));
    }

    /** 切下来的屑。 */
    public static ItemStack chips(Mixture metal) {
        if (IronProperties.ironMol(metal) > metal.totalMoles() / 2) {
            ItemStack scrap = new ItemStack(ForgeModule.IRON_SCRAP.get());
            Workpieces.setComposition(scrap, metal);
            return scrap;
        }
        ItemStack turnings = Compositions.with(com.trtr.TRTRItems.CRUDE_COPPER.get(), metal);
        turnings.set(net.minecraft.core.component.DataComponents.ITEM_NAME, Component.translatable("item.trtr.copper_turnings"));
        return turnings;
    }

    /** 走刀用的丝杠，粗的细的都算。 */
    public static boolean isScrew(ItemStack stack) {
        return stack.is(CRUDE_LEAD_SCREW.get()) || stack.is(LEAD_SCREW.get()) || stack.is(PRECISION_LEAD_SCREW.get());
    }

    public static MachineTools.Tool toolOf(Block block) {
        if (block == BORING_MILL.get()) return MachineTools.Tool.BORING_MILL;
        if (block == SCREW_LATHE.get()) return MachineTools.Tool.SCREW_LATHE;
        if (block == PLANER.get()) return MachineTools.Tool.PLANER;
        if (block == GRINDER.get()) return MachineTools.Tool.GRINDER;
        return MachineTools.Tool.TREADLE_LATHE;
    }

    public static SteamRules.Engine engineOf(Block block) {
        if (block == WATT_ENGINE.get()) return SteamRules.Engine.WATT;
        if (block == HIGH_PRESSURE_ENGINE.get()) return SteamRules.Engine.HIGH_PRESSURE;
        if (block == COMPOUND_ENGINE.get()) return SteamRules.Engine.COMPOUND;
        if (block == STEAM_TURBINE.get()) return SteamRules.Engine.TURBINE;
        return SteamRules.Engine.ATMOSPHERIC;
    }

    public static SteamRules.BoilerTier boilerTierOf(Block block) {
        if (block == IRON_BOILER.get()) return SteamRules.BoilerTier.WROUGHT_IRON;
        if (block == STEEL_BOILER.get()) return SteamRules.BoilerTier.STEEL;
        return SteamRules.BoilerTier.COPPER;
    }

    // ---- kiln rules: silica and dolomite bricks need a brick-built kiln at 1700 K
    public static final double BRICK_FIRING_K = 1700;

    private static KilnRecipes.Rule firing(Supplier<Item> raw, Supplier<Item> fired) {
        return new KilnRecipes.Rule() {
            @Override public boolean accepts(ItemStack stack) {
                return stack.is(raw.get());
            }

            @Override public ItemStack result(ItemStack stack, double temperatureK) {
                return temperatureK >= BRICK_FIRING_K ? new ItemStack(fired.get(), stack.getCount()) : null;
            }
        };
    }

    private static final Set<String> HINTS = Set.of("coke", "coal_tar_pitch", "coal_heap", "beehive_oven", "byproduct_oven", "blast_furnace_hearth",
            "blast_tuyere", "iron_tap_hole", "slag_notch", "charging_bell", "hot_blast_stove", "piston_blower", "sand_bed",
            "wooden_pattern", "puddling_furnace", "crucible_steel_furnace", "acid_converter", "basic_converter", "open_hearth",
            "rolling_mill", "copper_boiler", "iron_boiler", "steel_boiler", "atmospheric_engine", "watt_engine",
            "high_pressure_engine", "compound_engine", "steam_turbine", "treadle_lathe", "boring_mill", "screw_lathe",
            "planer", "grinder", "silica_bricks", "dolomite_bricks", "spiegeleisen", "rabble", "sampling_spoon");

    private static final Set<String> MORE_HINTS = Set.of("centrifugal_governor", "boiler_feed_pump", "washed_coal", "coal_refuse",
            "lignite", "anthracite", "cast_iron_pot");

    private static void tooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!id.getNamespace().equals(TRTR.MODID)) {
            return;
        }
        CastForm mold = moldKind(stack);
        if (mold != null) {
            event.getToolTip().add(Component.translatable("casting.trtr." + mold.key()).withStyle(ChatFormatting.GRAY));
            if (Castings.risers(stack) > 0) event.getToolTip().add(Component.translatable("tooltip.trtr.risers", Castings.risers(stack)).withStyle(ChatFormatting.GRAY));
        }
        if (stack.is(JAW_PLATE.get())) {
            event.getToolTip().add(Component.translatable("tooltip.trtr.jaw_plate_life",
                    stack.getMaxDamage() - stack.getDamageValue(), stack.getMaxDamage()).withStyle(ChatFormatting.GRAY));
        }
        boolean steelPlate = stack.is(JAW_PLATE.get()) && !com.trtr.process.JawPlates.castIron(Compositions.of(stack));
        if ((isPig(stack) || castingOf(stack) != null && !steelPlate) && stack.has(TRTRComponents.COMPOSITION.get())) {
            Mixture mixture = Compositions.of(stack);
            event.getToolTip().add(Component.translatable("tooltip.trtr.cast_iron." + CastIron.grade(mixture).name().toLowerCase(),
                    String.format(java.util.Locale.ROOT, "%.1f", IronProperties.carbonPercent(mixture)),
                    String.format(java.util.Locale.ROOT, "%.1f", CastIron.siliconPercent(mixture))).withStyle(ChatFormatting.GRAY));
        }
        if (HINTS.contains(id.getPath()) || MORE_HINTS.contains(id.getPath())) {
            event.getToolTip().add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
        }
    }

    public static void init(IEventBus modBus) {
        // Substances are looked up by id when item components are decoded, so they must exist before any world loads.
        IronworksChemistry.all();
        com.trtr.measure.Measures.register(BlastFurnaceBlockEntity::measuredAt);
        FurnaceBlockEntity.registerFuel(FurnaceFuel.COKE, COKE);
        FurnaceBlockEntity.registerFuel(FurnaceFuel.COAL, () -> Items.COAL);
        com.trtr.process.CoalGrades.bootstrap();
        FurnaceBlockEntity.registerFuel(com.trtr.process.CoalGrades.LIGNITE, com.trtr.geology.GeologyModule.LIGNITE);
        FurnaceBlockEntity.registerFuel(com.trtr.process.CoalGrades.ANTHRACITE, com.trtr.geology.GeologyModule.ANTHRACITE);
        FurnaceBlockEntity.registerFuel(com.trtr.process.CoalGrades.WASHED_COAL, WASHED_COAL);
        com.trtr.dressing.DressingMachineBlockEntity.registerSpecialFeed(IronworksModule::washCoal);
        Compositions.registerDefault(IronworksModule::defaultComposition);
        com.trtr.fluid.VesselBlockEntity.registerSolidForm(IronworksChemistry.COAL_TAR, COAL_TAR_PITCH, PITCH_TAR_MOL);
        SlagChemistry.register(IronworksChemistry.TRICALCIUM_PHOSPHATE.id(), 0);
        KilnRecipes.register(firing(RAW_SILICA_BRICK, SILICA_BRICK));
        KilnRecipes.register(firing(RAW_DOLOMITE_BRICK, DOLOMITE_BRICK));
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, IronworksModule::tooltip);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickItem.class, Castings::tap);
        registerEconomy();
    }

    /** 洗煤（docs/019）：烟煤进跳汰机、淘洗台或摇床，轻的一份是洗煤，沉下去的是矸石。别的东西不归这里管。 */
    private static com.trtr.dressing.DressingMachineBlockEntity.Products washCoal(
            com.trtr.dressing.DressingMachineBlockEntity.Kind kind, ItemStack stack) {
        if (!stack.is(Items.COAL)) return null;
        com.trtr.process.Dressing.Gravity gravity = switch (kind) {
            case JIG -> com.trtr.process.Dressing.Gravity.JIG;
            case BUDDLE -> com.trtr.process.Dressing.Gravity.BUDDLE;
            case SHAKING_TABLE -> com.trtr.process.Dressing.Gravity.SHAKING_TABLE;
            default -> null;
        };
        if (gravity == null) return null;
        com.trtr.process.CoalWashing.Washed washed = com.trtr.process.CoalWashing.wash(Compositions.of(stack), gravity);
        // the jig's products are the plain items (their default composition is the jig's); the other machines' carry theirs
        boolean standard = gravity == com.trtr.process.Dressing.Gravity.JIG;
        return new com.trtr.dressing.DressingMachineBlockEntity.Products(
                standard ? new ItemStack(WASHED_COAL.get()) : Compositions.with(WASHED_COAL.get(), washed.clean()),
                standard ? new ItemStack(COAL_REFUSE.get()) : Compositions.with(COAL_REFUSE.get(), washed.refuse()));
    }

    /** 价值路线与行商货物（docs/021；settler 模块的扩展点）。投料按能定价的原料折算：铜轴套算一块铜锭，铁管算铁条。 */
    private static void registerEconomy() {
        java.util.Map<String, Double> none = java.util.Map.of();
        com.trtr.process.Economy.registerRoute(com.trtr.process.Economy.Route.of("ironworks/centrifugal_governor",
                "trtr:centrifugal_governor", 1, java.util.Map.of("trtr:wrought_iron_bar", 2.0, "minecraft:copper_ingot", 1.0,
                        "trtr:rope", 1.0), 3, none, 6));
        com.trtr.process.Economy.registerRoute(com.trtr.process.Economy.Route.of("ironworks/boiler_feed_pump",
                "trtr:boiler_feed_pump", 1, java.util.Map.of("trtr:wrought_iron_bar", 2.0, "minecraft:copper_ingot", 1.0,
                        "trtr:hide", 1.0), 3, none, 6));
        // Thomas phosphate is a by-product of the basic heat: its cost is breaking up and carting the slag (17 pieces a heat).
        com.trtr.process.Economy.registerRoute(com.trtr.process.Economy.Route.of("ironworks/thomas_phosphate",
                "trtr:thomas_phosphate", 17, none, 4, none, 6));
        com.trtr.settler.TraderGoods.register("trtr:thomas_phosphate", 6, 16);
        // coal: what it costs to win a lump at the face, then the washing and the coking (10 coal a cavity block, 7 coke)
        com.trtr.process.Economy.registerRoute(com.trtr.process.Economy.Route.of("ironworks/coal_mining",
                "minecraft:coal", 1, none, 0.3, none, 4));
        com.trtr.process.Economy.registerRoute(com.trtr.process.Economy.Route.of("ironworks/lignite_mining",
                "trtr:lignite", 1, none, 0.2, none, 4));
        com.trtr.process.Economy.registerRoute(com.trtr.process.Economy.Route.of("ironworks/anthracite_mining",
                "trtr:anthracite", 1, none, 0.45, none, 4));
        com.trtr.process.Economy.registerRoute(com.trtr.process.Economy.Route.of("ironworks/washed_coal",
                "trtr:washed_coal", 1, java.util.Map.of("minecraft:coal", 1.0), 0.05, none, 6));
        com.trtr.process.Economy.registerRoute(com.trtr.process.Economy.Route.of("ironworks/coal_refuse",
                "trtr:coal_refuse", 1, none, 0.01, none, 6));
        com.trtr.process.Economy.registerRoute(com.trtr.process.Economy.Route.of("ironworks/coke",
                "trtr:coke", 7, java.util.Map.of("minecraft:coal", 10.0), 1, none, 6));
        com.trtr.settler.TraderGoods.register("trtr:lignite", 0, 16);
        com.trtr.settler.TraderGoods.register("trtr:anthracite", 0, 16);
        com.trtr.settler.TraderGoods.register("trtr:washed_coal", 6, 16);
        com.trtr.settler.TraderGoods.register("trtr:centrifugal_governor", 6, 1);
        com.trtr.settler.TraderGoods.register("trtr:boiler_feed_pump", 6, 1);
    }

    /**
     * 设备往气路放气的出口：挨着它的气管或烟道；没有就是设备自己那一格。
     * 直接从设备那一格放气的话，设备正上方的砖墙会被当成烟囱把煤气引走。
     */
    public static net.minecraft.core.BlockPos gasOutlet(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos device) {
        for (net.minecraft.core.Direction side : net.minecraft.core.Direction.values()) {
            net.minecraft.core.BlockPos next = device.relative(side);
            var state = level.getBlockState(next);
            if (state.is(com.trtr.fluid.FluidModule.GAS_PIPE.get()) || state.is(com.trtr.fluid.FluidModule.FLUE.get())) {
                return next;
            }
        }
        return device;
    }

    private IronworksModule() {}
}
