package com.trtr.settler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.trtr.TRTR;
import com.trtr.process.Economy;
import com.trtr.process.SettlerRules;
import com.trtr.process.TradeRules;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * 价值与物品之间的桥（docs/021 四）：把物品换成 {@link Economy} 的字符串 id，加上本地稀缺系数。
 * 同时负责从数据包读原料的种子价值（{@code data/<命名空间>/trtr/economy/*.json}）和行商货物表。
 *
 * <pre>{ "values": { "minecraft:clay_ball": { "0": 0.1 }, "#minecraft:logs": { "0": 0.4, "5": 0.3 } } }</pre>
 * 键是物品 id 或 # 开头的物品标签；里层的键是这个价值开始生效的文明等级。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class Prices {
    private static final Gson GSON = new Gson();

    /** 用坏了的工具当废料卖，值新的这么多。 */
    private static final double SCRAP = 0.2;

    /** 一件物品在某个文明等级下的基准价值；没人知道值多少返回 NaN。 */
    public static double base(ItemStack stack, int civLevel) {
        if (stack.isEmpty() || com.trtr.life.Perishables.spoiledNow(stack)) return Double.NaN; // nobody buys food gone bad
        ensureRecipeRoutes();
        Economy economy = Economy.global();
        if (stack.is(SettlerModule.COIN.get())) return Coins.value(stack, civLevel);
        if (stack.is(net.minecraft.world.item.Items.ENCHANTED_BOOK)) return ScribeBooks.value(stack, civLevel);
        // 用旧的工具，剩多少寿命就值多少；用到头了也还是一块料，算两成。
        if (stack.isDamageableItem() && stack.isDamaged()) {
            ItemStack fresh = stack.copyWithCount(1);
            fresh.setDamageValue(0);
            return base(fresh, civLevel) * (SCRAP + (1 - SCRAP) * (stack.getMaxDamage() - stack.getDamageValue()) / stack.getMaxDamage());
        }
        // 靠成分区分的通用物品（矿块、金属粒、晶体、粉末……）没有自己的价：值多少看里面是什么。
        if (stack.has(com.trtr.TRTRComponents.COMPOSITION.get())
                && (!economy.hasSeed(Store.id(stack)) || DERIVED.contains(Store.id(stack)))) {
            double content = contentValue(stack, civLevel);
            if (Double.isFinite(content)) return content;
        }
        double value = economy.baseValue(Store.id(stack), civLevel);
        if (Double.isFinite(value)) return value;
        for (String tagId : economy.tagIds()) {
            ResourceLocation id = ResourceLocation.tryParse(tagId.substring(1));
            if (id != null && stack.is(TagKey.create(Registries.ITEM, id))) {
                value = economy.baseValue(tagId, civLevel);
                if (Double.isFinite(value)) return value;
            }
        }
        int nutrition = Store.nutrition(stack);
        // Food nobody has priced is worth the rations it replaces.
        if (nutrition > 0) return SettlerRules.rationDays(nutrition) * economy.baseValue(Economy.RATION, civLevel);
        return contentValue(stack, civLevel);
    }

    /**
     * 按成分算的价值：每种物质每 mol 的价（{@link Economy#substanceValue}：自己的种子，或按化学式从元素的种子算）× 含量。
     * 没有成分的物品返回 NaN。矿、渣、合金、盐类这些"同一个物品 id、成分各不相同"的东西靠它定价，
     * 所以品位高的矿值钱，掺了铅的铜不值铜价。
     */
    public static double contentValue(ItemStack stack, int civLevel) {
        com.trtr.chem.Mixture mixture = com.trtr.component.Compositions.of(stack);
        if (mixture == null || mixture.isEmpty()) return Double.NaN;
        Economy economy = Economy.global();
        double total = 0;
        for (com.trtr.chem.Substance substance : mixture.components()) {
            Map<String, Integer> atoms = new java.util.HashMap<>();
            substance.formula().atoms().forEach((element, count) -> atoms.put(element.symbol(), count));
            total += economy.substanceValue(substance.id(), atoms, civLevel) * mixture.amountOf(substance);
        }
        return total > 0 ? total : Double.NaN;
    }

    /** 一个"多选一"的配方原料在价值表里用哪个键：有种子的物品，或者它所属的、有种子的标签；都没有返回 null。 */
    @org.jetbrains.annotations.Nullable
    private static String pricedKey(Economy economy, ItemStack option) {
        String id = Store.id(option);
        if (economy.hasSeed(id)) return id;
        for (String tagId : economy.tagIds()) {
            ResourceLocation tag = ResourceLocation.tryParse(tagId.substring(1));
            if (tag != null && economy.hasSeed(tagId) && option.is(TagKey.create(Registries.ITEM, tag))) return tagId;
        }
        return null;
    }

    private static Object routesFor;

    /**
     * 合成配方就是工艺路线：服务器上每条合成配方（有序、无序）登记成一条路线——产物、各格原料、一点工时。
     * 这样新模块加的任何能在合成格里做出来的东西自动有价，不用再写种子。原料是"多选一"的，取其中已经有种子的那个，
     * 都没有就取第一个。配方表换了（重载数据包）就重建。
     */
    public static void ensureRecipeRoutes() {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return;
        var recipes = server.getRecipeManager();
        java.util.Collection<net.minecraft.world.item.crafting.RecipeHolder<?>> all = recipes.getRecipes();
        Object token = java.util.List.of(recipes, all.size(), seedGeneration);
        if (token.equals(routesFor)) return;
        routesFor = token;
        Economy economy = Economy.global();
        // 先把"按成分定价"的物品（锭、条、板、矿、砖……凡是有默认成分的）在各等级的价值写成种子，
        // 这样拿它们当原料的配方才算得出来。
        DERIVED.clear();
        for (net.minecraft.world.item.Item item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            ItemStack sample = new ItemStack(item);
            String id = Store.id(sample);
            if (economy.hasSeed(id)) continue;
            double last = Double.NaN;
            for (int level = 0; level <= 8; level++) {
                double value = contentValue(sample, level);
                if (!Double.isFinite(value)) break;
                if (level == 0 || Math.abs(value - last) > 1e-12) economy.setSeed(id, level, value);
                last = value;
                DERIVED.add(id);
            }
        }
        int count = 0;
        for (net.minecraft.world.item.crafting.RecipeHolder<?> holder : all) {
            if (!(holder.value() instanceof net.minecraft.world.item.crafting.CraftingRecipe recipe)) continue;
            ItemStack result = recipe.getResultItem(server.registryAccess());
            if (result.isEmpty() || recipe.getIngredients().isEmpty()) continue;
            Map<String, Double> inputs = new java.util.HashMap<>();
            boolean usable = true;
            for (net.minecraft.world.item.crafting.Ingredient ingredient : recipe.getIngredients()) {
                if (ingredient.isEmpty()) continue;
                ItemStack[] options = ingredient.getItems();
                if (options.length == 0) {
                    usable = false;
                    break;
                }
                String chosen = null;
                for (ItemStack option : options) {
                    chosen = pricedKey(economy, option);
                    if (chosen != null) break;
                }
                inputs.merge(chosen != null ? chosen : Store.id(options[0]), 1.0, Double::sum);
            }
            String output = Store.id(result);
            // 自己做自己（修补、染色之类）不是来路；已有种子的原料也不靠配方定价。
            if (!usable || inputs.isEmpty() || inputs.containsKey(output) || economy.hasSeed(output)) continue;
            economy.addRoute(Economy.Route.of("recipe:" + holder.id(), output, result.getCount(), inputs, RECIPE_HOURS, Map.of(), 0));
            count++;
        }
        LogUtils.getLogger().info("TRTR: {} crafting recipes priced as routes", count);
    }

    /** 种子是从默认成分算出来的物品：手里这一件带着自己的成分时，按它自己的成分算。 */
    private static final java.util.Set<String> DERIVED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** 合成一次算这么多工时。 */
    public static final double RECIPE_HOURS = 0.05;
    private static int seedGeneration;

    /** 稀缺系数：聚落仓库里这种物品的存量对近期日均消耗。 */
    public static double scarcity(ServerLevel level, Settlement settlement, ItemStack stack) {
        return Economy.scarcity(settlement.store(level).count(stack.getItem()), settlement.consumption(Store.id(stack)));
    }

    /** 仓库里原有 stock 件，再添 count 件，一共值多少：一件一件往上加，越多越便宜。买一件再卖回去正好不赚不亏。 */
    static double added(ServerLevel level, Settlement settlement, ItemStack stack, int stock, int count) {
        double base = base(stack, Settlements.civLevel(level, settlement));
        if (!Double.isFinite(base) || stack.is(SettlerModule.COIN.get())) return base * count;
        double daily = settlement.consumption(Store.id(stack)), total = 0;
        for (int added = 1; added <= count; added++) total += Economy.scarcity(stock + added, daily);
        return base * total;
    }

    /** 本地价格 = 基准价值 × 稀缺系数：从仓库里买走一件要多少。 */
    public static double local(ServerLevel level, Settlement settlement, ItemStack stack) {
        return base(stack, Settlements.civLevel(level, settlement)) * scarcity(level, settlement, stack);
    }

    @SubscribeEvent
    public static void addReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new SimpleJsonResourceReloadListener(GSON, "trtr/economy") {
            @Override
            protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler) {
                Economy economy = Economy.global();
                economy.clearSeeds();
                int count = 0;
                for (Map.Entry<ResourceLocation, JsonElement> file : files.entrySet()) {
                    try {
                        JsonObject root = GsonHelper.convertToJsonObject(file.getValue(), "economy");
                        // 工艺路线也可以写在数据里：{"id", "output", "count", "inputs": {物品: 数量}, "hours", "fuel": {…}, "min_level"}
                        for (JsonElement element : GsonHelper.getAsJsonArray(root, "routes", new com.google.gson.JsonArray())) {
                            JsonObject route = GsonHelper.convertToJsonObject(element, "route");
                            economy.addRoute(Economy.Route.of("data:" + GsonHelper.getAsString(route, "id"),
                                    GsonHelper.getAsString(route, "output"), GsonHelper.getAsDouble(route, "count", 1),
                                    amounts(GsonHelper.getAsJsonObject(route, "inputs", new JsonObject())),
                                    GsonHelper.getAsDouble(route, "hours", 0),
                                    amounts(GsonHelper.getAsJsonObject(route, "fuel", new JsonObject())),
                                    GsonHelper.getAsInt(route, "min_level", 0)));
                        }
                        JsonObject values = GsonHelper.getAsJsonObject(root, "values", new JsonObject());
                        for (Map.Entry<String, JsonElement> item : values.entrySet()) {
                            for (Map.Entry<String, JsonElement> level : GsonHelper.convertToJsonObject(item.getValue(), item.getKey()).entrySet()) {
                                economy.setSeed(item.getKey(), Integer.parseInt(level.getKey()), level.getValue().getAsDouble());
                                count++;
                            }
                        }
                    } catch (RuntimeException error) {
                        LogUtils.getLogger().error("TRTR: bad economy file {}", file.getKey(), error);
                    }
                }
                seedGeneration++;
                LogUtils.getLogger().info("TRTR: loaded {} value seeds", count);
            }
        });
        event.addListener(new SimpleJsonResourceReloadListener(GSON, "trtr/trader_goods") {
            @Override
            protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler) {
                List<TradeRules.Good> goods = new ArrayList<>();
                List<TradeRules.Good> animals = new ArrayList<>();
                for (Map.Entry<ResourceLocation, JsonElement> file : files.entrySet()) {
                    try {
                        JsonObject root = GsonHelper.convertToJsonObject(file.getValue(), "trader goods");
                        for (JsonElement element : GsonHelper.getAsJsonArray(root, "goods", new com.google.gson.JsonArray())) {
                            goods.add(good(GsonHelper.convertToJsonObject(element, "good"), "item"));
                        }
                        // 牲畜：{"entity", "count", "distance"}，值多少写在价值表的 entity:<id> 里
                        for (JsonElement element : GsonHelper.getAsJsonArray(root, "animals", new com.google.gson.JsonArray())) {
                            animals.add(good(GsonHelper.convertToJsonObject(element, "animal"), "entity"));
                        }
                    } catch (RuntimeException error) {
                        LogUtils.getLogger().error("TRTR: bad trader goods file {}", file.getKey(), error);
                    }
                }
                TraderGoods.setData(goods, animals);
            }
        });
    }

    private static TradeRules.Good good(JsonObject good, String key) {
        return new TradeRules.Good(GsonHelper.getAsString(good, key), GsonHelper.getAsInt(good, "since", 0),
                GsonHelper.getAsInt(good, "count", 1), GsonHelper.getAsDouble(good, "distance", TradeRules.FAR),
                amounts(GsonHelper.getAsJsonObject(good, "contents", new JsonObject())));
    }

    private static Map<String, Double> amounts(JsonObject object) {
        Map<String, Double> amounts = new java.util.HashMap<>();
        object.entrySet().forEach(entry -> amounts.put(entry.getKey(), entry.getValue().getAsDouble()));
        return amounts;
    }

    private Prices() {}
}
