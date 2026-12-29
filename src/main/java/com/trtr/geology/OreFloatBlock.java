package com.trtr.geology;

import java.util.List;

import com.trtr.block.LooseStoneBlock;
import com.trtr.process.Ores;
import com.trtr.process.geo.OreType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;

/** 转石：矿体在地表的碎块（docs/015 地表迹象）。捡起来是一块中品位矿块。 */
public class OreFloatBlock extends LooseStoneBlock {
    private final OreType type;

    public OreFloatBlock(OreType type, Properties properties) {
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
