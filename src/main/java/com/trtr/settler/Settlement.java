package com.trtr.settler;

import java.util.Comparator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.trtr.process.HouseholdRules.Need;
import com.trtr.process.SettlerRules;
import com.trtr.process.Way;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * 一个聚落（docs/021 三、五、六）：以营火广场的篝火为中心，有建立者和授权名单、居民名册、
 * 仓库旗的位置、与行商的账、近期消耗（算稀缺系数用）。存在 {@link SettlementData} 里。
 */
public final class Settlement {
    /** 聚落范围的默认半径：床位、仓库旗在这个范围内才算数。 */
    public static final int DEFAULT_RADIUS = 32;
    /** 近期消耗按日衰减：大约是最近五天的平均。 */
    private static final double CONSUMPTION_DECAY = 0.8;

    private final int id;
    private final BlockPos center;
    private final UUID owner;
    private final Set<UUID> authorised = new LinkedHashSet<>();
    private final Set<UUID> residents = new LinkedHashSet<>();
    private final Set<BlockPos> storageFlags = new LinkedHashSet<>();
    private final Map<String, Double> consumption = new HashMap<>();
    /** 路线：旗 → 另一头的旗，两个方向都记。 */
    private final Map<BlockPos, BlockPos> routes = new HashMap<>();
    private int radius = DEFAULT_RADIUS;
    private long lastDay;
    private long lastArrivalDay;
    private long lastTraderDay;
    private double credit;
    private int foodBuffer;
    private double saltDebt;
    /** 居民洗手累计用掉的肥皂块数（按 Saponification.soapGrams 与水硬度折算）。 */
    private double soapDebt;
    private double wagePool;
    private int moralePenalty;
    /** 外人（不在授权名单里的玩家）在这个聚落的集市、行商那里各自的账。 */
    private final Map<UUID, Double> balances = new HashMap<>();
    /** 指派过工人的工位（管事据此找缺人的工位）。 */
    private final Set<BlockPos> stations = new LinkedHashSet<>();
    /** 各项用度用掉了多少、还没从仓库补上的，按价值计（process.HouseholdRules）；负的是领来还没用完的。 */
    private final java.util.EnumMap<Need, Double> used = new java.util.EnumMap<>(Need.class);
    /** 集市开着：人够多，有摊位。开张以后大家要领工钱。 */
    private boolean market;
    /** 居民手里的铸币：工钱发到这里，在集市上花回仓库。 */
    private final Purse people = new Purse();
    /** 和一座镇子的来往：走通过的路（陆路、水路，没走过是 null），最近一次听说的情形（{@link Towns#bringNews}，没听说过是空的）。 */
    private static final class Tie {
        final Town town;
        @Nullable
        Way land, water;
        CompoundTag news = new CompoundTag();

        Tie(Town town) {
            this.town = town;
        }
    }

    /** 认识的镇子。头一座挨得最近，行商打那儿过来。 */
    private final List<Tie> ties = new ArrayList<>();
    /** 立在集市摊位旁的路线旗各去哪座镇子；没指定的去挨着的那座。 */
    private final Map<BlockPos, Integer> bound = new HashMap<>();
    /** 上次清点设施的结果和时刻（不存档）。 */
    private Facilities.Survey survey = Facilities.Survey.NONE;
    private long surveyTime = Long.MIN_VALUE;
    /** 上一次说井水不好是哪一天（不存档）。 */
    long waterWarnedDay = Long.MIN_VALUE / 2;
    /** {@link #openStore} 打开着的公共仓库；平时为 null（不存档）。 */
    @Nullable
    private Store open;
    private Runnable dirty = () -> { };

    /** 玩家之间的挂单（docs/021 六"玩家之间可在集市挂单"）：卖家押上的货和要价。货押在单上，跟聚落一起存盘。 */
    public static final class Order {
        final UUID seller;
        final net.minecraft.world.item.ItemStack goods;
        final double each;

        public Order(UUID seller, net.minecraft.world.item.ItemStack goods, double each) {
            this.seller = seller;
            this.goods = goods;
            this.each = each;
        }

        public UUID seller() { return seller; }
        public net.minecraft.world.item.ItemStack goods() { return goods; }
        public double each() { return each; }
    }

    private final java.util.List<Order> orders = new java.util.ArrayList<>();

    public java.util.List<Order> orders() {
        return java.util.Collections.unmodifiableList(orders);
    }

    public void postOrder(Order order) {
        orders.add(order);
        setDirty();
    }

    public void removeOrder(Order order) {
        if (orders.remove(order)) setDirty();
    }

    @org.jetbrains.annotations.Nullable
    public Town neighbour() {
        return ties.isEmpty() ? null : ties.getFirst().town;
    }

    /** 只认这一座：从前认识的都不算了。 */
    public void setNeighbour(Town neighbour) {
        ties.clear();
        ties.add(new Tie(neighbour));
        setDirty();
    }

    /** 认识的每一座镇子，挨得最近的在前。 */
    public List<Town> towns() {
        return ties.stream().map(tie -> tie.town).toList();
    }

    @Nullable
    private Tie tie(@Nullable Town town) {
        for (Tie tie : ties) if (tie.town == town) return tie;
        return null;
    }

    public boolean knows(Town town) {
        return tie(town) != null;
    }

    /** 认识了一座镇子。早就认识的返回 false。 */
    public boolean meet(Town town) {
        if (knows(town)) return false;
        ties.add(new Tie(town));
        setDirty();
        return true;
    }

    /** 去 town 的陆路：有人走通过就是他走的那条，没有就照没路的野地算。 */
    public Way landWay(@Nullable Town town) {
        Tie tie = tie(town);
        return tie != null && tie.land != null ? tie.land : Way.untrodden(town == null ? 0 : Math.sqrt(center.distSqr(town.pos())));
    }

    /** 去 town 的水路；没人走通过返回 null。 */
    @Nullable
    public Way waterWay(@Nullable Town town) {
        Tie tie = tie(town);
        return tie == null ? null : tie.water;
    }

    public Way landWay() {
        return landWay(neighbour());
    }

    /** 去 town 的陆路有没有人走通过。 */
    public boolean trodden(Town town) {
        Tie tie = tie(town);
        return tie != null && tie.land != null;
    }

    /** 有人从这头走到了 town（或者反过来）。水路记水路的，陆路记陆路的，哪条快留哪条。 */
    void walked(Town town, Way way) {
        meet(town);
        Tie tie = tie(town);
        if (way.navigable()) {
            if (tie.water == null || way.length() < tie.water.length()) tie.water = way;
        } else if (tie.land == null || way.cartTicks(com.trtr.process.Muscle.Beast.OX, 0) < tie.land.cartTicks(com.trtr.process.Muscle.Beast.OX, 0)) {
            tie.land = way;
        }
        setDirty();
    }

    CompoundTag news(@Nullable Town town) {
        Tie tie = tie(town);
        return tie == null ? new CompoundTag() : tie.news;
    }

    void setNews(Town town, CompoundTag news) {
        Tie tie = tie(town);
        if (tie == null) return;
        tie.news = news;
        setDirty();
    }

    /** 这面立在摊位旁的路线旗去哪座镇子；一座也不认识返回 null。 */
    @Nullable
    public Town boundFor(BlockPos flag) {
        Integer id = bound.get(flag);
        return id == null ? neighbour() : town(id);
    }

    /** 认识的第 id 号镇子；没有就是挨着的那座。 */
    @Nullable
    Town town(int id) {
        return ties.stream().map(tie -> tie.town).filter(town -> town.id() == id).findFirst().orElse(neighbour());
    }

    void setBound(BlockPos flag, Town town) {
        bound.put(flag.immutable(), town.id());
        setDirty();
    }

    public Set<BlockPos> stations() {
        return java.util.Collections.unmodifiableSet(stations);
    }

    public void rememberStation(BlockPos pos) {
        if (stations.add(pos.immutable())) setDirty();
    }

    public void forgetStation(BlockPos pos) {
        if (stations.remove(pos)) setDirty();
    }

    // ---- 过日子的用度（Growth）

    double soapDebt() {
        return soapDebt;
    }

    void setSoapDebt(double debt) {
        soapDebt = debt;
    }

    double used(Need need) {
        return used.getOrDefault(need, 0.0);
    }

    void setUsed(Need need, double value) {
        if (Math.abs(value) > 1e-9) used.put(need, value); else used.remove(need);
        setDirty();
    }

    public boolean marketOpen() {
        return market;
    }

    void setMarketOpen(boolean open) {
        if (market != open) setDirty();
        market = open;
    }

    /** 居民手里的铸币。 */
    public Purse people() {
        return people;
    }

    // ---- 值班（Watches）

    private final java.util.List<Watch> watches = new java.util.ArrayList<>();
    /** 聚落停着的时候，在别处醒着的人吃掉的口粮、领走的工钱：下次补算时一起报给主人。 */
    private int rationsApart;
    private int wagesApart;

    public java.util.List<Watch> watches() {
        return java.util.Collections.unmodifiableList(watches);
    }

    @org.jetbrains.annotations.Nullable
    public Watch watch(BlockPos post) {
        for (Watch watch : watches) if (watch.post.equals(post)) return watch;
        return null;
    }

    Watch addWatch(BlockPos post, Watch.Kind kind) {
        Watch watch = new Watch(post, kind);
        watches.add(watch);
        setDirty();
        return watch;
    }

    void removeWatch(Watch watch) {
        if (watches.remove(watch)) setDirty();
    }

    int rationsApart() {
        return rationsApart;
    }

    int wagesApart() {
        return wagesApart;
    }

    void setApart(int rations, int wages) {
        rationsApart = rations;
        wagesApart = wages;
        setDirty();
    }

    // ---- 抄书的讲台（ScribeJob）

    private final Map<BlockPos, Desk> desks = new java.util.LinkedHashMap<>();

    /** 这张讲台的记录；没人用过返回 null。 */
    @org.jetbrains.annotations.Nullable
    public Desk desk(BlockPos pos) {
        return desks.get(pos);
    }

    public java.util.Collection<Desk> desks() {
        return java.util.Collections.unmodifiableCollection(desks.values());
    }

    public Desk openDesk(BlockPos pos) {
        return desks.computeIfAbsent(pos.immutable(), Desk::new);
    }

    void removeDesk(BlockPos pos) {
        if (desks.remove(pos) != null) setDirty();
    }

    /** 设施清点的缓存：同一刻之内、或 {@code maxAge} 刻之内清点过就不重扫。 */
    Facilities.Survey cachedSurvey(long now, long maxAge) {
        return surveyTime != Long.MIN_VALUE && now - surveyTime <= maxAge && now >= surveyTime ? survey : null;
    }

    void cacheSurvey(Facilities.Survey survey, long now) {
        this.survey = survey;
        this.surveyTime = now;
    }

    Settlement(int id, BlockPos center, UUID owner, long day) {
        this.id = id;
        this.center = center.immutable();
        this.owner = owner;
        this.lastDay = day;
        // The first arrival check comes with the next dawn, later ones every five days.
        this.lastArrivalDay = day - (SettlerRules.ARRIVAL_INTERVAL_DAYS - 1);
        this.lastTraderDay = day;
    }

    void onDirty(Runnable dirty) {
        this.dirty = dirty;
    }

    public void setDirty() {
        dirty.run();
    }

    public int id() {
        return id;
    }

    public BlockPos center() {
        return center;
    }

    public UUID owner() {
        return owner;
    }

    public int radius() {
        return radius;
    }

    /** 聚落范围半径。默认 32；小场景（测试）里可以收窄。 */
    public void setRadius(int radius) {
        this.radius = Math.max(1, radius);
        setDirty();
    }

    public boolean contains(BlockPos pos) {
        return Math.abs(pos.getX() - center.getX()) <= radius && Math.abs(pos.getZ() - center.getZ()) <= radius
                && Math.abs(pos.getY() - center.getY()) <= Math.min(radius, 8);
    }

    /** 建立者和授权名单里的人可以指派工人。 */
    public boolean canManage(Player player) {
        return canManage(player.getUUID());
    }

    public boolean canManage(UUID player) {
        return owner.equals(player) || authorised.contains(player);
    }

    public Set<UUID> authorised() {
        return java.util.Collections.unmodifiableSet(authorised);
    }

    public boolean authorise(UUID player) {
        boolean added = authorised.add(player);
        if (added) setDirty();
        return added;
    }

    public boolean revoke(UUID player) {
        boolean removed = authorised.remove(player);
        if (removed) setDirty();
        return removed;
    }

    public Set<UUID> residents() {
        return java.util.Collections.unmodifiableSet(residents);
    }

    public int population() {
        return residents.size();
    }

    public void addResident(UUID settler) {
        if (residents.add(settler)) setDirty();
    }

    public void removeResident(UUID settler) {
        if (residents.remove(settler)) setDirty();
    }

    public Set<BlockPos> storageFlags() {
        return java.util.Collections.unmodifiableSet(storageFlags);
    }

    public void addStorage(BlockPos flag) {
        if (storageFlags.add(flag.immutable())) setDirty();
    }

    public void removeStorage(BlockPos flag) {
        if (storageFlags.remove(flag)) setDirty();
    }

    // ---- 仓库

    private final Stockroom stockroom = new Stockroom(this::setDirty);

    /** 仓库的簿子：谁留着什么，什么要常备多少。 */
    public Stockroom stockroom() {
        return stockroom;
    }

    /** 公共仓库：口粮、盐、工钱、集市、价格……凡是整个聚落的账都只看它。 */
    public Store store(ServerLevel level) {
        return open != null ? open : new Store(level, this, null, new HashSet<>());
    }

    /** 离 pos 最近的那处仓库：立在外头工地上的牌子用工地的。 */
    public Store storeNear(ServerLevel level, BlockPos pos) {
        List<Store> near = stores(level, pos, pos);
        return near.isEmpty() ? store(level) : near.getFirst();
    }

    /** flag 那面旗所在的那处仓库。 */
    Store store(ServerLevel level, @Nullable BlockPos flag) {
        return flag == null || contains(flag) ? store(level) : new Store(level, this, flag, new HashSet<>());
    }

    /** 从 from 走得到的仓库，离 station 近的在前。两面旗都够得着的容器只算在前一处。 */
    List<Store> stores(ServerLevel level, BlockPos station, BlockPos from) {
        List<BlockPos> flags = storageFlags.stream().filter(flag -> Awake.joined(level, from, flag))
                .sorted(Comparator.comparingDouble(flag -> flag.distSqr(station))).toList();
        // All the flags at home are one store: it stands where the first of them stands in the list, and he walks to the one nearest to him.
        BlockPos first = flags.stream().filter(this::contains).findFirst().orElse(null);
        BlockPos nearest = flags.stream().filter(this::contains).min(Comparator.comparingDouble(flag -> flag.distSqr(from))).orElse(null);
        Set<BlockPos> seen = new HashSet<>();
        return flags.stream().filter(flag -> flag.equals(first) || !contains(flag)).map(flag -> new Store(level, this, flag.equals(first) ? nearest : flag, seen)).toList();
    }

    List<BlockPos> homeFlags() {
        return storageFlags.stream().filter(this::contains).toList();
    }

    interface OpenStore extends AutoCloseable {
        @Override
        void close();
    }

    /** 一连算许多天，公共仓库的箱子只找一遍：关上以前 {@link #store} 给的都是这一个。 */
    OpenStore openStore(ServerLevel level) {
        open = store(level);
        open.settleFood();
        return () -> open = null;
    }

    /** 公共仓库的余粮，按人·日。 */
    public double rationDays(ServerLevel level) {
        long today = Settlements.day(level);
        return SettlerRules.rationDays(foodBuffer + store(level).stacks().filter(stack -> edible(level, stack, today))
                .mapToInt(stack -> Store.nutrition(stack) * stack.getCount()).sum());
    }

    /** 公共仓库里有几种食物。 */
    int foodKinds(ServerLevel level) {
        long today = Settlements.day(level);
        return (int) store(level).stacks().filter(stack -> edible(level, stack, today)).map(ItemStack::getItem).distinct().count();
    }

    /** 到 day 那天还吃得的食物。坏了的没人吃，也不算余粮。 */
    private static boolean edible(ServerLevel level, ItemStack stack, long day) {
        return Store.nutrition(stack) > 0 && !(com.trtr.life.Perishables.enabled(level) && com.trtr.life.Perishables.spoiledOn(stack, day));
    }

    /**
     * 吃掉 day 那天的一份口粮：一件一件取食物，凑够 {@link SettlerRules#RATION_NUTRITION} 点，多出的留给下一份。
     * 先吃快坏的，坏了的不吃。
     */
    boolean eatRation(ServerLevel level, long day) {
        setDirty();
        while (foodBuffer < SettlerRules.RATION_NUTRITION) {
            List<ItemStack> food = store(level).takeFirst(stack -> edible(level, stack, day),
                    Comparator.comparingLong(stack -> com.trtr.life.Perishables.daysLeft(stack, day)));
            if (food.isEmpty()) return false;
            foodBuffer += Store.nutrition(food.getFirst());
            com.trtr.life.LatrineBlock.eaten(level, center, food.getFirst(), true);
        }
        foodBuffer -= SettlerRules.RATION_NUTRITION;
        return true;
    }

    /** 把两面路线旗连成一条路线（各自原来的线先断开）。 */
    public void link(BlockPos a, BlockPos b) {
        unlink(a);
        unlink(b);
        routes.put(a.immutable(), b.immutable());
        routes.put(b.immutable(), a.immutable());
        setDirty();
    }

    public void unlink(BlockPos flag) {
        BlockPos other = routes.remove(flag);
        runs.remove(flag);
        bound.remove(flag);
        if (other != null) {
            routes.remove(other);
            setDirty();
        }
    }

    /** 一个来回：去的时候、回来的时候各运了多少千克，花了多少刻。 */
    public record Run(double kgOut, double kgBack, long ticks) {}

    private final Map<BlockPos, Run> runs = new HashMap<>();

    void logRun(BlockPos flag, Run run) {
        runs.put(flag.immutable(), run);
        setDirty();
    }

    /** 这条线最近走完的一个来回；没走过返回 null。 */
    @Nullable
    public Run lastRun(BlockPos flag) {
        return runs.get(flag);
    }

    /** 这面路线旗的另一头；没连返回 null。 */
    @org.jetbrains.annotations.Nullable
    public BlockPos routeEnd(BlockPos flag) {
        return routes.get(flag);
    }

    /** 行商欠着聚落的：卖给他们的东西还没换成货的那部分。 */
    public double credit() {
        return credit;
    }

    public void addCredit(double amount) {
        credit = Math.max(0, credit + amount);
        setDirty();
    }

    /**
     * 这个玩家在这里做买卖用的账（docs/021 六）：建立者和授权名单里的人用聚落的公账，别人各用各的私账。
     * 私账是聚落欠他的货：他往仓库里卖了多少，就能从仓库里拿回多少，动不了聚落在外面的账。
     */
    public double balance(UUID player) {
        return canManage(player) ? credit : balances.getOrDefault(player, 0.0);
    }

    public void addBalance(UUID player, double amount) {
        if (canManage(player)) return; // the left hand does not owe the right
        double left = Math.max(0, balances.getOrDefault(player, 0.0) + amount);
        if (left <= 1e-9) balances.remove(player); else balances.put(player, left);
        setDirty();
    }

    /** 某种物品近期的日均消耗。 */
    public double consumption(String item) {
        return consumption.getOrDefault(item, 0.0) * (1 - CONSUMPTION_DECAY);
    }

    public void recordConsumption(String item, int count) {
        if (count > 0) {
            consumption.merge(item, (double) count, Double::sum);
            setDirty();
        }
    }

    public int moralePenalty() {
        return moralePenalty;
    }

    /** 有居民重伤致死。 */
    public void mourn() {
        moralePenalty += SettlerRules.DEATH_PENALTY;
        setDirty();
    }

    long lastDay() {
        return lastDay;
    }

    long lastArrivalDay() {
        return lastArrivalDay;
    }

    long lastTraderDay() {
        return lastTraderDay;
    }

    void setLastDay(long day) {
        lastDay = day;
        setDirty();
    }

    void setLastArrivalDay(long day) {
        lastArrivalDay = day;
        setDirty();
    }

    void setLastTraderDay(long day) {
        lastTraderDay = day;
        setDirty();
    }

    /** 一天过去：消耗记录衰减，哀悼减轻。 */
    void endDay() {
        consumption.replaceAll((item, amount) -> amount * CONSUMPTION_DECAY);
        consumption.values().removeIf(amount -> amount < 0.01);
        moralePenalty = Math.max(0, moralePenalty - SettlerRules.PENALTY_RECOVERY_PER_DAY);
        setDirty();
    }

    double saltDebt() {
        return saltDebt;
    }

    void setSaltDebt(double debt) {
        saltDebt = debt;
        setDirty();
    }

    /** 发给居民的比该发的多出来的：零头找不开，留到下次。负的是仓库里没地方收他们买东西付的钱。 */
    double wagePool() {
        return wagePool;
    }

    void setWagePool(double value) {
        wagePool = value;
        setDirty();
    }

    CompoundTag save(net.minecraft.core.HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("id", id);
        tag.put("center", NbtUtils.writeBlockPos(center));
        tag.putUUID("owner", owner);
        tag.put("authorised", uuids(authorised));
        tag.put("residents", uuids(residents));
        ListTag flags = new ListTag();
        storageFlags.forEach(pos -> flags.add(NbtUtils.writeBlockPos(pos)));
        tag.put("storage", flags);
        CompoundTag used = new CompoundTag();
        consumption.forEach(used::putDouble);
        tag.put("consumption", used);
        ListTag lines = new ListTag();
        routes.forEach((from, to) -> {
            CompoundTag line = new CompoundTag();
            line.put("from", NbtUtils.writeBlockPos(from));
            line.put("to", NbtUtils.writeBlockPos(to));
            lines.add(line);
        });
        tag.put("routes", lines);
        ListTag posts = new ListTag();
        stations.forEach(pos -> posts.add(NbtUtils.writeBlockPos(pos)));
        tag.put("stations", posts);
        CompoundTag accounts = new CompoundTag();
        balances.forEach((player, amount) -> accounts.putDouble(player.toString(), amount));
        tag.put("balances", accounts);
        ListTag posted = new ListTag();
        for (Order order : orders) {
            if (order.goods.isEmpty()) continue;
            CompoundTag line = new CompoundTag();
            line.putUUID("seller", order.seller);
            line.put("goods", order.goods.save(registries));
            line.putDouble("each", order.each);
            posted.add(line);
        }
        tag.put("orders", posted);
        CompoundTag worn = new CompoundTag();
        this.used.forEach((need, value) -> worn.putDouble(need.key(), value));
        tag.put("used", worn);
        if (soapDebt != 0) tag.putDouble("soap_debt", soapDebt);
        tag.putBoolean("market", market);
        tag.put("people", people.save(registries));
        ListTag known = new ListTag();
        for (Tie tie : ties) {
            CompoundTag each = new CompoundTag();
            each.putInt("town", tie.town.id());
            if (tie.land != null) each.put("land_way", save(tie.land));
            if (tie.water != null) each.put("water_way", save(tie.water));
            each.put("news", tie.news);
            known.add(each);
        }
        tag.put("ties", known);
        ListTag roads = new ListTag();
        bound.forEach((flag, town) -> {
            CompoundTag each = new CompoundTag();
            each.putLong("flag", flag.asLong());
            each.putInt("town", town);
            roads.add(each);
        });
        tag.put("bound", roads);
        tag.put("stockroom", stockroom.save(registries));
        ListTag trips = new ListTag();
        runs.forEach((flag, run) -> {
            CompoundTag each = new CompoundTag();
            each.putLong("flag", flag.asLong());
            each.putDouble("out", run.kgOut());
            each.putDouble("back", run.kgBack());
            each.putLong("ticks", run.ticks());
            trips.add(each);
        });
        tag.put("runs", trips);
        ListTag clocks = new ListTag();
        watches.forEach(watch -> clocks.add(watch.save()));
        tag.put("watches", clocks);
        ListTag lecterns = new ListTag();
        desks.values().forEach(desk -> lecterns.add(desk.save()));
        tag.put("desks", lecterns);
        tag.putInt("rations_apart", rationsApart);
        tag.putInt("wages_apart", wagesApart);
        tag.putInt("radius", radius);
        tag.putLong("last_day", lastDay);
        tag.putLong("last_arrival", lastArrivalDay);
        tag.putLong("last_trader", lastTraderDay);
        tag.putDouble("credit", credit);
        tag.putInt("food_buffer", foodBuffer);
        tag.putDouble("salt_debt", saltDebt);
        tag.putDouble("wage_pool", wagePool);
        tag.putInt("morale_penalty", moralePenalty);
        return tag;
    }

    private static CompoundTag save(Way way) {
        CompoundTag tag = new CompoundTag();
        tag.putDouble("wild", way.wild());
        tag.putDouble("earth", way.earth());
        tag.putDouble("gravel", way.gravel());
        tag.putDouble("paved", way.paved());
        tag.putDouble("rail", way.rail());
        tag.putDouble("water", way.water());
        return tag;
    }

    @Nullable
    private static Way loadWay(CompoundTag tag, String key) {
        CompoundTag way = tag.getCompound(key);
        return way.isEmpty() ? null : new Way(way.getDouble("wild"), way.getDouble("earth"), way.getDouble("gravel"), way.getDouble("paved"),
                way.getDouble("rail"), way.getDouble("water"));
    }

    /** @param towns 存档里的邻镇；旧存档里还记在聚落名下的，搬到这里去 */
    static Settlement load(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries, List<Town> towns) {
        BlockPos center = NbtUtils.readBlockPos(tag, "center").orElse(BlockPos.ZERO);
        Settlement settlement = new Settlement(tag.getInt("id"), center, tag.getUUID("owner"), tag.getLong("last_day"));
        readUuids(tag.getList("authorised", Tag.TAG_INT_ARRAY), settlement.authorised);
        readUuids(tag.getList("residents", Tag.TAG_INT_ARRAY), settlement.residents);
        ListTag flags = tag.getList("storage", Tag.TAG_INT_ARRAY);
        for (int i = 0; i < flags.size(); i++) {
            int[] xyz = flags.getIntArray(i);
            if (xyz.length == 3) settlement.storageFlags.add(new BlockPos(xyz[0], xyz[1], xyz[2]));
        }
        CompoundTag used = tag.getCompound("consumption");
        for (String item : used.getAllKeys()) {
            settlement.consumption.put(item, used.getDouble(item));
        }
        ListTag lines = tag.getList("routes", Tag.TAG_COMPOUND);
        for (int i = 0; i < lines.size(); i++) {
            BlockPos from = NbtUtils.readBlockPos(lines.getCompound(i), "from").orElse(null);
            BlockPos to = NbtUtils.readBlockPos(lines.getCompound(i), "to").orElse(null);
            if (from != null && to != null) settlement.routes.put(from, to);
        }
        ListTag posts = tag.getList("stations", Tag.TAG_INT_ARRAY);
        for (int i = 0; i < posts.size(); i++) {
            int[] xyz = posts.getIntArray(i);
            if (xyz.length == 3) settlement.stations.add(new BlockPos(xyz[0], xyz[1], xyz[2]));
        }
        CompoundTag accounts = tag.getCompound("balances");
        for (String key : accounts.getAllKeys()) {
            try {
                settlement.balances.put(UUID.fromString(key), accounts.getDouble(key));
            } catch (IllegalArgumentException ignored) {
                // not a player id
            }
        }
        ListTag posted = tag.getList("orders", Tag.TAG_COMPOUND);
        for (int i = 0; i < posted.size(); i++) {
            CompoundTag line = posted.getCompound(i);
            net.minecraft.world.item.ItemStack goods = net.minecraft.world.item.ItemStack.parseOptional(registries, line.getCompound("goods"));
            if (!goods.isEmpty() && line.hasUUID("seller")) {
                settlement.orders.add(new Order(line.getUUID("seller"), goods, line.getDouble("each")));
            }
        }
        for (Need need : Need.values()) {
            double value = tag.getCompound("used").getDouble(need.key());
            if (value != 0) settlement.used.put(need, value);
        }
        settlement.market = tag.getBoolean("market");
        settlement.soapDebt = tag.getDouble("soap_debt");
        settlement.people.load(tag.getList("people", Tag.TAG_COMPOUND), registries);
        ListTag known = tag.getList("ties", Tag.TAG_COMPOUND);
        if (tag.contains("town")) known.add(tag.copy()); // from a save with one neighbour only: it stood in the settlement's own tag
        for (Tag entry : known) {
            CompoundTag each = (CompoundTag) entry;
            towns.stream().filter(town -> town.id() == each.getInt("town")).findFirst().map(Tie::new).ifPresent(tie -> {
                tie.land = loadWay(each, "land_way");
                tie.water = loadWay(each, "water_way");
                tie.news = each.getCompound("news").copy();
                settlement.ties.add(tie);
            });
        }
        if (tag.contains("neighbour")) {
            Town old = Town.migrate(towns.stream().mapToInt(Town::id).max().orElse(0) + 1, tag.getCompound("neighbour"));
            towns.add(old);
            settlement.ties.add(new Tie(old));
        }
        for (Tag entry : tag.getList("bound", Tag.TAG_COMPOUND)) settlement.bound.put(BlockPos.of(((CompoundTag) entry).getLong("flag")), ((CompoundTag) entry).getInt("town"));
        settlement.stockroom.load(tag.getCompound("stockroom"), registries);
        for (Tag entry : tag.getList("runs", Tag.TAG_COMPOUND)) {
            CompoundTag each = (CompoundTag) entry;
            settlement.runs.put(BlockPos.of(each.getLong("flag")), new Run(each.getDouble("out"), each.getDouble("back"), each.getLong("ticks")));
        }
        for (Tag watch : tag.getList("watches", Tag.TAG_COMPOUND)) settlement.watches.add(Watch.load((CompoundTag) watch));
        for (Tag each : tag.getList("desks", Tag.TAG_COMPOUND)) {
            Desk desk = Desk.load((CompoundTag) each);
            settlement.desks.put(desk.pos(), desk);
        }
        settlement.rationsApart = tag.getInt("rations_apart");
        settlement.wagesApart = tag.getInt("wages_apart");
        settlement.radius = tag.contains("radius") ? tag.getInt("radius") : DEFAULT_RADIUS;
        settlement.lastArrivalDay = tag.getLong("last_arrival");
        settlement.lastTraderDay = tag.getLong("last_trader");
        settlement.credit = tag.getDouble("credit");
        settlement.foodBuffer = tag.getInt("food_buffer");
        settlement.saltDebt = tag.getDouble("salt_debt");
        settlement.wagePool = tag.getDouble("wage_pool");
        settlement.moralePenalty = tag.getInt("morale_penalty");
        return settlement;
    }

    private static ListTag uuids(Set<UUID> values) {
        ListTag list = new ListTag();
        values.forEach(value -> list.add(NbtUtils.createUUID(value)));
        return list;
    }

    private static void readUuids(ListTag list, Set<UUID> into) {
        for (Tag entry : list) {
            into.add(NbtUtils.loadUUID(entry));
        }
    }
}
