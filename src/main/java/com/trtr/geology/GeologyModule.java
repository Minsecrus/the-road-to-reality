package com.trtr.geology;

import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.OptionalDouble;

import com.trtr.TRTR;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.mining.RockHardness;
import com.trtr.module.Module;
import com.trtr.process.Ores;
import com.trtr.process.geo.GeoMaterials;
import com.trtr.process.geo.OreType;
import com.trtr.process.geo.RockType;
import com.trtr.world.GeologyFeature;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 地质与矿床（docs/015）：岩石、矿石方块、通用矿块、指示植物、矿床生成特征。
 * 规则在 com.trtr.process.geo，世界生成接线在 com.trtr.world。
 */
@Module
public final class GeologyModule {
    /** 岩石表里本模块新增的方块（石灰岩归石灰模块）。 */
    public static final Map<RockType, DeferredBlock<Block>> ROCKS = new LinkedHashMap<>();
    /** 矿物组合 → 矿石方块（复用原版方块和孔雀石矿的三种不在此列）。 */
    public static final Map<OreType, DeferredBlock<? extends Block>> ORES = new LinkedHashMap<>();
    public static final Map<OreType, DeferredBlock<OreFloatBlock>> FLOATS = new LinkedHashMap<>();
    /** 指示植物，键是花的 id。 */
    public static final Map<String, DeferredBlock<FlowerBlock>> PLANTS = new LinkedHashMap<>();

    /** 003 标尺上的矿石硬度；岩石硬度在 RockType 里。 */
    private static final Map<String, Double> HARDNESS = Map.ofEntries(
            Map.entry("chalcopyrite_ore", 4.0), Map.entry("cassiterite_quartz_ore", 7.0), Map.entry("magnetite_ore", 6.0),
            Map.entry("banded_iron", 6.5), Map.entry("siderite_ore", 4.0), Map.entry("galena_ore", 2.75),
            Map.entry("sphalerite_ore", 3.75), Map.entry("smithsonite_ore", 4.5), Map.entry("silver_ore", 2.5),
            Map.entry("pyrolusite_ore", 4.0), Map.entry("chromite_ore", 5.5), Map.entry("cinnabar_ore", 2.25),
            Map.entry("bog_iron", 2.5), Map.entry("gossan", 3.5), Map.entry("pyrite_ore", 6.25),
            Map.entry("sulfur_ore", 2.0), Map.entry("fluorite_ore", 4.0), Map.entry("barite_ore", 3.25),
            Map.entry("sylvite_ore", 2.0), Map.entry("bauxite", 2.5), Map.entry("phosphorite", 4.5),
            Map.entry("graphite_ore", 1.5), Map.entry("peat", 0.5), Map.entry("lignite_seam", 1.5),
            Map.entry("bituminous_coal_seam", 2.25), Map.entry("anthracite_seam", 2.75), Map.entry("fireclay", 1.0),
            Map.entry("nitre_earth", 1.0), Map.entry("alunite_ore", 3.75), Map.entry("cryolite_ore", 2.75),
            Map.entry("scheelite_ore", 4.75), Map.entry("molybdenite_ore", 4.0), Map.entry("garnierite_ore", 2.5), Map.entry("pentlandite_ore", 3.75),
            Map.entry("natron_crust", 1.0), Map.entry("borax_crust", 2.0), Map.entry("mirabilite_crust", 1.75),
            Map.entry("quartz_sand", 1.0), Map.entry("diatomite", 1.0), Map.entry("asbestos_vein", 3.0),
            Map.entry("azurite_ore", 3.75), Map.entry("pitchblende_ore", 5.5), Map.entry("carnotite_ore", 2.0));

    public static final DeferredItem<OreChunkItem> ORE_CHUNK = TRTRItems.ITEMS.registerItem("ore_chunk", OreChunkItem::new);
    public static final DeferredItem<Item> LIGNITE = TRTRItems.ITEMS.registerItem("lignite", Item::new);
    public static final DeferredItem<Item> ANTHRACITE = TRTRItems.ITEMS.registerItem("anthracite", Item::new);

    public static final DeferredBlock<Block> PEAT = simple("peat", MapColor.COLOR_BROWN, 0.6F, SoundType.MUD);
    public static final DeferredBlock<Block> LIGNITE_SEAM = simple("lignite_seam", MapColor.COLOR_BROWN, 1.2F, SoundType.STONE);
    public static final DeferredBlock<Block> BITUMINOUS_COAL_SEAM = simple("bituminous_coal_seam", MapColor.COLOR_BLACK, 1.5F, SoundType.STONE);
    public static final DeferredBlock<Block> ANTHRACITE_SEAM = simple("anthracite_seam", MapColor.COLOR_BLACK, 2.0F, SoundType.STONE);
    public static final DeferredBlock<Block> FIRECLAY = simple("fireclay", MapColor.CLAY, 0.7F, SoundType.GRAVEL);

    /** 石英砂（docs/015）：海滩、河滩的白沙，几乎不含铁，出无色玻璃。 */
    public static final DeferredBlock<Block> QUARTZ_SAND = simple("quartz_sand", MapColor.QUARTZ, 0.5F, SoundType.SAND);
    /** 硅藻土：湖底、河底一层层的硅藻壳，轻而多孔，做触媒的载体。 */
    public static final DeferredBlock<Block> DIATOMITE = simple("diatomite", MapColor.QUARTZ, 0.6F, SoundType.GRAVEL);
    /**
     * 石棉脉（docs/015）：蛇纹岩里的纤维蛇纹石细脉。挖下来是一把石棉纤维，没戴口罩会呛（GeologyEvents）。
     * 不是化学矿石，掉落走战利品表。
     */
    public static final DeferredBlock<Block> ASBESTOS_VEIN = simple("asbestos_vein", MapColor.COLOR_LIGHT_GREEN, 1.5F, SoundType.STONE);
    /** 盐泉：岩盐的地表迹象。 */
    public static final DeferredBlock<SaltSpringBlock> SALT_SPRING = TRTRBlocks.BLOCKS.register("salt_spring",
            () -> new SaltSpringBlock(BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(0.4F).sound(SoundType.SAND)
                    .noOcclusion().noLootTable().pushReaction(PushReaction.DESTROY)));
    public static final DeferredItem<net.minecraft.world.item.BlockItem> SALT_SPRING_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(SALT_SPRING);

    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, TRTR.MODID);
    public static final DeferredHolder<Feature<?>, GeologyFeature> GEOLOGY_FEATURE =
            FEATURES.register("geology", () -> new GeologyFeature(NoneFeatureConfiguration.CODEC));

    private static volatile Map<Block, Double> hardnessByBlock;
    /** 矿床伸得进深板岩层的矿石，各有一套深板岩底的贴图（scripts/paint_deepslate_ores.py）。 */
    private static final java.util.Set<OreType> DEEP_ORES = java.util.EnumSet.of(OreType.CHALCOPYRITE, OreType.GALENA, OreType.SPHALERITE,
            OreType.SILVER, OreType.PITCHBLENDE, OreType.MAGNETITE, OreType.CHROMITE, OreType.PYRITE, OreType.MOLYBDENITE, OreType.SCHEELITE,
            OreType.PENTLANDITE);

    static {
        for (RockType rock : RockType.values()) {
            if (!rock.isNewBlock()) continue;
            boolean soft = rock.rockClass() == RockType.RockClass.WEATHERED;
            ROCKS.put(rock, simple(rock.key(), soft ? MapColor.TERRACOTTA_ORANGE : MapColor.STONE,
                    soft ? 0.6F : (float) Math.max(0.8, (rock.hardness() - 1) / 2), soft ? SoundType.GRAVEL : SoundType.STONE));
        }
        for (OreType ore : OreType.values()) {
            if (!ore.block().startsWith("trtr:") || ore == OreType.MALACHITE) continue;
            String name = ore.block().substring(5);
            BlockBehaviour.Properties properties = BlockBehaviour.Properties.of().mapColor(MapColor.STONE)
                    .strength(1.5F).sound(SoundType.STONE).noLootTable();
            boolean deep = DEEP_ORES.contains(ore);
            DeferredBlock<? extends Block> block = ore.graded()
                    ? TRTRBlocks.BLOCKS.register(name, () -> deep ? new DeepslateOre.Graded(ore, properties) : new GradedOreBlock(ore, properties))
                    : TRTRBlocks.BLOCKS.register(name, () -> deep ? new DeepslateOre.Plain(ore, properties) : new PlainOreBlock(ore, properties));
            TRTRItems.ITEMS.registerSimpleBlockItem(block);
            ORES.put(ore, block);
        }
        for (OreType ore : new OreType[] {OreType.CASSITERITE_QUARTZ, OreType.GALENA, OreType.HEMATITE, OreType.MAGNETITE, OreType.PITCHBLENDE}) {
            String name = ore.mineral() + "_float";
            DeferredBlock<OreFloatBlock> block = TRTRBlocks.BLOCKS.register(name, () -> new OreFloatBlock(ore,
                    BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(0.4F).sound(SoundType.GRAVEL)
                            .noOcclusion().noLootTable().pushReaction(PushReaction.DESTROY)));
            TRTRItems.ITEMS.registerSimpleBlockItem(block);
            FLOATS.put(ore, block);
        }
        for (String name : new String[] {"copper_flower", "calamine_violet", "leadwort", "thrift", "ironwort", "saltwort"}) {
            DeferredBlock<FlowerBlock> block = TRTRBlocks.BLOCKS.register(name, () -> new FlowerBlock(MobEffects.POISON, 4.0F,
                    BlockBehaviour.Properties.ofFullCopy(Blocks.CORNFLOWER)));
            TRTRItems.ITEMS.registerSimpleBlockItem(block);
            PLANTS.put(name, block);
        }
    }

    public static void init(IEventBus modBus) {
        FEATURES.register(modBus);
        RockHardness.registerRock(state -> {
            Double hardness = hardnessTable().get(state.getBlock());
            return hardness == null ? OptionalDouble.empty() : OptionalDouble.of(hardness);
        });
        Compositions.registerDefault(GeologyModule::defaultComposition);
        // 后补矿物的冶炼与化工路线：窑里焙烧、容器里水浸与酸分解、坩埚里炭还原出镍
        com.trtr.process.KilnRules.registerReaction(com.trtr.process.geo.GeoReactions.ALUNITE_ROASTING);
        com.trtr.process.KilnRules.registerReaction(com.trtr.process.geo.GeoReactions.GARNIERITE_ROASTING);
        com.trtr.process.KilnRules.registerReaction(com.trtr.process.geo.GeoReactions.PENTLANDITE_ROASTING);
        com.trtr.chem.FluidReactions.append(com.trtr.process.geo.GeoReactions.ALUM_HYDRATION);
        com.trtr.chem.FluidReactions.append(com.trtr.process.geo.GeoReactions.SCHEELITE_DIGESTION);
        com.trtr.chem.ReactionRegistry crucible = new com.trtr.chem.ReactionRegistry();
        for (com.trtr.chem.Reaction reaction : com.trtr.process.Crucible.reactions().all()) {
            crucible.register(reaction);
            // 蓝铜矿紧跟孔雀石：先烧黑成氧化铜，再由后面的还原接手
            if (reaction == com.trtr.chem.TRTRReactions.MALACHITE_DECOMPOSITION) crucible.register(com.trtr.process.geo.GeoReactions.AZURITE_DECOMPOSITION);
        }
        crucible.register(com.trtr.process.geo.GeoReactions.NICKEL_REDUCTION);
        com.trtr.process.Crucible.setReactions(crucible);
        com.trtr.process.KilnRules.registerReaction(com.trtr.process.geo.GeoReactions.AZURITE_DECOMPOSITION);
        com.trtr.process.Crucible.registerMetalPhase(com.trtr.process.geo.GeoSubstances.get("nickel"));
        com.trtr.chem.Solubility.register(com.trtr.process.geo.GeoSubstances.get("borax"), 5, 52);
    }

    /** 不带成分组件的物品：原版粗铁、粗金按中品位矿计；矿石方块物品按中品位；岩石与煤按 GeoMaterials。 */
    private static Mixture defaultComposition(ItemStack stack) {
        OreType raw = GeoOres.typeOfRaw(stack);
        if (raw == OreType.HEMATITE || raw == OreType.GOLD_QUARTZ) {
            return raw.composition(Ores.Grade.MEDIUM);
        }
        var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (!id.getNamespace().equals(TRTR.MODID)) {
            return null;
        }
        OreType ore = OreType.ofBlock(id.toString());
        if (ore != null && ore != OreType.MALACHITE) {
            return ore.composition(Ores.Grade.MEDIUM);
        }
        return GeoMaterials.ofItem(id.toString());
    }

    private static Map<Block, Double> hardnessTable() {
        Map<Block, Double> table = hardnessByBlock;
        if (table == null) {
            table = new IdentityHashMap<>();
            for (var entry : ROCKS.entrySet()) table.put(entry.getValue().get(), entry.getKey().hardness());
            for (var entry : HARDNESS.entrySet()) {
                table.put(BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(TRTR.MODID, entry.getKey())), entry.getValue());
            }
            hardnessByBlock = table;
        }
        return table;
    }

    private static DeferredBlock<Block> simple(String name, MapColor color, float strength, SoundType sound) {
        DeferredBlock<Block> block = TRTRBlocks.BLOCKS.registerSimpleBlock(name,
                BlockBehaviour.Properties.of().mapColor(color).strength(strength).sound(sound));
        TRTRItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    private GeologyModule() {}
}
