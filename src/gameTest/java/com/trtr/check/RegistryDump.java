package com.trtr.check;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.TreeMap;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.trtr.TRTR;
import com.trtr.module.Module;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.Property;
import net.neoforged.fml.ModList;

/**
 * 把登记表里的实际内容写成 JSON，供 {@code scripts/check_resources.py} 对照资源文件，也供客户端自检分组。
 * 不属于发布的 jar（在 gameTest 源集里）。
 *
 * 模块归属：先看哪个类的静态字段持有这个登记项（{@code @Module} 类和顶层 {@code TRTR*} 类还会展开集合字段），
 * 再看方块或物品自身的类所在的包，都对不上的归入 {@code core}。
 */
public final class RegistryDump {
    public static final String FILE_NAME = "trtr-registry-dump.json";
    private static final String ROOT_PACKAGE = "com.trtr.";

    /** 登记对象 → 模块名（包名的第一段；顶层类为 core）。 */
    public static Map<Object, String> owners() {
        Map<Object, String> owners = new IdentityHashMap<>();
        ClassLoader loader = RegistryDump.class.getClassLoader();
        var scan = ModList.get().getModFileById(TRTR.MODID).getFile().getScanResult();
        var moduleMarker = org.objectweb.asm.Type.getType(Module.class);
        var moduleClasses = new java.util.HashSet<String>();
        scan.getAnnotations().stream().filter(annotation -> annotation.annotationType().equals(moduleMarker))
                .forEach(annotation -> moduleClasses.add(annotation.clazz().getClassName()));
        var names = scan.getClasses().stream().map(data -> data.clazz().getClassName())
                .filter(name -> name.startsWith(ROOT_PACKAGE) && !name.contains("$")).sorted().toList();
        for (String name : names) {
            String rest = name.substring(ROOT_PACKAGE.length());
            String module = rest.contains(".") ? rest.substring(0, rest.indexOf('.')) : "core";
            if (module.equals("client") || module.equals("compat") || module.equals("check") || module.equals("clientcheck")
                    || name.contains(".client.") || name.endsWith("Client") || name.endsWith("GameTests")) {
                continue;
            }
            boolean deep = moduleClasses.contains(name) || !rest.contains(".");
            try {
                Class<?> type = Class.forName(name, false, loader);
                for (Field field : type.getDeclaredFields()) {
                    if (!Modifier.isStatic(field.getModifiers())) continue;
                    boolean holder = Holder.class.isAssignableFrom(field.getType());
                    boolean container = deep && (Map.class.isAssignableFrom(field.getType())
                            || Collection.class.isAssignableFrom(field.getType()) || field.getType().isArray());
                    if (!holder && !container) continue;
                    field.setAccessible(true);
                    collect(field.get(null), module, owners, 0);
                }
            } catch (Throwable ignored) {
                // 仅客户端的类、初始化失败的类：跳过，归属退回按包名判断。
            }
        }
        return owners;
    }

    private static void collect(Object value, String module, Map<Object, String> owners, int depth) {
        if (value == null || depth > 3) return;
        if (value instanceof Holder<?> holder) {
            try {
                if (holder.isBound()) owners.putIfAbsent(holder.value(), module);
            } catch (RuntimeException ignored) {
                // 未绑定的登记项
            }
        } else if (value instanceof Map<?, ?> map) {
            for (Object entry : map.values()) collect(entry, module, owners, depth + 1);
        } else if (value instanceof Collection<?> collection) {
            for (Object entry : collection) collect(entry, module, owners, depth + 1);
        } else if (value instanceof Object[] array) {
            for (Object entry : array) collect(entry, module, owners, depth + 1);
        }
    }

    public static String moduleOf(Object entry, Map<Object, String> owners) {
        String module = owners.get(entry);
        if (module == null && entry instanceof BlockItem blockItem) module = owners.get(blockItem.getBlock());
        if (module != null) return module;
        Object typed = entry instanceof BlockItem blockItem ? blockItem.getBlock() : entry;
        String name = typed.getClass().getName();
        if (!name.startsWith(ROOT_PACKAGE)) name = entry.getClass().getName();
        if (name.startsWith(ROOT_PACKAGE)) {
            String rest = name.substring(ROOT_PACKAGE.length());
            if (rest.contains(".")) return rest.substring(0, rest.indexOf('.'));
        }
        return "core";
    }

    public static JsonObject build(MinecraftServer server) {
        Map<Object, String> owners = owners();
        JsonObject root = new JsonObject();

        JsonObject blocks = new JsonObject();
        for (var entry : sorted(BuiltInRegistries.BLOCK).entrySet()) {
            if (!entry.getKey().getNamespace().equals(TRTR.MODID)) continue;
            Block block = entry.getValue();
            JsonObject json = new JsonObject();
            json.addProperty("module", moduleOf(block, owners));
            json.addProperty("description_id", block.getDescriptionId());
            json.addProperty("render_shape", block.defaultBlockState().getRenderShape().name());
            json.addProperty("loot_table", block.getLootTable().location().toString());
            json.addProperty("has_item", block.asItem() != net.minecraft.world.item.Items.AIR);
            JsonObject properties = new JsonObject();
            for (Property<?> property : block.getStateDefinition().getProperties()) {
                properties.add(property.getName(), values(property));
            }
            json.add("properties", properties);
            blocks.add(entry.getKey().toString(), json);
        }
        root.add("blocks", blocks);

        JsonObject items = new JsonObject();
        for (var entry : sorted(BuiltInRegistries.ITEM).entrySet()) {
            if (!entry.getKey().getNamespace().equals(TRTR.MODID)) continue;
            Item item = entry.getValue();
            JsonObject json = new JsonObject();
            json.addProperty("module", moduleOf(item, owners));
            json.addProperty("description_id", item.getDescriptionId());
            json.addProperty("block_item", item instanceof BlockItem);
            items.add(entry.getKey().toString(), json);
        }
        root.add("items", items);

        JsonObject entities = new JsonObject();
        for (var entry : sorted(BuiltInRegistries.ENTITY_TYPE).entrySet()) {
            if (!entry.getKey().getNamespace().equals(TRTR.MODID)) continue;
            JsonObject json = new JsonObject();
            json.addProperty("description_id", entry.getValue().getDescriptionId());
            entities.add(entry.getKey().toString(), json);
        }
        root.add("entities", entities);

        root.add("all_items", ids(BuiltInRegistries.ITEM));
        root.add("all_blocks", ids(BuiltInRegistries.BLOCK));
        root.add("all_entities", ids(BuiltInRegistries.ENTITY_TYPE));
        root.add("all_fluids", ids(BuiltInRegistries.FLUID));
        root.add("recipe_serializers", ids(BuiltInRegistries.RECIPE_SERIALIZER));
        root.add("menus", ids(BuiltInRegistries.MENU));
        root.add("item_tags", tags(BuiltInRegistries.ITEM));
        root.add("block_tags", tags(BuiltInRegistries.BLOCK));
        root.add("entity_tags", tags(BuiltInRegistries.ENTITY_TYPE));
        root.add("fluid_tags", tags(BuiltInRegistries.FLUID));
        if (server != null) {
            JsonArray recipes = new JsonArray();
            server.getRecipeManager().getRecipes().stream().map(holder -> holder.id().toString()).sorted().forEach(recipes::add);
            root.add("recipes", recipes);
            JsonArray advancements = new JsonArray();
            server.getAdvancements().getAllAdvancements().stream().map(holder -> holder.id().toString()).sorted()
                    .forEach(advancements::add);
            root.add("advancements", advancements);
            JsonArray lootTables = new JsonArray();
            server.reloadableRegistries().getKeys(Registries.LOOT_TABLE).stream().map(ResourceLocation::toString).sorted()
                    .forEach(lootTables::add);
            root.add("loot_tables", lootTables);
        }
        return root;
    }

    public static Path write(MinecraftServer server, Path directory) throws IOException {
        Path target = directory.resolve(FILE_NAME);
        Files.createDirectories(directory);
        Files.writeString(target, new GsonBuilder().setPrettyPrinting().create().toJson(build(server)), StandardCharsets.UTF_8);
        return target;
    }

    private static <T extends Comparable<T>> JsonArray values(Property<T> property) {
        JsonArray array = new JsonArray();
        for (T value : property.getPossibleValues()) array.add(property.getName(value));
        return array;
    }

    private static <T> Map<ResourceLocation, T> sorted(Registry<T> registry) {
        Map<ResourceLocation, T> map = new TreeMap<>();
        for (var entry : registry.entrySet()) map.put(entry.getKey().location(), entry.getValue());
        return map;
    }

    private static JsonArray ids(Registry<?> registry) {
        JsonArray array = new JsonArray();
        registry.keySet().stream().map(ResourceLocation::toString).sorted().forEach(array::add);
        return array;
    }

    private static JsonArray tags(Registry<?> registry) {
        JsonArray array = new JsonArray();
        registry.getTagNames().map(tag -> tag.location().toString()).sorted().forEach(array::add);
        return array;
    }

    private RegistryDump() {}
}
