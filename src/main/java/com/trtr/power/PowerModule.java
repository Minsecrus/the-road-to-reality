package com.trtr.power;

import java.util.Set;
import java.util.function.Supplier;
import com.trtr.TRTR;
import com.trtr.TRTRComponents;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.block.FacingShapes;
import com.trtr.module.Module;
import com.trtr.process.Shafting;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.Shapes;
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
 * 动力模块（docs/018 机械动力；docs/013 水力、木工与机械件）：
 * 传动件、动力源、负载、木工台和桶。网络图与结算在 com.trtr.network，数值规则在 process.MechanicalPower。
 */
@Module
public final class PowerModule {
    // —— 机械件（木工台出品）——
    public static final DeferredItem<Item> WOODEN_GEAR = TRTRItems.ITEMS.registerItem("wooden_gear", Item::new);
    public static final DeferredItem<Item> WHEEL_SPOKE = TRTRItems.ITEMS.registerItem("wheel_spoke", Item::new);
    public static final DeferredItem<Item> WHEEL_PADDLE = TRTRItems.ITEMS.registerItem("wheel_paddle", Item::new);
    public static final DeferredItem<Item> BARREL_STAVE = TRTRItems.ITEMS.registerItem("barrel_stave", Item::new);
    public static final DeferredItem<Item> BARREL_HOOP = TRTRItems.ITEMS.registerItem("barrel_hoop", Item::new);
    public static final DeferredItem<Item> DRIVE_BELT = TRTRItems.ITEMS.registerItem("drive_belt", Item::new);
    /** 风箱摇梁：装在已经放好的皮风箱上，就成了 {@link #POWERED_BELLOWS}。 */
    public static final DeferredItem<Item> BELLOWS_BEAM = TRTRItems.ITEMS.registerItem("bellows_beam", Item::new);

    /** 刨（docs/013：铁锯、刨、凿出现后才有木工台）：木刨身里卡一片凿头当刨刀。 */
    public static final DeferredItem<Item> HAND_PLANE = TRTRItems.ITEMS.registerItem("hand_plane", Item::new,
            new Item.Properties().durability(250));

    // —— 传动 ——
    public static final DeferredBlock<ShaftBlock> WOODEN_SHAFT = block("wooden_shaft",
            () -> new ShaftBlock(wood(), Shafting.WOODEN_SHAFT_DRAG, Shafting.WOODEN_SHAFT_INERTIA, false, 3, TransmissionBlockEntity::new));
    public static final DeferredBlock<ShaftBlock> IRON_SHAFT = block("iron_shaft",
            () -> new ShaftBlock(iron(), Shafting.IRON_SHAFT_DRAG, Shafting.IRON_SHAFT_INERTIA, false, 3, TransmissionBlockEntity::new));
    public static final DeferredBlock<GearboxBlock> GEARBOX = block("gearbox", () -> new GearboxBlock(wood()));
    public static final DeferredBlock<ShaftBlock> CAMSHAFT = block("camshaft",
            () -> new ShaftBlock(wood(), Shafting.WOODEN_SHAFT_DRAG, Shafting.WOODEN_SHAFT_INERTIA, true, 5, 1, 15, TransmissionBlockEntity::new));
    public static final DeferredBlock<ClutchBlock> CLUTCH = block("clutch", () -> new ClutchBlock(wood()));
    public static final DeferredBlock<PulleyBlock> PULLEY = block("pulley", () -> new PulleyBlock(wood()));
    public static final DeferredBlock<ShaftBlock> FLYWHEEL = block("flywheel",
            () -> new ShaftBlock(wood(), Shafting.FLYWHEEL_DRAG, Shafting.FLYWHEEL_INERTIA, false, 8, 5, 11, FlywheelBlockEntity::new));

    // —— 动力源 ——
    public static final DeferredBlock<SourceMachineBlock> HAND_CRANK = block("hand_crank",
            () -> new SourceMachineBlock(wood(), SourceBlockEntity.Kind.CRANK));
    public static final DeferredBlock<SourceMachineBlock> ANIMAL_WHIM = block("animal_whim",
            () -> new SourceMachineBlock(wood(), SourceBlockEntity.Kind.WHIM));
    public static final DeferredBlock<WheelBlock> UNDERSHOT_WHEEL = block("undershot_wheel",
            () -> new WheelBlock(wood(), SourceBlockEntity.Kind.UNDERSHOT));
    public static final DeferredBlock<WheelBlock> OVERSHOT_WHEEL = block("overshot_wheel",
            () -> new OvershotWheelBlock(wood()));
    public static final DeferredBlock<WheelBlock> WINDMILL = block("windmill",
            () -> new WheelBlock(wood(), SourceBlockEntity.Kind.WINDMILL));

    // —— 负载（外形以朝北为准，与 scripts/generate_m3c_power_data.py 里的模型一致）——
    private static final VoxelShape BELLOWS_SHAPE = Shapes.or(Block.box(2.5, 0, 0, 13.5, 4.5, 16), Block.box(2.5, 4.5, 6, 13.5, 9, 16),
            Block.box(0, 0, 8, 2, 14, 10), Block.box(14, 0, 8, 16, 14, 10), Block.box(0, 14, 7.5, 16, 16, 10.5),
            Block.box(7, 12, 3, 9, 14, 16));
    private static final VoxelShape HAMMER_SHAPE = Shapes.or(Block.box(0.5, 0, 11, 3.5, 15, 14), Block.box(12.5, 0, 11, 15.5, 15, 14),
            Block.box(0, 10, 11.5, 16, 16, 14), Block.box(6.5, 10, 1.5, 9.5, 13, 16), Block.box(5, 7, 5, 11, 15, 11));
    private static final VoxelShape PUMP_SHAPE = Shapes.or(Block.box(2, 0, 2, 14, 6, 14), Block.box(4.5, 3, 0, 11.5, 6.4, 2),
            Block.box(0, 0, 3, 2, 13, 13), Block.box(14, 0, 3, 16, 13, 13), Block.box(2, 6, 6, 14, 10, 10),
            Block.box(6.5, 6, 3, 9.5, 15, 13));
    private static final VoxelShape WINCH_SHAPE = Shapes.or(Block.box(0, 0, 1, 2, 16, 15), Block.box(14, 0, 1, 16, 16, 15),
            Block.box(2, 3, 3, 14, 13, 13), Block.box(2, 14, 11.7, 14, 16, 13.3), Block.box(3, 0, 0, 13, 2, 6));

    public static final DeferredBlock<PoweredBellowsBlock> POWERED_BELLOWS = block("powered_bellows",
            () -> new PoweredBellowsBlock(wood(), BELLOWS_SHAPE));
    /** 锤头悬在上半格，下半格空着摆工件；锤头朝着放下它的玩家，立柱在后面。 */
    public static final DeferredBlock<MachineBlock> TRIP_HAMMER = block("trip_hammer",
            () -> new MachineBlock(wood(), FacingShapes.of(HAMMER_SHAPE).get(Direction.SOUTH), TripHammerBlockEntity::new));
    public static final DeferredBlock<ProcessorBlock> STAMP_MILL = block("stamp_mill",
            () -> new ProcessorBlock(wood(), ProcessorBlockEntity.Kind.STAMP_MILL));
    public static final DeferredBlock<ProcessorBlock> MILLSTONE = block("millstone",
            () -> new ProcessorBlock(stone(), ProcessorBlockEntity.Kind.MILLSTONE));
    public static final DeferredBlock<ProcessorBlock> SAW = block("saw",
            () -> new ProcessorBlock(wood(), ProcessorBlockEntity.Kind.SAW));
    public static final DeferredBlock<MachineBlock> CHAIN_PUMP = block("chain_pump",
            () -> new MachineBlock(wood(), PUMP_SHAPE, ChainPumpBlockEntity::new));
    public static final DeferredBlock<MachineBlock> WINCH = block("winch",
            () -> new MachineBlock(wood(), WINCH_SHAPE, WinchBlockEntity::new));

    // —— 润滑 ——
    /** 滴油杯：自己给旁边的轴承上油，接上管道就是集中润滑。 */
    public static final DeferredBlock<DripOilerBlock> DRIP_OILER = block("drip_oiler",
            () -> new DripOilerBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1.0F).sound(SoundType.GLASS).noOcclusion()));
    public static final DeferredItem<ListeningRodItem> LISTENING_ROD = TRTRItems.ITEMS.registerItem("listening_rod", ListeningRodItem::new);

    // —— 木工 ——
    public static final DeferredBlock<WoodworkingBenchBlock> WOODWORKING_BENCH = block("woodworking_bench",
            () -> new WoodworkingBenchBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0F).sound(SoundType.WOOD)
                    .noOcclusion()));
    public static final DeferredBlock<BarrelBlock> BARREL = block("barrel",
            () -> new BarrelBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0F).sound(SoundType.WOOD)
                    .noOcclusion()));

    // —— 方块实体 ——
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TransmissionBlockEntity>> TRANSMISSION_ENTITY =
            entity("power_transmission", TransmissionBlockEntity::new, WOODEN_SHAFT, IRON_SHAFT, GEARBOX, CAMSHAFT, CLUTCH);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PulleyBlockEntity>> PULLEY_ENTITY =
            entity("pulley", PulleyBlockEntity::new, PULLEY);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FlywheelBlockEntity>> FLYWHEEL_ENTITY =
            entity("flywheel", FlywheelBlockEntity::new, FLYWHEEL);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SourceBlockEntity>> SOURCE_ENTITY =
            entity("power_source", SourceBlockEntity::new, HAND_CRANK, ANIMAL_WHIM, UNDERSHOT_WHEEL, OVERSHOT_WHEEL, WINDMILL);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PoweredBellowsBlockEntity>> BELLOWS_ENTITY =
            entity("powered_bellows", PoweredBellowsBlockEntity::new, POWERED_BELLOWS);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TripHammerBlockEntity>> TRIP_HAMMER_ENTITY =
            entity("trip_hammer", TripHammerBlockEntity::new, TRIP_HAMMER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ProcessorBlockEntity>> PROCESSOR_ENTITY =
            entity("power_processor", ProcessorBlockEntity::new, STAMP_MILL, MILLSTONE, SAW);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ChainPumpBlockEntity>> CHAIN_PUMP_ENTITY =
            entity("chain_pump", ChainPumpBlockEntity::new, CHAIN_PUMP);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WinchBlockEntity>> WINCH_ENTITY =
            entity("winch", WinchBlockEntity::new, WINCH);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WoodworkingBenchBlockEntity>> WOODWORKING_BENCH_ENTITY =
            entity("woodworking_bench", WoodworkingBenchBlockEntity::new, WOODWORKING_BENCH);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DripOilerBlockEntity>> DRIP_OILER_ENTITY =
            entity("drip_oiler", DripOilerBlockEntity::new, DRIP_OILER);
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<DripOilerBlockEntity.Oil>> BOTTLED_OIL = TRTRComponents.COMPONENTS.registerComponentType(
            "bottled_oil", builder -> builder.persistent(DripOilerBlockEntity.Oil.CODEC).networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.fromCodec(DripOilerBlockEntity.Oil.CODEC)));

    /** 用过的机器带着自己那副轴承（磨损、油、换上去的瓦）；新的不带。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Journal.Worn>> WORN = TRTRComponents.COMPONENTS.registerComponentType(
            "bearing", builder -> builder.persistent(Journal.Worn.CODEC).networkSynchronized(Journal.Worn.STREAM_CODEC));

    /** 有一行用法提示的物品（tooltip.trtr.&lt;id&gt;）。 */
    private static final Set<String> HINTS = Set.of("wooden_shaft", "iron_shaft", "gearbox", "camshaft", "clutch", "pulley",
            "flywheel", "hand_crank", "animal_whim", "undershot_wheel", "overshot_wheel", "windmill", "powered_bellows",
            "trip_hammer", "stamp_mill", "millstone", "saw", "chain_pump", "winch", "woodworking_bench", "barrel", "drive_belt", "drip_oiler");

    public static void init(IEventBus modBus) {
        modBus.addListener(ShaftMotion::register);
        modBus.addListener(RegisterCapabilitiesEvent.class, event -> event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK, PROCESSOR_ENTITY.get(), (entity, side) -> entity));
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, event -> {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
            if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
                event.getToolTip().add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
            }
            Journal.Worn worn = event.getItemStack().get(WORN.get());
            if (worn != null) event.getToolTip().addAll(worn.describe());
        });
    }

    private static BlockBehaviour.Properties wood() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5F).sound(SoundType.WOOD)
                .noOcclusion().forceSolidOn();
    }

    private static BlockBehaviour.Properties iron() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F).sound(SoundType.METAL)
                .noOcclusion().forceSolidOn();
    }

    private static BlockBehaviour.Properties stone() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.0F).sound(SoundType.STONE)
                .noOcclusion().forceSolidOn();
    }

    /** 登记方块和它的方块物品。 */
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

    private PowerModule() {}
}
