package com.trtr.civ;

import java.util.EnumSet;
import java.util.Set;

import com.trtr.TRTR;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.vehicle.AbstractMinecartContainer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;

/**
 * 世界里不该有的东西在出现的那一刻拦下（docs/021 二）：
 * 不自然生成的生物、怪物身上金属装备的掉落、废弃矿井里的铁轨和箱子矿车。
 * 全部受规则 trtrVanillaStructures 控制，开启后新出现的不再拦。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class WildWorld {
    /** 算作"世界自己生出来的"生成方式。刷怪蛋、命令、发射器、转化、玩家搭的傀儡不在内。 */
    private static final Set<MobSpawnType> WORLD_SPAWNS = EnumSet.of(MobSpawnType.NATURAL, MobSpawnType.CHUNK_GENERATION,
            MobSpawnType.STRUCTURE, MobSpawnType.PATROL, MobSpawnType.EVENT, MobSpawnType.MOB_SUMMONED,
            MobSpawnType.JOCKEY, MobSpawnType.REINFORCEMENT);
    private static final Heightmap.Types[] HEIGHTMAPS = {Heightmap.Types.WORLD_SURFACE, Heightmap.Types.OCEAN_FLOOR,
            Heightmap.Types.MOTION_BLOCKING, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES};

    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getLevel() instanceof ServerLevel level) || CivModule.vanillaWorld(level)) {
            return;
        }
        Entity entity = event.getEntity();
        if (isMineshaftCart(entity)) {
            event.setCanceled(true);
        } else if (entity instanceof Mob mob) {
            if (isUnwelcome(mob)) {
                event.setCanceled(true);
            } else {
                denyBannedEquipmentDrops(mob, Civilization.level(level));
            }
        }
    }

    /** 废弃矿井生成的箱子矿车：还带着没开过的矿井战利品表。玩家自己的矿车没有表。 */
    public static boolean isMineshaftCart(Entity entity) {
        return entity instanceof AbstractMinecartContainer cart
                && BuiltInLootTables.ABANDONED_MINESHAFT.equals(cart.getLootTable());
    }

    /** 标签 trtr:no_natural_spawn 里的生物，且是世界自己生成的。 */
    public static boolean isUnwelcome(Mob mob) {
        return mob.getType().is(CivModule.NO_NATURAL_SPAWN) && mob.getSpawnType() != null
                && WORLD_SPAWNS.contains(mob.getSpawnType());
    }

    /**
     * 怪物生成时带的金属装备照样拿在手里，但不会掉落。捡了玩家东西的怪物（因此不会消失）不动，那是玩家的东西。
     *
     * @return 改了几个栏位
     */
    public static int denyBannedEquipmentDrops(Mob mob, int civLevel) {
        if (mob.isPersistenceRequired()) {
            return 0;
        }
        int denied = 0;
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (BannedLoot.isBanned(mob.getItemBySlot(slot), civLevel)) {
                mob.setDropChance(slot, 0.0F);
                denied++;
            }
        }
        return denied;
    }

    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!event.isNewChunk() || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getChunk() instanceof LevelChunk chunk) || CivModule.vanillaWorld(level)) {
            return;
        }
        if (touchesMineshaft(chunk)) {
            stripRails(chunk);
        }
    }

    public static boolean touchesMineshaft(LevelChunk chunk) {
        for (var entry : chunk.getAllReferences().entrySet()) {
            if (entry.getKey().type() == StructureType.MINESHAFT && !entry.getValue().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    /**
     * 把区块里的铁轨换成空气。直接改区块段：这个事件发出时区块可能还没升到 FULL，
     * 经过世界的方块更新会去读邻居区块而卡死。新区块还没发给任何客户端，不需要同步。
     *
     * @return 移除了几段
     */
    public static int stripRails(LevelChunk chunk) {
        int removed = 0;
        BlockState air = Blocks.AIR.defaultBlockState();
        LevelChunkSection[] sections = chunk.getSections();
        for (int index = 0; index < sections.length; index++) {
            LevelChunkSection section = sections[index];
            if (section.hasOnlyAir() || !section.maybeHas(state -> state.is(BlockTags.RAILS))) {
                continue;
            }
            int baseY = chunk.getSectionYFromSectionIndex(index) << 4;
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        if (section.getBlockState(x, y, z).is(BlockTags.RAILS)) {
                            section.setBlockState(x, y, z, air);
                            for (Heightmap.Types type : HEIGHTMAPS) {
                                chunk.getOrCreateHeightmapUnprimed(type).update(x, baseY + y, z, air);
                            }
                            removed++;
                        }
                    }
                }
            }
        }
        if (removed > 0) {
            chunk.setUnsaved(true);
        }
        return removed;
    }

    private WildWorld() {}
}
