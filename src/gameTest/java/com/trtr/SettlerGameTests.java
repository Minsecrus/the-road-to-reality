package com.trtr;

import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

import com.mojang.authlib.GameProfile;
import com.trtr.block.BellowsBlock;
import com.trtr.block.CharcoalHeapBlock;
import com.trtr.block.CrucibleFurnaceBlock;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.block.KilnBlock;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.bronze.BronzeModule;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.civ.CivModule;
import com.trtr.civ.Civilization;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.life.LifeModule;
import com.trtr.process.ChargeSheetRules;
import com.trtr.process.CharcoalHeap;
import com.trtr.process.Coinage;
import com.trtr.process.CivLedger;
import com.trtr.process.OreDressing;
import com.trtr.process.Ores;
import com.trtr.process.SettlerRules;
import com.trtr.settler.ChargeSheet;
import com.trtr.settler.ChargeSheets;
import com.trtr.settler.Coins;
import com.trtr.settler.FlagBlock;
import com.trtr.settler.MarketStallBlock;
import com.trtr.settler.Mastery;
import com.trtr.settler.Prices;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.settler.Settlements;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import com.trtr.settler.SmelterJob;
import com.trtr.settler.Store;
import com.trtr.settler.Trading;
import com.trtr.settler.WorkTagItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LeavesBlock;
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
 * 移民模块接线测试（docs/021 三、四、五）。数值规则由 JUnit 覆盖（SettlerRulesTest、EconomyTest、ChargeSheetRulesTest）。
 * 文明等级和游戏规则是全服状态：每个测试在一刻之内同步跑完，结尾复位并拆掉自己的聚落。
 * 工人的工作循环用 {@code workStep()} 推进，不等寻路；炉窑用 {@code stepSecond()} 推进。
 * 场景是 9×6×9 的空结构，聚落半径和工作半径都收在结构以内，免得碰到旁边的测试。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class SettlerGameTests {
    static final BlockPos CENTER = new BlockPos(4, 2, 4);
    static final BlockPos CHEST = new BlockPos(0, 2, 0);
    static final BlockPos STORE_FLAG = new BlockPos(1, 2, 0);
    private static final int MAX_STEPS = 200;

    // ---- scene helpers

    static FakePlayer player(GameTestHelper helper, String name) {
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

    static void settlersRule(GameTestHelper helper, boolean value) {
        MinecraftServer server = helper.getLevel().getServer();
        server.getGameRules().getRule(CivModule.settlersRule()).set(value, server);
    }

    static void floor(GameTestHelper helper, Block block) {
        for (int x = 0; x < 9; x++) {
            for (int z = 0; z < 9; z++) {
                helper.setBlock(new BlockPos(x, 1, z), block);
            }
        }
    }

    /** A settlement centred on the structure, exactly as wide as it, with a chest under a storage flag. */
    static Settlement settlement(GameTestHelper helper, FakePlayer owner) {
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

    static void finish(GameTestHelper helper, Settlement settlement) {
        ServerLevel level = helper.getLevel();
        Settlements.residents(level, settlement).forEach(SettlerEntity::discard);
        SettlementData.get(level).remove(settlement);
        civ(helper, 0);
        settlersRule(helper, true);
        helper.succeed();
    }

    static ChestBlockEntity chest(GameTestHelper helper) {
        return (ChestBlockEntity) helper.getBlockEntity(CHEST);
    }

    static void stock(GameTestHelper helper, ItemStack... stacks) {
        ChestBlockEntity chest = chest(helper);
        int slot = 0;
        while (slot < chest.getContainerSize() && !chest.getItem(slot).isEmpty()) slot++;
        for (ItemStack stack : stacks) {
            chest.setItem(slot++, stack);
        }
    }

    static int stored(GameTestHelper helper, Predicate<ItemStack> filter) {
        ChestBlockEntity chest = chest(helper);
        int total = 0;
        for (int slot = 0; slot < chest.getContainerSize(); slot++) {
            if (filter.test(chest.getItem(slot))) total += chest.getItem(slot).getCount();
        }
        return total;
    }

    static int stored(GameTestHelper helper, Item item) {
        return stored(helper, stack -> stack.is(item));
    }

    static SettlerEntity settler(GameTestHelper helper, Settlement settlement) {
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
    static int work(GameTestHelper helper, SettlerEntity settler) {
        int steps = 0;
        while (settler.workStep()) {
            helper.assertTrue(++steps < MAX_STEPS, "Work loop does not settle");
        }
        return steps;
    }

    static void bed(GameTestHelper helper, BlockPos foot, boolean roofed) {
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
    static void well(GameTestHelper helper, BlockPos pos) {
        helper.setBlock(pos.below(2), Blocks.DIRT);
        helper.setBlock(pos.below(), Blocks.WATER);
        helper.setBlock(pos, SettlerModule.WELL.get());
    }

    static void campfire(GameTestHelper helper, boolean lit) {
        helper.setBlock(CENTER, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, lit));
    }

    static final BlockPos[] BEDS = {new BlockPos(1, 2, 2), new BlockPos(1, 2, 4), new BlockPos(1, 2, 6)};

    // ---- recipes

    static ItemStack crafted(GameTestHelper helper, Item... items) {
        List<ItemStack> slots = new java.util.ArrayList<>();
        for (Item item : items) slots.add(new ItemStack(item));
        while (slots.size() < 4) slots.add(ItemStack.EMPTY);
        CraftingInput input = CraftingInput.of(2, 2, slots);
        var matches = helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(recipe -> recipe.value().matches(input, helper.getLevel())).toList();
        helper.assertTrue(matches.size() == 1, "Recipe must have exactly one match, got " + matches.stream().map(r -> r.id().toString()).toList());
        return matches.getFirst().value().assemble(input, helper.getLevel().registryAccess());
    }

    @GameTest(template = "empty")
    public static void settlerRecipesAreUniqueAndHandCraftable(GameTestHelper helper) {
        Item tag = SettlerModule.WORK_TAG.get();
        ItemStack tags = crafted(helper, Items.OAK_PLANKS, TRTRItems.FLINT_BLADE.get());
        helper.assertTrue(tags.is(tag) && tags.getCount() == 4, "A plank and a flint blade make four work tags");
        helper.assertTrue(crafted(helper, tag, Items.CHARCOAL).is(SettlerModule.CHARGE_SHEET.get()), "Charge sheet");
        helper.assertTrue(crafted(helper, tag, Items.STICK, TRTRItems.ROPE.get()).is(SettlerModule.STORAGE_FLAG.get().asItem()), "Storage flag");
        helper.assertTrue(crafted(helper, tag, Items.STICK, TRTRItems.LOOSE_STONE.get()).is(SettlerModule.GATHER_FLAG.get().asItem()), "Gathering flag");
        helper.assertTrue(crafted(helper, tag, Items.STICK, Items.WHEAT_SEEDS).is(SettlerModule.FIELD_FLAG.get().asItem()), "Field flag");
        helper.assertTrue(crafted(helper, tag, Items.STICK, Items.OAK_SAPLING).is(SettlerModule.FOREST_FLAG.get().asItem()), "Forest flag");
        helper.assertTrue(crafted(helper, tag, Items.STICK, TRTRItems.FIREWOOD.get()).is(SettlerModule.HEAP_FLAG.get().asItem()), "Pit flag");
        helper.assertTrue(crafted(helper, tag, Items.OAK_PLANKS, Items.OAK_PLANKS, Items.STICK).is(SettlerModule.MARKET_STALL.get().asItem()), "Market stall");
        helper.assertTrue(crafted(helper, TRTRItems.MOLD_BLANK.get(), TRTRItems.FLINT.get()).is(SettlerModule.RAW_COIN_MOLD.get()), "Coin mold blank");
        helper.succeed();
    }

    // ---- settlement core

    @GameTest(template = "empty", skyAccess = true) // no barrier ceiling: it would roof every bed
    public static void plazaNeedsALitCampfireAndThreeRoofedBeds(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos center = helper.absolutePos(CENTER);
        floor(helper, Blocks.DIRT);
        campfire(helper, true);
        for (BlockPos foot : BEDS) bed(helper, foot, false);
        helper.assertTrue(Settlements.beds(level, center, SettlerRules.PLAZA_RADIUS).isEmpty(), "Beds under the sky are not lodging");
        helper.assertTrue(!Settlements.isPlaza(level, center), "No roof, no plaza");
        bed(helper, BEDS[0], true);
        bed(helper, BEDS[1], true);
        helper.assertTrue(!Settlements.isPlaza(level, center), "Two roofed beds are not enough");
        bed(helper, BEDS[2], true);
        helper.assertTrue(Settlements.beds(level, center, SettlerRules.PLAZA_RADIUS).size() == 3, "Three roofed beds");
        helper.assertTrue(Settlements.isPlaza(level, center), "Lit campfire and three roofed beds make a plaza");
        campfire(helper, false);
        helper.assertTrue(!Settlements.isPlaza(level, center), "The fire must be burning");

        // Ownership, the authorised list and the saved data.
        FakePlayer owner = player(helper, "settler-owner");
        FakePlayer friend = player(helper, "settler-friend");
        Settlement settlement = settlement(helper, owner);
        helper.assertTrue(settlement.canManage(owner) && !settlement.canManage(friend), "Only the founder manages at first");
        settlement.authorise(friend.getUUID());
        helper.assertTrue(settlement.canManage(friend), "The authorised list");
        settlement.addCredit(12.5);
        SettlerEntity resident = settler(helper, settlement);
        SettlementData data = SettlementData.get(level);
        SettlementData loaded = SettlementData.load(data.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
        Settlement copy = loaded.byId(settlement.id());
        helper.assertTrue(copy != null && copy.center().equals(center) && copy.owner().equals(owner.getUUID())
                && copy.canManage(friend) && copy.radius() == 4 && copy.credit() == 12.5
                && copy.residents().contains(resident.getUUID())
                && copy.storageFlags().contains(helper.absolutePos(STORE_FLAG)), "A settlement survives saving and loading");
        helper.setBlock(STORE_FLAG, Blocks.AIR);
        helper.assertTrue(settlement.storageFlags().isEmpty(), "Removing the flag removes the store");
        finish(helper, settlement);
    }

    @GameTest(template = "empty", skyAccess = true) // no barrier ceiling: it would roof every bed
    public static void arrivalsAreGatedByRuleLevelPlazaAndBeds(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        campfire(helper, true);
        for (BlockPos foot : BEDS) bed(helper, foot, true);
        FakePlayer owner = player(helper, "settler-owner");
        Settlement settlement = settlement(helper, owner);

        civ(helper, 0);
        helper.assertTrue(Settlements.arrivalCheck(level, settlement) == 0, "Nobody comes to the wilderness");
        civ(helper, 1);
        settlersRule(helper, false);
        helper.assertTrue(Settlements.arrivalCheck(level, settlement) == 0, "Rule trtrSettlers off: no migrants");
        settlersRule(helper, true);
        campfire(helper, false);
        helper.assertTrue(Settlements.arrivalCheck(level, settlement) == 0, "A dead fire draws nobody");
        campfire(helper, true);
        for (BlockPos foot : BEDS) bed(helper, foot, false);
        helper.assertTrue(Settlements.arrivalCheck(level, settlement) == 0, "No roofed beds, no migrants");
        for (BlockPos foot : BEDS) bed(helper, foot, true);

        helper.assertTrue(Math.abs(Settlements.attraction(level, settlement) - 56) < 1e-9, "3 beds x 2 + neutral 50");
        helper.assertTrue(Settlements.arrivalCheck(level, settlement) == 1, "A bare new plaza draws one wanderer");
        helper.assertTrue(settlement.population() == 1 && Settlements.residents(level, settlement).size() == 1, "He is on the roll");
        // 64 loaves = 64 ration-days: 2 empty beds x 2 + 12.8 + satisfaction 60 = 76.8, a party of two.
        stock(helper, new ItemStack(Items.BREAD, 64));
        helper.assertTrue(Math.abs(Settlements.attraction(level, settlement) - 76.8) < 1e-9,
                "Food in the store attracts: " + Settlements.attraction(level, settlement));
        helper.assertTrue(Settlements.arrivalCheck(level, settlement) == 2, "A fed plaza draws two");
        helper.assertTrue(Settlements.arrivalCheck(level, settlement) == 0, "No empty bed left");
        helper.assertTrue(settlement.population() == 3, "Three residents for three beds");
        for (SettlerEntity resident : Settlements.residents(level, settlement)) {
            helper.assertTrue(resident.isPersistenceRequired() && !resident.removeWhenFarAway(1e6) && resident.settlement() == settlement,
                    "Settlers are persistent members of the settlement");
        }
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void settlersEatFromTheStoreAndLeaveWhenStarved(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        civ(helper, 1);
        floor(helper, Blocks.DIRT);
        for (BlockPos foot : BEDS) bed(helper, foot, true);
        FakePlayer owner = player(helper, "settler-owner");
        Settlement settlement = settlement(helper, owner);
        SettlerEntity settler = settler(helper, settlement);
        stock(helper, new ItemStack(Items.BREAD, 2), new ItemStack(Items.APPLE, 1), new ItemStack(Items.COOKED_BEEF, 1));

        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(stored(helper, Items.BREAD) == 1, "One ration a day: one loaf");
        helper.assertTrue(settler.satisfaction() == 70 && settler.hungryDays() == 0, "Fed, housed, three kinds of food: "
                + settler.satisfaction());
        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(stored(helper, Items.BREAD) == 0 && settler.satisfaction() == 70,
                "Variety is what the store held that morning: " + settler.satisfaction());
        // Apple (4) + beef (8) = 12 points: two more rations with 2 points over.
        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(settler.satisfaction() == 60, "Two kinds left: no variety bonus: " + settler.satisfaction());
        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(stored(helper, stack -> Store.nutrition(stack) > 0) == 0 && settler.hungryDays() == 0,
                "Rations are counted in nutrition, not in items");
        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(settler.hungryDays() == 1 && settler.satisfaction() == 40, "Hungry: " + settler.satisfaction());
        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(settler.isAlive() && settlement.population() == 1, "Two hungry days are borne");
        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(settler.isRemoved() && settlement.population() == 0, "Three days without food: he leaves");
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void miserableSettlersLeaveAfterFiveDaysAndDeathIsMourned(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        civ(helper, 1);
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "settler-owner");
        Settlement settlement = settlement(helper, owner);
        SettlerEntity settler = settler(helper, settlement);
        SettlerEntity witness = settler(helper, settlement);
        bed(helper, BEDS[0], true); // one bed: the second settler is homeless
        stock(helper, new ItemStack(Items.BREAD, 64));
        Zombie zombie = EntityType.ZOMBIE.create(level);
        for (int day = 1; day <= 5; day++) {
            helper.assertTrue(witness.isAlive(), "Still here on day " + day);
            witness.invulnerableTime = 0;
            witness.hurt(level.damageSources().mobAttack(zombie), 1.0F);
            Settlements.dailyUpdate(level, settlement);
            helper.assertTrue(settler.satisfaction() == 60, "The housed one is content");
            if (day < 5) {
                helper.assertTrue(witness.satisfaction() == 15 && witness.unhappyDays() == day && witness.hungryDays() == 0,
                        "Fed but homeless (-30) and attacked (-15): " + witness.satisfaction());
            }
        }
        helper.assertTrue(witness.isRemoved() && settlement.population() == 1, "Below 20 for five days: he leaves");

        SettlerEntity victim = settler(helper, settlement);
        victim.hurt(level.damageSources().genericKill(), Float.MAX_VALUE);
        helper.assertTrue(victim.isDeadOrDying() && settlement.population() == 1, "The dead are struck from the roll");
        helper.assertTrue(settlement.moralePenalty() == SettlerRules.DEATH_PENALTY, "A death is mourned");
        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(settler.satisfaction() == 40, "Everyone's satisfaction drops by 20: " + settler.satisfaction());
        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(settler.satisfaction() == 44, "and recovers slowly");
        victim.discard();
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void saltAndWagesAreNeededFromTheirLevels(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        civ(helper, 2);
        floor(helper, Blocks.DIRT);
        bed(helper, BEDS[0], true);
        well(helper, new BlockPos(7, 2, 7));
        FakePlayer owner = player(helper, "settler-owner");
        Settlement settlement = settlement(helper, owner);
        SettlerEntity settler = settler(helper, settlement);
        stock(helper, new ItemStack(Items.BREAD, 64), new ItemStack(TRTRItems.CRUCIBLE.get()),
                new ItemStack(BronzeModule.JAR.get()), new ItemStack(Items.LEATHER_CHESTPLATE));
        for (int day = 1; day <= 9; day++) Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(settler.satisfaction() == 70, "Level 2 with a jar and clothing in store: " + settler.satisfaction());
        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(settler.satisfaction() == 60, "After ten person-days a portion of salt is due, and there is none");
        stock(helper, new ItemStack(LifeModule.SALT.get(), 2));
        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(settler.satisfaction() == 70 && stored(helper, LifeModule.SALT.get()) == 1,
                "The portion owed is taken from the store: " + settler.satisfaction());

        civ(helper, 5);
        double before = settler.output();
        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(Math.abs(settler.output() - before / 2) < 1e-9, "Level 5 without wages: half the output");
        ItemStack coins = new ItemStack(SettlerModule.COIN.get(), 3);
        helper.assertTrue(Math.abs(Coins.value(coins, 5) - 1.5) < 0.15, "A copper coin is a tenth of an ingot: " + Coins.value(coins, 5));
        stock(helper, coins);
        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(Math.abs(settler.output() - before) < 1e-9, "Paid in coin: back to full output");
        helper.assertTrue(stored(helper, SettlerModule.COIN.get()) == 2, "A day's wage of 1 takes one coin worth 1.5");
        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(stored(helper, SettlerModule.COIN.get()) == 1, "and the next day another, the change being kept");
        Settlements.dailyUpdate(level, settlement);
        helper.assertTrue(stored(helper, SettlerModule.COIN.get()) == 1, "0.5 + 0.5 left over pays the third day");
        finish(helper, settlement);
    }

    // ---- professions

    @GameTest(template = "empty")
    public static void gathererCollectsLooseStoneFibreAndClay(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        civ(helper, 1);
        floor(helper, Blocks.GRASS_BLOCK);
        FakePlayer owner = player(helper, "settler-owner");
        FakePlayer stranger = player(helper, "settler-stranger");
        Settlement settlement = settlement(helper, owner);
        SettlerEntity settler = settler(helper, settlement);
        settler.setWorkRadius(2);
        BlockPos flag = new BlockPos(4, 2, 2);
        helper.setBlock(flag, SettlerModule.GATHER_FLAG.get());
        for (int x = 2; x <= 4; x++) helper.setBlock(new BlockPos(x, 2, 0), TRTRBlocks.LOOSE_STONE.get());
        for (int x = 3; x <= 6; x++) helper.setBlock(new BlockPos(x, 2, 3), Blocks.SHORT_GRASS);
        helper.setBlock(new BlockPos(6, 2, 1), Blocks.CLAY);
        helper.setBlock(new BlockPos(8, 2, 8), TRTRBlocks.LOOSE_STONE.get()); // out of range

        // A stranger may not assign; the owner may, but only what he has done himself.
        ItemStack tag = new ItemStack(SettlerModule.WORK_TAG.get());
        stranger.setItemInHand(InteractionHand.MAIN_HAND, tag);
        settler.interact(stranger, InteractionHand.MAIN_HAND);
        helper.assertTrue(!tag.has(SettlerModule.SETTLER_REF.get()), "A stranger's tag stays blank");
        helper.assertTrue(assign(helper, owner, settler, flag) != null && settler.profession() == null,
                "The owner has never gathered anything: no apprentice");
        owner.gameMode.destroyBlock(helper.absolutePos(new BlockPos(2, 2, 0)));
        helper.assertTrue(Mastery.has(level, owner.getUUID(), Professions.GATHERER.id()), "Picking up a loose stone teaches gathering");
        helper.assertTrue(assign(helper, owner, settler, new BlockPos(6, 2, 1)) != null, "A clay block is not a workstation");
        civ(helper, 0);
        helper.assertTrue(assign(helper, owner, settler, flag) != null, "Gatherers need civilisation level 1");
        civ(helper, 1);
        helper.assertTrue(assign(helper, owner, settler, flag) == null && settler.profession() == Professions.GATHERER, "Assigned");

        work(helper, settler);
        for (int x = 3; x <= 6; x++) helper.assertBlockPresent(Blocks.AIR, new BlockPos(x, 2, 3));
        helper.assertBlockPresent(Blocks.AIR, new BlockPos(3, 2, 0));
        helper.assertBlockPresent(Blocks.AIR, new BlockPos(6, 2, 1));
        helper.assertBlockPresent(TRTRBlocks.LOOSE_STONE.get(), new BlockPos(8, 2, 8));
        helper.assertTrue(stored(helper, TRTRItems.LOOSE_STONE.get()) == 2, "Two stones in the store: " + stored(helper, TRTRItems.LOOSE_STONE.get()));
        helper.assertTrue(stored(helper, TRTRItems.PLANT_FIBER.get()) == 3, "Four plants at 0.75 give three fibre");
        helper.assertTrue(stored(helper, Items.CLAY_BALL) == 4, "A clay block gives four balls");
        helper.assertTrue(settler.carriedCount() == 0, "Everything was delivered");

        // The job survives saving the entity.
        CompoundTag saved = new CompoundTag();
        settler.saveWithoutId(saved);
        SettlerEntity copy = SettlerModule.SETTLER.get().create(level);
        copy.load(saved);
        helper.assertTrue(copy.profession() == Professions.GATHERER && helper.absolutePos(flag).equals(copy.workstation())
                && copy.settlement() == settlement && copy.tint() == settler.tint(), "A settler keeps his job across a save");
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void farmerTillsSowsAndReaps(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        civ(helper, 1);
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "settler-owner");
        Settlement settlement = settlement(helper, owner);
        SettlerEntity settler = settler(helper, settlement);
        settler.setWorkRadius(1);
        helper.setBlock(CENTER, SettlerModule.FIELD_FLAG.get());
        stock(helper, new ItemStack(Items.WHEAT_SEEDS, 8));
        Mastery.grant(level, owner.getUUID(), Professions.FARMER.id());
        helper.assertTrue(assign(helper, owner, settler, CENTER) == null, "Assigned to the field");

        work(helper, settler);
        int sown = 0;
        for (BlockPos pos : BlockPos.betweenClosed(CENTER.offset(-1, 0, -1), CENTER.offset(1, 0, 1))) {
            if (pos.equals(CENTER)) continue;
            helper.assertBlockPresent(Blocks.FARMLAND, pos.below());
            helper.assertBlockPresent(Blocks.WHEAT, pos);
            sown++;
        }
        helper.assertTrue(sown == 8 && stored(helper, Items.WHEAT_SEEDS) == 0 && settler.carriedCount() == 0,
                "Eight plots tilled and sown with the eight seeds from the store");
        helper.assertBlockPresent(Blocks.DIRT, CENTER.offset(2, -1, 0));

        for (BlockPos pos : BlockPos.betweenClosed(CENTER.offset(-1, 0, -1), CENTER.offset(1, 0, 1))) {
            if (!pos.equals(CENTER)) helper.setBlock(pos, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
        }
        work(helper, settler);
        int replanted = 0;
        for (BlockPos pos : BlockPos.betweenClosed(CENTER.offset(-1, 0, -1), CENTER.offset(1, 0, 1))) {
            BlockState state = helper.getBlockState(pos);
            helper.assertTrue(!(state.getBlock() instanceof CropBlock crop) || !crop.isMaxAge(state), "No ripe wheat is left standing");
            if (state.is(Blocks.WHEAT)) replanted++;
        }
        helper.assertTrue(stored(helper, Items.WHEAT) == 8, "Eight sheaves in the store: " + stored(helper, Items.WHEAT));
        helper.assertTrue(stored(helper, TRTRItems.PLANT_FIBER.get()) == 16, "and the straw");
        helper.assertTrue(replanted == 8 || stored(helper, Items.WHEAT_SEEDS) == 0, "Harvested seed goes back into the ground first");
        helper.assertTrue(settler.carriedCount() == 0, "Everything was delivered");
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void woodcutterFellsReplantsAndSplits(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        civ(helper, 1);
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "settler-owner");
        Settlement settlement = settlement(helper, owner);
        SettlerEntity settler = settler(helper, settlement);
        settler.setWorkRadius(2);
        BlockPos flag = new BlockPos(3, 2, 4);
        helper.setBlock(flag, SettlerModule.FOREST_FLAG.get());
        BlockPos base = new BlockPos(5, 2, 4);
        for (int y = 0; y < 3; y++) helper.setBlock(base.above(y), Blocks.OAK_LOG);
        BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        helper.setBlock(base.above(3), leaves);
        helper.setBlock(base.above(2).north(), leaves);
        // A log wall on dirt without leaves is a building, not a tree.
        helper.setBlock(new BlockPos(3, 2, 6), Blocks.SPRUCE_LOG);
        helper.setBlock(new BlockPos(8, 2, 8), Blocks.OAK_LOG);

        helper.assertTrue(assign(helper, owner, settler, flag) != null, "The owner has never felled a tree");
        owner.gameMode.destroyBlock(helper.absolutePos(new BlockPos(8, 2, 8)));
        helper.assertTrue(assign(helper, owner, settler, flag) == null, "Chopping a log teaches woodcutting");

        helper.assertTrue(settler.workStep(), "First cut");
        helper.assertBlockPresent(Blocks.AIR, base.above(2));
        helper.assertBlockPresent(Blocks.OAK_LOG, base);
        work(helper, settler);
        helper.assertBlockPresent(Blocks.OAK_SAPLING, base);
        helper.assertBlockPresent(Blocks.AIR, base.above(1));
        helper.assertBlockPresent(Blocks.SPRUCE_LOG, new BlockPos(3, 2, 6));
        helper.assertTrue(stored(helper, TRTRItems.FIREWOOD.get()) == 12, "Three logs split into twelve firewood: "
                + stored(helper, TRTRItems.FIREWOOD.get()));
        helper.assertTrue(stored(helper, Items.STICK) == 6, "and six sticks of bark");
        helper.assertTrue(stored(helper, Items.OAK_LOG) == 0 && settler.carriedCount() == 0, "No log is left unsplit");
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void charcoalBurnerStacksLightsCoversAndCollects(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        civ(helper, 1);
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "settler-owner");
        Settlement settlement = settlement(helper, owner);
        SettlerEntity settler = settler(helper, settlement);
        BlockPos flag = new BlockPos(2, 2, 4);
        helper.setBlock(flag, SettlerModule.HEAP_FLAG.get().defaultBlockState().setValue(FlagBlock.FACING, Direction.EAST));
        BlockPos cell = CENTER;
        stock(helper, new ItemStack(TRTRItems.FIREWOOD.get(), 8), new ItemStack(Items.DIRT, 5));
        Mastery.grant(level, owner.getUUID(), Professions.CHARCOAL_BURNER.id());
        helper.assertTrue(assign(helper, owner, settler, flag) == null, "Assigned to the pit");

        helper.assertTrue(settler.workStep() && settler.carried(stack -> stack.is(TRTRItems.FIREWOOD.get())) == 4, "Fetch four firewood");
        helper.assertTrue(settler.workStep(), "Stack");
        helper.assertBlockProperty(cell, FirewoodStackBlock.LIT, false);
        helper.assertTrue(settler.workStep(), "Light");
        helper.assertBlockProperty(cell, FirewoodStackBlock.LIT, true);
        work(helper, settler);
        helper.assertTrue(FirewoodStackBlock.openFaces(level, helper.absolutePos(cell)) == 0, "All six faces covered");
        helper.assertBlockPresent(Blocks.DIRT, cell.above());
        helper.assertTrue(stored(helper, Items.DIRT) == 0 && stored(helper, TRTRItems.FIREWOOD.get()) == 4, "Five dirt and four firewood used");

        for (int step = 0; step < CharcoalHeap.STEPS; step++) {
            helper.getBlockState(cell).tick(level, helper.absolutePos(cell), level.random);
        }
        helper.assertBlockProperty(cell, CharcoalHeapBlock.COUNT, 3);
        helper.assertTrue(settler.workStep(), "Uncover");
        helper.assertBlockPresent(Blocks.AIR, cell.above());
        helper.assertTrue(settler.workStep(), "Dig out the charcoal");
        helper.assertBlockPresent(Blocks.AIR, cell);
        work(helper, settler);
        helper.assertTrue(stored(helper, Items.CHARCOAL) == 3, "A sealed heap gives three charcoal: " + stored(helper, Items.CHARCOAL));
        helper.assertTrue(stored(helper, TRTRItems.FIREWOOD.get()) == 0, "The second heap took the rest of the firewood");
        helper.assertBlockProperty(cell, FirewoodStackBlock.LIT, true);
        helper.assertTrue(FirewoodStackBlock.openFaces(level, helper.absolutePos(cell)) == 0, "The second heap is sealed with the same dirt");
        helper.assertTrue(settler.carriedCount() == 0, "Nothing is lost on the way");
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void potterLoadsFuelsLightsAndUnloadsTheKiln(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "settler-owner");
        Settlement settlement = settlement(helper, owner);
        SettlerEntity settler = settler(helper, settlement);
        helper.setBlock(CENTER, TRTRBlocks.KILN.get());
        KilnBlockEntity kiln = (KilnBlockEntity) helper.getBlockEntity(CENTER);
        stock(helper, new ItemStack(Items.CLAY_BALL, 20), new ItemStack(TRTRItems.CastShape.AXE.rawMold()),
                new ItemStack(SettlerModule.RAW_COIN_MOLD.get()), new ItemStack(Items.CHARCOAL, 6),
                new ItemStack(TRTRItems.ORE_CONCENTRATE.get()));

        civ(helper, 0);
        helper.assertTrue(assign(helper, owner, settler, CENTER) != null, "Nobody has fired pottery yet: no potter");
        civ(helper, 1);
        helper.assertTrue(assign(helper, owner, settler, CENTER) == null && settler.profession() == Professions.POTTER,
                "Level 1 means the first kiln was fired: potters can be trained");

        work(helper, settler);
        helper.assertBlockProperty(CENTER, KilnBlock.LIT, true);
        helper.assertTrue(kiln.fuelCount() == 4 && stored(helper, Items.CHARCOAL) == 2, "Four pieces of charcoal per firing");
        helper.assertTrue(stored(helper, Items.CLAY_BALL) == 0 && stored(helper, TRTRItems.ORE_CONCENTRATE.get()) == 1,
                "Ware goes in; ore is not the potter's business");
        for (int second = 0; second < 120; second++) kiln.stepSecond();
        work(helper, settler);
        helper.assertTrue(kiln.isEmpty(), "The kiln is unloaded");
        helper.assertTrue(stored(helper, Items.BRICK) == 20, "Twenty bricks: " + stored(helper, Items.BRICK));
        helper.assertTrue(stored(helper, TRTRItems.CastShape.AXE.mold()) == 1 && stored(helper, SettlerModule.COIN_MOLD.get()) == 1,
                "Molds fired, the coin mold among them");
        helper.assertTrue(settler.carriedCount() == 0, "Everything was delivered");
        finish(helper, settlement);
    }

    // ---- charge sheet and smelter

    private static final BlockPos FURNACE = CENTER;
    private static final BlockPos BELLOWS = CENTER.south();
    /** With two pieces of charcoal in the charge: enough copper for a knife head and an ingot (10 mol each) after the slag's share. */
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
        for (int i = 0; i < 4; i++) click(helper, owner, FURNACE, new ItemStack(Items.CHARCOAL), Direction.EAST);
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
        helper.assertTrue(summary.fuel().equals(java.util.Map.of("minecraft:charcoal", 4)), "Fuel: " + summary.fuel());
        helper.assertTrue(summary.molds().equals(List.of("knife", "ingot")), "Molds: " + summary.molds());
        helper.assertTrue(summary.totalSeconds() == 168 && summary.blastSeconds() == 60 && summary.blowSeconds() == 8,
                "168 s, blast 60 s, blow 8 s: " + summary);
        helper.assertTrue(written.ops().size() == 4 + 1 + CONCENTRATES + 2 + 1 + 1 + 15 + 1 + 2 + 3, "Failed clicks leave no trace: " + written.ops().size());

        // ---- a blank batch is refused
        furnace = furnace(helper);
        ItemStack blank = new ItemStack(SettlerModule.CHARGE_SHEET.get());
        click(helper, owner, FURNACE, blank, Direction.NORTH);
        click(helper, owner, FURNACE, new ItemStack(Items.CHARCOAL), Direction.EAST);
        click(helper, owner, FURNACE, blank, Direction.NORTH);
        helper.assertTrue(!blank.has(SettlerModule.SHEET.get()), "Nothing cast, nothing written");
        furnace = furnace(helper);
        furnace.addFuel(Heat.Fuel.CHARCOAL);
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
        stock(helper, new ItemStack(Items.CHARCOAL, 6),
                new ItemStack(TRTRItems.CastShape.KNIFE.mold()), new ItemStack(TRTRItems.CastShape.INGOT.mold()));
        work(helper, settler);
        helper.assertTrue(SmelterJob.running(settler), "Batch started");
        helper.assertTrue(stored(helper, stack -> !stack.isEmpty()) == 0, "He took exactly the sheet's materials from the store");
        helper.assertBlockProperty(FURNACE, CrucibleFurnaceBlock.LIT, true);
        helper.assertTrue(furnace.fuelCount() == 4 && Math.abs(furnace.crucible().carbon() - 20) < 1e-9, "Second 0 replayed in order");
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

    // ---- traders and money

    @GameTest(template = "empty")
    public static void traderStockFollowsLevelAndBarterIsValueBalanced(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "settler-owner");
        Settlement settlement = settlement(helper, owner);
        BlockPos spot = helper.absolutePos(CENTER.above());

        civ(helper, 1);
        SettlerEntity early = Settlements.spawnTrader(level, settlement, spot);
        helper.assertTrue(early.isTrader() && early.offers().size() == 5, "Level 1: salt and four kinds of seed: " + early.offers().size());
        helper.assertTrue(early.offers().stream().anyMatch(offer -> offer.stack().is(LifeModule.SALT.get())), "Salt from level 1");
        helper.assertTrue(early.offers().stream().noneMatch(offer -> offer.stack().is(BronzeModule.TIN_CONCENTRATE.get())),
                "No tin before the copper age");
        early.discard();

        civ(helper, 2);
        long day = Settlements.day(level) + SettlerRules.TRADER_INTERVAL_DAYS;
        helper.assertTrue(!Settlements.traderDue(level, settlement, day), "Traders skip small settlements");
        for (int i = 0; i < SettlerRules.TRADER_MIN_POPULATION; i++) settlement.addResident(UUID.randomUUID());
        helper.assertTrue(Settlements.traderDue(level, settlement, day), "Twelve residents: the trader calls");
        helper.assertTrue(!Settlements.traderDue(level, settlement, day - 1), "but only every three days");
        settlersRule(helper, false);
        helper.assertTrue(!Settlements.traderDue(level, settlement, day), "Rule trtrSettlers off: no traders");
        settlersRule(helper, true);

        SettlerEntity trader = Settlements.spawnTrader(level, settlement, spot);
        int tin = -1;
        for (int i = 0; i < trader.offers().size(); i++) {
            if (trader.offers().get(i).stack().is(BronzeModule.TIN_CONCENTRATE.get())) tin = i;
        }
        helper.assertTrue(tin >= 0 && trader.offers().get(tin).stack().getCount() == 8, "Level 2: eight tin concentrate");
        double price = Trading.price(level, settlement, trader.offers().get(tin));
        helper.assertTrue(Math.abs(price - 99.6875 * 1.5) < 1e-6, "Price is base value times freight: " + price);
        helper.assertTrue(Trading.buy(level, settlement, trader, tin).isEmpty(), "Nothing on account, nothing sold");

        ItemStack bedrock = new ItemStack(Items.BEDROCK, 3);
        helper.assertTrue(Double.isNaN(Trading.sell(level, settlement, bedrock)) && bedrock.getCount() == 3,
                "What nobody can value is refused and stays with the player");
        double copper = Prices.local(level, settlement, new ItemStack(Items.COPPER_INGOT));
        helper.assertTrue(Math.abs(copper - 40) < 4, "A copper ingot is worth about 40 at level 2: " + copper);
        owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.COPPER_INGOT, 4));
        trader.interact(owner, InteractionHand.MAIN_HAND);
        helper.assertTrue(owner.getMainHandItem().isEmpty(), "The trader takes the whole stack");
        helper.assertTrue(Math.abs(settlement.credit() - 4 * copper) < 1e-9, "and credits its local value: " + settlement.credit());
        ItemStack bought = Trading.buy(level, settlement, trader, tin);
        helper.assertTrue(bought.is(BronzeModule.TIN_CONCENTRATE.get()) && bought.getCount() == 1, "One piece of tin concentrate");
        helper.assertTrue(trader.offers().get(tin).stack().getCount() == 7, "His stock is limited");
        helper.assertTrue(Math.abs(settlement.credit() + price - 4 * copper) < 1e-9, "Value out = value in - credit left");
        helper.assertTrue(settlement.credit() >= 0 && settlement.credit() < price, "Credit left: " + settlement.credit());
        helper.assertTrue(Trading.buy(level, settlement, trader, tin).isEmpty(), "The rest does not cover another");

        // Coins are taken at their metal content; a debased coin is found out and discounted.
        double fine = Trading.sell(level, settlement, new ItemStack(SettlerModule.COIN.get(), 10));
        helper.assertTrue(Math.abs(fine - copper) < 1e-6, "Ten 1 mol copper coins are worth one ingot");
        Mixture brass = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 0.6).plus(TRTRSubstances.IRON, 0.4);
        ItemStack debased = Compositions.with(SettlerModule.COIN.get(), brass);
        helper.assertTrue(Math.abs(Coins.assay(debased) - 0.6) < 1e-9, "The touchstone reads the fineness");
        helper.assertTrue(Math.abs(Coins.value(debased, 2) - 0.6 * copper / 10 * Coinage.DEBASED_FACTOR) < 1e-6,
                "A debased coin: its copper only, and a discount on top");

        // The market stall quotes local prices: scarce goods cost more.
        helper.setBlock(new BlockPos(6, 2, 6), SettlerModule.MARKET_STALL.get());
        helper.assertTrue(MarketStallBlock.quote(level, helper.absolutePos(new BlockPos(6, 2, 6)), new ItemStack(Items.CHARCOAL)) != null,
                "The stall quotes inside a settlement");
        double plenty = Prices.local(level, settlement, new ItemStack(Items.CHARCOAL));
        stock(helper, new ItemStack(Items.CHARCOAL, 8));
        Store.take(level, settlement, stack -> stack.is(Items.CHARCOAL), 7);
        helper.assertTrue(Math.abs(Prices.local(level, settlement, new ItemStack(Items.CHARCOAL)) - 3 * plenty) < 1e-9,
                "One piece left against 1.4 a day used: three times the base value");
        trader.discard();
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void coinMoldCastsTenCoinsFromLevelFour(GameTestHelper helper) {
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "settler-owner");
        CrucibleFurnaceBlockEntity furnace = furnace(helper);
        helper.assertTrue(KilnRecipes.result(new ItemStack(SettlerModule.RAW_COIN_MOLD.get()), 1300).is(SettlerModule.COIN_MOLD.get()),
                "The raw coin mold fires like any mold");
        for (int i = 0; i < 4; i++) furnace.addFuel(Heat.Fuel.CHARCOAL);
        for (int i = 0; i < 3; i++) furnace.charge(new ItemStack(Items.COPPER_INGOT));
        furnace.ignite();
        for (int i = 0; i < 160; i++) { // lid closed: an open crucible would burn the copper to oxide
            if (i % 4 == 0) furnace.pump();
            furnace.stepSecond();
        }
        click(helper, owner, FURNACE, ItemStack.EMPTY, Direction.UP);
        helper.assertBlockProperty(FURNACE, CrucibleFurnaceBlock.OPEN, true);
        helper.assertTrue(furnace.crucible().molten(furnace.temperature()), "Copper melted, at " + furnace.temperature() + " " + furnace.status().getString() + " " + furnace.crucible().contents().totalMoles());
        double before = furnace.crucible().metal().totalMoles();
        ItemStack mold = new ItemStack(SettlerModule.COIN_MOLD.get());

        civ(helper, 3);
        click(helper, owner, FURNACE, mold, Direction.UP);
        helper.assertTrue(owner.getInventory().countItem(SettlerModule.COIN.get()) == 0 && mold.getDamageValue() == 0,
                "No coinage before level 4");
        civ(helper, 4);
        click(helper, owner, FURNACE, mold, Direction.UP);
        ItemStack coins = first(owner, SettlerModule.COIN.get());
        helper.assertTrue(coins.getCount() == Coinage.COINS_PER_CAST && mold.getDamageValue() == 1, "Ten coins, one use of the mold");
        helper.assertTrue(Math.abs(Compositions.of(coins).totalMoles() - Coinage.COIN_MOL) < 1e-6, "Each coin holds one mole");
        helper.assertTrue(Math.abs(before - furnace.crucible().metal().totalMoles() - 10) < 1e-6, "Ten moles left the crucible: no metal from nowhere");
        helper.assertTrue(Coins.assay(coins) > 0.99, "Coined from clean copper: " + Coins.assay(coins));
        civ(helper, 0);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theStallAndTheBenchFaceWhoeverPutsThemDown(GameTestHelper helper) {
        BlockPos pos = new BlockPos(4, 2, 4);
        BlockPos absolute = helper.absolutePos(pos);
        FakePlayer player = player(helper, "facing");
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absolute), Direction.UP, absolute, false);
        for (var block : List.of(SettlerModule.MARKET_STALL.get(), com.trtr.knowledge.KnowledgeModule.ASSAY_BENCH.get())) {
            for (Direction looking : Direction.Plane.HORIZONTAL) {
                player.setYRot(looking.toYRot());
                ItemStack stack = new ItemStack(block);
                player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                BlockState placed = block.getStateForPlacement(new net.minecraft.world.item.context.BlockPlaceContext(
                        helper.getLevel(), player, InteractionHand.MAIN_HAND, stack, hit));
                helper.assertTrue(placed.getValue(com.trtr.life.FacingBlock.FACING) == looking.getOpposite(), block + " looking " + looking);
            }
        }
        // the counter and the table are lower than a full block, so one can see over them
        helper.assertFalse(SettlerModule.MARKET_STALL.get().defaultBlockState().isCollisionShapeFullBlock(helper.getLevel(), absolute), "stall");
        helper.assertFalse(com.trtr.knowledge.KnowledgeModule.ASSAY_BENCH.get().defaultBlockState()
                .isCollisionShapeFullBlock(helper.getLevel(), absolute), "bench");
        helper.succeed();
    }
}
