package com.trtr.water;

import com.trtr.measure.Measures;
import com.trtr.measure.Quantity;
import com.trtr.module.Module;
import com.trtr.process.WaterScale;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/** 水的账：一条游戏规则、水体的测点，和河上的堰口；设备都走 {@link Waters}。 */
@Module
public final class WaterModule {
    private static GameRules.Key<GameRules.BooleanValue> finiteWater;
    public static final net.neoforged.neoforge.registries.DeferredBlock<WeirBlock> WEIR = com.trtr.TRTRBlocks.BLOCKS.register("weir",
            () -> new WeirBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(net.minecraft.world.level.material.MapColor.WOOD)
                    .strength(2.0F).sound(net.minecraft.world.level.block.SoundType.WOOD).noOcclusion()));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.BlockItem> WEIR_ITEM = com.trtr.TRTRItems.ITEMS.registerSimpleBlockItem(WEIR);
    /** 串在水管里治水的三样。 */
    public static final net.neoforged.neoforge.registries.DeferredBlock<TreatmentBlock> SAND_FILTER = treatment("sand_filter", TreatmentBlock.Kind.SAND),
            WATER_SOFTENER = treatment("water_softener", TreatmentBlock.Kind.ZEOLITE), TRICKLING_FILTER = treatment("trickling_filter", TreatmentBlock.Kind.STONES);
    public static final net.neoforged.neoforge.registries.DeferredHolder<net.minecraft.world.level.block.entity.BlockEntityType<?>,
            net.minecraft.world.level.block.entity.BlockEntityType<TreatmentBlockEntity>> TREATMENT_ENTITY = com.trtr.TRTRBlockEntities.TYPES.register("water_treatment",
                    () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(TreatmentBlockEntity::new, SAND_FILTER.get(), WATER_SOFTENER.get(), TRICKLING_FILTER.get()).build(null));
    /** 人造沸石：黏土、砂和纯碱一起烧透，磨碎（Gans 1905）。 */
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.Item> RAW_ZEOLITE = com.trtr.TRTRItems.ITEMS.registerItem("raw_zeolite", net.minecraft.world.item.Item::new),
            ZEOLITE = com.trtr.TRTRItems.ITEMS.registerItem("zeolite", net.minecraft.world.item.Item::new);

    /** 纯碱把黏土和砂烧成一体，要到它自己化开（1124 K）以上。 */
    private static final double ZEOLITE_K = 1150;

    private static net.neoforged.neoforge.registries.DeferredBlock<TreatmentBlock> treatment(String name, TreatmentBlock.Kind kind) {
        var block = com.trtr.TRTRBlocks.BLOCKS.register(name, () -> new TreatmentBlock(kind, net.minecraft.world.level.block.state.BlockBehaviour.Properties.of()
                .mapColor(net.minecraft.world.level.material.MapColor.STONE).strength(2.0F).sound(net.minecraft.world.level.block.SoundType.STONE).noOcclusion()));
        com.trtr.TRTRItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    /** 洪水和水库里沉下来的淤泥：一铲子四份河泥。 */
    public static final net.neoforged.neoforge.registries.DeferredBlock<net.minecraft.world.level.block.Block> RIVER_SILT = com.trtr.TRTRBlocks.BLOCKS.register("river_silt",
            () -> new net.minecraft.world.level.block.Block(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(net.minecraft.world.level.material.MapColor.TERRACOTTA_BROWN)
                    .strength(0.5F).sound(net.minecraft.world.level.block.SoundType.MUD).speedFactor(0.6F)));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.BlockItem> RIVER_SILT_ITEM = com.trtr.TRTRItems.ITEMS.registerSimpleBlockItem(RIVER_SILT);
    /** 活门闸：水只许往一边走。潮汐磨坊蓄水、圩田排水都用它。 */
    public static final net.neoforged.neoforge.registries.DeferredBlock<TideGateBlock> TIDE_GATE = com.trtr.TRTRBlocks.BLOCKS.register("tide_gate",
            () -> new TideGateBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(net.minecraft.world.level.material.MapColor.WOOD)
                    .strength(2.0F).sound(net.minecraft.world.level.block.SoundType.WOOD).noOcclusion().forceSolidOn()));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.BlockItem> TIDE_GATE_ITEM = com.trtr.TRTRItems.ITEMS.registerSimpleBlockItem(TIDE_GATE);
    public static final net.neoforged.neoforge.registries.DeferredHolder<net.minecraft.world.level.block.entity.BlockEntityType<?>,
            net.minecraft.world.level.block.entity.BlockEntityType<TideGateBlockEntity>> TIDE_GATE_ENTITY = com.trtr.TRTRBlockEntities.TYPES.register("tide_gate",
                    () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(TideGateBlockEntity::new, TIDE_GATE.get()).build(null));
    public static final net.neoforged.neoforge.registries.DeferredBlock<LockGateBlock> LOCK_GATE = com.trtr.TRTRBlocks.BLOCKS.register("lock_gate",
            () -> new LockGateBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(net.minecraft.world.level.material.MapColor.WOOD)
                    .strength(2.0F).sound(net.minecraft.world.level.block.SoundType.WOOD).noOcclusion().forceSolidOn()));
    public static final net.neoforged.neoforge.registries.DeferredItem<net.minecraft.world.item.BlockItem> LOCK_GATE_ITEM = com.trtr.TRTRItems.ITEMS.registerSimpleBlockItem(LOCK_GATE);
    public static final net.neoforged.neoforge.registries.DeferredHolder<net.minecraft.world.level.block.entity.BlockEntityType<?>,
            net.minecraft.world.level.block.entity.BlockEntityType<LockGateBlockEntity>> LOCK_GATE_ENTITY = com.trtr.TRTRBlockEntities.TYPES.register("lock_gate",
                    () -> net.minecraft.world.level.block.entity.BlockEntityType.Builder.of(LockGateBlockEntity::new, LOCK_GATE.get()).build(null));

    private static GameRules.Key<GameRules.BooleanValue> floodsRule;

    /** trtrFloods（默认开）：大雨后河水漫岸、风暴潮上岸。关掉就只在河里涨落。 */
    static boolean floods(Level level) {
        return floodsRule == null || level.getGameRules().getBoolean(floodsRule);
    }

    /** trtrFiniteWater（默认开）：死水不会自己生出新的水源。 */
    public static boolean finite(Level level) {
        return finiteWater == null || level.getGameRules().getBoolean(finiteWater);
    }

    private static final java.util.Set<String> HINTS = java.util.Set.of("weir", "lock_gate", "sand_filter", "water_softener", "trickling_filter", "raw_zeolite", "zeolite", "tide_gate", "river_silt");

    public static void init(IEventBus modBus) {
        com.trtr.chem.WaterChemistry.init();
        com.trtr.crafting.KilnRecipes.register(new com.trtr.crafting.KilnRecipes.Rule() {
            @Override
            public boolean accepts(net.minecraft.world.item.ItemStack stack) {
                return stack.is(RAW_ZEOLITE.get());
            }

            @Override
            public net.minecraft.world.item.ItemStack result(net.minecraft.world.item.ItemStack stack, double temperatureK) {
                return temperatureK < ZEOLITE_K ? null : new net.minecraft.world.item.ItemStack(ZEOLITE.get(), stack.getCount());
            }
        });
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent.class, event -> {
            var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
            if (id.getNamespace().equals(com.trtr.TRTR.MODID) && HINTS.contains(id.getPath())) {
                event.getToolTip().add(net.minecraft.network.chat.Component.translatable("tooltip.trtr." + id.getPath()).withStyle(net.minecraft.ChatFormatting.GRAY));
            }
        });
        modBus.addListener(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent.class, event -> event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, TREATMENT_ENTITY.get(), (entity, side) -> new com.trtr.fluid.ItemPort(entity)));
        // In common setup, so that it is asked before the plain "water is water" of the knowledge module.
        modBus.addListener(FMLCommonSetupEvent.class, event -> event.enqueueWork(() -> {
            finiteWater = GameRules.register("trtrFiniteWater", GameRules.Category.UPDATES, GameRules.BooleanValue.create(true));
            floodsRule = GameRules.register("trtrFloods", GameRules.Category.UPDATES, GameRules.BooleanValue.create(true));
            Measures.register(WaterModule::measure);
        }));
    }

    /** 水体的真值，给 {@link Measures}：流量（泉和河）、还剩几成满、水温、比重、浑浊度。酸碱由环境模块报。 */
    private static double measure(Level level, BlockPos pos, Quantity quantity) {
        if (!(level instanceof ServerLevel server)) return Double.NaN;
        if (level.getBlockState(pos).getBlock() instanceof WeirBlock) {
            Dams.Dam dam = WaterData.get(server).dams.of(pos);
            if (dam == null || dam.room == null) return Double.NaN;
            return switch (quantity) {
                case FLOW -> WaterScale.litresPerSecond(dam.spilling);
                case LEVEL -> dam.capacity() <= 0 ? 0 : 100 * dam.volume / dam.capacity();
                default -> Double.NaN;
            };
        }
        if (!level.getFluidState(pos).is(FluidTags.WATER)) return Double.NaN;
        return switch (quantity) {
            case FLOW -> Waters.flow(server, pos) <= 0 ? Double.NaN : WaterScale.litresPerSecond(Waters.flow(server, pos));
            case LEVEL -> Waters.living(server, pos) ? Waters.brim(server, pos) : Waters.fullness(server, pos);
            case TEMPERATURE -> Waters.temperatureK(server, pos);
            case DENSITY -> Waters.sample(server, pos).density();
            case TURBIDITY -> 1000 * Waters.sample(server, pos).suspended().totalMass();
            default -> Double.NaN;
        };
    }

    private WaterModule() {}
}
