package com.trtr.geology;

import com.trtr.component.Compositions;
import com.trtr.process.geo.Assay;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 通用矿块（ADR-012）：一种物品，矿物靠成分组件区分；名称取成分里的主矿物。 */
public class OreChunkItem extends Item {
    public OreChunkItem(Properties properties) {
        super(properties);
    }

    @Override
    public Component getName(ItemStack stack) {
        Assay.Result result = Assay.identify(Compositions.of(stack));
        if (result == null) {
            return super.getName(stack);
        }
        return Component.translatable("item.trtr.ore_chunk.named", Component.translatable("substance.trtr." + result.mineral()));
    }
}
