package com.trtr.knowledge;

import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.trtr.TRTR;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.chem.TRTRReactions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.measure.Measures;
import com.trtr.module.Module;
import com.trtr.process.Crucible;
import com.trtr.process.Instrument;
import com.trtr.process.NotebookData;
import net.minecraft.advancements.CriterionTrigger;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 信息、仪器与引导（docs/022）：描述器、仪器、化验台、笔记本、进度触发、感官提示。
 * 规则在 com.trtr.process（Describing、SensoryCues、NotebookData）。
 */
@Module
public final class KnowledgeModule {
    // —— 仪器 ——
    public static final DeferredItem<Item> SAMPLE_BARS = instrument(Instrument.SAMPLE_BARS);
    public static final DeferredItem<Item> TOUCHSTONE = instrument(Instrument.TOUCHSTONE);
    public static final DeferredItem<Item> BLOWPIPE_KIT = instrument(Instrument.BLOWPIPE_KIT);
    public static final DeferredItem<Item> FLAME_TEST_WIRE = instrument(Instrument.FLAME_TEST_WIRE);
    public static final DeferredItem<Item> FIRE_COLOUR_CARD = instrument(Instrument.FIRE_COLOUR_CARD);
    public static final DeferredItem<Item> BALANCE = instrument(Instrument.BALANCE);
    public static final DeferredItem<Item> HYDROMETER = instrument(Instrument.HYDROMETER);
    public static final DeferredItem<Item> LITMUS_PAPER = TRTRItems.ITEMS.register(Instrument.LITMUS_PAPER.id(),
            () -> new InstrumentItem(Instrument.LITMUS_PAPER, new Item.Properties().stacksTo(16)));
    public static final DeferredItem<Item> MERCURY_THERMOMETER = instrument(Instrument.MERCURY_THERMOMETER);
    public static final DeferredItem<Item> PYROMETER = instrument(Instrument.PYROMETER);
    public static final DeferredItem<Item> DYNAMOMETER = instrument(Instrument.DYNAMOMETER);
    public static final DeferredItem<Item> MICROMETER = instrument(Instrument.MICROMETER);
    public static final DeferredItem<Item> BURETTE = instrument(Instrument.BURETTE);
    public static final DeferredItem<Item> SPECTROSCOPE = instrument(Instrument.SPECTROSCOPE);
    public static final DeferredItem<Item> MICROSCOPE = instrument(Instrument.MICROSCOPE);

    /** 蓝玻璃片：带在身上，焰色丝滤去钠黄、看得见钾紫。 */
    public static final DeferredItem<Item> BLUE_GLASS = TRTRItems.ITEMS.registerItem("blue_glass", Item::new);
    /** 气压计：右键看天要不要变。 */
    public static final DeferredItem<Item> BAROMETER = TRTRItems.ITEMS.register("barometer",
            () -> new BarometerItem(new Item.Properties().stacksTo(1)));
    /** 仪器的制造质量（crude / fine；标准的不写）。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> INSTRUMENT_QUALITY =
            TRTRComponents.COMPONENTS.registerComponentType("instrument_quality",
                    builder -> builder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));
    /** 仪器自己的零点偏差，单位同读数：第一次用时才定下来，量一次冰水、清水就对准了（{@link Standards}）。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Double>> INSTRUMENT_ZERO =
            TRTRComponents.COMPONENTS.registerComponentType("instrument_zero",
                    builder -> builder.persistent(Codec.DOUBLE).networkSynchronized(ByteBufCodecs.DOUBLE));
    /** 这叠料、这块试样是什么时候、从哪里取的。取样勺自己写，别的东西由料签系上；带着它就不和没有的叠在一起。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<NotebookData.Stamp>> SAMPLED =
            TRTRComponents.COMPONENTS.registerComponentType("sampled",
                    builder -> builder.persistent(com.trtr.measure.Stamps.CODEC).networkSynchronized(com.trtr.measure.Stamps.STREAM_CODEC));
    /** 仪器装配：天平、比重计、温度计、高温计；质量看用的料。 */
    public static final DeferredHolder<net.minecraft.world.item.crafting.RecipeSerializer<?>, net.minecraft.world.item.crafting.RecipeSerializer<InstrumentRecipe>> INSTRUMENT_ASSEMBLY =
            com.trtr.TRTRRecipes.SERIALIZERS.register("instrument_assembly",
                    () -> new net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<>(InstrumentRecipe::new));

    /** 测温锥：进窑，记下到过的最高窑温（±20 K）。 */
    public static final DeferredItem<Item> PYROMETRIC_CONE = TRTRItems.ITEMS.register("pyrometric_cone",
            () -> new PyrometricConeItem(new Item.Properties().stacksTo(16)));
    /** 化验试剂：化验台每次消耗一份。配方由化学模块给出。 */
    public static final DeferredItem<Item> ASSAY_REAGENT = TRTRItems.ITEMS.registerItem("assay_reagent", Item::new);
    public static final DeferredItem<Item> ASSAY_SLIP = TRTRItems.ITEMS.register("assay_slip",
            () -> new AssaySlipItem(new Item.Properties().stacksTo(1)));
    /** 料签：写上产地、炉次和时间，系在一叠料上（{@link #SAMPLED}）。 */
    public static final DeferredItem<Item> SAMPLE_TAG = TRTRItems.ITEMS.register("sample_tag", () -> new SampleTagItem(new Item.Properties()));
    public static final DeferredItem<Item> NOTEBOOK = TRTRItems.ITEMS.register("notebook",
            () -> new NotebookItem(new Item.Properties().stacksTo(1)));

    public static final DeferredBlock<AssayBenchBlock> ASSAY_BENCH = TRTRBlocks.BLOCKS.register("assay_bench",
            () -> new AssayBenchBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD)
                    .strength(2.0F).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredItem<BlockItem> ASSAY_BENCH_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(ASSAY_BENCH);

    // —— 数据组件 ——
    /** 已化验：此后这一叠物品的提示直接显示完整成分。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> ASSAY =
            TRTRComponents.COMPONENTS.registerComponentType("assay",
                    builder -> builder.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));
    /** 测温锥记下的最高窑温，K。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> PEAK_TEMPERATURE =
            TRTRComponents.COMPONENTS.registerComponentType("peak_temperature",
                    builder -> builder.persistent(Codec.intRange(0, 10_000)).networkSynchronized(ByteBufCodecs.VAR_INT));
    /** 测温锥的号数档位（0=06号 1000 K，1=1号 1150 K，2=6号 1250 K，3=10号 1350 K）。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> CONE_GRADE =
            TRTRComponents.COMPONENTS.registerComponentType("cone_grade",
                    builder -> builder.persistent(Codec.intRange(0, 3)).networkSynchronized(ByteBufCodecs.VAR_INT));
    /** 化验单上写的内容。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<AssayReport>> ASSAY_REPORT =
            TRTRComponents.COMPONENTS.registerComponentType("assay_report",
                    builder -> builder.persistent(AssayReport.CODEC).networkSynchronized(AssayReport.STREAM_CODEC));

    // —— 进度触发、玩家附加数据 ——
    public static final DeferredRegister<CriterionTrigger<?>> TRIGGERS =
            DeferredRegister.create(Registries.TRIGGER_TYPE, TRTR.MODID);
    public static final DeferredHolder<CriterionTrigger<?>, MilestoneTrigger> MILESTONE =
            TRIGGERS.register("milestone", MilestoneTrigger::new);

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, TRTR.MODID);
    public static final Supplier<AttachmentType<NotebookData>> NOTEBOOK_DATA = ATTACHMENTS.register("notebook",
            () -> AttachmentType.builder(NotebookData::new).serialize(Notebook.SERIALIZER).copyOnDeath().build());

    private static DeferredItem<Item> instrument(Instrument instrument) {
        return TRTRItems.ITEMS.register(instrument.id(),
                () -> new InstrumentItem(instrument, new Item.Properties().stacksTo(1)));
    }

    public static void init(IEventBus modBus) {
        TRIGGERS.register(modBus);
        ATTACHMENTS.register(modBus);
        modBus.addListener(RegisterPayloadHandlersEvent.class, NotebookPayloads::register);

        for (Instrument instrument : Instrument.values()) {
            InstrumentReach.registerItem(instrument, stack -> stack.getItem() instanceof InstrumentItem item
                    && item.instrument() == instrument);
        }
        // 化验台上有一架天平：站在它四格之内就能读出百分数。
        InstrumentReach.registerBlock(state -> state.is(ASSAY_BENCH.get()), Instrument.BALANCE);

        Warnings.bootstrap();
        KilnRecipes.register(PyrometricConeItem.KILN_RULE);
        // 不是设备、也量得出来的东西：河水、冰雪、烧热的岩面（没烧过的和空气一样，读出来就是气温）。
        Measures.register((level, pos, quantity) -> {
            boolean water = level.getFluidState(pos).is(net.minecraft.tags.FluidTags.WATER);
            return switch (quantity) {
                case DENSITY -> water ? 1 : Double.NaN;
                case ACIDITY -> water ? 7 : Double.NaN;
                case TEMPERATURE -> {
                    if (Standards.isIce(level.getBlockState(pos))) yield Standards.iceK(level, pos);
                    if (water) yield com.trtr.fluid.Atmosphere.waterK(level, pos);
                    double rock = com.trtr.rockbreak.RockBreak.temperatureAt(level, pos);
                    yield rock == com.trtr.fluid.Atmosphere.ambientK(level, pos) ? Double.NaN : rock;
                }
                default -> Double.NaN;
            };
        });

        Notebook.registerReactions(TRTRReactions.all());
        Notebook.registerReactions(com.trtr.chem.BronzeReactions.all());
        Notebook.registerReactions(() -> Crucible.reactions().all());
        // docs/035 第 4 节补：其余模块的反应原来不进目录，方程式永远不显示。同名 id（lime_slaking、
        // nitric_oxide_oxidation）目录只留先登记的那条，顺序由这里决定。
        Notebook.registerReactions(com.trtr.chem.IronChemistry.all());
        Notebook.registerReactions(com.trtr.chem.IronworksChemistry.all());
        Notebook.registerReactions(com.trtr.chem.LimeChemistry.all());
        Notebook.registerReactions(com.trtr.chem.LeadSilverReactions.all());
        Notebook.registerReactions(com.trtr.chem.FluidReactions.all());
        Notebook.registerReactions(com.trtr.chem.SynthesisReactions.all());
        Notebook.registerReactions(com.trtr.chem.ElectricReactions.all());
        Notebook.registerReactions(com.trtr.chem.LateChemReactions.all());
        Notebook.registerReactions(com.trtr.process.geo.GeoReactions.all());
        Notebook.registerReactions(com.trtr.chem.MineSubstances.all());
        Notebook.registerReactions(com.trtr.mineworks.MineGearChemistry.all());
        Notebook.registerReactions(com.trtr.chem.RareMetals.all());
        Notebook.registerReactions(com.trtr.process.CementRules.all());
        Notebook.registerReactions(java.util.List.of(com.trtr.process.Roasting.ARSENOPYRITE_ROASTING, com.trtr.chemworks.ChromeSalts.ROASTING));
        Notebook.registerReactions(java.util.List.of(com.trtr.chem.EnvironmentSubstances.SULFIDE_WASTE_WEATHERING,
                com.trtr.chem.EnvironmentSubstances.MERCURY_FIXATION));
        // 水溶液表是各模块追加的活表：取运行时的内容。
        Notebook.registerReactions(() -> com.trtr.chem.FluidReactions.AQUEOUS.all());
        // 设备步进时真的发生的反应记给 16 格内的玩家（ReactionWatch 已按设备和反应每 10 秒去重）。
        com.trtr.integration.ReactionWatch.setRecorder((server, batch) -> {
            for (net.minecraft.server.level.ServerPlayer player : server.players()) {
                if (player.blockPosition().distSqr(batch.pos()) <= 16 * 16 && !player.isSpectator()) {
                    batch.reactions().forEach(reaction -> Notebook.causedReaction(player, reaction));
                }
            }
        });
        Watchers.bootstrap();
        DeviceCues.bootstrap();
    }

    private KnowledgeModule() {}
}
