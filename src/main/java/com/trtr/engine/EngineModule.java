package com.trtr.engine;

import com.mojang.serialization.Codec;
import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.civ.Civilization;
import com.trtr.civ.Milestone;
import com.trtr.haulage.Locomotive;
import com.trtr.integration.ProgressLinks;
import com.trtr.ironworks.FacingMachineBlock;
import com.trtr.module.Module;
import com.trtr.power.MachineBlock;
import com.trtr.process.EngineRules.Model;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.items.wrapper.InvWrapper;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 内燃机和它带的车（docs/040）：煤气机、汽油机、柴油机，起动电池，载货汽车、拖拉机和内燃机车。
 * 规则在 process.EngineRules，调速沿用 process.EngineGoverning；燃料只认 chem.Oils 登记的油，谁炼的都行。
 */
@Module
public final class EngineModule {
    // ---- 零件
    public static final DeferredItem<Item> PISTON = item("engine_piston");
    public static final DeferredItem<Item> MAGNETO = item("magneto");
    public static final DeferredItem<Item> SPARK_PLUG = item("spark_plug");
    public static final DeferredItem<Item> CARBURETTOR = item("carburettor");
    public static final DeferredItem<Item> INJECTION_PUMP = item("injection_pump");
    public static final DeferredItem<Item> RADIATOR = item("radiator");
    public static final DeferredItem<Item> STARTER_MOTOR = item("starter_motor");
    public static final DeferredItem<StarterBatteryItem> STARTER_BATTERY = TRTRItems.ITEMS.registerItem("starter_battery", StarterBatteryItem::new,
            new Item.Properties().stacksTo(1));
    /** 摇把：车上的发动机够不着飞轮，得拿它摇。 */
    public static final DeferredItem<Item> STARTING_HANDLE = TRTRItems.ITEMS.registerItem("starting_handle", Item::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> LEATHER_TYRE = TRTRItems.ITEMS.registerItem("leather_tyre", Item::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> TRACTOR_PLOUGH = TRTRItems.ITEMS.registerItem("tractor_plough", Item::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<Item> REAPER = TRTRItems.ITEMS.registerItem("tractor_reaper", Item::new, new Item.Properties().stacksTo(1));

    /** 起动电池里的电，J；没有这个组件是还没灌酸。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Double>> CHARGE = TRTRComponents.COMPONENTS.registerComponentType(
            "starter_battery_charge", builder -> builder.persistent(Codec.DOUBLE).networkSynchronized(ByteBufCodecs.DOUBLE));
    /** 能当机油用的东西。石油里炼出来的机油是液体，按沸点认（process.EngineRules.isLubricant）。 */
    public static final TagKey<Item> LUBRICANTS = TagKey.create(Registries.ITEM, id("engine_lubricants"));

    // ---- 固定式发动机。轮廓跟着 scripts/generate_x_engine_data.py 里的模型。
    private static final VoxelShape GAS_SHAPE = Shapes.or(Block.box(0, 0, 1, 16, 3, 15), Block.box(0.5, 3, 4, 9.5, 11, 12), Block.box(9.5, 3, 5, 16, 9, 11),
            Block.box(9, 1, 11, 16, 14, 14.5), Block.box(2, 11, 6, 5, 16, 10));
    private static final VoxelShape PETROL_SHAPE = Shapes.or(Block.box(0, 0, 3, 16, 2, 13), Block.box(1.5, 2, 4, 13, 12, 12), Block.box(13, 2, 2.5, 15.5, 13, 13.5),
            Block.box(3, 12, 6, 12, 16, 10));
    private static final VoxelShape DIESEL_SHAPE = Shapes.or(Block.box(0, 0, 1, 16, 3, 15), Block.box(1, 3, 3.5, 12.5, 8, 12.5), Block.box(1.5, 8, 4.5, 12, 15, 11.5),
            Block.box(12.5, 1.5, 1.5, 15.5, 14, 14.5));

    public static final DeferredBlock<MachineBlock> GAS_ENGINE = engine("gas_engine", GAS_SHAPE, EngineBlockEntity.Gas::new);
    public static final DeferredBlock<MachineBlock> PETROL_ENGINE = engine("petrol_engine", PETROL_SHAPE, EngineBlockEntity::new);
    public static final DeferredBlock<MachineBlock> DIESEL_ENGINE = engine("diesel_engine", DIESEL_SHAPE, EngineBlockEntity::new);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EngineBlockEntity.Gas>> GAS_ENGINE_ENTITY = TRTRBlockEntities.TYPES.register(
            "gas_engine", () -> BlockEntityType.Builder.of(EngineBlockEntity.Gas::new, GAS_ENGINE.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EngineBlockEntity>> ENGINE_ENTITY = TRTRBlockEntities.TYPES.register(
            "oil_engine", () -> BlockEntityType.Builder.<EngineBlockEntity>of(EngineBlockEntity::new, PETROL_ENGINE.get(), DIESEL_ENGINE.get()).build(null));

    static Model modelOf(Block block) {
        return block == GAS_ENGINE.get() ? Model.GAS_ENGINE : block == DIESEL_ENGINE.get() ? Model.DIESEL_ENGINE : Model.PETROL_ENGINE;
    }

    /** 一台发动机带动了负荷：附近的人点亮它的节点；烧的是炼出来的油，就进了石油时代。 */
    static void prove(ServerLevel level, BlockPos pos, Model model) {
        String node = switch (model) {
            case GAS_ENGINE -> "engines/gas_engine";
            case PETROL_ENGINE -> "engines/petrol_engine";
            case DIESEL_ENGINE -> "engines/diesel_engine";
            case LORRY -> "engines/lorry";
            case TRACTOR -> "engines/tractor";
            case LOCOMOTIVE -> null;
        };
        if (node != null) ProgressLinks.near(level, pos, node);
        if (model != Model.GAS_ENGINE) Civilization.reach(level, Milestone.PETROLEUM);
    }

    // ---- 车
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, TRTR.MODID);
    public static final DeferredHolder<EntityType<?>, EntityType<Lorry>> LORRY = ENTITIES.register("lorry",
            () -> EntityType.Builder.<Lorry>of(Lorry::new, MobCategory.MISC).sized(1.9F, 2.1F).clientTrackingRange(10).updateInterval(1)
                    // the bench behind the wheel, driver on the right
                    .passengerAttachments(new Vec3(-0.4, 0.95, 0.35), new Vec3(0.4, 0.95, 0.35)).build("lorry"));
    public static final DeferredHolder<EntityType<?>, EntityType<Tractor>> TRACTOR = ENTITIES.register("tractor",
            () -> EntityType.Builder.<Tractor>of(Tractor::new, MobCategory.MISC).sized(1.6F, 1.7F).clientTrackingRange(10).updateInterval(1)
                    .passengerAttachments(new Vec3(0, 1.05, -0.75), new Vec3(0.55, 0.95, -0.75)).build("tractor"));
    public static final DeferredHolder<EntityType<?>, EntityType<MotorLocomotive>> MOTOR_LOCOMOTIVE = ENTITIES.register("motor_locomotive",
            () -> EntityType.Builder.<MotorLocomotive>of(MotorLocomotive::new, MobCategory.MISC).sized(0.98F, 1.2F).clientTrackingRange(10).build("motor_locomotive"));
    public static final DeferredItem<MotorVehicle.VehicleItem> LORRY_ITEM = TRTRItems.ITEMS.registerItem("lorry",
            properties -> new MotorVehicle.VehicleItem(properties, LORRY), new Item.Properties().stacksTo(1));
    public static final DeferredItem<MotorVehicle.VehicleItem> TRACTOR_ITEM = TRTRItems.ITEMS.registerItem("tractor",
            properties -> new MotorVehicle.VehicleItem(properties, TRACTOR), new Item.Properties().stacksTo(1));

    public static final DeferredItem<Locomotive.LocomotiveItem> MOTOR_LOCOMOTIVE_ITEM = TRTRItems.ITEMS.registerItem("motor_locomotive",
            properties -> new Locomotive.LocomotiveItem(properties, MotorLocomotive::onRail), new Item.Properties().stacksTo(1));

    /** 有一行用法提示的物品（tooltip.trtr.&lt;id&gt;）。 */
    private static final Set<String> HINTS = Set.of("gas_engine", "petrol_engine", "diesel_engine", "engine_piston", "magneto", "carburettor", "injection_pump",
            "radiator", "starter_motor", "starting_handle", "leather_tyre", "tractor_plough", "tractor_reaper", "lorry", "tractor", "motor_locomotive");

    public static void init(IEventBus modBus) {
        ENTITIES.register(modBus);
        Tyres.register(LEATHER_TYRE, Tyres.LEATHER);
        modBus.addListener(EnginePayloads::register);
        modBus.addListener(RegisterCapabilitiesEvent.class, event -> {
            for (var type : java.util.List.<EntityType<? extends MotorVehicle>>of(LORRY.get(), TRACTOR.get())) hold(event, type);
        });
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, event -> {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
            if (!id.getNamespace().equals(TRTR.MODID)) return;
            if (HINTS.contains(id.getPath())) event.getToolTip().add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
            Tyres.Tyre tyre = Tyres.of(event.getItemStack());
            if (tyre != null) {
                event.getToolTip().add(Component.translatable("tooltip.trtr.tyre", Math.round(tyre.topSpeed() * 3.6), Math.round(tyre.lifeMetres() / 1000))
                        .withStyle(ChatFormatting.DARK_AQUA));
            }
        });
    }

    private static <T extends MotorVehicle> void hold(RegisterCapabilitiesEvent event, EntityType<T> type) {
        event.registerEntity(Capabilities.ItemHandler.ENTITY, type, (vehicle, context) -> new InvWrapper(vehicle));
        event.registerEntity(Capabilities.ItemHandler.ENTITY_AUTOMATION, type, (vehicle, side) -> new InvWrapper(vehicle));
    }

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(TRTR.MODID, path);
    }

    private static DeferredItem<Item> item(String name) {
        return TRTRItems.ITEMS.registerItem(name, Item::new);
    }

    private static DeferredBlock<MachineBlock> engine(String name, VoxelShape north, BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        Supplier<MachineBlock> block = () -> new FacingMachineBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.5F, 6.0F)
                .sound(SoundType.METAL).noOcclusion().forceSolidOn(), north, true, factory);
        DeferredBlock<MachineBlock> registered = TRTRBlocks.BLOCKS.register(name, block);
        TRTRItems.ITEMS.registerSimpleBlockItem(registered);
        return registered;
    }

    private EngineModule() {}
}
