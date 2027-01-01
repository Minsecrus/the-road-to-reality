package com.trtr.heat;

import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Map;
import java.util.Queue;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

import com.trtr.TRTR;
import com.trtr.chem.Heat;
import com.trtr.fluid.Atmosphere;
import com.trtr.process.Flame;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * 走远了再回来：没人的那段时间里，锅里的水、反应器的壁照样凉了。一块区块读回来时，按它存盘那一刻到现在隔了多久，
 * 让里头的每一件一次凉到位。自己烧着火的炉子要把火也补完，那是 {@link com.trtr.multiblock.FurnaceBlockEntity#catchUp} 的事。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class Away {
    /** 没有自己的火、凭余温待着的设备。 */
    public interface Cools {
        double heldK();

        void holdK(double kelvin);

        /** 凉到头是几度。 */
        default double restK() {
            BlockEntity here = (BlockEntity) this;
            return Atmosphere.ambientK(here.getLevel(), here.getBlockPos());
        }

        /** 每过一秒，比周围热的那一截还剩几成；和它平时一秒一秒凉的是同一个数。 */
        default double keptEachSecond() {
            return 1 - Heat.COOLING_RATE;
        }

        /** 没人的那 seconds 秒。底下还压着一团更热的火，就还是那么热。 */
        default void away(long seconds) {
            BlockEntity here = (BlockEntity) this;
            Flame flame = Fires.under(here.getLevel(), here.getBlockPos());
            double rest = restK(), now = heldK();
            if (flame != null && flame.kelvin() > now || now <= rest) return;
            holdK(rest + (now - rest) * Math.pow(keptEachSecond(), seconds));
            here.setChanged();
        }
    }

    /** 读盘的线程写，主线程取。 */
    private static final Map<LevelChunk, Long> SAVED = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Queue<LevelChunk> WAITING = new ConcurrentLinkedQueue<>();

    @SubscribeEvent
    public static void onRead(ChunkDataEvent.Load event) {
        if (event.getChunk() instanceof LevelChunk chunk && event.getData().contains("LastUpdate")) SAVED.put(chunk, event.getData().getLong("LastUpdate"));
    }

    @SubscribeEvent
    public static void onLoad(ChunkEvent.Load event) {
        // The neighbours may not be there yet: wait for the level's next tick.
        if (event.getLevel() instanceof ServerLevel && event.getChunk() instanceof LevelChunk chunk && SAVED.containsKey(chunk)) WAITING.add(chunk);
    }

    @SubscribeEvent
    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || WAITING.isEmpty()) return;
        Queue<LevelChunk> others = new ArrayDeque<>();
        for (LevelChunk chunk = WAITING.poll(); chunk != null; chunk = WAITING.poll()) {
            if (chunk.getLevel() != level) {
                others.add(chunk);
                continue;
            }
            Long saved = SAVED.remove(chunk);
            long seconds = saved == null ? 0 : (level.getGameTime() - saved) / 20;
            if (seconds <= 1) continue;
            for (BlockEntity each : java.util.List.copyOf(chunk.getBlockEntities().values())) if (each instanceof Cools cools) cools.away(seconds);
        }
        WAITING.addAll(others);
    }

    private Away() {}
}
