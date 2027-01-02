package com.trtr.settler;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.trtr.civ.Civilization;
import com.trtr.compat.api.Climate;
import com.trtr.geology.GeoOres;
import com.trtr.geology.GeologyWorld;
import com.trtr.life.Perishables;
import com.trtr.process.AirTemperature;
import com.trtr.process.Freshness;
import com.trtr.process.Hoard;
import com.trtr.process.HouseholdRules;
import com.trtr.process.HouseholdRules.Need;
import com.trtr.process.Ores;
import com.trtr.process.SettlerRules;
import com.trtr.process.TownLedger;
import com.trtr.process.geo.DepositInstance;
import com.trtr.process.geo.DepositType;
import com.trtr.process.geo.OreType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * 邻镇怎么过日子、怎么做买卖（docs/021 邻近聚落）。账在 {@link TownLedger}，这里把它接到世界上：
 *
 * <ul>
 * <li><b>它本来就在那里。</b>聚落立起来的那天，八百到一千五百格外已经有一座镇子；位置由世界种子定，几家聚落挨着同一座就共用它。
 * 做不做得成买卖，看路走不走得通、运不运得起、它要不要你的货，不看人口和文明等级。</li>
 * <li><b>靠什么过活由地定</b>：周围 {@value #PROSPECT_RANGE} 格内最近的矿床是主业，矿挖完就没了；第二近的矿和当地水土养得出来的是副业，
 * 一共 {@value #GOODS} 样。养得活几口人，看地肥不肥。</li>
 * <li><b>每天一步</b>，不管有没有加载。</li>
 * <li>玩家走近了才盖起房子（{@link Village}），仓里的货真的摆在桶里：谁拿走、谁放进去，账上都跟着变（{@link #layOut}）。</li>
 * </ul>
 */
public final class Towns {
    public static final int PROSPECT_RANGE = 256;
    /** 一座镇子一共出产几样。 */
    public static final int GOODS = 3;
    /** 一张没见过的配料单，他们肯出多少。 */
    public static final double SHEET_VALUE = 20;
    /** 立账时人均攒着这么多天口粮的钱。 */
    private static final double SAVINGS = 5;
    /** 种粮的村子出这个。 */
    static final String FARM_GOOD = "minecraft:wheat";

    // ---- 哪一座

    /** 这处聚落挨着的镇子：有现成的就认它，没有就在八百到一千五百格外找一处落脚。 */
    public static Town link(ServerLevel level, Settlement settlement) {
        if (settlement.neighbour() != null) return settlement.neighbour();
        SettlementData data = SettlementData.get(level);
        Town town = data.towns().stream().filter(each -> flat(each.pos(), settlement.center()) <= SettlerRules.NEIGHBOUR_MAX_DISTANCE)
                .min(java.util.Comparator.comparingDouble(each -> flat(each.pos(), settlement.center()))).orElse(null);
        if (town == null) {
            BlockPos pos = site(level, data, settlement);
            town = data.addTown(pos, goodsAt(level, pos));
        }
        settlement.setNeighbour(town);
        return town;
    }

    // ---- 镇子外头还有镇子

    /** 世上的镇子疏密差不多：这么大一格里有一座，立在哪儿由世界种子定。 */
    private static final int SPACING = 1024;

    /**
     * 从 town 那儿听说它四周的镇子，离自家近的先说，最多说 most 座：到过那里的人什么都打听得到，路过的行商只提一座。
     * 认识一座，才听得说它外头的；走多远、认识多少座都行，运不运得起是另一回事。
     */
    static void hear(ServerLevel level, Settlement settlement, Town town, int most) {
        around(level, settlement, town).stream().filter(each -> !settlement.knows(each))
                .sorted(java.util.Comparator.comparingDouble(each -> flat(each.pos(), settlement.center()))).limit(most).forEach(each -> {
                    settlement.meet(each);
                    MutableComponent goods = Component.empty();
                    for (String good : each.goods()) {
                        if (!goods.getSiblings().isEmpty()) goods.append(Component.translatable("message.trtr.list_comma"));
                        goods.append(stackOf(good).getHoverName());
                    }
                    Settlements.notify(level, settlement, Component.translatable("message.trtr.town_heard", name(town), name(each), each.pos().getX(), each.pos().getZ(),
                            (int) flat(each.pos(), settlement.center()), goods));
                });
    }

    /** town 四周的镇子；还没有人提起过的，这时才在世界里记下来。 */
    private static List<Town> around(ServerLevel level, Settlement settlement, Town town) {
        SettlementData data = SettlementData.get(level);
        int cellX = Math.floorDiv(town.pos().getX(), SPACING), cellZ = Math.floorDiv(town.pos().getZ(), SPACING);
        for (int x = cellX - 1; x <= cellX + 1; x++) {
            for (int z = cellZ - 1; z <= cellZ + 1; z++) {
                BlockPos pos = site(level, x, z);
                if (pos == null || flat(pos, town.pos()) > SettlerRules.NEIGHBOUR_MAX_DISTANCE || level.isLoaded(pos)) continue; // whoever is there can see that there is none
                if (data.nearest(pos, 2 * Settlements.MIN_SPACING) != null || data.towns().stream().anyMatch(each -> flat(each.pos(), pos) < SettlerRules.NEIGHBOUR_MIN_DISTANCE)) continue;
                data.addTown(pos, goodsAt(level, pos));
            }
        }
        return data.towns().stream().filter(each -> each != town && flat(each.pos(), town.pos()) <= SettlerRules.NEIGHBOUR_MAX_DISTANCE).toList();
    }

    /** 这一格里的镇子立在哪儿；全是水的返回 null。 */
    @Nullable
    private static BlockPos site(ServerLevel level, int cellX, int cellZ) {
        RandomSource random = RandomSource.create(level.getSeed() ^ net.minecraft.world.level.ChunkPos.asLong(cellX, cellZ) * 0x9E3779B97F4A7C15L);
        for (int attempt = 0; attempt < 8; attempt++) {
            BlockPos pos = new BlockPos(cellX * SPACING + random.nextInt(SPACING), level.getSeaLevel(), cellZ * SPACING + random.nextInt(SPACING));
            if (dry(level, pos)) return pos;
        }
        return null;
    }

    private static boolean dry(ServerLevel level, BlockPos pos) {
        var biome = level.getBiome(pos.atY(level.getMaxBuildHeight() - 1)); // from the generator: the chunk need not be there
        return !biome.is(BiomeTags.IS_OCEAN) && !biome.is(BiomeTags.IS_RIVER);
    }

    private static final int FIRST_NAMES = 16, LAST_NAMES = 12;

    /** 镇子叫什么：由它的位置定，走到哪儿都是同一个名字。 */
    public static Component name(Town town) {
        RandomSource random = RandomSource.create(town.pos().asLong() * 0x9E3779B97F4A7C15L);
        return Component.translatable("town.trtr.name", Component.translatable("town.trtr.name.first." + random.nextInt(FIRST_NAMES)),
                Component.translatable("town.trtr.name.last." + random.nextInt(LAST_NAMES)));
    }

    private static double flat(BlockPos a, BlockPos b) {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
    }

    /** 位置由世界种子和聚落的位置定，同一个世界、同一处聚落总是同一处；避开海和别人家。 */
    private static BlockPos site(ServerLevel level, SettlementData data, Settlement settlement) {
        BlockPos center = settlement.center();
        RandomSource random = RandomSource.create(level.getSeed() ^ center.asLong() * 0x9E3779B97F4A7C15L);
        BlockPos pos = center;
        for (int attempt = 0; attempt < 32; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2;
            int distance = SettlerRules.NEIGHBOUR_MIN_DISTANCE
                    + random.nextInt(SettlerRules.NEIGHBOUR_MAX_DISTANCE - SettlerRules.NEIGHBOUR_MIN_DISTANCE + 1);
            pos = new BlockPos(center.getX() + (int) Math.round(Math.cos(angle) * distance), center.getY(),
                    center.getZ() + (int) Math.round(Math.sin(angle) * distance));
            if (dry(level, pos) && data.nearest(pos, 2 * Settlements.MIN_SPACING) == null) break;
        }
        return pos;
    }

    /** 这个位置的镇子出产什么，主业在前。 */
    static List<String> goodsAt(ServerLevel level, BlockPos pos) {
        List<String> goods = new ArrayList<>(ores(level, pos).stream().limit(2).toList());
        for (String local : Village.localGoods(level, pos)) {
            if (goods.size() < GOODS && !goods.contains(local) && !stackOf(local).isEmpty()) goods.add(local);
        }
        return goods;
    }

    /** 这个位置的主业：最近的矿床的主矿的物品 id；周围没有矿床的靠水土吃饭，平原上就是种麦子。 */
    public static String speciality(ServerLevel level, BlockPos pos) {
        return goodsAt(level, pos).getFirst();
    }

    /** 周围的矿床，由近到远。 */
    private static List<DepositInstance> deposits(ServerLevel level, BlockPos pos) {
        return GeologyWorld.of(level).field().intersecting(pos.getX() - PROSPECT_RANGE,
                pos.getZ() - PROSPECT_RANGE, pos.getX() + PROSPECT_RANGE, pos.getZ() + PROSPECT_RANGE).stream()
                .sorted(java.util.Comparator.comparingDouble((DepositInstance deposit) -> deposit.horizontalDistance(pos.getX(), pos.getZ()))).toList();
    }

    private static List<String> ores(ServerLevel level, BlockPos pos) {
        return deposits(level, pos).stream().map(deposit -> goodOf(deposit.type())).filter(java.util.Objects::nonNull).distinct().toList();
    }

    /** 一种矿床的主矿对应的物品 id：第一个带里权重最大的那种矿的方块物品；没有可卖的物品返回 null。 */
    @Nullable
    public static String goodOf(DepositType type) {
        DepositType.OreEntry main = null;
        for (DepositType.Zone zone : type.zones()) {
            for (DepositType.OreEntry ore : zone.ores()) {
                if (main == null || ore.weight() > main.weight()) main = ore;
            }
            if (main != null) break;
        }
        if (main == null) return null;
        ResourceLocation id = ResourceLocation.tryParse(main.block());
        return id != null && BuiltInRegistries.ITEM.get(id) != Items.AIR ? id.toString() : null;
    }

    /** 一件出产。矿石方块对应的是带成分的中等品位矿块时，给矿块。 */
    public static ItemStack stackOf(String good) {
        ResourceLocation id = ResourceLocation.tryParse(good);
        Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
        if (item == Items.AIR) return new ItemStack(Items.WHEAT);
        OreType ore = OreType.ofBlock(good);
        return ore == null ? new ItemStack(item) : GeoOres.drop(ore, Ores.Grade.MEDIUM);
    }

    // ---- 立账

    /** 抽这么多点估一座矿床里有多少矿。 */
    private static final int SAMPLES = 20_000;

    /** 这座矿床里大约有多少块这种矿：在它的包围盒里抽点数一数。 */
    private static double reserve(DepositInstance deposit, String block) {
        int low = deposit.minY(deposit.surfaceY()), high = deposit.maxY(deposit.surfaceY());
        int wide = deposit.maxX() - deposit.minX() + 1, deep = deposit.maxZ() - deposit.minZ() + 1, tall = Math.max(1, high - low + 1);
        RandomSource random = RandomSource.create(deposit.seed());
        int hits = 0;
        for (int i = 0; i < SAMPLES; i++) {
            DepositInstance.Sample sample = deposit.sample(deposit.minX() + random.nextInt(wide), low + random.nextInt(tall),
                    deposit.minZ() + random.nextInt(deep), deposit.surfaceY());
            if (sample != null && sample.block().equals(block)) hits++;
        }
        return Math.max(1, Math.round(hits / (double) SAMPLES * wide * deep * tall));
    }

    /** 它的账；头一次用到时立起来：几口人看地养得活多少，矿有多少看矿床。 */
    public static TownLedger ledger(ServerLevel level, Town town) {
        if (town.ledger != null) return town.ledger;
        BlockPos pos = town.pos();
        if (town.goods().size() == 1) { // from a save made when a neighbour had one speciality only
            List<String> goods = new ArrayList<>(town.goods());
            for (String other : goodsAt(level, pos)) if (goods.size() < GOODS && !goods.contains(other)) goods.add(other);
            town.setGoods(goods);
        }
        RandomSource random = RandomSource.create(level.getSeed() ^ pos.asLong());
        double land = 30 * Village.fertility(level, pos);
        int people = (int) Math.min(land, 20 + random.nextInt(21));
        List<DepositInstance> deposits = deposits(level, pos);
        List<TownLedger.Line> lines = new ArrayList<>();
        for (String good : town.goods()) {
            DepositInstance seam = deposits.stream().filter(deposit -> good.equals(goodOf(deposit.type()))).findFirst().orElse(null);
            double reserve = seam == null ? Double.POSITIVE_INFINITY : reserve(seam, good);
            if (seam != null) town.seams.put(good, new Town.Seam(seam.seed(), reserve));
            lines.add(new TownLedger.Line(good, reserve, 0));
        }
        TownLedger ledger = new TownLedger(people, (int) Math.ceil(people / HouseholdRules.HOUSEHOLD) + 2, land, lines);
        ledger.setSheets(town.technology());
        ledger.settleIn(market(level, town));
        ItemStack coin = new ItemStack(SettlerModule.COIN.get());
        double each = Coins.value(coin, civ(level));
        if (each > 0) {
            coin.setCount((int) Math.round(people * SAVINGS / each));
            town.purse.put(coin);
        }
        town.ledger = ledger;
        town.day = Settlements.day(level);
        SettlementData.get(level).setDirty();
        return ledger;
    }

    private static int civ(ServerLevel level) {
        return Civilization.level(level);
    }

    /** 那一带此刻这个季节平均多冷。那里不用加载。 */
    private static double outdoorK(ServerLevel level, BlockPos pos) {
        int y = level.getSeaLevel();
        return AirTemperature.meanK(level.getBiome(pos.atY(y)).value().getBaseTemperature(), y) + Climate.seasonK(level, pos.atY(y));
    }

    static TownLedger.Market market(ServerLevel level, Town town) {
        int civ = civ(level);
        double outdoorK = outdoorK(level, town.pos());
        java.util.Map<String, Double> values = new java.util.HashMap<>();
        java.util.EnumMap<Need, Double> uses = new java.util.EnumMap<>(Need.class);
        return new TownLedger.Market() {
            @Override
            public double value(String good) {
                return values.computeIfAbsent(good, key -> Prices.base(stackOf(key), civ));
            }

            @Override
            public double perPersonDay(Need need) {
                return uses.computeIfAbsent(need, key -> Uses.perPersonDay(key, outdoorK, civ));
            }

            @Override
            public double keeps(String good) {
                return daysLeft(level, stackOf(good));
            }

            @Override
            public double ordered(String good) {
                return town.orders.stream().filter(order -> order.good().equals(good)).mapToInt(Town.Order::count).sum();
            }

            @Override
            public double ageing() {
                return Freshness.rate(outdoorK);
            }

            @Override
            public TownLedger.Use ownUse(String good) {
                return Uses.of(stackOf(good), civ).stream().filter(use -> use.need() != Need.TOOLS && perPersonDay(use.need()) > 0).findFirst().orElse(null);
            }
        };
    }

    /** 这一件还能放几天，和箱子里的食物同一条规则；不会坏的是正无穷。 */
    static double daysLeft(ServerLevel level, ItemStack stack) {
        long left = Perishables.enabled(level) ? Perishables.daysLeft(stack, Perishables.today(level)) : Long.MAX_VALUE;
        return left == Long.MAX_VALUE ? Hoard.FOREVER : left;
    }

    /** 一件还能放 left 天的出产：制作日照着写。 */
    private static ItemStack stackOf(ServerLevel level, String good, double left) {
        ItemStack stack = stackOf(good);
        Freshness.Kind kind = Perishables.kind(stack);
        if (kind != null && left != Hoard.FOREVER) {
            stack.set(com.trtr.life.LifeModule.MADE_DAY.get(), Perishables.today(level) - kind.shelfLifeDays() + (long) Math.floor(left));
        }
        return stack;
    }

    /** 把账算到 day 这一天：隔了几天就补几天。 */
    public static void settle(ServerLevel level, Town town, long day) {
        TownLedger ledger = ledger(level, town);
        if (day <= town.day) return;
        reconcile(level, town);
        for (TownLedger.Line line : ledger.lines()) { // from a save that did not write down which deposit they dig
            if (!Double.isFinite(line.reserve()) || town.seams.containsKey(line.good())) continue;
            deposits(level, town.pos()).stream().filter(deposit -> line.good().equals(goodOf(deposit.type()))).findFirst()
                    .ifPresent(deposit -> town.seams.put(line.good(), new Town.Seam(deposit.seed(), Math.max(line.reserve(), reserve(deposit, line.good())))));
        }
        TownLedger.Market market = market(level, town);
        for (; town.day < day; town.day++) {
            ledger.day(market);
            Contracts.expire(level, town, town.day + 1);
            town.orders.removeIf(order -> order.until() <= town.day);
        }
        reconcile(level, town);
        Workings.publish(level);
        SettlementData.get(level).setDirty();
    }

    // ---- 买卖

    /** 买它一件这样的出产要多少；卖完了返回 NaN。自己上门去买，不含运费。 */
    public static double ask(ServerLevel level, Town town, String good) {
        return ledger(level, town).ask(good, market(level, town));
    }

    /** 仓里有几件整的。 */
    public static int stock(ServerLevel level, Town town, String good) {
        return ledger(level, town).lines().stream().filter(line -> line.good().equals(good)).mapToInt(line -> (int) Math.floor(line.stock())).sum();
    }

    /** 它付得出多少：钱袋里的币，加上仓里的货（按最贱的时候算），减去已经欠着人家的、签了合同留着的。 */
    public static double means(ServerLevel level, Town town) {
        TownLedger.Market market = market(level, town);
        double goods = ledger(level, town).lines().stream().mapToDouble(line -> Math.floor(line.stock()) * market.value(line.good())).filter(Double::isFinite).sum();
        return Math.max(0, town.purse.value(civ(level)) + 0.5 * goods - town.owed.values().stream().mapToDouble(Double::doubleValue).sum()
                - Contracts.setAside(town));
    }

    /** 这一叠他们收几件、出多少：用得上的才要，够用了、付不起了就停。自己出产的不往回收。 */
    public static TownLedger.Bid bid(ServerLevel level, Town town, ItemStack stack) {
        if (stack.isEmpty() || Perishables.spoiled(stack, level) || town.goods().stream().anyMatch(good -> stackOf(good).is(stack.getItem()))) {
            return TownLedger.Bid.NONE;
        }
        int civ = civ(level);
        double value = Prices.base(stack, civ), means = means(level, town);
        TownLedger.Market market = market(level, town);
        TownLedger.Bid best = TownLedger.Bid.NONE;
        for (TownLedger.Use use : Uses.of(stack, civ)) {
            TownLedger.Bid bid = ledger(level, town).bid(use, value, stack.getCount(), means, daysLeft(level, stack), market);
            if (bid.total() > best.total()) best = bid;
        }
        return best;
    }

    /** 卖给他们：收下的从这一叠里扣掉，钱记在 who 名下。返回记了多少；一件不收返回 0。 */
    public static double sell(ServerLevel level, Town town, UUID who, ItemStack stack) {
        double earned;
        ChargeSheet sheet = stack.get(SettlerModule.SHEET.get());
        if (stack.is(SettlerModule.COIN.get())) {
            earned = Coins.value(stack, civ(level)) * stack.getCount();
            if (!(earned > 0)) return 0;
            town.purse.put(stack);
            stack.setCount(0);
        } else if (sheet != null) {
            // A sheet they do not have yet. One they already know is not worth carrying over again.
            if (means(level, town) < SHEET_VALUE || !town.learn(sheetHash(sheet))) return 0;
            earned = SHEET_VALUE;
            stack.shrink(1);
        } else {
            int before = stack.getCount();
            earned = Contracts.deliver(level, town, who, stack);
            TownLedger.Bid bid = bid(level, town, stack);
            if (bid.count() > 0) {
                town.ledger.buy(bid);
                stack.shrink(bid.count());
                earned += bid.total();
            }
            if (stack.getCount() == before) return 0;
        }
        town.owe(who, earned);
        SettlementData.get(level).setDirty();
        return earned;
    }

    /** 从他们那里买一件，钱从 who 名下扣。名下的不够、卖完了返回空。 */
    public static ItemStack buy(ServerLevel level, Town town, UUID who, String good) {
        reconcile(level, town);
        double price = ask(level, town, good);
        if (!com.trtr.process.TradeRules.canAfford(town.owed(who), price)) return ItemStack.EMPTY;
        double left = town.ledger.sell(good, 1).getFirst().left();
        town.owe(who, -price);
        reconcile(level, town);
        SettlementData.get(level).setDirty();
        return stackOf(level, good, left);
    }

    /** 用铸币结清欠 who 的：尽量付，付不尽的零头接着欠。 */
    public static List<ItemStack> payOut(ServerLevel level, Town town, UUID who) {
        List<ItemStack> paid = new ArrayList<>();
        int civ = civ(level);
        for (ItemStack coin = town.purse.draw(town.owed(who), civ); !coin.isEmpty(); coin = town.purse.draw(town.owed(who), civ)) {
            town.owe(who, -Coins.value(coin, civ));
            paid.add(coin);
        }
        SettlementData.get(level).setDirty();
        return paid;
    }

    /** 他们此刻缺这样东西，肯出钱。 */
    static boolean wants(ServerLevel level, Town town, ItemStack stack) {
        ChargeSheet sheet = stack.get(SettlerModule.SHEET.get());
        return sheet != null ? !town.knows(sheetHash(sheet)) && means(level, town) >= SHEET_VALUE : bid(level, town, stack).count() > 0;
    }

    /** 眼下最缺的几项。 */
    public static List<Need> wants(ServerLevel level, Town town) {
        return ledger(level, town).wants(market(level, town));
    }

    /** 一张配料单的内容哈希：同样的操作序列只能卖一次。 */
    public static int sheetHash(ChargeSheet sheet) {
        return sheet.hashCode();
    }

    // ---- 听说的消息

    /**
     * 那边眼下的情形，有人去过、或者行商从那边来，才带得回来：几百格外的事不会自己知道。聚落记着最近一次的。
     */
    static void bringNews(ServerLevel level, Settlement settlement, Town town) {
        TownLedger ledger = ledger(level, town);
        CompoundTag news = new CompoundTag();
        news.putLong("day", Settlements.day(level));
        news.putInt("people", ledger.people());
        news.putDouble("means", means(level, town));
        ListTag wants = new ListTag();
        wants(level, town).forEach(need -> wants.add(StringTag.valueOf(need.key())));
        news.put("wants", wants);
        ListTag goods = new ListTag();
        for (String good : town.goods()) {
            CompoundTag each = new CompoundTag();
            each.putString("good", good);
            each.putInt("count", stock(level, town, good));
            double price = ask(level, town, good);
            each.putDouble("price", Double.isFinite(price) ? price : 0);
            goods.add(each);
        }
        news.put("goods", goods);
        news.putIntArray("offers", Contracts.offers(level, town).stream().mapToInt(deal -> deal.terms().id()).toArray());
        settlement.setNews(town, news);
    }

    /** 听说那边货架上的一样：几件、一件多少钱。 */
    record Shelf(String good, int count, double price) {}

    static List<Shelf> heard(Settlement settlement, Town town) {
        List<Shelf> shelves = new ArrayList<>();
        for (Tag tag : settlement.news(town).getList("goods", Tag.TAG_COMPOUND)) {
            CompoundTag each = (CompoundTag) tag;
            shelves.add(new Shelf(each.getString("good"), each.getInt("count"), each.getDouble("price")));
        }
        return shelves;
    }

    /** 认识的镇子里哪几座出这样东西。 */
    public static List<Town> sellers(Settlement settlement, ItemStack stack) {
        return settlement.towns().stream().filter(town -> town.goods().stream().anyMatch(good -> stackOf(good).is(stack.getItem()))).toList();
    }

    /** 在 town 订着这样东西几件，还没取。 */
    public static int ordered(Settlement settlement, Town town, ItemStack stack) {
        return town.goods().stream().filter(good -> stackOf(good).is(stack.getItem())).mapToInt(good -> town.ordered(settlement.id(), good)).sum();
    }

    /** 把听来的 town 的消息写成两行；只听过名字的写它出什么。 */
    static List<Component> tell(ServerLevel level, Settlement settlement, Town town) {
        CompoundTag news = settlement.news(town);
        if (news.isEmpty()) {
            MutableComponent made = Component.empty();
            for (String good : town.goods()) {
                if (!made.getSiblings().isEmpty()) made.append(Component.translatable("message.trtr.list_comma"));
                made.append(stackOf(good).getHoverName());
            }
            return town == settlement.neighbour() ? List.of() : List.of(Component.translatable("message.trtr.town_rumour", name(town), town.pos().getX(), town.pos().getZ(), made));
        }
        MutableComponent goods = Component.empty(), wants = Component.empty();
        for (Shelf each : heard(settlement, town)) {
            if (!goods.getSiblings().isEmpty()) goods.append(Component.translatable("message.trtr.list_comma"));
            goods.append(Component.translatable("message.trtr.town_good", stackOf(each.good()).getHoverName(), each.count(), Trading.number(each.price())));
        }
        for (Tag need : news.getList("wants", Tag.TAG_STRING)) {
            if (!wants.getSiblings().isEmpty()) wants.append(Component.translatable("message.trtr.list_comma"));
            wants.append(Component.translatable("want.trtr." + need.getAsString()));
        }
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("message.trtr.town_news", Settlements.day(level) - news.getLong("day"), name(town), town.pos().getX(), town.pos().getZ(),
                news.getInt("people"), goods));
        lines.add(wants.getSiblings().isEmpty() ? Component.translatable("message.trtr.town_content")
                : Component.translatable("message.trtr.town_wants", wants, Trading.number(news.getDouble("means"))));
        for (Contracts.Deal deal : Contracts.heard(settlement, town)) {
            lines.add(Component.translatable("message.trtr.contract.offer", deal.sample().getHoverName(), deal.terms().count(), Trading.number(deal.terms().price())));
        }
        return lines;
    }

    // ---- 真实的地方（docs/021 邻近聚落）

    /** 玩家走到这个距离内，房子立起来。 */
    private static final int MATERIALISE_DISTANCE = 128;
    /** 小村占这么大：这一片都加载了才动工。 */
    static final int VILLAGE_RADIUS = 24;

    private static boolean loaded(ServerLevel level, BlockPos pos) {
        return level.hasChunksAt(pos.offset(-VILLAGE_RADIUS, 0, -VILLAGE_RADIUS), pos.offset(VILLAGE_RADIUS, 0, VILLAGE_RADIUS));
    }

    /** 有玩家走近没立起来的镇子、那一片也已经加载时，就地起一座小村；立起来的，把仓里的货和桶里的对一对。 */
    static void tend(ServerLevel level, Town town) {
        if (!loaded(level, town.pos())) return;
        if (town.materialised()) {
            layOut(level, town);
            return;
        }
        for (ServerPlayer player : level.players()) {
            if (flat(player.blockPosition(), town.pos()) <= MATERIALISE_DISTANCE) {
                materialise(level, town);
                return;
            }
        }
    }

    /** 村子在眼前的话，桶里和账上对一对。 */
    private static void reconcile(ServerLevel level, Town town) {
        if (town.materialised() && loaded(level, town.pos())) layOut(level, town);
    }

    /** 就地生成小村的方块和居民（{@link Village}）。地面取当时的地表高度；超平坦和真实地形都行。 */
    public static void materialise(ServerLevel level, Town town) {
        ledger(level, town);
        Village.build(level, town);
        town.setMaterialised();
        layOut(level, town);
        SettlementData data = SettlementData.get(level);
        data.setDirty();
        for (Settlement settlement : data.all()) {
            if (settlement.knows(town)) Settlements.notify(level, settlement, Component.translatable("message.trtr.neighbour_built", name(town)));
        }
    }

    /**
     * 桶里摆着的就是仓里的货。先看上次摆出去的少了几件（有人拿走、桶被砸了）还是多了几件（有人放进来），记到账上；
     * 再照账把桶添满或者收起来。会坏的按还能放几天一堆一堆摆，隔天重摆一次。
     */
    public static void layOut(ServerLevel level, Town town) {
        TownLedger ledger = ledger(level, town);
        if (town.shelves.isEmpty()) Village.findShelves(level, town);
        for (String good : town.goods()) {
            BlockPos at = town.shelves.get(good);
            if (at == null || !level.isLoaded(at)) continue;
            ItemStack sample = stackOf(good);
            Container barrel = level.getBlockEntity(at) instanceof Container container ? container : null;
            int present = barrel == null ? 0 : count(barrel, sample);
            int missing = town.laidOut.getOrDefault(good, 0) - present;
            if (missing > 0) ledger.sell(good, Math.min(missing, stock(level, town, good)));
            else if (missing < 0) ledger.put(good, -missing, daysLeft(level, sample));
            if (missing != 0) SettlementData.get(level).setDirty();
            if (barrel == null) {
                town.laidOut.remove(good);
                continue;
            }
            if (daysLeft(level, sample) == Hoard.FOREVER) fill(barrel, sample, stock(level, town, good) - present);
            else layOutByAge(level, barrel, good, ledger.lines().stream().filter(line -> line.good().equals(good)).findFirst().orElseThrow().hoard());
            town.laidOut.put(good, count(barrel, sample));
        }
    }

    /** 一批一堆，快坏的在前；零头并到后一批里，合起来正好是整件的数。 */
    private static void layOutByAge(ServerLevel level, Container barrel, String good, Hoard hoard) {
        ItemStack sample = stackOf(good);
        List<ItemStack> piles = new ArrayList<>();
        double carried = 0;
        for (Hoard.Batch batch : hoard.batches()) {
            double amount = batch.amount() + carried;
            int whole = (int) Math.floor(amount + 1e-9);
            carried = amount - whole;
            for (; whole > 0; whole -= sample.getMaxStackSize()) {
                piles.add(stackOf(level, good, batch.left()).copyWithCount(Math.min(whole, sample.getMaxStackSize())));
            }
        }
        for (int slot = 0; slot < barrel.getContainerSize(); slot++) {
            ItemStack there = barrel.getItem(slot);
            if (!there.isEmpty() && !same(there, sample)) continue; // something a visitor left there
            ItemStack pile = piles.isEmpty() ? ItemStack.EMPTY : piles.removeFirst();
            if (!ItemStack.matches(there, pile)) barrel.setItem(slot, pile);
        }
    }

    /** 是不是这样出产：看是什么东西、成分一不一样，不看哪天做的。 */
    private static boolean same(ItemStack stack, ItemStack sample) {
        return stack.is(sample.getItem()) && java.util.Objects.equals(stack.get(com.trtr.TRTRComponents.COMPOSITION.get()), sample.get(com.trtr.TRTRComponents.COMPOSITION.get()));
    }

    private static int count(Container barrel, ItemStack sample) {
        int count = 0;
        for (int slot = 0; slot < barrel.getContainerSize(); slot++) {
            if (same(barrel.getItem(slot), sample)) count += barrel.getItem(slot).getCount();
        }
        return count;
    }

    /** 多摆 more 件，摆满为止；负的就收回来。 */
    private static void fill(Container barrel, ItemStack sample, int more) {
        for (int slot = 0; slot < barrel.getContainerSize() && more != 0; slot++) {
            ItemStack there = barrel.getItem(slot);
            boolean same = same(there, sample);
            if (more > 0 && (there.isEmpty() || same)) {
                int added = Math.min(more, sample.getMaxStackSize() - there.getCount());
                if (added <= 0) continue;
                barrel.setItem(slot, (there.isEmpty() ? sample : there).copyWithCount(there.getCount() + added));
                more -= added;
            } else if (more < 0 && same) {
                int taken = Math.min(-more, there.getCount());
                barrel.setItem(slot, there.copyWithCount(there.getCount() - taken));
                more += taken;
            }
        }
    }

    /** 这一处是哪座镇子的地界；都不是返回 null。 */
    @Nullable
    static Town at(ServerLevel level, BlockPos pos) {
        return SettlementData.get(level).towns().stream().filter(town -> flat(town.pos(), pos) <= VILLAGE_RADIUS).findFirst().orElse(null);
    }

    private Towns() {}
}
