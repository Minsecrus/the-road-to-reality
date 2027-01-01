package com.trtr.settler;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import com.trtr.TRTR;
import com.trtr.block.Looks;
import com.trtr.process.SettlerRules;
import com.trtr.process.WatchRules;
import com.trtr.radiation.Exposure;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * 值班（docs/021 值班）：钟前有人当值，钟周围一大片区块就照常运转，玩家在哪儿都行。那一片只由钟的位置和种类决定，不跟着人走。
 * 更鼓也一样，只是管得近，下面说的钟都包括它。
 *
 * <p>靠加载票撑着，票几秒钟就过期，每 {@value #INTERVAL} 刻续一次：班一断，那里自己停下，什么也不会漏在那儿。
 * 到了换班的时候叫下一个人。没人在值的那一班只把他睡觉的地方和仓库加载几秒钟，看他起不起得来；
 * 起不来就都放掉，等下一班再叫。
 *
 * <p>聚落在这一片里，日子照平常过（{@link Settlements#newDay}）。不在的话聚落停着，
 * 只有值班的人和守在这一片里、架空线那一头干活的人各算各的日子（{@link Settlements#settleAlone}），为此只加载仓库旗那几个区块。
 *
 * <p>这里每两秒看一遍所有的钟，所以只看加载着的地方：去读一个停了的区块里的方块，会把它重新拉进来。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class Watches {
    static final int INTERVAL = 40;
    private static final int TICKET_TICKS = 100;
    private static final TicketType<ChunkPos> SQUARE = TicketType.create("trtr_watch", Comparator.comparingLong(ChunkPos::toLong), TICKET_TICKS);
    /** 叫班、开仓库：只要读得到，不用运转。 */
    private static final TicketType<ChunkPos> LOOK = TicketType.create("trtr_watch_call", Comparator.comparingLong(ChunkPos::toLong), TICKET_TICKS);
    /** 班刚断时那一片还醒着，要等它自己停了再看有没有别人在场，不然他会靠自己的票把自己叫起来。 */
    private static final int PAUSE = 3 * TICKET_TICKS;
    /** 他睡觉的地方加载好了还是没有人：等这么久再说不见了。 */
    private static final int MISSING = 200;
    /** 住在厂里的人，床在离钟这么多格以内；当值的也不走出这个圈子。 */
    public static final int BUNK_RANGE = 12;

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.tickRateManager().runsNormally()) return;
        if (level.getGameTime() % INTERVAL == 0) pass(level);
        grow(level);
    }

    /** 每个世界里此刻有人看着的区块；几片重叠的地方只记一次。 */
    private static final Map<ServerLevel, LongSet> WATCHED = new WeakHashMap<>();

    /** 这个区块此刻有没有人看着。架空线拿它当作有玩家在旁边（grid.LineData#keepLoaded）；线那一头不在这里面，所以两头撑不住彼此。 */
    public static boolean watched(ServerLevel level, long chunk) {
        return WATCHED.getOrDefault(level, LongSets.EMPTY_SET).contains(chunk);
    }

    /** 原版只在离玩家这么多格以内的区块里走随机刻。 */
    private static final double RANDOM_TICK_RANGE = 128;

    /**
     * 庄稼、树、晾着的东西靠随机刻，原版只给玩家近旁的区块。不补上的话，聚落里的农夫收完一茬就没有下一茬。
     * NeoForge 能让加载票带随机刻，但那种票过期以后记录不清（DistanceManager.forcedTickets），所以自己来。
     */
    private static void grow(ServerLevel level) {
        LongSet chunks = WATCHED.getOrDefault(level, LongSets.EMPTY_SET);
        int speed = level.getGameRules().getInt(GameRules.RULE_RANDOMTICKING);
        for (LongIterator each = chunks.iterator(); each.hasNext();) {
            long at = each.nextLong();
            if (!level.getChunkSource().isPositionTicking(at) || playerNear(level, new ChunkPos(at))) continue;
            LevelChunk chunk = level.getChunkSource().getChunkNow(ChunkPos.getX(at), ChunkPos.getZ(at));
            if (chunk != null) level.tickChunk(chunk, speed);
        }
    }

    private static boolean playerNear(ServerLevel level, ChunkPos chunk) {
        for (ServerPlayer player : level.players()) {
            double dx = player.getX() - chunk.getMiddleBlockX(), dz = player.getZ() - chunk.getMiddleBlockZ();
            if (!player.isSpectator() && dx * dx + dz * dz < RANDOM_TICK_RANGE * RANDOM_TICK_RANGE) return true;
        }
        return false;
    }

    /** 游戏规则不许值班。 */
    static boolean forbidden(ServerLevel level) {
        return level.getGameRules().getInt(SettlerModule.RULE_WATCH_RADIUS) <= 0;
    }

    /** 这一种钟四周各管几个区块：游戏规则是上限，更鼓自己还有一个。 */
    static int radius(ServerLevel level, Watch.Kind kind) {
        return Math.clamp(level.getGameRules().getInt(SettlerModule.RULE_WATCH_RADIUS), 0, kind.limit);
    }

    private static void pass(ServerLevel level) {
        boolean forbidden = forbidden(level);
        WATCHED.remove(level);
        boolean someone = !level.getServer().getPlayerList().getPlayers().isEmpty();
        for (Settlement settlement : List.copyOf(SettlementData.get(level).all())) {
            if (settlement.watches().isEmpty()) continue;
            if (forbidden) {
                for (Watch watch : settlement.watches()) {
                    watch.onDuty = null;
                    for (Watch.Man man : watch.men) follow(level, settlement, watch, man, 0);
                    show(level, watch, false);
                }
            } else if (someone) {
                tend(level, settlement);
            }
        }
    }

    private static void tend(ServerLevel level, Settlement settlement) {
        long shift = WatchRules.shift(level.getDayTime());
        long day = Settlements.day(level);
        boolean storeOpen = storeChunks(settlement).stream().allMatch(chunk -> level.hasChunk(chunk.x, chunk.z));
        boolean wantStore = false;
        boolean any = false;
        for (Watch watch : List.copyOf(settlement.watches())) {
            if (Awake.at(level, watch.post) && !level.getBlockState(watch.post).is(watch.kind.block())) {
                settlement.removeWatch(watch);
                continue;
            }
            watch.men.removeIf(man -> !settlement.residents().contains(man.id));
            for (Watch.Man man : watch.men) follow(level, settlement, watch, man, shift);
            if (watch.man(watch.onDuty) == null || watch.shift != shift) watch.onDuty = null;
            if (watch.onDuty == null) wantStore |= call(level, settlement, watch, shift, day, storeOpen);
            if (watch.onDuty != null || watch.why == null) {
                any = true;
                level.resetEmptyTime(); // a level without players stops its block entities after fifteen seconds, whatever is loaded
                int radius = radius(level, watch.kind);
                ChunkPos at = new ChunkPos(watch.post);
                level.getChunkSource().addRegionTicket(SQUARE, at, WatchRules.reach(radius), at);
                LongSet watched = WATCHED.computeIfAbsent(level, key -> new LongOpenHashSet());
                ChunkPos.rangeClosed(at, radius).forEach(chunk -> watched.add(chunk.toLong()));
            }
            if (watch.onDuty != null) attend(level, settlement, watch, shift, day);
            boolean changing = watch.onDuty == null && watch.why == null;
            if (!changing) show(level, watch, watch.onDuty != null);
            if (watch.men.isEmpty() && !changing) settlement.removeWatch(watch);
        }
        if (any && !settledAtHome(level, settlement, day)) {
            for (SettlerEntity settler : Settlements.residents(level, settlement)) {
                if (settler.settledDay() >= day || !Awake.at(level, settler.blockPosition())) continue;
                if (storeOpen) Settlements.settleAlone(level, settlement, settler, day);
                else wantStore = true;
            }
        }
        if (wantStore && !storeOpen) {
            for (ChunkPos chunk : storeChunks(settlement)) level.getChunkSource().addRegionTicket(LOOK, chunk, 0, chunk);
        }
    }

    /** 公共仓库的旗够得着的那几个区块：都读进来了，去看才不会漏了哪只箱子。 */
    private static java.util.Set<ChunkPos> storeChunks(Settlement settlement) {
        return settlement.homeFlags().stream().flatMap(flag -> ChunkPos.rangeClosed(new ChunkPos(flag.offset(-Store.RADIUS, 0, -Store.RADIUS)),
                new ChunkPos(flag.offset(Store.RADIUS, 0, Store.RADIUS)))).collect(java.util.stream.Collectors.toSet());
    }

    /** 聚落自己在过日子，今天那一笔还没算：等它一起算。 */
    private static boolean settledAtHome(ServerLevel level, Settlement settlement, long day) {
        return settlement.lastDay() < day && Settlements.running(level, settlement);
    }

    @Nullable
    private static SettlerEntity find(ServerLevel level, Watch.Man man) {
        return level.getEntity(man.id) instanceof SettlerEntity settler && settler.isAlive() ? settler : null;
    }

    /** pos 那个区块和周围一圈连同里面的实体都读进来了。 */
    private static boolean here(ServerLevel level, BlockPos pos) {
        ChunkPos at = new ChunkPos(pos);
        for (int x = at.x - 1; x <= at.x + 1; x++) {
            for (int z = at.z - 1; z <= at.z + 1; z++) {
                if (!level.hasChunk(x, z) || !level.areEntitiesLoaded(ChunkPos.asLong(x, z))) return false;
            }
        }
        return true;
    }

    /** 记下他在哪儿。当夜班的提一盏灯。 */
    private static void follow(ServerLevel level, Settlement settlement, Watch watch, Watch.Man man, long shift) {
        SettlerEntity settler = find(level, man);
        if (settler == null) return;
        if (!man.at.equals(settler.blockPosition())) {
            man.at = settler.blockPosition();
            settlement.setDirty();
        }
        boolean lantern = man.id.equals(watch.onDuty) && WatchRules.night(shift);
        if (settler.getMainHandItem().is(Items.LANTERN) != lantern) {
            settler.setItemSlot(EquipmentSlot.MAINHAND, lantern ? new ItemStack(Items.LANTERN) : ItemStack.EMPTY);
            settler.setDropChance(EquipmentSlot.MAINHAND, 0);
        }
    }

    /**
     * 叫一个歇够了、吃过饭、领了工钱、有床睡的人起来接班。返回要不要开仓库。
     * 每一班只兴师动众地叫一次；叫不到，以后就只看本来就醒着的人（有玩家在旁边，把缺的补上了）。
     */
    private static boolean call(ServerLevel level, Settlement settlement, Watch watch, long shift, long day, boolean storeOpen) {
        boolean first = watch.called != shift;
        if (!first && (watch.pause -= INTERVAL) > 0) return false;
        boolean waiting = first && !here(level, watch.post);
        boolean wantStore = false;
        Watch.Stop why = null;
        Watch.Man about = null;
        List<Watch.Man> rested = watch.rested(shift);
        if (first && !waiting) countBunks(level, settlement, watch);
        for (Watch.Man man : rested) {
            SettlerEntity settler = find(level, man);
            boolean up = settler != null && Awake.at(level, settler.blockPosition());
            if (!first && !up) continue;
            Watch.Stop stop = null;
            if (settler == null) {
                if (!here(level, man.at)) {
                    waiting = true;
                    continue;
                }
                if (first && (watch.missing += INTERVAL) <= MISSING) {
                    waiting = true;
                    continue;
                }
                stop = Watch.Stop.GONE;
            } else if (man.strayed && first) {
                stop = Watch.Stop.CLOCK;
            } else if (settler.settledDay() < day || !settler.kept(Settlements.civLevel(level, settlement))) {
                if (settledAtHome(level, settlement, day)) {
                    waiting = true;
                    continue;
                }
                if (!storeOpen) {
                    waiting = true;
                    wantStore = first;
                    continue;
                }
                Settlements.settleAlone(level, settlement, settler, day);
            }
            if (stop == null) stop = unfit(level, settlement, watch, settler);
            if (stop == null) {
                watch.take(man, shift);
                settlement.setDirty();
                return wantStore;
            }
            if (why == null) {
                why = stop;
                about = man;
            }
        }
        if (first && waiting) {
            look(level, watch.post);
            for (Watch.Man man : rested) look(level, man.at);
        } else if (first) {
            if (rested.isEmpty()) {
                why = watch.men.isEmpty() ? Watch.Stop.GONE : Watch.Stop.RELIEF;
                about = watch.men.stream().max(Comparator.comparingLong(man -> man.last)).orElse(null);
            }
            fail(settlement, watch, shift, why, about);
        }
        return wantStore;
    }

    private static void look(ServerLevel level, BlockPos pos) {
        ChunkPos at = new ChunkPos(pos);
        level.getChunkSource().addRegionTicket(LOOK, at, 1, at);
    }

    private static void fail(Settlement settlement, Watch watch, long shift, Watch.Stop why, @Nullable Watch.Man about) {
        watch.called = shift;
        watch.pause = PAUSE;
        watch.missing = 0;
        watch.stop(why, about == null ? null : about.id);
        if (why != Watch.Stop.RELIEF) watch.announced = false;
        settlement.setDirty();
    }

    /** 聚落走得回去、钟又在聚落里的时候，旁边的床归聚落分。 */
    private static void countBunks(ServerLevel level, Settlement settlement, Watch watch) {
        watch.bunks = settlement.contains(watch.post) && covers(level, watch, settlement) ? 0 : Settlements.beds(level, watch.post, BUNK_RANGE).size();
    }

    /** 他为什么上不了这一班；上得了返回 null。 */
    @Nullable
    private static Watch.Stop unfit(ServerLevel level, Settlement settlement, Watch watch, SettlerEntity settler) {
        if (settler.offWorkDays() > 0 || Exposure.stoodDown(settler)) return Watch.Stop.SICK;
        if (settler.hungryDays() > 0) return Watch.Stop.FOOD;
        if (!settler.kept(Settlements.civLevel(level, settlement))) return Watch.Stop.PAY;
        if (watch.bunks(settler.getUUID())) return null;
        // The settlement's own beds will do as long as he can walk home, that is while the whole of it lies in the square.
        boolean near = covers(level, watch, settlement);
        if (near && settler.housed()) return null;
        if (here(level, watch.post)) countBunks(level, settlement, watch);
        return watch.bunks(settler.getUUID()) ? null : near ? Watch.Stop.BED : Watch.Stop.BUNK;
    }

    /** 当值的人：盯着他有没有按时打钟。 */
    private static void attend(ServerLevel level, Settlement settlement, Watch watch, long shift, long day) {
        if (!Awake.at(level, watch.post)) return; // the square is still coming up
        Watch.Man man = watch.man(watch.onDuty);
        SettlerEntity settler = find(level, man);
        watch.missing = settler != null || !here(level, man.at) ? 0 : watch.missing + INTERVAL;
        watch.quiet += INTERVAL;
        Watch.Stop why = watch.missing > MISSING ? Watch.Stop.GONE
                : watch.quiet > WatchRules.MISSED_ROUNDS * WatchRules.ROUND_TICKS ? Watch.Stop.CLOCK : null;
        if (why == null) return;
        man.strayed = true;
        for (Watch.Man other : watch.rested(shift)) {
            SettlerEntity relief = other == man ? null : find(level, other);
            if (relief != null && !other.strayed && relief.settledDay() >= day && unfit(level, settlement, watch, relief) == null) {
                watch.take(other, shift);
                settlement.setDirty();
                return;
            }
        }
        fail(settlement, watch, shift, why, man);
    }

    /** 钟上的灯、鼓前的香和比较器读数：有人当值就亮着。换班那几秒不灭，接在上面的铃才不会天天早上响一次。 */
    private static void show(ServerLevel level, Watch watch, boolean running) {
        if (!Awake.at(level, watch.post)) return;
        BlockState state = level.getBlockState(watch.post);
        if (state.is(watch.kind.block()) && state.getValue(Looks.RUNNING) != running) {
            level.setBlock(watch.post, state.setValue(Looks.RUNNING, running), Block.UPDATE_ALL);
        }
    }

    // ---- 班子

    /** 钟四周的那一片盖不盖得住 pos。 */
    static boolean covers(ServerLevel level, Watch watch, BlockPos pos) {
        return new ChunkPos(watch.post).getChessboardDistance(new ChunkPos(pos)) <= radius(level, watch.kind);
    }

    /** 整个聚落都在那一片里。 */
    private static boolean covers(ServerLevel level, Watch watch, Settlement settlement) {
        BlockPos center = settlement.center();
        int reach = settlement.radius();
        return covers(level, watch, center.offset(-reach, 0, -reach)) && covers(level, watch, center.offset(reach, 0, reach));
    }

    /** 工人到了钟前：把他记进班子。 */
    static Watch enrol(Settlement settlement, BlockPos post, Watch.Kind kind, SettlerEntity settler) {
        Watch watch = settlement.watch(post);
        if (watch == null) watch = settlement.addWatch(post, kind);
        if (watch.man(settler.getUUID()) == null) {
            watch.men.add(new Watch.Man(settler.getUUID(), settler.blockPosition()));
            changed(settlement, watch);
        }
        return watch;
    }

    /** 他调走了。 */
    static void dismiss(Settlement settlement, BlockPos post, SettlerEntity settler) {
        Watch watch = settlement.watch(post);
        if (watch == null || !watch.men.removeIf(man -> man.id.equals(settler.getUUID()))) return;
        if (settler.getMainHandItem().is(Items.LANTERN)) settler.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        changed(settlement, watch);
    }

    /** 换了人手，马上重新叫班。 */
    private static void changed(Settlement settlement, Watch watch) {
        watch.called = Long.MIN_VALUE;
        settlement.setDirty();
    }

    /** 当值的人该去打钟了。 */
    static boolean due(Watch watch, SettlerEntity settler) {
        return settler.getUUID().equals(watch.onDuty) && (!watch.struck || watch.quiet >= WatchRules.ROUND_TICKS);
    }

    static void strike(ServerLevel level, Settlement settlement, Watch watch, SettlerEntity settler) {
        if (!settler.getUUID().equals(watch.onDuty)) return;
        watch.struck = true;
        watch.quiet = 0;
        watch.man(watch.onDuty).strayed = false;
        if (!watch.announced) {
            int blocks = WatchRules.blocks(radius(level, watch.kind));
            Settlements.notify(level, settlement, Component.translatable("message.trtr.watch_on", settler.getName(),
                    watch.post.getX(), watch.post.getZ(), WatchRules.ends(watch.shift), blocks, blocks));
            watch.announced = true;
        }
        settlement.setDirty();
    }

    /**
     * 住在厂里、不回聚落的人守着哪儿：当值的守着钟，钟旁边有床的也是；工位在这一片里、聚落却不在的，守着自己的工位。
     * 工位那里在运转、回家的路却停着的也一样：架空线另一头的电厂，或者玩家在远处的矿上、家里没人。
     * 回得了家的，工位在聚落外面的白天也守着工位：不然每等一炉火都往家走。天黑了才回去睡。
     */
    @Nullable
    static BlockPos camp(ServerLevel level, Settlement settlement, SettlerEntity settler) {
        BlockPos station = settler.workstation();
        if (station == null) return null;
        Watch own = settlement.watch(station);
        if (own != null) return settler.getUUID().equals(own.onDuty) || own.bunks(settler.getUUID()) ? station : null;
        // A carter who has come over ground that stands still lives by the flag at that end until he goes back.
        BlockPos end = settlement.routeEnd(station);
        if (end != null && !Awake.joined(level, settler.blockPosition(), station) && Awake.joined(level, settler.blockPosition(), end)
                && !Awake.joined(level, end, settlement.center())) return end;
        if (settlement.contains(station)) return null;
        for (Watch watch : settlement.watches()) {
            if (watch.onDuty != null && covers(level, watch, station) && !covers(level, watch, settlement)) return station;
        }
        return Awake.joined(level, settler.blockPosition(), station) && (level.isDay() || !Awake.joined(level, station, settlement.center())) ? station : null;
    }

    /** 有几个人睡在聚落外面的钟旁边，不占聚落的床。 */
    static int bunkedOut(Settlement settlement) {
        return settlement.watches().stream().filter(watch -> !settlement.contains(watch.post)).mapToInt(watch -> Math.min(watch.bunks, watch.men.size())).sum();
    }

    /** 他睡在聚落外面的钟旁边。 */
    static boolean bunkedOut(Settlement settlement, SettlerEntity settler) {
        return settlement.watches().stream().anyMatch(watch -> !settlement.contains(watch.post) && watch.bunks(settler.getUUID()));
    }

    // ---- 告诉玩家

    private static Component name(ServerLevel level, @Nullable Watch.Man man) {
        SettlerEntity settler = man == null ? null : find(level, man);
        return settler == null ? SettlerModule.SETTLER.get().getDescription() : settler.getName();
    }

    private static Component reason(ServerLevel level, Watch watch) {
        return Component.translatable(watch.why.key(), name(level, watch.man(watch.about)), BUNK_RANGE, watch.kind.block().getName());
    }

    /** 一口钟一行：谁在值、到几点，或者为什么没人。 */
    static Component line(ServerLevel level, Watch watch) {
        int x = watch.post.getX(), z = watch.post.getZ();
        Component post = watch.kind.block().getName();
        if (forbidden(level)) return Component.translatable("message.trtr.watch_rule");
        if (watch.onDuty != null) {
            return Component.translatable("message.trtr.watch_line", x, z, post, name(level, watch.man(watch.onDuty)), WatchRules.ends(watch.shift));
        }
        return watch.why == null ? Component.translatable("message.trtr.watch_line.changing", x, z, post)
                : Component.translatable("message.trtr.watch_line.stopped", x, z, post, reason(level, watch));
    }

    /** 钟管到哪儿，按坐标说。 */
    static Component square(ServerLevel level, BlockPos post, Watch.Kind kind) {
        int radius = radius(level, kind), blocks = WatchRules.blocks(radius);
        ChunkPos at = new ChunkPos(post);
        int x = at.getMinBlockX() - 16 * radius, z = at.getMinBlockZ() - 16 * radius;
        return Component.translatable("message.trtr.watch_square", blocks, blocks, x, x + blocks - 1, z, z + blocks - 1);
    }

    /** 右键居民时，状况后面接着说他值不值班。 */
    static Component status(ServerLevel level, SettlerEntity settler, Component status) {
        Settlement settlement = settler.settlement();
        Watch watch = settlement == null || settler.workstation() == null ? null : settlement.watch(settler.workstation());
        if (watch == null) return status;
        return settler.getUUID().equals(watch.onDuty) ? Component.translatable("message.trtr.settler_on_watch", status, WatchRules.ends(watch.shift))
                : Component.translatable("message.trtr.settler_off_watch", status);
    }

    private Watches() {}
}
