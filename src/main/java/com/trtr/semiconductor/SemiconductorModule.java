package com.trtr.semiconductor;

import java.util.function.BiFunction;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.TRTRRecipes;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.electric.CapacitorBankBlockEntity;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.electric.RectifierBlock;
import com.trtr.fluid.ItemPort;
import com.trtr.integration.ProgressLinks;
import com.trtr.knowledge.Notebook;
import com.trtr.life.LifeItems;
import com.trtr.module.Module;
import com.trtr.power.MachineBlock;
import com.trtr.settler.Professions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 半导体：从锌厂的下脚和石英砂到晶体管、整流管、太阳电池和集成电路（docs/044）。
 * 这一段的主题是纯度：一亿个原子里多一个外来的，就决定一块晶体管不管用。痕量杂质不进成分表，记在 {@link Trace} 里。
 */
@Module
public final class SemiconductorModule {
    // —— 组件 ——
    /** 提纯过的氯化物、二氧化锗：做成晶体以后每立方厘米里会有多少杂质。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Trace>> TRACE = TRTRComponents.COMPONENTS
            .registerComponentType("trace", builder -> builder.persistent(Samples.TRACE_CODEC).networkSynchronized(ByteBufCodecs.fromCodec(Samples.TRACE_CODEC)));
    /** 掺杂丸里是哪种元素。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Dopant>> DOPANT = TRTRComponents.COMPONENTS
            .registerComponentType("dopant", builder -> builder.persistent(Samples.DOPANT_CODEC).networkSynchronized(ByteBufCodecs.fromCodec(Samples.DOPANT_CODEC)));
    /** 籽晶：每平方厘米多少条位错。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Double>> SEED = number("seed_dislocations");
    /** 功率二极管顶得住的反向电压，V。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Double>> REVERSE_VOLTS = number("reverse_volts");
    /** 太阳电池的效率，0～1。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Double>> EFFICIENCY = number("solar_efficiency");
    /** 掩模上刻的电路；没有就是单个晶体管。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ChipDesign>> DESIGN = TRTRComponents.COMPONENTS
            .registerComponentType("mask_design", builder -> builder.persistent(ChipDesign.CODEC).networkSynchronized(ByteBufCodecs.fromCodec(ChipDesign.CODEC)));

    private static DeferredHolder<DataComponentType<?>, DataComponentType<Double>> number(String name) {
        return TRTRComponents.COMPONENTS.registerComponentType(name, builder -> builder.persistent(Codec.DOUBLE).networkSynchronized(ByteBufCodecs.DOUBLE));
    }

    // —— 物品 ——
    public static final DeferredItem<Item> FUSED_QUARTZ = item("fused_quartz");
    public static final DeferredItem<Item> QUARTZ_TUBE = item("quartz_tube");
    public static final DeferredItem<Item> QUARTZ_CRUCIBLE = item("quartz_crucible");
    public static final DeferredItem<Item> REAGENT_BOTTLE = item("reagent_bottle");
    public static final DeferredItem<Item> TRICHLOROSILANE_BOTTLE = item("trichlorosilane_bottle");
    public static final DeferredItem<Item> GERMANIUM_TETRACHLORIDE_BOTTLE = item("germanium_tetrachloride_bottle");
    public static final DeferredItem<Item> PURE_GERMANIUM_DIOXIDE = item("pure_germanium_dioxide");
    public static final DeferredItem<Item> GERMANIUM_BAR = item("germanium_bar");
    public static final DeferredItem<Item> SILICON_ROD = item("silicon_rod");
    public static final DeferredItem<Item> GERMANIUM_CRYSTAL = item("germanium_crystal");
    public static final DeferredItem<Item> SILICON_CRYSTAL = item("silicon_crystal");
    public static final DeferredItem<Item> GERMANIUM_SEED = item("germanium_seed");
    public static final DeferredItem<Item> SILICON_SEED = item("silicon_seed");
    public static final DeferredItem<Item> DOPING_PELLET = item("doping_pellet");
    public static final DeferredItem<Item> GERMANIUM_WAFER = item("germanium_wafer");
    public static final DeferredItem<Item> SILICON_WAFER = item("silicon_wafer");
    public static final DeferredItem<Item> PHOTORESIST = item("photoresist");
    public static final DeferredItem<Item> PHOTOMASK = TRTRItems.ITEMS.registerItem("photomask", Item::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> CAT_WHISKER = item("cat_whisker");
    public static final DeferredItem<Item> TRANSISTOR_HEADER = item("transistor_header");
    public static final DeferredItem<Item> CRYSTAL_DIODE = item("crystal_diode");
    public static final DeferredItem<Item> POINT_CONTACT_TRANSISTOR = item("point_contact_transistor");
    public static final DeferredItem<Item> ALLOY_TRANSISTOR = item("alloy_transistor");
    public static final DeferredItem<Item> PLANAR_TRANSISTOR = item("planar_transistor");
    public static final DeferredItem<Item> POWER_DIODE = item("power_diode");
    public static final DeferredItem<Item> SOLAR_CELL = item("solar_cell");
    public static final DeferredItem<Item> INTEGRATED_CIRCUIT = item("integrated_circuit");
    public static final DeferredItem<Item> RF_COIL = item("rf_coil");
    public static final DeferredItem<Item> FILTER_PACK = item("filter_pack");
    public static final DeferredItem<LifeItems.GearItem> CLEAN_SUIT = TRTRItems.ITEMS.register("clean_suit",
            () -> new LifeItems.GearItem(new Item.Properties().durability(200), EquipmentSlot.CHEST, null));
    public static final DeferredItem<ProbeItem> HOT_PROBE = TRTRItems.ITEMS.registerItem("hot_probe", properties -> new ProbeItem(properties, false),
            new Item.Properties().stacksTo(1));
    public static final DeferredItem<ProbeItem> FOUR_POINT_PROBE = TRTRItems.ITEMS.registerItem("four_point_probe", properties -> new ProbeItem(properties, true),
            new Item.Properties().stacksTo(1));
    public static final DeferredItem<WireSawItem> WIRE_SAW = TRTRItems.ITEMS.registerItem("wire_saw", WireSawItem::new,
            new Item.Properties().durability(128));

    // —— 方块 ——
    private static final VoxelShape FULL = Block.box(0, 0, 0, 16, 16, 16);
    private static final VoxelShape COLUMN = Block.box(4, 0, 4, 12, 16, 12);
    private static final VoxelShape FLAT = Block.box(0, 0, 0, 16, 4, 16);

    public static final DeferredBlock<LabBlock> CHLORINATION_BED = lab("chlorination_bed", FULL, 7, ChlorinationBedBlockEntity::new);
    public static final DeferredBlock<LabBlock> RECTIFYING_COLUMN = lab("rectifying_column", FULL, 0, RectifyingColumnBlockEntity::new);
    public static final DeferredBlock<Block> COLUMN_SECTION = block("column_section", () -> new ColumnSectionBlock(glass(), COLUMN));
    public static final DeferredBlock<LabBlock> SIEMENS_REACTOR = lab("siemens_reactor", FULL, 12, SiemensReactorBlockEntity::new);
    public static final DeferredBlock<LabBlock> ZONE_REFINER = lab("zone_refiner", FULL, 7, ZoneRefinerBlockEntity::new);
    public static final DeferredBlock<LabBlock> CRYSTAL_PULLER = lab("crystal_puller", FULL, 10, CrystalPullerBlockEntity::new);
    public static final DeferredBlock<MachineBlock> WAFER_SAW = block("wafer_saw", () -> new MachineBlock(metal(), FULL, WaferSawBlockEntity::new));
    public static final DeferredBlock<LabBlock> DIFFUSION_FURNACE = lab("diffusion_furnace", FULL, 8, DiffusionFurnaceBlockEntity::new);
    public static final DeferredBlock<LabBlock> ETCHING_SINK = lab("etching_sink", FULL, 0, EtchingSinkBlockEntity::new);
    public static final DeferredBlock<LabBlock> CLEAN_BENCH = lab("clean_bench", FULL, 10, CleanBenchBlockEntity::new);
    public static final DeferredBlock<LabBlock> MASK_ALIGNER = lab("mask_aligner", FULL, 9, MaskAlignerBlockEntity::new);
    public static final DeferredBlock<LabBlock> AIR_FILTER = lab("air_filter", FULL, 0, AirFilterBlockEntity::new);
    public static final DeferredBlock<RectifierBlock> SILICON_RECTIFIER = block("silicon_rectifier",
            () -> new SiliconRectifierBlock(metal(), CapacitorBankBlockEntity.Kind.RECTIFIER, FULL, SiliconRectifierBlockEntity::new));
    public static final DeferredBlock<SolarPanelBlock> SOLAR_PANEL = block("solar_panel", () -> new SolarPanelBlock(metal(), FLAT, SolarPanelBlockEntity::new));

    // —— 方块实体 ——
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ChlorinationBedBlockEntity>> CHLORINATION_BED_ENTITY =
            entity("chlorination_bed", ChlorinationBedBlockEntity::new, CHLORINATION_BED);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RectifyingColumnBlockEntity>> RECTIFYING_COLUMN_ENTITY =
            entity("rectifying_column", RectifyingColumnBlockEntity::new, RECTIFYING_COLUMN);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SiemensReactorBlockEntity>> SIEMENS_REACTOR_ENTITY =
            entity("siemens_reactor", SiemensReactorBlockEntity::new, SIEMENS_REACTOR);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ZoneRefinerBlockEntity>> ZONE_REFINER_ENTITY =
            entity("zone_refiner", ZoneRefinerBlockEntity::new, ZONE_REFINER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CrystalPullerBlockEntity>> CRYSTAL_PULLER_ENTITY =
            entity("crystal_puller", CrystalPullerBlockEntity::new, CRYSTAL_PULLER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WaferSawBlockEntity>> WAFER_SAW_ENTITY =
            entity("wafer_saw", WaferSawBlockEntity::new, WAFER_SAW);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DiffusionFurnaceBlockEntity>> DIFFUSION_FURNACE_ENTITY =
            entity("diffusion_furnace", DiffusionFurnaceBlockEntity::new, DIFFUSION_FURNACE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EtchingSinkBlockEntity>> ETCHING_SINK_ENTITY =
            entity("etching_sink", EtchingSinkBlockEntity::new, ETCHING_SINK);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CleanBenchBlockEntity>> CLEAN_BENCH_ENTITY =
            entity("clean_bench", CleanBenchBlockEntity::new, CLEAN_BENCH);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MaskAlignerBlockEntity>> MASK_ALIGNER_ENTITY =
            entity("mask_aligner", MaskAlignerBlockEntity::new, MASK_ALIGNER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AirFilterBlockEntity>> AIR_FILTER_ENTITY =
            entity("air_filter", AirFilterBlockEntity::new, AIR_FILTER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SiliconRectifierBlockEntity>> SILICON_RECTIFIER_ENTITY =
            entity("silicon_rectifier", SiliconRectifierBlockEntity::new, SILICON_RECTIFIER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SolarPanelBlockEntity>> SOLAR_PANEL_ENTITY =
            entity("solar_panel", SolarPanelBlockEntity::new, SOLAR_PANEL);

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<DopingPelletRecipe>> DOPING_PELLETS =
            TRTRRecipes.SERIALIZERS.register("doping_pellets", () -> new SimpleCraftingRecipeSerializer<>(DopingPelletRecipe::new));

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<PhotoresistRecipe>> PHOTORESIST_MIXING =
            TRTRRecipes.SERIALIZERS.register("photoresist_mixing", () -> new SimpleCraftingRecipeSerializer<>(PhotoresistRecipe::new));

    /** 石英砂在电阻炉里绕着石墨棒化成石英玻璃的温度，K（Bottomley, Paget 1904）。 */
    public static final double FUSED_QUARTZ_K = 2100;
    /** 一块石英玻璃多少 mol 二氧化硅。 */
    public static final double FUSED_QUARTZ_MOL = 10;

    public static void init(IEventBus modBus) {
        SemiconductorSubstances.bootstrap();
        Samples.CRYSTAL.getId();
        Samples.WAFER.getId();
        Chip.CHIP.getId();
        SemiconductorReactions.AQUEOUS.forEach(FluidReactions::append);
        for (var roasting : java.util.List.of(SemiconductorReactions.GERMANIUM_ROASTING, SemiconductorReactions.INDIUM_ROASTING, SemiconductorReactions.GALLIUM_ROASTING)) {
            com.trtr.process.Roasting.registerRoasting(roasting);
        }
        Notebook.registerReactions(SemiconductorReactions.all());
        Compositions.registerDefault(stack -> {
            if (stack.is(PURE_GERMANIUM_DIOXIDE.get())) return Mixture.of(Heat.AMBIENT_K, SemiconductorSubstances.GERMANIUM_DIOXIDE, Lab.GERMANE_BOTTLE_MOL);
            Crystal crystal = stack.get(Samples.CRYSTAL.get());
            return crystal == null ? null : crystal.mixture();
        });
        ElectricFurnaceBlockEntity.registerSoak(new ElectricFurnaceBlockEntity.Soak(charge ->
                charge.amountOf(TRTRSubstances.SILICA) >= 0.99 * charge.totalMoles() && charge.amountOf(TRTRSubstances.SILICA) >= FUSED_QUARTZ_MOL,
                FUSED_QUARTZ_K, charge -> new ItemStack(FUSED_QUARTZ.get(), (int) (charge.amountOf(TRTRSubstances.SILICA) / FUSED_QUARTZ_MOL))));
        Professions.register(new CrystalGrowerJob());
        modBus.addListener(RegisterCapabilitiesEvent.class, SemiconductorModule::capabilities);
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, SemiconductorTooltips::show);
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        port(event, CHLORINATION_BED_ENTITY.get());
        port(event, RECTIFYING_COLUMN_ENTITY.get());
        port(event, SIEMENS_REACTOR_ENTITY.get());
        port(event, ZONE_REFINER_ENTITY.get());
        port(event, CRYSTAL_PULLER_ENTITY.get());
        port(event, WAFER_SAW_ENTITY.get());
        port(event, DIFFUSION_FURNACE_ENTITY.get());
        port(event, ETCHING_SINK_ENTITY.get());
        port(event, CLEAN_BENCH_ENTITY.get());
        port(event, MASK_ALIGNER_ENTITY.get());
        port(event, AIR_FILTER_ENTITY.get());
    }

    private static <T extends BlockEntity & ItemPort.Device> void port(RegisterCapabilitiesEvent event, BlockEntityType<T> type) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, type, (entity, side) -> new ItemPort(entity));
    }

    // —— 物品的造法 ——

    /** 一根棒：单晶和多晶、锗和硅各是一种物品。 */
    public static ItemStack stack(Crystal crystal) {
        boolean silicon = crystal.material() == Semiconductor.SILICON;
        Item item = crystal.single() ? silicon ? SILICON_CRYSTAL.get() : GERMANIUM_CRYSTAL.get() : silicon ? SILICON_ROD.get() : GERMANIUM_BAR.get();
        return Samples.put(new ItemStack(item), crystal);
    }

    public static ItemStack wafer(Wafer wafer) {
        return Samples.put(new ItemStack(wafer.material() == Semiconductor.SILICON ? SILICON_WAFER.get() : GERMANIUM_WAFER.get()), wafer);
    }

    public static ItemStack pellets(Dopant dopant, int count) {
        ItemStack stack = new ItemStack(DOPING_PELLET.get(), count);
        stack.set(DOPANT.get(), dopant);
        return stack;
    }

    public static ItemStack seed(Semiconductor material, double dislocations, int count) {
        ItemStack stack = new ItemStack(material == Semiconductor.SILICON ? SILICON_SEED.get() : GERMANIUM_SEED.get(), count);
        stack.set(SEED.get(), dislocations);
        return stack;
    }

    /** 设备做成了某件事：点亮进度树的一个节点。node 写全：页/节点。 */
    static void milestone(BlockEntity device, String node) {
        ProgressLinks.near(device.getLevel(), device.getBlockPos(), node);
    }

    // —— 登记的助手 ——

    private static DeferredItem<Item> item(String name) {
        return TRTRItems.ITEMS.registerItem(name, Item::new);
    }

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5F).sound(SoundType.METAL).noOcclusion();
    }

    private static BlockBehaviour.Properties glass() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.NONE).strength(0.5F).sound(SoundType.GLASS).noOcclusion();
    }

    private static <B extends Block> DeferredBlock<B> block(String name, Supplier<B> supplier) {
        DeferredBlock<B> block = TRTRBlocks.BLOCKS.register(name, supplier);
        TRTRItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    private static DeferredBlock<LabBlock> lab(String name, VoxelShape shape, int light, BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        return block(name, () -> new LabBlock(metal(), shape, light, factory));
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

    private SemiconductorModule() {}
}
