package com.trtr.synthesis;

import java.util.Set;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.SynthesisReactions;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.life.Soils;
import com.trtr.module.Module;
import com.trtr.power.MachineBlock;
import com.trtr.process.MaterialCompatibility.Material;
import com.trtr.process.SoilRules;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 合成与轻金属原料（docs/014 M4d）：合成气、合成氨、氨氧化制硝酸、拜耳法、氢氟酸与冰晶石、
 * 铝热法、合金钢。规则在 com.trtr.process（SynGas、Scrubbing、AmmoniaLoop、NitricPlant、Bayer、Thermite）
 * 与 com.trtr.chem（SynthesisSubstances、SynthesisReactions、AlloySteel）。
 */
@Module
public final class SynthesisModule {
    /** 催化剂的活性（铂网是剩余的铂）：0～1，缺省为 1。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Double>> CATALYST_ACTIVITY =
            TRTRComponents.COMPONENTS.registerComponentType("catalyst_activity",
                    builder -> builder.persistent(Codec.doubleRange(0, 1)).networkSynchronized(ByteBufCodecs.DOUBLE));

    /** 别的模块提供的原料，按标签接收：焦炭（炼铁模块的 coke）、沥青（副产焦炉的 coal_tar_pitch）。 */
    public static final TagKey<Item> COKE = materials("coke");
    public static final TagKey<Item> PITCH = materials("pitch");

    /** 铂粒按量织成铂网（PlatinumGauzeRecipe）。 */
    public static final DeferredHolder<net.minecraft.world.item.crafting.RecipeSerializer<?>,
            net.minecraft.world.item.crafting.RecipeSerializer<PlatinumGauzeRecipe>> GAUZE_WEAVING =
            com.trtr.TRTRRecipes.SERIALIZERS.register("platinum_gauze_weaving",
                    () -> new net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<>(PlatinumGauzeRecipe::new));

    // —— 物品 ——
    public static final DeferredItem<Item> SHIFT_CATALYST = single("shift_catalyst");
    public static final DeferredItem<Item> RAW_IRON_CATALYST = item("raw_iron_catalyst");
    public static final DeferredItem<Item> IRON_CATALYST = single("iron_catalyst");
    public static final DeferredItem<Item> PLATINUM_GAUZE = single("platinum_gauze");
    public static final DeferredItem<Item> SOFT_IRON_LINER = item("soft_iron_liner");
    public static final DeferredItem<Item> GREEN_ANODE = item("green_anode");
    public static final DeferredItem<Item> CARBON_ANODE = item("carbon_anode");
    public static final DeferredItem<Item> ALLOY_STEEL_INGOT = item("alloy_steel_ingot");
    public static final DeferredItem<Item> THERMITE_REGULUS = item("thermite_regulus");
    public static final DeferredItem<Item> AMMONIUM_NITRATE = item("ammonium_nitrate");

    // —— 方块 ——
    public static final DeferredBlock<SynthesisBlock> GAS_PRODUCER = running("gas_producer", brick(), GasProducerBlockEntity::new, 9);
    public static final DeferredBlock<SynthesisBlock> SHIFT_CONVERTER = block("shift_converter", () -> new CatalystBlock(iron(), ShiftConverterBlockEntity::new));
    public static final DeferredBlock<ScrubberBlock> GAS_SCRUBBER = block("gas_scrubber",
            () -> new ScrubberBlock(iron(), Material.IRON, 4000));
    public static final DeferredBlock<ScrubberBlock> STONEWARE_SCRUBBER = block("stoneware_scrubber",
            () -> new ScrubberBlock(brick(), Material.GLAZED, 2000));
    public static final DeferredBlock<ScrubberBlock> LEAD_SCRUBBER = block("lead_scrubber",
            () -> new ScrubberBlock(iron(), Material.LEAD, 2000));
    public static final DeferredBlock<MachineBlock> GAS_COMPRESSOR = block("gas_compressor",
            () -> new MachineBlock(iron(), Block.box(0, 0, 0, 16, 16, 16), CompressorBlockEntity::new));
    public static final DeferredBlock<SynthesisBlock> AMMONIA_CONVERTER = block("ammonia_converter", () -> new CatalystBlock(iron(), AmmoniaConverterBlockEntity::new));
    public static final DeferredBlock<Block> AMMONIA_CONDENSER = block("ammonia_condenser",
            () -> new com.trtr.power.MechBlock(iron(), AmmoniaCondenserBlockEntity::new) {
                @Override
                public boolean connects(net.minecraft.world.level.block.state.BlockState state, net.minecraft.core.Direction side) {
                    return true;
                }
            });
    public static final DeferredBlock<SynthesisBlock> AMMONIA_BURNER = running("ammonia_burner", iron(), AmmoniaBurnerBlockEntity::new, 9);
    public static final DeferredBlock<SynthesisBlock> BAYER_DIGESTER = device("bayer_digester", iron(), DigesterBlockEntity::new);
    public static final DeferredBlock<MachineBlock> ROTARY_KILN = block("rotary_kiln",
            () -> new RotaryKilnBlock(iron(), 10));
    public static final DeferredBlock<SynthesisBlock> LEAD_RETORT = device("lead_retort", iron(), LeadRetortBlockEntity::new);
    public static final DeferredBlock<SynthesisBlock> THERMITE_POT = device("thermite_pot", brick(), ThermitePotBlockEntity::new);
    public static final DeferredBlock<SynthesisBlock> STEEL_LADLE = running("steel_ladle", iron(), LadleBlockEntity::new, 13);
    public static final DeferredBlock<SynthesisBlock> TUBE_FURNACE = device("tube_furnace", brick(), TubeFurnaceBlockEntity::new);

    // —— 方块实体 ——
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<GasProducerBlockEntity>> PRODUCER_ENTITY =
            entity("gas_producer", GasProducerBlockEntity::new, GAS_PRODUCER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ShiftConverterBlockEntity>> SHIFT_ENTITY =
            entity("shift_converter", ShiftConverterBlockEntity::new, SHIFT_CONVERTER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ScrubberBlockEntity>> SCRUBBER_ENTITY =
            entity("gas_scrubber", ScrubberBlockEntity::new, GAS_SCRUBBER, STONEWARE_SCRUBBER, LEAD_SCRUBBER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CompressorBlockEntity>> COMPRESSOR_ENTITY =
            entity("gas_compressor", CompressorBlockEntity::new, GAS_COMPRESSOR);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AmmoniaConverterBlockEntity>> CONVERTER_ENTITY =
            entity("ammonia_converter", AmmoniaConverterBlockEntity::new, AMMONIA_CONVERTER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AmmoniaCondenserBlockEntity>> CONDENSER_ENTITY =
            entity("ammonia_condenser", AmmoniaCondenserBlockEntity::new, AMMONIA_CONDENSER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AmmoniaBurnerBlockEntity>> BURNER_ENTITY =
            entity("ammonia_burner", AmmoniaBurnerBlockEntity::new, AMMONIA_BURNER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DigesterBlockEntity>> DIGESTER_ENTITY =
            entity("bayer_digester", DigesterBlockEntity::new, BAYER_DIGESTER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RotaryKilnBlockEntity>> KILN_ENTITY =
            entity("rotary_kiln", RotaryKilnBlockEntity::new, ROTARY_KILN);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LeadRetortBlockEntity>> RETORT_ENTITY =
            entity("lead_retort", LeadRetortBlockEntity::new, LEAD_RETORT);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ThermitePotBlockEntity>> THERMITE_ENTITY =
            entity("thermite_pot", ThermitePotBlockEntity::new, THERMITE_POT);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LadleBlockEntity>> LADLE_ENTITY =
            entity("steel_ladle", LadleBlockEntity::new, STEEL_LADLE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<TubeFurnaceBlockEntity>> TUBE_FURNACE_ENTITY =
            entity("tube_furnace", TubeFurnaceBlockEntity::new, TUBE_FURNACE);

    /** 有一行用法提示的物品（tooltip.trtr.&lt;id&gt;）。 */
    static final Set<String> HINTS = Set.of("gas_producer", "shift_converter", "gas_scrubber", "stoneware_scrubber", "lead_scrubber", "gas_compressor",
            "ammonia_converter", "ammonia_condenser", "ammonia_burner", "bayer_digester", "rotary_kiln", "lead_retort",
            "thermite_pot", "steel_ladle", "tube_furnace", "soft_iron_liner", "green_anode", "carbon_anode", "raw_iron_catalyst",
            "thermite_regulus");

    /** 催化剂焙烧、阳极焙烧的窑温。 */
    public static final double CATALYST_FIRING_K = 1250;
    public static final double ANODE_BAKING_K = 1250;
    /** 一块碳阳极的碳：够 100 mol 铝（014：每 10 mol 铝烧掉 7.5 mol）。 */
    public static final double ANODE_CARBON_MOL = 75;

    public static double activity(ItemStack stack) {
        return stack.getOrDefault(CATALYST_ACTIVITY.get(), 1.0);
    }

    public static void setActivity(ItemStack stack, double activity) {
        stack.set(CATALYST_ACTIVITY.get(), Math.max(0, Math.min(1, Math.round(activity * 1e9) / 1e9)));
    }

    /** 触媒在床温下过一秒：过了界线就烧结掉一点活性。返回这一秒是不是在烧结。 */
    public static boolean sinter(ItemStack catalyst, double temperatureK, double limitK) {
        if (catalyst.isEmpty() || !com.trtr.process.Sintering.sinters(temperatureK, limitK)) return false;
        setActivity(catalyst, com.trtr.process.Sintering.after(activity(catalyst), temperatureK, limitK));
        return true;
    }

    /** 状态行：在烧结时后面接一句警告。 */
    public static net.minecraft.network.chat.Component sinterWarning(net.minecraft.network.chat.Component status, ItemStack catalyst,
            double temperatureK, double limitK) {
        return catalyst.isEmpty() || !com.trtr.process.Sintering.sinters(temperatureK, limitK) ? status
                : net.minecraft.network.chat.Component.empty().append(status).append(" · ")
                        .append(net.minecraft.network.chat.Component.translatable("message.trtr.catalyst_sintering")
                                .withStyle(net.minecraft.ChatFormatting.RED));
    }

    public static void init(IEventBus modBus) {
        SynthesisSubstances.all();
        SynthesisReactions.installAqueous();
        Compositions.registerDefault(SynthesisModule::defaultComposition);
        KilnRecipes.register(new Firing(RAW_IRON_CATALYST, IRON_CATALYST, CATALYST_FIRING_K));
        KilnRecipes.register(new Firing(GREEN_ANODE, CARBON_ANODE, ANODE_BAKING_K));
        Soils.registerFertilizer(() -> AMMONIUM_NITRATE.get(), SoilRules.Fertilizer.SYNTHETIC_NITROGEN);
        // 合金钢锭进锻炉成条料：成分原样带过去，锻造模块按合金算硬度、韧性。
        com.trtr.forge.Workpieces.registerStockSource(stack -> stack.is(ALLOY_STEEL_INGOT.get())
                && com.trtr.chem.IronProperties.ironMol(Compositions.of(stack)) > 0
                ? com.trtr.forge.Workpieces.barOf(Compositions.of(stack)) : null);
    }

    private static Mixture defaultComposition(ItemStack stack) {
        double t = Heat.AMBIENT_K;
        if (stack.is(CARBON_ANODE.get())) return Mixture.of(t, TRTRSubstances.CARBON, ANODE_CARBON_MOL);
        if (stack.is(AMMONIUM_NITRATE.get())) return Mixture.of(t, SynthesisSubstances.AMMONIUM_NITRATE, 1);
        if (stack.is(com.trtr.life.LifeModule.AMMONIUM_SULFATE.get())) return Mixture.of(t, SynthesisSubstances.AMMONIUM_SULFATE, 1);
        return null;
    }

    /** 窑里把 from 烧成 to。 */
    private record Firing(Supplier<Item> from, Supplier<Item> to, double temperatureK) implements KilnRecipes.Rule {
        @Override
        public boolean accepts(ItemStack stack) {
            return stack.is(from.get());
        }

        @Override
        public ItemStack result(ItemStack stack, double kilnK) {
            return kilnK < temperatureK ? null : new ItemStack(to.get(), stack.getCount());
        }
    }

    private static TagKey<Item> materials(String name) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "materials/" + name));
    }

    private static DeferredItem<Item> item(String name) {
        return TRTRItems.ITEMS.registerItem(name, Item::new);
    }

    private static DeferredItem<Item> single(String name) {
        return TRTRItems.ITEMS.registerItem(name, Item::new, new Item.Properties().stacksTo(1));
    }

    private static BlockBehaviour.Properties iron() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F).sound(SoundType.METAL).noOcclusion();
    }

    private static BlockBehaviour.Properties brick() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_ORANGE).strength(2.0F).sound(SoundType.STONE).noOcclusion();
    }

    private static <B extends Block> DeferredBlock<B> block(String name, Supplier<B> supplier) {
        DeferredBlock<B> block = TRTRBlocks.BLOCKS.register(name, supplier);
        TRTRItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    private static DeferredBlock<SynthesisBlock> device(String name, BlockBehaviour.Properties properties,
            java.util.function.BiFunction<net.minecraft.core.BlockPos, net.minecraft.world.level.block.state.BlockState, ? extends BlockEntity> factory) {
        return block(name, () -> new SynthesisBlock(properties, factory));
    }

    /** 点着了换一个模型、发光的设备。 */
    private static DeferredBlock<SynthesisBlock> running(String name, BlockBehaviour.Properties properties,
            java.util.function.BiFunction<net.minecraft.core.BlockPos, net.minecraft.world.level.block.state.BlockState, ? extends BlockEntity> factory,
            int light) {
        return block(name, () -> new RunningSynthesisBlock(properties, factory, light));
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

    private SynthesisModule() {}
}
