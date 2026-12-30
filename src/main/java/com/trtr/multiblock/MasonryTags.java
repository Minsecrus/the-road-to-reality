package com.trtr.multiblock;

import com.trtr.TRTR;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * 壁材属性来自方块标签（docs/023、025），其他模组的方块加进标签即可接入：
 * trtr:refractory/tier_1..5（耐温）、trtr:lining/acidic、trtr:lining/basic、trtr:mortar_bonded、
 * trtr:furnace_opening（壁上的开口部件）、trtr:furnace_interior（除空气外可算内膛的方块，如火）。
 */
public final class MasonryTags {
    public static final TagKey<Block> LINING_ACIDIC = tag("lining/acidic");
    public static final TagKey<Block> LINING_BASIC = tag("lining/basic");
    public static final TagKey<Block> MORTAR_BONDED = tag("mortar_bonded");
    public static final TagKey<Block> OPENING = tag("furnace_opening");
    public static final TagKey<Block> INTERIOR = tag("furnace_interior");
    /** 砂浆未硬化的方块带这个属性且为 false 时不算砂浆砌筑。 */
    public static final BooleanProperty CURED = BooleanProperty.create("cured");

    private static final TagKey<Block>[] TIERS = tiers();

    @SuppressWarnings("unchecked")
    private static TagKey<Block>[] tiers() {
        RefractoryTier[] values = RefractoryTier.values();
        TagKey<Block>[] tags = new TagKey[values.length];
        for (RefractoryTier tier : values) {
            tags[tier.ordinal()] = tag(tier.tagPath());
        }
        return tags;
    }

    public static TagKey<Block> tag(String path) {
        return TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, path));
    }

    public static TagKey<Block> tier(RefractoryTier tier) {
        return TIERS[tier.ordinal()];
    }

    /** 方块的最高耐温等级；没有等级返回 null。 */
    public static RefractoryTier tierOf(BlockState state) {
        RefractoryTier[] values = RefractoryTier.values();
        for (int index = values.length - 1; index >= 0; index--) {
            if (state.is(TIERS[index])) {
                return values[index];
            }
        }
        return null;
    }

    public static Cell cellOf(BlockState state) {
        if (state.isAir() || state.is(INTERIOR)) {
            return Cell.OPEN;
        }
        if (state.is(OPENING)) {
            return Cell.OPENING;
        }
        if (state.getBlock() instanceof com.trtr.furnacegear.DamperBlock) {
            return Cell.CORE; // 砖框里的闸板：是壁，不是漏风的口，也不拉低壁材等级
        }
        if (state.getBlock() instanceof net.minecraft.world.level.block.HopperBlock) {
            return Cell.HOPPER;
        }
        RefractoryTier tier = tierOf(state);
        if (tier == null) {
            return Cell.SOLID;
        }
        Cell.Lining lining = state.is(LINING_BASIC) ? Cell.Lining.BASIC
                : state.is(LINING_ACIDIC) ? Cell.Lining.ACIDIC : Cell.Lining.NEUTRAL;
        boolean mortared = state.is(MORTAR_BONDED) && (!state.hasProperty(CURED) || state.getValue(CURED));
        return Cell.wall(tier, lining, mortared);
    }

    private MasonryTags() {}
}
