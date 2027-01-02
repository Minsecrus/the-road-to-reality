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

    /** 此刻已经坏了。给手里没有世界的地方用（合成原料）；客户端一律当作没坏。 */
    public static boolean spoiledNow(ItemStack stack) {
        Long today = today();
        return today != null && foodSpoils() && spoiledOn(stack, today);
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

    private static Map<Item, Freshness.Kind> table() {
        Map<Item, Freshness.Kind> map = resolved;
        if (map == null) {
            map = new IdentityHashMap<>();
            for (Entry entry : ENTRIES) map.put(entry.item().get(), entry.kind());
            resolved = map;
        }
        return map;
    }

    /** 保质期类别；不会坏的返回 null。干粮、面粉平时不坏，泡了洪水（记上制作日）以后三天发霉。 */
    public static Freshness.Kind kind(ItemStack stack) {
        if (stack.isEmpty()) return null;
        Freshness.Kind kind = table().get(stack.getItem());
        if (kind == null) return dryStore(stack) && stack.has(LifeModule.MADE_DAY.get()) ? Freshness.Kind.FRESH : null;
        com.trtr.process.Fusing.Fit glaze = kind == Freshness.Kind.POTTED ? com.trtr.clay.Glazing.fit(stack) : null;
        return glaze == null || glaze == com.trtr.process.Fusing.Fit.SOUND ? kind : Freshness.Kind.POTTED_LEAKY;
    }

    /** 平时能放很久、唯独怕受潮的粮食和干货。 */
    public static boolean dryStore(ItemStack stack) {
        return stack.is(LifeGaps.GRAIN) || stack.is(LifeModule.FLOUR.get()) || stack.is(Items.BREAD);
    }

    /** 这只箱子、货架此刻泡在漫岸的洪水里。 */
    public static boolean flooded(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos) {
        return com.trtr.water.Waters.flooded(level, pos);
    }

    /**
     * 泡了水：干草直接发霉；干粮、面粉、面包受潮，三天里不吃不晒就坏；敞着的易腐品泡了脏水立刻变坏
     * （封得严实的釉陶罐、罐头水进不去，不算）。返回换下来的物品；没动返回原栈。
     */
    public static ItemStack soak(net.minecraft.server.level.ServerLevel level, ItemStack stack) {
        if (stack.isEmpty()) return stack;
        if (stack.is(Items.HAY_BLOCK)) return new ItemStack(LifeModule.MOULDY_HAY_ITEM.get(), stack.getCount());
        long today = today(level);
        if (dryStore(stack)) {
            if (!stack.has(LifeModule.MADE_DAY.get())) stack.set(LifeModule.MADE_DAY.get(), today);
            return stack;
        }
        Freshness.Kind kind = kind(stack);
        if (kind == null || kind == Freshness.Kind.POTTED) return stack; // sound glazed crock keeps floodwater out
        long spoiled = today - kind.shelfLifeDays() - 1;
        if (!stack.has(LifeModule.MADE_DAY.get()) || madeDay(stack) > spoiled) stack.set(LifeModule.MADE_DAY.get(), spoiled);
        return stack;
    }

    /** 全部会坏的食物。 */
    static Item[] items() {
        return table().keySet().toArray(Item[]::new);
    }

    public static long today(Level level) {
        return Freshness.day(level.getDayTime());
    }

    public static long madeDay(ItemStack stack) {
        return stack.getOrDefault(LifeModule.MADE_DAY.get(), Freshness.UNSTAMPED);
    }

    /** 服务端此刻是哪一天；配方算成品时手里没有世界，问它。没有服务端（客户端翻配方）时返回 null。 */
    private static Long today() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : today(server.overworld());
    }

    /** 拿坏了的料去做罐头、蛋糕这类不记日子的东西：坏在里面看不出来，所以干脆做不成。 */
    public static boolean ruins(ItemStack product, Iterable<ItemStack> from, Level level) {
        if (kind(product) != null || !product.has(net.minecraft.core.component.DataComponents.FOOD)) return false;
        for (ItemStack stack : from) if (spoiled(stack, level)) return true;
        return false;
    }

    /** 刚做好的东西：制作日是今天；下锅的料里有坏了的，做出来也是坏的。会坏的成品都从这里出来。 */
    public static ItemStack made(ItemStack product, Iterable<ItemStack> from) {
        Long today = today();
        if (today == null || product.isEmpty()) return product;
        boolean rotten = false;
        for (ItemStack stack : from) rotten |= spoiledOn(stack, today);
        Freshness.Kind kind = kind(product);
        if (kind != null) product.set(LifeModule.MADE_DAY.get(), Freshness.madeFrom(kind, rotten && foodSpoils(), today));
        return product;
    }

    private static boolean foodSpoils() {
        return enabled(net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer().overworld());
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
        return enabled(level) && spoiledOn(stack, today(level));
    }

    /** 到 day 那天坏了没有，不看游戏规则。 */
    public static boolean spoiledOn(ItemStack stack, long day) {
        Freshness.Kind kind = kind(stack);
        return kind != null && Freshness.spoiled(kind, madeDay(stack), day);
    }

    /** 从 day 那天算还能放几天；不会坏的排在最后。 */
    public static long daysLeft(ItemStack stack, long day) {
        Freshness.Kind kind = kind(stack);
        return kind == null ? Long.MAX_VALUE : Freshness.daysLeft(kind, madeDay(stack), day);
    }

    /** 离坏还有几成，1 刚做好，0 到头了；不会坏的是 1。外观按它分档。 */
    public static double freshness(ItemStack stack, Level level) {
        Freshness.Kind kind = kind(stack);
        if (kind == null || !enabled(level)) return 1;
        return Freshness.spoiled(kind, madeDay(stack), today(level)) ? 0
                : Math.max(1, Freshness.daysLeft(kind, madeDay(stack), today(level))) / (double) kind.shelfLifeDays();
    }

    private Perishables() {}
}
