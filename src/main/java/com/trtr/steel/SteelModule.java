package com.trtr.steel;

import com.mojang.serialization.Codec;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.TRTRRecipes;
import com.trtr.fluid.FluidModule;
import com.trtr.forge.HotItem;
import com.trtr.ironworks.FacingMachineBlock;
import com.trtr.module.Module;
import com.trtr.power.MachineBlock;
import com.trtr.process.DieForging;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** 钢（docs/014 钢锭与连铸、模锻）：出钢先到钢包，浇成锭要切头，连铸不用；成批的锻件用模。 */
@Module
public final class SteelModule {
    private static BlockBehaviour.Properties iron() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(4.0F, 6.0F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion();
    }

    /** 连铸机，从上到下：水冷铜模、几段夹辊、拉矫辊。钢包压在铜模上面。 */
    public static final DeferredBlock<StrandPartBlock> STRAND_MOULD = TRTRBlocks.BLOCKS.register("strand_mould", () -> new StrandPartBlock(iron(), Shapes.block()));
    public static final DeferredBlock<StrandPartBlock> STRAND_GUIDE = TRTRBlocks.BLOCKS.register("strand_guide", () -> new StrandPartBlock(iron(), Block.box(1, 0, 1, 15, 16, 15)));
    public static final DeferredBlock<MachineBlock> STRAND_ROLLS = TRTRBlocks.BLOCKS.register("strand_rolls",
            () -> new FacingMachineBlock(iron(), Shapes.block(), true, StrandRollsBlockEntity::new));
    public static final DeferredBlock<MachineBlock> DROP_HAMMER = TRTRBlocks.BLOCKS.register("drop_hammer",
            () -> new FacingMachineBlock(iron(), Shapes.block(), true, DropHammerBlockEntity::new));
    public static final DeferredItem<BlockItem> STRAND_MOULD_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(STRAND_MOULD);
    public static final DeferredItem<BlockItem> STRAND_GUIDE_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(STRAND_GUIDE);
    public static final DeferredItem<BlockItem> STRAND_ROLLS_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(STRAND_ROLLS);
    public static final DeferredItem<BlockItem> DROP_HAMMER_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(DROP_HAMMER);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<StrandRollsBlockEntity>> STRAND_ROLLS_ENTITY =
            TRTRBlockEntities.TYPES.register("strand_rolls", () -> BlockEntityType.Builder.of(StrandRollsBlockEntity::new, STRAND_ROLLS.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DropHammerBlockEntity>> DROP_HAMMER_ENTITY =
            TRTRBlockEntities.TYPES.register("drop_hammer", () -> BlockEntityType.Builder.of(DropHammerBlockEntity::new, DROP_HAMMER.get()).build(null));

    /** 锻模刻的是什么（{@link Dies}）。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> DIE = TRTRComponents.COMPONENTS.registerComponentType("die",
            builder -> builder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));
    /** 保温帽：一圈耐火砖扣在锭模口上，里面的钢水最后凝，补得上下面的缩。浇十根用一回；真的砖衬保温帽用十来次，这里一炉顶好几只锭，所以一套管一炉多。 */
    public static final DeferredItem<Item> HOT_TOPS = TRTRItems.ITEMS.registerItem("hot_tops", Item::new, new Item.Properties().durability(12));
    public static final DeferredItem<Item> DIE_BLANK = TRTRItems.ITEMS.registerItem("die_blank", Item::new, new Item.Properties().stacksTo(1));
    /** 锻模是一块钢，照样加热、淬火：淬硬了才经得起。 */
    public static final DeferredItem<HotItem> FORGING_DIE = TRTRItems.ITEMS.registerItem("forging_die", HotItem::new, new Item.Properties().durability(DieForging.DIE_LIFE));
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<DieBlankRecipe>> DIE_BLANK_RECIPE =
            TRTRRecipes.SERIALIZERS.register("die_blank", () -> new SimpleCraftingRecipeSerializer<>(DieBlankRecipe::new));

    /** 螺纹：拧十圈积下来比标准多几微米；转接头两端各一种（{@link Threading}）。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<java.util.List<Integer>>> THREAD = TRTRComponents.COMPONENTS.registerComponentType("thread",
            builder -> builder.persistent(Codec.INT.listOf()).networkSynchronized(ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list())));
    public static final DeferredItem<Item> TAPS_AND_DIES = TRTRItems.ITEMS.registerItem("taps_and_dies", Item::new, new Item.Properties().durability(ThreadingRecipe.USES));
    public static final DeferredBlock<ScrewedPipeBlock> SCREWED_PIPE = TRTRBlocks.BLOCKS.register("screwed_pipe", () -> new ScrewedPipeBlock(iron(), 80));
    public static final DeferredItem<BlockItem> SCREWED_PIPE_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(SCREWED_PIPE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ThreadedBlockEntity>> THREADED_ENTITY = TRTRBlockEntities.TYPES.register("screwed_pipe",
            () -> BlockEntityType.Builder.of(ThreadedBlockEntity::new, SCREWED_PIPE.get(), FluidModule.GAS_PIPE.get(), FluidModule.REDSTONE_VALVE.get()).build(null));
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ThreadingRecipe>> THREADING =
            TRTRRecipes.SERIALIZERS.register("threading", () -> new SimpleCraftingRecipeSerializer<>(ThreadingRecipe::new));

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ScrapMixingRecipe>> SCRAP_MIXING =
            TRTRRecipes.SERIALIZERS.register("scrap_mixing", () -> new SimpleCraftingRecipeSerializer<>(ScrapMixingRecipe::new));
    private static final net.neoforged.neoforge.registries.DeferredRegister<net.minecraft.core.particles.ParticleType<?>> PARTICLES =
            net.neoforged.neoforge.registries.DeferredRegister.create(net.minecraft.core.registries.Registries.PARTICLE_TYPE, com.trtr.TRTR.MODID);
    static final DeferredHolder<net.minecraft.core.particles.ParticleType<?>, net.minecraft.core.particles.SimpleParticleType> SPARK =
            PARTICLES.register("spark", () -> new net.minecraft.core.particles.SimpleParticleType(false));
    /** 分拣工会去领的废料。 */
    public static final net.minecraft.tags.TagKey<Item> SCRAP = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.trtr.TRTR.MODID, "scrap"));
    /** 蹲下拿着金属在上面蹭得出火花的。 */
    public static final net.minecraft.tags.TagKey<Block> SPARK_WHEELS = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BLOCK,
            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.trtr.TRTR.MODID, "spark_wheels"));

    public static void init(IEventBus modBus) {
        com.trtr.chem.TinChemistry.register();
        com.trtr.settler.Professions.register(new ScrapSorterJob());
        PARTICLES.register(modBus);
        modBus.addListener(net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent.class, SparkPayload::register);
        com.trtr.component.Compositions.registerDefault(Scrap::usualTinplate);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock.class, SteelModule::onUse);
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, SteelModule::tooltip);
    }

    /** 蹲下拿着金属点砂轮，打火花；拿着镀锡铁点装热碱的容器，退锡。 */
    private static void onUse(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
        var player = event.getEntity();
        var level = event.getLevel();
        ItemStack held = event.getItemStack();
        boolean done = false;
        if (player.isSecondaryUseActive() && level.getBlockState(event.getPos()).is(SPARK_WHEELS)) {
            done = Scrap.spark(level, event.getPos(), player, held);
        } else if (level.getBlockEntity(event.getPos()) instanceof com.trtr.fluid.VesselBlockEntity vessel && level.mayInteract(player, event.getPos())) {
            if (level.isClientSide()) return;
            Component said = Scrap.detin(player, vessel, held);
            if (said != null) player.displayClientMessage(said, true);
            done = said != null;
        }
        if (!done) return;
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide()));
    }

    private static void tooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        Dies.Shape shape = Dies.shape(stack);
        if (shape != null) event.getToolTip().add(Component.translatable("tooltip.trtr.die", shape.item().getDescription(), shape.bars()).withStyle(ChatFormatting.GRAY));
        java.util.List<Integer> threads = Threading.threads(stack);
        if (!threads.isEmpty()) {
            net.minecraft.network.chat.MutableComponent line = Component.translatable(threads.size() > 1 ? "tooltip.trtr.thread.adapter" : "tooltip.trtr.thread");
            for (int i = 0; i < threads.size(); i++) {
                line.append(i == 0 ? Component.empty() : Component.literal(" / ")).append(com.trtr.process.Threads.standard(threads.get(i)) ? Component.translatable("tooltip.trtr.thread.standard")
                        : Component.translatable("tooltip.trtr.thread.own", (threads.get(i) > 0 ? "+" : "") + threads.get(i)));
            }
            event.getToolTip().add(line.withStyle(ChatFormatting.GRAY));
        }
        if (stack.is(FluidModule.VALVE.get().asItem()) || stack.is(FluidModule.REDSTONE_VALVE.get().asItem())) {
            event.getToolTip().add(Component.translatable("tooltip.trtr.pipe.holds", com.trtr.fluid.ValveBlock.maxHead(stack)).withStyle(ChatFormatting.DARK_GRAY));
        }
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        if (stack.is(DIE_BLANK.get()) || stack.is(FORGING_DIE.get()) || stack.is(STRAND_MOULD_ITEM.get()) || stack.is(STRAND_GUIDE_ITEM.get()) || stack.is(STRAND_ROLLS_ITEM.get())
                || stack.is(DROP_HAMMER_ITEM.get()) || stack.is(HOT_TOPS.get()) || stack.is(TAPS_AND_DIES.get()) || stack.is(SCREWED_PIPE_ITEM.get())
                || stack.is(com.trtr.ironworks.IronworksModule.STEEL_SPRING.get())) {
            event.getToolTip().add(Component.translatable("tooltip.trtr." + path).withStyle(ChatFormatting.GRAY));
        }
    }

    private SteelModule() {}
}
