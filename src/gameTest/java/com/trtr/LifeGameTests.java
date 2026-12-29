package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.crafting.KilnRecipes;
import com.trtr.crafting.KnappingMenu;
import com.trtr.crafting.KnappingPattern;
import com.trtr.life.FoodEvents;
import com.trtr.life.LifeBlockEntities.VatBlockEntity;
import com.trtr.life.LifeBlocks;
import com.trtr.life.LifeEvents;
import com.trtr.life.LifeItems;
import com.trtr.life.LifeModule;
import com.trtr.life.Perishables;
import com.trtr.life.Protection;
import com.trtr.life.Quern;
import com.trtr.life.SoilEvents;
import com.trtr.life.Soils;
import com.trtr.process.Freshness;
import com.trtr.process.ProtectionRules.Hazard;
import com.trtr.process.SoilRules;
import com.trtr.process.SoilRules.BiomeClass;
import com.trtr.process.SoilRules.Soil;
import com.trtr.process.StoneAge;
import com.trtr.process.TanningRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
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

    /** Right-click with the main-hand item: the event first, then the item itself. */
    private static void rightClick(GameTestHelper helper, FakePlayer player) {
        Item item = player.getMainHandItem().getItem();
        var event = new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND);
        NeoForge.EVENT_BUS.post(event);
        if (!event.isCanceled()) {
            ItemStack held = player.getMainHandItem();
            var result = held.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
            player.setItemInHand(InteractionHand.MAIN_HAND, result.getObject());
        }
        player.getCooldowns().removeCooldown(item);
    }

    private static ItemStack crafted(GameTestHelper helper, int size, Object... items) {
        List<ItemStack> slots = new ArrayList<>();
        for (Object item : items) {
            slots.add(item == null ? ItemStack.EMPTY : item instanceof ItemStack stack ? stack : new ItemStack((Item) item));
        }
        while (slots.size() < size * size) slots.add(ItemStack.EMPTY);
        CraftingInput input = CraftingInput.of(size, size, slots);
        var matches = helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(recipe -> recipe.value().matches(input, helper.getLevel())).toList();
        helper.assertTrue(matches.size() == 1, "Recipe for " + slots + " must have exactly one match, got "
                + matches.stream().map(r -> r.id().toString()).toList());
        return matches.getFirst().value().assemble(input, helper.getLevel().registryAccess());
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

    private static void litCampfire(GameTestHelper helper, BlockPos relative) {
        helper.setBlock(relative, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
    }

    // ================= 一、石器时代补全 =================

    @GameTest(template = "empty")
    public static void knappingShapesByproductsAndTheSingleUndo(GameTestHelper helper) {
        FakePlayer player = player(helper);
        helper.assertTrue(KnappingMenu.shapes().size() == 5 && KnappingMenu.shapes().getFirst().mask() == KnappingPattern.BLADE,
                "Blade stays shape 0, four more are registered");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.FLINT, 3));
        KnappingMenu menu = new KnappingMenu(1, player.getInventory(), InteractionHand.MAIN_HAND);
        helper.assertTrue(menu.clickMenuButton(player, KnappingMenu.SELECT_SHAPE + 1), "Select the hand axe");
        helper.assertTrue(menu.target() == KnappingPattern.HAND_AXE, "Hand axe selected");
        helper.assertFalse(menu.clickMenuButton(player, KnappingMenu.SELECT_SHAPE + 5), "Unknown shape must fail");

        // The pressure flaker: no horn, no undo; with a horn, exactly one per flint.
        helper.assertTrue(menu.clickMenuButton(player, 0), "Chip a corner");
        helper.assertFalse(menu.clickMenuButton(player, KnappingMenu.SELECT_SHAPE), "Shape is fixed once the flint is worked");
        helper.assertFalse(menu.clickMenuButton(player, KnappingMenu.UNDO), "Undo needs a horn");
        player.getInventory().add(new ItemStack(LifeModule.HORN.get()));
        helper.assertTrue(menu.clickMenuButton(player, KnappingMenu.UNDO), "Undo with a horn");
        helper.assertTrue(menu.mask() == KnappingPattern.FULL, "The flake is back");
        helper.assertTrue(menu.clickMenuButton(player, 0), "Chip again");
        helper.assertFalse(menu.clickMenuButton(player, KnappingMenu.UNDO), "Only one undo per flint");

        for (int pass = 0; pass < 25 && menu.hasMaterial(); pass++) {
            for (int cell = 0; cell < 25; cell++) {
                if ((KnappingPattern.HAND_AXE & (1 << cell)) == 0) menu.clickMenuButton(player, cell);
            }
        }
        helper.assertTrue(count(player, LifeModule.HAND_AXE.get()) == 1, "One flint yields one hand axe");
        helper.assertTrue(count(player, LifeModule.ARROWHEAD.get()) == 0, "A hand axe leaves no offcut worth keeping");
        for (int cell = 0; cell < 25; cell++) menu.clickMenuButton(player, cell);
        helper.assertTrue(count(player, LifeModule.HAND_AXE.get()) == 1, "Replay must not duplicate output");

        // Spear point: the offcuts still make an arrowhead.
        helper.assertTrue(menu.clickMenuButton(player, KnappingMenu.SELECT_SHAPE + 2), "Select the spear point");
        helper.assertTrue(menu.clickMenuButton(player, KnappingMenu.NEW_FLINT), "Take the next flint");
        for (int pass = 0; pass < 25 && menu.hasMaterial(); pass++) {
            for (int cell = 0; cell < 25; cell++) {
                if ((KnappingPattern.SPEAR_POINT & (1 << cell)) == 0) menu.clickMenuButton(player, cell);
            }
        }
        helper.assertTrue(count(player, LifeModule.SPEAR_POINT.get()) == 1 && count(player, LifeModule.ARROWHEAD.get()) == 1,
                "Spear point plus one arrowhead from the offcuts");

        // Chipping into the outline ruins the piece: no output, no refund.
        helper.assertTrue(menu.clickMenuButton(player, KnappingMenu.NEW_FLINT), "Third flint");
        helper.assertTrue(menu.clickMenuButton(player, 2), "Chip the tip off");
        helper.assertTrue(KnappingPattern.ruined(menu.mask(), menu.target()), "The point is gone");
        helper.assertFalse(menu.clickMenuButton(player, 0), "A ruined flint takes no more chips");
        menu.removed(player);
        helper.assertTrue(count(player, Items.FLINT) == 0 && count(player, LifeModule.SPEAR_POINT.get()) == 1,
                "Ruined flint is neither refunded nor turned into output");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void resinIsTappedFromSpruceAndBarkComesOffWithTheSticks(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ServerLevel level = helper.getLevel();
        ItemStack knife = new ItemStack(TRTRItems.FLINT_KNIFE.get());

        // Not sneaking: the M0 behaviour (strip for sticks) stays, plus one piece of bark.
        helper.setBlock(POS, Blocks.SPRUCE_LOG);
        click(helper, player, knife, POS);
        helper.assertBlockPresent(Blocks.STRIPPED_SPRUCE_LOG, POS);
        helper.assertTrue(count(player, Items.STICK) == 2 && count(player, LifeModule.BARK.get()) == 1, "Sticks and bark");
        click(helper, player, knife, POS);
        helper.assertTrue(count(player, LifeModule.BARK.get()) == 1, "A stripped log has no more bark");

        // Sneaking: cut a tap instead.
        helper.setBlock(POS, Blocks.SPRUCE_LOG);
        player.setShiftKeyDown(true);
        helper.assertTrue(click(helper, player, knife, POS), "Tapping takes the click");
        player.setShiftKeyDown(false);
        helper.assertBlockPresent(LifeModule.TAPPED_LOG.get(), POS);
        helper.assertBlockProperty(POS, LifeBlocks.TappedLogBlock.READY, false);
        use(helper, player, ItemStack.EMPTY, POS);
        helper.assertTrue(count(player, LifeModule.RESIN.get()) == 0, "No resin before it has seeped out");
        helper.assertTrue(level.getBlockTicks().hasScheduledTick(helper.absolutePos(POS), LifeModule.TAPPED_LOG.get()),
                "Seeping is scheduled");
        helper.getBlockState(POS).tick(level, helper.absolutePos(POS), level.random);
        helper.assertBlockProperty(POS, LifeBlocks.TappedLogBlock.READY, true);
        use(helper, player, ItemStack.EMPTY, POS);
        use(helper, player, ItemStack.EMPTY, POS);
        helper.assertTrue(count(player, LifeModule.RESIN.get()) == 1, "One resin per seep");
        helper.assertBlockProperty(POS, LifeBlocks.TappedLogBlock.READY, false);
        player.gameMode.destroyBlock(helper.absolutePos(POS));
        helper.assertItemEntityCountIs(Items.SPRUCE_LOG, POS, 3, 1);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void roughAxeIsGroundOnWetSandstoneInTwoMinutes(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ItemStack axe = new ItemStack(LifeModule.ROUGH_STONE_AXE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, axe);
        helper.setBlock(POS, Blocks.SANDSTONE);
        var context = new UseOnContext(player, InteractionHand.MAIN_HAND, hit(helper, POS));
        helper.assertFalse(axe.getItem().useOn(context).consumesAction(), "Dry sandstone does not grind");
        helper.setBlock(POS.offset(1, -1, 0), Blocks.STONE);
        helper.setBlock(POS.offset(2, 0, 0), Blocks.STONE);
        helper.setBlock(POS.offset(1, 0, 1), Blocks.STONE);
        helper.setBlock(POS.offset(1, 0, -1), Blocks.STONE);
        helper.setBlock(POS.offset(1, 0, 0), Blocks.WATER);
        helper.assertTrue(axe.getItem().useOn(context).consumesAction(), "Wet sandstone grinds");
        int half = StoneAge.GRIND_TICKS / 2;
        for (int tick = 0; tick < half; tick++) axe.getItem().onUseTick(helper.getLevel(), player, axe, 72000 - tick);
        helper.assertTrue(LifeItems.RoughStoneAxeItem.progress(axe) == half, "Half ground after a minute, got "
                + LifeItems.RoughStoneAxeItem.progress(axe));
        axe.getItem().releaseUsing(axe, helper.getLevel(), player, 0);
        axe.getItem().onUseTick(helper.getLevel(), player, axe, 72000);
        helper.assertTrue(LifeItems.RoughStoneAxeItem.progress(axe) == half, "No grinding after letting go");
        // Pick it up again later: the progress is on the axe.
        helper.assertTrue(axe.getItem().useOn(context).consumesAction(), "Resume");
        for (int tick = 0; tick < half; tick++) axe.getItem().onUseTick(helper.getLevel(), player, axe, 72000 - tick);
        ItemStack ground = player.getMainHandItem();
        helper.assertTrue(ground.is(LifeModule.GROUND_STONE_AXE.get()), "Two minutes make a ground stone axe");
        helper.assertTrue(ground.getMaxDamage() == 3 * new ItemStack(LifeModule.ROUGH_STONE_AXE.get()).getMaxDamage(),
                "Three times the durability");
        BlockState log = Blocks.OAK_LOG.defaultBlockState();
        helper.assertTrue(Math.abs(ground.getDestroySpeed(log) / new ItemStack(LifeModule.ROUGH_STONE_AXE.get()).getDestroySpeed(log)
                - 1.5F) < 1e-4, "Half again as fast on wood");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void stoneAgeRecipesAndHandProcesses(GameTestHelper helper) {
        FakePlayer player = player(helper);
        Item blade = TRTRItems.FLINT_BLADE.get(), rope = TRTRItems.ROPE.get(), stick = Items.STICK;
        Item sinew = LifeModule.SINEW.get(), stone = TRTRItems.LOOSE_STONE.get();
        helper.assertTrue(crafted(helper, 2, LifeModule.SPEAR_POINT.get(), null, rope, stick).is(LifeModule.FLINT_SPEAR.get()), "Spear");
        helper.assertTrue(crafted(helper, 2, stone, rope, null, stick).is(LifeModule.ROUGH_STONE_AXE.get()), "Rough stone axe");
        helper.assertTrue(crafted(helper, 2, stone, null, rope, stick).is(TRTRItems.STONE_HAMMER.get()), "Hammer recipe untouched");
        helper.assertTrue(crafted(helper, 2, blade, rope, blade, stick).is(LifeModule.FLINT_SICKLE.get()), "Sickle");
        helper.assertTrue(crafted(helper, 2, blade, blade, rope, stick).is(TRTRItems.FLINT_AXE.get()), "Axe recipe untouched");
        ItemStack lashed = crafted(helper, 2, blade, blade, sinew, stick);
        helper.assertTrue(lashed.is(TRTRItems.FLINT_AXE.get())
                && lashed.getMaxDamage() == StoneAge.sinewDurability(new ItemStack(TRTRItems.FLINT_AXE.get()).getMaxDamage()),
                "Sinew lashing: a fifth more durability, got " + lashed.getMaxDamage());
        helper.assertTrue(crafted(helper, 3, null, stick, sinew, stick, null, sinew, null, stick, sinew).is(Items.BOW),
                "Bow is wood and sinew");
        ItemStack arrows = crafted(helper, 3, LifeModule.ARROWHEAD.get(), null, null, stick, null, null, Items.FEATHER);
        helper.assertTrue(arrows.is(Items.ARROW) && arrows.getCount() == 2, "Arrows need a flint arrowhead");
        var manager = helper.getLevel().getRecipeManager();
        helper.assertTrue(manager.getAllRecipesFor(RecipeType.CRAFTING).stream().noneMatch(recipe ->
                recipe.value().getResultItem(helper.getLevel().registryAccess()).is(Items.BREAD)), "Bread only comes from the oven");
        helper.assertTrue(manager.getAllRecipesFor(RecipeType.CRAFTING).stream().filter(recipe ->
                recipe.value().getResultItem(helper.getLevel().registryAccess()).is(Items.BOW)).count() == 1, "One bow recipe");
        for (String vanilla : List.of("bow", "arrow", "bread")) {
            helper.assertTrue(manager.byKey(net.minecraft.resources.ResourceLocation.withDefaultNamespace(vanilla)).isEmpty(),
                    "Vanilla recipe must be gone: " + vanilla);
        }

        // Sewing keeps the needle, a little more worn.
        CraftingInput sewing = CraftingInput.of(2, 2, List.of(new ItemStack(Items.LEATHER), new ItemStack(sinew),
                new ItemStack(LifeModule.BONE_NEEDLE.get()), ItemStack.EMPTY));
        var skin = manager.getRecipeFor(RecipeType.CRAFTING, sewing, helper.getLevel()).orElseThrow().value();
        helper.assertTrue(skin.assemble(sewing, helper.getLevel().registryAccess()).is(LifeModule.WATER_SKIN.get()), "Water skin");
        ItemStack needle = skin.getRemainingItems(sewing).stream().filter(left -> !left.isEmpty()).findFirst().orElse(ItemStack.EMPTY);
        helper.assertTrue(needle.is(LifeModule.BONE_NEEDLE.get()) && needle.getDamageValue() == 1, "Needle stays, worn by one");

        // Scraper: hide in the other hand is scraped, a bone becomes a needle.
        ItemStack scraper = new ItemStack(LifeModule.FLINT_SCRAPER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, scraper);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(TRTRItems.HIDE.get()));
        rightClick(helper, player);
        helper.assertTrue(count(player, TRTRItems.SCRAPED_HIDE.get()) == 1 && player.getOffhandItem().isEmpty(), "Scraped hide");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.BONE));
        rightClick(helper, player);
        helper.assertTrue(count(player, LifeModule.BONE_NEEDLE.get()) == 1 && scraper.getDamageValue() == 2, "Bone needle");

        // Quern.
        helper.setBlock(POS, LifeModule.QUERN.get());
        ItemStack ochre = new ItemStack(LifeModule.OCHRE.get(), 2);
        use(helper, player, ochre, POS);
        helper.assertTrue(count(player, Items.RED_DYE) == 1 && ochre.getCount() == 1, "Ochre is ground to pigment one at a time");
        helper.assertTrue(Quern.result(new ItemStack(Items.WHEAT)).is(LifeModule.FLOUR.get())
                && Quern.result(new ItemStack(LifeModule.BARLEY.get())).is(LifeModule.FLOUR.get())
                && Quern.result(new ItemStack(Items.CHARCOAL)).is(LifeModule.CHARCOAL_POWDER.get())
                && Quern.result(new ItemStack(Items.DIRT)).isEmpty(), "Quern table");

        // Large animals drop sinew, cattle fat as well.
        var cow = helper.spawn(EntityType.COW, POS.above());
        var drops = new ArrayList<ItemEntity>();
        NeoForge.EVENT_BUS.post(new LivingDropsEvent(cow, helper.getLevel().damageSources().generic(), drops, true));
        helper.assertTrue(drops.stream().anyMatch(drop -> drop.getItem().is(sinew))
                && drops.stream().anyMatch(drop -> drop.getItem().is(LifeModule.RAW_FAT.get())), "Cow drops sinew and fat");
        cow.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void campfireCraftsHotStonesDiggingSticksAndEmbers(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ServerLevel level = helper.getLevel();
        litCampfire(helper, POS);
        helper.setBlock(POS.above(3), Blocks.STONE); // keeps the unlit campfire dry whatever the weather

        // Stick: plain use is the M0 torch, sneaking hardens a digging stick.
        click(helper, player, new ItemStack(Items.STICK), POS);
        helper.assertTrue(count(player, Items.TORCH) == 1 && count(player, LifeModule.DIGGING_STICK.get()) == 0, "Torch as before");
        player.setShiftKeyDown(true);
        click(helper, player, new ItemStack(Items.STICK), POS);
        player.setShiftKeyDown(false);
        helper.assertTrue(count(player, Items.TORCH) == 1 && count(player, LifeModule.DIGGING_STICK.get()) == 1, "Digging stick");

        // Stone boiling: heat a stone, fill the pit, cook one piece per stone.
        helper.assertTrue(click(helper, player, new ItemStack(TRTRItems.LOOSE_STONE.get()), POS), "Heating takes the click");
        ItemStack hot = player.getInventory().items.stream().filter(s -> s.is(LifeModule.HOT_STONE.get())).findFirst().orElseThrow();
        helper.assertTrue(LifeBlocks.BoilingPitBlock.isHot(hot, level), "The stone is hot");
        player.getInventory().removeItem(hot);
        BlockPos pit = POS.offset(1, 0, 0);
        helper.setBlock(pit, LifeModule.BOILING_PIT.get());
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.BEEF, 2));
        use(helper, player, hot, pit);
        helper.assertTrue(count(player, Items.COOKED_BEEF) == 0 && player.getMainHandItem().is(LifeModule.HOT_STONE.get()),
                "A dry pit boils nothing and keeps the stone");
        ItemStack skin = fullSkin();
        use(helper, player, skin, pit);
        helper.assertBlockProperty(pit, LifeBlocks.BoilingPitBlock.WATER, LifeBlocks.BoilingPitBlock.FULL);
        helper.assertTrue(LifeItems.WaterVesselItem.water(skin) == 750, "One portion poured");
        use(helper, player, hot, pit);
        helper.assertTrue(count(player, Items.COOKED_BEEF) == 1 && player.getOffhandItem().getCount() == 1, "One piece boiled");
        helper.assertTrue(player.getMainHandItem().is(TRTRItems.LOOSE_STONE.get()), "The stone is spent: one boil per stone");
        helper.assertBlockProperty(pit, LifeBlocks.BoilingPitBlock.WATER, LifeBlocks.BoilingPitBlock.FULL - 1);
        ItemStack cold = new ItemStack(LifeModule.HOT_STONE.get());
        cold.set(LifeModule.HOT_UNTIL.get(), level.getGameTime() - 1);
        use(helper, player, cold, pit);
        helper.assertTrue(count(player, Items.COOKED_BEEF) == 1 && player.getOffhandItem().getCount() == 1, "A cold stone boils nothing");
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);

        // Ember jar: take embers, carry them, light another campfire, once.
        ItemStack jar = new ItemStack(LifeModule.EMBER_JAR.get());
        use(helper, player, jar, POS);
        helper.assertTrue(LifeItems.EmberJarItem.glowing(jar, level.getGameTime()), "Embers taken");
        helper.assertFalse(LifeItems.EmberJarItem.glowing(jar, level.getGameTime() + StoneAge.EMBER_JAR_TICKS), "Dead after a day");
        helper.setBlock(POS, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false));
        use(helper, player, jar, POS);
        helper.assertBlockProperty(POS, CampfireBlock.LIT, true);
        helper.assertFalse(LifeItems.EmberJarItem.glowing(jar, level.getGameTime()), "The embers are used up");

        // Optional fuel rule (off by default): a lit campfire burns one piece of wood, then leaves embers and ash.
        helper.assertFalse(level.getGameRules().getBoolean(LifeModule.RULE_CAMPFIRE_FUEL), "Fuel rule is off by default");
        var campfire = helper.getBlockEntity(POS);
        LifeEvents.stepCampfire(level, helper.absolutePos(POS), campfire);
        helper.assertTrue(campfire.getData(LifeModule.CAMPFIRE_FUEL.get()) == level.getGameTime() + StoneAge.FUEL_TICKS, "Five minutes");
        ItemStack wood = new ItemStack(TRTRItems.FIREWOOD.get(), 2);
        helper.assertTrue(LifeEvents.addFuel(level, helper.absolutePos(POS), helper.getBlockState(POS), wood, player), "Add wood");
        helper.assertTrue(campfire.getData(LifeModule.CAMPFIRE_FUEL.get()) == level.getGameTime() + 2 * StoneAge.FUEL_TICKS
                && wood.getCount() == 1, "Ten minutes with a second piece");
        campfire.setData(LifeModule.CAMPFIRE_FUEL.get(), level.getGameTime());
        LifeEvents.stepCampfire(level, helper.absolutePos(POS), campfire);
        helper.assertBlockProperty(POS, CampfireBlock.LIT, false);
        helper.assertItemEntityCountIs(LifeModule.WOOD_ASH.get(), POS, 2, 1);
        helper.assertTrue(LifeEvents.addFuel(level, helper.absolutePos(POS), helper.getBlockState(POS), wood, player),
                "Embers rekindle with fresh wood");
        helper.assertBlockProperty(POS, CampfireBlock.LIT, true);
        helper.setBlock(POS, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, false));
        helper.assertFalse(LifeEvents.addFuel(level, helper.absolutePos(POS), helper.getBlockState(POS),
                new ItemStack(TRTRItems.FIREWOOD.get()), player), "A campfire that never burned has no embers");
        helper.succeed();
    }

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

    @GameTest(template = "empty", skyAccess = true) // no barrier ceiling: the rain has to reach the rack
    public static void meatDriesOnTheRackRainPausesItAndALeanToCoversIt(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ServerLevel level = helper.getLevel();
        BlockPos rack = helper.absolutePos(POS);
        helper.setBlock(POS, LifeModule.MEAT_RACK.get());
        ItemStack beef = new ItemStack(Items.BEEF, 2);
        use(helper, player, new ItemStack(Items.WHEAT), POS);
        helper.assertBlockProperty(POS, LifeBlocks.MeatRackBlock.STAGE, 0);
        use(helper, player, beef, POS);
        helper.assertBlockProperty(POS, LifeBlocks.MeatRackBlock.STAGE, 1);
        helper.assertTrue(beef.getCount() == 1, "One piece hangs");
        use(helper, player, beef, POS);
        helper.assertTrue(beef.getCount() == 1, "A loaded rack takes no second piece");
        helper.assertTrue(level.getBlockTicks().hasScheduledTick(rack, LifeModule.MEAT_RACK.get()), "Drying is scheduled");

        // Rain, within this one tick so no other test sees it.
        float before = level.getRainLevel(1.0F);
        level.setRainLevel(1.0F);
        try {
            helper.assertTrue(level.isRainingAt(rack.above()), "It rains on the open rack: raining " + level.isRaining()
                    + ", sky " + level.canSeeSky(rack.above()) + ", light " + level.getBrightness(net.minecraft.world.level.LightLayer.SKY, rack.above())
                    + ", top " + level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, rack.above())
                    + " vs " + rack.above() + ", biome " + level.getBiome(rack).getRegisteredName());
            helper.getBlockState(POS).tick(level, rack, level.random);
            helper.assertBlockProperty(POS, LifeBlocks.MeatRackBlock.STAGE, 1);
            helper.assertTrue(level.getBlockTicks().hasScheduledTick(rack, LifeModule.MEAT_RACK.get()), "It keeps trying");
            // A lean-to overhead is shelter: drying goes on in the rain.
            helper.setBlock(POS.above(2), LifeModule.LEAN_TO.get());
            helper.assertFalse(level.isRainingAt(rack.above()), "A lean-to keeps the rain off");
            helper.getBlockState(POS).tick(level, rack, level.random);
            helper.assertBlockProperty(POS, LifeBlocks.MeatRackBlock.STAGE, 2);
        } finally {
            level.setRainLevel(before);
        }
        // Taking the rack down mid-way gives the raw meat back, nothing else.
        player.gameMode.destroyBlock(rack);
        helper.assertItemEntityCountIs(Items.BEEF, POS, 2, 1);
        helper.assertItemEntityNotPresent(LifeModule.DRIED_MEAT.get(), POS, 2);
        helper.killAllEntitiesOfClass(ItemEntity.class);

        helper.setBlock(POS, LifeModule.MEAT_RACK.get());
        use(helper, player, beef, POS);
        helper.getBlockState(POS).tick(level, rack, level.random);
        helper.getBlockState(POS).tick(level, rack, level.random);
        helper.assertBlockProperty(POS, LifeBlocks.MeatRackBlock.STAGE, 3);
        use(helper, player, ItemStack.EMPTY, POS);
        use(helper, player, ItemStack.EMPTY, POS);
        helper.assertTrue(count(player, LifeModule.DRIED_MEAT.get()) == 1 && count(player, LifeModule.SMOKED_MEAT.get()) == 0,
                "One piece of dried meat, once");
        ItemStack dried = player.getInventory().items.stream().filter(s -> s.is(LifeModule.DRIED_MEAT.get())).findFirst().orElseThrow();
        helper.assertTrue(Perishables.madeDay(dried) == Perishables.today(level), "Dried meat is stamped with today");

        // Over a smouldering campfire the whole time: smoked.
        litCampfire(helper, POS.below());
        use(helper, player, new ItemStack(Items.SALMON), POS);
        helper.assertBlockProperty(POS, LifeBlocks.MeatRackBlock.SMOKED, true);
        helper.getBlockState(POS).tick(level, rack, level.random);
        helper.getBlockState(POS).tick(level, rack, level.random);
        use(helper, player, ItemStack.EMPTY, POS);
        helper.assertTrue(count(player, LifeModule.SMOKED_MEAT.get()) == 1, "Smoked over the fire");
        // The fire goes out half-way: only dried.
        use(helper, player, new ItemStack(Items.SALMON), POS);
        helper.getBlockState(POS).tick(level, rack, level.random);
        helper.setBlock(POS.below(), Blocks.AIR);
        helper.getBlockState(POS).tick(level, rack, level.random);
        helper.assertBlockProperty(POS, LifeBlocks.MeatRackBlock.SMOKED, false);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void foodSpoilsByMadeDaySaltKeepsItAndTheRuleSwitchesItOff(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ServerLevel level = helper.getLevel();
        long today = Perishables.today(level);

        ItemStack beef = new ItemStack(Items.BEEF);
        ItemStack bread = new ItemStack(Items.BREAD);
        player.getInventory().setItem(0, beef);
        player.getInventory().setItem(1, bread);
        FoodEvents.stampInventory(player);
        helper.assertTrue(Perishables.madeDay(beef) == today, "Meat in the inventory gets today's date");
        helper.assertFalse(bread.has(LifeModule.MADE_DAY.get()), "Grain and dry goods carry no date");
        beef.set(LifeModule.MADE_DAY.get(), today - 1);
        FoodEvents.stampInventory(player);
        helper.assertTrue(Perishables.madeDay(beef) == today - 1, "A date is never refreshed");

        var dropped = new ItemEntity(level, player.getX(), player.getY(), player.getZ(), new ItemStack(Items.COD));
        level.addFreshEntity(dropped);
        helper.assertTrue(Perishables.madeDay(dropped.getItem()) == today, "Dropped fish is dated as it appears");
        dropped.discard();

        helper.assertFalse(Perishables.spoiled(beef, level), "Fresh meat keeps three days");
        beef.set(LifeModule.MADE_DAY.get(), today - Freshness.Kind.FRESH.shelfLifeDays() - 1);
        helper.assertTrue(Perishables.spoiled(beef, level), "On the fourth day it has gone off");
        ItemStack cooked = new ItemStack(Items.COOKED_BEEF);
        cooked.set(LifeModule.MADE_DAY.get(), today - 4);
        helper.assertFalse(Perishables.spoiled(cooked, level), "Cooked food keeps five days");

        // Salting: one salt per piece; salted meat keeps 120 days.
        ItemStack salted = crafted(helper, 2, Items.PORKCHOP, LifeModule.SALT.get());
        helper.assertTrue(salted.is(LifeModule.SALTED_MEAT.get()), "Salting recipe");
        salted.set(LifeModule.MADE_DAY.get(), today - 120);
        helper.assertFalse(Perishables.spoiled(salted, level), "Salted meat keeps 120 days");
        salted.set(LifeModule.MADE_DAY.get(), today - 121);
        helper.assertTrue(Perishables.spoiled(salted, level), "And no longer");

        // Eating spoiled food.
        FoodEvents.ate(player, cooked);
        helper.assertFalse(player.hasEffect(MobEffects.HUNGER), "Good food does no harm");
        FoodEvents.ate(player, beef);
        helper.assertTrue(player.hasEffect(MobEffects.HUNGER), "Spoiled food gives hunger");

        // The rule switches all of it off.
        helper.assertTrue(level.getGameRules().getBoolean(LifeModule.RULE_FOOD_SPOILAGE), "Spoilage is on by default");
        level.getGameRules().getRule(LifeModule.RULE_FOOD_SPOILAGE).set(false, level.getServer());
        try {
            helper.assertFalse(Perishables.spoiled(beef, level), "trtrFoodSpoilage off: nothing spoils");
        } finally {
            level.getGameRules().getRule(LifeModule.RULE_FOOD_SPOILAGE).set(true, level.getServer());
        }

        // Variety: four kinds within the last ten meals.
        player.removeAllEffects();
        helper.assertFalse(FoodEvents.hasDietBonus(player), "Two kinds so far");
        FoodEvents.ate(player, new ItemStack(Items.BREAD));
        helper.assertFalse(FoodEvents.hasDietBonus(player), "Three kinds are not enough");
        FoodEvents.ate(player, new ItemStack(Items.CARROT));
        helper.assertTrue(FoodEvents.hasDietBonus(player) && player.hasEffect(MobEffects.REGENERATION), "Four kinds: bonus");
        float boosted = player.getMaxHealth();
        for (int meal = 0; meal < 10; meal++) FoodEvents.ate(player, new ItemStack(Items.BREAD));
        helper.assertTrue(!FoodEvents.hasDietBonus(player) && player.getMaxHealth() == boosted - 2, "Ten loaves in a row: gone, no penalty");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void clayPotBoilsStewSteamsBunsAndRendersTallow(GameTestHelper helper) {
        FakePlayer player = player(helper);
        helper.assertTrue(KilnRecipes.accepts(new ItemStack(LifeModule.RAW_CLAY_POT.get()))
                && KilnRecipes.result(new ItemStack(LifeModule.RAW_CLAY_POT.get()), 900) == null
                && KilnRecipes.result(new ItemStack(LifeModule.RAW_CLAY_POT.get(), 2), 1100).is(LifeModule.CLAY_POT_ITEM.get())
                && KilnRecipes.result(new ItemStack(LifeModule.RAW_STEAMER.get()), 1100).is(LifeModule.STEAMER.get())
                && KilnRecipes.result(new ItemStack(LifeModule.RAW_OIL_LAMP.get()), 1100).is(LifeModule.OIL_LAMP_ITEM.get()),
                "Pot, steamer and lamp are fired in the kiln at earthenware heat");

        helper.setBlock(POS, LifeModule.CLAY_POT.get());
        VatBlockEntity pot = vat(helper, POS);
        ItemStack skin = fullSkin();
        use(helper, player, skin, POS);
        use(helper, player, skin, POS);
        helper.assertTrue(pot.a() == 1 && LifeItems.WaterVesselItem.water(skin) == 750, "One portion of water, once");
        ItemStack beef = new ItemStack(Items.BEEF, 2);
        ItemStack barley = new ItemStack(LifeModule.BARLEY.get(), 2);
        use(helper, player, beef, POS);
        use(helper, player, barley, POS);
        helper.assertTrue(pot.count() == 2 && beef.getCount() == 1 && barley.getCount() == 1, "Two ingredients in");
        ItemStack bowls = new ItemStack(Items.BOWL, 4);
        pot.advance(LifeBlocks.PotBlock.COOK_TICKS);
        use(helper, player, bowls, POS);
        helper.assertTrue(count(player, LifeModule.STEW.get()) == 0 && pot.count() == 2, "No fire, no stew");
        litCampfire(helper, POS.below());
        pot.setStart(helper.getLevel().getGameTime());
        use(helper, player, bowls, POS);
        helper.assertTrue(count(player, LifeModule.STEW.get()) == 0, "Not before it has cooked");
        pot.advance(LifeBlocks.PotBlock.COOK_TICKS);
        use(helper, player, bowls, POS);
        use(helper, player, bowls, POS);
        use(helper, player, bowls, POS);
        helper.assertTrue(count(player, LifeModule.STEW.get()) == 2 && bowls.getCount() == 2, "Two ingredients, two bowls, no more");
        helper.assertTrue(pot.a() == 0 && pot.count() == 0 && pot.c() == 0, "The pot is empty again");

        // Grain only: porridge.
        use(helper, player, skin, POS);
        use(helper, player, barley, POS);
        pot.advance(LifeBlocks.PotBlock.COOK_TICKS);
        use(helper, player, bowls, POS);
        helper.assertTrue(count(player, LifeModule.PORRIDGE.get()) == 1, "Porridge");

        // Steaming flour on the steamer.
        use(helper, player, skin, POS);
        use(helper, player, new ItemStack(LifeModule.STEAMER.get()), POS);
        ItemStack flour = new ItemStack(LifeModule.FLOUR.get(), 3);
        use(helper, player, flour, POS);
        use(helper, player, flour, POS);
        pot.advance(LifeBlocks.PotBlock.COOK_TICKS);
        use(helper, player, ItemStack.EMPTY, POS);
        helper.assertTrue(count(player, LifeModule.STEAMED_BUN.get()) == 2 && flour.getCount() == 1, "Two buns from two flour");

        // Dry pot, raw fat: tallow. With something else in it, nothing.
        ItemStack fat = new ItemStack(LifeModule.RAW_FAT.get(), 2);
        use(helper, player, fat, POS);
        use(helper, player, fat, POS);
        pot.advance(LifeBlocks.PotBlock.COOK_TICKS);
        use(helper, player, ItemStack.EMPTY, POS);
        helper.assertTrue(count(player, LifeModule.TALLOW.get()) == 2 && pot.count() == 0, "Rendered tallow");
        use(helper, player, new ItemStack(Items.CARROT), POS);
        pot.advance(LifeBlocks.PotBlock.COOK_TICKS);
        use(helper, player, ItemStack.EMPTY, POS);
        helper.assertTrue(pot.count() == 1, "Dry-cooking anything but fat does nothing");
        player.gameMode.destroyBlock(helper.absolutePos(POS));
        helper.assertItemEntityCountIs(Items.CARROT, POS, 2, 1);
        helper.assertItemEntityCountIs(LifeModule.STEAMER.get(), POS, 2, 1);

        // Brine from the pot over a fire gives salt and the pot back.
        ItemStack brine = new ItemStack(LifeModule.BRINE_POT.get());
        use(helper, player, brine, POS.below());
        helper.assertTrue(count(player, LifeModule.SALT.get()) == LifeItems.BrinePotItem.SALT_PER_POT
                && player.getMainHandItem().is(LifeModule.CLAY_POT_ITEM.get()), "Salt boiled out of brine");
        helper.succeed();
    }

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

    @GameTest(template = "empty")
    public static void fallowSlashAndBurnPloughAndSickle(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ServerLevel level = helper.getLevel();
        long today = Perishables.today(level);

        // Fallow: nitrogen comes back by whole seasons, settled when the next crop goes in.
        BlockPos field = helper.absolutePos(POS);
        helper.setBlock(POS, Blocks.FARMLAND);
        Soils.set(level, field, new Soil(20, 60, 60, 6.8, 1, false, today - 2L * SoilRules.SEASON_DAYS));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(LifeModule.BARLEY.get()));
        helper.assertTrue(player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit(helper, POS)))
                .consumesAction(), "Barley is planted on farmland");
        helper.assertBlockPresent(LifeModule.BARLEY_CROP.get(), POS.above());
        Soil rested = Soils.get(level, field);
        helper.assertTrue(Math.abs(rested.n() - 36) < 1e-9 && rested.fallowSince() == SoilRules.NOT_FALLOW,
                "Two fallow seasons: N +16, got " + rested);
        helper.setBlock(POS.above(), Blocks.AIR);

        // Slash and burn: a torch to the brush, once per plot.
        BlockPos plot = POS.offset(2, 0, 0);
        helper.setBlock(plot, Blocks.DIRT);
        helper.setBlock(plot.above(), Blocks.SHORT_GRASS);
        Soil wild = Soils.get(level, helper.absolutePos(plot));
        helper.assertTrue(click(helper, player, new ItemStack(Items.TORCH), plot.above()), "Burning takes the click");
        helper.assertBlockPresent(Blocks.AIR, plot.above());
        Soil burned = Soils.get(level, helper.absolutePos(plot));
        helper.assertTrue(Math.abs(burned.k() - Math.min(100, wild.k() + 30)) < 1e-9 && Math.abs(burned.p() - (wild.p() + 10)) < 1e-9
                && Math.abs(burned.ph() - (wild.ph() + 0.5)) < 1e-9 && burned.burned(), "K +30, P +10, pH +0.5: " + burned);
        helper.setBlock(plot.above(), Blocks.FERN);
        click(helper, player, new ItemStack(Items.TORCH), plot.above());
        helper.assertTrue(Soils.get(level, helper.absolutePos(plot)).equals(burned), "Only once");
        helper.setBlock(plot.above(), Blocks.AIR);

        // Plough: a row at a time, in the direction the ploughman faces.
        BlockPos row = POS.offset(-2, 0, -2);
        for (int i = 0; i < 4; i++) helper.setBlock(row.offset(0, 0, i), Blocks.DIRT);
        player.setYRot(0); // south, +z
        ItemStack plough = new ItemStack(LifeModule.WOODEN_PLOUGH.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, plough);
        plough.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit(helper, row)));
        for (int i = 0; i < 4; i++) helper.assertBlockPresent(Blocks.FARMLAND, row.offset(0, 0, i));
        helper.assertTrue(plough.getDamageValue() == 4, "One wear per furrow block");

        // Sickle: the ripe neighbours come down with the one that is cut; unripe ones stay.
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                helper.setBlock(POS.offset(dx, 0, dz), Blocks.FARMLAND);
                Soils.set(level, helper.absolutePos(POS.offset(dx, 0, dz)), BiomeClass.FERTILE.initial());
            }
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) ripen(helper, POS.offset(dx, 1, dz), Blocks.WHEAT);
        }
        helper.setBlock(POS.offset(1, 1, 1), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 2));
        ItemStack sickle = new ItemStack(LifeModule.FLINT_SICKLE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, sickle);
        player.gameMode.destroyBlock(helper.absolutePos(POS.above()));
        int standing = 0;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (helper.getBlockState(POS.offset(dx, 1, dz)).is(Blocks.WHEAT)) standing++;
            }
        }
        helper.assertTrue(standing == 1 && helper.getBlockState(POS.offset(1, 1, 1)).is(Blocks.WHEAT), "Only the unripe one stands");
        helper.assertTrue(Soils.get(level, helper.absolutePos(POS.offset(-1, 0, -1))).n() == 66
                && Soils.get(level, helper.absolutePos(POS.offset(1, 0, 1))).n() == 80, "Each reaped plot is depleted once");
        helper.assertItemEntityCountIs(Items.WHEAT, POS.above(), 3, 8);

        // The fibre and gourd crops: loot tables give the produce when ripe.
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        ripen(helper, POS.offset(-1, 1, -1), LifeModule.FLAX_CROP.get());
        player.gameMode.destroyBlock(helper.absolutePos(POS.offset(-1, 1, -1)));
        helper.assertItemEntityPresent(LifeModule.FLAX_FIBER.get(), POS.above(), 3);
        helper.assertItemEntityPresent(LifeModule.FLAX_SEEDS.get(), POS.above(), 3);
        ripen(helper, POS.offset(1, 1, -1), LifeModule.GOURD_CROP.get());
        player.gameMode.destroyBlock(helper.absolutePos(POS.offset(1, 1, -1)));
        helper.assertItemEntityCountIs(LifeModule.GOURD.get(), POS.above(), 3, 1);
        ripen(helper, POS.offset(-1, 1, 1), LifeModule.HEMP_CROP.get());
        player.gameMode.destroyBlock(helper.absolutePos(POS.offset(-1, 1, 1)));
        helper.assertItemEntityPresent(LifeModule.HEMP_FIBER.get(), POS.above(), 3);

        // Manure trough: one per animal per day, kept as a single timestamp.
        BlockPos pen = POS.offset(0, 3, 0);
        helper.setBlock(pen, LifeModule.MANURE_PEN.get());
        VatBlockEntity trough = vat(helper, pen);
        helper.assertTrue(trough.start() == level.getGameTime(), "The count starts when the trough is set down");
        var cow = helper.spawn(EntityType.COW, POS.above(2));
        var sheep = helper.spawn(EntityType.SHEEP, POS.above(2));
        use(helper, player, ItemStack.EMPTY, pen);
        helper.assertTrue(count(player, LifeModule.MANURE.get()) == 0, "Nothing on the first day");
        trough.advance(3 * DAY + 100);
        use(helper, player, ItemStack.EMPTY, pen);
        use(helper, player, ItemStack.EMPTY, pen);
        helper.assertTrue(count(player, LifeModule.MANURE.get()) == 6, "Two animals, three days, collected once");
        cow.discard();
        sheep.discard();
        helper.succeed();
    }

    // ================= 四、衣、制革、纺织、油脂 =================

    @GameTest(template = "empty")
    public static void workGearReducesTheHazardsItIsMadeFor(GameTestHelper helper) {
        FakePlayer player = player(helper);
        for (Hazard hazard : Hazard.values()) {
            helper.assertTrue(Protection.reduces(player, hazard) == 0, "Bare: no protection against " + hazard);
        }
        helper.assertFalse(Protection.canHandle(player, 500), "Bare hands cannot hold hot work");

        ItemStack apron = new ItemStack(LifeModule.LEATHER_APRON.get());
        helper.assertTrue(player.getEquipmentSlotForItem(apron) == EquipmentSlot.LEGS
                && player.getEquipmentSlotForItem(new ItemStack(LifeModule.STRAW_HAT.get())) == EquipmentSlot.HEAD
                && player.getEquipmentSlotForItem(new ItemStack(LifeModule.THICK_BOOTS.get())) == EquipmentSlot.FEET
                && player.getEquipmentSlotForItem(new ItemStack(LifeModule.LEATHER_GLOVES.get())) == EquipmentSlot.CHEST,
                "Gear goes into armour slots");
        player.setItemInHand(InteractionHand.MAIN_HAND, apron);
        player.setItemInHand(InteractionHand.MAIN_HAND, apron.use(helper.getLevel(), player, InteractionHand.MAIN_HAND).getObject());
        helper.assertTrue(player.getItemBySlot(EquipmentSlot.LEGS).is(LifeModule.LEATHER_APRON.get()), "Use puts it on");
        helper.assertTrue(Protection.reduces(player, Hazard.SPARKS) == 0.8, "Apron: sparks -80%");
        helper.assertTrue(Protection.reduces(player, Hazard.FALLING_ROCK) == 0, "An apron is no helmet");

        player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(LifeModule.LEATHER_GLOVES.get()));
        helper.assertTrue(Protection.canHandle(player, 599) && !Protection.canHandle(player, 600), "Gloves: below 600 K");

        // Vanilla damage that stands for an industrial hazard is reduced through the same table.
        DamageSource rock = helper.getLevel().damageSources().fallingBlock(player);
        var bare = new LivingIncomingDamageEvent(player, new DamageContainer(rock, 10.0F));
        NeoForge.EVENT_BUS.post(bare);
        helper.assertTrue(bare.getAmount() == 10.0F, "No hat, full damage");
        ItemStack hat = new ItemStack(LifeModule.STRAW_HAT.get());
        player.setItemSlot(EquipmentSlot.HEAD, hat);
        var covered = new LivingIncomingDamageEvent(player, new DamageContainer(rock, 10.0F));
        NeoForge.EVENT_BUS.post(covered);
        helper.assertTrue(covered.getAmount() == 5.0F && hat.getDamageValue() == 1, "Hat: falling rock halved, hat worn by one");
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(LifeModule.THICK_BOOTS.get()));
        var floor = new LivingIncomingDamageEvent(player, new DamageContainer(helper.getLevel().damageSources().hotFloor(), 1.0F));
        NeoForge.EVENT_BUS.post(floor);
        helper.assertTrue(floor.isCanceled(), "Boots: hot ground does nothing");
        var fire = new LivingIncomingDamageEvent(player, new DamageContainer(helper.getLevel().damageSources().onFire(), 4.0F));
        NeoForge.EVENT_BUS.post(fire);
        helper.assertTrue(!fire.isCanceled() && fire.getAmount() == 4.0F, "Other damage is untouched");

        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(LifeModule.CLOTH_MASK.get()));
        helper.assertTrue(Protection.reduces(player, Hazard.DUST) == 0.5 && Protection.reduces(player, Hazard.CARBON_MONOXIDE) == 0,
                "Mask: dust halved, useless against CO");

        // Tanned leather gear lasts three times as long.
        Item needle = LifeModule.BONE_NEEDLE.get(), sinew = LifeModule.SINEW.get();
        ItemStack plain = crafted(helper, 3, Items.LEATHER, Items.LEATHER, Items.LEATHER, sinew, needle);
        ItemStack tanned = crafted(helper, 3, LifeModule.TANNED_LEATHER.get(), LifeModule.TANNED_LEATHER.get(),
                LifeModule.TANNED_LEATHER.get(), sinew, needle);
        helper.assertTrue(plain.is(LifeModule.LEATHER_APRON.get()) && tanned.is(LifeModule.LEATHER_APRON.get())
                && tanned.getMaxDamage() == TanningRules.TANNED_DURABILITY_FACTOR * plain.getMaxDamage(), "Tanned apron x3");
        helper.succeed();
    }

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

    @GameTest(template = "empty")
    public static void fibreIsSpunWovenAndPressedAndLampsBurnOil(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ServerLevel level = helper.getLevel();

        // Spindle: flax to thread, hemp to rope, wool to two threads.
        ItemStack spindle = new ItemStack(LifeModule.SPINDLE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, spindle);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(LifeModule.FLAX_FIBER.get(), 4));
        for (int i = 0; i < 6; i++) rightClick(helper, player);
        helper.assertTrue(count(player, LifeModule.THREAD.get()) == 4 && player.getOffhandItem().isEmpty()
                && spindle.getDamageValue() == 4, "Four fibres, four threads");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(LifeModule.HEMP_FIBER.get()));
        rightClick(helper, player);
        helper.assertTrue(count(player, TRTRItems.ROPE.get()) == 1, "Hemp spins to rope");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.WHITE_WOOL));
        rightClick(helper, player);
        helper.assertTrue(count(player, LifeModule.THREAD.get()) == 6, "Wool gives two threads");
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);

        // Loom: four threads, one cloth.
        helper.setBlock(POS, LifeModule.HAND_LOOM.get());
        ItemStack thread = new ItemStack(LifeModule.THREAD.get(), 6);
        player.getInventory().clearContent();
        for (int i = 0; i < 3; i++) use(helper, player, thread, POS);
        use(helper, player, ItemStack.EMPTY, POS);
        helper.assertTrue(count(player, LifeModule.CLOTH.get()) == 0, "Three threads are not a cloth");
        for (int i = 0; i < 3; i++) use(helper, player, thread, POS);
        helper.assertBlockProperty(POS, LifeBlocks.BatchBlock.FILL, 1);
        helper.assertTrue(count(player, LifeModule.CLOTH.get()) == 1 && thread.getCount() == 1,
                "Four threads, one cloth; a full loom gives up its cloth before it takes the next thread");
        player.gameMode.destroyBlock(helper.absolutePos(POS));
        helper.assertItemEntityCountIs(LifeModule.THREAD.get(), POS, 2, 1);
        ItemStack filter = crafted(helper, 2, LifeModule.CLOTH.get());
        helper.assertTrue(filter.is(LifeModule.FILTER_CLOTH.get()) && filter.getCount() == 2, "Filter cloth");
        helper.assertTrue(crafted(helper, 2, LifeModule.CLOTH.get(), TRTRItems.ROPE.get()).is(LifeModule.CLOTH_MASK.get()), "Mask");

        // Press: four measures of flax seed, one of oil.
        helper.setBlock(POS, LifeModule.OIL_PRESS.get());
        ItemStack seeds = new ItemStack(LifeModule.FLAX_SEEDS.get(), 4);
        for (int i = 0; i < 4; i++) use(helper, player, seeds, POS);
        use(helper, player, ItemStack.EMPTY, POS);
        use(helper, player, ItemStack.EMPTY, POS);
        helper.assertTrue(count(player, LifeModule.PLANT_OIL.get()) == 1 && seeds.isEmpty(), "Pressed oil, once");

        // Lamp: one measure burns a day.
        BlockPos lamp = POS.offset(1, 0, 0);
        helper.setBlock(lamp.below(), Blocks.STONE);
        helper.setBlock(lamp, LifeModule.OIL_LAMP.get());
        ItemStack oil = new ItemStack(LifeModule.PLANT_OIL.get(), 2);
        use(helper, player, oil, lamp);
        use(helper, player, oil, lamp);
        helper.assertBlockProperty(lamp, LifeBlocks.OilLampBlock.LIT, true);
        helper.assertTrue(oil.getCount() == 1 && helper.getBlockState(lamp).getLightEmission(level, helper.absolutePos(lamp)) == 13,
                "Lit with one measure");
        helper.getBlockState(lamp).tick(level, helper.absolutePos(lamp), level.random);
        helper.assertBlockProperty(lamp, LifeBlocks.OilLampBlock.LIT, false);
        use(helper, player, new ItemStack(LifeModule.TALLOW.get()), lamp);
        helper.assertBlockProperty(lamp, LifeBlocks.OilLampBlock.LIT, true);
        helper.assertTrue(crafted(helper, 2, LifeModule.TALLOW.get(), LifeModule.THREAD.get()).is(LifeModule.TALLOW_CANDLE_ITEM.get()),
                "Tallow candle");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void devicesFaceWhoeverPutsThemDown(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos absolute = helper.absolutePos(POS);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(absolute), Direction.UP, absolute, false);
        for (var block : List.of(LifeModule.BRICK_OVEN.get(), LifeModule.HAND_LOOM.get(), LifeModule.OIL_PRESS.get(),
                LifeModule.MEAT_RACK.get(), LifeModule.LEAN_TO.get())) {
            for (Direction looking : Direction.Plane.HORIZONTAL) {
                player.setYRot(looking.toYRot());
                ItemStack stack = new ItemStack(block);
                player.setItemInHand(InteractionHand.MAIN_HAND, stack);
                BlockState placed = block.getStateForPlacement(new net.minecraft.world.item.context.BlockPlaceContext(
                        helper.getLevel(), player, InteractionHand.MAIN_HAND, stack, hit));
                helper.assertTrue(placed.getValue(com.trtr.life.FacingBlock.FACING) == looking.getOpposite(),
                        block + " does not face a player looking " + looking);
                // the outline turns with it: the same volume, and never outside the block
                var bounds = placed.getShape(helper.getLevel(), absolute).bounds();
                var north = block.defaultBlockState().getShape(helper.getLevel(), absolute).bounds();
                boolean side = looking.getAxis() == Direction.Axis.X;
                helper.assertTrue(Math.abs(bounds.getXsize() - (side ? north.getZsize() : north.getXsize())) < 1e-6
                        && bounds.getYsize() == north.getYsize() && bounds.minX >= 0 && bounds.maxZ <= 1, "outline of " + block);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void theOvenAndTheTapKeepTheirSide(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ServerLevel level = helper.getLevel();
        helper.setBlock(POS, LifeModule.BRICK_OVEN.get().defaultBlockState().setValue(com.trtr.life.FacingBlock.FACING, Direction.EAST));
        use(helper, player, new ItemStack(LifeModule.FLOUR.get()), POS);
        use(helper, player, new ItemStack(TRTRItems.FIREWOOD.get()), POS);
        helper.getBlockState(POS).tick(level, helper.absolutePos(POS), level.random);
        use(helper, player, ItemStack.EMPTY, POS);
        helper.assertTrue(count(player, Items.BREAD) == 1, "Baked");
        helper.assertBlockProperty(POS, com.trtr.life.FacingBlock.FACING, Direction.EAST);

        helper.setBlock(POS, Blocks.SPRUCE_LOG);
        player.setYRot(90); // looking west: the cut is on the east side if the click was on top
        player.setShiftKeyDown(true);
        helper.assertTrue(click(helper, player, new ItemStack(TRTRItems.FLINT_KNIFE.get()), POS), "Tapped");
        player.setShiftKeyDown(false);
        helper.assertBlockProperty(POS, com.trtr.life.FacingBlock.FACING, Direction.EAST);
        helper.succeed();
    }
}
