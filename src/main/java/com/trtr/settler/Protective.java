package com.trtr.settler;

import com.trtr.life.LifeItems;
import com.trtr.process.ProtectionRules.Gear;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 一件物品算哪种防护（docs/020 防护）。和 {@code life.Protection} 对玩家的判断相同：生活模块的防护物品，
 * 或者别的模组放进 {@code trtr:protective/<apron|gloves|mask>} 标签里的。那边只收 {@code Player}，居民用这里的。
 */
public final class Protective {
    private static final TagKey<Item> APRON = tag("protective/apron");
    private static final TagKey<Item> GLOVES = tag("protective/gloves");
    private static final TagKey<Item> MASK = tag("protective/mask");

    @Nullable
    public static Gear gearOf(ItemStack stack) {
        if (stack.isEmpty()) return null;
        if (stack.getItem() instanceof LifeItems.GearItem gear) return gear.gear();
        if (stack.is(APRON)) return Gear.APRON;
        if (stack.is(GLOVES)) return Gear.GLOVES;
        if (stack.is(MASK)) return Gear.MASK;
        return null;
    }

    private static TagKey<Item> tag(String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("trtr", path));
    }

    private Protective() {}
}
