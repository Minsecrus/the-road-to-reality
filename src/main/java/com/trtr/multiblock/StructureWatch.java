package com.trtr.multiblock;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import com.trtr.TRTR;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * 结构失效监听（docs/023）：方块更新落在某个核心的包围盒里，就把它的扫描缓存标脏，下次步进时重扫。
 * 核心在第一次扫描时登记，移除时注销；全部用弱引用，卸载的区块不会被留住。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class StructureWatch {
    private static final Map<Level, Set<MultiblockCoreBlockEntity>> CORES = new WeakHashMap<>();

    static void track(MultiblockCoreBlockEntity core) {
        Level level = core.getLevel();
        if (level != null && !level.isClientSide()) {
            CORES.computeIfAbsent(level, key -> Collections.newSetFromMap(new WeakHashMap<>())).add(core);
        }
    }

    static void untrack(MultiblockCoreBlockEntity core) {
        Level level = core.getLevel();
        Set<MultiblockCoreBlockEntity> cores = level == null ? null : CORES.get(level);
        if (cores != null) {
            cores.remove(core);
        }
    }

    /** 通知该位置的方块变了。事件之外也可以直接调用（例如用标志位 2 放置方块、不发邻居更新的代码）。 */
    public static void blockChanged(LevelAccessor level, BlockPos pos) {
        Set<MultiblockCoreBlockEntity> cores = level instanceof Level world ? CORES.get(world) : null;
        if (cores == null || cores.isEmpty()) {
            return;
        }
        for (MultiblockCoreBlockEntity core : cores) {
            if (core.watches(pos)) {
                core.markStructureDirty();
            }
        }
    }

    @SubscribeEvent
    public static void onNeighborNotify(BlockEvent.NeighborNotifyEvent event) {
        blockChanged(event.getLevel(), event.getPos());
    }

    private StructureWatch() {}
}
