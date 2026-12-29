package com.trtr.geology;

import java.util.List;

import com.trtr.process.Ores;
import com.trtr.process.geo.OreType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;

/** 不分品位的矿石方块（沼铁、铁帽、硫、盐类等）：掉落带固定成分的矿块。 */
public class PlainOreBlock extends Block {
    private final OreType type;

    public PlainOreBlock(OreType type, Properties properties) {
        super(properties);
        this.type = type;
    }

    public OreType oreType() {
        return type;
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return List.of(GeoOres.drop(type, Ores.Grade.MEDIUM));
    }
}
