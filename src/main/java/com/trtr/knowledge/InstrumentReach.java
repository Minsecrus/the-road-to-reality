package com.trtr.knowledge;

import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

import com.trtr.haulage.Carried;
import com.trtr.process.Instrument;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 玩家手边有哪些仪器（docs/022 一：背包里或 4 格内）。
 *
 * 不做服务端到客户端的同步：背包和附近的方块本来就同步到客户端，两端用同一个函数各算各的，
 * 每个玩家每秒最多重算一次（729 个方块状态加 41 个格位），结果缓存。这样没有额外的包，
 * 也不会出现"服务端认为有、客户端还没收到"的一秒空窗以外的不一致。
 */
public final class InstrumentReach {
    public static final int RADIUS = 4;
    public static final int REFRESH_TICKS = 20;

    private record ItemRule(Instrument instrument, Predicate<ItemStack> test) {}

    private record BlockRule(Predicate<BlockState> test, Set<Instrument> instruments) {}

    private record Cached(long gameTime, Set<Instrument> instruments) {}

    private static final List<ItemRule> ITEMS = new CopyOnWriteArrayList<>();
    private static final List<BlockRule> BLOCKS = new CopyOnWriteArrayList<>();
    private static final Map<Player, Cached> CACHE = Collections.synchronizedMap(new WeakHashMap<>());

    /** 扩展点：这件物品算作某种仪器。 */
    public static void registerItem(Instrument instrument, Predicate<ItemStack> test) {
        ITEMS.add(new ItemRule(instrument, test));
    }

    /** 这件物品算不算这种仪器。 */
    public static boolean is(ItemStack stack, Instrument instrument) {
        if (stack.isEmpty()) return false;
        for (ItemRule rule : ITEMS) {
            if (rule.instrument() == instrument && rule.test().test(stack)) return true;
        }
        return false;
    }

    /** 扩展点：这种方块在 4 格内时等于手边有这些仪器（化验台带天平）。 */
    public static void registerBlock(Predicate<BlockState> test, Instrument... instruments) {
        BLOCKS.add(new BlockRule(test, EnumSet.copyOf(List.of(instruments))));
    }

    /** 手边的仪器；每秒最多重算一次。 */
    public static Set<Instrument> of(Player player) {
        long now = player.level().getGameTime();
        Cached cached = CACHE.get(player);
        if (cached != null && now >= cached.gameTime() && now - cached.gameTime() < REFRESH_TICKS) {
            return cached.instruments();
        }
        Set<Instrument> fresh = compute(player);
        CACHE.put(player, new Cached(now, fresh));
        return fresh;
    }

    public static Set<Instrument> compute(Player player) {
        EnumSet<Instrument> found = EnumSet.noneOf(Instrument.class);
        Container inventory = Carried.of(player);
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty()) continue;
            for (ItemRule rule : ITEMS) {
                if (!found.contains(rule.instrument()) && rule.test().test(stack)) {
                    found.add(rule.instrument());
                }
            }
        }
        if (!BLOCKS.isEmpty()) {
            Level level = player.level();
            BlockPos center = player.blockPosition();
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-RADIUS, -RADIUS, -RADIUS),
                    center.offset(RADIUS, RADIUS, RADIUS))) {
                if (!level.isLoaded(pos)) continue;
                BlockState state = level.getBlockState(pos);
                if (state.isAir()) continue;
                for (BlockRule rule : BLOCKS) {
                    if (rule.test().test(state)) {
                        found.addAll(rule.instruments());
                    }
                }
            }
        }
        return Collections.unmodifiableSet(found);
    }

    private InstrumentReach() {}
}
