package com.trtr.life;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTR;
import com.trtr.process.Nutrients;
import com.trtr.process.PlantMatter;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComposterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * 堆肥桶：原版的桶、原版的节奏，只是记着扔进去的东西里有多少氮磷钾，沤好了一点不少地在堆肥里。
 * 烂菜叶沤出来的淡，豆子和粪沤出来的浓，件数不一样。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class Compost {
    /** 一件堆肥里的氮，mol：半公斤干堆肥，含氮 1.4%。浓的料出的件数多。 */
    private static final double EACH_N = PlantMatter.of("trtr:compost").nutrients().n();

    /** 一个区块里各只桶装着什么。 */
    public static final class Map {
        private record Entry(long pos, double n, double p, double k) {
            static final Codec<Entry> CODEC = RecordCodecBuilder.create(instance -> instance.group(Codec.LONG.fieldOf("pos").forGetter(Entry::pos),
                    Codec.DOUBLE.fieldOf("n").forGetter(Entry::n), Codec.DOUBLE.fieldOf("p").forGetter(Entry::p),
                    Codec.DOUBLE.fieldOf("k").forGetter(Entry::k)).apply(instance, Entry::new));
        }

        public static final Codec<Map> CODEC = Entry.CODEC.listOf().xmap(entries -> {
            Map map = new Map();
            for (Entry entry : entries) map.bins.put(entry.pos(), new Nutrients(entry.n(), entry.p(), entry.k()));
            return map;
        }, map -> {
            List<Entry> entries = new ArrayList<>();
            map.bins.long2ObjectEntrySet().forEach(bin -> entries.add(new Entry(bin.getLongKey(), bin.getValue().n(), bin.getValue().p(), bin.getValue().k())));
            return entries;
        });

        private final Long2ObjectOpenHashMap<Nutrients> bins = new Long2ObjectOpenHashMap<>();

        public boolean isEmpty() {
            return bins.isEmpty();
        }
    }

    /** 桶里这会儿沤着多少；没记过返回 null。 */
    public static Nutrients inside(ServerLevel level, BlockPos pos) {
        LevelChunk chunk = level.getChunkAt(pos);
        return chunk.hasData(LifeModule.COMPOST_BINS.get()) ? chunk.getData(LifeModule.COMPOST_BINS.get()).bins.get(pos.asLong()) : null;
    }

    private static void set(ServerLevel level, BlockPos pos, Nutrients amount) {
        LevelChunk chunk = level.getChunkAt(pos);
        if (amount == null) chunk.getData(LifeModule.COMPOST_BINS.get()).bins.remove(pos.asLong());
        else chunk.getData(LifeModule.COMPOST_BINS.get()).bins.put(pos.asLong(), amount);
        chunk.setUnsaved(true);
    }

    /** 扔进去一件；没扔成（满了、不是能沤的）返回 false。 */
    public static boolean put(ServerLevel level, BlockPos pos, Player player, ItemStack stack) {
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.COMPOSTER) || state.getValue(ComposterBlock.LEVEL) >= ComposterBlock.READY - 1 || ComposterBlock.getValue(stack) <= 0) return false;
        Nutrients one = PlantFood.compostable(stack);
        Nutrients before = inside(level, pos);
        BlockState after = ComposterBlock.insertItem(player, state, level, stack.copyWithCount(1), pos);
        level.levelEvent(1500, pos, after != state ? 1 : 0);
        set(level, pos, before == null ? one : before.plus(one));
        return true;
    }

    /** 掏得出几件、每件里有什么。旧存档里正沤着的桶没记过装了什么，照寻常的一件给。 */
    private record Yield(int count, Nutrients each) {
        static Yield of(Nutrients pool) {
            if (pool == null) return new Yield(1, PlantMatter.of("trtr:compost").nutrients());
            int count = Math.max(1, (int) Math.floor(pool.n() / EACH_N + 1e-9));
            // Every item holds the same nitrogen, and phosphate and potash in steps, so that the same scraps give compost that stacks.
            return new Yield(count, new Nutrients(Math.min(EACH_N, pool.n()), Math.floor(pool.p() / count * 200) / 200, Math.floor(pool.k() / count * 20) / 20));
        }

        ItemStack stack(int amount) {
            ItemStack stack = new ItemStack(LifeFinal.COMPOST.get(), amount);
            if (!each.equals(PlantMatter.of("trtr:compost").nutrients())) stack.set(PlantFood.DUNG.get(), each);
            return stack;
        }
    }

    /** 拿走 count 件以后桶底剩下的零头，留给下一桶。 */
    private static void left(ServerLevel level, BlockPos pos, Nutrients pool, Nutrients taken) {
        Nutrients rest = pool == null ? Nutrients.NONE : pool.minus(taken).positive();
        set(level, pos, rest.isEmpty() ? null : rest);
    }

    /** 沤好的全掏出来。 */
    public static List<ItemStack> take(ServerLevel level, BlockPos pos) {
        Nutrients pool = inside(level, pos);
        Yield yield = Yield.of(pool);
        List<ItemStack> out = new ArrayList<>();
        for (int left = yield.count(); left > 0; left -= 64) out.add(yield.stack(Math.min(64, left)));
        left(level, pos, pool, yield.each().times(yield.count()));
        return out;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (!state.is(Blocks.COMPOSTER) || event.getEntity().isSecondaryUseActive()) return;
        boolean ready = state.getValue(ComposterBlock.LEVEL) == ComposterBlock.READY;
        boolean fits = ComposterBlock.getValue(event.getItemStack()) > 0 && state.getValue(ComposterBlock.LEVEL) < ComposterBlock.READY - 1;
        if (!ready && !fits) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide()));
        if (!(level instanceof ServerLevel server)) return;
        if (ready) {
            level.setBlock(pos, state.setValue(ComposterBlock.LEVEL, 0), 3);
            for (ItemStack stack : take(server, pos)) Block.popResource(level, pos.above(), stack);
            level.playSound(null, pos, SoundEvents.COMPOSTER_EMPTY, SoundSource.BLOCKS, 1.0F, 1.0F);
        } else if (put(server, pos, event.getEntity(), event.getItemStack())) {
            event.getItemStack().consume(1, event.getEntity());
        }
    }

    /** 拆了桶，里面的倒在地上。 */
    @SubscribeEvent
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !event.getState().is(Blocks.COMPOSTER)) return;
        Nutrients pool = inside(level, event.getPos());
        if (pool == null) return;
        set(level, event.getPos(), null);
        Soils.add(level, event.getPos().below(), new com.trtr.process.SoilRules.Dose(pool, 0, 0, 0));
    }

    /** 漏斗的口子：上面进料，下面出堆肥。替掉原版那个吐骨粉的。 */
    record Port(Level level, BlockPos pos, Direction side) implements IItemHandler {
        @Override
        public int getSlots() {
            return 1;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return extractItem(slot, 64, true);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            BlockState state = level.getBlockState(pos);
            if (side != Direction.UP || stack.isEmpty() || !state.is(Blocks.COMPOSTER) || state.getValue(ComposterBlock.LEVEL) >= ComposterBlock.READY - 1
                    || ComposterBlock.getValue(stack) <= 0) return stack;
            if (!simulate && level instanceof ServerLevel server && !put(server, pos, null, stack)) return stack;
            return stack.copyWithCount(stack.getCount() - 1);
        }

        /** 一件一件地掏，掏空了桶才空。 */
        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            BlockState state = level.getBlockState(pos);
            if (side != Direction.DOWN || amount <= 0 || !(level instanceof ServerLevel server) || !state.is(Blocks.COMPOSTER)
                    || state.getValue(ComposterBlock.LEVEL) != ComposterBlock.READY) return ItemStack.EMPTY;
            Nutrients pool = inside(server, pos);
            Yield yield = Yield.of(pool);
            int given = Math.min(Math.min(amount, 64), yield.count());
            if (!simulate) {
                left(server, pos, pool, yield.each().times(given));
                if (given >= yield.count()) level.setBlock(pos, state.setValue(ComposterBlock.LEVEL, 0), 3);
            }
            return yield.stack(given);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 1;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return side == Direction.UP && ComposterBlock.getValue(stack) > 0;
        }
    }

    private Compost() {}
}
