package com.trtr.power;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.trtr.TRTR;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/** 木工台配方的数据加载（{@code data/<命名空间>/trtr/woodworking/*.json}，格式见 {@link WoodworkingRecipes}）。 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class WoodworkingLoader extends SimpleJsonResourceReloadListener {
    private static final Gson GSON = new Gson();

    private record Ordered(int order, WoodworkingRecipes.Recipe recipe) {}

    public WoodworkingLoader() {
        super(GSON, "trtr/woodworking");
    }

    @SubscribeEvent
    public static void onReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new WoodworkingLoader());
    }

    /** 一条配方；产物不存在（别的模块缺席）返回 null。 */
    public static WoodworkingRecipes.Recipe parse(String id, JsonObject json) {
        Item output = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(GsonHelper.getAsString(json, "output"))).orElse(null);
        if (output == null) return null;
        int count = GsonHelper.getAsInt(json, "count", 1);
        List<WoodworkingRecipes.Input> inputs = new ArrayList<>();
        for (JsonElement element : GsonHelper.getAsJsonArray(json, "inputs")) {
            JsonObject input = element.getAsJsonObject();
            Ingredient ingredient;
            if (input.has("tag")) {
                ingredient = Ingredient.of(TagKey.create(Registries.ITEM, ResourceLocation.parse(GsonHelper.getAsString(input, "tag"))));
            } else {
                Item item = BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(GsonHelper.getAsString(input, "item"))).orElse(null);
                if (item == null) return null;
                ingredient = Ingredient.of(item);
            }
            inputs.add(new WoodworkingRecipes.Input(ingredient, GsonHelper.getAsInt(input, "count", 1)));
        }
        List<String> tools = new ArrayList<>();
        if (json.has("tools")) {
            GsonHelper.getAsJsonArray(json, "tools").forEach(tool -> tools.add(tool.getAsString()));
        } else {
            tools.addAll(WoodworkingRecipes.ALL_TOOLS);
        }
        return new WoodworkingRecipes.Recipe(id, () -> new ItemStack(output, count), List.copyOf(inputs), List.copyOf(tools));
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        List<Ordered> found = new ArrayList<>();
        files.forEach((id, element) -> {
            try {
                JsonObject json = element.getAsJsonObject();
                WoodworkingRecipes.Recipe recipe = parse(id.getPath(), json);
                if (recipe != null) found.add(new Ordered(GsonHelper.getAsInt(json, "order", 1000), recipe));
            } catch (RuntimeException error) {
                LogUtils.getLogger().error("TRTR: bad woodworking recipe {}", id, error);
            }
        });
        found.sort(Comparator.comparingInt(Ordered::order).thenComparing(ordered -> ordered.recipe().id()));
        WoodworkingRecipes.setLoaded(found.stream().map(Ordered::recipe).toList());
        LogUtils.getLogger().info("TRTR: loaded {} woodworking recipes", found.size());
    }
}
