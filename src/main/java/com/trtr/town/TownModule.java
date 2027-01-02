package com.trtr.town;

import java.util.function.Supplier;

import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.module.Module;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** 镇上的日子、工程和灾后（docs/021）：公用水龙头、告示牌、测绘图、工程牌、营造匠、救火。 */
@Module
public final class TownModule {
    public static final DeferredBlock<StandpipeBlock> STANDPIPE = TRTRBlocks.BLOCKS.register("standpipe",
            () -> new StandpipeBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.0F).sound(SoundType.METAL).requiresCorrectToolForDrops().noOcclusion()));
    public static final DeferredBlock<TownBoardBlock> TOWN_BOARD = TRTRBlocks.BLOCKS.register("town_board", () -> new TownBoardBlock(wood()));
    public static final DeferredBlock<WorksBoardBlock> WORKS_BOARD = TRTRBlocks.BLOCKS.register("works_board", () -> new WorksBoardBlock(wood()));
    public static final DeferredItem<BlockItem> STANDPIPE_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(STANDPIPE);
    public static final DeferredItem<BlockItem> TOWN_BOARD_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(TOWN_BOARD);
    public static final DeferredItem<BlockItem> WORKS_BOARD_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(WORKS_BOARD);
    public static final DeferredItem<DrawingItem> DRAWING = TRTRItems.ITEMS.registerItem("survey_drawing", DrawingItem::new);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<DrawingItem.Sheet>> SHEET = TRTRComponents.COMPONENTS.registerComponentType("survey_drawing",
            builder -> builder.persistent(DrawingItem.Sheet.CODEC).networkSynchronized(DrawingItem.Sheet.STREAM_CODEC));

    public static final Supplier<BlockEntityType<StandpipeBlockEntity>> STANDPIPE_ENTITY = entity("standpipe", StandpipeBlockEntity::new, STANDPIPE);
    public static final Supplier<BlockEntityType<TownBoardBlockEntity>> TOWN_BOARD_ENTITY = entity("town_board", TownBoardBlockEntity::new, TOWN_BOARD);
    public static final Supplier<BlockEntityType<WorksBoardBlockEntity>> WORKS_BOARD_ENTITY = entity("works_board", WorksBoardBlockEntity::new, WORKS_BOARD);

    private static BlockBehaviour.Properties wood() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0F).sound(SoundType.WOOD).noOcclusion();
    }

    private static <T extends net.minecraft.world.level.block.entity.BlockEntity> Supplier<BlockEntityType<T>> entity(String name, BlockEntityType.BlockEntitySupplier<T> make, Supplier<? extends Block> block) {
        return TRTRBlockEntities.TYPES.register(name, () -> BlockEntityType.Builder.of(make, block.get()).build(null));
    }

    /** 告诉聚落的主人，他在线的话。 */
    static void notify(ServerLevel level, Settlement settlement, Component message) {
        ServerPlayer owner = level.getServer().getPlayerList().getPlayer(settlement.owner());
        if (owner != null) owner.sendSystemMessage(message);
    }

    public static void init(IEventBus modBus) {
        Professions.register(new BuilderJob());
        Stakes.bootstrap();
        FloodWatch.register();
    }

    private TownModule() {}
}
