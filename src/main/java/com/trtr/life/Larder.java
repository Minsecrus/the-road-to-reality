package com.trtr.life;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.trtr.TRTR;
import com.trtr.fluid.Atmosphere;
import com.trtr.haulage.PackContainer;
import com.trtr.measure.Heated;
import com.trtr.process.Freshness;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.Store;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

/**
 * 食物放在哪里都在变（docs/020 食物）：箱子、冰窖、冷库、机器、矿车、车厢、居民和玩家的背包，同一条规则，差的只是几度。
 *
 * <p>每个地方记着上次看是什么时候、几度、攒下多少天的零头。隔十秒看一次；区块停着的时候没人看，回来按那段时间补，
 * 两头的温度由当地的气温和冷源给。没过满一整天的零头不动物品，所以同一天做的还叠得起来。
 *
 * <p>地也在这里一天结一次（{@link Soils#settleAll}），雨带走的当天就进河；牲口十秒吃一回草（{@link Husbandry}）。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class Larder {
    /** 每个加载的区块多久看一遍。 */
    static final int ROUND = 200;
    /** 刚加载的区块等冷库、冷藏柜先把自己补上。 */
    private static final int SETTLING_TICKS = 60;
    private static final String TAG = "trtrLarder";

    /** 自己会算这段时间里坏得多快的柜子（冰窖：冰化完了就是外面的气温）。返回平均的快慢，{@link Freshness#rate}。 */
    public interface Cellar {
        double meanRate(ServerLevel level, BlockEntity holder, double days, double outsideK);
    }

    /** 加载着的区块 → 加载的时刻。 */
    private static final Map<ServerLevel, Long2LongOpenHashMap> LOADED = new WeakHashMap<>();
    /** 每个区块的地结算到了哪一天；重新加载后从头来，多结一次不要紧。 */
    private static final Map<ServerLevel, Long2LongOpenHashMap> TILLED = new WeakHashMap<>();

    @SubscribeEvent
    public static void onLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) {
            LOADED.computeIfAbsent(level, key -> new Long2LongOpenHashMap()).put(event.getChunk().getPos().toLong(), level.getGameTime());
        }
    }

    @SubscribeEvent
    public static void onUnload(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        long pos = event.getChunk().getPos().toLong();
        if (LOADED.containsKey(level)) LOADED.get(level).remove(pos);
        if (TILLED.containsKey(level)) TILLED.get(level).remove(pos);
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            LOADED.remove(level);
            TILLED.remove(level);
        }
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        RainGauge.tick(level);
        Long2LongOpenHashMap loaded = LOADED.get(level);
        if (loaded == null) return;
        long now = level.getGameTime();
        long turn = now % ROUND;
        List<LevelChunk> due = new ArrayList<>();
        for (Long2LongMap.Entry entry : loaded.long2LongEntrySet()) {
            long pos = entry.getLongKey();
            if (Math.floorMod(pos * 0x9E3779B97F4A7C15L >>> 32, ROUND) != turn || now - entry.getLongValue() < SETTLING_TICKS) continue;
            LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(pos), ChunkPos.getZ(pos));
            if (chunk != null) due.add(chunk);
        }
        for (LevelChunk chunk : due) visit(level, chunk);
        if (now % 20 == 0) FieldLooks.send(level);
        if (turn == 0) {
            boolean spoils = Perishables.enabled(level);
            for (Entity entity : level.getAllEntities()) {
                if (spoils) visit(level, entity);
                if (entity instanceof net.minecraft.world.entity.animal.Animal animal && animal.isAlive()) Husbandry.graze(level, animal);
            }
        }
    }

    private static void visit(ServerLevel level, LevelChunk chunk) {
        long today = Perishables.today(level);
        Long2LongOpenHashMap tilled = TILLED.computeIfAbsent(level, key -> new Long2LongOpenHashMap());
        long pos = chunk.getPos().toLong();
        if (!tilled.containsKey(pos) || tilled.get(pos) != today) {
            boolean fresh = !tilled.containsKey(pos);
            tilled.put(pos, today);
            Soils.settleAll(level, chunk);
            if (fresh) Soils.show(level, chunk);
            Pasture.tend(level, chunk);
            HayBaleBlock.weather(level, chunk);
        }
        if (!Perishables.enabled(level)) return;
        for (BlockEntity holder : List.copyOf(chunk.getBlockEntities().values())) {
            if (!holder.isRemoved()) visit(level, holder);
        }
    }

    /** 看一遍这只箱子、柜子、机器里的食物。泡在洪水里的箱子，里面的干粮和食物一起受潮。 */
    public static void visit(ServerLevel level, BlockEntity holder) {
        Shelves shelves = shelves(level, holder);
        if (shelves == null) return;
        boolean changed = false;
        if (Perishables.flooded(level, holder.getBlockPos())) changed = soak(level, shelves);
        if (holder instanceof AbstractFurnaceBlockEntity && holder.getBlockState().getOptionalValue(BlockStateProperties.LIT).orElse(false)) {
            hotFromTheFire(level, shelves);
        }
        boolean cellar = holder.getBlockState().getBlock() instanceof Cellar;
        if (age(level, holder.getPersistentData(), shelves, holder, holder.getBlockPos(), cellar) || changed) holder.setChanged();
    }

    /** 泡了漫岸的水：箱子、背篓里的干草发霉，存粮受潮，敞着的食物泡坏。 */
    private static boolean soak(ServerLevel level, Shelves shelves) {
        boolean changed = false;
        for (int slot = 0; slot < shelves.size(); slot++) {
            ItemStack stack = shelves.get(slot);
            if (stack.isEmpty()) continue;
            ItemStack after = soakStack(level, stack);
            if (after != null) {
                shelves.touched(slot, after);
                changed = true;
            }
        }
        return changed;
    }

    /** 泡一件；有变动返回改后的物品栈，没动返回 null。 */
    private static ItemStack soakStack(ServerLevel level, ItemStack stack) {
        long before = Perishables.madeDay(stack);
        boolean nested = repackReplace(stack, item -> soakStack(level, item));
        ItemStack after = Perishables.soak(level, stack);
        if (after != stack) return after;
        return nested || Perishables.madeDay(stack) != before ? stack : null;
    }

    /** 背篓、潜影盒里被替换掉的物品（如干草泡成发霉干草）原槽写回。 */
    private static boolean repackReplace(ItemStack box, java.util.function.UnaryOperator<ItemStack> change) {
        ItemContainerContents contents = box.get(DataComponents.CONTAINER);
        if (contents == null) return false;
        NonNullList<ItemStack> items = NonNullList.withSize(contents.getSlots(), ItemStack.EMPTY);
        contents.copyInto(items);
        boolean changed = false;
        for (int i = 0; i < items.size(); i++) {
            ItemStack item = items.get(i);
            if (item.isEmpty()) continue;
            ItemStack after = change.apply(item);
            if (after != null) {
                items.set(i, after);
                changed = true;
            }
        }
        if (changed) box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
        return changed;
    }

    private static void visit(ServerLevel level, Entity entity) {
        Shelves shelves = entity instanceof Player player ? Shelves.of(carried(player))
                : entity instanceof SettlerEntity settler ? Shelves.of(settler.inventory())
                : entity instanceof Container container ? Shelves.of(container)
                : entity.getCapability(Capabilities.ItemHandler.ENTITY) instanceof IItemHandlerModifiable handler ? Shelves.of(handler) : null;
        if (shelves != null) age(level, entity.getPersistentData(), shelves, null, entity.blockPosition(), false);
    }

    /** 身上的和背在背后的，一起算。揣着的背包是物品栏里的一件，里面的由 {@link #repack} 算，所以不用 {@code haulage.Carried}，免得算两遍。 */
    private static Container carried(Player player) {
        return new CompoundContainer(player.getInventory(), PackContainer.of(player));
    }

    /** 还在火上的熟食：炉子没熄就一直是刚出炉的，隔夜也接得着往同一格里出。 */
    private static void hotFromTheFire(ServerLevel level, Shelves shelves) {
        ItemStack done = shelves.get(2);
        if (Perishables.kind(done) != null && !Perishables.spoiled(done, level) && Perishables.madeDay(done) != Perishables.today(level)) {
            done.set(LifeModule.MADE_DAY.get(), Perishables.today(level));
        }
    }

    /** 这里几度：自己报得出温度的（冷藏柜、炉子）问它自己，别处问当地，贴着冷库的算在库里。 */
    private static double temperatureK(ServerLevel level, BlockEntity holder, BlockPos pos) {
        double own = holder instanceof Heated device ? device.measuredK() : Double.NaN;
        return Double.isNaN(own) ? Atmosphere.dailyK(level, pos) : own;
    }

    /** 把上次看过以来的日子算到这些格子上。返回有没有动过东西。 */
    private static boolean age(ServerLevel level, CompoundTag data, Shelves shelves, BlockEntity holder, BlockPos pos, boolean cellar) {
        boolean any = false;
        boolean changed = false;
        for (int slot = 0; slot < shelves.size(); slot++) {
            ItemStack stack = shelves.get(slot);
            if (stack.isEmpty() || !keeps(stack)) continue;
            any = true;
            if (stamp(stack, level)) {
                shelves.touched(slot, stack);
                changed = true;
            }
        }
        if (!any && !cellar) {
            data.remove(TAG);
            return false;
        }
        long now = level.getDayTime();
        double here = temperatureK(level, holder, pos);
        CompoundTag seen = data.getCompound(TAG);
        double credit = seen.getDouble("credit");
        if (data.contains(TAG) && now > seen.getLong("at")) {
            double before = seen.getDouble("k");
            // 走之前还冷着、现在量出来却是外面的气温：冷源那边的区块可能还没加载完，等它。
            if (before < here - 1 && !level.isAreaLoaded(pos, 16)) return changed;
            double days = (now - seen.getLong("at")) / (double) Freshness.TICKS_PER_DAY;
            double rate = cellar ? ((Cellar) holder.getBlockState().getBlock()).meanRate(level, holder, days, here) : Freshness.meanRate(before, here);
            credit += (1 - rate) * days;
            long whole = (long) credit;
            if (whole != 0) {
                credit -= whole;
                for (int slot = 0; slot < shelves.size(); slot++) {
                    ItemStack stack = shelves.get(slot);
                    if (stack.isEmpty() || !shift(stack, whole, Perishables.today(level))) continue;
                    shelves.touched(slot, stack);
                    changed = true;
                }
            }
        }
        seen = new CompoundTag();
        seen.putLong("at", now);
        seen.putDouble("k", here);
        seen.putDouble("credit", credit);
        data.put(TAG, seen);
        return changed;
    }

    /** 会坏的，或者装着东西、里面可能有会坏的。 */
    private static boolean keeps(ItemStack stack) {
        return Perishables.kind(stack) != null || stack.has(DataComponents.CONTAINER) && inside(stack).stream().anyMatch(Larder::keeps);
    }

    private static List<ItemStack> inside(ItemStack box) {
        return box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).stream().toList();
    }

    private static boolean stamp(ItemStack stack, ServerLevel level) {
        return Perishables.stamp(stack, level) | repack(stack, item -> stamp(item, level));
    }

    /** 制作日挪 days 天；不会比今天还新。 */
    private static boolean shift(ItemStack stack, long days, long today) {
        boolean changed = repack(stack, item -> shift(item, days, today));
        if (Perishables.kind(stack) == null || !stack.has(LifeModule.MADE_DAY.get())) return changed;
        long made = Perishables.madeDay(stack);
        long moved = made > today ? made : Math.min(today, made + days);
        if (moved == made) return changed;
        stack.set(LifeModule.MADE_DAY.get(), moved);
        return true;
    }

    /** 背篓、潜影盒里的东西一样变。 */
    private static boolean repack(ItemStack box, java.util.function.Predicate<ItemStack> change) {
        ItemContainerContents contents = box.get(DataComponents.CONTAINER);
        if (contents == null) return false;
        NonNullList<ItemStack> items = NonNullList.withSize(contents.getSlots(), ItemStack.EMPTY);
        contents.copyInto(items);
        boolean changed = false;
        for (ItemStack item : items) changed |= !item.isEmpty() && change.test(item);
        if (changed) box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
        return changed;
    }

    /** 测试：当作这只箱子上次是 ticks 刻以前看的。 */
    public static void backdate(BlockEntity holder, long ticks) {
        CompoundTag seen = holder.getPersistentData().getCompound(TAG);
        seen.putLong("at", seen.getLong("at") - ticks);
    }

    /** 一排格子：原版的箱子，或者别的模组只给了物品能力的仓库。 */
    private interface Shelves {
        int size();

        ItemStack get(int slot);

        /** 改过这一格的东西：箱子、背包要说一声，物品能力要求放回去一次。 */
        default void touched(int slot, ItemStack stack) {}

        static Shelves of(NonNullList<ItemStack> items) {
            return new Shelves() {
                @Override
                public int size() {
                    return items.size();
                }

                @Override
                public ItemStack get(int slot) {
                    return items.get(slot);
                }
            };
        }

        static Shelves of(Container container) {
            return new Shelves() {
                @Override
                public int size() {
                    return container.getContainerSize();
                }

                @Override
                public ItemStack get(int slot) {
                    return container.getItem(slot);
                }

                @Override
                public void touched(int slot, ItemStack stack) {
                    if (container.getItem(slot) != stack) container.setItem(slot, stack);
                    container.setChanged();
                }
            };
        }

        static Shelves of(IItemHandlerModifiable handler) {
            return new Shelves() {
                @Override
                public int size() {
                    return handler.getSlots();
                }

                @Override
                public ItemStack get(int slot) {
                    return handler.getStackInSlot(slot).copy();
                }

                @Override
                public void touched(int slot, ItemStack stack) {
                    handler.setStackInSlot(slot, stack);
                }
            };
        }
    }

    private static Shelves shelves(ServerLevel level, BlockEntity holder) {
        if (holder instanceof Container container) return Shelves.of(container);
        if (holder instanceof LifeBlockEntities.VatBlockEntity vat) return Shelves.of(vat.items()); // meat on the rack, in the pot
        return holder.getBlockState().is(Store.STORAGE)
                && level.getCapability(Capabilities.ItemHandler.BLOCK, holder.getBlockPos(), null) instanceof IItemHandlerModifiable handler
                ? Shelves.of(handler) : null;
    }

    private Larder() {}
}
