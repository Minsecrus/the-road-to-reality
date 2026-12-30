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
 * 它不生成方块，也不用加载那边的区块：只是聚落名下的一条记录——位置和专长。
 *
 * <ul>
 * <li><b>专长由当地矿床决定</b>：问地质模块那个位置周围 {@value #PROSPECT_RANGE} 格内有哪些矿床
 * （{@code GeologyWorld.field().intersecting}，按世界种子算，不看区块），取最近的一个，它出产那个矿床的主矿
 * （盐湖边的出盐，锡矿边的出锡石……）。周围没有矿床的是个农庄，出小麦。</li>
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
    /** 没有矿床可依的邻居是农庄。 */
    public static final String FARM_GOOD = "minecraft:wheat";

    public static boolean due(Settlement settlement) {
        return settlement.neighbour() == null && settlement.population() >= SettlerRules.NEIGHBOUR_POPULATION;
    }

    /** 人口够了就立起邻近聚落（只此一次），并告诉主人。返回是否新立了。 */
    public static boolean check(ServerLevel level, Settlement settlement) {
        if (!due(settlement)) return false;
        Settlement.Neighbour neighbour = found(level, settlement);
        Settlements.notify(level, settlement, Component.translatable("message.trtr.neighbour_founded",
                neighbour.pos().getX(), neighbour.pos().getZ(), goodOf(neighbour).getHoverName()));
        return true;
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
        settlement.setNeighbour(neighbour);
        return neighbour;
    }

    /** 这个位置的聚落出产什么：最近的矿床的主矿的物品 id。 */
    public static String speciality(ServerLevel level, BlockPos pos) {
        DepositInstance nearest = null;
        List<DepositInstance> deposits = GeologyWorld.of(level).field().intersecting(pos.getX() - PROSPECT_RANGE,
                pos.getZ() - PROSPECT_RANGE, pos.getX() + PROSPECT_RANGE, pos.getZ() + PROSPECT_RANGE);
        for (DepositInstance deposit : deposits) {
            if (goodOf(deposit.type()) == null) continue;
            if (nearest == null || deposit.horizontalDistance(pos.getX(), pos.getZ()) < nearest.horizontalDistance(pos.getX(), pos.getZ())) {
                nearest = deposit;
            }
        }
        String good = nearest == null ? null : goodOf(nearest.type());
        return good == null ? FARM_GOOD : good;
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

    /** 邻近聚落的专长货（一件）。矿石方块对应的是带成分的中等品位矿块时，给矿块。 */
    public static ItemStack goodOf(Settlement.Neighbour neighbour) {
        ResourceLocation id = ResourceLocation.tryParse(neighbour.good());
        Item item = id == null ? Items.AIR : BuiltInRegistries.ITEM.get(id);
        if (item == Items.AIR) return new ItemStack(Items.WHEAT);
        OreType ore = OreType.ofBlock(neighbour.good());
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

    /** 专长货的单价：基准价值 × 运费（随道路、码头、铁路下降）× 技术折扣。没人知道值多少返回 NaN。 */
    public static double price(ServerLevel level, Settlement settlement) {
        Settlement.Neighbour neighbour = settlement.neighbour();
        if (neighbour == null) return Double.NaN;
        Facilities.Survey survey = Facilities.recent(level, settlement);
        double base = Prices.base(goodOf(neighbour), Settlements.civLevel(level, settlement));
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
    /** 小村的居民数。 */
    public static final int VILLAGERS = 3;

    /** 有玩家走近没立起来的邻近聚落时，就地起一座小村：篝火广场、三间带床的屋、仓库旗 + 装着专长货的箱子、摊位、居民。 */
    public static void materialiseNearPlayers(ServerLevel level, Settlement settlement) {
        Settlement.Neighbour neighbour = settlement.neighbour();
        if (neighbour == null || neighbour.materialised()) return;
        BlockPos pos = neighbour.pos();
        for (net.minecraft.server.level.ServerPlayer player : level.players()) {
            if (player.blockPosition().distManhattan(pos) <= MATERIALISE_DISTANCE) {
                materialise(level, settlement, neighbour);
                return;
            }
        }
    }

    /** 就地生成小村的方块和居民。地面取当时的地表高度；超平坦和真实地形都行。 */
    public static void materialise(ServerLevel level, Settlement settlement, Settlement.Neighbour neighbour) {
        BlockPos surface = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,
                new BlockPos(neighbour.pos().getX(), 0, neighbour.pos().getZ()));
        BlockPos plaza = surface.immutable();
        // the plaza: a lit campfire on a stone hearth
        level.setBlock(plaza.below(), net.minecraft.world.level.block.Blocks.COBBLESTONE.defaultBlockState(), 3);
        level.setBlock(plaza, net.minecraft.world.level.block.Blocks.CAMPFIRE.defaultBlockState(), 3);
        // three one-room huts round it, each a bed under a plank roof with a door hole
        net.minecraft.core.Direction[] sides = {net.minecraft.core.Direction.NORTH, net.minecraft.core.Direction.EAST,
                net.minecraft.core.Direction.SOUTH};
        for (net.minecraft.core.Direction side : sides) {
            hut(level, plaza.relative(side, 5));
        }
        // the store: a storage flag with a chest of the speciality next to it, and a market stall
        BlockPos store = plaza.relative(net.minecraft.core.Direction.WEST, 4);
        clearColumn(level, store);
        clearColumn(level, store.west());
        level.setBlock(store, SettlerModule.STORAGE_FLAG.get().defaultBlockState(), 3);
        BlockPos chestPos = store.west();
        level.setBlock(chestPos, net.minecraft.world.level.block.Blocks.CHEST.defaultBlockState(), 3);
        if (level.getBlockEntity(chestPos) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
            ItemStack goods = goodOf(neighbour);
            goods.setCount(Math.min(goods.getMaxStackSize(), stock(neighbour.technology())));
            chest.setItem(0, goods);
        }
        BlockPos stall = plaza.relative(net.minecraft.core.Direction.WEST, 2);
        clearColumn(level, stall);
        level.setBlock(stall, SettlerModule.MARKET_STALL.get().defaultBlockState(), 3);
        // the villagers: real settlers that wander the place (no professions; the village is scenery that trades)
        for (int i = 0; i < VILLAGERS; i++) {
            SettlerEntity villager = SettlerModule.SETTLER.get().create(level);
            if (villager != null) {
                villager.moveTo(plaza.getX() + 0.5 + i, plaza.getY() + 1, plaza.getZ() + 0.5, 0, 0);
                level.addFreshEntity(villager);
            }
        }
        neighbour.setMaterialised();
        settlement.setNeighbour(neighbour); // setDirty
        Settlements.notify(level, settlement, net.minecraft.network.chat.Component.translatable("message.trtr.neighbour_built"));
    }

    private static void clearColumn(ServerLevel level, BlockPos pos) {
        for (int y = 0; y <= 2; y++) {
            BlockPos at = pos.above(y);
            if (!level.getBlockState(at).isAir()) level.setBlock(at, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
        }
    }

    /** 一间 3×4 的小屋：石墙、木板顶、一张床、一个门洞。 */
    private static void hut(ServerLevel level, BlockPos corner) {
        BlockPos base = level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, corner).immutable();
        var stone = net.minecraft.world.level.block.Blocks.COBBLESTONE.defaultBlockState();
        var planks = net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState();
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 4; z++) {
                BlockPos floor = base.offset(x, -1, z);
                level.setBlock(floor, stone, 3);
                level.setBlock(base.offset(x, 2, z), planks, 3); // roof
                boolean wall = x == 0 || x == 2 || z == 0 || z == 3;
                for (int y = 0; y <= 1; y++) {
                    BlockPos at = base.offset(x, y, z);
                    level.setBlock(at, wall && !(x == 1 && z == 0) ? stone : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        BlockPos foot = base.offset(1, 0, 2);
        var bed = net.minecraft.world.level.block.Blocks.RED_BED.defaultBlockState()
                .setValue(net.minecraft.world.level.block.BedBlock.FACING, net.minecraft.core.Direction.NORTH);
        level.setBlock(foot, bed.setValue(net.minecraft.world.level.block.BedBlock.PART,
                net.minecraft.world.level.block.state.properties.BedPart.FOOT), 3);
        level.setBlock(foot.north(), bed.setValue(net.minecraft.world.level.block.BedBlock.PART,
                net.minecraft.world.level.block.state.properties.BedPart.HEAD), 3);
    }

    private Neighbours() {}
}
