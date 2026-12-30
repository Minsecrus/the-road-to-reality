package com.trtr;

import static com.trtr.SettlerGameTests.BEDS;
import static com.trtr.SettlerGameTests.CENTER;
import static com.trtr.SettlerGameTests.assign;
import static com.trtr.SettlerGameTests.bed;
import static com.trtr.SettlerGameTests.civ;
import static com.trtr.SettlerGameTests.finish;
import static com.trtr.SettlerGameTests.floor;
import static com.trtr.SettlerGameTests.player;
import static com.trtr.SettlerGameTests.settlement;
import static com.trtr.SettlerGameTests.settler;
import static com.trtr.SettlerGameTests.stock;
import static com.trtr.SettlerGameTests.stored;
import static com.trtr.SettlerGameTests.well;
import static com.trtr.SettlerGameTests.work;

import java.util.List;
import java.util.UUID;

import com.trtr.bronze.BronzeModule;
import com.trtr.geology.GeologyWorld;
import com.trtr.life.LifeModule;
import com.trtr.process.ChargeSheetRules;
import com.trtr.process.RoadRules;
import com.trtr.process.SettlerRules;
import com.trtr.process.TradeRules;
import com.trtr.process.geo.DepositInstance;
import com.trtr.settler.CarterJob;
import com.trtr.settler.ChargeSheet;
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
import com.trtr.settler.Store;
import com.trtr.settler.Trading;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 需求与聚落成长（docs/021 需求表、聚落成长表、邻近聚落、聚落设施）。搭法同 {@link SettlerGameTests}。
 * 人口门槛用名册里的名字凑数（和行商的测试一样），要干活的才是真的居民实体。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class SettlerGrowthGameTests {
    private static void crowd(Settlement settlement, int population) {
        while (settlement.population() < population) settlement.addResident(UUID.randomUUID());
    }

    @GameTest(template = "empty")
    public static void lodgingNeedsADoorAndFromLevelTwoAWellLightAndWalls(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        civ(helper, 2);
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "needs-owner");
        Settlement settlement = settlement(helper, owner);
        SettlerEntity settler = settler(helper, settlement);
        stock(helper, new ItemStack(Items.BREAD, 64));
        // A roofed bed and nothing else.
        bed(helper, BEDS[0], true);
        helper.setBlock(BEDS[0].west(), Blocks.AIR);
        helper.setBlock(BEDS[0].west().above(), Blocks.AIR);
        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(settler.satisfaction() == 40, "A bed under a roof, no door, no well: 60 - 10 - 10, got " + settler.satisfaction());
        bed(helper, BEDS[0], true);
        Facilities.Survey survey = Facilities.survey(level, settlement);
        helper.assertTrue(survey.beds() == 1 && survey.homes() == 1 && !survey.well() && !survey.safe(), "The door makes it a home: " + survey);
        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(settler.satisfaction() == 50, "With a door: " + settler.satisfaction());
        // A well head with no water under it is no well.
        BlockPos wellPos = new BlockPos(7, 2, 7);
        helper.setBlock(wellPos, SettlerModule.WELL.get());
        helper.assertTrue(Facilities.wellDepth(level, helper.absolutePos(wellPos)) < 0, "Dry");
        well(helper, wellPos);
        helper.assertTrue(Facilities.wellDepth(level, helper.absolutePos(wellPos)) == 1, "Water one block down");
        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(settler.satisfaction() == 60, "With a well: " + settler.satisfaction());
        // Light by the bed and a fence round it: safe at night. The light engine needs a moment.
        helper.setBlock(BEDS[0].east().south(), Blocks.TORCH);
        for (int i = 0; i < Facilities.WALL_PER_BED; i++) helper.setBlock(new BlockPos(4 + i, 2, 8), Blocks.OAK_FENCE);
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(Facilities.survey(level, settlement).litBeds() == 1, "the light has not spread yet")).thenExecute(() -> {
            civ(helper, 2); // the level is server-wide: other tests have run and reset it in the meantime
            Facilities.Survey lit = Facilities.survey(level, settlement);
            helper.assertTrue(lit.litBeds() == 1 && lit.enclosedBeds() == 1 && lit.safe(), "Lit and fenced: " + lit);
            Settlements.dailyUpdate(level, settlement);
            helper.assertTrue(settler.satisfaction() == 65, "Safe at night: " + settler.satisfaction());
            civ(helper, 1);
            Settlements.dailyUpdate(level, settlement);
            helper.assertTrue(settler.satisfaction() == 60, "At level 1 neither well nor walls count: " + settler.satisfaction());
            finish(helper, settlement);
        });
    }

    /** 真的走过去干活，不靠 workStep 推进：采集工自己绕过一道墙拾散石，再走回仓库放下。 */
    @GameTest(template = "empty", batch = "settler_walk", timeoutTicks = 3000)
    public static void aGathererWalksRoundAWallAndBringsTheStonesHome(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        level.setDayTime(1000);
        civ(helper, 1);
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "walk-owner");
        Settlement settlement = settlement(helper, owner);
        bed(helper, BEDS[0], true);
        stock(helper, new ItemStack(Items.BREAD, 16));
        for (int x = 0; x < 8; x++) {
            helper.setBlock(new BlockPos(x, 2, 7), Blocks.STONE_BRICKS);
            helper.setBlock(new BlockPos(x, 3, 7), Blocks.STONE_BRICKS);
        }
        BlockPos flag = new BlockPos(4, 2, 6);
        helper.setBlock(flag, SettlerModule.GATHER_FLAG.get());
        BlockPos[] stones = {new BlockPos(1, 2, 8), new BlockPos(3, 2, 8)};
        for (BlockPos stone : stones) helper.setBlock(stone, TRTRBlocks.LOOSE_STONE.get());
        SettlerEntity settler = settler(helper, settlement);
        Mastery.grant(level, owner.getUUID(), Professions.GATHERER.id());
        helper.assertTrue(assign(helper, owner, settler, flag) == null, "A gatherer");
        settler.setWorkRadius(5);
        helper.startSequence().thenWaitUntil(() -> {
            for (BlockPos stone : stones) helper.assertBlockNotPresent(TRTRBlocks.LOOSE_STONE.get(), stone);
            helper.assertTrue(settler.carriedCount() == 0 && stored(helper, stack -> !stack.is(Items.BREAD)) > 0, "Nothing brought home yet; the settler is at "
                    + helper.relativePos(settler.blockPosition()) + " with " + settler.carriedCount());
        }).thenExecute(() -> finish(helper, settlement));
    }

    @GameTest(template = "empty", skyAccess = true) // a sign under the open sky must not count as an infirmary
    public static void sickAndInjuredSettlersStayOffWorkAndAnInfirmaryMendsThemFaster(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        civ(helper, 4);
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "sick-owner");
        Settlement settlement = settlement(helper, owner);
        bed(helper, BEDS[0], true);
        well(helper, new BlockPos(7, 2, 7));
        stock(helper, new ItemStack(Items.BREAD, 64));
        SettlerEntity settler = settler(helper, settlement);
        BlockPos flag = new BlockPos(4, 2, 6);
        helper.setBlock(flag, SettlerModule.GATHER_FLAG.get());
        for (int i = 0; i < 6; i++) helper.setBlock(new BlockPos(3 + i % 3, 2, 2 + i / 3), TRTRBlocks.LOOSE_STONE.get());
        Mastery.grant(level, owner.getUUID(), Professions.GATHERER.id());
        helper.assertTrue(assign(helper, owner, settler, flag) == null, "A gatherer");
        settler.setWorkRadius(4);
        helper.assertTrue(settler.workStep(), "Fit for work");

        // A day in polluted air: sick, off work for three days.
        ChunkPos chunk = new ChunkPos(helper.absolutePos(CENTER));
        com.trtr.environment.Pollution.addAirborne(level, helper.absolutePos(CENTER), 4000, 400, 0, 0);
        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(settler.offWorkDays() == SettlerRules.SICK_DAYS && !settler.workStep(),
                "Sick from the air: " + settler.offWorkDays() + " days off");
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) com.trtr.environment.Pollution.clear(level, new ChunkPos(chunk.x + dx, chunk.z + dz));
        }
        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(settler.offWorkDays() == 2 && !settler.workStep(), "Clean air: a day better, still in bed");
        // An infirmary: a sign in a roofed room. It heals two days a night.
        BlockPos sign = new BlockPos(6, 2, 2);
        helper.setBlock(sign, SettlerModule.INFIRMARY_SIGN.get());
        helper.assertTrue(!Facilities.survey(level, settlement).infirmary(), "A sign under the open sky is no infirmary");
        helper.setBlock(sign.above(2), Blocks.OAK_PLANKS);
        helper.assertTrue(Facilities.survey(level, settlement).infirmary(), "Under a roof it is");
        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(settler.offWorkDays() == 0 && settler.workStep(), "Two days mended in one night: back at work");

        // An injury (a rock fall, a burn): two days, one with the infirmary.
        settler.invulnerableTime = 0;
        settler.hurt(level.damageSources().fallingBlock(null), 4.0F);
        helper.assertTrue(settler.injuredToday(), "Hurt at work");
        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(settler.offWorkDays() == SettlerRules.INJURY_DAYS && !settler.workStep(), "Injured: two days off");
        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(settler.offWorkDays() == 0, "The infirmary has him back the day after");
        finish(helper, settlement);
    }

    @GameTest(template = "empty", skyAccess = true) // no barrier ceiling: beds and the school need real roofs
    public static void aSchoolGivesNewcomersAHeadStartFromLevelFive(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        SettlerGameTests.campfire(helper, true);
        for (BlockPos foot : BEDS) bed(helper, foot, true);
        FakePlayer owner = player(helper, "school-owner");
        Settlement settlement = settlement(helper, owner);
        civ(helper, 5);
        helper.assertTrue(Settlements.arrivalCheck(level, settlement) == 1, "A wanderer arrives");
        SettlerEntity first = Settlements.residents(level, settlement).get(0);
        helper.assertTrue(first.workDays() == 0, "No school: he starts from nothing");
        BlockPos sign = new BlockPos(6, 2, 2);
        helper.setBlock(sign, SettlerModule.SCHOOL_SIGN.get());
        helper.setBlock(sign.above(2), Blocks.OAK_PLANKS);
        helper.assertTrue(Facilities.survey(level, settlement).school(), "A school sign under a roof is a school");
        stock(helper, new ItemStack(Items.BREAD, 64));
        int arrived = Settlements.arrivalCheck(level, settlement);
        helper.assertTrue(arrived >= 1, "More come");
        for (SettlerEntity resident : Settlements.residents(level, settlement)) {
            if (resident == first) continue;
            helper.assertTrue(resident.workDays() == SettlerRules.SCHOOL_START_DAYS && resident.output() > first.output(),
                    "Schooled newcomers arrive with five days' practice and work faster for it");
        }
        civ(helper, 4);
        settlement.removeResident(first.getUUID());
        first.discard();
        helper.assertTrue(Settlements.arrivalCheck(level, settlement) == 1, "Another, at level 4");
        helper.assertTrue(Settlements.residents(level, settlement).stream().anyMatch(resident -> resident.workDays() == 0),
                "Below level 5 the school counts for nothing");
        finish(helper, settlement);
    }

    @GameTest(template = "empty", skyAccess = true) // the roof to mend and the garden need the sky
    public static void fiveSettlersMendTheirRoofsAndKeepAKitchenGarden(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        civ(helper, 1);
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "garden-owner");
        Settlement settlement = settlement(helper, owner);
        bed(helper, BEDS[0], false);
        stock(helper, new ItemStack(Items.OAK_PLANKS, 2), new ItemStack(Items.WHEAT_SEEDS, 3));
        crowd(settlement, 4);
        Growth.Chores none = Growth.daily(level, settlement);
        helper.assertTrue(none.repaired() == 0 && none.planted() == 0, "Four people do not yet look after themselves");
        crowd(settlement, 5);
        Growth.Chores first = Growth.daily(level, settlement);
        BlockPos head = BEDS[0].east();
        helper.assertTrue(first.repaired() == 1 && helper.getBlockState(head.above(2)).is(Blocks.OAK_PLANKS)
                && stored(helper, Items.OAK_PLANKS) == 1, "Five do: a plank from the store over the leaking bed");
        helper.assertTrue(Settlements.beds(level, helper.absolutePos(CENTER), 4).size() == 1, "The bed is lodging again");
        helper.assertTrue(first.planted() == 1 && stored(helper, Items.WHEAT_SEEDS) == 2, "And one garden plot is dug and sown");
        BlockPos plot = null;
        for (BlockPos pos : BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(8, 1, 8))) {
            if (helper.getBlockState(pos).is(Blocks.FARMLAND) && helper.getBlockState(pos.above()).getBlock() instanceof CropBlock) {
                plot = pos.immutable();
            }
        }
        helper.assertTrue(plot != null && plot.distManhattan(head.below()) <= 2 * Growth.GARDEN_RANGE, "The plot lies by the bed: " + plot);
        Growth.Chores second = Growth.daily(level, settlement);
        helper.assertTrue(second.repaired() == 0 && second.planted() == 0, "Five mouths, one plot: no second");
        // Ripe: reaped into the store, and sown again from the crop's own seed.
        BlockState crop = helper.getBlockState(plot.above());
        helper.setBlock(plot.above(), ((CropBlock) crop.getBlock()).getStateForAge(((CropBlock) crop.getBlock()).getMaxAge()));
        Growth.Chores third = Growth.daily(level, settlement);
        helper.assertTrue(third.reaped() == 1 && stored(helper, Items.WHEAT) >= 1, "The ripe wheat is in the store");
        helper.assertTrue(helper.getBlockState(plot.above()).getBlock() instanceof CropBlock again && !again.isMaxAge(helper.getBlockState(plot.above())),
                "The plot is sown again");
        finish(helper, settlement);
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
        helper.assertTrue(stored(helper, LifeModule.SALT.get()) == StewardJobLevel.RESTOCK && stored(helper, Items.WHEAT_SEEDS) == StewardJobLevel.RESTOCK,
                "Eight of each: " + stored(helper, LifeModule.SALT.get()));
        helper.assertTrue(stored(helper, Items.MELON_SEEDS) == 4, "or all there is");
        helper.assertTrue(settlement.credit() < 100 - 8 * salt + 1e-9 && settlement.credit() > 0, "Paid from the account: " + settlement.credit());
        trader.discard();
        finish(helper, settlement);
    }

    /** Keeps the test readable. */
    private static final class StewardJobLevel {
        static final int RESTOCK = com.trtr.settler.StewardJob.RESTOCK_LEVEL;
    }

    @GameTest(template = "empty")
    public static void residentMarketSellsComfortsFromTheStoreFromThirtyPeople(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        civ(helper, 2);
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "market-owner");
        Settlement settlement = settlement(helper, owner);
        helper.setBlock(new BlockPos(6, 2, 6), SettlerModule.MARKET_STALL.get());
        stock(helper, new ItemStack(BronzeModule.JAR.get(), 4));
        crowd(settlement, 29);
        Facilities.Survey survey = Facilities.survey(level, settlement);
        helper.assertTrue(survey.stall() && !Growth.market(level, settlement, survey, 29) && stored(helper, BronzeModule.JAR.get()) == 4,
                "Twenty-nine people: the stall only shows prices");
        crowd(settlement, 30);
        double jar = Prices.local(level, settlement, new ItemStack(BronzeModule.JAR.get()));
        helper.assertTrue(Double.isFinite(jar) && jar > 0, "A jar has a price: " + jar);
        helper.assertTrue(Growth.market(level, settlement, survey, 30), "Thirty: the market sells");
        helper.assertTrue(stored(helper, BronzeModule.JAR.get()) == 1, "Thirty person-days buy three jars: " + stored(helper, BronzeModule.JAR.get()));
        helper.assertTrue(settlement.credit() >= jar - 1e-9 && settlement.credit() <= 3 * jar + 1e-9,
                "Their price comes back to the account, each at the price of the moment: " + settlement.credit());
        helper.assertTrue(Growth.market(level, settlement, survey, 10) && stored(helper, BronzeModule.JAR.get()) == 0,
                "Ten more person-days take the last jar");
        helper.assertTrue(!Growth.market(level, settlement, survey, 30), "An empty stall pleases nobody");
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void neighbourSettlementSpecialisesByGeologyTradesByCaravanAndBuysCharts(GameTestHelper helper) {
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

        // ---- roads and a dock: cheaper goods, shorter trips, and the itinerant trader charges less freight too
        int slow = CarterJob.caravanTicks(level, settlement);
        SettlerEntity trader = Settlements.spawnTrader(level, settlement, helper.absolutePos(CENTER.above()));
        SettlerEntity.Offer offer = trader.offers().get(0);
        helper.assertTrue(Trading.freight(level, settlement, offer) == offer.freight(), "No road: the listed freight");
        floor(helper, SettlerModule.STONE_SLAB_ROAD.get());
        Facilities.Survey paved = Facilities.survey(level, settlement);
        helper.assertTrue(Math.abs(paved.roadQuality() - 1.0) < 1e-9, "A slab road all the way out: " + paved.roadQuality());
        helper.assertTrue(Math.abs(Trading.freight(level, settlement, offer) - RoadRules.freight(offer.freight(), 1, false)) < 1e-9
                && Trading.freight(level, settlement, offer) < offer.freight(), "The trader's freight falls with the road");
        helper.assertTrue(Neighbours.price(level, settlement) < price && CarterJob.caravanTicks(level, settlement) <= slow,
                "So does the neighbour's price, and the caravan is no slower");
        BlockPos post = new BlockPos(2, 2, 7);
        helper.setBlock(post, SettlerModule.MOORING_POST.get());
        helper.setBlock(post.north().below(2), Blocks.DIRT);
        helper.setBlock(post.north().below(), Blocks.WATER);
        Facilities.Survey docked = Facilities.survey(level, settlement);
        helper.assertTrue(docked.dock() && Math.abs(Trading.freight(level, settlement, offer) - RoadRules.freight(offer.freight(), 1, true)) < 1e-9,
                "A dock lowers it again: " + Trading.freight(level, settlement, offer));
        trader.discard();
        finish(helper, settlement);
    }
}
