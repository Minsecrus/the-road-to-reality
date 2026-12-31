package com.trtr.settler;

import java.util.List;

import com.trtr.geology.GeoOres;
import com.trtr.geology.GeologyWorld;
import com.trtr.process.Ores;
import com.trtr.process.RoadRules;
import com.trtr.process.SettlerRules;
import com.trtr.process.TradeRules;
import com.trtr.process.geo.DepositInstance;
import com.trtr.process.geo.DepositType;
import com.trtr.process.geo.OreType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * 邻近聚落（docs/021 邻近聚落）：人口到 {@link SettlerRules#NEIGHBOUR_POPULATION} 后，在 800～1500 格外出现一个 AI 聚落。
 * 没人走近时只是聚落名下的一条记录——位置和出产；玩家走近了才盖起房子（{@link Village}）。
 *
 * <ul>
 * <li><b>专长由当地矿床决定</b>：问地质模块那个位置周围 {@value #PROSPECT_RANGE} 格内有哪些矿床
 * （{@code GeologyWorld.field().intersecting}，按世界种子算，不看区块），最近一个矿床的主矿是它的主业
 * （盐湖边的出盐，锡矿边的出锡石……），第二近的矿和当地水土养得出来的（林地的炭、山里的羊毛、海边的鱼盐……）是副业，
 * 一共 {@value #GOODS} 样。周围没有矿床的只靠水土，平原上的种麦子。</li>
 * <li><b>贸易靠车夫、船工</b>（{@link CarterJob} 的"商队"）：一趟把货运过去按基准价值卖掉，换回它的专长。
 * 它的卖价含运费，运费随本聚落的道路和码头下降（{@link RoadRules#freight}）。</li>
 * <li><b>输出技术</b>：把写好的配料单卖给它（放在商队的货里）。每张没卖过的单子记 {@value #SHEET_VALUE} 的账，
 * 并让它的产量 +25%、价格 −10%（最低到五折）。同一张单子（内容相同）只算一次。</li>
 * </ul>
 */
public final class Neighbours {
    public static final int PROSPECT_RANGE = 256;
    /** 邻近聚落每趟肯卖的专长货的件数（没买过配料单时）。 */
    public static final int BASE_STOCK = 16;
    public static final double SHEET_VALUE = 20;
    public static final double TECH_PRICE_STEP = 0.9;
    public static final double TECH_PRICE_FLOOR = 0.5;
    public static final double TECH_STOCK_STEP = 0.25;
    /** 一个邻居一共出产几样。 */
    public static final int GOODS = 3;
    /** 种粮的村子出这个。 */
    public static final String FARM_GOOD = "minecraft:wheat";

    public static boolean due(Settlement settlement) {
        return settlement.neighbour() == null && settlement.population() >= SettlerRules.NEIGHBOUR_POPULATION;
    }

    /** 人口够了就立起邻近聚落（只此一次），并告诉主人。返回是否新立了。 */
    public static boolean check(ServerLevel level, Settlement settlement) {
        Settlement.Neighbour known = settlement.neighbour();
        if (known != null && !known.surveyed()) { // from a save made when a neighbour had one speciality only
            known.setOthers(sideGoods(level, known.pos(), known.good()));
            settlement.setDirty();
        }
        if (!due(settlement)) return false;
        Settlement.Neighbour neighbour = found(level, settlement);
        Settlements.notify(level, settlement, Component.translatable("message.trtr.neighbour_founded",
                neighbour.pos().getX(), neighbour.pos().getZ(), goodsText(neighbour)));
        return true;
    }

    /** 它的出产，用顿号连起来。 */
    private static Component goodsText(Settlement.Neighbour neighbour) {
        net.minecraft.network.chat.MutableComponent list = Component.empty();
        for (String good : neighbour.goods()) {
            if (!list.getSiblings().isEmpty()) list.append(Component.translatable("message.trtr.list_comma"));
            list.append(stackOf(good).getHoverName());
        }
        return list;
    }

    /** 立起邻近聚落：位置由世界种子和本聚落的位置定（同一个世界、同一个聚落总是同一处）。 */
    public static Settlement.Neighbour found(ServerLevel level, Settlement settlement) {
        BlockPos center = settlement.center();
        RandomSource random = RandomSource.create(level.getSeed() ^ center.asLong() * 0x9E3779B97F4A7C15L);
        double angle = random.nextDouble() * Math.PI * 2;
        int distance = SettlerRules.NEIGHBOUR_MIN_DISTANCE
                + random.nextInt(SettlerRules.NEIGHBOUR_MAX_DISTANCE - SettlerRules.NEIGHBOUR_MIN_DISTANCE + 1);
        BlockPos pos = new BlockPos(center.getX() + (int) Math.round(Math.cos(angle) * distance), center.getY(),
                center.getZ() + (int) Math.round(Math.sin(angle) * distance));
        Settlement.Neighbour neighbour = new Settlement.Neighbour(pos, speciality(level, pos));
        neighbour.setOthers(sideGoods(level, pos, neighbour.good()));
        settlement.setNeighbour(neighbour);
        return neighbour;
    }

    /** 这个位置的聚落的主业：最近的矿床的主矿的物品 id；周围没有矿床的靠水土吃饭，平原上就是种麦子。 */
    public static String speciality(ServerLevel level, BlockPos pos) {
        List<String> ores = ores(level, pos);
        return ores.isEmpty() ? Village.localGoods(level, pos).getFirst() : ores.getFirst();
    }

    /** 主业以外还出产的：周围第二近的另一种矿，和当地水土养得出来的，凑到一共 {@value #GOODS} 样。 */
    static List<String> sideGoods(ServerLevel level, BlockPos pos, String main) {
        List<String> goods = new java.util.ArrayList<>(ores(level, pos).stream().filter(ore -> !ore.equals(main)).limit(1).toList());
        for (String local : Village.localGoods(level, pos)) {
            if (goods.size() < GOODS - 1 && !local.equals(main) && !stackOf(local).isEmpty()) goods.add(local);
        }
        return goods;
    }

    /** 周围的矿床的主矿，由近到远，不重复。 */
    private static List<String> ores(ServerLevel level, BlockPos pos) {
        return GeologyWorld.of(level).field().intersecting(pos.getX() - PROSPECT_RANGE,
                pos.getZ() - PROSPECT_RANGE, pos.getX() + PROSPECT_RANGE, pos.getZ() + PROSPECT_RANGE).stream()
                .sorted(java.util.Comparator.comparingDouble((DepositInstance deposit) -> deposit.horizontalDistance(pos.getX(), pos.getZ())))
                .map(deposit -> goodOf(deposit.type())).filter(java.util.Objects::nonNull).distinct().toList();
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

    /** 邻近聚落的主业货（一件）。 */
    public static ItemStack goodOf(Settlement.Neighbour neighbour) {
        return stackOf(neighbour.good());
    }

    /** 一件出产。矿石方块对应的是带成分的中等品位矿块时，给矿块。 */
    static ItemStack stackOf(String good) {
        ResourceLocation id = ResourceLocation.tryParse(good);
        Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
        if (item == Items.AIR) return new ItemStack(Items.WHEAT);
        OreType ore = OreType.ofBlock(good);
        return ore == null ? new ItemStack(item) : GeoOres.drop(ore, Ores.Grade.MEDIUM);
    }

    /** 买过配料单之后的价格系数。 */
    public static double techPriceFactor(int sheets) {
        return Math.max(TECH_PRICE_FLOOR, Math.pow(TECH_PRICE_STEP, sheets));
    }

    /** 每趟肯卖多少件专长货。 */
    public static int stock(int sheets) {
        return (int) Math.round(BASE_STOCK * (1 + TECH_STOCK_STEP * sheets));
    }

    /** 每趟肯卖多少件这样东西：主业全数，副业一半。 */
    public static int stock(Settlement.Neighbour neighbour, String good) {
        int stock = stock(neighbour.technology());
        return good.equals(neighbour.good()) ? stock : stock / 2;
    }

    /** 主业货的单价。 */
    public static double price(ServerLevel level, Settlement settlement) {
        return settlement.neighbour() == null ? Double.NaN : price(level, settlement, settlement.neighbour().good());
    }

    /** 一样出产的单价：基准价值 × 运费（随道路、码头、铁路下降）× 技术折扣。没人知道值多少返回 NaN。 */
    public static double price(ServerLevel level, Settlement settlement, String good) {
        Settlement.Neighbour neighbour = settlement.neighbour();
        if (neighbour == null) return Double.NaN;
        Facilities.Survey survey = Facilities.recent(level, settlement);
        double base = Prices.base(stackOf(good), Settlements.civLevel(level, settlement));
        return base * RoadRules.freight(TradeRules.DEFAULT_FREIGHT, survey.roadQuality(), survey.dock(),
                Facilities.railLink(level, settlement)) * techPriceFactor(neighbour.technology());
    }

    /** 一张配料单的内容哈希：同样的操作序列只能卖一次。 */
    public static int sheetHash(ChargeSheet sheet) {
        return sheet.hashCode();
    }

    // ---- 邻近聚落是个真实的地方（docs/021"那里没有建筑和居民"已补）

    /** 玩家走到这个距离内，房子立起来。 */
    public static final int MATERIALISE_DISTANCE = 128;
    /** 小村占这么大：这一片都加载了才动工。 */
    private static final int VILLAGE_RADIUS = 24;
    /** 有玩家走近没立起来的邻近聚落、那一片也已经加载时，就地起一座小村：篝火广场、几间屋、仓库旗 + 装着出产的箱子、摊位、井、居民。 */
    public static void materialiseNearPlayers(ServerLevel level, Settlement settlement) {
        Settlement.Neighbour neighbour = settlement.neighbour();
        if (neighbour == null || neighbour.materialised()) return;
        BlockPos pos = neighbour.pos();
        if (!level.hasChunksAt(pos.offset(-VILLAGE_RADIUS, 0, -VILLAGE_RADIUS), pos.offset(VILLAGE_RADIUS, 0, VILLAGE_RADIUS))) return;
        for (net.minecraft.server.level.ServerPlayer player : level.players()) {
            if (Math.hypot(player.getX() - pos.getX(), player.getZ() - pos.getZ()) <= MATERIALISE_DISTANCE) {
                materialise(level, settlement, neighbour);
                return;
            }
        }
    }

    /** 就地生成小村的方块和居民（{@link Village}）。地面取当时的地表高度；超平坦和真实地形都行。 */
    public static void materialise(ServerLevel level, Settlement settlement, Settlement.Neighbour neighbour) {
        Village.build(level, neighbour);
        neighbour.setMaterialised();
        settlement.setNeighbour(neighbour); // setDirty
        Settlements.notify(level, settlement, Component.translatable("message.trtr.neighbour_built"));
    }

    private Neighbours() {}
}
