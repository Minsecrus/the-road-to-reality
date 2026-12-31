package com.trtr;

import static com.trtr.SettlerGameTests.CENTER;
import static com.trtr.SettlerGameTests.assign;
import static com.trtr.SettlerGameTests.civ;
import static com.trtr.SettlerGameTests.finish;
import static com.trtr.SettlerGameTests.floor;
import static com.trtr.SettlerGameTests.player;
import static com.trtr.SettlerGameTests.settlement;
import static com.trtr.SettlerGameTests.settler;
import static com.trtr.SettlerGameTests.stock;
import static com.trtr.SettlerGameTests.stored;
import static com.trtr.SettlerGameTests.work;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.trtr.bronze.BronzeModule;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.geology.GeologyWorld;
import com.trtr.life.LifeModule;
import com.trtr.process.ChargeSheetRules;
import com.trtr.process.SettlerRules;
import com.trtr.process.TradeRules;
import com.trtr.process.geo.DepositInstance;
import com.trtr.settler.ChargeSheet;
import com.trtr.settler.Coins;
import com.trtr.settler.Facilities;
import com.trtr.settler.FlagBlock;
import com.trtr.settler.Growth;
import com.trtr.settler.Mastery;
import com.trtr.settler.Neighbours;
import com.trtr.settler.Prices;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import com.trtr.settler.Settlements;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import com.trtr.settler.StewardJob;
import com.trtr.settler.TradeMenu;
import com.trtr.settler.Trading;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 经济（docs/021 四）：价值覆盖、买卖和找零两不亏、管事采买、邻近聚落的贸易和村子。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class SettlerEconomyGameTests {
    /** Where the walk writes what it found, for the report: one item id a line. */
    public static final Path UNPRICED = Path.of("trtr-unpriced-items.txt");

    /** Every item of the mod that is not marked as untradeable, priced at the highest level (every route known). */
    static List<String> unpriced() {
        List<String> missing = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(item);
            if (!id.getNamespace().equals(TRTR.MODID)) continue;
            ItemStack stack = new ItemStack(item);
            if (stack.is(SettlerModule.NOT_TRADEABLE) || stack.is(SettlerModule.PRICED_BY_CONTENTS)) continue;
            double value = Prices.base(stack, 8);
            if (!Double.isFinite(value) || value <= 0) missing.add(id.toString());
        }
        return missing;
    }

    @GameTest(template = "empty")
    public static void everyTradeableItemOfTheModHasAPrice(GameTestHelper helper) {
        List<String> missing = unpriced();
        try {
            Files.write(UNPRICED, missing);
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
        helper.assertTrue(missing.isEmpty(), missing.size() + " tradeable item(s) have neither a seed, a route nor priced contents: "
                + missing.subList(0, Math.min(12, missing.size())) + " (full list in " + UNPRICED.toAbsolutePath() + ")");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void tradingScreenBuysSellsAndMakesChangeAndStrangersUseTheirOwnPurse(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "trade-owner");
        FakePlayer stranger = player(helper, "trade-stranger");
        Settlement settlement = settlement(helper, owner);
        civ(helper, 2);
        SettlerEntity trader = Settlements.spawnTrader(level, settlement, helper.absolutePos(CENTER.above()));
        int salt = -1;
        for (int i = 0; i < trader.offers().size(); i++) {
            if (trader.offers().get(i).stack().is(LifeModule.SALT.get())) salt = i;
        }

        // ---- the trader, on the settlement's account
        TradeMenu menu = TradeMenu.withTrader(1, owner.getInventory(), settlement, trader);
        helper.assertTrue(menu.open() && menu.offer(salt).is(LifeModule.SALT.get()) && menu.offer(salt).getCount() == 16,
                "The shelf shows his salt and how much of it");
        helper.assertTrue(Math.abs(menu.price(salt) - Trading.price(level, settlement, trader.offers().get(salt))) < 0.006, "and its price");
        helper.assertTrue(!menu.clickMenuButton(owner, salt), "Nothing on account, nothing bought");
        ItemStack bedrock = new ItemStack(Items.BEDROCK, 3);
        helper.assertTrue(Double.isNaN(Trading.sell(level, settlement, bedrock)) && bedrock.getCount() == 3, "What nobody can value stays with the player");
        double ingot = Prices.local(level, settlement, new ItemStack(Items.COPPER_INGOT));
        menu.getSlot(TradeMenu.OFFERS).set(new ItemStack(Items.COPPER_INGOT));
        menu.broadcastChanges();
        helper.assertTrue(Math.abs(menu.sellValue() - ingot) < 0.006, "He offers the local price for a copper ingot: " + menu.sellValue());
        helper.assertTrue(menu.clickMenuButton(owner, TradeMenu.SELL) && menu.sellingStack().isEmpty()
                && Math.abs(settlement.credit() - ingot) < 1e-9 && Math.abs(menu.balance() - ingot) < 0.006, "Sold: on the account");
        double price = Trading.price(level, settlement, trader.offers().get(salt));
        helper.assertTrue(menu.clickMenuButton(owner, salt) && owner.getInventory().countItem(LifeModule.SALT.get()) == 1
                && Math.abs(settlement.credit() - (ingot - price)) < 1e-9 && menu.offer(salt).getCount() == 15, "A click buys one salt");
        // Coins go by the metal in them; a debased one is found out.
        ItemStack debased = Compositions.with(SettlerModule.COIN.get(), Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 0.6).plus(TRTRSubstances.IRON, 0.4));
        double copper = Prices.base(new ItemStack(Items.COPPER_INGOT), 2);
        helper.assertTrue(Math.abs(10 * Coins.value(new ItemStack(SettlerModule.COIN.get()), 2) - copper) < 1e-6
                && Coins.value(debased, 2) < 0.6 * copper / 10, "Ten coins of one mol are an ingot; six tenths of copper are worth less than six tenths");
        // Change: what is left on account, in salt, cloth and copper rings from his purse, the dearest first.
        double before = settlement.credit();
        owner.getInventory().clearContent();
        helper.assertTrue(menu.clickMenuButton(owner, TradeMenu.CHANGE), "He makes change");
        double paid = 0;
        double smallest = Double.MAX_VALUE;
        for (Item coin : new Item[] {LifeModule.SALT.get(), LifeModule.CLOTH.get(), SettlerModule.COPPER_RING.get()}) {
            double each = Prices.base(new ItemStack(coin), 2);
            paid += owner.getInventory().countItem(coin) * each;
            if (trader.till().countItem(coin) > 0) smallest = Math.min(smallest, each);
        }
        helper.assertTrue(paid > 0 && Math.abs(before - paid - settlement.credit()) < 1e-6, "What he hands over comes off the account: " + paid);
        helper.assertTrue(settlement.credit() < smallest, "Only what no piece is small enough for stays: " + settlement.credit());
        TradeMenu theirs = TradeMenu.withTrader(2, stranger.getInventory(), settlement, trader);
        settlement.addCredit(100);
        helper.assertTrue(!theirs.open() && !theirs.clickMenuButton(stranger, salt) && settlement.credit() >= 100,
                "A stranger cannot spend the settlement's account with its trader");

        // ---- the market stall: the communal store at local prices
        net.minecraft.core.BlockPos stall = new net.minecraft.core.BlockPos(6, 2, 6);
        helper.setBlock(stall, SettlerModule.MARKET_STALL.get());
        stock(helper, new ItemStack(Items.BREAD, 10));
        TradeMenu market = TradeMenu.atStall(3, stranger.getInventory(), settlement, helper.absolutePos(stall));
        helper.assertTrue(!market.open() && !market.clickMenuButton(stranger, 0), "A small settlement's stall does not trade with strangers");
        while (settlement.population() < SettlerRules.MARKET_POPULATION) settlement.addResident(UUID.randomUUID());
        market.broadcastChanges();
        helper.assertTrue(market.open() && market.offer(0).is(Items.BREAD), "Thirty people: the market is open, and shows the store");
        helper.assertTrue(!market.clickMenuButton(stranger, 0), "He has nothing on account here yet");
        double credit = settlement.credit();
        double leather = Prices.local(level, settlement, new ItemStack(Items.LEATHER, 1));
        market.getSlot(TradeMenu.OFFERS).set(new ItemStack(Items.LEATHER, 2));
        helper.assertTrue(market.clickMenuButton(stranger, TradeMenu.SELL) && stored(helper, Items.LEATHER) == 2,
                "What he sells goes into the communal store");
        helper.assertTrue(Math.abs(settlement.balance(stranger.getUUID()) - 2 * leather) < 1e-6 && settlement.credit() == credit,
                "and is credited to his own purse, not the settlement's: " + settlement.balance(stranger.getUUID()));
        double bread = market.price(0);
        helper.assertTrue(market.clickMenuButton(stranger, 0) && stranger.getInventory().countItem(Items.BREAD) == 1
                && stored(helper, Items.BREAD) == 9 && settlement.balance(stranger.getUUID()) < 2 * leather, "He buys bread with it: " + bread);
        helper.assertTrue(settlement.credit() == credit, "The settlement's account is untouched by a stranger's dealings");
        // The residents buy too: what leaves the store comes back as credit, each piece at the price of the moment.
        stock(helper, new ItemStack(BronzeModule.JAR.get(), 4));
        double jar = Prices.local(level, settlement, new ItemStack(BronzeModule.JAR.get()));
        helper.assertTrue(Growth.market(level, settlement, Facilities.survey(level, settlement), SettlerRules.MARKET_POPULATION), "Thirty: the market sells");
        int sold = 4 - stored(helper, BronzeModule.JAR.get());
        helper.assertTrue(sold > 0 && settlement.credit() > credit && settlement.credit() <= credit + sold * jar + 1e-9, sold + " jars for " + (settlement.credit() - credit));
        credit = settlement.credit();
        // The saved data keeps both purses, and the goods a player has put up for sale at the stall.
        ItemStack ore = Compositions.with(Items.RAW_COPPER, Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CHALCOCITE, 2));
        settlement.postOrder(new Settlement.Order(stranger.getUUID(), ore, 1.5));
        var saved = com.trtr.settler.SettlementData.get(level).save(new net.minecraft.nbt.CompoundTag(), level.registryAccess());
        var loaded = com.trtr.settler.SettlementData.load(saved, level.registryAccess()).byId(settlement.id());
        helper.assertTrue(Math.abs(loaded.balance(stranger.getUUID()) - settlement.balance(stranger.getUUID())) < 1e-9
                && Math.abs(loaded.credit() - credit) < 1e-9, "Purses survive a save");
        helper.assertTrue(loaded.orders().size() == 1 && ItemStack.matches(loaded.orders().getFirst().goods(), ore)
                && loaded.orders().getFirst().seller().equals(stranger.getUUID()) && loaded.orders().getFirst().each() == 1.5,
                "Goods on offer survive a save with what is in them");
        settlement.removeOrder(settlement.orders().getFirst());
        trader.discard();
        finish(helper, settlement);
    }

    private static void crowd(Settlement settlement, int population) {
        while (settlement.population() < population) settlement.addResident(UUID.randomUUID());
    }

    @GameTest(template = "empty")
    public static void stewardFillsVacanciesAndRestocksFromTheTrader(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        civ(helper, 1);
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "steward-owner");
        Settlement settlement = settlement(helper, owner);
        BlockPos flag = new BlockPos(4, 2, 6);
        helper.setBlock(flag, SettlerModule.GATHER_FLAG.get());
        Mastery.grant(level, owner.getUUID(), Professions.GATHERER.id());
        SettlerEntity gatherer = settler(helper, settlement);
        SettlerEntity idle = settler(helper, settlement);
        SettlerEntity steward = settler(helper, settlement);
        helper.assertTrue(assign(helper, owner, gatherer, flag) == null, "The owner posts a gatherer");
        helper.assertTrue(assign(helper, owner, steward, SettlerGameTests.STORE_FLAG) != null, "A settlement of three has no steward");
        crowd(settlement, SettlerRules.STEWARD_POPULATION);
        helper.assertTrue(assign(helper, owner, steward, SettlerGameTests.STORE_FLAG) == null && steward.profession() == Professions.STEWARD,
                "Twenty people: a steward at the storage flag");
        helper.assertTrue(!steward.workStep(), "Every post is manned: nothing to do");
        // The gatherer is taken off his post: the steward puts the idle settler there.
        gatherer.unassign();
        gatherer.setOffWorkDays(2); // and he is laid up, so it is not him who goes back
        helper.assertTrue(steward.workStep(), "He sees the vacancy");
        helper.assertTrue(idle.profession() == Professions.GATHERER && helper.absolutePos(flag).equals(idle.workstation())
                && gatherer.profession() == null, "The idle settler is posted to the gathering flag");
        helper.assertTrue(!steward.workStep(), "And that is all");

        // A trader calls: the steward buys the store up to eight of each thing he carries, on the settlement's account.
        SettlerEntity trader = Settlements.spawnTrader(level, settlement, helper.absolutePos(CENTER.above()));
        helper.assertTrue(!steward.workStep(), "No credit, no purchases");
        settlement.addCredit(100);
        double salt = Trading.price(level, settlement, trader.offers().stream().filter(o -> o.stack().is(LifeModule.SALT.get())).findFirst().orElseThrow());
        work(helper, steward);
        helper.assertTrue(stored(helper, LifeModule.SALT.get()) == StewardJob.RESTOCK_LEVEL, "Eight and no more: " + stored(helper, LifeModule.SALT.get()));
        helper.assertTrue(settlement.credit() < 100 - 8 * salt + 1e-9 && settlement.credit() > 0, "Paid from the account: " + settlement.credit());
        trader.discard();
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void aNeighbourLivesOffItsGroundAndTheCaravanTradesAtValue(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        civ(helper, 4);
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "neighbour-owner");
        Settlement settlement = settlement(helper, owner);
        BlockPos center = helper.absolutePos(CENTER);

        crowd(settlement, SettlerRules.NEIGHBOUR_POPULATION - 1);
        helper.assertTrue(!Neighbours.check(level, settlement) && settlement.neighbour() == null, "Forty-nine people: no neighbour yet");
        crowd(settlement, SettlerRules.NEIGHBOUR_POPULATION);
        helper.assertTrue(Neighbours.check(level, settlement) && !Neighbours.check(level, settlement), "Fifty: a second settlement appears, once");
        Settlement.Neighbour found = settlement.neighbour();
        double distance = Math.sqrt(found.pos().distSqr(center));
        helper.assertTrue(distance >= SettlerRules.NEIGHBOUR_MIN_DISTANCE - 1 && distance <= SettlerRules.NEIGHBOUR_MAX_DISTANCE + 1,
                "Between 800 and 1500 blocks away: " + distance);
        helper.assertTrue(found.good().equals(Neighbours.speciality(level, found.pos())) && !Neighbours.goodOf(found).isEmpty(),
                "Its speciality is what the ground there holds: " + found.good());
        // The speciality really is read from the deposits: put a tin greisen where the neighbour stands, and it mines tin.
        var field = GeologyWorld.of(level).field();
        var greisen = field.type("trtr:greisen_tin");
        helper.assertTrue(greisen != null && "trtr:cassiterite_quartz_ore".equals(Neighbours.goodOf(greisen)),
                "A tin greisen's main ore is cassiterite");
        BlockPos village = new BlockPos(found.pos().getX() + 4000, 64, found.pos().getZ() + 4000);
        String before = Neighbours.speciality(level, village);
        field.addForced(DepositInstance.create(greisen, 1, village.getX(), 64, village.getZ()));
        helper.assertTrue("trtr:cassiterite_quartz_ore".equals(Neighbours.speciality(level, village)),
                "A settlement on a tin greisen lives off cassiterite (it was " + before + " before the ore body was there)");
        helper.assertTrue(Neighbours.goodOf(new Settlement.Neighbour(village, "trtr:cassiterite_quartz_ore")).is(
                com.trtr.geology.GeologyModule.ORE_CHUNK.get()), "and what it sells is ore of a middling grade, with its composition");

        // ---- trade by caravan: a carter at an unlinked route flag beside the market stall
        settlement.setNeighbour(new Settlement.Neighbour(found.pos(), "trtr:salt")); // a salt works, so that the sums are plain
        BlockPos flag = new BlockPos(6, 2, 6);
        helper.setBlock(flag, SettlerModule.ROUTE_FLAG.get().defaultBlockState().setValue(FlagBlock.FACING, Direction.NORTH));
        helper.setBlock(flag.east(), SettlerModule.MARKET_STALL.get());
        helper.setBlock(flag.south(), Blocks.BARREL);
        BarrelBlockEntity barrel = (BarrelBlockEntity) helper.getBlockEntity(flag.south());
        ItemStack sheet = new ItemStack(SettlerModule.CHARGE_SHEET.get());
        sheet.set(SettlerModule.SHEET.get(), new ChargeSheet(List.of(new ChargeSheetRules.Op(0, ChargeSheetRules.Kind.CAST, "ingot")), 10));
        barrel.setItem(0, new ItemStack(Items.COPPER_INGOT, 2));
        barrel.setItem(1, sheet.copy());
        barrel.setItem(2, new ItemStack(Items.BEDROCK)); // nobody knows what this is worth
        Mastery.grant(level, owner.getUUID(), Professions.CARTER.id());
        SettlerEntity carter = settler(helper, settlement);
        helper.assertTrue(assign(helper, owner, carter, flag) == null && carter.profession() == Professions.CARTER, "A carter for the caravan");

        double copper = Prices.base(new ItemStack(Items.COPPER_INGOT), 4);
        double saltBase = Prices.base(new ItemStack(LifeModule.SALT.get()), 4);
        double proceeds = 2 * copper + Neighbours.SHEET_VALUE;
        double price = saltBase * TradeRules.DEFAULT_FREIGHT * Neighbours.TECH_PRICE_STEP; // no road; one sheet sold this trip
        int expected = (int) Math.min(Neighbours.stock(1), Math.floor(proceeds / price));
        work(helper, carter);
        helper.assertTrue(settlement.neighbour().technology() == 1, "They bought the charge sheet");
        helper.assertTrue(Math.abs(Neighbours.price(level, settlement) - price) < 1e-9, "Their salt is a tenth cheaper for it: " + Neighbours.price(level, settlement));
        helper.assertTrue(expected == Neighbours.stock(1) && stored(helper, LifeModule.SALT.get()) == expected,
                "The return load is their salt, a quarter more of it than before: " + stored(helper, LifeModule.SALT.get()));
        helper.assertTrue(Math.abs(settlement.credit() - (proceeds - expected * price)) < 1e-6, "The change is kept on account: " + settlement.credit());
        helper.assertTrue(stored(helper, Items.BEDROCK) == 1 && barrel.isEmpty() && carter.carriedCount() == 0,
                "What they would not price came home with him");
        // The same sheet again is no news to them.
        double credit = settlement.credit();
        barrel.setItem(0, sheet.copy());
        work(helper, carter);
        helper.assertTrue(settlement.neighbour().technology() == 1 && settlement.credit() == credit
                && stored(helper, SettlerModule.CHARGE_SHEET.get()) == 1, "A sheet they already have is not paid for twice");

        finish(helper, settlement);
    }

    /**
     * 坡地上的邻村（这里是针叶林和沙漠）：房子照当地的样子盖，每一扇门都走得到篝火，一步最多上下一格。
     * 从前门口会被挖出来的坎堵住。
     */
    @GameTest(template = "empty")
    public static void everyDoorOfAVillageOnHillyGroundLeadsToTheFire(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Settlement settlement = settlement(helper, player(helper, "village-owner"));
        for (int site = 0; site < 4; site++) {
            boolean desert = site % 2 == 1;
            BlockPos center = new BlockPos(9000 + 160 * site, 0, 9000);
            int reach = 40;
            ChunkPos.rangeClosed(new ChunkPos(center), reach / 16 + 1).forEach(chunk -> level.getChunk(chunk.x, chunk.z));
            int base = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, center.getX(), center.getZ());
            for (int x = -reach; x <= reach; x++) {
                for (int z = -reach; z <= reach; z++) {
                    int height = (int) Math.round(4 + 3.5 * Math.sin(x / 7.0 + site) * Math.cos(z / 6.0) + 0.7 * Math.sin(x * 1.7 + z * 2.3));
                    for (int y = 0; y < height; y++) {
                        level.setBlock(new BlockPos(center.getX() + x, base + y, center.getZ() + z), (desert ? Blocks.SANDSTONE : Blocks.DIRT).defaultBlockState(), 2);
                    }
                }
            }
            int top = level.getMaxBuildHeight() - 1;
            FillBiomeCommand.fill(level, center.offset(-8, top - 8, -8), center.offset(8, top, 8),
                    level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(desert ? Biomes.DESERT : Biomes.TAIGA));
            Neighbours.materialise(level, settlement, new Settlement.Neighbour(center, Neighbours.speciality(level, center)));

            BlockPos fire = null;
            List<BlockPos> doors = new ArrayList<>();
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-reach, base - 1, -reach), center.offset(reach, base + 20, reach))) {
                BlockState state = level.getBlockState(pos);
                if (state.is(Blocks.CAMPFIRE)) fire = pos.immutable();
                if (state.is(desert ? Blocks.ACACIA_DOOR : Blocks.SPRUCE_DOOR) && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
                    doors.add(pos.relative(state.getValue(DoorBlock.FACING).getOpposite()).immutable());
                }
            }
            helper.assertTrue(fire != null && doors.size() >= 3, "A village of the country's own kind at site " + site + ": " + doors);
            Set<BlockPos> reached = walk(level, fire);
            for (BlockPos door : doors) helper.assertTrue(reached.contains(door), "Site " + site + ": no way from the door at " + door.subtract(fire) + " to the fire");
        }
        finish(helper, settlement);
    }

    /** Everywhere a man can walk from beside the fire, a block up or down at a step. */
    private static Set<BlockPos> walk(ServerLevel level, BlockPos fire) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(List.of(fire));
        while (!queue.isEmpty()) {
            BlockPos at = queue.poll();
            for (Direction side : Direction.Plane.HORIZONTAL) {
                for (int rise = -1; rise <= 1; rise++) {
                    BlockPos next = at.relative(side).above(rise);
                    if (!next.closerThan(fire, 40) || seen.contains(next) || !open(level, next) || !open(level, next.above()) || open(level, next.below())
                            || rise > 0 && !open(level, at.above(2)) || rise < 0 && !open(level, next.above(2))) continue;
                    seen.add(next);
                    queue.add(next);
                }
            }
        }
        return seen;
    }

    private static boolean open(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && level.getFluidState(pos).isEmpty();
    }
}
