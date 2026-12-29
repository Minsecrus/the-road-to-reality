package com.trtr.geology;

import java.util.List;

import com.trtr.block.MalachiteOreBlock;
import com.trtr.process.geo.OreType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.storage.loot.LootParams;

/** 带贫、中、富品位状态的矿石方块（ADR-012）。品位属性与孔雀石矿共用同一个，掉落的矿块带对应成分。 */
public class GradedOreBlock extends Block {
    private final OreType type;

    public GradedOreBlock(OreType type, Properties properties) {
        super(properties);
        this.type = type;
        registerDefaultState(stateDefinition.any().setValue(MalachiteOreBlock.GRADE, MalachiteOreBlock.Grade.MEDIUM));
    }

    public OreType oreType() {
        return type;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(MalachiteOreBlock.GRADE);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return List.of(GeoOres.drop(type, state.getValue(MalachiteOreBlock.GRADE).ore()));
    }
}
