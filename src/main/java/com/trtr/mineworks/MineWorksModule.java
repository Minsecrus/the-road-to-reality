package com.trtr.mineworks;

import java.util.Set;
import java.util.function.Supplier;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.chem.MineSubstances;
import com.trtr.fluid.Atmosphere;
import com.trtr.life.LifeItems;
import com.trtr.module.Module;
import com.trtr.power.MachineBlock;
import com.trtr.process.ProtectionRules.Gear;
import com.trtr.rockbreak.RockBreak;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 井巷模块（docs/019 二：通风、排水、提升与运输、照明）。破岩、爆破、顶板与支护在 com.trtr.rockbreak。
 * 数值规则在 process.MineAir、process.MineWater；井下空气记在 {@link MineAtmosphere}（建立在流体模块的
 * Atmosphere 之上），渗水在 {@link MineDrainage}，火把燃尽与帽上蜡烛在 {@link MineLighting}。
 */
@Module
public final class MineWorksModule {
    /** 井下空气（耗氧、瓦斯、通风）是否结算。 */
    public static final GameRules.Key<GameRules.BooleanValue> RULE_MINE_ATMOSPHERE =
            GameRules.register("trtrMineAtmosphere", GameRules.Category.MISC, GameRules.BooleanValue.create(true));
    /** 地下水位以下的采空区是否渗水。 */
    public static final GameRules.Key<GameRules.BooleanValue> RULE_MINE_SEEPAGE =
            GameRules.register("trtrMineSeepage", GameRules.Category.MISC, GameRules.BooleanValue.create(true));

    /** 暴露面会放出瓦斯的方块（煤层）。 */
    public static final TagKey<Block> FIREDAMP_SOURCE = blockTag("firedamp_source");
    /** 明火：耗氧，能引爆瓦斯。带 lit 状态的只在点着时算。 */
    public static final TagKey<Block> OPEN_FLAMES = blockTag("open_flames");
    /** 大火（营火、通风炉）：耗氧是火把的十倍，总带着一氧化碳。 */
    public static final TagKey<Block> LARGE_FLAMES = blockTag("open_flames/large");
    /** 氧气不够时会熄灭成燃尽火把的方块。 */
    public static final TagKey<Block> TORCHES = blockTag("torches");
    /** 铜丝网：拉丝模块落地前由本模块的替身物品顶着。 */
    public static final TagKey<Item> COPPER_GAUZE_TAG = TagKey.create(Registries.ITEM, id("materials/copper_gauze"));

    // —— 通风 ——
    public static final DeferredBlock<MineBlocks.VentilationFurnaceBlock> VENTILATION_FURNACE = block("ventilation_furnace",
            () -> new MineBlocks.VentilationFurnaceBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED).strength(2.0F)
                    .sound(SoundType.STONE).noOcclusion().lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 13 : 0)));
    public static final DeferredBlock<MachineBlock> MINE_FAN = block("mine_fan",
            () -> new MachineBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5F).sound(SoundType.WOOD)
                    .noOcclusion().forceSolidOn(), Block.box(0, 0, 1, 16, 16, 16), MineBlockEntities.FanBlockEntity::new));
    /** 风墙：便宜的整块隔断。原版的门本来就不透气，当风门用。 */
    public static final DeferredBlock<Block> BRATTICE = block("brattice",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(0.8F).sound(SoundType.WOOD)));
    public static final DeferredBlock<MineBlocks.CagedBirdBlock> CAGED_BIRD = block("caged_bird",
            () -> new MineBlocks.CagedBirdBlock(small(MapColor.WOOD, SoundType.BAMBOO)));
    public static final DeferredBlock<MineBlocks.SafetyLampBlock> SAFETY_LAMP = block("safety_lamp",
            () -> new MineBlocks.SafetyLampBlock(small(MapColor.METAL, SoundType.LANTERN)
                    .lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 8 : 0)));

    // —— 照明 ——
    public static final DeferredBlock<MineBlocks.SpentTorchBlock> SPENT_TORCH = TRTRBlocks.BLOCKS.register("spent_torch",
            () -> new MineBlocks.SpentTorchBlock(small(MapColor.WOOD, SoundType.WOOD).instabreak()));
    public static final DeferredBlock<MineBlocks.SpentWallTorchBlock> SPENT_WALL_TORCH = TRTRBlocks.BLOCKS.register("spent_wall_torch",
            () -> new MineBlocks.SpentWallTorchBlock(small(MapColor.WOOD, SoundType.WOOD).instabreak().lootFrom(SPENT_TORCH)));
    public static final DeferredItem<StandingAndWallBlockItem> SPENT_TORCH_ITEM = TRTRItems.ITEMS.register("spent_torch",
            () -> new StandingAndWallBlockItem(SPENT_TORCH.get(), SPENT_WALL_TORCH.get(), new Item.Properties(), Direction.DOWN));
    /** 帽上蜡烛：草帽插一支脂烛，戴着照路 20 分钟；烧完剩下草帽。 */
    public static final DeferredItem<LifeItems.GearItem> CANDLE_CAP = TRTRItems.ITEMS.register("candle_cap",
            () -> new LifeItems.GearItem(new Item.Properties().durability(MineLighting.CANDLE_SECONDS), EquipmentSlot.HEAD, Gear.HAT));
    /** 铜丝网（替身，见 COPPER_GAUZE_TAG）。 */
    public static final DeferredItem<Item> COPPER_GAUZE = TRTRItems.ITEMS.registerItem("copper_gauze", Item::new);

    // —— 排水 ——
    public static final DeferredBlock<MineBlocks.SumpGaugeBlock> SUMP_GAUGE = block("sump_gauge",
            () -> new MineBlocks.SumpGaugeBlock(small(MapColor.WOOD, SoundType.WOOD)));

    // —— 提升与运输 ——
    public static final DeferredBlock<MineBlocks.WoodenRailBlock> WOODEN_RAIL = block("wooden_rail",
            () -> new MineBlocks.WoodenRailBlock(BlockBehaviour.Properties.of().noCollission().strength(0.5F).sound(SoundType.WOOD)));
    public static final DeferredBlock<MineBlocks.WindlassBlock> WINDLASS = block("windlass",
            () -> new MineBlocks.WindlassBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5F)
                    .sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredBlock<MineBlocks.ChuteBlock> ORE_CHUTE = block("ore_chute",
            () -> new MineBlocks.ChuteBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0F)
                    .sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredBlock<MineBlocks.WheelbarrowBlock> WHEELBARROW = TRTRBlocks.BLOCKS.register("wheelbarrow",
            () -> new MineBlocks.WheelbarrowBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0F)
                    .sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredItem<BlockItem> WHEELBARROW_ITEM = TRTRItems.ITEMS.register("wheelbarrow",
            () -> new BlockItem(WHEELBARROW.get(), new Item.Properties().stacksTo(1)) {
                /** 车里能装背包，车就不能再装进背包，免得一层套一层。 */
                @Override
                public boolean canFitInsideContainerItems() {
                    return false;
                }
            });
    /** 废石充填：回填采空区，算支护，也不再渗水。 */
    public static final DeferredBlock<Block> WASTE_ROCK = block("waste_rock",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(1.2F).sound(SoundType.GRAVEL)));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MineBlockEntities.FanBlockEntity>> MINE_FAN_ENTITY =
            entity("mine_fan", MineBlockEntities.FanBlockEntity::new, MINE_FAN);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MineBlockEntities.ChuteBlockEntity>> ORE_CHUTE_ENTITY =
            entity("ore_chute", MineBlockEntities.ChuteBlockEntity::new, ORE_CHUTE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MineBlockEntities.WheelbarrowBlockEntity>> WHEELBARROW_ENTITY =
            entity("wheelbarrow", MineBlockEntities.WheelbarrowBlockEntity::new, WHEELBARROW);

    /** 有一行用法提示的物品（tooltip.trtr.&lt;id&gt;）。 */
    private static final Set<String> HINTS = Set.of("ventilation_furnace", "mine_fan", "brattice", "caged_bird", "safety_lamp",
            "spent_torch", "candle_cap", "sump_gauge", "wooden_rail", "windlass", "ore_chute", "wheelbarrow", "waste_rock");

    public static void init(IEventBus modBus) {
        MineSubstances.all();
        Atmosphere.registerInterceptor(MineAtmosphere::intercept);
        Atmosphere.registerSource(MineAtmosphere::concentration);
        RockBreak.registerShatterListener((level, pos, rock, cause) -> MineDrainage.registerWorking(level, pos));
        com.trtr.water.Waters.registerSeeps(MineDrainage::seep);
        modBus.addListener(RegisterCapabilitiesEvent.class, event -> {
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, ORE_CHUTE_ENTITY.get(), (entity, side) -> entity.buffer());
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, WHEELBARROW_ENTITY.get(), (entity, side) -> entity.handler());
            // 筐和树皮盒（生活模块）没有登记物品接口：在这里补上，提升机、辘轳、溜槽和铲子才认得它们
            event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, com.trtr.life.LifeModule.STORAGE.get(),
                    (entity, side) -> new net.neoforged.neoforge.items.wrapper.InvWrapper(entity));
        });
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, event -> {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
            if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
                event.getToolTip().add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
            }
        });
    }

    private static BlockBehaviour.Properties small(MapColor color, SoundType sound) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(0.3F).sound(sound).noOcclusion().noCollission()
                .pushReaction(PushReaction.DESTROY);
    }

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

    private static TagKey<Block> blockTag(String path) {
        return TagKey.create(Registries.BLOCK, id(path));
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(TRTR.MODID, path);
    }

    private MineWorksModule() {}
}
