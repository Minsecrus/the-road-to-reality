package com.trtr.cold;

import java.util.function.Supplier;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.block.RunningState;
import com.trtr.fluid.Atmosphere;
import com.trtr.module.Module;
import com.trtr.power.MachineBlock;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 制冷模块（docs/051）：压缩式制冷机，冷库、冷藏柜、制冰机，以及工艺上用冷的地方。
 *
 * <p>压缩机 → 冷凝器 → 膨胀阀 → 蒸发器 → 压缩机，用制冷管接成一个真正的循环（{@link Circuit}）。
 * 出多少冷由投进去的功和要抬的温差算（{@code process.Refrigeration}），不是定值。
 * 别的模块要问"这里冷不冷"，走 {@link ColdRooms#ambientK}（已装进 {@link Atmosphere#setCoolant}）、
 * {@link ColdRooms#coldStore} 和 {@link ColdRooms#temperatureK}。
 */
@Module
public final class ColdModule {
    /** 别的模块找"冷而洁净的地方"时认的那件机器（蒸发器盘管）；窖里的冰也在这个标签里。 */
    public static final TagKey<net.minecraft.world.level.block.Block> COLD_STORE = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "machines/cold_store"));

    // —— 回路 ——
    public static final DeferredBlock<MachineBlock> AMMONIA_COMPRESSOR = block("ammonia_compressor",
            () -> new MachineBlock(iron(), Block.box(0, 0, 0, 16, 14, 16), CompressionSetBlockEntity::new));
    public static final DeferredBlock<ColdPartBlock> REFRIGERANT_CONDENSER = block("refrigerant_condenser",
            () -> new ColdPartBlock(iron(), Block.box(1, 0, 1, 15, 15, 15)));
    public static final DeferredBlock<ExpansionValveBlock> EXPANSION_VALVE = block("expansion_valve",
            () -> new ExpansionValveBlock(iron(), Block.box(4, 0, 4, 12, 13, 12)));
    public static final DeferredBlock<ColdBlock> EVAPORATOR_COIL = block("evaporator_coil",
            () -> new ColdBlock(iron(), Block.box(1, 0, 1, 15, 15, 15), EvaporatorBlockEntity::new));
    public static final DeferredBlock<RefrigerantLineBlock> REFRIGERANT_LINE = block("refrigerant_line",
            () -> new RefrigerantLineBlock(iron()));

    // —— 用冷的 ——
    public static final DeferredBlock<RefrigeratorBlock> REFRIGERATOR = block("refrigerator",
            () -> new RefrigeratorBlock(BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE)
                    .strength(2.0F).sound(SoundType.METAL).noOcclusion()));
    public static final DeferredBlock<ColdBlock> ICE_PLANT = block("ice_plant",
            () -> new ColdBlock(iron(), Block.box(0, 0, 0, 16, 14, 16), IcePlantBlockEntity::new));
    /** 保温板：双层木板中间填木炭，当年冷库就是这么做的。 */
    public static final DeferredBlock<Block> INSULATING_PANEL = block("insulating_panel",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BROWN).strength(1.2F).sound(SoundType.WOOD)));

    // —— 方块实体 ——
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CompressionSetBlockEntity>> COMPRESSOR_ENTITY =
            entity("ammonia_compressor", CompressionSetBlockEntity::new, AMMONIA_COMPRESSOR);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<EvaporatorBlockEntity>> EVAPORATOR_ENTITY =
            entity("evaporator_coil", EvaporatorBlockEntity::new, EVAPORATOR_COIL);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<IcePlantBlockEntity>> ICE_PLANT_ENTITY =
            entity("ice_plant", IcePlantBlockEntity::new, ICE_PLANT);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<RefrigeratorBlockEntity>> REFRIGERATOR_ENTITY =
            entity("refrigerator", RefrigeratorBlockEntity::new, REFRIGERATOR);

    public static void init(IEventBus modBus) {
        // 「这个地方该向哪个温度趋近」的唯一出口：容器、碳化塔、漂白粉室每秒问它一次。
        Atmosphere.setCoolant(ColdRooms::ambientK);
    }

    private static BlockBehaviour.Properties iron() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F).sound(SoundType.METAL).noOcclusion();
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

    /** 外观用：盘管结霜、机组在转（{@link RunningState}）。 */
    private ColdModule() {}
}
