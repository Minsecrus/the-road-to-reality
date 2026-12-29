package com.trtr.life;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

import com.trtr.process.Freshness;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/** 哪些食物会坏、按哪种保质期算（docs/020：只对肉、鱼、奶制品生效，谷物和干货不坏）。 */
public final class Perishables {
    private record Entry(Supplier<? extends Item> item, Freshness.Kind kind) {}

    private static final List<Entry> ENTRIES = new CopyOnWriteArrayList<>();
    private static volatile Map<Item, Freshness.Kind> resolved;

    /** 扩展点：别的模块登记自己的易腐食物。 */
    public static void register(Supplier<? extends Item> item, Freshness.Kind kind) {
        ENTRIES.add(new Entry(item, kind));
        resolved = null;
    }

    static void bootstrap() {
        for (Item raw : List.of(Items.BEEF, Items.PORKCHOP, Items.MUTTON, Items.CHICKEN, Items.RABBIT, Items.COD,
                Items.SALMON, Items.TROPICAL_FISH, Items.MILK_BUCKET)) {
            register(() -> raw, Freshness.Kind.FRESH);
        }
        for (Item cooked : List.of(Items.COOKED_BEEF, Items.COOKED_PORKCHOP, Items.COOKED_MUTTON, Items.COOKED_CHICKEN,
                Items.COOKED_RABBIT, Items.COOKED_COD, Items.COOKED_SALMON, Items.RABBIT_STEW)) {
            register(() -> cooked, Freshness.Kind.COOKED);
        }
        register(LifeModule.STEW, Freshness.Kind.COOKED);
        register(LifeModule.DRIED_MEAT, Freshness.Kind.DRIED);
        register(LifeModule.SMOKED_MEAT, Freshness.Kind.SMOKED);
        register(LifeModule.SALTED_MEAT, Freshness.Kind.SALTED);
    }

    /** 保质期类别；不会坏的返回 null。 */
    public static Freshness.Kind kind(ItemStack stack) {
        Map<Item, Freshness.Kind> map = resolved;
        if (map == null) {
            map = new IdentityHashMap<>();
            for (Entry entry : ENTRIES) map.put(entry.item().get(), entry.kind());
            resolved = map;
        }
        return stack.isEmpty() ? null : map.get(stack.getItem());
    }

    public static long today(Level level) {
        return Freshness.day(level.getDayTime());
    }

    public static long madeDay(ItemStack stack) {
        return stack.getOrDefault(LifeModule.MADE_DAY.get(), Freshness.UNSTAMPED);
    }

    /** 给还没有制作日的易腐食物记上今天。返回是否改动了物品。 */
    public static boolean stamp(ItemStack stack, Level level) {
        if (kind(stack) == null || stack.has(LifeModule.MADE_DAY.get())) {
            return false;
        }
        stack.set(LifeModule.MADE_DAY.get(), today(level));
        return true;
    }

    public static boolean enabled(Level level) {
        return level.getGameRules().getBoolean(LifeModule.RULE_FOOD_SPOILAGE);
    }

    public static boolean spoiled(ItemStack stack, Level level) {
        Freshness.Kind kind = kind(stack);
        return kind != null && enabled(level) && Freshness.spoiled(kind, madeDay(stack), today(level));
    }

    private Perishables() {}
}
