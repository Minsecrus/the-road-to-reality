package com.trtr.knowledge;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import com.trtr.TRTR;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.multiblock.MultiblockCoreBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 核心部件上方的悬浮信息（docs/022 六·多方块状态，docs/018：扫描失败时核心部件上方显示原因）。
 * 玩家看向一台炉窑的核心（5 格内）时，服务端在它上方放一个文字显示实体：自由砌筑的核心写结构是否有效
 * （失败原因，或内膛尺寸、壁材、炉衬）和炉况；单方块的炉子只写炉况。没人看了 3 秒就收走。
 * 全在服务端，用原版的 text_display，不需要客户端代码；实体带标签，存档里读出来的直接丢掉。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class CoreStatus {
    public static final String TAG = "trtr_core_status";
    public static final double REACH = 5.0;
    public static final int LOOK_TICKS = 10;
    public static final int LINGER_TICKS = 60;

    private record Shown(UUID entity, long lookedAt) {}

    private static final Map<ServerLevel, Map<BlockPos, Shown>> SHOWN = new WeakHashMap<>();

    /** 这个方块实体的悬浮文字；不是炉窑返回 null。 */
    public static Component textOf(BlockEntity entity) {
        if (entity instanceof MultiblockCoreBlockEntity core) {
            Component structure = core.structureStatus();
            return core.structureValid() ? Component.empty().append(structure).append("\n").append(core.status()) : structure;
        }
        if (entity instanceof FurnaceBlockEntity furnace) return furnace.status();
        if (entity instanceof KilnBlockEntity kiln) return kiln.status();
        if (entity instanceof CrucibleFurnaceBlockEntity crucible) return crucible.status();
        return null;
    }

    /** 玩家正看着的方块（5 格内）。 */
    private static BlockPos lookedAt(ServerPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(REACH));
        BlockHitResult hit = player.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : null;
    }

    /** 在 pos 的核心上方显示（或更新）文字。返回显示实体；pos 上不是炉窑返回 null。 */
    public static Display.TextDisplay show(ServerLevel level, BlockPos pos) {
        Component text = textOf(level.getBlockEntity(pos));
        if (text == null) return null;
        Map<BlockPos, Shown> shown = SHOWN.computeIfAbsent(level, key -> new HashMap<>());
        Shown old = shown.get(pos);
        Entity existing = old == null ? null : level.getEntity(old.entity());
        Display.TextDisplay display = existing instanceof Display.TextDisplay kept ? kept : EntityType.TEXT_DISPLAY.create(level);
        if (display == null) return null;
        boolean fresh = display != existing;
        if (fresh) {
            display.setPos(pos.getX() + 0.5, pos.getY() + 1.35, pos.getZ() + 0.5);
            display.addTag(TAG);
        }
        CompoundTag tag = display.saveWithoutId(new CompoundTag());
        tag.putString("text", Component.Serializer.toJson(text, level.registryAccess()));
        tag.putString("billboard", "center");
        tag.putBoolean("see_through", true);
        tag.putInt("line_width", 260);
        display.load(tag);
        if (fresh) level.addFreshEntity(display);
        shown.put(pos.immutable(), new Shown(display.getUUID(), level.getGameTime()));
        return display;
    }

    /** 此刻在 pos 上方显示着的文字实体；没有返回 null。 */
    public static Display.TextDisplay shownAt(ServerLevel level, BlockPos pos) {
        Shown shown = SHOWN.getOrDefault(level, Map.of()).get(pos);
        return shown != null && level.getEntity(shown.entity()) instanceof Display.TextDisplay display ? display : null;
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % LOOK_TICKS != 0 || player.isSpectator()) return;
        BlockPos pos = lookedAt(player);
        if (pos != null) show(player.serverLevel(), pos);
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 20 != 0) return;
        Map<BlockPos, Shown> shown = SHOWN.get(level);
        if (shown == null || shown.isEmpty()) return;
        for (Iterator<Map.Entry<BlockPos, Shown>> iterator = shown.entrySet().iterator(); iterator.hasNext();) {
            Map.Entry<BlockPos, Shown> entry = iterator.next();
            if (level.getGameTime() - entry.getValue().lookedAt() < LINGER_TICKS && textOf(level.getBlockEntity(entry.getKey())) != null) continue;
            Entity entity = level.getEntity(entry.getValue().entity());
            if (entity != null) entity.discard();
            iterator.remove();
        }
    }

    /** 上次没来得及收走的（崩溃、停服）：从存档读出来就丢掉。 */
    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() && event.getEntity().getTags().contains(TAG)) event.setCanceled(true);
    }

    private CoreStatus() {}
}
