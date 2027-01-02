package com.trtr.heat;

import java.util.Set;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.crafting.KilnRecipes;
import com.trtr.module.Module;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.FurnaceFuel;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** 热（docs/057）自己的东西：刚劈开的湿木柴和晾着的湿柴垛，换热器。 */
@Module
public final class HeatModule {
    /** 刚劈开的木柴，断面颜色深，掂着沉。烧得着，可是先要把里头的水烧成汽。 */
    public static final DeferredItem<Item> GREEN_FIREWOOD = TRTRItems.ITEMS.registerSimpleItem("green_firewood");

    public static final DeferredBlock<GreenStackBlock> GREEN_STACK = TRTRBlocks.BLOCKS.register("green_firewood_stack", () -> new GreenStackBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0F).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GreenStackBlockEntity>> GREEN_STACK_ENTITY = TRTRBlockEntities.TYPES.register(
            "green_firewood_stack", () -> BlockEntityType.Builder.of(GreenStackBlockEntity::new, GREEN_STACK.get()).build(null));

    /** 固定砖炭窑（docs/055 第 47 条）：砖砌可反复装卸炭窑，关门即封严，还能用空陶罐接木焦油。 */
    public static final DeferredBlock<CharcoalKilnBlock> CHARCOAL_KILN = TRTRBlocks.BLOCKS.register("charcoal_kiln", () -> new CharcoalKilnBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(2.0F, 5.0F).sound(SoundType.STONE).noOcclusion()
                    .lightLevel(state -> state.getValue(CharcoalKilnBlock.LIT) ? (state.getValue(CharcoalKilnBlock.OPEN) ? 10 : 5) : 0)));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CharcoalKilnBlockEntity>> CHARCOAL_KILN_ENTITY = TRTRBlockEntities.TYPES.register(
            "charcoal_kiln", () -> BlockEntityType.Builder.of(CharcoalKilnBlockEntity::new, CHARCOAL_KILN.get()).build(null));

    /** 换热器：烟从陶管里过，进炉的风从管子外面过，烟带走的热还回炉里一半。压在炉顶、窑口上，它自己也是一节烟囱。 */
    public static final DeferredBlock<Block> RECUPERATOR = TRTRBlocks.BLOCKS.register("recuperator", () -> new Block(
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_ORANGE).strength(2.5F, 6.0F).sound(SoundType.STONE).requiresCorrectToolForDrops()));
    /** 烟气比外面热的那一截，陶管换热器还得回来几成：十九世纪的陶管换热器四到六成。 */
    public static final double RECUPERATED = 0.5;

    /** 保温砖：耐火泥里掺的草烧没了，留下一肚子气孔，轻，不传热。 */
    public static final DeferredItem<Item> RAW_INSULATING_BRICK = TRTRItems.ITEMS.registerSimpleItem("raw_insulating_brick");
    public static final DeferredItem<Item> INSULATING_BRICK = TRTRItems.ITEMS.registerSimpleItem("insulating_brick");
    public static final DeferredBlock<Block> INSULATING_BRICKS = TRTRBlocks.BLOCKS.register("insulating_bricks", () -> new Block(
            BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(1.0F, 3.0F).sound(SoundType.TUFF).requiresCorrectToolForDrops()));
    private static final double INSULATING_FIRED_K = 1300;
    private static final KilnRecipes.Rule INSULATING_RULE = new KilnRecipes.Rule() {
        @Override public boolean accepts(ItemStack stack) {
            return stack.is(RAW_INSULATING_BRICK.get());
        }

        @Override public ItemStack result(ItemStack stack, double temperatureK) {
            return temperatureK >= INSULATING_FIRED_K ? new ItemStack(INSULATING_BRICK.get(), stack.getCount()) : null;
        }
    };

    static {
        TRTRItems.ITEMS.registerSimpleBlockItem(INSULATING_BRICKS);
        TRTRItems.ITEMS.registerSimpleBlockItem(GREEN_STACK);
        TRTRItems.ITEMS.registerSimpleBlockItem(CHARCOAL_KILN);
        TRTRItems.ITEMS.registerSimpleBlockItem(RECUPERATOR);
    }

    // ---- 汽管（docs/059）

    private static BlockBehaviour.Properties iron() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.5F, 6.0F).sound(SoundType.METAL).noOcclusion().requiresCorrectToolForDrops();
    }

    private static <T extends Block> DeferredBlock<T> piece(String name, java.util.function.Supplier<T> block) {
        DeferredBlock<T> made = TRTRBlocks.BLOCKS.register(name, block);
        TRTRItems.ITEMS.registerSimpleBlockItem(made);
        return made;
    }

    private static <T extends net.minecraft.world.level.block.entity.BlockEntity> DeferredHolder<BlockEntityType<?>, BlockEntityType<T>> entity(
            String name, BlockEntityType.BlockEntitySupplier<T> factory, DeferredBlock<?> block) {
        return TRTRBlockEntities.TYPES.register(name, () -> BlockEntityType.Builder.of(factory, block.get()).build(null));
    }

    public static final DeferredBlock<SteamPipeBlock> STEAM_PIPE = piece("steam_pipe", () -> new SteamPipeBlock(iron(), true));
    public static final DeferredBlock<SteamPipeBlock> EXHAUST_PIPE = piece("exhaust_pipe", () -> new SteamPipeBlock(iron(), false));
    public static final DeferredBlock<SteamValveBlock> STEAM_VALVE = piece("steam_valve", () -> new SteamValveBlock(iron()));
    public static final DeferredBlock<SteamDeviceBlock> STEAM_TRAP = piece("steam_trap", () -> new SteamDeviceBlock(iron(), Block.box(3, 2, 3, 13, 14, 13), SteamDevices.Trap::new));
    public static final DeferredBlock<SteamDeviceBlock> REDUCING_VALVE = piece("reducing_valve", () -> new SteamDeviceBlock(iron(), Block.box(3, 3, 0, 13, 16, 16), SteamDevices.Reducer::new));
    public static final DeferredBlock<SteamDeviceBlock.Inline> CALORIFIER = piece("calorifier", () -> new SteamDeviceBlock.Inline(iron(), Block.box(0, 2, 2, 16, 14, 14), SteamDevices.Calorifier::new));
    public static final DeferredBlock<SteamDeviceBlock.Inline> RADIATOR = piece("cast_iron_radiator", () -> new SteamDeviceBlock.Inline(iron(), Block.box(0, 0, 9, 16, 14, 15), SteamDevices.Radiator::new));
    public static final DeferredBlock<SteamDeviceBlock> ACCUMULATOR = piece("steam_accumulator", () -> new SteamDeviceBlock(iron(), Block.box(1, 0, 0, 15, 16, 16), SteamDevices.Accumulator::new));
    public static final DeferredBlock<SteamDeviceBlock.Inline> COOLING_TOWER = piece("cooling_tower", () -> new SteamDeviceBlock.Inline(
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5F).sound(SoundType.WOOD).noOcclusion(), Block.box(0, 0, 0, 16, 16, 16), CoolingTower::new));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CoolingTower>> COOLING_TOWER_ENTITY = entity("cooling_tower", CoolingTower::new, COOLING_TOWER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SteamDevices.Trap>> STEAM_TRAP_ENTITY = entity("steam_trap", SteamDevices.Trap::new, STEAM_TRAP);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SteamDevices.Reducer>> REDUCING_VALVE_ENTITY = entity("reducing_valve", SteamDevices.Reducer::new, REDUCING_VALVE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SteamDevices.Calorifier>> CALORIFIER_ENTITY = entity("calorifier", SteamDevices.Calorifier::new, CALORIFIER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SteamDevices.Radiator>> RADIATOR_ENTITY = entity("cast_iron_radiator", SteamDevices.Radiator::new, RADIATOR);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SteamDevices.Accumulator>> ACCUMULATOR_ENTITY = entity("steam_accumulator", SteamDevices.Accumulator::new, ACCUMULATOR);

    private static final Set<String> HINTS = Set.of("steam_pipe", "exhaust_pipe", "steam_valve", "steam_trap", "reducing_valve", "calorifier", "cast_iron_radiator", "steam_accumulator", "cooling_tower",
            "green_firewood", "green_firewood_stack", "charcoal_kiln", "recuperator", "raw_insulating_brick", "insulating_bricks");

    public static void init(IEventBus modBus) {
        FurnaceBlockEntity.registerFuel(FurnaceFuel.GREEN_FIREWOOD, GREEN_FIREWOOD);
        KilnRecipes.register(INSULATING_RULE);
        com.trtr.measure.Measures.register(SteamMains::measure);
        com.trtr.fluid.FluidTransport.registerCooling(HeatModule::cooled);
        NeoForge.EVENT_BUS.addListener((ItemTooltipEvent event) -> {
            var id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
            if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
                event.getToolTip().add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
            }
        });
    }

    /** 液体顺着一段不分岔的管子走：每一格看多粗、包没包毡，一路凉到和外面差不多为止。 */
    private static double cooled(net.minecraft.world.level.Level level, java.util.List<net.minecraft.core.BlockPos> pipes, double departK, double milliBuckets) {
        double wattsPerK = 0;
        for (net.minecraft.core.BlockPos pos : pipes) {
            if (!level.isLoaded(pos)) continue;
            var state = level.getBlockState(pos);
            if (!(state.getBlock() instanceof com.trtr.fluid.PipeBlock pipe)) continue;
            wattsPerK += pipe.gravityOnly() ? com.trtr.process.PipeHeat.OPEN_TROUGH
                    : com.trtr.process.PipeHeat.wallWattsPerK(pipe.bore().diameter(), state.getValue(com.trtr.fluid.PipeBlock.LAGGED));
        }
        return com.trtr.process.PipeHeat.arrives(departK, com.trtr.fluid.Atmosphere.ambientK(level, pipes.get(pipes.size() / 2)), wattsPerK, milliBuckets);
    }

    private HeatModule() {}
}
