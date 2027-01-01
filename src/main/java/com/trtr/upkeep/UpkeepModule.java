package com.trtr.upkeep;

import java.util.function.Supplier;

import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.module.Module;
import com.trtr.settler.Professions;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

/** 维修班（docs/018 磨损与检修）：检修牌和维修工。会坏的东西由各模块登记到 {@link Upkeep}。 */
@Module
public final class UpkeepModule {
    public static final DeferredBlock<RepairBoardBlock> BOARD = TRTRBlocks.BLOCKS.register("repair_board",
            () -> new RepairBoardBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(1.0F).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredItem<BlockItem> BOARD_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(BOARD);
    public static final Supplier<BlockEntityType<RepairBoardBlockEntity>> BOARD_ENTITY = TRTRBlockEntities.TYPES.register("repair_board",
            () -> BlockEntityType.Builder.of(RepairBoardBlockEntity::new, BOARD.get()).build(null));

    public static void init(IEventBus modBus) {
        Professions.register(new FitterJob());
        Upkeep.bootstrap();
    }

    private UpkeepModule() {}
}
