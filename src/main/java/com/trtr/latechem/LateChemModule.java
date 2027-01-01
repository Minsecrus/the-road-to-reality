package com.trtr.latechem;

import java.util.Set;
import java.util.function.Supplier;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.chemworks.DeviceBlock;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import com.trtr.TRTRRecipes;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.process.Crucible;
import com.trtr.process.Ores;
import com.trtr.process.geo.OreType;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.Heat;
import com.trtr.chem.LateChemReactions;
import com.trtr.chem.LateChemSubstances;
import com.trtr.crafting.KilnRecipes;
import com.trtr.electric.ElectricModule;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidModule;
import com.trtr.process.PlatinumRecovery;
import com.trtr.synthesis.SynthesisModule;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.forge.Workpieces;
import com.trtr.module.Module;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 后期化学的补缺（docs/014、016、030）：原版锭的默认成分、阳极泥里的铂与王水回收、迪肯法、
 * 电解槽的槽压、几种危险物的后果。规则在 com.trtr.process 与 com.trtr.chem 的 LateChem* 类。
 */
@Module
public final class LateChemModule {
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<IngotTrimRecipe>> INGOT_TRIM =
            TRTRRecipes.SERIALIZERS.register("ingot_trim", () -> new SimpleCraftingRecipeSerializer<>(IngotTrimRecipe::new));

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<PlatinumNetRecipe>> NET_DRAWING =
            TRTRRecipes.SERIALIZERS.register("platinum_net_drawing", () -> new SimpleCraftingRecipeSerializer<>(PlatinumNetRecipe::new));

    /** 迪肯炉：氯化氢和空气过氯化铜成氯。 */
    public static final DeferredBlock<DeviceBlock> DEACON_REACTOR = block("deacon_reactor", () -> new DeaconReactorBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_ORANGE).strength(2.5F).sound(SoundType.STONE).noOcclusion(),
            () -> LateChemModule.DEACON_REACTOR_ENTITY.get()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DeaconReactorBlockEntity>> DEACON_REACTOR_ENTITY =
            TRTRBlockEntities.TYPES.register("deacon_reactor", () -> BlockEntityType.Builder
                    .of(DeaconReactorBlockEntity::new, DEACON_REACTOR.get()).build(null));

    /** 底座、冷箱、前后气管法兰、两侧联轴节、四角的翅片盘管、顶上的节流阀。 */
    private static final net.minecraft.world.phys.shapes.VoxelShape LIQUEFIER_SHAPE = Shapes.or(
            Block.box(1, 0, 1, 15, 1.5, 15), Block.box(3.5, 1.5, 3.5, 12.5, 13, 12.5), Block.box(4, 4, 0, 12, 12, 16), Block.box(0, 4.5, 4.5, 16, 11.5, 11.5),
            Block.box(0.6, 1.5, 0.6, 3.4, 14.7, 3.4), Block.box(12.6, 1.5, 0.6, 15.4, 14.7, 3.4), Block.box(0.6, 1.5, 12.6, 3.4, 14.7, 15.4),
            Block.box(12.6, 1.5, 12.6, 15.4, 14.7, 15.4), Block.box(5.75, 13, 5.75, 10.25, 16, 10.25), Block.box(6.75, 12.4, 2.6, 9.25, 14.9, 3.4));
    /** 液态空气分馏机：机械负载 15 kW，氧从正面、氮从背面沿气路走。 */
    public static final DeferredBlock<com.trtr.power.MachineBlock> AIR_LIQUEFIER = block("air_liquefier",
            () -> new com.trtr.power.MachineBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(2.5F).sound(SoundType.METAL).noOcclusion(), LIQUEFIER_SHAPE, AirLiquefierBlockEntity::new));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<AirLiquefierBlockEntity>> AIR_LIQUEFIER_ENTITY =
            TRTRBlockEntities.TYPES.register("air_liquefier", () -> BlockEntityType.Builder
                    .of(AirLiquefierBlockEntity::new, AIR_LIQUEFIER.get()).build(null));

    /** 装钠的油罐。 */
    public static final net.neoforged.neoforge.registries.DeferredItem<OilJarItem> OIL_JAR = TRTRItems.ITEMS.registerItem("oil_jar", OilJarItem::new);

    /** 有一行用法提示的物品（tooltip.trtr.&lt;id&gt;）。 */
    private static final Set<String> HINTS = Set.of("deacon_reactor", "air_liquefier", "oil_jar");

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

    public static void init(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, LateChemModule::tooltip);
        LateChemSubstances.all();
        // 王水：金、铂溶进去，氯化铵把铂沉出来（容器的默认水溶液反应表）；沉淀入窑灼烧成铂粒。
        LateChemReactions.aqueous().forEach(FluidReactions.AQUEOUS::register);
        KilnRecipes.register(new ChloroplatinateIgnition());
        KilnRecipes.registerFiredListener(LateChemModule::kilnFired);
        Compositions.registerDefault(LateChemModule::defaultComposition);
        // 贵金属痕量跟着铜走：金、铂在坩埚里算金属相（银已由铅银模块登记），浇出的铜锭记着它们。
        Crucible.registerMetalPhase(ElectricSubstances.GOLD);
        Crucible.registerMetalPhase(ElectricSubstances.PLATINUM);
        // 金锭能回坩埚（铸金币），浇回去还是金锭。
        CrucibleFurnaceBlockEntity.registerChargeable(stack -> stack.is(Items.GOLD_INGOT));
        CrucibleFurnaceBlockEntity.registerCastResult((shape, poured) -> shape == TRTRItems.CastShape.INGOT
                && poured.weightPercent(com.trtr.chem.Element.AU) >= 95 ? Compositions.ingot(Items.GOLD_INGOT, poured) : null);
        // 钡链（docs/014 M4e 过氧化氢）：重晶石在电弧炉配炭还原成 BaS；BaS 液加纯碱沉 BaCO3（水溶液表）；
        // BaCO3 晶体入窑 ≥1450 K 成 BaO；BaO 在管式炉里通氧成 BaO2（Brin 法）；BaO2 投进稀硫酸得 H2O2（水溶液表）。
        com.trtr.chem.ElectricReactions.registerArcReaction(LateChemReactions.BARITE_REDUCTION);
        com.trtr.process.KilnRules.registerReaction(LateChemReactions.WITHERITE_CALCINATION);
        com.trtr.process.LimeRules.registerKilnReaction(LateChemReactions.WITHERITE_CALCINATION);
        KilnRecipes.register(new BariumFiring());
        com.trtr.synthesis.TubeFurnaceBlockEntity.registerGasReaction(LateChemReactions.BRIN_PROCESS);
    }

    /** 碳酸钡、过氧化钡这类晶体在窑温下的转变（同 chemworks 的 CrystalsFiring 的做法，只做钡的两步）。 */
    private static final class BariumFiring implements KilnRecipes.Rule {
        @Override
        public boolean accepts(ItemStack stack) {
            if (!stack.is(FluidModule.CRYSTALS.get())) return false;
            return Compositions.of(stack).amountOf(com.trtr.chem.LateChemSubstances.BARIUM_CARBONATE) > 1e-9;
        }

        @Override
        public ItemStack result(ItemStack stack, double temperatureK) {
            Mixture before = Compositions.of(stack);
            Mixture after = new com.trtr.chem.ReactionRegistry().register(LateChemReactions.WITHERITE_CALCINATION)
                    .settle(before.atTemperature(temperatureK)).withoutGases().atTemperature(Heat.AMBIENT_K);
            if (com.trtr.process.KilnRules.sameComposition(before, after)) return null;
            ItemStack out = com.trtr.fluid.FluidItems.crystals(after);
            out.setCount(stack.getCount());
            return out;
        }
    }

    /**
     * 不带成分组件的原版锭（战利品箱、行商、创造模式）：铁锭按一根没有记录的熟铁条算（10 mol 铁、0.05% 碳），
     * 金锭 10 mol 金。从铁条修出来的铁锭自己带着成分，不走这里。
     */
    private static Mixture defaultComposition(ItemStack stack) {
        if (stack.is(Items.IRON_INGOT)) return Workpieces.wroughtIron(Compositions.INGOT_MOL);
        if (stack.is(Items.IRON_BLOCK)) return Workpieces.wroughtIron(9 * Compositions.INGOT_MOL);
        if (stack.is(Items.IRON_NUGGET)) return Workpieces.wroughtIron(Compositions.INGOT_MOL / 9);
        if (stack.is(Items.GOLD_INGOT)) return Mixture.of(Heat.AMBIENT_K, ElectricSubstances.GOLD, Compositions.INGOT_MOL);
        if (stack.is(Items.GOLD_BLOCK)) return Mixture.of(Heat.AMBIENT_K, ElectricSubstances.GOLD, 9 * Compositions.INGOT_MOL);
        if (stack.is(Items.GOLD_NUGGET)) return Mixture.of(Heat.AMBIENT_K, ElectricSubstances.GOLD, Compositions.INGOT_MOL / 9);
        // 原版粗铜是中品位的辉铜矿：按地质的成分表算（M2 的数加上贵金属痕量），不然中品位矿掉的粗铜没有痕量。
        // 氨氧化的铂网：磨掉的铂随气流走了，剩下的都在网上，旧网可以投进王水回收。
        if (stack.is(SynthesisModule.PLATINUM_GAUZE.get())) return PlatinumRecovery.gauzeMetal(SynthesisModule.activity(stack));
        if (stack.is(Items.RAW_COPPER)) return OreType.CHALCOCITE.composition(Ores.Grade.MEDIUM);
        return null;
    }

    /** 陶窑：氯铂酸铵沉淀 ≥ 700 K 灼烧成海绵铂，取出是一粒金属（铂够纯就是铂粒，能织网）。 */
    private static final class ChloroplatinateIgnition implements KilnRecipes.Rule {
        @Override
        public boolean accepts(ItemStack stack) {
            return stack.is(FluidModule.CRYSTALS.get()) && PlatinumRecovery.ignitable(Compositions.of(stack));
        }

        @Override
        public ItemStack result(ItemStack stack, double temperatureK) {
            PlatinumRecovery.Ignited ignited = PlatinumRecovery.ignite(Compositions.of(stack), temperatureK);
            if (ignited.gases().isEmpty()) return null;
            ItemStack sponge = ElectricModule.metal(ignited.solids().atTemperature(Heat.AMBIENT_K));
            sponge.setCount(stack.getCount());
            return sponge;
        }
    }

    /** 灼烧那一刻放出的氯化氢、氮气和升华的氯化铵：沿气路走，没有烟囱就是一股呛人的白烟。 */
    private static void kilnFired(Level level, BlockPos pos, ItemStack before, ItemStack after) {
        if (!(level instanceof ServerLevel server) || !before.is(FluidModule.CRYSTALS.get())
                || !PlatinumRecovery.ignitable(Compositions.of(before))) {
            return;
        }
        Mixture gases = PlatinumRecovery.ignite(Compositions.of(before), PlatinumRecovery.IGNITION_K).gases().scaled(before.getCount());
        if (!gases.isEmpty()) Atmosphere.release(server, pos, gases);
    }

    private LateChemModule() {}
}
