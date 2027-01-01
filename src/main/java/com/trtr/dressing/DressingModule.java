package com.trtr.dressing;

import java.util.Locale;
import java.util.function.Supplier;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.TRTRRecipes;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.module.Module;
import com.trtr.power.PowerRecipes;
import com.trtr.process.DressingSubstances;
import com.trtr.process.GrainSize;
import com.trtr.process.KilnRules;
import com.trtr.process.Roasting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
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
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 选矿模块（docs/019 三、选矿）：手选、破碎与粒度、重选、磁选、浮选、堆烧，以及带成分的尾矿。
 * 规则在 process.Dressing、process.Roasting、process.GrainSize；这里登记物品和设备，并把粒度接到
 * 已有的捣矿机、水力锻锤、筛子和陶窑上。
 */
@Module
public final class DressingModule {
    // —— 组件 ——
    private static final Codec<GrainSize> GRAIN_CODEC = Codec.STRING.comapFlatMap(name -> {
        for (GrainSize grain : GrainSize.values()) {
            if (grain.key().equals(name)) return DataResult.success(grain);
        }
        return DataResult.error(() -> "unknown grain size " + name);
    }, GrainSize::key);

    /** 矿料粒度（docs/023 数据组件 trtr:grain）。粗粒不写这个组件。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<GrainSize>> GRAIN =
            TRTRComponents.COMPONENTS.registerComponentType("grain", builder -> builder.persistent(GRAIN_CODEC)
                    .networkSynchronized(ByteBufCodecs.idMapper(index -> GrainSize.values()[index], GrainSize::ordinal)));
    /** 手选过的矿块：不能再选第二遍。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Boolean>> HAND_PICKED =
            TRTRComponents.COMPONENTS.registerComponentType("hand_picked",
                    builder -> builder.persistent(Codec.BOOL).networkSynchronized(ByteBufCodecs.BOOL));

    // —— 物品 ——
    /** 尾矿：带成分和粒度，可以再选。 */
    public static final DeferredItem<Item> TAILINGS = TRTRItems.ITEMS.registerItem("tailings", Item::new);
    /** 浮选药剂（松脂皂化物）：不展开其化学。 */
    public static final DeferredItem<Item> FLOTATION_REAGENT = TRTRItems.ITEMS.registerItem("flotation_reagent", Item::new);
    /** 球磨机的钢球：一份磨 64 份料。 */
    public static final DeferredItem<Item> GRINDING_BALLS = TRTRItems.ITEMS.registerItem("grinding_balls", Item::new);
    public static final DeferredItem<PanItem> GOLD_PAN = TRTRItems.ITEMS.registerItem("gold_pan", PanItem::new,
            new Item.Properties().durability(128));
    public static final DeferredItem<LodestoneItem> HAND_LODESTONE = TRTRItems.ITEMS.registerItem("hand_lodestone",
            LodestoneItem::new, new Item.Properties().stacksTo(1));

    /** 整块矿：手选、粗碎、堆烧的对象。别的模块把自己的矿块加进这个物品标签。 */
    public static final TagKey<Item> ORE_CHUNKS = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "ore_chunks"));

    // —— 手工设备 ——
    public static final DeferredBlock<SortingTableBlock> SORTING_TABLE = block("ore_sorting_table",
            () -> new SortingTableBlock(wood()));
    public static final DeferredBlock<MortarBlock> MORTAR = block("ore_mortar", () -> new MortarBlock(stone()));
    public static final DeferredBlock<SluiceBlock> SLUICE = block("ore_sluice", () -> new SluiceBlock(wood()));
    public static final DeferredBlock<RoastHeapBlock> ROAST_HEAP = block("roast_heap", () -> new RoastHeapBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.DIRT).strength(0.8F).sound(SoundType.GRAVEL).noOcclusion()
                    .lightLevel(state -> state.getValue(RoastHeapBlock.LIT) ? 9 : 0)));

    /** 废石堆（docs/019 手选：废石堆是真实的方块，要找地方放）：分拣台把挑出来的废石堆在旁边，分层、会滑塌，算固体废物。 */
    public static final DeferredBlock<com.trtr.rockbreak.RubbleBlock> WASTE_DUMP = block("waste_rock_dump",
            () -> new com.trtr.rockbreak.RubbleBlock(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(0.6F)
                    .sound(SoundType.GRAVEL).noOcclusion()));
    /** 多膛炉的外形：底板、八角的砖筒、加料斗、炉顶的烟气口。 */
    private static final net.minecraft.world.phys.shapes.VoxelShape HEARTH_ROASTER_SHAPE = net.minecraft.world.phys.shapes.Shapes.or(
            Block.box(0, 0, 0, 16, 1.25, 16), Block.box(0.35, 1.25, 4, 15.65, 14, 12), Block.box(4, 1.25, 0.35, 12, 14, 16),
            Block.box(2, 1.25, 2, 14, 14, 14), Block.box(1.25, 14, 5.25, 5, 16, 10.75), Block.box(5.25, 14, 5.25, 10.75, 16, 10.75));
    /** 多膛炉（M4）：耙臂把矿一层层耙下去烧透，烟气从炉顶进气管、烟道，去制酸。 */
    public static final DeferredBlock<com.trtr.power.MachineBlock> HEARTH_ROASTER = block("multiple_hearth_roaster",
            () -> new com.trtr.power.MachineBlock(iron().lightLevel(state -> state.getValue(com.trtr.block.RunningState.RUNNING) ? 9 : 0),
                    HEARTH_ROASTER_SHAPE, HearthRoasterBlockEntity::new));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HearthRoasterBlockEntity>> HEARTH_ROASTER_ENTITY =
            entity("multiple_hearth_roaster", HearthRoasterBlockEntity::new, HEARTH_ROASTER);

    // —— 接机械动力的设备 ——
    public static final DeferredBlock<DressingMachineBlock> EDGE_RUNNER_MILL = machine("edge_runner_mill", stone(),
            DressingMachineBlockEntity.Kind.EDGE_RUNNER);
    public static final DeferredBlock<DressingMachineBlock> JAW_CRUSHER = machine("jaw_crusher", iron(),
            DressingMachineBlockEntity.Kind.JAW_CRUSHER);
    public static final DeferredBlock<DressingMachineBlock> BALL_MILL = machine("ball_mill", iron(),
            DressingMachineBlockEntity.Kind.BALL_MILL);
    public static final DeferredBlock<DressingMachineBlock> BUDDLE = machine("buddle", wood(),
            DressingMachineBlockEntity.Kind.BUDDLE);
    public static final DeferredBlock<DressingMachineBlock> JIG = machine("ore_jig", wood(),
            DressingMachineBlockEntity.Kind.JIG);
    public static final DeferredBlock<DressingMachineBlock> SHAKING_TABLE = machine("shaking_table", wood(),
            DressingMachineBlockEntity.Kind.SHAKING_TABLE);
    public static final DeferredBlock<DressingMachineBlock> FLOTATION_CELL = machine("flotation_cell", wood(),
            DressingMachineBlockEntity.Kind.FLOTATION_CELL);

    /** 电磁选机：等电网；在那之前红石信号当作通电。 */
    public static final DeferredBlock<MagneticSeparatorBlock> MAGNETIC_SEPARATOR = block("magnetic_separator",
            () -> new MagneticSeparatorBlock(iron()));

    // —— 方块实体 ——
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DressingMachineBlockEntity>> MACHINE_ENTITY =
            entity("dressing_machine", DressingMachineBlockEntity::new, EDGE_RUNNER_MILL, JAW_CRUSHER, BALL_MILL, BUDDLE, JIG,
                    SHAKING_TABLE, FLOTATION_CELL);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SluiceBlockEntity>> SLUICE_ENTITY =
            entity("ore_sluice", SluiceBlockEntity::new, SLUICE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MagneticSeparatorBlockEntity>> MAGNETIC_SEPARATOR_ENTITY =
            entity("magnetic_separator", MagneticSeparatorBlockEntity::new, MAGNETIC_SEPARATOR);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RoastHeapBlockEntity>> ROAST_HEAP_ENTITY =
            entity("roast_heap", RoastHeapBlockEntity::new, ROAST_HEAP);

    // —— 配方 ——
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ReducingPackRecipe>> REDUCING_PACK =
            TRTRRecipes.SERIALIZERS.register("dressing_reducing_pack",
                    () -> new SimpleCraftingRecipeSerializer<>(ReducingPackRecipe::new));

    public static void init(IEventBus modBus) {
        DressingSubstances.all();
        com.trtr.component.Compositions.registerDefault(stack -> stack.is(GRINDING_BALLS.get())
                ? com.trtr.forge.Workpieces.wroughtIron(2 * com.trtr.process.Forging.BAR_MOL) : null);

        // 捣矿机和水力锻锤出中粒（docs/019 破碎表）；捣矿机也收粗粒碎矿和标签里的矿块。
        PowerRecipes.registerCrushFinisher(crushed -> Grains.set(crushed, GrainSize.MEDIUM));
        PowerRecipes.registerStamping(input -> Grains.isChunk(input) || input.is(TRTRItems.CRUSHED_ORE.get())
                ? Grains.crushed(input, GrainSize.MEDIUM) : ItemStack.EMPTY);

        KilnRecipes.registerFiredListener(DressingModule::kilnFired);
        KilnRecipes.register(new MagnetisingRoast());
        KilnRecipes.registerSmothered(new SmotheredMagnetisingRoast());
        KilnRecipes.register(new SulfideRoasting());

        modBus.addListener(RegisterCapabilitiesEvent.class, event -> {
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, MACHINE_ENTITY.get(), (entity, side) -> entity);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, SLUICE_ENTITY.get(), (entity, side) -> entity);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, MAGNETIC_SEPARATOR_ENTITY.get(), (entity, side) -> entity);
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, HEARTH_ROASTER_ENTITY.get(), (entity, side) -> entity);
        });
    }

    /**
     * 窑内焙烧黄铜矿、黄铁矿脱掉的硫成 SO2 进空气（docs/019 焙烧）。含方铅矿、闪锌矿、朱砂、炉甘石的料由铅银模块报，
     * 这里不重复。
     */
    private static void kilnFired(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, ItemStack before, ItemStack after) {
        if (!(level instanceof net.minecraft.server.level.ServerLevel server) || !kilnOre(before)) return;
        Mixture raw = Compositions.of(before);
        if (!Roasting.hasNewSulfide(raw) || com.trtr.process.LeadSmelting.roastable(raw)) return;
        double sulfur = (com.trtr.process.LeadSmelting.atoms(raw, com.trtr.chem.Element.S) - com.trtr.process.LeadSmelting.atoms(Compositions.of(after), com.trtr.chem.Element.S))
                * before.getCount();
        if (sulfur > 1e-9) com.trtr.fluid.Atmosphere.release(server, pos, TRTRSubstances.SULFUR_DIOXIDE, sulfur);
    }

    private static boolean kilnOre(ItemStack stack) {
        return stack.is(TRTRItems.CRUSHED_ORE.get()) || stack.is(TRTRItems.ORE_CONCENTRATE.get());
    }

    private static ItemStack fired(ItemStack stack, Mixture before, Mixture after) {
        if (KilnRules.sameComposition(before, after)) {
            return null;
        }
        ItemStack fired = stack.copy();
        fired.set(TRTRComponents.COMPOSITION.get(), Composition.of(after));
        return fired;
    }

    /** 含黄铜矿、黄铁矿、方铅矿、闪锌矿的碎矿、精矿：按各自的温度窗口焙烧脱硫（窑里原有的反应照旧）。 */
    private static final class SulfideRoasting implements KilnRecipes.Rule {
        @Override
        public boolean accepts(ItemStack stack) {
            return kilnOre(stack) && Roasting.hasNewSulfide(Compositions.of(stack));
        }

        @Override
        public ItemStack result(ItemStack stack, double temperatureK) {
            Mixture before = Compositions.of(stack);
            return fired(stack, before, Roasting.fire(before, temperatureK).solids());
        }
    }

    /** 掺了炭的含赤铁矿矿料：磁化焙烧。 */
    private static final class MagnetisingRoast implements KilnRecipes.Rule {
        @Override
        public boolean accepts(ItemStack stack) {
            if (!kilnOre(stack)) return false;
            Mixture ore = Compositions.of(stack);
            return ore.contains(TRTRSubstances.CARBON) && ore.contains(TRTRSubstances.HEMATITE);
        }

        @Override
        public ItemStack result(ItemStack stack, double temperatureK) {
            Mixture before = Compositions.of(stack);
            return fired(stack, before, Roasting.magnetise(before, temperatureK));
        }
    }

    /** 闷着烧的窑：烟气里的 CO 就能把赤铁矿还原成磁铁矿，不用掺炭。 */
    private static final class SmotheredMagnetisingRoast implements KilnRecipes.Rule {
        @Override
        public boolean accepts(ItemStack stack) {
            return kilnOre(stack) && Compositions.of(stack).contains(TRTRSubstances.HEMATITE);
        }

        @Override
        public ItemStack result(ItemStack stack, double temperatureK) {
            if (temperatureK < Roasting.MAGNETISE_K) return null;
            Mixture ore = Compositions.of(stack);
            double missing = ore.amountOf(TRTRSubstances.HEMATITE) / Roasting.HEMATITE_PER_CARBON - ore.amountOf(TRTRSubstances.CARBON);
            return fired(stack, ore, Roasting.magnetise(ore.plus(TRTRSubstances.CARBON, Math.max(0, missing)), temperatureK));
        }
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

    private static DeferredBlock<DressingMachineBlock> machine(String name, BlockBehaviour.Properties properties,
            DressingMachineBlockEntity.Kind kind) {
        return block(name, () -> new DressingMachineBlock(properties, kind));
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

    private DressingModule() {}
}
