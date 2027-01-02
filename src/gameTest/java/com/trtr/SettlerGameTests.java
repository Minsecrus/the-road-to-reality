package com.trtr;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

import com.mojang.authlib.GameProfile;
import com.trtr.block.BellowsBlock;
import com.trtr.block.CrucibleFurnaceBlock;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.civ.CivModule;
import com.trtr.civ.Civilization;
import com.trtr.component.Compositions;
import com.trtr.process.ChargeSheetRules;
import com.trtr.process.CivLedger;
import com.trtr.process.OreDressing;
import com.trtr.process.Ores;
import com.trtr.settler.ChargeSheet;
import com.trtr.settler.ChargeSheets;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.settler.Settlements;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import com.trtr.settler.SmelterJob;
import com.trtr.settler.WorkTagItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 移民模块的测试共用的搭法，加上两条：过日子的账，配料单重放。数值规则由 JUnit 覆盖（SettlerRulesTest、EconomyTest、ChargeSheetRulesTest）。
 * 文明等级和游戏规则是全服状态：同步测试在一刻之内跑完，结尾复位并拆掉自己的聚落。真的走路干活的在 {@link SettlerWalkGameTests}。
 * 场景是 9×6×9 的空结构，聚落半径收在结构以内，免得碰到旁边的测试。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class SettlerGameTests {
    public static final BlockPos CENTER = new BlockPos(4, 2, 4);
    public static final BlockPos CHEST = new BlockPos(0, 2, 0);
    public static final BlockPos STORE_FLAG = new BlockPos(1, 2, 0);
    private static final int MAX_STEPS = 200;

    // ---- scene helpers

    public static FakePlayer player(GameTestHelper helper, String name) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8;
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(CENTER.above()));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    static void civ(GameTestHelper helper, int level) {
        MinecraftServer server = helper.getLevel().getServer();
        server.getGameRules().getRule(CivModule.civTeamScopeRule()).set(false, server);
        Civilization.set(server, CivLedger.SERVER, level);
    }

    public static void floor(GameTestHelper helper, Block block) {
        for (int x = 0; x < 9; x++) {
            for (int z = 0; z < 9; z++) {
                helper.setBlock(new BlockPos(x, 1, z), block);
            }
        }
    }

    /** A settlement centred on the structure, exactly as wide as it, with a chest under a storage flag. */
    public static Settlement settlement(GameTestHelper helper, FakePlayer owner) {
        ServerLevel level = helper.getLevel();
        Settlement settlement = Settlements.found(level, helper.absolutePos(CENTER), owner.getUUID());
        settlement.setRadius(4);
        // Pollution counts against the settlers' mood: start from clean air, whatever a test next door has emitted.
        com.trtr.environment.Pollution.clear(level, new net.minecraft.world.level.ChunkPos(helper.absolutePos(CENTER)));
        // Founding scans the default 32-block radius, which reaches the storage flags of tests next door (their scenes
        // stay standing after they finish): keep only flags inside this test's own 9 x 9 structure, or goods delivered
        // "to the store" can end up in a neighbour's chest.
        for (BlockPos flag : java.util.List.copyOf(settlement.storageFlags())) {
            BlockPos local = helper.relativePos(flag);
            if (local.getX() < 0 || local.getX() > 8 || local.getZ() < 0 || local.getZ() > 8) settlement.removeStorage(flag);
        }
        helper.setBlock(CHEST, Blocks.CHEST);
        helper.setBlock(STORE_FLAG, SettlerModule.STORAGE_FLAG.get());
        helper.assertTrue(settlement.storageFlags().contains(helper.absolutePos(STORE_FLAG)), "Placing a storage flag registers it");
        return settlement;
    }

    public static void finish(GameTestHelper helper, Settlement settlement) {
        ServerLevel level = helper.getLevel();
        Settlements.residents(level, settlement).forEach(SettlerEntity::discard);
        SettlementData.get(level).remove(settlement);
        civ(helper, 0);
        helper.succeed();
    }

    public static ChestBlockEntity chest(GameTestHelper helper) {
        return (ChestBlockEntity) helper.getBlockEntity(CHEST);
    }

    public static void stock(GameTestHelper helper, ItemStack... stacks) {
        ChestBlockEntity chest = chest(helper);
        int slot = 0;
        while (slot < chest.getContainerSize() && !chest.getItem(slot).isEmpty()) slot++;
        for (ItemStack stack : stacks) {
            chest.setItem(slot++, stack);
        }
    }

    public static int stored(GameTestHelper helper, Predicate<ItemStack> filter) {
        ChestBlockEntity chest = chest(helper);
        int total = 0;
        for (int slot = 0; slot < chest.getContainerSize(); slot++) {
            if (filter.test(chest.getItem(slot))) total += chest.getItem(slot).getCount();
        }
        return total;
    }

    public static int stored(GameTestHelper helper, Item item) {
        return stored(helper, stack -> stack.is(item));
    }

    public static SettlerEntity settler(GameTestHelper helper, Settlement settlement) {
        return Settlements.spawnSettler(helper.getLevel(), settlement, helper.absolutePos(CENTER.offset(1, 0, 1)));
    }

    /** Assign through the real flow: tag on the settler, then tag on the workstation. Returns the refusal, or null. */
    static Component assign(GameTestHelper helper, FakePlayer player, SettlerEntity settler, BlockPos station) {
        ItemStack tag = new ItemStack(SettlerModule.WORK_TAG.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, tag);
        settler.interact(player, InteractionHand.MAIN_HAND);
        helper.assertTrue(settler.getUUID().equals(tag.get(SettlerModule.SETTLER_REF.get())), "The tag takes the settler's name");
        Component refusal = WorkTagItem.assign(helper.getLevel(), player, tag, helper.absolutePos(station));
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return refusal;
    }

    /** Run the work loop until the settler has nothing more to do. Returns the number of steps taken. */
    public static int work(GameTestHelper helper, SettlerEntity settler) {
        int steps = 0;
        while (settler.workStep()) {
            helper.assertTrue(++steps < MAX_STEPS, "Work loop does not settle");
        }
        return steps;
    }

    public static void bed(GameTestHelper helper, BlockPos foot, boolean roofed) {
        BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.EAST);
        helper.setBlock(foot, bed.setValue(BedBlock.PART, BedPart.FOOT));
        helper.setBlock(foot.east(), bed.setValue(BedBlock.PART, BedPart.HEAD));
        helper.setBlock(foot.east().above(2), roofed ? Blocks.OAK_PLANKS : Blocks.AIR);
        // A lodging has a door (docs/021 needs): one stands at the foot of every roofed bed.
        BlockState door = Blocks.OAK_DOOR.defaultBlockState();
        helper.setBlock(foot.west(), roofed ? door.setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER) : Blocks.AIR.defaultBlockState());
        helper.setBlock(foot.west().above(), roofed ? door.setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER) : Blocks.AIR.defaultBlockState());
    }

    /** A well head over water: the clean-water need from level 2. */
    public static void well(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos.below(2), Blocks.DIRT);
        helper.setBlock(pos.below(), Blocks.WATER);
        helper.setBlock(pos, SettlerModule.WELL.get());
    }

    public static void campfire(GameTestHelper helper, boolean lit) {
        helper.setBlock(CENTER, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, lit));
    }

    static final BlockPos[] BEDS = {new BlockPos(1, 2, 2), new BlockPos(1, 2, 4), new BlockPos(1, 2, 6)};

    /** 集市开张的样子：一个摊位，凑够人数。 */
    static void market(GameTestHelper helper, Settlement settlement, BlockPos stall) {
        helper.setBlock(stall, SettlerModule.MARKET_STALL.get());
        while (settlement.population() < com.trtr.process.SettlerRules.MARKET_POPULATION) settlement.addResident(UUID.randomUUID());
    }

    /** 过日子的账：一天一份口粮，集市开着就一份工钱，零头留着，发出去的币到了他手里；断粮三天他走，身上的货和单子留在原地，钱带走。 */
    @GameTest(template = "empty")
    public static void aDayCostsARationAndAWageAndTheStarvedLeaveTheirLoadBehind(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        civ(helper, 5);
        floor(helper, Blocks.DIRT);
        Settlement settlement = settlement(helper, player(helper, "settler-owner"));
        SettlerEntity settler = settler(helper, settlement);
        market(helper, settlement, new BlockPos(6, 2, 6));
        int others = settlement.population() - 1;
        stock(helper, new ItemStack(Items.BREAD, 2), new ItemStack(SettlerModule.COIN.get(), 3));
        settler.carry(new ItemStack(Items.COPPER_INGOT, 3));
        settler.giveSheet(new ItemStack(SettlerModule.CHARGE_SHEET.get()));
        long day = Settlements.day(level);
        for (int i = 0; i < 3; i++) Settlements.newDay(level, settlement, ++day);
        helper.assertTrue(stored(helper, Items.BREAD) == 0 && settler.hungryDays() == 1, "Two loaves are two days' rations");
        int spent = (int) Math.ceil(3 / com.trtr.settler.Coins.value(new ItemStack(SettlerModule.COIN.get()), 5) - 1e-9);
        helper.assertTrue(spent > 0 && stored(helper, SettlerModule.COIN.get()) == 3 - spent && settlement.people().count() == spent,
                "Three days' wages of one, by what is in the coins, and the coins are in his pocket: " + spent);
        Settlements.newDay(level, settlement, ++day);
        helper.assertTrue(settler.isAlive() && settlement.population() == 1 + others, "Two hungry days are borne");
        Settlements.newDay(level, settlement, ++day);
        helper.assertTrue(settler.isRemoved() && settlement.population() == others, "After three he leaves");
        var left = level.getEntitiesOfClass(ItemEntity.class, settler.getBoundingBox().inflate(2));
        helper.assertTrue(left.stream().filter(item -> item.getItem().is(Items.COPPER_INGOT)).mapToInt(item -> item.getItem().getCount()).sum() == 3
                && left.stream().anyMatch(item -> item.getItem().is(SettlerModule.CHARGE_SHEET.get())), "His load and his sheet stay: " + left);
        left.forEach(ItemEntity::discard);
        finish(helper, settlement);
    }

    // ---- charge sheet and smelter

    private static final BlockPos FURNACE = CENTER;
    private static final BlockPos BELLOWS = CENTER.south();
    /** With two pieces of charcoal in the charge: enough copper for a knife head and an ingot (10 mol each) after the slag's share. */
    /** 一炉要的木炭：烧热两分钟，再鼓一分钟风。 */
    private static final int BATCH_FUEL = 10;
    private static final int CONCENTRATES = 8;

    /** A player's right click the way the game does it: the event first, then the block. */
    static void click(GameTestHelper helper, FakePlayer player, BlockPos target, ItemStack held, Direction face) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(target);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false);
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        var event = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit));
        if (!event.isCanceled()) {
            BlockState state = level.getBlockState(pos);
            if (state.useItemOn(held, level, player, InteractionHand.MAIN_HAND, hit) == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
                state.useWithoutItem(level, player, hit);
            }
        }
        ChargeSheets.resolvePending(level); // what the start of the next tick does
    }

    private static void second(GameTestHelper helper, CrucibleFurnaceBlockEntity furnace) {
        furnace.stepSecond();
        ChargeSheets.furnaceSecond(helper.getLevel(), helper.absolutePos(FURNACE));
    }

    private static ItemStack concentrate() {
        return Compositions.with(TRTRItems.ORE_CONCENTRATE.get(), OreDressing.wash(Ores.malachite(Ores.Grade.MEDIUM)));
    }

    private static CrucibleFurnaceBlockEntity furnace(GameTestHelper helper) {
        helper.setBlock(FURNACE, Blocks.AIR);
        helper.setBlock(FURNACE, TRTRBlocks.CRUCIBLE_FURNACE.get());
        helper.setBlock(BELLOWS, TRTRBlocks.BELLOWS.get().defaultBlockState().setValue(BellowsBlock.FACING, Direction.NORTH));
        return (CrucibleFurnaceBlockEntity) helper.getBlockEntity(FURNACE);
    }

    private static boolean same(Mixture a, Mixture b) {
        if (!a.components().equals(b.components())) return false;
        for (Substance substance : a.components()) {
            if (Math.abs(a.amountOf(substance) - b.amountOf(substance)) > 1e-9) return false;
        }
        return true;
    }

    private static ItemStack first(FakePlayer player, Item item) {
        return player.getInventory().items.stream().filter(stack -> stack.is(item)).findFirst().orElse(ItemStack.EMPTY);
    }

    @GameTest(template = "empty")
    public static void chargeSheetRecordsABatchAndTheSmelterReplaysTheSameMelt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        civ(helper, 2);
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "settler-owner");
        Settlement settlement = settlement(helper, owner);
        CrucibleFurnaceBlockEntity furnace = furnace(helper);
        BlockPos pos = helper.absolutePos(FURNACE);
        ItemStack sheet = new ItemStack(SettlerModule.CHARGE_SHEET.get());

        // ---- the player's batch, recorded
        click(helper, owner, FURNACE, sheet, Direction.NORTH);
        helper.assertTrue(ChargeSheets.recording(level, pos), "The sheet arms recording on a cold empty furnace");
        for (int i = 0; i < BATCH_FUEL; i++) click(helper, owner, FURNACE, new ItemStack(Items.CHARCOAL), Direction.EAST);
        click(helper, owner, FURNACE, concentrate(), Direction.UP); // lid closed: fails, must leave no trace
        click(helper, owner, FURNACE, ItemStack.EMPTY, Direction.UP);
        for (int i = 0; i < CONCENTRATES; i++) click(helper, owner, FURNACE, concentrate(), Direction.UP);
        for (int i = 0; i < 2; i++) click(helper, owner, FURNACE, new ItemStack(Items.CHARCOAL), Direction.UP);
        click(helper, owner, FURNACE, ItemStack.EMPTY, Direction.UP);
        click(helper, owner, FURNACE, new ItemStack(Items.TORCH), Direction.EAST);
        helper.assertBlockProperty(FURNACE, CrucibleFurnaceBlock.LIT, true);
        for (int i = 0; i < 100; i++) second(helper, furnace);
        for (int i = 0; i < 60; i++) {
            if (i % 4 == 0) click(helper, owner, BELLOWS, ItemStack.EMPTY, Direction.UP);
            second(helper, furnace);
        }
        helper.assertTrue(furnace.crucible().molten(furnace.temperature()), "The recorded batch melts, at " + furnace.temperature());
        click(helper, owner, FURNACE, ItemStack.EMPTY, Direction.UP);
        for (int i = 0; i < 8; i++) {
            if (i % 4 == 0) click(helper, owner, BELLOWS, ItemStack.EMPTY, Direction.UP);
            second(helper, furnace);
        }
        owner.getInventory().clearContent();
        click(helper, owner, FURNACE, new ItemStack(TRTRItems.CastShape.KNIFE.mold()), Direction.UP);
        click(helper, owner, FURNACE, new ItemStack(TRTRItems.CastShape.INGOT.mold()), Direction.UP);
        click(helper, owner, FURNACE, new ItemStack(TRTRItems.FLINT_SHOVEL.get()), Direction.UP);
        ItemStack head = first(owner, TRTRItems.CastShape.KNIFE.head()).copy();
        ItemStack ingot = first(owner, Items.COPPER_INGOT).isEmpty() ? first(owner, TRTRItems.CRUDE_COPPER.get()).copy()
                : first(owner, Items.COPPER_INGOT).copy();
        ItemStack slag = first(owner, TRTRItems.SLAG.get()).copy();
        helper.assertTrue(!head.isEmpty() && !ingot.isEmpty() && !slag.isEmpty(), "The player cast a knife head and an ingot and skimmed: " + owner.getInventory().items.stream().filter(st -> !st.isEmpty()).toList() + " " + furnace.status().getString());
        Mixture left = furnace.crucible().contents();
        click(helper, owner, FURNACE, sheet, Direction.NORTH);
        helper.assertTrue(!ChargeSheets.recording(level, pos), "The sheet ends recording");
        ChargeSheet written = sheet.get(SettlerModule.SHEET.get());
        helper.assertTrue(written != null, "The batch was written onto the sheet");
        ChargeSheetRules.Summary summary = written.summary();
        helper.assertTrue(summary.charge().equals(java.util.Map.of("trtr:ore_concentrate", CONCENTRATES, "minecraft:charcoal", 2)),
                "Charge: " + summary.charge());
        helper.assertTrue(summary.fuel().equals(java.util.Map.of("minecraft:charcoal", BATCH_FUEL)), "Fuel: " + summary.fuel());
        helper.assertTrue(summary.molds().equals(List.of("knife", "ingot")), "Molds: " + summary.molds());
        helper.assertTrue(summary.totalSeconds() == 168 && summary.blastSeconds() == 60 && summary.blowSeconds() == 8,
                "168 s, blast 60 s, blow 8 s: " + summary);
        helper.assertTrue(written.ops().size() == BATCH_FUEL + 1 + CONCENTRATES + 2 + 1 + 1 + 15 + 1 + 2 + 3, "Failed clicks leave no trace: " + written.ops().size());

        // ---- a blank batch is refused
        furnace = furnace(helper);
        ItemStack blank = new ItemStack(SettlerModule.CHARGE_SHEET.get());
        click(helper, owner, FURNACE, blank, Direction.NORTH);
        click(helper, owner, FURNACE, new ItemStack(Items.CHARCOAL), Direction.EAST);
        click(helper, owner, FURNACE, blank, Direction.NORTH);
        helper.assertTrue(!blank.has(SettlerModule.SHEET.get()), "Nothing cast, nothing written");
        furnace = furnace(helper);
        furnace.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
        furnace.ignite();
        click(helper, owner, FURNACE, blank, Direction.NORTH);
        helper.assertTrue(!ChargeSheets.recording(level, pos), "A burning furnace cannot start a recording");

        // ---- the smelter replays it on a fresh furnace
        furnace = furnace(helper);
        SettlerEntity settler = settler(helper, settlement);
        civ(helper, 1);
        helper.assertTrue(assign(helper, owner, settler, FURNACE) != null, "Smelters need the copper age");
        civ(helper, 2);
        helper.assertTrue(assign(helper, owner, settler, FURNACE) == null && settler.profession() == Professions.SMELTER, "Assigned");
        helper.assertTrue(!settler.workStep(), "Without a charge sheet he does nothing");
        owner.setItemInHand(InteractionHand.MAIN_HAND, sheet);
        settler.interact(owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(owner.getMainHandItem().isEmpty() && settler.sheet().has(SettlerModule.SHEET.get()), "He takes the sheet");
        helper.assertTrue(!settler.workStep(), "Without materials in the store he waits");
        for (int i = 0; i < CONCENTRATES; i++) stock(helper, concentrate());
        stock(helper, new ItemStack(Items.CHARCOAL, BATCH_FUEL + 2),
                new ItemStack(TRTRItems.CastShape.KNIFE.mold()), new ItemStack(TRTRItems.CastShape.INGOT.mold()));
        work(helper, settler);
        helper.assertTrue(SmelterJob.running(settler), "Batch started");
        helper.assertTrue(stored(helper, stack -> !stack.isEmpty()) == 0, "He took exactly the sheet's materials from the store");
        helper.assertBlockProperty(FURNACE, CrucibleFurnaceBlock.LIT, true);
        helper.assertTrue(furnace.fuelCount() == BATCH_FUEL && Math.abs(furnace.crucible().carbon() - 20) < 1e-9, "Second 0 replayed in order");
        for (int i = 0; i < written.seconds(); i++) second(helper, furnace);
        helper.assertTrue(!SmelterJob.running(settler), "Batch finished after the sheet's 168 s");
        ItemStack hisHead = settler.findCarried(stack -> stack.is(TRTRItems.CastShape.KNIFE.head()));
        ItemStack hisIngot = settler.findCarried(stack -> stack.is(ingot.getItem()));
        ItemStack hisSlag = settler.findCarried(stack -> stack.is(TRTRItems.SLAG.get()));
        helper.assertTrue(!hisHead.isEmpty() && same(Compositions.of(hisHead), Compositions.of(head)), "The same knife head");
        helper.assertTrue(!hisIngot.isEmpty() && same(Compositions.of(hisIngot), Compositions.of(ingot)), "The same ingot");
        helper.assertTrue(!hisSlag.isEmpty() && same(Compositions.of(hisSlag), Compositions.of(slag)), "The same slag");
        helper.assertTrue(same(furnace.crucible().contents(), left), "The same melt left in the crucible");
        helper.assertTrue(settler.findCarried(stack -> stack.is(TRTRItems.CastShape.KNIFE.mold())).getDamageValue() == 1, "His mold wears too");
        work(helper, settler);
        helper.assertTrue(stored(helper, TRTRItems.CastShape.KNIFE.head()) == 1 && stored(helper, ingot.getItem()) == 1
                && stored(helper, TRTRItems.SLAG.get()) == 1, "The castings and the slag go to the store");
        finish(helper, settlement);
    }
}
