package com.trtr.yard;

import java.util.function.Supplier;

import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.module.Module;
import com.trtr.power.MachineBlock;
import com.trtr.settler.Professions;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

/** 换装站（docs/018）：货场牌、装卸工、桅杆吊，把矿车、牛车、汽车、驳船和索道接在一处。 */
@Module
public final class YardModule {
    public static final DeferredBlock<YardBoardBlock> BOARD = TRTRBlocks.BLOCKS.register("yard_board",
            () -> new YardBoardBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.0F).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredItem<BlockItem> BOARD_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(BOARD);
    public static final Supplier<BlockEntityType<YardBoardBlockEntity>> BOARD_ENTITY = TRTRBlockEntities.TYPES.register("yard_board",
            () -> BlockEntityType.Builder.of(YardBoardBlockEntity::new, BOARD.get()).build(null));

    public static final DeferredBlock<MachineBlock> CRANE = TRTRBlocks.BLOCKS.register("derrick_crane",
            () -> new MachineBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5F).sound(SoundType.WOOD).noOcclusion(),
                    Shapes.or(Block.box(0, 0, 0, 16, 3, 16), Block.box(5, 3, 5, 11, 16, 11)), CraneBlockEntity::new));
    public static final DeferredItem<BlockItem> CRANE_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(CRANE);
    public static final Supplier<BlockEntityType<CraneBlockEntity>> CRANE_ENTITY = TRTRBlockEntities.TYPES.register("derrick_crane",
            () -> BlockEntityType.Builder.of(CraneBlockEntity::new, CRANE.get()).build(null));

    public static void init(IEventBus modBus) {
        Professions.register(new StevedoreJob());
    }

    private YardModule() {}
}
