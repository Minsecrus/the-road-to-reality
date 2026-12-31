package com.trtr.organic;

import java.util.Set;
import java.util.function.Supplier;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.Heat;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.OrganicReactions;
import com.trtr.chem.OrganicSubstances;
import com.trtr.chem.Solution;
import com.trtr.component.Compositions;
import com.trtr.environment.Pollution;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.module.Module;
import com.trtr.rockbreak.TimberRot;
import com.trtr.synthesis.SynthesisBlock;
import com.trtr.synthesis.TubeFurnaceBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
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

/**
 * 煤焦油一章（docs/038，展馆 ORGANIC）：焦油按馏分记账，精馏柱、碱洗、结晶三种分离，
 * 染料、水杨酸、杂酚油、沥青路面、木干馏的甲醇、甲醛和电木。
 * 分离的规则在 process.Fractionation / Distillation / Solutions，反应在 chem.OrganicReactions。
 */
@Module
public final class OrganicModule {
    // ---- 物品
    /** 冷却结晶出的萘饼。 */
    public static final DeferredItem<Item> NAPHTHALENE = item("naphthalene");
    /** 石炭酸（酚）的针晶。 */
    public static final DeferredItem<Item> CARBOLIC_ACID = item("carbolic_acid");
    /** 苯胺紫，第一种合成染料（1856）。 */
    public static final DeferredItem<Item> MAUVEINE = item("mauveine");
    /** 茜素，人工合成的茜草红（1869）；上色要媒染（明矾）。 */
    public static final DeferredItem<Item> ALIZARIN = item("alizarin");
    /** 水杨酸：退热镇痛，医务室的药（标签 trtr:settler/market/medicine）。 */
    public static final DeferredItem<Item> SALICYLIC_ACID = item("salicylic_acid");
    /** 线型酚醛树脂：还会熔的中间体，装进热压模。 */
    public static final DeferredItem<Item> BAKELITE_RESIN = item("bakelite_resin");
    /** 电木板：热压固化后不再熔化。绝缘件（标签 trtr:insulators），电路板将来用它。 */
    public static final DeferredItem<Item> BAKELITE = item("bakelite");
    /** 苯胺紫染的布。 */
    public static final DeferredItem<Item> MAUVE_CLOTH = item("mauve_cloth");
    /** 茜素加明矾媒染的土耳其红布。 */
    public static final DeferredItem<Item> TURKEY_RED_CLOTH = item("turkey_red_cloth");

    // ---- 方块
    /** 精馏柱的一节：砌在甑上，蒸气从柱顶走。 */
    public static final DeferredBlock<FractionatingColumnBlock> FRACTIONATING_COLUMN = block("fractionating_column",
            () -> new FractionatingColumnBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(2.5F).sound(SoundType.METAL).noOcclusion()));

    /** 木干馏釜。 */
    public static final DeferredBlock<SynthesisBlock> WOOD_RETORT = block("wood_retort",
            () -> new com.trtr.synthesis.RunningSynthesisBlock(BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_ORANGE)
                    .strength(2.5F).sound(SoundType.STONE).noOcclusion(), WoodRetortBlockEntity::new, 7) {
                @Override
                protected net.minecraft.world.phys.shapes.VoxelShape getShape(net.minecraft.world.level.block.state.BlockState state,
                        net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos,
                        net.minecraft.world.phys.shapes.CollisionContext context) {
                    return RETORT_SHAPE;
                }
            });
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<WoodRetortBlockEntity>> WOOD_RETORT_ENTITY =
            TRTRBlockEntities.TYPES.register("wood_retort", () -> BlockEntityType.Builder
                    .of(WoodRetortBlockEntity::new, WOOD_RETORT.get()).build(null));
    /** 砖座和横卧的铸铁釜。 */
    private static final net.minecraft.world.phys.shapes.VoxelShape RETORT_SHAPE = Shapes.or(
            Block.box(0, 0, 1, 16, 9, 15), Block.box(2, 9, 3, 14, 14, 13), Block.box(6, 14, 6, 10, 16, 10));

    /** 热压模。 */
    public static final DeferredBlock<SynthesisBlock> MOULDING_PRESS = block("moulding_press",
            () -> new com.trtr.synthesis.RunningSynthesisBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(2.5F).sound(SoundType.METAL).noOcclusion(), MouldingPressBlockEntity::new, 0) {
                @Override
                protected net.minecraft.world.phys.shapes.VoxelShape getShape(net.minecraft.world.level.block.state.BlockState state,
                        net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos,
                        net.minecraft.world.phys.shapes.CollisionContext context) {
                    return PRESS_SHAPE;
                }
            });
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MouldingPressBlockEntity>> MOULDING_PRESS_ENTITY =
            TRTRBlockEntities.TYPES.register("moulding_press", () -> BlockEntityType.Builder
                    .of(MouldingPressBlockEntity::new, MOULDING_PRESS.get()).build(null));
    /** 底板、四柱、压板和顶上的螺杆。 */
    private static final net.minecraft.world.phys.shapes.VoxelShape PRESS_SHAPE = Shapes.or(
            Block.box(1, 0, 1, 15, 3, 15), Block.box(2, 3, 2, 14, 12, 14), Block.box(4, 12, 4, 12, 16, 12));

    /** 沥青碎石路面（tar macadam，1902）：居民认的硬化路（标签 trtr:settler/road/paved）。 */
    public static final DeferredBlock<Block> TARMAC = block("tarmac",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK)
                    .strength(1.8F).sound(SoundType.DEEPSLATE)));

    /** 一件物品折的物质的量（刮沉淀的份量）。 */
    public static final double NAPHTHALENE_MOL = 0.25;
    public static final double CARBOLIC_MOL = 0.25;
    public static final double DYE_MOL = 0.1;
    public static final double SALICYLIC_MOL = 0.1;
    public static final double RESIN_MOL = 0.5;
    /** 刷一根支柱用的杂酚油，mol（约 34 mB：一罐杂酚油刷七根）。 */
    public static final double CREOSOTE_PER_PROP = 0.25;

    private static final Set<String> HINTS = Set.of("naphthalene", "carbolic_acid", "mauveine", "alizarin",
            "salicylic_acid", "bakelite_resin", "bakelite", "fractionating_column", "wood_retort", "moulding_press",
            "tarmac", "mauve_cloth", "turkey_red_cloth");

    private static DeferredItem<Item> item(String name) {
        return TRTRItems.ITEMS.registerItem(name, Item::new);
    }

    private static <B extends Block> DeferredBlock<B> block(String name, Supplier<B> supplier) {
        DeferredBlock<B> block = TRTRBlocks.BLOCKS.register(name, supplier);
        TRTRItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    private static void tooltip(ItemTooltipEvent event) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
        if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
            event.getToolTip().add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
        }
    }

    /** 一罐够刷支柱的杂酚油。 */
    public static boolean creosoteJar(ItemStack stack) {
        return FluidItems.capacity(stack) > 0
                && FluidItems.content(stack).solutes().amountOf(OrganicSubstances.CREOSOTE) >= CREOSOTE_PER_PROP;
    }

    /** 从罐里倒出刷一根支柱的那一股；罐子留在手里。 */
    private static void pourCreosote(ItemStack stack, Player player) {
        ItemStack jar = stack.getCount() > 1 ? stack.split(1) : stack;
        Solution content = FluidItems.content(jar);
        FluidItems.setContent(jar, content.withSolutes(
                content.solutes().plus(OrganicSubstances.CREOSOTE, -CREOSOTE_PER_PROP)));
        if (jar != stack) {
            com.trtr.crafting.KnappingMenu.give(player, jar);
        }
    }

    private static Mixture defaultComposition(ItemStack stack) {
        if (stack.is(NAPHTHALENE.get())) return Mixture.of(Heat.AMBIENT_K, OrganicSubstances.NAPHTHALENE, NAPHTHALENE_MOL);
        if (stack.is(CARBOLIC_ACID.get())) return Mixture.of(Heat.AMBIENT_K, OrganicSubstances.PHENOL, CARBOLIC_MOL);
        if (stack.is(MAUVEINE.get())) return Mixture.of(Heat.AMBIENT_K, OrganicSubstances.MAUVEINE, DYE_MOL);
        if (stack.is(ALIZARIN.get())) return Mixture.of(Heat.AMBIENT_K, OrganicSubstances.ALIZARIN, DYE_MOL);
        if (stack.is(SALICYLIC_ACID.get())) return Mixture.of(Heat.AMBIENT_K, OrganicSubstances.SALICYLIC_ACID, SALICYLIC_MOL);
        if (stack.is(BAKELITE_RESIN.get())) return Mixture.of(Heat.AMBIENT_K, OrganicSubstances.PHENOLIC_RESIN, RESIN_MOL);
        if (stack.is(BAKELITE.get())) return Mixture.of(Heat.AMBIENT_K, OrganicSubstances.PHENOLIC_RESIN,
                RESIN_MOL * MouldingPressBlockEntity.RESIN_PER_SHEET);
        return null;
    }

    public static void init(IEventBus modBus) {
        OrganicSubstances.bootstrap();
        OrganicReactions.bootstrap();
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, OrganicModule::tooltip);

        // 容器里走的反应；管式炉的料舟里通气走的反应。
        OrganicReactions.aqueous().forEach(FluidReactions::append);
        OrganicReactions.tubeFurnace().forEach(TubeFurnaceBlockEntity::registerGasReaction);
        // 反应目录（笔记本、JEI/EMI）：水相的随 FluidReactions 进目录，管式炉的这里一并登记，
        // 否则它们有发生地却没有条目（catalog 按 id 去重，水相的不会重复）。
        com.trtr.knowledge.Notebook.registerReactions(OrganicReactions.all());

        // 甑上的精馏柱（process.Fractionation）。
        VesselBlockEntity.registerColumn(state -> state.is(FRACTIONATING_COLUMN.get()));

        // 沉淀刮成有名字的东西。
        VesselBlockEntity.registerSolidForm(OrganicSubstances.NAPHTHALENE, NAPHTHALENE, NAPHTHALENE_MOL);
        VesselBlockEntity.registerSolidForm(OrganicSubstances.PHENOL, CARBOLIC_ACID, CARBOLIC_MOL);
        VesselBlockEntity.registerSolidForm(OrganicSubstances.MAUVEINE, MAUVEINE, DYE_MOL);
        VesselBlockEntity.registerSolidForm(OrganicSubstances.ALIZARIN, ALIZARIN, DYE_MOL);
        VesselBlockEntity.registerSolidForm(OrganicSubstances.SALICYLIC_ACID, SALICYLIC_ACID, SALICYLIC_MOL);
        VesselBlockEntity.registerSolidForm(OrganicSubstances.PHENOLIC_RESIN, BAKELITE_RESIN, RESIN_MOL);
        Compositions.registerDefault(OrganicModule::defaultComposition);

        // 杂酚油刷支柱、棚梁：罐里倒出一股，木头从此不腐（rockbreak.TimberRot）。
        TimberRot.registerPreservative(new TimberRot.Preservative(OrganicModule::creosoteJar, OrganicModule::pourCreosote));

        // 后果（docs/038）：酚和焦油把水弄坏——漏液、倒掉都按废水当量记（environment.Pollution）。
        Pollution.registerWaterFouler(OrganicSubstances.PHENOL, 5);
        Pollution.registerWaterFouler(OrganicSubstances.SODIUM_PHENOLATE, 5);
        Pollution.registerWaterFouler(OrganicSubstances.CREOSOTE, 3);
        Pollution.registerWaterFouler(OrganicSubstances.BENZENE, 2);
        Pollution.registerWaterFouler(OrganicSubstances.TOLUENE, 2);
        Pollution.registerWaterFouler(OrganicSubstances.NAPHTHALENE, 2);
        Pollution.registerWaterFouler(OrganicSubstances.ANTHRACENE, 2);
        Pollution.registerWaterFouler(OrganicSubstances.NITROBENZENE, 4);
        Pollution.registerWaterFouler(OrganicSubstances.ANILINE, 4);
        Pollution.registerWaterFouler(OrganicSubstances.METHANOL, 1);
        Pollution.registerWaterFouler(OrganicSubstances.FORMALDEHYDE, 2);
        Pollution.registerWaterFouler(IronworksChemistry.COAL_TAR, 1);
    }

    private OrganicModule() {}
}
