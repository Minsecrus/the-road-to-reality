package com.trtr.environment;

import java.util.function.Supplier;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.TRTRRecipes;
import com.trtr.chem.EnvironmentSubstances;
import com.trtr.crafting.KilnRecipes;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.measure.Measures;
import com.trtr.measure.Quantity;
import com.trtr.life.Quern;
import com.trtr.life.SoilEvents;
import com.trtr.life.Soils;
import com.trtr.module.Module;
import com.trtr.power.PowerRecipes;
import com.trtr.process.KilnRules;
import com.trtr.process.RedMudRules;
import com.trtr.process.SoilRules;
import com.trtr.process.SoilRules.Needs;
import com.trtr.process.SoilRules.Soil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 污染与环境（docs/018「污染与环境」、015「环境后果」、ADR-014）。规则在 process.PollutionRules，存取在 {@link Pollution}，
 * 事件接线在 {@link EnvironmentEvents}。全部后果受规则 trtrPollution（世界模块登记）控制。
 */
@Module
public final class EnvironmentModule {
    // ---- 治理设备
    public static final DeferredBlock<PondBlock> NEUTRALIZATION_POND = withItem("neutralization_pond",
            () -> new PondBlock(stone(MapColor.QUARTZ).noOcclusion()));
    public static final DeferredBlock<PondBlock> TAILINGS_POND = withItem("tailings_pond",
            () -> new PondBlock(stone(MapColor.CLAY).noOcclusion()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PondBlockEntity>> POND_ENTITY =
            TRTRBlockEntities.TYPES.register("environment_pond", () -> BlockEntityType.Builder.of(PondBlockEntity::new,
                    NEUTRALIZATION_POND.get(), TAILINGS_POND.get()).build(null));

    // ---- 废物与废物利用
    /** 硫化钙废渣（路布兰渣）：遇潮放 H2S。制碱模块落地之前的替身，没有配方。 */
    public static final DeferredBlock<Block> SULFIDE_WASTE = withItem("sulfide_waste",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_YELLOW).strength(0.8F).sound(SoundType.GRAVEL)));
    /** 赤泥：拜耳法溶出器沉下来的碱泥，要筑坝堆存。 */
    public static final DeferredBlock<RedMudBlock> RED_MUD = withItem("red_mud", () -> new RedMudBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.TERRACOTTA_RED).strength(0.5F).sound(SoundType.MUD).speedFactor(0.5F).randomTicks()));
    /** 赤泥砖坯：赤泥掺一半黏土，烧出来就是普通的砖。 */
    public static final DeferredItem<Item> RAW_RED_MUD_BRICK = TRTRItems.ITEMS.registerItem("raw_red_mud_brick", Item::new);
    /** 渣砖：四块炉渣铸成一块。 */
    public static final DeferredBlock<Block> SLAG_BRICKS = withItem("slag_bricks", () -> new Block(stone(MapColor.COLOR_GRAY)));
    /** 铺路料：炉渣掺砾石。 */
    public static final DeferredBlock<Block> SLAG_PAVING = withItem("slag_paving",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(1.0F).sound(SoundType.GRAVEL)
                    .speedFactor(1.1F)));
    /** 矿渣粉：矿渣水泥的原料（石磨、水力磨磨炉渣得到）。 */
    public static final DeferredItem<Item> GROUND_SLAG = TRTRItems.ITEMS.registerItem("ground_slag", Item::new);
    /** 铁红颜料：黄铁矿烧渣研细。 */
    public static final DeferredItem<Item> IRON_RED = TRTRItems.ITEMS.registerItem("iron_red_pigment", Item::new);
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<IronRedRecipe>> IRON_RED_RECIPE =
            TRTRRecipes.SERIALIZERS.register("environment_iron_red", () -> new SimpleCraftingRecipeSerializer<>(IronRedRecipe::new));

    /** 手磨一块炉渣出 1 份矿渣粉，水力磨出 2 份。 */
    public static final int MILLED_SLAG = 2;

    /** 能投进中和池的石灰。 */
    public static final TagKey<Item> NEUTRALIZING_LIME = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "neutralizing_lime"));
    /** 丢进水里会弄脏水的物品（尾矿）。 */
    public static final TagKey<Item> FOULS_WATER = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "waste/fouls_water"));

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, TRTR.MODID);
    /** 区块的污染状态；读写走 {@link Pollution}。 */
    public static final Supplier<AttachmentType<PollutionData>> POLLUTION = ATTACHMENTS.register("pollution",
            () -> AttachmentType.builder(PollutionData::new).serialize(PollutionData.SERIALIZER).build());

    public static void init(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        EnvironmentSubstances.init();
        MercuryTaint.init();

        // 来源：到了露天的气体；蚀穿的容器漏出来的液体。地里冲下来的肥由 Soils 交给 Waters.discharge
        Atmosphere.registerOpenAirListener(Pollution::emit);
        VesselBlockEntity.registerLeakListener((level, pos, leaked) -> Pollution.spill(level, pos, leaked));

        // 淘砂搅起的泥、溜槽直接排进河里的尾矿；尾矿池收溜槽的尾矿，澄清水回用给相邻的湿法设备（docs/019 尾矿）
        com.trtr.dressing.Emissions.setWaterSink((level, pos, units) -> {
            if (level instanceof ServerLevel server && Pollution.enabled(server)) Pollution.addMud(server, pos, units);
        });
        com.trtr.dressing.SluiceBlockEntity.registerTailingsSink((level, outlet, tailings) -> {
            for (BlockPos target : new BlockPos[] {outlet, outlet.below()}) {
                if (level.getBlockEntity(target) instanceof PondBlockEntity pond && !pond.neutralizing()) {
                    int taken = pond.addTailings(tailings);
                    if (taken > 0) return tailings.copyWithCount(tailings.getCount() - taken);
                }
            }
            if (level instanceof ServerLevel server && level.getFluidState(outlet).is(FluidTags.WATER)) {
                if (Pollution.enabled(server)) Pollution.addSludge(server, outlet, EnvironmentEvents.solids(tailings));
                return ItemStack.EMPTY;
            }
            return tailings;
        });
        com.trtr.dressing.DressingMachineBlockEntity.registerWaterSource((level, pos) ->
                level.getBlockEntity(pos) instanceof PondBlockEntity pond && !pond.neutralizing());

        // 赤泥：沉降池、滤架里沉下来就是一件一件的；含铁，高炉按成分收；掺黏土烧砖
        VesselBlockEntity.registerMixedForm(RedMudRules::isRedMud, RED_MUD, RedMudRules.MOL_PER_LAYER, RedMudRules.standard());
        com.trtr.component.Compositions.registerDefault(stack -> stack.is(RED_MUD.asItem()) ? RedMudRules.standard() : null);
        KilnRecipes.register(new KilnRecipes.Rule() {
            @Override
            public boolean accepts(ItemStack stack) {
                return stack.is(RAW_RED_MUD_BRICK.get());
            }

            @Override
            public ItemStack result(ItemStack stack, double temperatureK) {
                return KilnRules.ceramicStage(temperatureK) == KilnRules.CeramicStage.RAW ? null
                        : new ItemStack(net.minecraft.world.item.Items.BRICK, stack.getCount());
            }
        });

        modBus.addListener(net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent.class, event -> event.registerBlockEntity(
                net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, POND_ENTITY.get(), (entity, side) -> new com.trtr.fluid.ItemPort(entity)));

        // 后果：作物减产（熏害、脏水灌溉、土壤 pH 漂移）
        Soils.registerYieldModifier(EnvironmentModule::yieldModifier);

        // 废物利用：炉渣磨成矿渣粉
        Quern.register(() -> TRTRItems.SLAG.get(), () -> new ItemStack(GROUND_SLAG.get()));
        PowerRecipes.registerMilling(input -> input.is(TRTRItems.SLAG.get())
                ? new ItemStack(GROUND_SLAG.get(), MILLED_SLAG) : ItemStack.EMPTY);

        // 读数：石蕊对着水和耕地。放到公共初始化里登记，保证排在知识模块那条"水是中性"之前被问到。
        modBus.addListener(FMLCommonSetupEvent.class, event -> event.enqueueWork(() -> Measures.register((level, pos, quantity) ->
                quantity != Quantity.ACIDITY ? Double.NaN : level.getFluidState(pos).is(FluidTags.WATER) || level.getBlockEntity(pos) instanceof PondBlockEntity ? Pollution.waterPh(level, pos)
                        : level.getBlockState(pos).is(Blocks.FARMLAND) ? soilPh(level, pos) : Double.NaN)));
    }

    /** 这块耕地现在的 pH：土壤自己的，加上污染造成的漂移。 */
    public static double soilPh(Level level, BlockPos farmland) {
        return Math.max(SoilRules.MIN_PH, Soils.get(level, farmland).ph() + Pollution.soilPhShift(level, farmland));
    }

    /** 产量乘数：熏害与脏水 × （漂移后的 pH 系数 ÷ 原来的 pH 系数）。 */
    private static double yieldModifier(Level level, BlockPos farmland) {
        if (!(level instanceof ServerLevel) || !Pollution.enabled(level)) {
            return 1;
        }
        double factor = Pollution.cropFactor(level, farmland);
        double shift = Pollution.soilPhShift(level, farmland);
        if (shift < 0) {
            Soil soil = Soils.get(level, farmland);
            Needs needs = SoilEvents.needsOf(level.getBlockState(farmland.above()));
            double before = SoilRules.phFactor(soil.ph(), needs.phMin(), needs.phMax());
            if (before > 0) {
                factor *= SoilRules.phFactor(Math.max(SoilRules.MIN_PH, soil.ph() + shift), needs.phMin(), needs.phMax()) / before;
            }
        }
        return factor;
    }

    private static BlockBehaviour.Properties stone(MapColor color) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(2.0F, 6.0F).sound(SoundType.STONE)
                .requiresCorrectToolForDrops();
    }

    private static <T extends Block> DeferredBlock<T> withItem(String name, Supplier<T> block) {
        DeferredBlock<T> registered = TRTRBlocks.BLOCKS.register(name, block);
        TRTRItems.ITEMS.registerSimpleBlockItem(registered);
        return registered;
    }

    private EnvironmentModule() {}
}
