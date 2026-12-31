package com.trtr.petroleum;

import java.util.function.Supplier;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.PetroleumReactions;
import com.trtr.chem.PetroleumSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.module.Module;
import com.trtr.petroleum.PetroleumBlocks.DerrickBlock;
import com.trtr.petroleum.PetroleumBlocks.DeviceBlock;
import com.trtr.petroleum.PetroleumBlocks.GasSeepBlock;
import com.trtr.petroleum.PetroleumBlocks.WellPhase;
import com.trtr.process.IronworksFuels;
import com.trtr.process.PetroleumRules;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 石油（docs/039，PETROLEUM 展厅）：背斜里的油气藏和地表的油苗，旋转钻机、泥浆与井喷，
 * 井口分离，分馏塔，裂化与加氢脱硫；煤油点灯取暖、润滑油保轴承、沥青铺路、油气烧锅炉，
 * 烯烃和丁二烯存进储气柜等聚合物时代来取。数值在 process.PetroleumRules。
 */
@Module
public final class PetroleumModule {
    // —— 地质：储层岩与地表迹象 ——
    public static final DeferredBlock<Block> OIL_SANDSTONE = block("oil_sandstone",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BROWN).strength(1.2F)
                    .requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final DeferredBlock<Block> GAS_SANDSTONE = block("gas_sandstone",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.SAND).strength(1.0F)
                    .requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final DeferredBlock<Block> NATURAL_ASPHALT = block("natural_asphalt",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(0.8F)
                    .sound(SoundType.PACKED_MUD)));
    /** 气苗：点得着的长明火。 */
    public static final DeferredBlock<GasSeepBlock> GAS_SEEP = block("gas_seep",
            () -> new GasSeepBlock(BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_GRAY).strength(0.4F)
                    .sound(SoundType.GRAVEL).noOcclusion().noCollission().pushReaction(PushReaction.DESTROY).randomTicks()
                    .lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 11 : 0)));
    /** 沥青路：居民认的铺装路面。 */
    public static final DeferredBlock<Block> ASPHALT_ROAD = block("asphalt_road",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(1.5F)
                    .sound(SoundType.DEEPSLATE)));

    // —— 钻采 ——
    public static final DeferredBlock<DerrickBlock> OIL_DERRICK = block("oil_derrick",
            () -> new DerrickBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5F)
                    .sound(SoundType.WOOD).noOcclusion().forceSolidOn()
                    .lightLevel(state -> state.getValue(DerrickBlock.WELL) == WellPhase.BURNING ? 15 : 0),
                    Shapes.or(Block.box(1, 0, 1, 15, 2, 15), Block.box(3, 2, 3, 13, 16, 13)),
                    OilWellBlockEntity::new));

    // —— 分离与炼制 ——
    public static final DeferredBlock<DeviceBlock> SEPARATOR = block("oil_separator",
            () -> new DeviceBlock(iron(), Shapes.or(Block.box(1, 0, 1, 15, 3, 15), Block.box(2, 3, 2, 14, 14, 14)),
                    PetroleumEntities.SeparatorBlockEntity::new));
    public static final DeferredBlock<DeviceBlock> CRACKING_STILL = block("cracking_still",
            () -> new DeviceBlock(iron(), Shapes.or(Block.box(2, 0, 2, 14, 12, 14), Block.box(6, 12, 6, 10, 16, 10)),
                    PetroleumEntities.CrackingStillBlockEntity::new));
    public static final DeferredBlock<DeviceBlock> HYDROTREATER = block("hydrotreater",
            () -> new DeviceBlock(iron(), Shapes.or(Block.box(2, 0, 2, 14, 13, 14), Block.box(5, 13, 5, 11, 16, 11)),
                    PetroleumEntities.HydrotreaterBlockEntity::new));
    public static final DeferredBlock<DeviceBlock> OIL_BURNER = block("oil_burner",
            () -> new DeviceBlock(iron(), Shapes.or(Block.box(3, 0, 3, 13, 8, 13), Block.box(5, 2, 0, 11, 7, 3)),
                    PetroleumEntities.OilBurnerBlockEntity::new));
    public static final DeferredBlock<DeviceBlock> COLUMN_REBOILER = block("column_reboiler",
            () -> new DeviceBlock(iron(), Block.box(1, 0, 1, 15, 16, 15), ColumnBlockEntity::new));
    public static final DeferredBlock<DeviceBlock> COLUMN_TRAY = block("column_tray",
            () -> new DeviceBlock(iron(), Block.box(2, 0, 2, 14, 16, 14), ColumnBlockEntity::new));

    // —— 用途 ——
    public static final DeferredBlock<DeviceBlock> KEROSENE_LAMP = block("kerosene_lamp",
            () -> new DeviceBlock(BlockBehaviour.Properties.of().mapColor(MapColor.GOLD).strength(0.3F)
                    .sound(SoundType.LANTERN).noOcclusion().pushReaction(PushReaction.DESTROY)
                    .lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 14 : 0),
                    Block.box(5, 0, 5, 11, 12, 11), PetroleumEntities.KeroseneBurnerBlockEntity::new) {
                @Override
                protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block,
                        net.minecraft.world.level.block.state.BlockState> builder) {
                    super.createBlockStateDefinition(builder);
                    builder.add(BlockStateProperties.LIT);
                }

                @Override
                public net.minecraft.world.level.block.state.BlockState getStateForPlacement(
                        net.minecraft.world.item.context.BlockPlaceContext context) {
                    return super.getStateForPlacement(context).setValue(BlockStateProperties.LIT, false);
                }
            });
    public static final DeferredBlock<DeviceBlock> KEROSENE_HEATER = block("kerosene_heater",
            () -> new DeviceBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(1.0F)
                    .sound(SoundType.METAL).noOcclusion()
                    .lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 13 : 0),
                    Block.box(2, 0, 2, 14, 11, 14), PetroleumEntities.KeroseneBurnerBlockEntity::new) {
                @Override
                protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block,
                        net.minecraft.world.level.block.state.BlockState> builder) {
                    super.createBlockStateDefinition(builder);
                    builder.add(BlockStateProperties.LIT);
                }

                @Override
                public net.minecraft.world.level.block.state.BlockState getStateForPlacement(
                        net.minecraft.world.item.context.BlockPlaceContext context) {
                    return super.getStateForPlacement(context).setValue(BlockStateProperties.LIT, false);
                }
            });

    // —— 物品 ——
    public static final DeferredItem<Item> DRILL_PIPE = TRTRItems.ITEMS.registerItem("drill_pipe", Item::new);
    public static final DeferredItem<Item> DRILL_BIT = TRTRItems.ITEMS.registerItem("drill_bit", Item::new);
    public static final DeferredItem<Item> PUMP_JACK = TRTRItems.ITEMS.registerItem("pump_jack", Item::new);
    public static final DeferredItem<OilCanItem> OIL_CAN = TRTRItems.ITEMS.register("oil_can",
            () -> new OilCanItem(new Item.Properties()));
    public static final DeferredItem<Item> PARAFFIN_WAX = TRTRItems.ITEMS.registerItem("paraffin_wax", Item::new);
    /** 矿物油（润滑油段在罐底凝成的膏）：绝缘油、also 凡士林。 */
    public static final DeferredItem<Item> MINERAL_OIL = TRTRItems.ITEMS.registerItem("mineral_oil", Item::new);
    public static final DeferredItem<Item> ASPHALT = TRTRItems.ITEMS.registerItem("asphalt", Item::new);
    public static final DeferredItem<Item> OIL_SAND = TRTRItems.ITEMS.registerItem("oil_sand", Item::new);

    // —— 方块实体 ——
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<OilWellBlockEntity>> OIL_WELL_ENTITY =
            entity("oil_well", OilWellBlockEntity::new, OIL_DERRICK);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PetroleumEntities.SeparatorBlockEntity>> SEPARATOR_ENTITY =
            entity("oil_separator", PetroleumEntities.SeparatorBlockEntity::new, SEPARATOR);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PetroleumEntities.CrackingStillBlockEntity>> CRACKING_STILL_ENTITY =
            entity("cracking_still", PetroleumEntities.CrackingStillBlockEntity::new, CRACKING_STILL);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PetroleumEntities.HydrotreaterBlockEntity>> HYDROTREATER_ENTITY =
            entity("hydrotreater", PetroleumEntities.HydrotreaterBlockEntity::new, HYDROTREATER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PetroleumEntities.OilBurnerBlockEntity>> OIL_BURNER_ENTITY =
            entity("oil_burner", PetroleumEntities.OilBurnerBlockEntity::new, OIL_BURNER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ColumnBlockEntity>> COLUMN_ENTITY =
            entity("fractionating_column", ColumnBlockEntity::new, COLUMN_REBOILER, COLUMN_TRAY);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PetroleumEntities.KeroseneBurnerBlockEntity>> KEROSENE_BURNER_ENTITY =
            entity("kerosene_burner", PetroleumEntities.KeroseneBurnerBlockEntity::new, KEROSENE_LAMP, KEROSENE_HEATER);

    /** 一块石蜡 0.5 mol（约 176 g）；一块沥青 0.5 mol（约 331 g）；一罐矿物油 0.7 mol（约 198 g）。 */
    public static final double WAX_ITEM_MOL = 0.5;
    public static final double ASPHALT_ITEM_MOL = 0.5;
    public static final double MINERAL_OIL_ITEM_MOL = 0.7;

    private static final java.util.Set<String> HINTS = java.util.Set.of("oil_derrick", "oil_separator", "cracking_still",
            "hydrotreater", "oil_burner", "column_reboiler", "column_tray", "kerosene_lamp", "kerosene_heater",
            "drill_pipe", "drill_bit", "pump_jack", "paraffin_wax", "asphalt", "oil_sand", "gas_seep", "natural_asphalt",
            "mineral_oil");

    public static void init(IEventBus modBus) {
        PetroleumSubstances.bootstrap();
        PetroleumReactions.bootstrap();
        Oils.bootstrap();

        // 锅炉认油气为燃料：油田气、裂化气、油雾（docs/039 的低热值表）
        IronworksFuels.registerGasFuel(PetroleumSubstances.ETHANE, PetroleumSubstances.ETHANE_JOULES);
        IronworksFuels.registerGasFuel(PetroleumSubstances.PROPANE, PetroleumSubstances.PROPANE_JOULES);
        IronworksFuels.registerGasFuel(PetroleumSubstances.BUTANE, PetroleumSubstances.BUTANE_JOULES);
        IronworksFuels.registerGasFuel(PetroleumSubstances.ETHYLENE, PetroleumSubstances.ETHYLENE_JOULES);
        IronworksFuels.registerGasFuel(PetroleumSubstances.PROPYLENE, PetroleumSubstances.PROPYLENE_JOULES);
        IronworksFuels.registerGasFuel(PetroleumSubstances.BUTADIENE, PetroleumSubstances.BUTADIENE_JOULES);
        IronworksFuels.registerGasFuel(PetroleumSubstances.HYDROGEN_SULFIDE, PetroleumSubstances.HYDROGEN_SULFIDE_JOULES);
        // 油雾（燃油喷嘴喷进炉膛的）：热值同 Oils 的登记
        IronworksFuels.registerGasFuel(Oils.OCTANE, 5.075e6);
        IronworksFuels.registerGasFuel(Oils.DODECANE, 7.515e6);
        IronworksFuels.registerGasFuel(Oils.HEXADECANE, 9.951e6);
        IronworksFuels.registerGasFuel(PetroleumSubstances.ICOSANE, 12.44e6);
        IronworksFuels.registerGasFuel(PetroleumSubstances.PENTACOSANE, 15.5e6);
        IronworksFuels.registerGasFuel(PetroleumSubstances.ETHYLBENZENE, 4.345e6);
        IronworksFuels.registerGasFuel(PetroleumSubstances.BENZOTHIOPHENE, 4.7e6);

        // 蜡和沥青在罐底凝住，刮出来成件
        VesselBlockEntity.registerSolidForm(PetroleumSubstances.PENTACOSANE, PARAFFIN_WAX, WAX_ITEM_MOL);
        VesselBlockEntity.registerSolidForm(PetroleumSubstances.BITUMEN, ASPHALT, ASPHALT_ITEM_MOL);
        VesselBlockEntity.registerSolidForm(PetroleumSubstances.ICOSANE, MINERAL_OIL, MINERAL_OIL_ITEM_MOL);

        // 塔板也算甑上的精馏柱节（有机模块的接口）：批式的甑和连续的塔用同一种节
        VesselBlockEntity.registerColumn(state -> state.is(COLUMN_TRAY.get()));

        // 油砂：石英砂裹着沥青和重油（阿萨巴斯卡油砂约 10% 沥青）
        com.trtr.component.Compositions.registerDefault(stack -> stack.is(OIL_SAND.get())
                ? Mixture.empty(Heat.AMBIENT_K)
                        .plus(TRTRSubstances.SILICA, 10)
                        .plus(PetroleumSubstances.BITUMEN, 0.25)
                        .plus(Oils.HEXADECANE, 0.5)
                : null);

        // 熟料（烧过的黏土碎块）是催化裂化的催化剂：给它一个成分，裂化釜按偏高岭土认
        com.trtr.component.Compositions.registerDefault(stack -> stack.is(com.trtr.lime.LimeModule.GROG.get())
                ? Mixture.of(Heat.AMBIENT_K, TRTRSubstances.METAKAOLIN, 2) : null);

        // 井喷着火：旁边放一炮，火被炸灭（1913 年就这么干）
        NeoForge.EVENT_BUS.addListener(ExplosionEvent.Detonate.class, event -> {
            if (!(event.getLevel() instanceof net.minecraft.server.level.ServerLevel server)) return;
            net.minecraft.core.BlockPos centre = net.minecraft.core.BlockPos.containing(event.getExplosion().center());
            for (net.minecraft.core.BlockPos pos : net.minecraft.core.BlockPos.betweenClosed(
                    centre.offset(-4, -4, -4), centre.offset(4, 4, 4))) {
                if (server.getBlockEntity(pos) instanceof OilWellBlockEntity well) {
                    well.snuff();
                }
            }
        });

        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, event -> {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
            if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
                event.getToolTip().add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
            }
        });
    }

    private static BlockBehaviour.Properties iron() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F).sound(SoundType.METAL)
                .noOcclusion().forceSolidOn();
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

    private PetroleumModule() {}
}
