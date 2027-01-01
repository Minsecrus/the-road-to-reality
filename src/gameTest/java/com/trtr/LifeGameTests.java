package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.knowledge.KnowledgeModule;
import com.trtr.life.LifeBlockEntities.VatBlockEntity;
import com.trtr.life.Larder;
import com.trtr.life.LifeBlocks;
import com.trtr.life.LifeGaps;
import com.trtr.life.LifeItems;
import com.trtr.life.LifeModule;
import com.trtr.life.PenBlockEntity;
import com.trtr.life.Perishables;
import com.trtr.life.PlantFood;
import com.trtr.life.Provisions;
import com.trtr.life.SoilEvents;
import com.trtr.life.SoilSample;
import com.trtr.life.Soils;
import com.trtr.measure.Measures;
import com.trtr.measure.Quantity;
import com.trtr.process.Nutrients;
import com.trtr.process.SoilRules;
import com.trtr.process.SoilRules.BiomeClass;
import com.trtr.process.SoilRules.Soil;
import com.trtr.process.TanningRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 生活模块的接线测试（docs/020）。数值规则由 LifeRulesTest 覆盖。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class LifeGameTests {
    private static final BlockPos POS = new BlockPos(3, 2, 3);
    private static final long DAY = 24000;

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "life-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8; // keep the hand apart from where picked-up items land
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(POS.offset(0, 0, 2)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    private static BlockHitResult hit(GameTestHelper helper, BlockPos relative) {
        BlockPos pos = helper.absolutePos(relative);
        return new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
    }

    /** Use the given stack (or an empty hand) on the block the way the game does: block first, then the item. */
    private static void use(GameTestHelper helper, FakePlayer player, ItemStack held, BlockPos relative) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockState state = helper.getBlockState(relative);
        Item item = held.getItem();
        BlockHitResult hit = hit(helper, relative);
        var result = state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        if (result == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            if (!state.useWithoutItem(helper.getLevel(), player, hit).consumesAction() && !held.isEmpty()) {
                held.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
            }
        }
        player.getCooldowns().removeCooldown(item);
    }

    /** Right-click a block through the event bus (hand processes live in event handlers). */
    private static boolean click(GameTestHelper helper, FakePlayer player, ItemStack held, BlockPos relative) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        Item item = held.getItem();
        var event = new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND,
                helper.absolutePos(relative), hit(helper, relative));
        NeoForge.EVENT_BUS.post(event);
        player.getCooldowns().removeCooldown(item);
        return event.isCanceled();
    }

    private static int count(FakePlayer player, Item item) {
        return player.getInventory().countItem(item);
    }

    private static VatBlockEntity vat(GameTestHelper helper, BlockPos relative) {
        return (VatBlockEntity) helper.getBlockEntity(relative);
    }

    private static ItemStack fullSkin() {
        ItemStack skin = new ItemStack(LifeModule.WATER_SKIN.get());
        LifeItems.WaterVesselItem.setWater(skin, 1000);
        return skin;
    }

    // ================= 一、石器时代补全 =================

    @GameTest(template = "empty")
    public static void grassBedDoesNotSetSpawnAndStorageKeepsItsContents(GameTestHelper helper) {
        FakePlayer player = player(helper);
        helper.setBlock(POS, LifeModule.GRASS_BED.get());
        helper.assertTrue(helper.getBlockState(POS).isBed(helper.getLevel(), helper.absolutePos(POS), player), "It is a bed");
        var event = new PlayerSetSpawnEvent(player, helper.getLevel().dimension(), helper.absolutePos(POS), false);
        NeoForge.EVENT_BUS.post(event);
        helper.assertTrue(event.isCanceled(), "A grass bed must not become the respawn point");
        var elsewhere = new PlayerSetSpawnEvent(player, helper.getLevel().dimension(), helper.absolutePos(POS.above(2)), false);
        NeoForge.EVENT_BUS.post(elsewhere);
        helper.assertFalse(elsewhere.isCanceled(), "Other spawn points are untouched");

        helper.setBlock(POS, LifeModule.BARK_BOX.get());
        var box = (net.minecraft.world.Container) helper.getBlockEntity(POS);
        helper.assertTrue(box.getContainerSize() == 5, "Bark box: five slots");
        box.setItem(0, new ItemStack(Items.WHEAT, 7));
        player.gameMode.destroyBlock(helper.absolutePos(POS));
        helper.assertItemEntityCountIs(Items.WHEAT, POS, 2, 7);
        helper.assertItemEntityCountIs(LifeModule.BARK_BOX_ITEM.get(), POS, 2, 1);
        helper.setBlock(POS, LifeModule.WICKER_BASKET.get());
        helper.assertTrue(((net.minecraft.world.Container) helper.getBlockEntity(POS)).getContainerSize() == 9, "Basket: nine slots");
        helper.succeed();
    }

    // ================= 二、食物 =================

    @GameTest(template = "empty")
    public static void brickOvenBakesFlourIntoBread(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ServerLevel level = helper.getLevel();
        helper.setBlock(POS, LifeModule.BRICK_OVEN.get());
        ItemStack wood = new ItemStack(TRTRItems.FIREWOOD.get(), 2);
        use(helper, player, wood, POS);
        helper.assertTrue(wood.getCount() == 2, "An empty oven is not lit");
        ItemStack flour = new ItemStack(LifeModule.FLOUR.get(), 10);
        for (int i = 0; i < 10; i++) use(helper, player, flour, POS);
        helper.assertBlockProperty(POS, LifeBlocks.BrickOvenBlock.LOAVES, 8);
        helper.assertTrue(flour.getCount() == 2, "Eight loaves at a time");
        use(helper, player, ItemStack.EMPTY, POS);
        helper.assertTrue(count(player, Items.BREAD) == 0, "Unbaked");
        use(helper, player, wood, POS);
        helper.assertBlockProperty(POS, LifeBlocks.BrickOvenBlock.LIT, true);
        use(helper, player, wood, POS);
        helper.assertTrue(wood.getCount() == 1, "One piece of wood per batch");
        use(helper, player, ItemStack.EMPTY, POS);
        helper.assertTrue(count(player, Items.BREAD) == 0, "Still baking");
        helper.getBlockState(POS).tick(level, helper.absolutePos(POS), level.random);
        helper.assertBlockProperty(POS, LifeBlocks.BrickOvenBlock.BAKED, true);
        use(helper, player, ItemStack.EMPTY, POS);
        use(helper, player, ItemStack.EMPTY, POS);
        helper.assertTrue(count(player, Items.BREAD) == 8 && count(player, LifeModule.WOOD_ASH.get()) == 1, "Eight loaves and the ash");
        helper.assertBlockProperty(POS, LifeBlocks.BrickOvenBlock.LOAVES, 0);
        // Breaking a loaded oven gives the flour back.
        use(helper, player, flour, POS);
        player.gameMode.destroyBlock(helper.absolutePos(POS));
        helper.assertItemEntityCountIs(LifeModule.FLOUR.get(), POS, 2, 1);
        helper.succeed();
    }

    // ================= 三、农业 =================

    private static void ripen(GameTestHelper helper, BlockPos crop, net.minecraft.world.level.block.Block block) {
        helper.setBlock(crop, block.defaultBlockState().setValue(CropBlock.AGE, 7));
    }

    /** Everything the field, the pouch and the pen hold between them. */
    private static Nutrients held(GameTestHelper helper, FakePlayer player, PenBlockEntity pen) {
        Nutrients sum = Soils.get(helper.getLevel(), helper.absolutePos(POS)).store();
        for (ItemEntity item : helper.getEntities(EntityType.ITEM)) sum = sum.plus(PlantFood.of(item.getItem()).times(item.getItem().getCount()));
        for (ItemStack stack : player.getInventory().items) sum = sum.plus(PlantFood.of(stack).times(stack.getCount()));
        return pen == null ? sum : sum.plus(pen.pool()).plus(PlantFood.ofAll(pen.fodder()));
    }

    private static void same(GameTestHelper helper, Nutrients expected, Nutrients actual, String where) {
        Nutrients off = expected.minus(actual);
        helper.assertTrue(Math.abs(off.n()) < 1e-6 && Math.abs(off.p()) < 1e-6 && Math.abs(off.k()) < 1e-6, where + ": " + actual + " instead of " + expected);
    }

    /** 氮磷钾绕一圈：地 → 麦子和秸秆 → 圈里的牛 → 粪 → 地，一点不多一点不少；没长出来的不扣，没吃的不拉，赶来的牲口领不到旧账。 */
    @GameTest(template = "empty")
    public static void nutrientsGoRoundFromTheFieldThroughThePenAndBack(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ServerLevel level = helper.getLevel();
        BlockPos field = helper.absolutePos(POS);
        BlockPos crop = POS.above();
        helper.setBlock(POS, Blocks.FARMLAND);
        helper.assertFalse(Soils.hasRecord(level, field), "Untouched ground has no record (sparse storage)");
        Soils.set(level, field, BiomeClass.FERTILE.initial());
        Nutrients start = held(helper, player, null);

        // Sown, pulled up again, sown, reaped ripe until the ground is tired: what leaves it is what lies beside it.
        ItemStack seed = new ItemStack(Items.WHEAT_SEEDS);
        Nutrients sown = PlantFood.of(seed);
        player.setItemInHand(InteractionHand.MAIN_HAND, seed);
        seed.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit(helper, POS)));
        helper.assertBlockPresent(Blocks.WHEAT, crop);
        same(helper, start.plus(sown), held(helper, player, null), "The seed went into the ground");
        player.gameMode.destroyBlock(helper.absolutePos(crop));
        same(helper, start.plus(sown), held(helper, player, null), "and came out of it with the green plant");
        for (int harvest = 0; harvest < 12; harvest++) {
            ripen(helper, crop, Blocks.WHEAT);
            SoilEvents.sown(level, helper.absolutePos(crop)); // somebody put a seed in for each of them
            player.gameMode.destroyBlock(helper.absolutePos(crop));
        }
        start = start.plus(sown.times(12));
        same(helper, start.plus(sown), held(helper, player, null), "Twelve harvests");
        ripen(helper, crop, Blocks.WHEAT);
        helper.assertTrue(SoilEvents.yieldFactor(level, helper.absolutePos(crop)) < 0.3, "The field is worn out: " + Soils.get(level, field));
        helper.setBlock(crop, Blocks.AIR);

        // The sheaves and the straw go to the pen. Nothing comes of fodder without a beast, nor of a herd driven in for the day.
        BlockPos penPos = POS.east(2);
        helper.setBlock(penPos, LifeModule.MANURE_PEN.get());
        PenBlockEntity pen = helper.getBlockEntity(penPos);
        for (ItemEntity item : helper.getEntities(EntityType.ITEM)) {
            ItemStack stack = item.getItem();
            if (stack.is(Items.WHEAT) || stack.is(TRTRItems.PLANT_FIBER.get())) use(helper, player, stack, penPos);
        }
        helper.assertTrue(pen.hasFodder() && helper.getBlockState(penPos).getValue(LifeBlocks.PenBlock.FODDER), "Hay in the manger");
        pen.settle();
        var cow = helper.spawnWithNoFreeWill(EntityType.COW, penPos.north());
        pen.backdate(5 * DAY);
        pen.settle();
        helper.assertTrue(pen.pool().isEmpty(), "Five days without cattle make no dung, whoever stands there now");
        pen.backdate(DAY);
        pen.settle();
        Nutrients day = pen.pool();
        helper.assertTrue(day.n() > 1 && day.n() < 5, "One cow, one day: " + day);
        cow.discard();
        pen.backdate(40 * DAY);
        pen.settle();
        helper.assertFalse(pen.hasFodder(), "She has cleared the manger in the forty days before anybody came to look");
        same(helper, start.plus(sown), held(helper, player, pen), "Through the cow");

        // Dung back on the field: the plot has what it began with, less what is left in the pouch.
        int loads = pen.dung();
        use(helper, player, ItemStack.EMPTY, penPos);
        helper.assertTrue(loads > 0 && count(player, LifeModule.MANURE.get()) == loads, "All of it forked out: " + loads);
        ItemStack dung = player.getInventory().items.stream().filter(stack -> stack.is(LifeModule.MANURE.get())).findFirst().orElseThrow();
        player.getInventory().removeItem(dung);
        while (!dung.isEmpty()) helper.assertTrue(click(helper, player, dung, POS), "Manure on the field");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        same(helper, start.plus(sown), held(helper, player, pen), "and back on the land");

        // A month of rain takes what the ground cannot hold, and the river gets it: here by the book of days.
        Soil fed = Soils.get(level, field);
        var washed = SoilRules.settle(fed, Nutrients.NONE, fed.day() + 30, at -> 0.5, false);
        same(helper, fed.store(), washed.soil().store().plus(washed.washed()), "Rain carries off exactly what the field loses");

        // Bone meal feeds the ground instead of forcing the crop; beans leave nitrogen behind.
        helper.setBlock(crop, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 3));
        ItemStack meal = new ItemStack(Items.BONE_MEAL, 3);
        double phosphorus = Soils.get(level, field).p();
        helper.assertTrue(BoneMealItem.applyBonemeal(meal, level, helper.absolutePos(crop), player), "Bone meal is used");
        helper.assertBlockProperty(crop, CropBlock.AGE, 3);
        helper.assertTrue(meal.getCount() == 2 && Math.abs(Soils.get(level, field).p() - phosphorus - PlantFood.of(meal).p()) < 1e-9, "Its phosphate is in the soil");
        ripen(helper, crop, LifeModule.BEAN_CROP.get());
        double nitrogen = Soils.get(level, field).n();
        player.gameMode.destroyBlock(helper.absolutePos(crop));
        helper.assertTrue(Soils.get(level, field).n() > nitrogen, "Beans take their nitrogen from the air and leave some");
        helper.succeed();
    }

    /** 旧存档：点数记的地按存得下的量换成 mol，休耕从记着的那天接着算；粪槽从前是只桶，攒下的粪结清，以后照吃进去的算。存了再读，一点不差。 */
    @GameTest(template = "empty")
    public static void soilAndDungOfOldSavesAreKept(GameTestHelper helper) throws Exception {
        ServerLevel level = helper.getLevel();
        BlockPos plot = helper.absolutePos(POS);
        helper.setBlock(POS, Blocks.FARMLAND);
        long today = Perishables.today(level);
        var old = TagParser.parseTag("{soils:[{pos:" + plot.asLong() + "L,n:80.0d,p:50.0d,k:25.0d,ph:6.2d,burned:1b,fallow_since:" + (today - 2) + "L}]}").get("soils");
        Soils.SoilMap read = Soils.SoilMap.CODEC.parse(NbtOps.INSTANCE, old).getOrThrow();
        var again = Soils.SoilMap.CODEC.encodeStart(NbtOps.INSTANCE, read).getOrThrow();
        helper.assertTrue(Soils.SoilMap.CODEC.encodeStart(NbtOps.INSTANCE, Soils.SoilMap.CODEC.parse(NbtOps.INSTANCE, again).getOrThrow()).getOrThrow().equals(again),
                "Saved and read again unchanged: " + again);
        level.getChunkAt(plot).setData(LifeModule.SOIL.get(), read);
        Soil soil = Soils.get(level, plot);
        helper.assertTrue(soil.burned() && soil.ph() == 6.2 && soil.day() == today && Math.abs(soil.fullN() - 0.8) < 0.15 && Math.abs(soil.fullP() - 0.5) < 0.05
                && soil.fullK() >= 0.24 && soil.fullK() < 0.35, "Two days further on from what was written down: " + soil);

        BlockPos penPos = POS.east(2);
        helper.setBlock(penPos, LifeModule.MANURE_PEN.get());
        BlockPos at = helper.absolutePos(penPos);
        level.removeBlockEntity(at);
        VatBlockEntity barrel = new VatBlockEntity(at, level.getBlockState(at));
        level.setBlockEntity(barrel);
        barrel.setStart(level.getGameTime() - 3 * DAY);
        var cow = helper.spawnWithNoFreeWill(EntityType.COW, penPos.north());
        FakePlayer player = player(helper);
        use(helper, player, ItemStack.EMPTY, penPos);
        helper.assertTrue(count(player, LifeModule.MANURE.get()) == 3 && helper.getBlockEntity(penPos) instanceof PenBlockEntity, "Three days of one cow, by the old count, once");
        use(helper, player, new ItemStack(Items.HAY_BLOCK, 2), penPos);
        PenBlockEntity pen = helper.getBlockEntity(penPos);
        pen.settle();
        pen.backdate(DAY);
        pen.settle();
        Nutrients before = pen.pool().plus(PlantFood.ofAll(pen.fodder()));
        var saved = pen.saveWithoutMetadata(level.registryAccess());
        PenBlockEntity copy = new PenBlockEntity(at, level.getBlockState(at));
        copy.loadWithComponents(saved, level.registryAccess());
        same(helper, before, copy.pool().plus(PlantFood.ofAll(copy.fodder())), "The pen after saving");
        helper.assertTrue(copy.dung() == pen.dung() && copy.dung() > 0, "with its dung");
        cow.discard();
        helper.succeed();
    }

    /** 空手只看得出样子：缺钾的叶边焦枯。准数要铲土样、上化验台、用试剂；现场的表量不到，量到的带着化验的误差，和那块地对得上。 */
    @GameTest(template = "empty")
    public static void theHandTellsWhatIsWrongAndTheBenchHowMuch(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ServerLevel level = helper.getLevel();
        BlockPos plot = helper.absolutePos(POS);
        helper.setBlock(POS, Blocks.FARMLAND);
        helper.setBlock(POS.above(), LifeGaps.SUGAR_BEET_CROP.get());
        Soils.set(level, plot, Soil.filled(90, 90, 20, 7));
        player.setShiftKeyDown(true);
        ItemStack spade = new ItemStack(LifeModule.DIGGING_STICK.get());
        helper.assertTrue(click(helper, player, spade, POS) && count(player, SoilSample.ITEM.get()) == 1 && spade.getDamageValue() == 1, "A bag of soil");
        player.setShiftKeyDown(false);
        ItemStack bag = player.getInventory().items.stream().filter(stack -> stack.is(SoilSample.ITEM.get())).findFirst().orElseThrow();
        helper.assertTrue(SoilSample.untested(bag) && bag.has(KnowledgeModule.SAMPLED.get()) && SoilSample.result(bag) == null, "It says where and when, not how much");
        helper.assertFalse(Measures.quantities(level, plot, null).contains(Quantity.POTASSIUM), "No probe in the field reads potash");

        // The field goes on without the bag: what was dug is what is analysed.
        Soils.set(level, plot, Soil.filled(10, 10, 90, 7));
        BlockPos bench = POS.east(2);
        helper.setBlock(bench, KnowledgeModule.ASSAY_BENCH.get());
        use(helper, player, bag, bench);
        helper.assertTrue(SoilSample.untested(bag), "Nothing without reagent");
        player.getInventory().add(new ItemStack(KnowledgeModule.ASSAY_REAGENT.get(), 2));
        use(helper, player, bag, bench);
        var read = SoilSample.result(bag);
        helper.assertTrue(read != null && count(player, KnowledgeModule.ASSAY_REAGENT.get()) == 1, "One dose, one answer");
        helper.assertTrue(Math.abs(read.n() - 0.9 * SoilRules.HOLDS.n()) < 0.4 && Math.abs(read.k() - 0.2 * SoilRules.HOLDS.k()) < 0.25
                && Math.abs(read.p() - 0.9 * SoilRules.HOLDS.p()) < 0.04 && Math.abs(read.ph() - 7) < 0.5, "What the plot held when it was dug: " + read);
        helper.succeed();
    }

    /** 食物放在哪里都按同一条规则变：箱子里没人碰过的也变，热带快、冰窖慢，隔很久才看一次和天天看一样；坏肉烤了还是坏的，没人吃。 */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void foodGoesOffWhereverItLiesAndBadMeatStaysBad(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos[] places = {POS, POS.east(2), POS.west(2)};
        helper.setBlock(places[0], Blocks.BARREL);
        helper.setBlock(places[1], Blocks.BARREL);
        helper.setBlock(places[2], LifeGaps.ICE_BOX.get());
        List<BlockEntity> shelves = new ArrayList<>();
        for (BlockPos place : places) {
            BlockEntity shelf = helper.getBlockEntity(place);
            ((Container) shelf).setItem(0, new ItemStack(Items.BEEF, 3)); // as a hopper or a machine would leave it: no date
            shelves.add(shelf);
        }
        ((Container) shelves.get(2)).setItem(1, new ItemStack(Items.ICE, 64));
        long today = Perishables.today(level);
        for (BlockEntity shelf : shelves) {
            Larder.visit(level, shelf);
            helper.assertTrue(Perishables.madeDay(((Container) shelf).getItem(0)) == today, "Dated without passing through anyone's hands");
        }
        // Twelve days: all at once in the first barrel, a day at a time in the second.
        Larder.backdate(shelves.get(0), 12 * DAY);
        Larder.visit(level, shelves.get(0));
        for (int day = 0; day < 12; day++) {
            Larder.backdate(shelves.get(1), DAY);
            Larder.visit(level, shelves.get(1));
        }
        Larder.backdate(shelves.get(2), 12 * DAY);
        Larder.visit(level, shelves.get(2));
        ItemStack once = ((Container) shelves.get(0)).getItem(0), often = ((Container) shelves.get(1)).getItem(0);
        helper.assertTrue(Perishables.madeDay(once) == Perishables.madeDay(often), "Away or at home: " + Perishables.madeDay(once) + " and " + Perishables.madeDay(often));
        helper.assertTrue(((Container) shelves.get(2)).getItem(1).getCount() < 64, "The ice has paid for it");

        // The roast of bad meat is bad, and it cannot go into a can.
        ItemStack bad = new ItemStack(Items.BEEF);
        bad.set(LifeModule.MADE_DAY.get(), today - 30);
        helper.assertTrue(Perishables.spoiled(bad, level), "A month old");
        var recipes = level.getRecipeManager();
        ItemStack roast = recipes.getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(bad), level).orElseThrow().value()
                .assemble(new SingleRecipeInput(bad), level.registryAccess());
        helper.assertTrue(roast.is(Items.COOKED_BEEF) && Perishables.spoiled(roast, level), "Cooking does not mend it: " + roast);
        ItemStack good = recipes.getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(new ItemStack(Items.BEEF)), level).orElseThrow().value()
                .assemble(new SingleRecipeInput(new ItemStack(Items.BEEF)), level.registryAccess());
        helper.assertTrue(Perishables.madeDay(good) == today && !Perishables.spoiled(good, level), "Fresh meat makes a fresh roast");
        helper.assertTrue(recipes.getRecipeFor(RecipeType.CRAFTING, CraftingInput.of(2, 1, List.of(new ItemStack(Provisions.TIN_CAN.get()), good)), level).isPresent()
                && recipes.getRecipeFor(RecipeType.CRAFTING, CraftingInput.of(2, 1, List.of(new ItemStack(LifeGaps.WOODEN_MILK_BUCKET.get()), new ItemStack(LifeModule.SALT.get()))), level).isPresent(),
                "Good meat is canned, sweet milk is curdled");
        ItemStack sour = new ItemStack(LifeGaps.WOODEN_MILK_BUCKET.get());
        sour.set(LifeModule.MADE_DAY.get(), today - 30);
        helper.assertTrue(recipes.getRecipeFor(RecipeType.CRAFTING, CraftingInput.of(2, 1, List.of(sour, new ItemStack(LifeModule.SALT.get()))), level).isEmpty(),
                "Sour milk makes no cheese");

        // Nobody calls: the round comes by of itself, and dates what a hopper has dropped in.
        ((Container) shelves.get(0)).setItem(1, new ItemStack(Items.PORKCHOP));
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(((Container) shelves.get(0)).getItem(1).has(LifeModule.MADE_DAY.get()), "Not seen yet")).thenSucceed();
    }

    // ================= 四、衣、制革、纺织、油脂 =================

    @GameTest(template = "empty")
    public static void hidesAreLimedDelimedTannedAndTawedInThePit(GameTestHelper helper) {
        FakePlayer player = player(helper);
        helper.setBlock(POS, LifeModule.TANNING_PIT.get());
        VatBlockEntity pit = vat(helper, POS);
        ItemStack skin = fullSkin();
        ItemStack hides = new ItemStack(TRTRItems.SCRAPED_HIDE.get(), 3);

        use(helper, player, hides, POS);
        helper.assertTrue(hides.getCount() == 3, "An empty pit takes no hides");
        ItemStack lime = new ItemStack(LifeModule.AGRICULTURAL_LIME.get(), 2);
        use(helper, player, lime, POS);
        helper.assertTrue(lime.getCount() == 2, "Lime needs water first");
        use(helper, player, skin, POS);
        use(helper, player, lime, POS);
        helper.assertTrue(LifeBlocks.TanningPitBlock.liquor(pit) == TanningRules.Liquor.LIME && lime.getCount() == 1, "Lime slurry");
        use(helper, player, hides, POS);
        use(helper, player, hides, POS);
        helper.assertTrue(hides.getCount() == 1 && pit.items().get(0).getCount() == 2, "Two hides soaking");

        // Too early: nothing comes out unless you sneak, and then it is what went in.
        pit.advance(3 * DAY - 10);
        use(helper, player, ItemStack.EMPTY, POS);
        helper.assertTrue(count(player, LifeModule.LIMED_HIDE.get()) == 0 && pit.items().get(0).getCount() == 2, "Not before three days");
        pit.advance(10);
        use(helper, player, ItemStack.EMPTY, POS);
        use(helper, player, ItemStack.EMPTY, POS);
        helper.assertTrue(count(player, LifeModule.LIMED_HIDE.get()) == 2 && count(player, TRTRItems.SCRAPED_HIDE.get()) == 0,
                "Two limed hides, once");
        helper.assertTrue(LifeBlocks.TanningPitBlock.liquor(pit) == TanningRules.Liquor.NONE, "The slurry is spent");

        // Deliming in clean water takes no time.
        ItemStack limed = new ItemStack(LifeModule.LIMED_HIDE.get(), 2);
        player.getInventory().clearContent();
        use(helper, player, skin, POS);
        use(helper, player, limed, POS);
        use(helper, player, limed, POS);
        use(helper, player, ItemStack.EMPTY, POS);
        helper.assertTrue(count(player, LifeModule.DELIMED_HIDE.get()) == 2, "Delimed");
        helper.assertTrue(LifeBlocks.TanningPitBlock.liquor(pit) == TanningRules.Liquor.WATER, "The water stays");

        // Bark liquor: ten days.
        ItemStack bark = new ItemStack(LifeModule.BARK.get(), 5);
        use(helper, player, new ItemStack(LifeModule.BARK.get(), 3), POS);
        helper.assertTrue(LifeBlocks.TanningPitBlock.liquor(pit) == TanningRules.Liquor.WATER, "Three pieces of bark are too few");
        use(helper, player, bark, POS);
        helper.assertTrue(LifeBlocks.TanningPitBlock.liquor(pit) == TanningRules.Liquor.BARK && bark.getCount() == 1, "Bark liquor");
        ItemStack raw = new ItemStack(TRTRItems.SCRAPED_HIDE.get());
        use(helper, player, raw, POS);
        helper.assertTrue(raw.getCount() == 1 && pit.items().get(0).isEmpty(), "Unlimed hides cannot go straight into the liquor");
        ItemStack delimed = new ItemStack(LifeModule.DELIMED_HIDE.get(), 2);
        player.getInventory().clearContent();
        use(helper, player, delimed, POS);
        pit.advance(10 * DAY - 1);
        player.setShiftKeyDown(true);
        use(helper, player, ItemStack.EMPTY, POS);
        player.setShiftKeyDown(false);
        helper.assertTrue(count(player, LifeModule.DELIMED_HIDE.get()) == 1 && count(player, LifeModule.TANNED_LEATHER.get()) == 0,
                "Taken out early it is still a delimed hide");
        helper.assertTrue(LifeBlocks.TanningPitBlock.liquor(pit) == TanningRules.Liquor.BARK, "The liquor is not spent by that");
        player.getInventory().clearContent();
        use(helper, player, delimed, POS);
        pit.advance(10 * DAY);
        use(helper, player, ItemStack.EMPTY, POS);
        helper.assertTrue(count(player, LifeModule.TANNED_LEATHER.get()) == 1, "Tanned leather after ten days");

        // Alum and salt: tawing in one day.
        player.getInventory().clearContent();
        use(helper, player, skin, POS);
        ItemStack alum = new ItemStack(LifeModule.ALUM.get());
        use(helper, player, alum, POS);
        helper.assertTrue(alum.getCount() == 1, "Alum needs salt in the other hand");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(LifeModule.SALT.get()));
        use(helper, player, alum, POS);
        helper.assertTrue(alum.isEmpty() && player.getOffhandItem().isEmpty()
                && LifeBlocks.TanningPitBlock.liquor(pit) == TanningRules.Liquor.ALUM, "Alum liquor");
        use(helper, player, new ItemStack(LifeModule.DELIMED_HIDE.get()), POS);
        pit.advance(DAY);
        use(helper, player, ItemStack.EMPTY, POS);
        helper.assertTrue(count(player, LifeModule.TAWED_LEATHER.get()) == 1, "Tawed leather after one day");

        // Breaking the pit returns what is soaking.
        use(helper, player, skin, POS);
        use(helper, player, new ItemStack(LifeModule.LIMED_HIDE.get()), POS);
        player.gameMode.destroyBlock(helper.absolutePos(POS));
        helper.assertItemEntityCountIs(LifeModule.LIMED_HIDE.get(), POS, 2, 1);
        helper.succeed();
    }
}
