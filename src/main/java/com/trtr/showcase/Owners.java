package com.trtr.showcase;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.Map;

import com.trtr.TRTR;
import com.trtr.module.Module;
import net.minecraft.core.Holder;
import net.minecraft.world.item.BlockItem;
import net.neoforged.fml.ModList;

/**
 * Which content module registered a block or an item: the class whose static field holds the registry entry
 * ({@code @Module} classes and top-level {@code TRTR*} classes also have their collection fields opened), else the
 * package of the entry's own class, else {@code core}. Same rule as the registry dump of the resource check.
 */
final class Owners {
    private static final String ROOT = TRTR.class.getPackageName() + ".";

    static Map<Object, String> scan() {
        Map<Object, String> owners = new IdentityHashMap<>();
        ClassLoader loader = Owners.class.getClassLoader();
        var scan = ModList.get().getModFileById(TRTR.MODID).getFile().getScanResult();
        var marker = org.objectweb.asm.Type.getType(Module.class);
        var moduleClasses = new java.util.HashSet<String>();
        scan.getAnnotations().stream().filter(annotation -> annotation.annotationType().equals(marker))
                .forEach(annotation -> moduleClasses.add(annotation.clazz().getClassName()));
        var names = scan.getClasses().stream().map(data -> data.clazz().getClassName())
                .filter(name -> name.startsWith(ROOT) && !name.contains("$")).sorted().toList();
        for (String name : names) {
            String rest = name.substring(ROOT.length());
            String module = rest.contains(".") ? rest.substring(0, rest.indexOf('.')) : "core";
            if (module.equals("client") || module.equals("compat") || module.equals("check") || module.equals("clientcheck")
                    || module.equals("showcase") || name.contains(".client.") || name.endsWith("Client")
                    || name.endsWith("GameTests") || name.endsWith("Smoke") || name.endsWith("Check")) {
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
                // client-only classes and classes that fail to initialise: fall back to the package rule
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
                // unbound entry
            }
        } else if (value instanceof Map<?, ?> map) {
            for (Object entry : map.values()) collect(entry, module, owners, depth + 1);
        } else if (value instanceof Collection<?> collection) {
            for (Object entry : collection) collect(entry, module, owners, depth + 1);
        } else if (value instanceof Object[] array) {
            for (Object entry : array) collect(entry, module, owners, depth + 1);
        }
    }

    static String moduleOf(Object entry, Map<Object, String> owners) {
        String module = owners.get(entry);
        if (module == null && entry instanceof BlockItem blockItem) module = owners.get(blockItem.getBlock());
        if (module != null) return module;
        Object typed = entry instanceof BlockItem blockItem ? blockItem.getBlock() : entry;
        String name = typed.getClass().getName();
        if (!name.startsWith(ROOT)) name = entry.getClass().getName();
        if (name.startsWith(ROOT)) {
            String rest = name.substring(ROOT.length());
            if (rest.contains(".")) return rest.substring(0, rest.indexOf('.'));
        }
        return "core";
    }

    private Owners() {}
}
