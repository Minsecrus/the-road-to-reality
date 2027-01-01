package com.trtr.settler;

import java.util.ArrayList;
import java.util.List;

import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.HouseholdRules;
import com.trtr.process.HouseholdRules.Need;
import com.trtr.process.IronworksFuels;
import com.trtr.process.TownLedger.Use;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 一件东西在过日子里顶什么用，顶多少（{@link HouseholdRules.Need}）。自家居民从仓库里用的、邻镇肯买的，都问这里。
 * 分量按价值计：贵一倍的衣服耐穿一倍。吃的按顶几份口粮，烧的按热值，多贵的饭也只管一顿饱。
 */
public final class Uses {
    private static final TagKey<Item> GRAIN = tag("grain");
    private static final TagKey<Item> METAL = tag("settler/market/metal");
    /** 一份口粮是一个面包，三捆麦子。 */
    private static final double RATIONS_PER_GRAIN = 1.0 / 3;

    static TagKey<Item> tag(String path) {
        return TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(TRTR.MODID, path));
    }

    /** 这一项用度用哪些东西；口粮和柴火不看标签，返回 null。 */
    static TagKey<Item> goods(Need need) {
        return switch (need) {
            case SALT -> SettlerModule.SALT;
            case CLOTHING -> SettlerModule.CLOTHING;
            case POTTERY -> SettlerModule.POTTERY;
            case LIGHT, REPAIR, MEDICINE, TOOLS -> tag("settler/market/" + need.key());
            case FOOD, WARMTH -> null;
        };
    }

    /** 一项用度拿什么东西折算，合同上也写它。 */
    static String sample(Need need) {
        return switch (need) {
            case FOOD -> "minecraft:wheat";
            case WARMTH -> "trtr:firewood";
            case TOOLS -> "minecraft:copper_ingot";
            case SALT -> "trtr:salt";
            case LIGHT -> "trtr:tallow_candle";
            case CLOTHING -> "trtr:cloth";
            case POTTERY -> "trtr:jar";
            case REPAIR -> "minecraft:oak_planks";
            case MEDICINE -> "trtr:alum";
        };
    }

    /** 一个人一天在这一项上用掉多少价值的东西。口粮是 1，工具跟着干的活走，不在这里。 */
    static double perPersonDay(Need need, double outdoorK, int civ) {
        if (need == Need.FOOD) return 1;
        if (need == Need.TOOLS) return 0;
        if (need == Need.WARMTH) return HouseholdRules.warmthMegajoules(outdoorK) * perMegajoule(civ);
        double value = Prices.base(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(sample(need)))), civ);
        return Double.isFinite(value) ? need.units() * value : 0;
    }

    /** 一兆焦的火值多少：按木柴。 */
    private static double perMegajoule(int civ) {
        return Prices.base(new ItemStack(TRTRItems.FIREWOOD.get()), civ) / (IronworksFuels.FIREWOOD_JOULES / 1e6);
    }

    /** 一件东西烧出多少兆焦；不是拿来烧的返回 0。 */
    private static double megajoules(ItemStack stack) {
        if (stack.is(ItemTags.LOGS_THAT_BURN)) {
            return com.trtr.interaction.SurvivalInteractions.FIREWOOD_PER_LOG * IronworksFuels.FIREWOOD_JOULES / 1e6;
        }
        FurnaceFuel fuel = FurnaceBlockEntity.fuelOf(stack);
        return fuel == null ? 0 : IronworksFuels.joules(fuel) / 1e6;
    }

    /** 顶几份口粮：熟食按饱食度，粮食按磨面蒸馍。吃了会害人的不算吃的。 */
    private static double rations(ItemStack stack) {
        if (stack.is(GRAIN)) return RATIONS_PER_GRAIN;
        FoodProperties food = stack.get(DataComponents.FOOD);
        return food == null || food.effects().stream().anyMatch(effect -> effect.effect().getEffect().value().getCategory() == MobEffectCategory.HARMFUL)
                ? 0 : com.trtr.process.SettlerRules.rationDays(food.nutrition());
    }

    /** 这件东西顶得上的各项用度。 */
    static List<Use> of(ItemStack stack, int civ) {
        List<Use> uses = new ArrayList<>();
        double rations = rations(stack);
        if (rations > 0) uses.add(new Use(Need.FOOD, rations));
        double heat = megajoules(stack);
        if (heat > 0) uses.add(new Use(Need.WARMTH, heat * perMegajoule(civ)));
        double value = Prices.base(stack, civ);
        if (!(value > 0) || !Double.isFinite(value)) return uses;
        for (Need need : Need.values()) {
            TagKey<Item> goods = goods(need);
            // Their smith makes tools out of a bar as well as anybody.
            if (goods != null && (stack.is(goods) || need == Need.TOOLS && stack.is(METAL))) uses.add(new Use(need, value));
        }
        return uses;
    }

    /** 在 need 这一项上顶多少；顶不上是 0。 */
    static double worth(ItemStack stack, Need need, int civ) {
        TagKey<Item> goods = goods(need);
        if (stack.isEmpty() || goods != null && !stack.is(goods) && !(need == Need.TOOLS && stack.is(METAL))) return 0;
        return of(stack, civ).stream().filter(use -> use.need() == need).mapToDouble(Use::worth).findFirst().orElse(0);
    }

    private Uses() {}
}
