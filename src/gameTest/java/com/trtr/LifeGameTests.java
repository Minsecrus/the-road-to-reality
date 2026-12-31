package com.trtr;

import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.life.LifeBlockEntities.VatBlockEntity;
import com.trtr.life.LifeBlocks;
import com.trtr.life.LifeItems;
import com.trtr.life.LifeModule;
import com.trtr.life.SoilEvents;
import com.trtr.life.Soils;
import com.trtr.process.SoilRules;
import com.trtr.process.SoilRules.BiomeClass;
import com.trtr.process.SoilRules.Soil;
import com.trtr.process.TanningRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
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

    @GameTest(template = "empty")
    public static void farmlandDepletesOverHarvestsAndBoneMealRestoresPhosphorus(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ServerLevel level = helper.getLevel();
        BlockPos field = helper.absolutePos(POS);
        BlockPos crop = POS.above();
        helper.setBlock(POS, Blocks.FARMLAND);
        helper.assertFalse(Soils.hasRecord(level, field), "Untouched ground has no record (sparse storage)");
        Soils.set(level, field, BiomeClass.FERTILE.initial());
        helper.assertTrue(level.getGameRules().getBoolean(LifeModule.RULE_SOIL_FERTILITY), "Fertility is on by default");

        double[] expectedN = {66, 52, 38, 24, 10};
        for (int season = 0; season < 5; season++) {
            ripen(helper, crop, Blocks.WHEAT);
            double factor = SoilEvents.yieldFactor(level, helper.absolutePos(crop));
            helper.assertTrue(season < 3 ? factor == 1.0 : factor < 1.0, "Yield before harvest " + season + ": " + factor);
            player.gameMode.destroyBlock(helper.absolutePos(crop));
            Soil soil = Soils.get(level, field);
            helper.assertTrue(Math.abs(soil.n() - expectedN[season]) < 1e-9 && Math.abs(soil.k() - (80 - 7 * (season + 1))) < 1e-9,
                    "After harvest " + season + ": " + soil);
        }
        helper.assertItemEntityPresent(Items.WHEAT_SEEDS, crop, 3);
        ripen(helper, crop, Blocks.WHEAT);
        double exhausted = SoilEvents.yieldFactor(level, helper.absolutePos(crop));
        helper.assertTrue(Math.abs(exhausted - 0.2) < 1e-9, "After five wheat harvests the field yields a fifth: " + exhausted);

        // An unripe crop takes nothing.
        helper.setBlock(crop, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 3));
        Soil before = Soils.get(level, field);
        player.gameMode.destroyBlock(helper.absolutePos(crop));
        helper.assertTrue(Soils.get(level, field).equals(before), "Unripe crops do not deplete");

        // Bone meal on a crop: no growth, P +25.
        helper.setBlock(crop, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 3));
        ItemStack meal = new ItemStack(Items.BONE_MEAL, 3);
        helper.assertTrue(BoneMealItem.applyBonemeal(meal, level, helper.absolutePos(crop), player), "Bone meal is used");
        helper.assertBlockProperty(crop, CropBlock.AGE, 3);
        helper.assertTrue(meal.getCount() == 2 && Math.abs(Soils.get(level, field).p() - (before.p() + 25)) < 1e-9,
                "P +25, got " + Soils.get(level, field));

        // Manure by hand, on the crop or on the bare field.
        helper.assertTrue(click(helper, player, new ItemStack(LifeModule.MANURE.get()), crop), "Manure on the crop");
        helper.setBlock(crop, Blocks.AIR);
        ItemStack ash = new ItemStack(LifeModule.WOOD_ASH.get(), 2);
        helper.assertTrue(click(helper, player, ash, POS), "Ash on the field");
        Soil fed = Soils.get(level, field);
        helper.assertTrue(Math.abs(fed.n() - (before.n() + 12)) < 1e-9 && Math.abs(fed.k() - (before.k() + 8 + 20)) < 1e-9
                && Math.abs(fed.ph() - (before.ph() + 0.3)) < 1e-9 && ash.getCount() == 1, "Manure and ash: " + fed);

        // Beans give nitrogen back, and their loot table yields beans.
        ripen(helper, crop, LifeModule.BEAN_CROP.get());
        player.gameMode.destroyBlock(helper.absolutePos(crop));
        helper.assertTrue(Math.abs(Soils.get(level, field).n() - (fed.n() + 15)) < 1e-9, "Beans: N +15");
        helper.assertItemEntityPresent(LifeModule.BEAN.get(), crop, 3);

        // Overflow hook: anything above 100 is reported.
        double[] overflow = new double[1];
        Soils.registerOverflowListener((where, pos, n, p, k) -> {
            if (pos.equals(field)) overflow[0] += n + p + k;
        });
        Soils.set(level, field, new Soil(90, 50, 50, 6.5, 1, false, SoilRules.NOT_FALLOW));
        click(helper, player, new ItemStack(LifeModule.AMMONIUM_SULFATE.get()), POS);
        helper.assertTrue(Math.abs(overflow[0] - 40) < 1e-9 && Soils.get(level, field).n() == 100
                && Math.abs(Soils.get(level, field).ph() - 6.1) < 1e-9, "Excess nitrogen overflows: " + overflow[0]);

        // Rule off: no depletion, bone meal grows crops again.
        level.getGameRules().getRule(LifeModule.RULE_SOIL_FERTILITY).set(false, level.getServer());
        try {
            Soil frozen = Soils.get(level, field);
            ripen(helper, crop, Blocks.WHEAT);
            player.gameMode.destroyBlock(helper.absolutePos(crop));
            helper.assertTrue(Soils.get(level, field).equals(frozen), "trtrSoilFertility off: farmland keeps its fertility");
        } finally {
            level.getGameRules().getRule(LifeModule.RULE_SOIL_FERTILITY).set(true, level.getServer());
        }
        helper.succeed();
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
