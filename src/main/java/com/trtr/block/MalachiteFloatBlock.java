package com.trtr.block;

import java.util.List;

import com.trtr.process.Ores;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;

/** 孔雀石转石：和散石一样躺在地表，捡起来是一块中品位矿块。 */
public class MalachiteFloatBlock extends LooseStoneBlock {
    public MalachiteFloatBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return List.of(MalachiteOreBlock.chunk(Ores.Grade.MEDIUM));
    }
}
