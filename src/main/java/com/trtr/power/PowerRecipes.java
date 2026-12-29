package com.trtr.power;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;
import com.trtr.TRTRItems;
import com.trtr.component.Compositions;
import com.trtr.item.HammerItem;
import com.trtr.process.MechanicalPower;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 捣矿机、磨盘、锯各自能加工什么。规则是"一件输入 → 一叠输出"，返回空表示不加工。
 * 扩展点：别的模块用 registerStamping / registerMilling / registerSawing 追加规则，先登记的优先。
 */
public final class PowerRecipes {
    private static final List<Function<ItemStack, ItemStack>> STAMPING = new CopyOnWriteArrayList<>();
    private static final List<Function<ItemStack, ItemStack>> MILLING = new CopyOnWriteArrayList<>();
    private static final List<Function<ItemStack, ItemStack>> SAWING = new CopyOnWriteArrayList<>();
    private static final String[] LOG_SUFFIXES = {"_log", "_wood", "_stem", "_hyphae"};

    public static void registerStamping(Function<ItemStack, ItemStack> rule) {
        STAMPING.add(rule);
    }

    public static void registerMilling(Function<ItemStack, ItemStack> rule) {
        MILLING.add(rule);
    }

    public static void registerSawing(Function<ItemStack, ItemStack> rule) {
        SAWING.add(rule);
    }

    private static ItemStack first(List<Function<ItemStack, ItemStack>> rules, ItemStack input) {
        for (Function<ItemStack, ItemStack> rule : rules) {
            ItemStack result = rule.apply(input);
            if (result != null && !result.isEmpty()) return result;
        }
        return ItemStack.EMPTY;
    }

    /** 碎矿：与石锤同一条规则，矿块的成分原样带到碎矿上。 */
    public static ItemStack crush(ItemStack input) {
        ItemStack crushed = HammerItem.isOreChunk(input) ? Compositions.with(TRTRItems.CRUSHED_ORE.get(), Compositions.of(input))
                : ItemStack.EMPTY;
        for (java.util.function.UnaryOperator<ItemStack> finisher : CRUSH_FINISHERS) {
            if (!crushed.isEmpty()) crushed = finisher.apply(crushed);
        }
        return crushed;
    }

    private static final List<java.util.function.UnaryOperator<ItemStack>> CRUSH_FINISHERS = new CopyOnWriteArrayList<>();

    /** 扩展点：水力锻锤和捣矿机碎出的料出机前再过一遍（选矿模块据此标上粒度）。成分不得改动。 */
    public static void registerCrushFinisher(java.util.function.UnaryOperator<ItemStack> finisher) {
        CRUSH_FINISHERS.add(finisher);
    }

    public static ItemStack stamp(ItemStack input) {
        ItemStack result = first(STAMPING, input);
        return result.isEmpty() ? crush(input) : result;
    }

    /** 磨：骨头出 4 份骨粉（手工 3 份），砾石磨成砂。谷物成粉由农业模块登记。 */
    public static ItemStack mill(ItemStack input) {
        ItemStack result = first(MILLING, input);
        if (!result.isEmpty()) return result;
        if (input.is(Items.BONE)) return new ItemStack(Items.BONE_MEAL, 4);
        if (input.is(Items.GRAVEL)) return new ItemStack(Items.SAND);
        return ItemStack.EMPTY;
    }

    /** 锯：一根原木出 6 块同种木板（手工 4 块）。按物品名对应：xxx_log → xxx_planks。 */
    public static ItemStack saw(ItemStack input) {
        ItemStack result = first(SAWING, input);
        if (!result.isEmpty()) return result;
        Item planks = planksOf(input);
        return planks == null ? ItemStack.EMPTY : new ItemStack(planks, MechanicalPower.SAW_PLANKS);
    }

    public static Item planksOf(ItemStack log) {
        if (!log.is(ItemTags.LOGS)) return null;
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(log.getItem());
        String path = id.getPath().startsWith("stripped_") ? id.getPath().substring("stripped_".length()) : id.getPath();
        for (String suffix : LOG_SUFFIXES) {
            if (path.endsWith(suffix)) {
                ResourceLocation planks = ResourceLocation.fromNamespaceAndPath(id.getNamespace(),
                        path.substring(0, path.length() - suffix.length()) + "_planks");
                return BuiltInRegistries.ITEM.getOptional(planks).orElse(null);
            }
        }
        return null;
    }

    private PowerRecipes() {}
}
