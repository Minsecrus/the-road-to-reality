package com.trtr.vacuum;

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
import com.trtr.chem.FluidReactions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.electric.LampBlock;
import com.trtr.electric.VacuumPumpBlockEntity;
import com.trtr.fluid.ItemPort;
import com.trtr.fluid.WaterPails;
import com.trtr.latechem.AirLiquefierBlockEntity;
import com.trtr.module.Module;
import com.trtr.power.MachineBlock;
import com.trtr.settler.Professions;
import com.trtr.synthesis.TubeFurnaceBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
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
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** 电真空（docs/043）：钨丝、抽真空、电灯、电子管、X 射线管。 */
@Module
public final class VacuumModule {
    /** 一根压制条里的金属，mol。 */
    public static final double BAR_MOL = 5;

    // —— 组件 ——
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ValveBuild>> BUILD = TRTRComponents.COMPONENTS.registerComponentType(
            "valve_build", builder -> builder.persistent(ValveBuild.CODEC).networkSynchronized(ByteBufCodecs.fromCodec(ValveBuild.CODEC)));
    /** 阴极还剩几成发射；没有就是十成。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Double>> EMISSION = TRTRComponents.COMPONENTS.registerComponentType(
            "valve_emission", builder -> builder.persistent(Codec.DOUBLE).networkSynchronized(ByteBufCodecs.DOUBLE));
    /** 废管是怎么废的（译文 fault.trtr.*）。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> FAULT = TRTRComponents.COMPONENTS.registerComponentType(
            "valve_fault", builder -> builder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<SealWire>> SEAL = TRTRComponents.COMPONENTS.registerComponentType(
            "seal_wire", builder -> builder.persistent(SealWire.CODEC).networkSynchronized(SealWire.STREAM_CODEC));
    /** 灯用掉了几成寿命。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Double>> LAMP_WEAR = TRTRComponents.COMPONENTS.registerComponentType(
            "lamp_wear", builder -> builder.persistent(Codec.DOUBLE).networkSynchronized(ByteBufCodecs.DOUBLE));

    // —— 材料 ——
    public static final DeferredItem<Item> PRESSING_MOLD = TRTRItems.ITEMS.registerItem("pressing_mold", Item::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> PRESSED_BAR = TRTRItems.ITEMS.registerItem("pressed_metal_bar", MetalStockItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> SINTERED_BAR = TRTRItems.ITEMS.registerItem("sintered_metal_bar", MetalStockItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> DIAMOND_DIE = TRTRItems.ITEMS.registerItem("diamond_die", Item::new, new Item.Properties().durability(32).setNoRepair());
    public static final DeferredItem<Item> FINE_WIRE = TRTRItems.ITEMS.registerItem("fine_wire", MetalStockItem::new);
    public static final DeferredItem<Item> SEAL_WIRE = item("seal_wire");
    public static final DeferredItem<Item> COATED_CATHODE = item("coated_cathode");
    public static final DeferredItem<Item> NICKEL_ANODE = item("nickel_anode");
    public static final DeferredItem<Item> MOLYBDENUM_ANODE = item("molybdenum_anode");
    public static final DeferredItem<Item> TUNGSTEN_TARGET = item("tungsten_target");
    public static final DeferredItem<Item> MAGNESIUM_GETTER = item("magnesium_getter");
    public static final DeferredItem<Item> BARIUM_GETTER = item("barium_getter");
    public static final DeferredItem<Item> SCREEN_FLASK = item("screen_flask");
    /** 杜瓦瓶：两层玻璃，夹层镀银、抽空；在开着的液态空气分馏机上灌满。 */
    public static final DeferredItem<Item> OPEN_DEWAR = item("open_dewar");
    public static final DeferredItem<Item> DEWAR_FLASK = item("dewar_flask");
    public static final DeferredItem<Item> LIQUID_AIR_FLASK = item("liquid_air_flask");

    // —— 半成品和管子 ——
    public static final DeferredItem<Item> VALVE_STEM = valveItem("valve_stem");
    public static final DeferredItem<Item> VALVE_BLANK = valveItem("valve_blank");
    public static final DeferredItem<Item> TUNGSTEN_LAMP_BLANK = item("tungsten_lamp_blank");
    public static final DeferredItem<Item> GAS_LAMP_BLANK = item("gas_lamp_blank");
    public static final DeferredItem<Item> FLUORESCENT_BLANK = item("fluorescent_blank");
    public static final DeferredItem<Item> VACUUM_DIODE = valveItem("vacuum_diode");
    public static final DeferredItem<Item> TRIODE = valveItem("triode");
    public static final DeferredItem<Item> RECTIFIER_VALVE = valveItem("rectifier_valve");
    public static final DeferredItem<Item> POWER_TRIODE = valveItem("power_triode");
    public static final DeferredItem<Item> XRAY_TUBE = valveItem("xray_tube");
    public static final DeferredItem<Item> CATHODE_RAY_TUBE = valveItem("cathode_ray_tube");
    public static final DeferredItem<Item> DUD_VALVE = valveItem("dud_valve");

    // —— 设备 ——
    private static final VoxelShape FULL = Block.box(0, 0, 0, 16, 16, 16);
    private static final VoxelShape BULB = Block.box(4, 0, 4, 12, 14, 12);

    public static final DeferredBlock<VacuumDeviceBlock> SINTERING_BOTTLE = device("sintering_bottle", VacuumDeviceBlock.Kind.SINTERING, Block.box(1, 0, 1, 15, 16, 15),
            SinteringBottleBlockEntity::new, 0, 0, 12);
    public static final DeferredBlock<MachineBlock> SWAGING_MACHINE = withItem("swaging_machine", () -> new MachineBlock(metal(), FULL, SwagingMachineBlockEntity::new));
    public static final DeferredBlock<VacuumDeviceBlock> VALVE_BENCH = device("valve_bench", VacuumDeviceBlock.Kind.BENCH, FULL, ValveBenchBlockEntity::new);
    public static final DeferredBlock<VacuumDeviceBlock> EXHAUST_BENCH = device("exhaust_bench", VacuumDeviceBlock.Kind.EXHAUST, FULL, ExhaustBenchBlockEntity::new, 0, 0, 7, 5);
    public static final DeferredBlock<MachineBlock> ROTARY_PUMP = withItem("rotary_vacuum_pump", () -> new MachineBlock(metal(), Block.box(1, 0, 1, 15, 14, 15), RotaryPumpBlockEntity::new));
    public static final DeferredBlock<VacuumDeviceBlock> DIFFUSION_PUMP = device("diffusion_pump", VacuumDeviceBlock.Kind.DIFFUSION, Block.box(3, 0, 3, 13, 16, 13), DiffusionPumpBlockEntity::new);
    public static final DeferredBlock<VacuumDeviceBlock> MCLEOD_GAUGE = device("mcleod_gauge", VacuumDeviceBlock.Kind.GAUGE, Block.box(2, 0, 5, 14, 16, 12), McLeodGaugeBlockEntity::new);
    public static final DeferredBlock<VacuumDeviceBlock> XRAY_APPARATUS = device("xray_apparatus", VacuumDeviceBlock.Kind.XRAY, FULL, XRayApparatusBlockEntity::new, 0, 0, 6);
    public static final DeferredBlock<VacuumDeviceBlock> FLUOROSCOPE = device("fluoroscope", VacuumDeviceBlock.Kind.SCREEN, FULL, FluoroscopeBlockEntity::new, 0, 7);

    // —— 灯 ——
    public static final DeferredBlock<LampBlock> TUNGSTEN_LAMP = lamp("tungsten_lamp", BULB);
    public static final DeferredBlock<LampBlock> GAS_FILLED_LAMP = lamp("gas_filled_lamp", Block.box(3, 0, 3, 13, 16, 13));
    public static final DeferredBlock<LampBlock> FLUORESCENT_LAMP = lamp("fluorescent_lamp", Block.box(0, 0, 5, 16, 5, 11));

    // —— 方块实体 ——
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SinteringBottleBlockEntity>> SINTERING_BOTTLE_ENTITY = entity("sintering_bottle", SinteringBottleBlockEntity::new, SINTERING_BOTTLE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SwagingMachineBlockEntity>> SWAGING_MACHINE_ENTITY = entity("swaging_machine", SwagingMachineBlockEntity::new, SWAGING_MACHINE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ValveBenchBlockEntity>> VALVE_BENCH_ENTITY = entity("valve_bench", ValveBenchBlockEntity::new, VALVE_BENCH);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ExhaustBenchBlockEntity>> EXHAUST_BENCH_ENTITY = entity("exhaust_bench", ExhaustBenchBlockEntity::new, EXHAUST_BENCH);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RotaryPumpBlockEntity>> ROTARY_PUMP_ENTITY = entity("rotary_vacuum_pump", RotaryPumpBlockEntity::new, ROTARY_PUMP);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DiffusionPumpBlockEntity>> DIFFUSION_PUMP_ENTITY = entity("diffusion_pump", DiffusionPumpBlockEntity::new, DIFFUSION_PUMP);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<McLeodGaugeBlockEntity>> MCLEOD_GAUGE_ENTITY = entity("mcleod_gauge", McLeodGaugeBlockEntity::new, MCLEOD_GAUGE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<XRayApparatusBlockEntity>> XRAY_APPARATUS_ENTITY = entity("xray_apparatus", XRayApparatusBlockEntity::new, XRAY_APPARATUS);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FluoroscopeBlockEntity>> FLUOROSCOPE_ENTITY = entity("fluoroscope", FluoroscopeBlockEntity::new, FLUOROSCOPE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<VacuumLampBlockEntity>> LAMP_ENTITY = entity("vacuum_lamp", VacuumLampBlockEntity::new, TUNGSTEN_LAMP, GAS_FILLED_LAMP, FLUORESCENT_LAMP);

    // —— 合成 ——
    public static final DeferredHolder<RecipeSerializer<?>, PortionRecipe.Serializer> PORTIONED = TRTRRecipes.SERIALIZERS.register("portioned", PortionRecipe.Serializer::new);
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<SealWireRecipe>> SEAL_WIRE_DRAWING =
            TRTRRecipes.SERIALIZERS.register("seal_wire_drawing", () -> new SimpleCraftingRecipeSerializer<>(SealWireRecipe::new));
    public static final DeferredHolder<IngredientType<?>, IngredientType<Holds>> HOLDS = WaterPails.TYPES.register("holds", () -> new IngredientType<>(Holds.CODEC));
    /** 封得住软玻璃灯泡的封接丝。 */
    public static final DeferredHolder<IngredientType<?>, IngredientType<SoftSeal>> SOFT_SEAL = WaterPails.TYPES.register("soft_glass_seal_wire",
            () -> new IngredientType<>(com.mojang.serialization.MapCodec.unit(SoftSeal.INSTANCE)));

    private static final Set<String> HINTS = Set.of("pressing_mold", "pressed_metal_bar", "sintered_metal_bar", "diamond_die", "fine_wire", "coated_cathode",
            "nickel_anode", "molybdenum_anode", "tungsten_target", "magnesium_getter", "barium_getter", "screen_flask", "open_dewar", "dewar_flask", "liquid_air_flask",
            "tungsten_lamp_blank", "gas_lamp_blank", "fluorescent_blank", "vacuum_diode", "triode", "rectifier_valve", "power_triode", "xray_tube", "cathode_ray_tube",
            "sintering_bottle", "swaging_machine", "valve_bench", "exhaust_bench", "rotary_vacuum_pump", "diffusion_pump", "mcleod_gauge", "xray_apparatus", "fluoroscope",
            "tungsten_lamp", "gas_filled_lamp", "fluorescent_lamp");

    public static void init(IEventBus modBus) {
        FluidReactions.append(VacuumChemistry.TUNGSTATE_LIQUOR);
        FluidReactions.append(VacuumChemistry.CALCIUM_TUNGSTATE_PRECIPITATION);
        com.trtr.knowledge.Notebook.registerReactions(VacuumChemistry.all());
        TubeFurnaceBlockEntity.registerGasReaction(VacuumChemistry.THORIUM_NITRATE_CALCINATION);
        VacuumPumpBlockEntity.registerBlank(TUNGSTEN_LAMP_BLANK, TUNGSTEN_LAMP::asItem);
        VacuumPumpBlockEntity.registerBlank(OPEN_DEWAR, DEWAR_FLASK);
        Professions.register(new ValveMakerJob());
        modBus.addListener(RegisterCapabilitiesEvent.class, VacuumModule::ports);
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, VacuumModule::tooltip);
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickBlock.class, VacuumModule::fillDewar);
    }

    private static void ports(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, SINTERING_BOTTLE_ENTITY.get(), (entity, side) -> new ItemPort(entity));
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, SWAGING_MACHINE_ENTITY.get(), (entity, side) -> new ItemPort(entity));
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, EXHAUST_BENCH_ENTITY.get(), (entity, side) -> new ItemPort(entity));
    }

    private static void tooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
            event.getToolTip().add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
        }
        SealWire wire = stack.get(SEAL.get());
        if (wire != null) {
            event.getToolTip().add(Component.translatable("tooltip.trtr.seal_wire", Component.translatable("seal.trtr." + wire.metal()),
                    String.valueOf(wire.expansion())).withStyle(ChatFormatting.DARK_AQUA));
            event.getToolTip().add(Component.translatable(wire.fitsSoftGlass() ? "tooltip.trtr.seal_wire.soft"
                    : ValveRules.sealHolds("borosilicate", wire.expansion(), true) ? "tooltip.trtr.seal_wire.hard" : "tooltip.trtr.seal_wire.none").withStyle(ChatFormatting.GRAY));
        }
        double wear = stack.getOrDefault(LAMP_WEAR.get(), 0.0);
        if (wear > 0) event.getToolTip().add(Component.translatable("message.trtr.lamp.life", Math.round(100 * (1 - wear))).withStyle(ChatFormatting.YELLOW));
    }

    /** 空杜瓦瓶在开着的分馏机上接一瓶液态空气。 */
    private static void fillDewar(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getItemStack().is(DEWAR_FLASK.get()) || !(event.getLevel().getBlockEntity(event.getPos()) instanceof AirLiquefierBlockEntity liquefier)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
        if (event.getLevel().isClientSide()) return;
        if (liquefier.ratio() <= 0) {
            event.getEntity().displayClientMessage(Component.translatable("message.trtr.dewar.idle"), true);
            return;
        }
        event.getItemStack().consume(1, event.getEntity());
        KnappingMenu.give(event.getEntity(), new ItemStack(LIQUID_AIR_FLASK.get()));
        event.getLevel().playSound(null, event.getPos(), SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.8F, 0.6F);
    }

    /** 做成的是哪种管子。 */
    static Item valve(ValveRules.Kind kind) {
        return switch (kind) {
            case DIODE -> VACUUM_DIODE.get();
            case TRIODE -> TRIODE.get();
            case RECTIFIER -> RECTIFIER_VALVE.get();
            case POWER_TRIODE -> POWER_TRIODE.get();
            case XRAY -> XRAY_TUBE.get();
            case CATHODE_RAY -> CATHODE_RAY_TUBE.get();
        };
    }

    private static DeferredItem<Item> item(String name) {
        return TRTRItems.ITEMS.registerItem(name, Item::new);
    }

    private static DeferredItem<Item> valveItem(String name) {
        return TRTRItems.ITEMS.registerItem(name, ValveItem::new, new Item.Properties().stacksTo(16));
    }

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.0F).sound(SoundType.METAL).noOcclusion();
    }

    private static <B extends Block> DeferredBlock<B> withItem(String name, Supplier<B> supplier) {
        DeferredBlock<B> block = TRTRBlocks.BLOCKS.register(name, supplier);
        TRTRItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    private static DeferredBlock<VacuumDeviceBlock> device(String name, VacuumDeviceBlock.Kind kind, VoxelShape shape,
            BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory, int... light) {
        return withItem(name, () -> new VacuumDeviceBlock(metal(), kind, shape, factory, light));
    }

    private static DeferredBlock<LampBlock> lamp(String name, VoxelShape shape) {
        return withItem(name, () -> new LampBlock(metal().sound(SoundType.GLASS).strength(0.5F), VacuumDeviceBlock.Kind.LAMP, shape, VacuumLampBlockEntity::new));
    }

    @SafeVarargs
    private static <E extends BlockEntity> DeferredHolder<BlockEntityType<?>, BlockEntityType<E>> entity(String name,
            BlockEntityType.BlockEntitySupplier<E> factory, Supplier<? extends Block>... blocks) {
        return TRTRBlockEntities.TYPES.register(name, () -> BlockEntityType.Builder.of(factory,
                java.util.Arrays.stream(blocks).map(Supplier::get).toArray(Block[]::new)).build(null));
    }

    private VacuumModule() {}
}
