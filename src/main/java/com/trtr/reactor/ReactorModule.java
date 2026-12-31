package com.trtr.reactor;

import com.mojang.serialization.Codec;
import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.TRTRRecipes;
import com.trtr.block.RunningState;
import com.trtr.chem.Element;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Uranium;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.electric.RunningElectricBlock;
import com.trtr.module.Module;
import com.trtr.process.PileRules;
import com.trtr.radiation.PortioningRecipe;
import com.trtr.radiation.Radioactivity;
import com.trtr.radiation.Radiography;
import com.trtr.settler.Professions;
import com.trtr.synthesis.TubeFurnaceBlockEntity;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** 核电（docs/045）：石墨、燃料棒、石墨堆和重水、冷却、水池和干罐。规则在 process.PileRules。只发电、只做示踪同位素。 */
@Module
public final class ReactorModule {
    /** 堆身：石墨、孔道、重水箱。控制台从一格燃料孔道往外数，数到不是这些为止。 */
    public static final TagKey<Block> PILE = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "pile"));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Fuel>> FUEL = TRTRComponents.COMPONENTS.registerComponentType("fuel",
            builder -> builder.persistent(Fuel.CODEC).networkSynchronized(ByteBufCodecs.fromCodec(Fuel.CODEC)));
    /** 干罐连着里面的棒一起搬。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ItemContainerContents>> LOAD = TRTRComponents.COMPONENTS.registerComponentType("cask_load",
            builder -> builder.persistent(ItemContainerContents.CODEC).networkSynchronized(ItemContainerContents.STREAM_CODEC));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Long>> MADE_AT = TRTRComponents.COMPONENTS.registerComponentType("isotope_made_at",
            builder -> builder.persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG));

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<CanningRecipe>> CANNING = TRTRRecipes.SERIALIZERS.register("fuel_canning",
            () -> new SimpleCraftingRecipeSerializer<>(CanningRecipe::new));

    /** 一格石墨多少 mol；电极石墨里的硼记多少（折算见 PileRules.BORON_SCALE）。 */
    public static final double GRAPHITE_MOL = 5;
    private static final double BORON_CARBIDE_MOL = 0.005;
    static final double ELECTRODE_POISON = PileRules.graphitePoison(electrodeGraphite());
    public static final double CAN_MOL = 0.5;
    public static final int RACK_SLUGS = 32;
    public static final int CASK_SLUGS = 64;

    // —— 燃料 ——
    public static final DeferredItem<Item> URANIUM_ROD = item("uranium_rod");
    public static final DeferredItem<Item> URANIUM_PELLETS = item("uranium_pellets");
    public static final DeferredItem<Item> FUEL_CAN = item("fuel_can");
    public static final DeferredItem<Fuel.SlugItem> METAL_SLUG = TRTRItems.ITEMS.registerItem("metal_fuel_slug", Fuel.SlugItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<Fuel.SlugItem> OXIDE_SLUG = TRTRItems.ITEMS.registerItem("oxide_fuel_slug", Fuel.SlugItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> NEUTRON_SOURCE = item("neutron_source");
    public static final DeferredItem<Item> HEAVY_WATER_FLASK = item("heavy_water_flask");
    public static final DeferredItem<Item> SULFUR_CAPSULE = item("sulfur_capsule");
    public static final DeferredItem<IsotopeItem> PHOSPHORUS_TRACER = TRTRItems.ITEMS.registerItem("phosphorus_tracer", IsotopeItem::new, new Item.Properties().stacksTo(1));

    // —— 堆身 ——
    public static final DeferredBlock<Block> GRAPHITE_BLOCK = block("graphite_block", () -> new Block(graphite()));
    public static final DeferredBlock<Block> NUCLEAR_GRAPHITE = block("nuclear_graphite", () -> new Block(graphite()));
    public static final DeferredBlock<Block> ROD_CHANNEL = block("rod_channel", () -> new Block(graphite()));
    public static final DeferredBlock<FuelChannelBlock> FUEL_CHANNEL = block("fuel_channel", () -> new FuelChannelBlock(graphite()));
    public static final DeferredBlock<Block> HEAVY_WATER_TANK = block("heavy_water_tank", () -> com.trtr.block.OpenModel.plain(metal().noOcclusion()));

    // —— 机器 ——
    public static final DeferredBlock<RodDriveBlock> ROD_DRIVE = block("rod_drive", () -> new RodDriveBlock(metal().noOcclusion()));
    public static final DeferredBlock<RunningElectricBlock> CIRCULATOR = block("pile_circulator", () -> new RunningElectricBlock(metal().noOcclusion(),
            CirculatorBlockEntity.Kind.CIRCULATOR, Block.box(0, 0, 0, 16, 16, 16), CirculatorBlockEntity::new, 0));
    public static final DeferredBlock<PileConsoleBlock> CONSOLE = block("pile_console", () -> new PileConsoleBlock(metal().noOcclusion()));
    public static final DeferredBlock<RunningElectricBlock> HEAVY_WATER_CELL = block("heavy_water_cell", () -> new RunningElectricBlock(metal().noOcclusion(),
            HeavyWaterCellBlockEntity.Kind.HEAVY_WATER, Block.box(0, 0, 0, 16, 16, 16), HeavyWaterCellBlockEntity::new, 0));

    // —— 用过的燃料 ——
    public static final DeferredBlock<FuelRackBlock> FUEL_RACK = block("fuel_rack", () -> new FuelRackBlock(metal().noOcclusion()
            .lightLevel(state -> state.getValue(FuelRackBlock.GLOW) ? 10 : 0), Block.box(0, 0, 0, 16, 15, 16)));
    public static final DeferredBlock<FuelRackBlock> FUEL_CASK = block("fuel_cask", () -> new FuelRackBlock(metal().strength(8, 1200).noOcclusion(), Block.box(1, 0, 1, 15, 16, 15)));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FuelChannelBlockEntity>> FUEL_CHANNEL_ENTITY = entity("fuel_channel", FuelChannelBlockEntity::new, FUEL_CHANNEL);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RodDriveBlockEntity>> ROD_DRIVE_ENTITY = entity("rod_drive", RodDriveBlockEntity::new, ROD_DRIVE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CirculatorBlockEntity>> CIRCULATOR_ENTITY = entity("pile_circulator", CirculatorBlockEntity::new, CIRCULATOR);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PileConsoleBlockEntity>> CONSOLE_ENTITY = entity("pile_console", PileConsoleBlockEntity::new, CONSOLE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<HeavyWaterCellBlockEntity>> HEAVY_WATER_CELL_ENTITY = entity("heavy_water_cell", HeavyWaterCellBlockEntity::new, HEAVY_WATER_CELL);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FuelRackBlockEntity>> FUEL_RACK_ENTITY = entity("fuel_rack", FuelRackBlockEntity::new, FUEL_RACK, FUEL_CASK);

    public static final ReactorOperatorJob OPERATOR = Professions.register(new ReactorOperatorJob());
    public static final HealthPhysicistJob HEALTH_PHYSICIST = Professions.register(new HealthPhysicistJob());

    private static BlockBehaviour.Properties graphite() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(1.5F, 6.0F).sound(SoundType.STONE);
    }

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F, 6.0F).sound(SoundType.METAL);
    }

    private static DeferredItem<Item> item(String name) {
        return TRTRItems.ITEMS.registerItem(name, Item::new);
    }

    private static <B extends Block> DeferredBlock<B> block(String name, Supplier<B> supplier) {
        DeferredBlock<B> block = TRTRBlocks.BLOCKS.register(name, supplier);
        TRTRItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    private static <T extends BlockEntity> DeferredHolder<BlockEntityType<?>, BlockEntityType<T>> entity(String name, BlockEntityType.BlockEntitySupplier<T> factory,
            DeferredBlock<?>... blocks) {
        return TRTRBlockEntities.TYPES.register(name, () -> BlockEntityType.Builder.of(factory,
                java.util.Arrays.stream(blocks).map(DeferredBlock::get).toArray(Block[]::new)).build(null));
    }

    private static Mixture electrodeGraphite() {
        return Mixture.of(Heat.AMBIENT_K, ElectricSubstances.GRAPHITE, GRAPHITE_MOL).plus(Uranium.BORON_CARBIDE, BORON_CARBIDE_MOL);
    }

    public static void init(IEventBus modBus) {
        TubeFurnaceBlockEntity.registerGasReaction(Uranium.GRAPHITE_PURIFICATION);
        portions();
        Compositions.registerDefault(ReactorModule::composition);
        // Slugs are tested a stack at a time: the leaky ones come out of the stack, the others are marked.
        Radiography.registerSorting(stack -> Fuel.isFresh(stack) && !Fuel.of(stack).inspected(), (player, stack) -> {
            int leaky = 0;
            for (int i = 0; i < stack.getCount(); i++) if (player.getRandom().nextDouble() < Fuel.LEAKY) leaky++;
            ItemStack cores = new ItemStack(stack.is(METAL_SLUG.get()) ? URANIUM_ROD.get() : URANIUM_PELLETS.get(), Math.max(1, leaky));
            if (stack.has(TRTRComponents.COMPOSITION.get())) cores.set(TRTRComponents.COMPOSITION.get(), stack.get(TRTRComponents.COMPOSITION.get()));
            stack.shrink(leaky);
            if (!stack.isEmpty()) Fuel.INSPECTED.on(stack);
            if (leaky > 0) KnappingMenu.give(player, cores);
            return leaky == 0 ? Component.translatable("message.trtr.radiograph.slugs_sound") : Component.translatable("message.trtr.radiograph.slugs", leaky);
        });
        modBus.addListener(FMLCommonSetupEvent.class, event -> event.enqueueWork(() -> {
            for (Item slug : List.of(METAL_SLUG.get(), OXIDE_SLUG.get())) Radioactivity.register(slug, stack -> Fuel.strength(stack, now()));
            Radioactivity.register(FUEL_CASK.asItem(), stack -> stack.getOrDefault(LOAD.get(), ItemContainerContents.EMPTY).nonEmptyStream()
                    .mapToDouble(slug -> Fuel.strength(slug, now())).sum() * PileRules.CASK_LEAK);
            Radioactivity.register(NEUTRON_SOURCE.get(), stack -> com.trtr.radiation.RadiationModule.RADIUM_TUBE_MG * com.trtr.process.RadiationRules.RADIUM_PER_MG);
            Radioactivity.register(PHOSPHORUS_TRACER.get(), stack -> IsotopeItem.STRENGTH * IsotopeItem.left(stack, now()));
        }));
    }

    private static long now() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null ? 0 : server.overworld().getGameTime();
    }

    private static void portions() {
        PortioningRecipe.register(heap -> mostly(heap, Element.U) && heap.amountOf(Uranium.URANIUM) > 0.8 * heap.totalMoles() ? heap.amountOf(Uranium.URANIUM) : 0,
                PileRules.SLUG_MOL, one -> withImpurities(URANIUM_ROD, one));
        PortioningRecipe.register(heap -> heap.amountOf(Uranium.URANIUM_DIOXIDE) > 0.5 * heap.totalMoles() ? heap.amountOf(Uranium.URANIUM_DIOXIDE) : 0,
                PileRules.SLUG_MOL, one -> withImpurities(URANIUM_PELLETS, one));
        PortioningRecipe.register(heap -> heap.amountOf(ElectricSubstances.ALUMINUM) >= 0.95 * heap.totalMoles() ? heap.amountOf(ElectricSubstances.ALUMINUM) : 0,
                CAN_MOL, one -> new ItemStack(FUEL_CAN.get()));
        PortioningRecipe.register(heap -> heap.amountOf(ElectricSubstances.GRAPHITE) >= 0.98 * heap.totalMoles() ? heap.amountOf(ElectricSubstances.GRAPHITE) : 0,
                GRAPHITE_MOL, one -> new ItemStack(one.contains(Uranium.BORON_CARBIDE) ? GRAPHITE_BLOCK.get() : NUCLEAR_GRAPHITE.get()));
    }

    private static boolean mostly(Mixture heap, Element element) {
        return heap.asMap().keySet().stream().anyMatch(substance -> substance.formula().atoms().containsKey(element));
    }

    /** 干净的一份和标准成分一样，不另记，才叠得起来。 */
    private static ItemStack withImpurities(DeferredItem<Item> item, Mixture one) {
        return one.asMap().size() == 1 ? new ItemStack(item.get()) : Compositions.with(item.get(), one);
    }

    private static Mixture composition(ItemStack stack) {
        if (stack.is(URANIUM_ROD.get()) || stack.is(METAL_SLUG.get())) return Mixture.of(Heat.AMBIENT_K, Uranium.URANIUM, PileRules.SLUG_MOL);
        if (stack.is(URANIUM_PELLETS.get()) || stack.is(OXIDE_SLUG.get())) return Mixture.of(Heat.AMBIENT_K, Uranium.URANIUM_DIOXIDE, PileRules.SLUG_MOL);
        if (stack.is(FUEL_CAN.get())) return Mixture.of(Heat.AMBIENT_K, ElectricSubstances.ALUMINUM, CAN_MOL);
        if (stack.is(GRAPHITE_BLOCK.asItem())) return electrodeGraphite();
        if (stack.is(NUCLEAR_GRAPHITE.asItem())) return Mixture.of(Heat.AMBIENT_K, ElectricSubstances.GRAPHITE, GRAPHITE_MOL);
        return null;
    }

    private ReactorModule() {}
}
