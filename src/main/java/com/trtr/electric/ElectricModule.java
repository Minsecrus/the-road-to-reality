package com.trtr.electric;

import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import com.mojang.serialization.Codec;
import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.TRTRRecipes;
import com.trtr.chem.ElectricReactions;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solubility;
import com.trtr.chem.Substance;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.module.Module;
import com.trtr.power.MachineBlock;
import com.trtr.process.Conductors;
import com.trtr.process.ElectricHeat;
import com.trtr.process.MachineLosses;
import com.trtr.process.Plating;
import com.trtr.process.ProductForm;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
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
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 电与电解（docs/014 M4c，docs/018 电）：电网方块、电源、电解槽、电镀、电热、电报和电灯。
 * 结算规则在 network.ElectricSettlement，电化学与导体的数值在 process.Electrolysis / Conductors /
 * ElectricSources / Plating / ElectricHeat，这个包只负责把它们接到方块上。
 */
@Module
public final class ElectricModule {
    private static final VoxelShape FULL = Block.box(0, 0, 0, 16, 16, 16);
    private static final VoxelShape WIRE_SHAPE = Block.box(5, 5, 5, 11, 11, 11);
    private static final VoxelShape BAR_SHAPE = Block.box(3, 3, 3, 13, 13, 13);
    private static final VoxelShape SWITCH_SHAPE = Block.box(1, 0, 1, 15, 11, 15);
    private static final VoxelShape METER_SHAPE = Block.box(1, 0, 2, 15, 15, 14);
    private static final VoxelShape PILE_SHAPE = Block.box(3, 0, 3, 13, 15, 13);
    private static final VoxelShape JAR_SHAPE = Block.box(2.5, 0, 2.5, 13.5, 15, 13.5);
    private static final VoxelShape TELEGRAPH_SHAPE = Block.box(1, 0, 1, 15, 11, 15);
    private static final VoxelShape BULB_SHAPE = Block.box(4, 0, 4, 12, 14, 12);
    private static final VoxelShape PUMP_SHAPE = Block.box(1, 0, 3, 15, 16, 13);
    private static final VoxelShape LANTERN_SHAPE = Block.box(3, 0, 3, 13, 16, 13);

    /** 工件上的镀层：copper、nickel、silver、gold、zinc（process.Plating.Metal 的 id）。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> PLATING =
            TRTRComponents.COMPONENTS.registerComponentType("plating",
                    builder -> builder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));

    /** 发电机、电动机绕组的金属。不用成分组件：带成分的物品按成分计价、熔炼。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Composition>> WINDING =
            TRTRComponents.COMPONENTS.registerComponentType("winding",
                    builder -> builder.persistent(Composition.CODEC).networkSynchronized(Composition.STREAM_CODEC));
    /** 发电机、电动机铁芯的损耗系数：熟铁 1，硅钢片一半（chem.AlloySteel.coreLossFactor）。没有这个组件按 1 算。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Double>> CORE_LOSS =
            TRTRComponents.COMPONENTS.registerComponentType("core_loss",
                    builder -> builder.persistent(com.mojang.serialization.Codec.DOUBLE).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.DOUBLE));
    /** 直流机器的电刷磨了多少、是铜的还是石墨的；新的铜刷子不记。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<WoundMachineBlockEntity.Brushes>> BRUSHES =
            TRTRComponents.COMPONENTS.registerComponentType("brushes", builder -> builder.persistent(WoundMachineBlockEntity.Brushes.CODEC)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.fromCodec(WoundMachineBlockEntity.Brushes.CODEC)));
    /** 拆下来的电机、线圈受过的潮、老到几成、烧没烧过。没有这个组件是新的。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<DeviceInsulation.State>> INSULATION_STATE =
            TRTRComponents.COMPONENTS.registerComponentType("insulation_state",
                    builder -> builder.persistent(DeviceInsulation.State.CODEC).networkSynchronized(DeviceInsulation.State.STREAM_CODEC));
    /** 拆下来的电池：电和酸都还在里面。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CellContents>> CELL_CONTENTS =
            TRTRComponents.COMPONENTS.registerComponentType("cell_contents",
                    builder -> builder.persistent(CellContents.CODEC).networkSynchronized(CellContents.STREAM_CODEC));

    // —— 物品 ——
    /** 电解、熔炼出来的一块金属：是什么、有多少都在成分组件里。 */
    public static final DeferredItem<Item> METAL_BUTTON = TRTRItems.ITEMS.registerItem("metal_button", Item::new);
    public static final DeferredItem<Item> ANODE_SLIME = TRTRItems.ITEMS.registerItem("anode_slime", Item::new);
    /** 瓷泥坯：高岭土或耐火黏土掺燧石粉，要砌筑的窑鼓风烧到 1650 K 才瓷化（docs/017）。 */
    public static final double PORCELAIN_K = 1650;
    public static final DeferredItem<Item> RAW_PORCELAIN_INSULATOR = TRTRItems.ITEMS.registerItem("raw_porcelain_insulator", Item::new);
    public static final DeferredItem<Item> PORCELAIN_INSULATOR = TRTRItems.ITEMS.registerItem("porcelain_insulator", Item::new);
    public static final DeferredItem<Item> DRAW_PLATE = TRTRItems.ITEMS.registerItem("draw_plate", Item::new,
            new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> FUSE_LINK = TRTRItems.ITEMS.registerItem("fuse_link", Item::new);
    /** 干电池、用完的干电池，和拿它点的手提电灯。 */
    public static final DeferredItem<Item> DRY_CELL = TRTRItems.ITEMS.registerItem("dry_cell", Item::new,
            new Item.Properties().durability(DryCells.STEPS).setNoRepair());
    public static final DeferredItem<Item> SPENT_DRY_CELL = TRTRItems.ITEMS.registerItem("spent_dry_cell", Item::new);
    public static final DeferredItem<HandLampItem> HAND_LAMP = TRTRItems.ITEMS.registerItem("hand_lamp", HandLampItem::new,
            new Item.Properties().durability(DryCells.STEPS).component(net.minecraft.core.component.DataComponents.DAMAGE, DryCells.STEPS).setNoRepair());
    /** 灯盒里有没有电池（用完的也算）。 */
    public static final DeferredHolder<net.minecraft.core.component.DataComponentType<?>, net.minecraft.core.component.DataComponentType<Boolean>> LOADED =
            com.trtr.TRTRComponents.COMPONENTS.registerComponentType("dry_cell_loaded", builder -> builder
                    .persistent(com.mojang.serialization.Codec.BOOL).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.BOOL));
    public static final DeferredItem<Item> GREEN_ELECTRODE = TRTRItems.ITEMS.registerItem("green_electrode", Item::new);
    public static final DeferredItem<Item> GRAPHITE_ELECTRODE = TRTRItems.ITEMS.registerItem("graphite_electrode", Item::new);

    /** 棉线或麻线夹在炭粉里用泥封严：入窑烧成碳丝（{@link #CARBON_FILAMENT}）。 */
    public static final DeferredItem<Item> FILAMENT_PACK = TRTRItems.ITEMS.registerItem("filament_pack", Item::new);
    public static final DeferredItem<Item> CARBON_FILAMENT = TRTRItems.ITEMS.registerItem("carbon_filament", Item::new);
    /** 隔着空气把线烧成炭的温度，K。 */
    public static final double FILAMENT_K = 1000;

    // —— 电网 ——
    public static final DeferredBlock<ElectricBlock> OVERHEAD_WIRE = conductor("overhead_wire", ConductorBlockEntity.Kind.WIRE, WIRE_SHAPE, true);
    public static final DeferredBlock<ElectricBlock> BUSBAR = conductor("busbar", ConductorBlockEntity.Kind.BUSBAR, BAR_SHAPE, true);
    public static final DeferredBlock<ElectricBlock> KNIFE_SWITCH = interrupter("knife_switch", ConductorBlockEntity.Kind.SWITCH, SWITCH_SHAPE);
    public static final DeferredBlock<ElectricBlock> FUSE_BOX = interrupter("fuse_box", ConductorBlockEntity.Kind.FUSE, SWITCH_SHAPE);
    public static final DeferredBlock<ElectricBlock> AMMETER = conductor("ammeter", ConductorBlockEntity.Kind.AMMETER, METER_SHAPE, false);
    public static final DeferredBlock<ElectricBlock> VOLTMETER = conductor("voltmeter", ConductorBlockEntity.Kind.VOLTMETER, METER_SHAPE, false);
    /** 电流继电器与接触器（docs/018 自动化）。 */
    public static final DeferredBlock<ElectricBlock> CURRENT_RELAY = conductor("current_relay", ConductorBlockEntity.Kind.RELAY, METER_SHAPE, false);
    public static final DeferredBlock<ElectricBlock> CONTACTOR = interrupter("contactor", ConductorBlockEntity.Kind.CONTACTOR, SWITCH_SHAPE);

    /** 漏电继电器：量来去两根线的电流差多少。 */
    public static final DeferredBlock<ElectricBlock> LEAKAGE_RELAY = conductor("leakage_relay", ConductorBlockEntity.Kind.LEAKAGE, METER_SHAPE, false);
    /** 电度表：一路用了多少电、最大多少、停过多久。 */
    public static final DeferredBlock<ElectricBlock> ENERGY_METER = conductor("energy_meter", ConductorBlockEntity.Kind.ENERGY, METER_SHAPE, false);
    public static final DeferredBlock<ElectricBlock> EARTH_ELECTRODE = electric("earth_electrode", EarthElectrodeBlockEntity.Kind.EARTH_ELECTRODE,
            Block.box(5, 0, 5, 11, 9, 11), EarthElectrodeBlockEntity::new);
    /** 摇表：量绝缘电阻和接地电阻。 */
    public static final DeferredItem<InsulationTesterItem> INSULATION_TESTER = TRTRItems.ITEMS.registerItem("insulation_tester", InsulationTesterItem::new,
            new Item.Properties().stacksTo(1));

    // —— 电源 ——
    public static final DeferredBlock<ElectricBlock> VOLTAIC_PILE = electric("voltaic_pile", BatteryBlockEntity.Kind.PILE, PILE_SHAPE, BatteryBlockEntity::new);
    public static final DeferredBlock<ElectricBlock> DANIELL_CELL = electric("daniell_cell", BatteryBlockEntity.Kind.DANIELL, JAR_SHAPE, BatteryBlockEntity::new);
    public static final DeferredBlock<ElectricBlock> LEAD_ACID_BATTERY = electric("lead_acid_battery", BatteryBlockEntity.Kind.LEAD_ACID, FULL, BatteryBlockEntity::new);
    public static final DeferredBlock<MachineBlock> DYNAMO = machine("dynamo", DynamoBlockEntity::new);
    public static final DeferredBlock<MachineBlock> ELECTRIC_MOTOR = machine("electric_motor", MotorBlockEntity::new);
    public static final DeferredBlock<MachineBlock> WATER_TURBINE = machine("water_turbine", TurbineBlockEntity::new);

    // —— 交流 ——
    public static final DeferredBlock<MachineBlock> ALTERNATOR = machine("alternator", AlternatorBlockEntity::new);
    public static final DeferredBlock<MachineBlock> INDUCTION_MOTOR = machine("induction_motor", InductionMotorBlockEntity::new);
    public static final DeferredBlock<CoilBlock> TRANSFORMER_COIL = withItem("transformer_coil",
            () -> new CoilBlock(metal(), CapacitorBankBlockEntity.Kind.TRANSFORMER, FULL, TransformerCoilBlockEntity::new));
    public static final DeferredBlock<CoilBlock> MERCURY_RECTIFIER = withItem("mercury_rectifier",
            () -> new RectifierBlock(metal(), CapacitorBankBlockEntity.Kind.RECTIFIER, FULL, RectifierBlockEntity::new));
    public static final DeferredBlock<ElectricBlock> CAPACITOR_BANK = electric("capacitor_bank", CapacitorBankBlockEntity.Kind.CAPACITOR, FULL, CapacitorBankBlockEntity::new);
    public static final DeferredBlock<SynchroscopeBlock> SYNCHROSCOPE = withItem("synchroscope", () -> new SynchroscopeBlock(metal()));

    // —— 电解槽 ——
    public static final DeferredBlock<ElectricBlock> COPPER_REFINING_CELL = cell("copper_refining_cell", CellBlockEntity.Kind.COPPER_REFINING);
    public static final DeferredBlock<ElectricBlock> ZINC_ELECTROWINNING_CELL = cell("zinc_electrowinning_cell", CellBlockEntity.Kind.ZINC_WINNING);
    public static final DeferredBlock<ElectricBlock> WATER_ELECTROLYSER = cell("water_electrolyser", CellBlockEntity.Kind.WATER);
    public static final DeferredBlock<ElectricBlock> DIAPHRAGM_CELL = cell("diaphragm_cell", CellBlockEntity.Kind.DIAPHRAGM);
    public static final DeferredBlock<ElectricBlock> MERCURY_CELL = cell("mercury_cell", CellBlockEntity.Kind.MERCURY);
    public static final DeferredBlock<ElectricBlock> DOWNS_CELL = hot("downs_cell", CellBlockEntity.Kind.DOWNS, CellBlockEntity::new, 6);
    public static final DeferredBlock<ElectricBlock> MAGNESIUM_CELL = hot("magnesium_cell", CellBlockEntity.Kind.MAGNESIUM, CellBlockEntity::new, 6);
    public static final DeferredBlock<ElectricBlock> HALL_HEROULT_CELL = hot("hall_heroult_cell", CellBlockEntity.Kind.HALL_HEROULT, CellBlockEntity::new, 6);
    public static final DeferredBlock<ElectricBlock> PLATING_BATH = cell("plating_bath", CellBlockEntity.Kind.PLATING);

    // —— 电热 ——
    public static final DeferredBlock<ElectricBlock> RESISTANCE_FURNACE = withItem("resistance_furnace", () -> new RodFurnaceBlock(metal(), ElectricFurnaceBlockEntity.Kind.RESISTANCE, FULL, 9));
    public static final DeferredBlock<ElectricBlock> ARC_FURNACE = hot("arc_furnace",
            ElectricFurnaceBlockEntity.Kind.ARC, ElectricFurnaceBlockEntity::new, 13);

    // —— 通信与照明 ——
    public static final DeferredBlock<ElectricBlock> TELEGRAPH = electric("telegraph", ApplianceBlockEntity.Kind.TELEGRAPH, TELEGRAPH_SHAPE, ApplianceBlockEntity::new);
    public static final DeferredBlock<LampBlock> INCANDESCENT_LAMP = withItem("incandescent_lamp",
            () -> new LampBlock(metal(), ApplianceBlockEntity.Kind.INCANDESCENT_LAMP, BULB_SHAPE, ApplianceBlockEntity::new));
    public static final DeferredBlock<LampBlock> ARC_LAMP = withItem("arc_lamp",
            () -> new LampBlock(metal(), ApplianceBlockEntity.Kind.ARC_LAMP, LANTERN_SHAPE, ApplianceBlockEntity::new));

    /** 装好碳丝、还没抽气的灯：要先过真空泵。 */
    public static final DeferredBlock<LampBlock> AIR_FILLED_LAMP = withItem("air_filled_lamp",
            () -> new LampBlock(metal(), ApplianceBlockEntity.Kind.AIR_FILLED_LAMP, BULB_SHAPE, ApplianceBlockEntity::new));
    public static final DeferredBlock<MachineBlock> MERCURY_VACUUM_PUMP = withItem("mercury_vacuum_pump",
            () -> new MachineBlock(metal(), PUMP_SHAPE, VacuumPumpBlockEntity::new));

    // —— 方块实体 ——
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ConductorBlockEntity>> CONDUCTOR_ENTITY =
            entity("electric_conductor", ConductorBlockEntity::new, OVERHEAD_WIRE, BUSBAR, KNIFE_SWITCH, FUSE_BOX, AMMETER, VOLTMETER,
                    CURRENT_RELAY, CONTACTOR, LEAKAGE_RELAY, ENERGY_METER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EarthElectrodeBlockEntity>> EARTH_ELECTRODE_ENTITY =
            entity("earth_electrode", EarthElectrodeBlockEntity::new, EARTH_ELECTRODE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BatteryBlockEntity>> BATTERY_ENTITY =
            entity("electric_battery", BatteryBlockEntity::new, VOLTAIC_PILE, DANIELL_CELL, LEAD_ACID_BATTERY);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DynamoBlockEntity>> DYNAMO_ENTITY =
            entity("dynamo", DynamoBlockEntity::new, DYNAMO);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MotorBlockEntity>> MOTOR_ENTITY =
            entity("electric_motor", MotorBlockEntity::new, ELECTRIC_MOTOR);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AlternatorBlockEntity>> ALTERNATOR_ENTITY =
            entity("alternator", AlternatorBlockEntity::new, ALTERNATOR);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<InductionMotorBlockEntity>> INDUCTION_MOTOR_ENTITY =
            entity("induction_motor", InductionMotorBlockEntity::new, INDUCTION_MOTOR);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TransformerCoilBlockEntity>> TRANSFORMER_ENTITY =
            entity("transformer_coil", TransformerCoilBlockEntity::new, TRANSFORMER_COIL);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RectifierBlockEntity>> RECTIFIER_ENTITY =
            entity("mercury_rectifier", RectifierBlockEntity::new, MERCURY_RECTIFIER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CapacitorBankBlockEntity>> CAPACITOR_ENTITY =
            entity("capacitor_bank", CapacitorBankBlockEntity::new, CAPACITOR_BANK);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SynchroscopeBlockEntity>> SYNCHROSCOPE_ENTITY =
            entity("synchroscope", SynchroscopeBlockEntity::new, SYNCHROSCOPE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TurbineBlockEntity>> TURBINE_ENTITY =
            entity("water_turbine", TurbineBlockEntity::new, WATER_TURBINE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CellBlockEntity>> CELL_ENTITY =
            entity("electrolytic_cell", CellBlockEntity::new, COPPER_REFINING_CELL, ZINC_ELECTROWINNING_CELL, WATER_ELECTROLYSER,
                    DIAPHRAGM_CELL, MERCURY_CELL, DOWNS_CELL, MAGNESIUM_CELL, HALL_HEROULT_CELL, PLATING_BATH);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ElectricFurnaceBlockEntity>> FURNACE_ENTITY =
            entity("electric_furnace", ElectricFurnaceBlockEntity::new, RESISTANCE_FURNACE, ARC_FURNACE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ApplianceBlockEntity>> APPLIANCE_ENTITY =
            entity("electric_appliance", ApplianceBlockEntity::new, TELEGRAPH, INCANDESCENT_LAMP, ARC_LAMP, AIR_FILLED_LAMP);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<VacuumPumpBlockEntity>> VACUUM_PUMP_ENTITY =
            entity("mercury_vacuum_pump", VacuumPumpBlockEntity::new, MERCURY_VACUUM_PUMP);

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ConductorRecipe>> CONDUCTOR_DRAWING =
            TRTRRecipes.SERIALIZERS.register("conductor_drawing", () -> new SimpleCraftingRecipeSerializer<>(ConductorRecipe::new));

    public static final DeferredHolder<RecipeSerializer<?>, WoundMachineRecipe.Serializer> WOUND_MACHINE =
            TRTRRecipes.SERIALIZERS.register("wound_machine", WoundMachineRecipe.Serializer::new);

    /** 有一行用法提示的物品（tooltip.trtr.&lt;id&gt;）。 */
    private static final Set<String> HINTS = Set.of("overhead_wire", "busbar", "knife_switch", "fuse_box", "ammeter", "voltmeter",
            "voltaic_pile", "daniell_cell", "lead_acid_battery", "dynamo", "electric_motor", "water_turbine",
            "copper_refining_cell", "zinc_electrowinning_cell", "water_electrolyser", "diaphragm_cell", "mercury_cell",
            "downs_cell", "magnesium_cell", "hall_heroult_cell", "plating_bath", "resistance_furnace", "arc_furnace",
            "telegraph", "incandescent_lamp", "arc_lamp", "draw_plate", "fuse_link", "green_electrode", "graphite_electrode",
            "anode_slime", "air_filled_lamp", "mercury_vacuum_pump", "filament_pack", "dry_cell", "spent_dry_cell",
            "alternator", "induction_motor", "transformer_coil", "mercury_rectifier", "capacitor_bank", "synchroscope", "leakage_relay", "earth_electrode", "energy_meter");

    public static void init(IEventBus modBus) {
        ElectricSubstances.all();
        // 电表带在身上就能夹在线上读数。
        com.trtr.knowledge.InstrumentReach.registerItem(com.trtr.process.Instrument.AMMETER, stack -> stack.is(AMMETER.asItem()));
        com.trtr.knowledge.InstrumentReach.registerItem(com.trtr.process.Instrument.VOLTMETER, stack -> stack.is(VOLTMETER.asItem()));
        com.trtr.chem.Oils.bootstrap();
        ElectricReactions.all();
        DryCells.bootstrap();
        KilnRecipes.register(new KilnRecipes.Rule() {
            @Override
            public boolean accepts(ItemStack stack) {
                return stack.is(RAW_PORCELAIN_INSULATOR.get());
            }

            @Override
            public ItemStack result(ItemStack stack, double temperatureK) {
                return temperatureK < PORCELAIN_K ? null : new ItemStack(PORCELAIN_INSULATOR.get(), stack.getCount());
            }
        });
        // 工业陶瓷统一烧结：瓷瓶坯也可与碳化硅、氧化铝陶瓷坯一样在电阻炉中烧结。
        ElectricFurnaceBlockEntity.registerFiring(RAW_PORCELAIN_INSULATOR, PORCELAIN_K, PORCELAIN_INSULATOR);
        KilnRecipes.register(new KilnRecipes.Rule() {
            @Override
            public boolean accepts(ItemStack stack) {
                return stack.is(FILAMENT_PACK.get());
            }

            @Override
            public ItemStack result(ItemStack stack, double temperatureK) {
                return temperatureK < FILAMENT_K ? null : new ItemStack(CARBON_FILAMENT.get(), stack.getCount());
            }
        });
        // Salts the cells and plating baths keep in solution (g per 100 g of water at 293 K and 373 K).
        soluble(ElectricSubstances.ZINC_SULFATE, 54, 60);
        soluble(ElectricSubstances.NICKEL_SULFATE, 40, 77);
        soluble(ElectricSubstances.SILVER_NITRATE, 216, 733);
        soluble(ElectricSubstances.CHLOROAURIC_ACID, 350, 350);
        soluble(ElectricSubstances.GLUCOSE, 91, 560);
        soluble(ElectricSubstances.GLUCONIC_ACID, 100, 300);
        com.trtr.chem.FluidReactions.append(ElectricReactions.SILVER_IN_NITRIC);
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, ElectricModule::tooltip);
    }

    private static void soluble(Substance substance, double cold, double hot) {
        if (!Solubility.isSoluble(substance)) Solubility.register(substance, cold, hot);
    }

    private static void tooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
            event.getToolTip().add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
        }
        CellContents contents = stack.get(CELL_CONTENTS.get());
        if (contents != null && contents.filled()) {
            event.getToolTip().add(Component.translatable("sense.trtr.battery." + (contents.joules() > 0 ? "resting" : "flat"))
                    .append(event.getEntity() == null ? Component.empty()
                            : com.trtr.knowledge.Senses.density(event.getEntity(), com.trtr.process.ElectricSources.leadAcidDensity(
                                    contents.joules() / com.trtr.process.ElectricSources.LEAD_ACID_JOULES)))
                    .withStyle(ChatFormatting.DARK_AQUA));
        }
        if (stack.is(OVERHEAD_WIRE.asItem()) || stack.is(BUSBAR.asItem())) {
            event.getToolTip().add(Component.translatable("tooltip.trtr.conductor_resistance", String.format(java.util.Locale.ROOT,
                    "%.1f", MaterialProperties.relativeResistance(Compositions.of(stack)))).withStyle(ChatFormatting.DARK_AQUA));
        }
        if (stack.is(DYNAMO.asItem()) || stack.is(ELECTRIC_MOTOR.asItem()) || stack.is(ALTERNATOR.asItem()) || stack.is(INDUCTION_MOTOR.asItem())) {
            double resistance = MachineLosses.windingResistance(stack.getOrDefault(WINDING.get(), Composition.EMPTY).toMixture());
            event.getToolTip().add(Component.translatable("tooltip.trtr.winding",
                    String.format(java.util.Locale.ROOT, "%.1f", resistance),
                    Math.round(MachineLosses.efficiency(resistance, stack.getOrDefault(CORE_LOSS.get(), 1.0), MachineLosses.REFERENCE_WATTS) * 100)).withStyle(ChatFormatting.DARK_AQUA));
        }
        if (stack.is(METAL_BUTTON.get()) || stack.is(ANODE_SLIME.get())) {
            event.getToolTip().add(Component.translatable("tooltip.trtr.metal_amount", String.format(java.util.Locale.ROOT,
                    "%.3f", Compositions.of(stack).totalMoles())).withStyle(ChatFormatting.DARK_AQUA));
        }
        if (stack.is(com.trtr.forge.ForgeModule.IRON_PLATE.get())) {
            double core = com.trtr.chem.AlloySteel.coreLossFactor(Compositions.of(stack));
            if (core < 0.95) {
                event.getToolTip().add(Component.translatable("tooltip.trtr.silicon_steel", String.format(java.util.Locale.ROOT, "%.0f",
                        100 * core)).withStyle(ChatFormatting.DARK_AQUA));
            }
        }
        Plating.Metal plating = plating(stack);
        if (plating != null) {
            event.getToolTip().add(Component.translatable("tooltip.trtr.plating",
                    Component.translatable("substance.trtr." + plating.metal().id())).withStyle(ChatFormatting.GOLD));
        }
    }

    /** 这件物品的镀层；没镀过返回 null。 */
    public static Plating.Metal plating(ItemStack stack) {
        String id = stack.get(PLATING.get());
        return id == null ? null : Plating.Metal.byId(id);
    }

    /** 一块金属：成分就是 metal，名字取其中质量最多的那种，叫锭、珠还是罐见 {@link ProductForm}。 */
    public static ItemStack metal(Mixture metal) {
        ItemStack stack = Compositions.with(METAL_BUTTON.get(), metal);
        Substance main = ProductForm.mainByMass(metal);
        String alloy = ProductForm.ferroalloy(metal);
        if (alloy != null) {
            stack.set(DataComponents.ITEM_NAME, Component.translatable("item.trtr.ferroalloy." + alloy));
        } else if (main != null) {
            stack.set(DataComponents.ITEM_NAME, Component.translatable("item.trtr.form." + ProductForm.ofMetal(metal).id(),
                    Component.translatable("substance.trtr." + main.id())));
        }
        return stack;
    }

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.0F).sound(SoundType.METAL).noOcclusion();
    }

    private static <B extends Block> DeferredBlock<B> withItem(String name, Supplier<B> supplier) {
        DeferredBlock<B> block = TRTRBlocks.BLOCKS.register(name, supplier);
        TRTRItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    private static DeferredBlock<ElectricBlock> electric(String name, Enum<?> kind, VoxelShape shape,
            BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        return withItem(name, () -> new ElectricBlock(metal(), kind, shape, factory));
    }

    /** 导线和母线是裸线：没有碰撞箱，走进去就碰到。 */
    private static DeferredBlock<ElectricBlock> conductor(String name, ConductorBlockEntity.Kind kind, VoxelShape shape, boolean bare) {
        return withItem(name, () -> new ConductorBlock(bare ? metal().noCollission() : metal(), kind, shape, ConductorBlockEntity::new));
    }

    /** 开关和熔断器：断开时换一个模型。 */
    private static DeferredBlock<ElectricBlock> interrupter(String name, ConductorBlockEntity.Kind kind, VoxelShape shape) {
        return withItem(name, () -> new SwitchBlock(metal(), kind, shape, ConductorBlockEntity::new));
    }

    /** 热起来发光的设备：电炉和熔盐槽。 */
    private static DeferredBlock<ElectricBlock> hot(String name, Enum<?> kind, BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory,
            int light) {
        return withItem(name, () -> new RunningElectricBlock(metal(), kind, FULL, factory, light));
    }

    private static DeferredBlock<ElectricBlock> cell(String name, CellBlockEntity.Kind kind) {
        return electric(name, kind, FULL, CellBlockEntity::new);
    }

    private static DeferredBlock<MachineBlock> machine(String name, BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        return withItem(name, () -> new MachineBlock(metal().forceSolidOn(), FULL, factory));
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

    private ElectricModule() {}
}
