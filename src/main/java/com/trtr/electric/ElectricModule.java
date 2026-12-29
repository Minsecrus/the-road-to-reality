package com.trtr.electric;

import java.util.Comparator;
import java.util.Map;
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
import com.trtr.chem.Mixture;
import com.trtr.chem.Solubility;
import com.trtr.chem.Substance;
import com.trtr.component.Compositions;
import com.trtr.module.Module;
import com.trtr.power.MachineBlock;
import com.trtr.process.Conductors;
import com.trtr.process.ElectricHeat;
import com.trtr.process.Plating;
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
    private static final VoxelShape LOW = Block.box(1, 0, 1, 15, 12, 15);

    /** 工件上的镀层：copper、nickel、silver、gold、zinc（process.Plating.Metal 的 id）。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> PLATING =
            TRTRComponents.COMPONENTS.registerComponentType("plating",
                    builder -> builder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));

    // —— 物品 ——
    /** 电解、熔炼出来的一块金属：是什么、有多少都在成分组件里。 */
    public static final DeferredItem<Item> METAL_BUTTON = TRTRItems.ITEMS.registerItem("metal_button", Item::new);
    public static final DeferredItem<Item> ANODE_SLIME = TRTRItems.ITEMS.registerItem("anode_slime", Item::new);
    public static final DeferredItem<Item> PORCELAIN_INSULATOR = TRTRItems.ITEMS.registerItem("porcelain_insulator", Item::new);
    public static final DeferredItem<Item> DRAW_PLATE = TRTRItems.ITEMS.registerItem("draw_plate", Item::new,
            new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> FUSE_LINK = TRTRItems.ITEMS.registerItem("fuse_link", Item::new);
    public static final DeferredItem<Item> GREEN_ELECTRODE = TRTRItems.ITEMS.registerItem("green_electrode", Item::new);
    public static final DeferredItem<Item> GRAPHITE_ELECTRODE = TRTRItems.ITEMS.registerItem("graphite_electrode", Item::new);
    /** 替身：煤焦油沥青（ironworks 的副产焦炉出），标签 trtr:materials/pitch。 */
    public static final DeferredItem<Item> ELECTRODE_PITCH = TRTRItems.ITEMS.registerItem("electrode_pitch", Item::new);
    /** 替身：磨床磨出的精度 4 零件（ironworks 的机床出），标签 trtr:precision/4。 */
    public static final DeferredItem<Item> GROUND_BEARING = TRTRItems.ITEMS.registerItem("ground_bearing", Item::new);

    // —— 电网 ——
    public static final DeferredBlock<ElectricBlock> OVERHEAD_WIRE = conductor("overhead_wire", ConductorBlockEntity.Kind.WIRE, WIRE_SHAPE, true);
    public static final DeferredBlock<ElectricBlock> BUSBAR = conductor("busbar", ConductorBlockEntity.Kind.BUSBAR, BAR_SHAPE, true);
    public static final DeferredBlock<ElectricBlock> KNIFE_SWITCH = conductor("knife_switch", ConductorBlockEntity.Kind.SWITCH, LOW, false);
    public static final DeferredBlock<ElectricBlock> FUSE_BOX = conductor("fuse_box", ConductorBlockEntity.Kind.FUSE, LOW, false);
    public static final DeferredBlock<ElectricBlock> AMMETER = conductor("ammeter", ConductorBlockEntity.Kind.AMMETER, LOW, false);
    public static final DeferredBlock<ElectricBlock> VOLTMETER = conductor("voltmeter", ConductorBlockEntity.Kind.VOLTMETER, LOW, false);

    // —— 电源 ——
    public static final DeferredBlock<ElectricBlock> VOLTAIC_PILE = electric("voltaic_pile", BatteryBlockEntity.Kind.PILE, LOW, BatteryBlockEntity::new);
    public static final DeferredBlock<ElectricBlock> DANIELL_CELL = electric("daniell_cell", BatteryBlockEntity.Kind.DANIELL, LOW, BatteryBlockEntity::new);
    public static final DeferredBlock<ElectricBlock> LEAD_ACID_BATTERY = electric("lead_acid_battery", BatteryBlockEntity.Kind.LEAD_ACID, FULL, BatteryBlockEntity::new);
    public static final DeferredBlock<MachineBlock> DYNAMO = machine("dynamo", DynamoBlockEntity::new);
    public static final DeferredBlock<MachineBlock> ELECTRIC_MOTOR = machine("electric_motor", MotorBlockEntity::new);
    public static final DeferredBlock<MachineBlock> WATER_TURBINE = machine("water_turbine", TurbineBlockEntity::new);

    // —— 电解槽 ——
    public static final DeferredBlock<ElectricBlock> COPPER_REFINING_CELL = cell("copper_refining_cell", CellBlockEntity.Kind.COPPER_REFINING);
    public static final DeferredBlock<ElectricBlock> ZINC_ELECTROWINNING_CELL = cell("zinc_electrowinning_cell", CellBlockEntity.Kind.ZINC_WINNING);
    public static final DeferredBlock<ElectricBlock> WATER_ELECTROLYSER = cell("water_electrolyser", CellBlockEntity.Kind.WATER);
    public static final DeferredBlock<ElectricBlock> DIAPHRAGM_CELL = cell("diaphragm_cell", CellBlockEntity.Kind.DIAPHRAGM);
    public static final DeferredBlock<ElectricBlock> MERCURY_CELL = cell("mercury_cell", CellBlockEntity.Kind.MERCURY);
    public static final DeferredBlock<ElectricBlock> DOWNS_CELL = cell("downs_cell", CellBlockEntity.Kind.DOWNS);
    public static final DeferredBlock<ElectricBlock> MAGNESIUM_CELL = cell("magnesium_cell", CellBlockEntity.Kind.MAGNESIUM);
    public static final DeferredBlock<ElectricBlock> HALL_HEROULT_CELL = cell("hall_heroult_cell", CellBlockEntity.Kind.HALL_HEROULT);
    public static final DeferredBlock<ElectricBlock> PLATING_BATH = cell("plating_bath", CellBlockEntity.Kind.PLATING);

    // —— 电热 ——
    public static final DeferredBlock<ElectricBlock> RESISTANCE_FURNACE = electric("resistance_furnace",
            ElectricFurnaceBlockEntity.Kind.RESISTANCE, FULL, ElectricFurnaceBlockEntity::new);
    public static final DeferredBlock<ElectricBlock> ARC_FURNACE = electric("arc_furnace",
            ElectricFurnaceBlockEntity.Kind.ARC, FULL, ElectricFurnaceBlockEntity::new);

    // —— 通信与照明 ——
    public static final DeferredBlock<ElectricBlock> TELEGRAPH = electric("telegraph", ApplianceBlockEntity.Kind.TELEGRAPH, LOW, ApplianceBlockEntity::new);
    public static final DeferredBlock<LampBlock> INCANDESCENT_LAMP = withItem("incandescent_lamp",
            () -> new LampBlock(metal(), ApplianceBlockEntity.Kind.INCANDESCENT_LAMP, BAR_SHAPE, ApplianceBlockEntity::new));
    public static final DeferredBlock<LampBlock> ARC_LAMP = withItem("arc_lamp",
            () -> new LampBlock(metal(), ApplianceBlockEntity.Kind.ARC_LAMP, BAR_SHAPE, ApplianceBlockEntity::new));

    // —— 方块实体 ——
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ConductorBlockEntity>> CONDUCTOR_ENTITY =
            entity("electric_conductor", ConductorBlockEntity::new, OVERHEAD_WIRE, BUSBAR, KNIFE_SWITCH, FUSE_BOX, AMMETER, VOLTMETER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BatteryBlockEntity>> BATTERY_ENTITY =
            entity("electric_battery", BatteryBlockEntity::new, VOLTAIC_PILE, DANIELL_CELL, LEAD_ACID_BATTERY);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DynamoBlockEntity>> DYNAMO_ENTITY =
            entity("dynamo", DynamoBlockEntity::new, DYNAMO);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MotorBlockEntity>> MOTOR_ENTITY =
            entity("electric_motor", MotorBlockEntity::new, ELECTRIC_MOTOR);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TurbineBlockEntity>> TURBINE_ENTITY =
            entity("water_turbine", TurbineBlockEntity::new, WATER_TURBINE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CellBlockEntity>> CELL_ENTITY =
            entity("electrolytic_cell", CellBlockEntity::new, COPPER_REFINING_CELL, ZINC_ELECTROWINNING_CELL, WATER_ELECTROLYSER,
                    DIAPHRAGM_CELL, MERCURY_CELL, DOWNS_CELL, MAGNESIUM_CELL, HALL_HEROULT_CELL, PLATING_BATH);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ElectricFurnaceBlockEntity>> FURNACE_ENTITY =
            entity("electric_furnace", ElectricFurnaceBlockEntity::new, RESISTANCE_FURNACE, ARC_FURNACE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ApplianceBlockEntity>> APPLIANCE_ENTITY =
            entity("electric_appliance", ApplianceBlockEntity::new, TELEGRAPH, INCANDESCENT_LAMP, ARC_LAMP);

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ConductorRecipe>> CONDUCTOR_DRAWING =
            TRTRRecipes.SERIALIZERS.register("conductor_drawing", () -> new SimpleCraftingRecipeSerializer<>(ConductorRecipe::new));

    /** 有一行用法提示的物品（tooltip.trtr.&lt;id&gt;）。 */
    private static final Set<String> HINTS = Set.of("overhead_wire", "busbar", "knife_switch", "fuse_box", "ammeter", "voltmeter",
            "voltaic_pile", "daniell_cell", "lead_acid_battery", "dynamo", "electric_motor", "water_turbine",
            "copper_refining_cell", "zinc_electrowinning_cell", "water_electrolyser", "diaphragm_cell", "mercury_cell",
            "downs_cell", "magnesium_cell", "hall_heroult_cell", "plating_bath", "resistance_furnace", "arc_furnace",
            "telegraph", "incandescent_lamp", "arc_lamp", "draw_plate", "fuse_link", "green_electrode", "graphite_electrode",
            "anode_slime", "electrode_pitch", "ground_bearing");

    public static void init(IEventBus modBus) {
        ElectricSubstances.all();
        ElectricReactions.all();
        ElectricHeat.ARC.id();
        // Salts the cells and plating baths keep in solution (g per 100 g of water at 293 K and 373 K).
        soluble(ElectricSubstances.ZINC_SULFATE, 54, 60);
        soluble(ElectricSubstances.NICKEL_SULFATE, 40, 77);
        soluble(ElectricSubstances.SILVER_NITRATE, 216, 733);
        soluble(ElectricSubstances.CHLOROAURIC_ACID, 350, 350);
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
        if (stack.is(OVERHEAD_WIRE.asItem()) || stack.is(BUSBAR.asItem())) {
            event.getToolTip().add(Component.translatable("tooltip.trtr.conductor_resistance", String.format(java.util.Locale.ROOT,
                    "%.1f", Conductors.relativeResistance(Compositions.of(stack)))).withStyle(ChatFormatting.DARK_AQUA));
        }
        if (stack.is(METAL_BUTTON.get()) || stack.is(ANODE_SLIME.get())) {
            event.getToolTip().add(Component.translatable("tooltip.trtr.metal_amount", String.format(java.util.Locale.ROOT,
                    "%.3f", Compositions.of(stack).totalMoles())).withStyle(ChatFormatting.DARK_AQUA));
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

    /** 一块金属：成分就是 metal，名字取其中质量最多的那种。 */
    public static ItemStack metal(Mixture metal) {
        ItemStack stack = Compositions.with(METAL_BUTTON.get(), metal);
        Substance main = metal.asMap().entrySet().stream()
                .max(Comparator.comparingDouble((Map.Entry<Substance, Double> entry) -> entry.getKey().molarMass() * entry.getValue()))
                .map(Map.Entry::getKey).orElse(null);
        if (main != null) {
            stack.set(DataComponents.ITEM_NAME, Component.translatable("item.trtr.metal_button.of",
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
        return withItem(name, () -> new ElectricBlock(bare ? metal().noCollission() : metal(), kind, shape, ConductorBlockEntity::new));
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
