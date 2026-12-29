package com.trtr.geology;

import com.trtr.block.MalachiteOreBlock;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.process.Ores;
import com.trtr.process.geo.OreType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 矿石成分的公共入口（docs/015 矿石的数据表示）。别的模块需要"某种矿、某个品位的矿块"或
 * "这个方块是什么矿"时用这里，不要自己拼成分。
 */
public final class GeoOres {
    /** 某种矿物组合在某品位下一块矿石的成分（mol）。 */
    public static Mixture composition(OreType type, Ores.Grade grade) {
        return type.composition(grade);
    }

    /** 通用矿块 trtr:ore_chunk，带该矿、该品位的成分。 */
    public static ItemStack chunk(OreType type, Ores.Grade grade) {
        return Compositions.with(GeologyModule.ORE_CHUNK.get(), type.composition(grade));
    }

    /**
     * 开采掉落：孔雀石仍是 malachite_chunk；复用原版矿石方块的三种（辉铜矿、赤铁矿、含金石英）
     * 掉原版粗矿，品位不是"中"时附上成分组件；其余掉通用矿块。
     */
    public static ItemStack drop(OreType type, Ores.Grade grade) {
        return switch (type) {
            case MALACHITE -> MalachiteOreBlock.chunk(grade);
            case CHALCOCITE -> vanillaRaw(new ItemStack(Items.RAW_COPPER), type, grade);
            case HEMATITE -> vanillaRaw(new ItemStack(Items.RAW_IRON), type, grade);
            case GOLD_QUARTZ -> vanillaRaw(new ItemStack(Items.RAW_GOLD), type, grade);
            default -> chunk(type, grade);
        };
    }

    /** 方块对应的矿物组合；不是矿石方块返回 null。 */
    public static OreType typeOf(BlockState state) {
        if (state.getBlock() instanceof GradedOreBlock ore) return ore.oreType();
        if (state.getBlock() instanceof PlainOreBlock ore) return ore.oreType();
        if (state.getBlock() instanceof OreFloatBlock ore) return ore.oreType();
        return OreType.ofBlock(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
    }

    /** 原版粗矿对应的矿物组合（无成分组件时按中品位计）。 */
    public static OreType typeOfRaw(ItemStack stack) {
        if (stack.is(Items.RAW_COPPER)) return OreType.CHALCOCITE;
        if (stack.is(Items.RAW_IRON)) return OreType.HEMATITE;
        if (stack.is(Items.RAW_GOLD)) return OreType.GOLD_QUARTZ;
        return null;
    }

    static ItemStack vanillaRaw(ItemStack stack, OreType type, Ores.Grade grade) {
        if (grade != Ores.Grade.MEDIUM) {
            stack.set(com.trtr.TRTRComponents.COMPOSITION.get(), com.trtr.component.Composition.of(type.composition(grade)));
        }
        return stack;
    }

    private GeoOres() {}
}
