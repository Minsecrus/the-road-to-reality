package com.trtr.town;

import static com.trtr.SettlerGameTests.bed;
import static com.trtr.SettlerGameTests.campfire;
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

import com.trtr.TRTR;
import com.trtr.chem.Solution;
import com.trtr.process.TownRules;
import com.trtr.settler.Amenities;
import com.trtr.settler.Plight;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.Settlements;
import com.trtr.settler.Supplies;
import com.trtr.water.Waters;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 镇上的日子、救火、分期的工程和灾后的修补。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class TownGameTests {
    private static String said(ServerLevel level, Settlement settlement) {
        return Supplies.lines(level, settlement).stream().map(line -> line.text().toString()).toList().toString();
    }

    /** 井里的水按人按天取；取干了有人渴着，接上水龙头又有了。没灯没柴也各有各的后果，都写在告示牌上，存得住。 */
    @GameTest(template = "empty", batch = "town")
    public static void theWellGivesOutAndEverybodyKnowsIt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.STONE);
        FakePlayer owner = player(helper, "thirsty-town");
        Settlement settlement = settlement(helper, owner);
        campfire(helper, true);
        for (int z : new int[] {2, 4, 6}) bed(helper, new BlockPos(1, 2, z), true);
        BlockPos at = new BlockPos(7, 2, 7), tap = new BlockPos(7, 2, 1);
        well(helper, at);
        BlockPos water = helper.absolutePos(at.below());
        Waters.openSpring(level, water, 0);
        stock(helper, new ItemStack(Items.BREAD, 64), new ItemStack(Items.TORCH, 64), new ItemStack(Items.COAL, 64));
        SettlerEntity[] people = new SettlerEntity[3];
        for (int i = 0; i < people.length; i++) people[i] = settler(helper, settlement);
        Amenities.forget(settlement);
        long day = Settlements.day(level);
        double before = Waters.available(level, water, water);
        Settlements.newDay(level, settlement, ++day);
        helper.assertTrue(java.util.Arrays.stream(people).allMatch(one -> one.plight() == Plight.NONE), "Water, food, fire and light: " + java.util.Arrays.stream(people).map(SettlerEntity::plight).toList());
        double drunk = before - Waters.available(level, water, water);
        helper.assertTrue(Math.abs(drunk - 3 * TownRules.WATER_MB) < 1, "twenty litres each out of the well: " + drunk + " of " + before);

        // ---- the well drawn down to what one of them drinks; no candles left
        Waters.draw(level, water, Waters.available(level, water, water) - 1.5 * TownRules.WATER_MB);
        helper.assertTrue(stored(helper, Items.TORCH) > 0, "There were torches over");
        for (int slot = 0; slot < 27; slot++) if (com.trtr.SettlerGameTests.chest(helper).getItem(slot).is(Items.TORCH)) com.trtr.SettlerGameTests.chest(helper).setItem(slot, ItemStack.EMPTY);
        for (int i = 0; i < 2; i++) Settlements.newDay(level, settlement, ++day);
        long thirsty = java.util.Arrays.stream(people).filter(one -> one.plight() == Plight.THIRSTY || one.offWorkDays() > 0).count();
        helper.assertTrue(thirsty >= 2 && said(level, settlement).contains("water_dry"), "The well gives out: " + thirsty + " " + said(level, settlement));
        helper.assertTrue(settlement.population() == 3, "Nobody has left yet: the third dry day sends them away: " + settlement.population());

        // ---- a tap on a main, full; they drink, and the board turns green
        helper.setBlock(tap, TownModule.STANDPIPE.get());
        StandpipeBlockEntity stand = helper.getBlockEntity(tap);
        helper.assertTrue(stand.fill(Solution.water(5000)) == StandpipeBlockEntity.CAPACITY_MB && helper.getBlockState(tap).getValue(StandpipeBlock.WET), "The main fills it");
        stand.loadWithComponents(stand.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
        Amenities.forget(settlement);
        Settlements.newDay(level, settlement, ++day);
        helper.assertTrue(stand.volume() < StandpipeBlockEntity.CAPACITY_MB - 50 && java.util.Arrays.stream(people).noneMatch(one -> one.plight() == Plight.THIRSTY),
                "They draw on the tap: " + stand.volume() + " " + said(level, settlement));
        helper.assertTrue(java.util.Arrays.stream(people).anyMatch(one -> one.plight() == Plight.DARK || one.offWorkDays() > 0) && said(level, settlement).contains("plight"), "and sit in the dark: " + said(level, settlement));
        // The well gone altogether, the tap alone is clean water; what is not fit to drink makes them ill, and the board says so.
        helper.setBlock(at, Blocks.STONE);
        helper.setBlock(at.below(), Blocks.STONE);
        helper.assertTrue(com.trtr.settler.Facilities.survey(level, settlement).water(), "A tap is as good as a well");
        stand.take(StandpipeBlockEntity.CAPACITY_MB);
        stand.fill(Solution.of(800, com.trtr.chem.FluidSubstances.COPPER_SULFATE, 0.1));
        Amenities.forget(settlement);
        var survey = com.trtr.settler.Facilities.survey(level, settlement);
        helper.assertTrue(!survey.water() && survey.foulWater() && helper.absolutePos(tap).equals(survey.badWell()) && said(level, settlement).contains("water_foul"), "Blue vitriol out of the tap: " + said(level, settlement));
        helper.assertTrue(Stakes.of(level, helper.absolutePos(tap)).weight() == Stakes.Weight.LIFE && Stakes.of(level, helper.absolutePos(tap)).people() == 3, "Three people drink from it");
        CompoundTag saved = new CompoundTag();
        people[0].addAdditionalSaveData(saved);
        helper.assertTrue(saved.contains("drank_day") && saved.contains("plight"), "The day he drank is saved");
        finish(helper, settlement);
    }

    /** 走着的一天：早上提水，夜里上床；着火了提着桶去，火灭在房子烧光以前。 */
    @GameTest(template = "empty", batch = "town_day", timeoutTicks = 2400)
    public static void theyFetchWaterPutOutTheFireAndGoToBed(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        level.setDayTime(1000);
        floor(helper, Blocks.STONE);
        FakePlayer owner = player(helper, "fire-town");
        Settlement settlement = settlement(helper, owner);
        campfire(helper, true);
        for (int z : new int[] {2, 6}) bed(helper, new BlockPos(1, 2, z), true);
        BlockPos at = new BlockPos(7, 2, 7);
        well(helper, at);
        Amenities.forget(settlement);
        SettlerEntity[] people = {settler(helper, settlement), settler(helper, settlement)};
        BlockPos[] planks = {new BlockPos(6, 2, 1), new BlockPos(7, 2, 1), new BlockPos(6, 3, 1)};
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(people[0].drankOn() && people[1].drankOn(), "Each fetches a pail of water"))
                .thenExecute(() -> {
                    for (BlockPos plank : planks) helper.setBlock(plank, Blocks.STONE_BRICKS);
                    helper.setBlock(planks[1].above(), Blocks.FIRE);
                    helper.setBlock(planks[0].south(), Blocks.FIRE);
                    helper.assertTrue(!FireWatch.burning(level, settlement).isEmpty(), "Somebody has seen the fire");
                })
                .thenWaitUntil(() -> helper.assertTrue(FireWatch.burning(level, settlement).isEmpty(), "They put it out"))
                .thenExecute(() -> level.setDayTime(14_000))
                .thenWaitUntil(() -> helper.assertTrue(people[0].isSleeping() && people[1].isSleeping(), "They go to bed: " + people[0].position() + people[1].position()))
                .thenExecute(() -> level.setDayTime(24_000))
                .thenWaitUntil(() -> helper.assertTrue(!people[0].isSleeping() && !people[1].isSleeping(), "and get up in the morning"))
                .thenExecute(() -> {
                    level.setDayTime(1000);
                    finish(helper, settlement);
                });
    }

    private static void hut(GameTestHelper helper, BlockPos corner) {
        for (int x = 0; x < 3; x++) for (int z = 0; z < 3; z++) {
            for (int y = 0; y < 2; y++) if (x != 1 || z != 1) helper.setBlock(corner.offset(x, y, z), x == 1 && z == 0 ? Blocks.AIR : Blocks.OAK_PLANKS);
            helper.setBlock(corner.offset(x, 2, z), Blocks.OAK_SLAB);
        }
        BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
        helper.setBlock(corner.offset(1, 0, 0), door);
        helper.setBlock(corner.offset(1, 1, 0), door.setValue(DoorBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
    }

    /**
     * 量下一间小屋，挂到工程牌上：原地的那张立刻算完工，养护着；照样转个方向再造一座是第二期，缺什么写在牌子上、记在仓库的簿子里，料到了才造得完。
     * 烧掉一角，先补回来；主人自己拆的，拿空白图重画就不再补。
     */
    @GameTest(template = "plant")
    public static void aHouseIsDrawnBuiltAgainAndMended(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) helper.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        FakePlayer owner = player(helper, "builder-owner");
        Settlement settlement = settlement(helper, owner);
        settlement.setRadius(12);
        BlockPos home = new BlockPos(9, 2, 3), copy = new BlockPos(13, 2, 9), at = new BlockPos(6, 2, 6);
        hut(helper, home);
        ItemStack sheet = DrawingItem.draw(level, helper.absolutePos(home), helper.absolutePos(home.offset(2, 2, 2)));
        int blocks = DrawingItem.sheet(sheet).count();
        helper.assertTrue(blocks == 7 * 2 + 2 + 9, "Walls, a door and a roof: " + blocks);

        helper.setBlock(at, TownModule.WORKS_BOARD.get());
        WorksBoardBlockEntity board = helper.getBlockEntity(at);
        board.hang(sheet);
        helper.assertTrue(board.gaps().isEmpty() && board.lines().toString().contains("works.trtr.sound"), "It stands as drawn: " + board.lines());
        // The second stage: the same house turned a quarter round, ten steps off, with soil where its corner goes.
        sheet.set(TownModule.SHEET.get(), DrawingItem.sheet(sheet).placed(helper.absolutePos(copy), 1));
        helper.setBlock(copy, Blocks.DIRT);
        board.hang(sheet);
        helper.assertTrue(board.gaps().size() == blocks && !board.damaged() && board.lacks(new ItemStack(Items.OAK_PLANKS)) == 14 && board.lacks(new ItemStack(Items.OAK_DOOR)) == 1,
                "All of it is to be built: " + board.gaps().size() + board.lines());
        helper.assertTrue(settlement.stockroom().save(level.registryAccess()).getList("wants", 10).size() == 3, "and the store is asked for planks, slabs and a door");

        SettlerEntity builder = settler(helper, settlement);
        builder.assign(Professions.get("builder"), helper.absolutePos(at));
        stock(helper, new ItemStack(Items.OAK_PLANKS, 10), new ItemStack(Items.OAK_SLAB, 9), new ItemStack(Items.IRON_SHOVEL));
        work(helper, builder);
        board.look();
        helper.assertTrue(board.lacks(new ItemStack(Items.OAK_PLANKS)) == 4 && !helper.getBlockState(copy).is(Blocks.DIRT), "He digs the corner out and lays what there is: " + board.lines());
        helper.setBlock(copy.offset(-1, 0, 0), helper.getBlockState(copy.offset(-1, 0, 0)).canBeReplaced() ? Blocks.OAK_PLANKS.defaultBlockState() : helper.getBlockState(copy.offset(-1, 0, 0)));
        stock(helper, new ItemStack(Items.OAK_PLANKS, 8), new ItemStack(Items.OAK_DOOR), new ItemStack(Items.OAK_SLAB, 9));
        for (int i = 0; i < 4; i++) {
            work(helper, builder);
            board.look();
        }
        helper.assertTrue(board.gaps().isEmpty() && board.lines().toString().contains("sound"), "Both houses stand: " + board.lines());
        int planks = stored(helper, Items.OAK_PLANKS) + builder.carried(stack -> stack.is(Items.OAK_PLANKS));
        helper.assertTrue(planks == 4, "Fourteen planks went in, the rest are in the store: " + planks);
        board.loadWithComponents(board.saveWithFullMetadata(level.registryAccess()), level.registryAccess());

        // ---- a corner burns, and the door with it
        helper.setBlock(home, Blocks.AIR);
        helper.setBlock(home.offset(1, 1, 0), Blocks.AIR);
        helper.setBlock(home.offset(1, 0, 0), Blocks.AIR);
        board.look();
        helper.assertTrue(board.damaged() && board.gaps().size() == 3 && board.lacks(new ItemStack(Items.OAK_DOOR)) == 1, "Three blocks gone: " + board.gaps() + board.lines());
        stock(helper, new ItemStack(Items.OAK_DOOR));
        work(helper, builder);
        board.look();
        helper.assertTrue(board.gaps().isEmpty() && helper.getBlockState(home.offset(1, 1, 0)).is(Blocks.OAK_DOOR), "Mended, both halves of the door: " + board.lines());

        // ---- a chimney higher than he can reach: not without scaffolding, and that comes down again
        BlockPos shaft = new BlockPos(14, 2, 2), chimney = new BlockPos(3, 2, 12);
        for (int y = 0; y < 8; y++) helper.setBlock(shaft.above(y), Blocks.STONE_BRICKS);
        board.hang(DrawingItem.sheet(DrawingItem.draw(level, helper.absolutePos(shaft), helper.absolutePos(shaft.above(7)))).on(helper.absolutePos(chimney), 0));
        stock(helper, new ItemStack(Items.STONE_BRICKS, 8));
        work(helper, builder);
        int reached = 0;
        while (helper.getBlockState(chimney.above(reached)).is(Blocks.STONE_BRICKS)) reached++;
        helper.assertTrue(reached > 3 && reached < 8, "He stops where his arms end: " + reached);
        stock(helper, new ItemStack(Items.SCAFFOLDING, 6));
        board.look();
        work(helper, builder);
        board.look();
        helper.assertTrue(helper.getBlockState(chimney.above(7)).is(Blocks.STONE_BRICKS) && board.gaps().isEmpty(), "With scaffolding he tops it out: " + board.lines());
        helper.assertTrue(stored(helper, Items.SCAFFOLDING) + builder.carried(stack -> stack.is(Items.SCAFFOLDING)) == 6, "and the scaffolding is none the less for it");

        // ---- pulled down on purpose: a blank sheet says so
        helper.setBlock(home.offset(2, 1, 2), Blocks.AIR);
        board.look();
        helper.assertTrue(board.damaged(), "He takes a plank out himself");
        board.hang(new ItemStack(TownModule.DRAWING.get()));
        helper.assertTrue(!board.damaged() && board.gaps().isEmpty(), "and has it drawn again as it is: " + board.lines());
        helper.setBlock(at, Blocks.AIR);
        helper.assertTrue(settlement.stockroom().save(level.registryAccess()).getList("wants", 10).isEmpty(), "No board, nothing wanted");
        finish(helper, settlement);
    }
}
