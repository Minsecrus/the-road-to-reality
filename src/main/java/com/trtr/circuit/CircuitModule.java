package com.trtr.circuit;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.TRTRMenus;
import com.trtr.TRTRRecipes;
import com.trtr.module.Module;
import com.trtr.semiconductor.ChipDesign;
import com.trtr.settler.Professions;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** 电路：元件、电路板、电工台，和装板子的机器。元件的约定见 {@link Part}，求解见 {@code circuit.solve}，理由见 docs/042。 */
@Module
public final class CircuitModule {
    // —— 组件 ——
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Board>> BOARD =
            TRTRComponents.COMPONENTS.registerComponentType("circuit_board", builder -> builder.persistent(Board.CODEC).networkSynchronized(Board.STREAM_CODEC));
    /** 元件是照什么尺寸做的。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Making.Recipe>> MADE =
            TRTRComponents.COMPONENTS.registerComponentType("circuit_made", builder -> builder.persistent(Making.Recipe.CODEC)
                    .networkSynchronized(ByteBufCodecs.fromCodec(Making.Recipe.CODEC)));
    /** 检波矿石各不相同：灵敏的点在哪里由这个数定。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> CRYSTAL =
            TRTRComponents.COMPONENTS.registerComponentType("circuit_crystal", builder -> builder.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    // —— 元件 ——
    public static final DeferredItem<Item> RESISTOR = made("resistor", Making.RESISTOR, 1000);
    public static final DeferredItem<Item> RHEOSTAT = made("rheostat", Making.RHEOSTAT, 1e4);
    public static final DeferredItem<Item> COIL = made("coil", Making.COIL, 50, 8);
    public static final DeferredItem<Item> SLIDER_COIL = made("slider_coil", Making.SLIDER_COIL, 80, 8);
    public static final DeferredItem<Item> CAPACITOR = made("paper_capacitor", Making.CAPACITOR, 100, 0.1);
    public static final DeferredItem<Item> VARIABLE_CAPACITOR = made("variable_capacitor", Making.VARIABLE_CAPACITOR, 13);
    public static final DeferredItem<Item> RELAY = made("relay", Making.RELAY, 10000);
    /**
     * 方铅矿检波器：最好的点上，每 45 mV 电流涨 e 倍，两微安起步。零偏压时约两万欧，和当年量过的方铅矿检波器相仿（1～5 万欧）。
     */
    public static final Part GALENA = new Part(Part.Kind.DIODE, 2e-6, 0.045, 200);
    public static final DeferredItem<Item> CRYSTAL_DETECTOR = TRTRItems.ITEMS.registerItem("crystal_detector", CrystalDetectorItem::new);

    // —— 装在机器上的 ——
    public static final DeferredItem<Item> HEADPHONES = single("headphones");
    public static final DeferredItem<Item> LOUDSPEAKER = single("loudspeaker");
    /** 金属屑检波器，连着继电器、小锤和纸带记录器：火花时代的收报机就是它。 */
    public static final DeferredItem<Item> COHERER = single("coherer");
    public static final DeferredItem<Item> MORSE_KEY = single("morse_key");
    public static final DeferredItem<Item> MICROPHONE = single("carbon_microphone");

    // —— 材料 ——
    public static final DeferredItem<Item> MAGNET_WIRE = TRTRItems.ITEMS.registerItem("magnet_wire", Item::new);
    public static final DeferredItem<Item> TIN_FOIL = TRTRItems.ITEMS.registerItem("tin_foil", Item::new);
    public static final DeferredItem<Item> COPPER_FOIL = TRTRItems.ITEMS.registerItem("copper_foil", Item::new);

    // —— 板子 ——
    public static final DeferredItem<BoardItem> WOODEN_BOARD = board("wooden_circuit_board", Board.Kind.WOODEN);
    public static final DeferredItem<BoardItem> CHASSIS_BOARD = board("chassis_circuit_board", Board.Kind.CHASSIS);
    public static final DeferredItem<BoardItem> COPPER_CLAD_BOARD = board("copper_clad_board", Board.Kind.COPPER_CLAD);
    public static final DeferredItem<BoardItem> PRINTED_BOARD = board("printed_circuit_board", Board.Kind.PRINTED);
    public static final DeferredItem<CircuitBlueprintItem> CIRCUIT_BLUEPRINT = TRTRItems.ITEMS.registerItem("circuit_blueprint", CircuitBlueprintItem::new,
            new Item.Properties().stacksTo(1));

    // —— 方块 ——
    public static final DeferredBlock<BenchBlock> ELECTRICIAN_BENCH = block("electrician_bench", () -> new BenchBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0F).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredBlock<CircuitBlock> CRYSTAL_RECEIVER = block("crystal_receiver",
            () -> new CircuitBlock(wood(), CircuitBlock.Kind.CRYSTAL_RECEIVER, Block.box(1, 0, 2, 15, 9, 14), ReceiverBlockEntity::new));
    public static final DeferredBlock<CircuitBlock> RADIO_RECEIVER = block("radio_receiver",
            () -> new CircuitBlock(wood(), CircuitBlock.Kind.RADIO_RECEIVER, Block.box(1, 0, 3, 15, 14, 13), ReceiverBlockEntity::new));
    public static final DeferredBlock<CircuitBlock> SPARK_TRANSMITTER = block("spark_transmitter",
            () -> new CircuitBlock(wood(), CircuitBlock.Kind.SPARK_TRANSMITTER, Block.box(1, 0, 2, 15, 14, 14), TransmitterBlockEntity::new));
    public static final DeferredBlock<CircuitBlock> RADIO_TRANSMITTER = block("radio_transmitter",
            () -> new CircuitBlock(metal(), CircuitBlock.Kind.RADIO_TRANSMITTER, Block.box(0, 0, 1, 16, 16, 15), TransmitterBlockEntity::new));
    public static final DeferredBlock<CircuitBlock> CONTROL_CABINET = block("control_cabinet",
            () -> new CircuitBlock(metal(), CircuitBlock.Kind.CONTROL_CABINET, Block.box(0, 0, 0, 16, 16, 16), CabinetBlockEntity::new));
    public static final DeferredBlock<CircuitBlock> OSCILLOSCOPE = block("oscilloscope",
            () -> new CircuitBlock(metal(), CircuitBlock.Kind.OSCILLOSCOPE, Block.box(2, 0, 0, 14, 14, 16), ScopeBlockEntity::new));
    public static final DeferredBlock<AerialWireBlock> AERIAL_WIRE = block("aerial_wire", () -> new AerialWireBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.NONE).strength(0.3F).sound(SoundType.CHAIN).noOcclusion().noCollission()));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BenchBlockEntity>> BENCH_ENTITY =
            entity("electrician_bench", BenchBlockEntity::new, ELECTRICIAN_BENCH);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ReceiverBlockEntity>> RECEIVER_ENTITY =
            entity("radio_receiver", ReceiverBlockEntity::new, CRYSTAL_RECEIVER, RADIO_RECEIVER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TransmitterBlockEntity>> TRANSMITTER_ENTITY =
            entity("radio_transmitter", TransmitterBlockEntity::new, SPARK_TRANSMITTER, RADIO_TRANSMITTER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CabinetBlockEntity>> CABINET_ENTITY =
            entity("control_cabinet", CabinetBlockEntity::new, CONTROL_CABINET);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ScopeBlockEntity>> SCOPE_ENTITY =
            entity("oscilloscope", ScopeBlockEntity::new, OSCILLOSCOPE);

    public static final DeferredHolder<MenuType<?>, MenuType<BenchMenu>> BENCH_MENU =
            TRTRMenus.MENUS.register("electrician_bench", () -> new MenuType<>(BenchMenu::new, FeatureFlags.DEFAULT_FLAGS));
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<MagnetWireRecipe>> MAGNET_WIRE_WINDING =
            TRTRRecipes.SERIALIZERS.register("magnet_wire_winding", () -> new SimpleCraftingRecipeSerializer<>(MagnetWireRecipe::new));

    /** 对着话筒说话要凑多近，格。 */
    private static final double MICROPHONE_REACH = 4;

    public static void init(IEventBus modBus) {
        Part.PART.getId(); // registers the component
        Etching.register();
        Professions.register(new AssemblerJob());
        com.trtr.storage.Nearby.bench(BenchMenu.class, BenchMenu::at);
        ChipDesign.registerSource(CircuitModule::design);
        modBus.addListener(RegisterPayloadHandlersEvent.class, CircuitPayloads::register);
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, event -> Parts.tooltip(event.getItemStack(), event.getToolTip()));
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickBlock.class, Etching::onRightClick);
        NeoForge.EVENT_BUS.addListener(ServerChatEvent.class, CircuitModule::spoken);
        NeoForge.EVENT_BUS.addListener(LevelEvent.Unload.class, Ether::forget);
    }

    /** 一块装好的板子就是一张芯片的图：掩模台照它刻。 */
    private static ChipDesign design(ItemStack stack) {
        Board board = Board.of(stack);
        if (board == null || board.parts().isEmpty()) return null;
        Map<Part.Kind, Integer> counts = new EnumMap<>(Part.Kind.class);
        double ohms = 0, farads = 0;
        for (Board.Placed placed : board.parts()) {
            Part part = placed.part();
            counts.merge(part.kind(), 1, Integer::sum);
            if (part.kind() == Part.Kind.RESISTOR) ohms += part.a();
            if (part.kind() == Part.Kind.CAPACITOR) farads += part.a();
        }
        return Board.CODEC.encodeStart(NbtOps.INSTANCE, board).result().orElse(null) instanceof CompoundTag tag
                ? new ChipDesign(stack.getHoverName().getString(), counts, ohms, farads, tag) : null;
    }

    /** 站在开着的话筒跟前说的话，也从天线出去。 */
    private static void spoken(ServerChatEvent event) {
        ServerPlayer player = event.getPlayer();
        for (Ether.Station station : List.copyOf(Ether.of(player.level()).stations())) {
            if (station instanceof TransmitterBlockEntity transmitter && transmitter.voice() && transmitter.onAir() != null
                    && player.distanceToSqr(station.at().getCenter()) <= MICROPHONE_REACH * MICROPHONE_REACH) transmitter.send(event.getRawText());
        }
    }

    // —— 登记的助手 ——
    private static DeferredItem<Item> made(String name, Making kind, double... usual) {
        return TRTRItems.ITEMS.register(name, () -> {
            Making.Recipe recipe = kind.nearest(usual);
            return new Item(new Item.Properties().component(Part.PART.get(), kind.part(recipe, 1)).component(MADE.get(), recipe));
        });
    }

    private static DeferredItem<Item> single(String name) {
        return TRTRItems.ITEMS.registerItem(name, Item::new, new Item.Properties().stacksTo(16));
    }

    private static DeferredItem<BoardItem> board(String name, Board.Kind kind) {
        return TRTRItems.ITEMS.registerItem(name, properties -> new BoardItem(properties, kind), new Item.Properties().stacksTo(16));
    }

    private static <B extends Block> DeferredBlock<B> block(String name, Supplier<B> supplier) {
        DeferredBlock<B> block = TRTRBlocks.BLOCKS.register(name, supplier);
        TRTRItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    private static BlockBehaviour.Properties wood() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.0F).sound(SoundType.WOOD).noOcclusion();
    }

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5F).sound(SoundType.METAL).noOcclusion();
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

    private CircuitModule() {}

    /** 矿石检波器：每块方铅矿第一次拿到手里时，灵敏的点在哪里就定了。 */
    public static class CrystalDetectorItem extends Item {
        CrystalDetectorItem(Properties properties) {
            super(properties.component(Part.PART.get(), GALENA));
        }

        @Override
        public void onCraftedBy(ItemStack stack, net.minecraft.world.level.Level level, net.minecraft.world.entity.player.Player player) {
            if (!level.isClientSide()) stack.set(CRYSTAL.get(), 1 + level.random.nextInt(1000));
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, net.minecraft.world.item.TooltipFlag flag) {
            if (stack.has(CRYSTAL.get())) lines.add(Component.translatable("tooltip.trtr.crystal_detector.stone", stack.get(CRYSTAL.get())).withStyle(net.minecraft.ChatFormatting.GRAY));
        }
    }
}
