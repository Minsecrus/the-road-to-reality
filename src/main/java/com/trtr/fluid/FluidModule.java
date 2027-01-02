package com.trtr.fluid;

import java.util.EnumMap;
import java.util.Map;

import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.FluidSubstances;
import com.trtr.crafting.KilnRecipes;
import com.trtr.module.Module;
import com.trtr.process.Brines;
import com.trtr.process.MaterialCompatibility.Material;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 流体模块（docs/018「流体」「气体」「自动化」，接口见 docs/027）：
 * 溶液、容器、单元操作、管道与泵、气路与空气、传感器。规则在 com.trtr.chem 与 com.trtr.process。
 */
@Module
public final class FluidModule {
    /** 容器里的溶液（物品上）。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<FluidContent>> FLUID =
            TRTRComponents.COMPONENTS.registerComponentType("fluid",
                    builder -> builder.persistent(FluidContent.CODEC).networkSynchronized(FluidContent.STREAM_CODEC));

    /** 气体毒性是否作用于玩家。 */
    public static final GameRules.Key<GameRules.BooleanValue> RULE_GAS_HAZARDS =
            GameRules.register("trtrGasHazards", GameRules.Category.PLAYER, GameRules.BooleanValue.create(true));

    private static final Map<VesselKind, DeferredBlock<VesselBlock>> VESSELS = new EnumMap<>(VesselKind.class);
    private static final Map<VesselKind, DeferredItem<? extends BlockItem>> VESSEL_ITEMS = new EnumMap<>(VesselKind.class);

    static {
        for (VesselKind kind : VesselKind.values()) {
            DeferredBlock<VesselBlock> block = TRTRBlocks.BLOCKS.register(kind.id(), () -> kind == VesselKind.RETORT
                    ? new RetortBlock(properties(kind.material())) : kind == VesselKind.FILTER_RACK
                    ? new FilterRackBlock(properties(kind.material())) : kind == VesselKind.GLAZED_JAR
                    ? new GlazedJarBlock(kind, properties(kind.material())) : kind == VesselKind.ENAMELLED_TANK
                    ? new EnamelledTankBlock(kind, properties(kind.material())) : new VesselBlock(kind, properties(kind.material())));
            VESSELS.put(kind, block);
            if (kind == VesselKind.EARTHEN_JAR || kind == VesselKind.CAST_IRON_POT) {
                continue; // placed from, and broken back into, the bronze module's jar / the ironworks casting
            }
            VESSEL_ITEMS.put(kind, kind.portable()
                    ? TRTRItems.ITEMS.register(kind.id(), () -> new VesselBlockItem(block.get(), new Item.Properties().stacksTo(16)))
                    : TRTRItems.ITEMS.registerSimpleBlockItem(block));
        }
    }

    public static final DeferredBlock<Block> CONDENSER = simple("condenser", Material.COPPER, Block.box(1, 0, 1, 15, 16, 15));
    public static final DeferredBlock<PipeBlock> WOODEN_TROUGH = pipe("wooden_trough", 60, Material.WOOD, true);
    public static final DeferredBlock<PipeBlock> CERAMIC_PIPE = pipe("ceramic_pipe", 50, Material.GLAZED, false);
    public static final DeferredBlock<PipeBlock> LEAD_PIPE = pipe("lead_pipe", 50, Material.LEAD, false);
    public static final DeferredBlock<PipeBlock> CAST_IRON_PIPE = pipe("cast_iron_pipe", 80, Material.CAST_IRON, false);
    public static final DeferredBlock<ValveBlock> VALVE = withItem("valve", () -> new ValveBlock.Hand(properties(Material.IRON)));
    public static final DeferredBlock<ValveBlock> REDSTONE_VALVE = withItem("redstone_valve", () -> new ValveBlock(properties(Material.IRON), true));
    public static final DeferredBlock<PumpBlock> PUMP = withItem("pump", () -> new PumpBlock(properties(Material.IRON)));
    /** 管路浸在水里、或者往外放水的那一头。 */
    public static final DeferredBlock<PipeMouthBlock> PIPE_MOUTH = withItem("pipe_mouth", () -> new PipeMouthBlock(properties(Material.WOOD)));
    public static final DeferredBlock<Block> CHIMNEY = simple("chimney", Material.GLAZED, Block.box(2, 0, 2, 14, 16, 14));
    public static final DeferredBlock<FlueBlock> FLUE = withItem("flue", () -> new FlueBlock(properties(Material.GLAZED)));
    public static final DeferredBlock<GasPipeBlock> GAS_PIPE = withItem("gas_pipe", () -> new GasPipeBlock(properties(Material.IRON)));
    public static final DeferredBlock<GasHolderBlock> GAS_HOLDER = withItem("gas_holder", () -> new GasHolderBlock(properties(Material.IRON)));
    public static final DeferredBlock<SensorBlock> FLOAT_SWITCH = withItem("float_switch",
            () -> new SensorBlock(properties(Material.WOOD), SensorBlock.Kind.FLOAT));
    public static final DeferredBlock<SensorBlock> HYDROMETER_SWITCH = withItem("hydrometer_switch",
            () -> new SensorBlock(properties(Material.GLASS), SensorBlock.Kind.HYDROMETER));
    public static final DeferredBlock<SensorBlock> PRESSURE_SWITCH = withItem("pressure_switch",
            () -> new PressureSwitchBlock(properties(Material.IRON)));
    /** 测温塞与料位探杆（docs/018 自动化）。 */
    public static final DeferredBlock<SensorBlock> THERMO_PLUG = withItem("thermo_plug",
            () -> new ThermoPlugBlock(properties(Material.GLAZED)));
    public static final DeferredBlock<SensorBlock> STOCK_ROD = withItem("stock_rod",
            () -> new SensorBlock(properties(Material.IRON), SensorBlock.Kind.STOCK));
    /** 给料机（docs/018 自动化执行器）。 */
    public static final DeferredBlock<FeederBlock> FEEDER = withItem("feeder", () -> new FeederBlock(properties(Material.IRON)));

    public static final DeferredItem<Item> FILTER_CLOTH = com.trtr.life.LifeModule.FILTER_CLOTH;
    /** 晶体、滤饼、烟道灰：成分随批次，带成分组件。 */
    /** 陶缸坯、陶管坯：和石灰模块的缸坯一个温度烧成炻器。 */
    public static final DeferredItem<Item> RAW_STONEWARE_VAT = TRTRItems.ITEMS.registerItem("raw_stoneware_vat", Item::new);
    public static final DeferredItem<Item> RAW_CERAMIC_PIPE = TRTRItems.ITEMS.registerItem("raw_ceramic_pipe", Item::new);
    public static final DeferredItem<Item> CRYSTALS = TRTRItems.ITEMS.registerItem("crystals", Item::new);
    /** 草木灰：淋洗得钾碱。与石灰模块窑里攒下的是同一种物品（原先的 hearth_ash 已并入）。 */
    public static final DeferredItem<Item> HEARTH_ASH = com.trtr.lime.LimeModule.WOOD_ASH;
    public static final DeferredItem<Item> UNFIRED_GLAZED_JAR = TRTRItems.ITEMS.registerItem("unfired_glazed_jar", Item::new,
            new Item.Properties().stacksTo(16));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<VesselBlockEntity>> VESSEL =
            TRTRBlockEntities.TYPES.register("vessel", () -> BlockEntityType.Builder.of(VesselBlockEntity::new,
                    VESSELS.values().stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PumpBlockEntity>> PUMP_ENTITY =
            TRTRBlockEntities.TYPES.register("pump", () -> BlockEntityType.Builder.of(PumpBlockEntity::new, PUMP.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PipeMouthBlockEntity>> PIPE_MOUTH_ENTITY =
            TRTRBlockEntities.TYPES.register("pipe_mouth", () -> BlockEntityType.Builder.of(PipeMouthBlockEntity::new, PIPE_MOUTH.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ValveBlockEntity>> VALVE_ENTITY =
            TRTRBlockEntities.TYPES.register("valve", () -> BlockEntityType.Builder.of(ValveBlockEntity::new, VALVE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FlueBlockEntity>> FLUE_ENTITY =
            TRTRBlockEntities.TYPES.register("flue", () -> BlockEntityType.Builder.of(FlueBlockEntity::new, FLUE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GasHolderBlockEntity>> GAS_HOLDER_ENTITY =
            TRTRBlockEntities.TYPES.register("gas_holder", () -> BlockEntityType.Builder.of(GasHolderBlockEntity::new, GAS_HOLDER.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FeederBlock.Entity>> FEEDER_ENTITY =
            TRTRBlockEntities.TYPES.register("feeder", () -> BlockEntityType.Builder.of(FeederBlock.Entity::new, FEEDER.get()).build(null));

    public static VesselBlock block(VesselKind kind) {
        return VESSELS.get(kind).get();
    }

    /** 容器对应的物品；陶罐方块没有自己的物品（用青铜模块的陶罐），返回 null。 */
    public static Item item(VesselKind kind) {
        DeferredItem<? extends BlockItem> item = VESSEL_ITEMS.get(kind);
        return item == null ? null : item.get();
    }

    private static BlockBehaviour.Properties properties(Material material) {
        BlockBehaviour.Properties properties = BlockBehaviour.Properties.of().strength(1.5F).noOcclusion();
        return switch (material) {
            case WOOD -> properties.mapColor(MapColor.WOOD).sound(SoundType.WOOD);
            case LEAD, IRON, CAST_IRON, COPPER, STAINLESS, GALVANIZED, PLATINUM ->
                    properties.mapColor(MapColor.METAL).sound(SoundType.METAL);
            case GLASS, BOROSILICATE -> properties.mapColor(MapColor.NONE).sound(SoundType.GLASS);
            default -> properties.mapColor(MapColor.TERRACOTTA_ORANGE).sound(SoundType.STONE);
        };
    }

    private static <T extends Block> DeferredBlock<T> withItem(String name, java.util.function.Supplier<T> block) {
        DeferredBlock<T> registered = TRTRBlocks.BLOCKS.register(name, block);
        TRTRItems.ITEMS.registerSimpleBlockItem(registered);
        return registered;
    }

    private static DeferredBlock<Block> simple(String name, Material material, VoxelShape shape) {
        return withItem(name, () -> new com.trtr.life.LifeBlocks.SmallBlock(properties(material), shape));
    }

    private static DeferredBlock<PipeBlock> pipe(String name, int millimetres, Material material, boolean gravityOnly) {
        return withItem(name, () -> new PipeBlock(properties(material), millimetres, material, gravityOnly));
    }

    public static void init(IEventBus modBus) {
        com.trtr.measure.Measures.register(FluidTransport::measure);
        StainlessSteel.init();
        WaterPails.TYPES.register(modBus);
        FluidSubstances.all();
        FluidReactions.all();
        KilnRecipes.register(new GlazedJarFiring());
        KilnRecipes.register(new StonewareFiring());
    }

    /** 炻器缸、陶管的坯：烧到炻器温度。 */
    private static final class StonewareFiring implements KilnRecipes.Rule {
        @Override
        public boolean accepts(ItemStack stack) {
            return stack.is(RAW_STONEWARE_VAT.get()) || stack.is(RAW_CERAMIC_PIPE.get());
        }

        @Override
        public ItemStack result(ItemStack stack, double temperatureK) {
            if (!com.trtr.process.LimeRules.wareMatures(null, temperatureK)) return null;
            return new ItemStack(stack.is(RAW_CERAMIC_PIPE.get()) ? CERAMIC_PIPE.get() : block(VesselKind.STONEWARE_VAT), stack.getCount());
        }
    }

    /** 上了灰釉的陶罐坯：烧到灰釉成熟的温度（process.LimeRules.Glaze）成釉陶罐，和上灰釉的缸同一个数。 */
    private static final class GlazedJarFiring implements KilnRecipes.Rule {
        @Override
        public boolean accepts(ItemStack stack) {
            return stack.is(UNFIRED_GLAZED_JAR.get());
        }

        @Override
        public ItemStack result(ItemStack stack, double temperatureK) {
            return !com.trtr.process.LimeRules.wareMatures(com.trtr.process.LimeRules.Glaze.ASH, temperatureK) ? null : new ItemStack(item(VesselKind.GLAZED_JAR), stack.getCount());
        }
    }

    private FluidModule() {}
}
