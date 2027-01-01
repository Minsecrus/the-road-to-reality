package com.trtr;

import com.trtr.block.BellowsBlock;
import com.trtr.block.CharcoalHeapBlock;
import com.trtr.block.CrucibleFurnaceBlock;
import com.trtr.block.DryingRackBlock;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.block.KilnBlock;
import com.trtr.block.LooseStoneBlock;
import com.trtr.block.MalachiteFloatBlock;
import com.trtr.block.MalachiteOreBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/** 方块。M0：散石、软岩、晾皮架。M2：柴堆、炭堆、陶窑、坩埚炉、风箱、孔雀石（012）。 */
public final class TRTRBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(TRTR.MODID);

    /**
     * 散石：地表可拾取的石料，粗石器原料（003 保底通道）。
     * ADR-005"没有挖不动，只有代价"——徒手可采、必掉自身，不走 requiresCorrectToolForDrops。
     * 不挂 mineable/pickaxe 标签，避免被采掘接管的非镐 3% 惩罚误伤。
     */
    public static final DeferredBlock<LooseStoneBlock> LOOSE_STONE = BLOCKS.register("loose_stone",
            () -> new LooseStoneBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.STONE)
                    .strength(0.4F)
                    .sound(SoundType.GRAVEL)
                    .noOcclusion()
                    .pushReaction(PushReaction.DESTROY)));

    public static final DeferredBlock<Block> SOFT_ROCK = BLOCKS.registerSimpleBlock("soft_rock",
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(0.8F).sound(SoundType.TUFF));

    public static final DeferredBlock<DryingRackBlock> DRYING_RACK = BLOCKS.register("drying_rack",
            () -> new DryingRackBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD)
                    .strength(1.0F).sound(SoundType.WOOD).noOcclusion()));

    // —— M2a ——
    public static final DeferredBlock<FirewoodStackBlock> FIREWOOD_STACK = BLOCKS.register("firewood_stack",
            () -> new FirewoodStackBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD)
                    .strength(1.0F).sound(SoundType.WOOD).noOcclusion()
                    .lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 7 : 0)));

    public static final DeferredBlock<CharcoalHeapBlock> CHARCOAL_HEAP = BLOCKS.register("charcoal_heap",
            () -> new CharcoalHeapBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK)
                    .strength(0.5F).sound(SoundType.BASALT).noOcclusion()
                    .lightLevel(state -> state.getValue(com.trtr.block.Looks.HOT) ? 3 : 0)));

    public static final DeferredBlock<KilnBlock> KILN = BLOCKS.register("kiln",
            () -> new KilnBlock(BlockBehaviour.Properties.of().mapColor(MapColor.DIRT)
                    .strength(2.0F).sound(SoundType.MUD_BRICKS).noOcclusion()
                    .lightLevel(com.trtr.block.Looks::furnaceLight)));

    // —— M2b ——
    public static final DeferredBlock<CrucibleFurnaceBlock> CRUCIBLE_FURNACE = BLOCKS.register("crucible_furnace",
            () -> new CrucibleFurnaceBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_RED)
                    .strength(2.0F).sound(SoundType.STONE).noOcclusion()
                    .lightLevel(com.trtr.block.Looks::furnaceLight)));

    public static final DeferredBlock<BellowsBlock> BELLOWS = BLOCKS.register("bellows",
            () -> new BellowsBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD)
                    .strength(1.0F).sound(SoundType.WOOD).noOcclusion()));

    /** 孔雀石矿（氧化带）：软，粗石镐可采。成分随品位，见 process.Ores。 */
    public static final DeferredBlock<MalachiteOreBlock> MALACHITE_ORE = BLOCKS.register("malachite_ore",
            () -> new MalachiteOreBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN)
                    .strength(1.5F).sound(SoundType.STONE).noLootTable()));

    /** 孔雀石转石：矿脉在地表的迹象（015）。 */
    public static final DeferredBlock<MalachiteFloatBlock> MALACHITE_FLOAT = BLOCKS.register("malachite_float",
            () -> new MalachiteFloatBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN)
                    .strength(0.4F).sound(SoundType.GRAVEL).noOcclusion().noLootTable()
                    .pushReaction(PushReaction.DESTROY)));

    private TRTRBlocks() {}
}
