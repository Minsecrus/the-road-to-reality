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

    /** 一件物品在某个文明等级下的基准价值；没人知道值多少返回 NaN。 */
    public static double base(ItemStack stack, int civLevel) {
        if (stack.isEmpty()) return Double.NaN;
        Economy economy = Economy.global();
        double value = economy.baseValue(Store.id(stack), civLevel);
        if (Double.isFinite(value)) return value;
        if (stack.is(SettlerModule.COIN.get())) return Coins.value(stack, civLevel);
        for (String tagId : economy.tagIds()) {
            ResourceLocation id = ResourceLocation.tryParse(tagId.substring(1));
            if (id != null && stack.is(TagKey.create(Registries.ITEM, id))) {
                value = economy.baseValue(tagId, civLevel);
                if (Double.isFinite(value)) return value;
            }
        }
        int nutrition = Store.nutrition(stack);
        // Food nobody has priced is worth the rations it replaces.
        return nutrition > 0 ? SettlerRules.rationDays(nutrition) * economy.baseValue(Economy.RATION, civLevel) : Double.NaN;
    }

    /** 稀缺系数：聚落仓库里这种物品的存量对近期日均消耗。 */
    public static double scarcity(ServerLevel level, Settlement settlement, ItemStack stack) {
        return Economy.scarcity(Store.count(level, settlement, stack.getItem()), settlement.consumption(Store.id(stack)));
    }

    /** 本地价格 = 基准价值 × 稀缺系数。 */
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
                        JsonObject values = GsonHelper.getAsJsonObject(GsonHelper.convertToJsonObject(file.getValue(), "economy"), "values");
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
                LogUtils.getLogger().info("TRTR: loaded {} value seeds", count);
            }
        });
        event.addListener(new SimpleJsonResourceReloadListener(GSON, "trtr/trader_goods") {
            @Override
            protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler) {
                List<TradeRules.Good> goods = new ArrayList<>();
                for (Map.Entry<ResourceLocation, JsonElement> file : files.entrySet()) {
                    try {
                        JsonObject root = GsonHelper.convertToJsonObject(file.getValue(), "trader goods");
                        for (JsonElement element : GsonHelper.getAsJsonArray(root, "goods")) {
                            JsonObject good = GsonHelper.convertToJsonObject(element, "good");
                            goods.add(new TradeRules.Good(GsonHelper.getAsString(good, "item"),
                                    GsonHelper.getAsInt(good, "min_level", 0), GsonHelper.getAsInt(good, "count", 1),
                                    GsonHelper.getAsDouble(good, "freight", TradeRules.DEFAULT_FREIGHT)));
                        }
                    } catch (RuntimeException error) {
                        LogUtils.getLogger().error("TRTR: bad trader goods file {}", file.getKey(), error);
                    }
                }
                TraderGoods.setData(goods);
            }
        });
    }

    private Prices() {}
}
