package com.trtr.module;

import java.util.List;

import com.mojang.logging.LogUtils;
import com.trtr.TRTR;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import org.objectweb.asm.Type;

/** 扫描并初始化全部 {@link Module}。必须在注册事件之前调用，即模组构造函数里。 */
public final class Modules {
    public static void initAll(IEventBus modBus) {
        Type marker = Type.getType(Module.class);
        List<String> names = ModList.get().getModFileById(TRTR.MODID).getFile().getScanResult().getAnnotations().stream()
                .filter(annotation -> annotation.annotationType().equals(marker))
                .map(annotation -> annotation.clazz().getClassName())
                .distinct().sorted().toList();
        for (String name : names) {
            try {
                Class.forName(name, true, Modules.class.getClassLoader()).getMethod("init", IEventBus.class).invoke(null, modBus);
            } catch (ReflectiveOperationException error) {
                throw new IllegalStateException("TRTR module failed to initialise: " + name, error);
            }
        }
        LogUtils.getLogger().info("TRTR: initialised {} content modules {}", names.size(), names);
    }

    private Modules() {}
}
