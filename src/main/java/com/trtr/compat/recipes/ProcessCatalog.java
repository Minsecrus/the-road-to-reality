package com.trtr.compat.recipes;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.trtr.knowledge.Notebook;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 全部工艺条目的入口。JEI、EMI 插件各调一次 {@link #build}，再用 {@link #visible} 按玩家的知识筛掉
 * 还没记进笔记本的反应。不引用任何查看器或客户端的类。
 */
public final class ProcessCatalog {
    public static List<ProcessEntry> build(RecipeManager recipes, HolderLookup.Provider registries) {
        List<ProcessEntry> entries = new ArrayList<>(GameProcesses.all(recipes, registries));
        // 笔记本的反应目录：知识模块登记的全部反应，含坩埚运行时的表和脚本定义的反应。
        entries.addAll(PureProcesses.all(Notebook.catalog().values()));
        // M4 设备：每台一条代表性条目。
        entries.addAll(IndustryProcesses.all());
        entries.addAll(CircuitProcesses.all());
        entries.addAll(VacuumProcesses.all());
        entries.addAll(OrganicProcesses.all());
        entries.addAll(PharmaProcesses.all());
        entries.addAll(PetroleumProcesses.all());
        entries.addAll(EngineProcesses.all());
        entries.addAll(com.trtr.semiconductor.SemiconductorProcesses.all());
        entries.addAll(NuclearProcesses.all());
        entries.addAll(PolymerProcesses.all());
        entries.addAll(com.trtr.cold.ColdProcesses.all());
        entries.addAll(ScribeProcesses.all());
        entries.addAll(ArmsProcesses.all());
        entries.sort(java.util.Comparator.comparing(ProcessEntry::category));
        return entries;
    }

    public static List<ProcessEntry> build(Level level) {
        return build(level.getRecipeManager(), level.registryAccess());
    }

    /** 这位玩家此刻能看到的条目："反应"类别只留已知的，其余照列。 */
    public static List<ProcessEntry> visible(List<ProcessEntry> entries, @Nullable Player player) {
        List<ProcessEntry> shown = new ArrayList<>();
        for (ProcessEntry entry : entries) {
            if (isVisible(entry, player)) shown.add(entry);
        }
        return shown;
    }

    public static boolean isVisible(ProcessEntry entry, @Nullable Player player) {
        // 只有"反应"类别按笔记本过滤；设备类别的条目即便标了对应的反应 id 也照列（docs/028：其余类别照列）。
        return entry.category() != ProcessCategory.REACTION || entry.reactionId() == null
                || InfoGate.get().reactionKnown(player, entry.reactionId());
    }

    public static Map<ProcessCategory, List<ProcessEntry>> byCategory(List<ProcessEntry> entries) {
        Map<ProcessCategory, List<ProcessEntry>> grouped = new EnumMap<>(ProcessCategory.class);
        for (ProcessCategory category : ProcessCategory.values()) {
            grouped.put(category, new ArrayList<>());
        }
        for (ProcessEntry entry : entries) {
            grouped.get(entry.category()).add(entry);
        }
        return grouped;
    }

    private ProcessCatalog() {}
}
