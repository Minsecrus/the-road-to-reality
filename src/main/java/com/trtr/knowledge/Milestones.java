package com.trtr.knowledge;

import com.trtr.TRTR;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * 进度树的自定义节点（docs/022 五）。id 形如 "页/节点"，对应进度 trtr:trtr/页/节点。
 *
 * <pre>
 * Milestones.award(player, "iron/quicklime");          // 某个玩家
 * Milestones.awardNear(level, pos, 16, "iron/quicklime"); // 一处设备附近的所有玩家
 * </pre>
 *
 * 全部节点见 scripts/generate_x_knowledge_data.py；后续模块实现了对应行为后直接调用即可，不需要改进度文件。
 */
public final class Milestones {
    public static final String ROOT = "root";

    // 页一～四与 M3 已接线的节点
    public static final String FIRE = "stone/fire";
    public static final String KILN = "charcoal/kiln";
    public static final String CHIMNEY = "charcoal/chimney";
    public static final String FULL_HEAP = "charcoal/full_heap";
    public static final String RED_METAL = "copper/red_metal";
    public static final String BLOWING = "copper/blowing";
    public static final String WORK_HARDENED = "copper/work_hardened";
    public static final String RECYCLE = "copper/recycle";
    public static final String ZERO_SLAG_COPPER = "copper/zero_slag_copper";
    public static final String PROPORTION = "bronze/proportion";
    public static final String TOO_MUCH = "bronze/too_much";
    public static final String FIRE_AND_WATER = "bronze/fire_and_water";
    public static final String INVISIBLE_GAS = "bronze/invisible_gas";
    public static final String GARLIC_SMELL = "bronze/garlic_smell";
    public static final String CARBON_DEPTH = "iron/carbon_depth";
    public static final String QUENCH = "iron/quench";
    public static final String TEMPER_COLOUR = "iron/temper_colour";
    public static final String RIVER_POWER = "iron/river_power";
    public static final String HUNDRED_FOLDS = "iron/hundred_folds";
    public static final String ONE_RIVER_FACTORY = "iron/one_river_factory";
    public static final String FULL_TABLE = "electric/full_table";

    /** 让玩家达成一个自定义节点；已达成或没有这个节点时什么也不发生。 */
    public static void award(ServerPlayer player, String id) {
        KnowledgeModule.MILESTONE.get().trigger(player, id);
    }

    /** pos 周围 radius 格内的所有玩家。 */
    public static void awardNear(ServerLevel level, BlockPos pos, double radius, String id) {
        Vec3 center = Vec3.atCenterOf(pos);
        for (ServerPlayer player : level.players()) {
            if (player.position().distanceToSqr(center) <= radius * radius) {
                award(player, id);
            }
        }
    }

    public static ResourceLocation advancementId(String id) {
        return ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "trtr/" + id);
    }

    /** 玩家是否已经达成某个节点（原版触发的节点也可以查）。 */
    public static boolean has(ServerPlayer player, String id) {
        AdvancementHolder holder = player.server.getAdvancements().get(advancementId(id));
        return holder != null && player.getAdvancements().getOrStartProgress(holder).isDone();
    }

    /** 某一页有节点达成时，把这一页的根节点也点亮，页签才会出现。 */
    static void onEarned(ServerPlayer player, ResourceLocation advancement) {
        if (!advancement.getNamespace().equals(TRTR.MODID) || !advancement.getPath().startsWith("trtr/")) {
            return;
        }
        String[] parts = advancement.getPath().split("/");
        if (parts.length == 3 && !parts[2].equals(ROOT)) {
            award(player, parts[1] + "/" + ROOT);
        }
    }

    private Milestones() {}
}
