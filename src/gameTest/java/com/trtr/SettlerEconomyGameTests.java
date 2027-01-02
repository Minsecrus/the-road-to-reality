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
import com.trtr.process.HouseholdRules.Need;
import com.trtr.process.geo.DepositInstance;
import com.trtr.settler.ChargeSheet;
import com.trtr.settler.Coins;
import com.trtr.settler.Facilities;
import com.trtr.settler.FlagBlock;
import com.trtr.settler.Growth;
import com.trtr.settler.Mastery;
import com.trtr.settler.Prices;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.settler.Settlements;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import com.trtr.settler.Town;
import com.trtr.settler.Towns;
import com.trtr.settler.TradeMenu;
import com.trtr.settler.Trading;
import com.trtr.settler.Ways;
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

    /** 同一件货换一辆车还是一样重：没有成分的东西按做它的料算，装着东西的连里面的一起算。 */
    @GameTest(template = "empty")
    public static void everythingHasOneWeight(GameTestHelper helper) {
        List<String> weights = new ArrayList<>(); // for the report: what everything weighs, a question mark where nobody knows
        for (Item item : BuiltInRegistries.ITEM) {
            double each = com.trtr.component.Weights.kgEach(new ItemStack(item));
            var grown = com.trtr.life.PlantFood.matter(new ItemStack(item));
            helper.assertTrue(grown == null || Math.abs(grown.kg() - each) <= 0.01 * each, item + " weighs " + each + " on the cart, but its nitrogen was reckoned for " + (grown == null ? 0 : grown.kg()));
            weights.add(BuiltInRegistries.ITEM.getKey(item) + " " + (each == com.trtr.component.Weights.UNKNOWN_KG ? "?" : String.format(java.util.Locale.ROOT, "%.3f", each)));
        }
        try {
            Files.write(Path.of("trtr-weights.txt"), weights);
        } catch (IOException error) {
            throw new IllegalStateException(error);
        }
        java.util.function.ToDoubleFunction<Item> kg = item -> com.trtr.component.Weights.kgEach(new ItemStack(item));
        helper.assertTrue(kg.applyAsDouble(Items.FEATHER) < kg.applyAsDouble(Items.COPPER_INGOT) / 20, "A feather is not an ingot");
        helper.assertTrue(Math.abs(kg.applyAsDouble(Items.CHEST) - 8 * kg.applyAsDouble(Items.OAK_PLANKS)) < 1e-9
                && Math.abs(kg.applyAsDouble(Items.OAK_LOG) - 4 * kg.applyAsDouble(TRTRItems.FIREWOOD.get())) < 1e-9, "A chest is its eight planks, a log its four billets");
        ItemStack basket = new ItemStack(com.trtr.haulage.HaulageModule.BACK_BASKET.get());
        double empty = com.trtr.component.Weights.kgEach(basket);
        basket.set(net.minecraft.core.component.DataComponents.CONTAINER,
                net.minecraft.world.item.component.ItemContainerContents.fromItems(List.of(new ItemStack(Items.COPPER_INGOT, 64))));
        helper.assertTrue(Math.abs(com.trtr.component.Weights.kgEach(basket) - empty - 64 * kg.applyAsDouble(Items.COPPER_INGOT)) < 1e-6, "A basket weighs what is in it");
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
        helper.assertTrue(Double.isNaN(Trading.sell(level, settlement, trader, bedrock)) && bedrock.getCount() == 3, "What nobody can value stays with the player");
        menu.getSlot(TradeMenu.OFFERS).set(new ItemStack(Items.COPPER_INGOT));
        menu.broadcastChanges();
        double ingot = menu.sellValue(), worth = Prices.base(new ItemStack(Items.COPPER_INGOT), 2);
        helper.assertTrue(ingot > 0.7 * worth && ingot < worth, "He offers somewhat less than a copper ingot is worth: " + ingot + " of " + worth);
        helper.assertTrue(menu.clickMenuButton(owner, TradeMenu.SELL) && menu.sellingStack().isEmpty()
                && Math.abs(settlement.credit() - ingot) < 0.006 && Math.abs(menu.balance() - ingot) < 0.006, "Sold: on the account");
        ingot = settlement.credit();
        double price = Trading.price(level, settlement, trader.offers().get(salt));
        helper.assertTrue(menu.clickMenuButton(owner, salt) && owner.getInventory().countItem(LifeModule.SALT.get()) == 1
                && Math.abs(settlement.credit() - (ingot - price)) < 1e-9 && menu.offer(salt).getCount() == 15, "A click buys one salt");
        helper.assertTrue(Trading.sell(level, settlement, trader, new ItemStack(LifeModule.SALT.get())) < price, "Sold back to him it is a loss");
        // He can only promise what he has with him: the rest of a cartload of copper stays with the seller.
        ItemStack load = new ItemStack(Items.COPPER_INGOT, 64);
        helper.assertTrue(Trading.sell(level, settlement, trader, load) > 0 && load.getCount() > 0 && Double.isNaN(Trading.sell(level, settlement, trader, load)),
                "When he has nothing left to pay with he buys no more: " + load.getCount());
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
        // The residents buy too, when a jar breaks and not before, and pay with the coins they have been paid in.
        stock(helper, new ItemStack(BronzeModule.JAR.get(), 16), new ItemStack(BronzeModule.JAR.get(), 16), new ItemStack(LifeModule.CLOTH.get(), 64));
        Facilities.Survey survey = Facilities.survey(level, settlement);
        Growth.household(level, settlement, survey, SettlerRules.MARKET_POPULATION);
        helper.assertTrue(stored(helper, BronzeModule.JAR.get()) == 32, "No jar is broken on the first day, and nobody has any money");
        settlement.people().put(new ItemStack(SettlerModule.COIN.get(), 64));
        for (int day = 0; day < 60; day++) Growth.household(level, settlement, survey, SettlerRules.MARKET_POPULATION);
        int sold = 32 - stored(helper, BronzeModule.JAR.get());
        helper.assertTrue(sold >= 17 && sold <= 20, "Thirty people break some thirty jars a year: " + sold + " in sixty days");
        helper.assertTrue(stored(helper, SettlerModule.COIN.get()) > 0 && settlement.people().count() + stored(helper, SettlerModule.COIN.get()) == 64,
                "The coins are back in the store, not one more or less: " + stored(helper, SettlerModule.COIN.get()));
        helper.assertTrue(settlement.credit() == credit, "and the traders owe nothing for it");
        // A radiator gives the houses a day's heat: that much less wood goes on the hearth (docs/059).
        net.minecraft.core.BlockPos warm = new net.minecraft.core.BlockPos(2, 2, 6);
        helper.setBlock(warm, com.trtr.heat.HeatModule.RADIATOR.get());
        com.trtr.heat.SteamDevices.Radiator radiator = helper.getBlockEntity(warm);
        double cold = com.trtr.fluid.Atmosphere.meanK(level, settlement.center()), needed = com.trtr.process.HouseholdRules.warmthMegajoules(cold) * SettlerRules.MARKET_POPULATION;
        int[] burnt = new int[3];
        stock(helper, new ItemStack(com.trtr.TRTRItems.FIREWOOD.get(), 64), new ItemStack(com.trtr.TRTRItems.FIREWOOD.get(), 64), new ItemStack(com.trtr.TRTRItems.FIREWOOD.get(), 64));
        for (int share = 0; share < 3; share++) {
            settlement.people().put(new ItemStack(SettlerModule.COIN.get(), 64));
            int had = stored(helper, com.trtr.TRTRItems.FIREWOOD.get());
            // Heat off the hot side stays in the room, where a hearth sends most of its own up the chimney.
            radiator.delivered(false, needed * 1e6 * 0.15 * share / 2, 1.4);
            radiator.stepSecond();
            Growth.household(level, settlement, survey, SettlerRules.MARKET_POPULATION);
            burnt[share] = had - stored(helper, com.trtr.TRTRItems.FIREWOOD.get());
        }
        helper.assertTrue(needed <= 0 || burnt[0] > 2 && burnt[2] <= 1 && Math.abs(burnt[1] - burnt[0] / 2.0) <= 2, "No heat, half of it, all of it: " + burnt[0] + ", " + burnt[1] + ", " + burnt[2] + " pieces of wood for " + needed + " MJ");
        // The saved data keeps both purses, and the goods a player has put up for sale at the stall.
        ItemStack ore = Compositions.with(Items.RAW_COPPER, Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CHALCOCITE, 2));
        settlement.postOrder(new Settlement.Order(stranger.getUUID(), ore, 1.5));
        var saved = com.trtr.settler.SettlementData.get(level).save(new net.minecraft.nbt.CompoundTag(), level.registryAccess());
        var loaded = com.trtr.settler.SettlementData.load(saved, level.registryAccess()).byId(settlement.id());
        helper.assertTrue(loaded.people().count() == settlement.people().count() && Math.abs(loaded.balance(stranger.getUUID()) - settlement.balance(stranger.getUUID())) < 1e-9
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

        // A trader calls: the steward buys what the card on the flag says is to be kept, on the settlement's account.
        SettlerGameTests.click(helper, owner, SettlerGameTests.STORE_FLAG, com.trtr.settler.StockCardItem.of(new ItemStack(LifeModule.SALT.get()), 8), Direction.UP);
        SettlerEntity trader = Settlements.spawnTrader(level, settlement, helper.absolutePos(CENTER.above()));
        helper.assertTrue(!steward.workStep(), "No credit, no purchases");
        settlement.addCredit(1000);
        double salt = Trading.price(level, settlement, trader.offers().stream().filter(o -> o.stack().is(LifeModule.SALT.get())).findFirst().orElseThrow());
        work(helper, steward);
        helper.assertTrue(stored(helper, LifeModule.SALT.get()) == 8, "Eight and no more: " + stored(helper, LifeModule.SALT.get()));
        helper.assertTrue(settlement.credit() < 1000 - 8 * salt + 1e-9 && settlement.credit() > 0, "Paid from the account: " + settlement.credit());
        trader.discard();
        finish(helper, settlement);
    }

    private static int coins(net.minecraft.world.Container chest) {
        return chest.countItem(SettlerModule.COIN.get());
    }

    /**
     * 邻镇从第一天就在，靠什么过活由地定。主人走通了路，车夫赶过去：他们缺的才要，付得起的才要；换回来的盐是从他们仓里拿的，
     * 付的铸币是从他们钱袋里掏的，一件一枚都对得上。买够了不再买，过一个月用掉了又要。存档以后都还在。
     */
    @GameTest(template = "empty")
    public static void theNextTownTradesOutOfItsOwnStoreAndPurse(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        civ(helper, 0);
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "neighbour-owner");
        Settlement settlement = settlement(helper, owner);
        BlockPos center = helper.absolutePos(CENTER);

        settler(helper, settlement);
        stock(helper, new ItemStack(Items.BREAD, 4));
        Settlements.newDay(level, settlement, Settlements.day(level) + 1);
        Town found = settlement.neighbour();
        double distance = Math.hypot(found.pos().getX() - center.getX(), found.pos().getZ() - center.getZ());
        helper.assertTrue(distance <= SettlerRules.NEIGHBOUR_MAX_DISTANCE + 1, "One settler in the stone age has a town within reach: " + distance);
        // What it lives off really is read from the ground: put a tin greisen where a town stands, and it mines tin.
        var field = GeologyWorld.of(level).field();
        var greisen = field.type("trtr:greisen_tin");
        helper.assertTrue(greisen != null && "trtr:cassiterite_quartz_ore".equals(Towns.goodOf(greisen)), "A tin greisen's main ore is cassiterite");
        BlockPos village = new BlockPos(found.pos().getX() + 4000, 64, found.pos().getZ() + 4000);
        field.addForced(DepositInstance.create(greisen, 1, village.getX(), 64, village.getZ()));
        helper.assertTrue("trtr:cassiterite_quartz_ore".equals(Towns.speciality(level, village)), "A town on a tin greisen lives off cassiterite");

        SettlementData data = SettlementData.get(level);
        Town miners = data.addTown(village, List.of("trtr:cassiterite_quartz_ore"));
        Towns.settle(level, miners, Settlements.day(level) + 40);
        double dug = com.trtr.settler.Workings.taken(level.dimension(), field.intersecting(village.getX() - 8, village.getZ() - 8, village.getX() + 8, village.getZ() + 8).stream()
                .filter(each -> each.type() == greisen).findFirst().orElseThrow().seed());
        helper.assertTrue(dug > 0 && dug < 1, "What they dig comes out of that very deposit: " + dug);
        data.removeTown(miners);

        // ---- a salt works, so that the sums are plain, and the owner walks there
        Town town = data.addTown(center.offset(-900, 0, -600), List.of("trtr:salt", "trtr:alum", "minecraft:leather"));
        settlement.setNeighbour(town);
        // The town it had from the first day, or one left by a test before this, may lie on the road: he would arrive there, and set out afresh.
        for (Town other : List.copyOf(data.towns())) {
            double along = Math.clamp(((other.pos().getX() - center.getX()) * -900 + (other.pos().getZ() - center.getZ()) * -600) / (900.0 * 900 + 600 * 600), 0, 1);
            if (other != town && Math.hypot(other.pos().getX() - center.getX() + 900 * along, other.pos().getZ() - center.getZ() + 600 * along) < 60) data.removeTown(other);
        }
        double guess = settlement.landWay().length();
        owner.setPos(center.getX(), center.getY(), center.getZ());
        for (int step = 0; step <= 40; step++) {
            Ways.step(level, owner);
            owner.setPos(center.getX() - 900 * step / 40.0, center.getY(), center.getZ() - 600 * step / 40.0);
        }
        Ways.step(level, owner);
        helper.assertTrue(settlement.landWay().length() < guess && settlement.landWay().length() > 1000 && Mastery.has(level, owner.getUUID(), Professions.CARTER.id()),
                "He has been there, and knows how long the way is: " + settlement.landWay());

        // ---- the caravan: a carter at an unlinked route flag beside the market stall
        BlockPos flag = new BlockPos(6, 2, 6);
        helper.setBlock(flag, SettlerModule.ROUTE_FLAG.get().defaultBlockState().setValue(FlagBlock.FACING, Direction.NORTH));
        helper.setBlock(flag.east(), SettlerModule.MARKET_STALL.get());
        helper.setBlock(flag.south(), Blocks.BARREL);
        BarrelBlockEntity barrel = (BarrelBlockEntity) helper.getBlockEntity(flag.south());
        ItemStack sheet = new ItemStack(SettlerModule.CHARGE_SHEET.get());
        sheet.set(SettlerModule.SHEET.get(), new ChargeSheet(List.of(new ChargeSheetRules.Op(0, ChargeSheetRules.Kind.CAST, "ingot")), 10));
        barrel.setItem(0, new ItemStack(Items.COPPER_INGOT, 64));
        barrel.setItem(1, sheet.copy());
        barrel.setItem(2, new ItemStack(Items.BEDROCK)); // of no use to anybody
        barrel.setItem(3, new ItemStack(SettlerModule.COIN.get(), 3));
        SettlerEntity carter = settler(helper, settlement);
        helper.assertTrue(assign(helper, owner, carter, flag) == null && carter.profession() == Professions.CARTER, "A carter, with no level to wait for");

        net.minecraft.world.Container store = SettlerGameTests.chest(helper);
        int salt = Towns.stock(level, town, "trtr:salt"), purse = town.purse().count();
        helper.assertTrue(salt > 0 && purse > 0 && Towns.wants(level, town).contains(Need.TOOLS), "They have salt and money, and no good tools");
        work(helper, carter);
        int brought = stored(helper, LifeModule.SALT.get()), left = stored(helper, Items.COPPER_INGOT);
        helper.assertTrue(left > 0 && left < 64, "They buy as much metal as they have use and money for, and the rest comes home: " + left);
        helper.assertTrue(town.technology() == 1 && stored(helper, SettlerModule.CHARGE_SHEET.get()) == 0, "They bought the charge sheet");
        helper.assertTrue(brought > 0 && Towns.stock(level, town, "trtr:salt") == salt - brought, "The salt he brought is out of their store: " + brought);
        helper.assertTrue(coins(barrel) + coins(store) + town.purse().count() == purse + 3, "Coins only changed hands");
        helper.assertTrue(barrel.countItem(Items.BEDROCK) == 1 && carter.carriedCount() == 0, "What nobody wants never left");

        // ---- they have what they need for now; a month on they have worn some of it out, and made more salt
        barrel.clearContent();
        barrel.setItem(0, new ItemStack(Items.COPPER_INGOT, 1));
        while (Towns.sell(level, town, owner.getUUID(), new ItemStack(Items.COPPER_INGOT)) > 0) {}
        int stock = Towns.stock(level, town, "trtr:salt");
        helper.assertTrue(!carter.workStep(), "Nothing they want by the flag: he stays at home");
        Towns.settle(level, town, Settlements.day(level) + 60);
        helper.assertTrue(Towns.stock(level, town, "trtr:salt") > stock, "They have been at work: " + Towns.stock(level, town, "trtr:salt"));
        helper.assertTrue(Towns.sell(level, town, owner.getUUID(), new ItemStack(Items.COPPER_INGOT)) > 0, "and want metal again");

        var saved = data.save(new net.minecraft.nbt.CompoundTag(), level.registryAccess());
        Settlement back = SettlementData.load(saved, level.registryAccess()).byId(settlement.id());
        Town same = back.neighbour();
        helper.assertTrue(back.landWay().equals(settlement.landWay()) && same.purse().count() == town.purse().count() && same.technology() == 1
                && same.owed(owner.getUUID()) == town.owed(owner.getUUID()) && Towns.stock(level, same, "trtr:salt") == Towns.stock(level, town, "trtr:salt"),
                "The road, the store, the purse and what they owe are all in the save");
        data.removeTown(town);
        finish(helper, settlement);
    }

    /** 走一个来回。 */
    private static void trip(GameTestHelper helper, Settlement settlement, SettlerEntity carter, BlockPos flag) {
        Settlement.Run last = settlement.lastRun(helper.absolutePos(flag));
        for (int steps = 0; settlement.lastRun(helper.absolutePos(flag)) == last; steps++) helper.assertTrue(carter.workStep() && steps < 200, "He never comes back from the trip: " + carter.jobData());
    }

    /**
     * 两座镇子各做各的：一座煮盐，一座伐木。工地缺木头，车夫去伐木的那座，有多少买多少，差的留话订下，他们停下别的先做它；
     * 下一趟再去取。一趟装不完就跑几趟，没有别的限制。到过那里，就听说它外头还有哪些镇子。都存得住。
     */
    @GameTest(template = "empty")
    public static void everyTownMakesItsOwnAndCartersTieThemTogether(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        civ(helper, 0);
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "two-town-owner");
        Settlement settlement = settlement(helper, owner);
        SettlementData data = SettlementData.get(level);
        BlockPos center = helper.absolutePos(CENTER);
        Town salters = data.addTown(center.offset(-900, 0, -600), List.of("trtr:salt", "trtr:alum", "minecraft:leather"));
        Town foresters = data.addTown(center.offset(1000, 0, 300), List.of("minecraft:oak_log", "minecraft:leather", "trtr:alum"));
        settlement.setNeighbour(salters);
        helper.assertTrue(settlement.meet(foresters) && !settlement.meet(foresters) && settlement.neighbour() == salters, "Two towns known, the near one first");
        helper.assertTrue(!Towns.name(salters).getString().equals(Towns.name(foresters).getString()), "each with its own name: " + Towns.name(salters).getString());

        // ---- two flags beside two stalls: the second is turned to the foresters
        BlockPos west = new BlockPos(6, 2, 6), east = new BlockPos(6, 2, 1);
        for (BlockPos flag : new BlockPos[] {west, east}) {
            helper.setBlock(flag, SettlerModule.ROUTE_FLAG.get().defaultBlockState().setValue(FlagBlock.FACING, Direction.NORTH));
            helper.setBlock(flag.east(), SettlerModule.MARKET_STALL.get());
            helper.setBlock(flag.south(), Blocks.BARREL);
        }
        helper.assertTrue(settlement.boundFor(helper.absolutePos(east)) == salters, "A flag goes to the near town unless told otherwise");
        owner.setShiftKeyDown(true);
        helper.useBlock(east, owner);
        owner.setShiftKeyDown(false);
        helper.assertTrue(settlement.boundFor(helper.absolutePos(east)) == foresters && settlement.boundFor(helper.absolutePos(west)) == salters, "Each flag has its own town");

        // ---- a building site wants more logs than they have cut
        Towns.ledger(level, foresters);
        int cut = Towns.stock(level, foresters, "minecraft:oak_log"), wanted = cut * 3;
        settlement.stockroom().want(helper.absolutePos(west).above(3), settlement.store(level), List.of(new com.trtr.settler.Stockroom.Want(new ItemStack(Items.OAK_LOG), wanted, net.minecraft.network.chat.Component.empty())));
        BarrelBlockEntity barrel = (BarrelBlockEntity) helper.getBlockEntity(east.south());
        barrel.setItem(0, new ItemStack(Items.COPPER_INGOT, 64));
        for (int slot = 1; slot < 12; slot++) barrel.setItem(slot, new ItemStack(SettlerModule.COIN.get(), 64));
        SettlerEntity carter = settler(helper, settlement);
        Mastery.grant(level, owner.getUUID(), Professions.CARTER.id());
        helper.assertTrue(assign(helper, owner, carter, east) == null, "A carter for the road east");
        int before = Towns.stock(level, salters, "trtr:salt");
        trip(helper, settlement, carter, east);
        int first = stored(helper, Items.OAK_LOG), ordered = foresters.ordered(settlement.id(), "minecraft:oak_log");
        helper.assertTrue(first > 0 && Towns.stock(level, foresters, "minecraft:oak_log") == cut - first, "Logs out of their yard: " + first + " of " + cut);
        helper.assertTrue(ordered > 0 && ordered <= wanted - first && Towns.stock(level, salters, "trtr:salt") == before, "He leaves word for what is still short: " + ordered);
        helper.assertTrue(stored(helper, LifeModule.SALT.get()) == 0, "Nothing of the other town's came this way");
        Settlement.Run run = settlement.lastRun(helper.absolutePos(east));
        helper.assertTrue(run != null && run.kgBack() > 0 && run.ticks() >= 0, "and the flag knows what he brought: " + run);

        // ---- they put the order first, and go past what they would otherwise keep
        Town idle = data.addTown(foresters.pos(), foresters.goods());
        Towns.ledger(level, idle).sell("minecraft:oak_log", first);
        Towns.settle(level, idle, Settlements.day(level) + 12);
        Towns.settle(level, foresters, Settlements.day(level) + 12);
        int made = Towns.stock(level, foresters, "minecraft:oak_log"), usual = Towns.stock(level, idle, "minecraft:oak_log");
        helper.assertTrue(made > usual, "With an order in hand they cut more: " + made + " against " + usual);
        data.removeTown(idle);
        trip(helper, settlement, carter, east);
        int second = stored(helper, Items.OAK_LOG);
        helper.assertTrue(second > first && foresters.ordered(settlement.id(), "minecraft:oak_log") < ordered, "The next trip fetches what is ready: " + second + " after " + first);

        // ---- whoever has been there has heard of the towns beyond
        helper.assertTrue(settlement.towns().size() > 2, "They know of others further on: " + settlement.towns().size());
        for (Town town : settlement.towns()) {
            helper.assertTrue(town == salters || town == foresters || Math.hypot(town.pos().getX() - foresters.pos().getX(), town.pos().getZ() - foresters.pos().getZ()) <= SettlerRules.NEIGHBOUR_MAX_DISTANCE,
                    "Nobody has heard of " + town.pos() + " there");
        }
        Settlement back = SettlementData.load(data.save(new net.minecraft.nbt.CompoundTag(), level.registryAccess()), level.registryAccess()).byId(settlement.id());
        helper.assertTrue(back.towns().size() == settlement.towns().size() && back.neighbour().id() == salters.id() && back.boundFor(helper.absolutePos(east)).id() == foresters.id()
                && back.boundFor(helper.absolutePos(east)).ordered(settlement.id(), "minecraft:oak_log") == foresters.ordered(settlement.id(), "minecraft:oak_log"), "All of it is in the save");

        // ---- on foot to the far town through a nearer one: both ways are known, and it is the far one's whole length
        for (Town town : List.copyOf(data.towns())) { // one left by another test may lie on this road
            double along = Math.clamp(((town.pos().getX() - center.getX()) * 1000.0 + (town.pos().getZ() - center.getZ()) * 300.0) / (1000.0 * 1000 + 300 * 300), 0, 1);
            if (town != foresters && Math.hypot(town.pos().getX() - center.getX() - 1000 * along, town.pos().getZ() - center.getZ() - 300 * along) < 60) data.removeTown(town);
        }
        Town halfway = data.addTown(center.offset(500, 0, 150), List.of("trtr:salt"));
        for (int step = 0; step <= 30; step++) {
            owner.setPos(center.getX() + 1000 * step / 30.0, center.getY(), center.getZ() + 300 * step / 30.0);
            Ways.step(level, owner);
        }
        helper.assertTrue(settlement.trodden(halfway) && settlement.trodden(foresters) && settlement.landWay(halfway).length() < 600 && settlement.landWay(foresters).length() > 900,
                "The town on the way does not cut the journey short: " + settlement.landWay(halfway) + " and " + settlement.landWay(foresters));
        for (Town town : List.copyOf(settlement.towns())) data.removeTown(town);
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
            Town town = SettlementData.get(level).addTown(center, List.of(Towns.speciality(level, center)));
            Towns.materialise(level, town);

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
            // What stands in its barrels is what its books say: take some away and the books know it.
            ItemStack good = Towns.stackOf(town.good());
            BarrelBlockEntity barrel = BlockPos.betweenClosedStream(fire.offset(-8, -8, -4), fire.offset(0, 8, 4)).map(level::getBlockEntity)
                    .filter(entity -> entity instanceof BarrelBlockEntity shelf && shelf.countItem(good.getItem()) > 0).map(BarrelBlockEntity.class::cast).findFirst().orElseThrow();
            int stock = Towns.stock(level, town, town.good()), there = barrel.countItem(good.getItem());
            helper.assertTrue(there == Math.min(stock, 27 * good.getMaxStackSize()), "The barrel shows the store: " + there + " of " + stock);
            barrel.removeItem(0, 1);
            Towns.layOut(level, town);
            helper.assertTrue(Towns.stock(level, town, town.good()) == stock - 1 && barrel.countItem(good.getItem()) == Math.min(stock - 1, 27 * good.getMaxStackSize()),
                    "One piece taken is one piece less");
            SettlementData.get(level).removeTown(town);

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
