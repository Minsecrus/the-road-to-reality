package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.block.BellowsBlock;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.lime.AnnealingOvenBlockEntity;
import com.trtr.lime.BlowpipeItem;
import com.trtr.lime.FurnaceCoreBlock;
import com.trtr.lime.GlassFurnaceBlockEntity;
import com.trtr.lime.Glassware;
import com.trtr.lime.KilnHearthBlockEntity;
import com.trtr.lime.LimeEvents;
import com.trtr.lime.LimeModule;
import com.trtr.lime.SlakingPitBlockEntity;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.multiblock.MasonryScan;
import com.trtr.multiblock.MasonryTags;
import com.trtr.multiblock.MultiblockCoreBlockEntity;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.GlassRules;
import com.trtr.process.LimeRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * M3a 接线测试（docs/013）：自由砌筑的窑、石灰、砂浆、耐火砖、玻璃。数值规则由 JUnit 覆盖。
 * 窑都是在测试里用方块现砌的：核心在 CORE，内膛在它正上方三格，四周一圈壁。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class LimeGameTests {
    private static final BlockPos CORE = new BlockPos(4, 1, 4);
    private static final BlockPos PIT = new BlockPos(1, 1, 1);
    private static final BlockPos OVEN = new BlockPos(7, 1, 7);
    private static final int HEIGHT = 3;

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "M3a-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8; // keep the hand apart from where picked-up items land
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(CORE.offset(0, 0, -3)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    private static BlockHitResult hit(GameTestHelper helper, BlockPos relative, Direction face) {
        BlockPos pos = helper.absolutePos(relative);
        return new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false);
    }

    /** Use the main-hand item (or an empty hand) on the block at the given position. */
    private static void use(GameTestHelper helper, FakePlayer player, ItemStack held, BlockPos relative) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockState state = helper.getBlockState(relative);
        BlockHitResult hit = hit(helper, relative, Direction.NORTH);
        var result = state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        if (result == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            state.useWithoutItem(helper.getLevel(), player, hit);
        }
    }

    private static ItemStack crafted(GameTestHelper helper, ItemStack... stacks) {
        List<ItemStack> slots = new ArrayList<>();
        for (ItemStack stack : stacks) slots.add(stack == null ? ItemStack.EMPTY : stack);
        while (slots.size() < 4) slots.add(ItemStack.EMPTY);
        CraftingInput input = CraftingInput.of(2, 2, slots);
        var matches = helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(recipe -> recipe.value().matches(input, helper.getLevel())).toList();
        helper.assertTrue(matches.size() == 1, "Recipe must have exactly one match, got " + matches.stream().map(r -> r.id().toString()).toList());
        return matches.getFirst().value().assemble(input, helper.getLevel().registryAccess());
    }

    private static ItemStack craftedItems(GameTestHelper helper, Item... items) {
        ItemStack[] stacks = new ItemStack[items.length];
        for (int i = 0; i < items.length; i++) stacks[i] = items[i] == null ? null : new ItemStack(items[i]);
        return crafted(helper, stacks);
    }

    /** Lay a ring of wall blocks three high around the cavity above CORE; the top stays open. */
    private static void walls(GameTestHelper helper, BlockState wall) {
        for (int y = 1; y <= HEIGHT; y++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dz != 0) helper.setBlock(CORE.offset(dx, y, dz), wall);
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static <T extends MultiblockCoreBlockEntity> T build(GameTestHelper helper, FurnaceCoreBlock core, BlockState wall) {
        helper.setBlock(CORE, core);
        walls(helper, wall);
        return (T) helper.getBlockEntity(CORE);
    }

    private static void run(FurnaceBlockEntity furnace, int seconds, boolean bellows) {
        for (int i = 0; i < seconds; i++) {
            if (bellows && i % 5 == 0) furnace.pump();
            furnace.stepSecond();
        }
    }

    private static void fuel(GameTestHelper helper, FakePlayer player, BlockPos pos, Item item, int count) {
        for (int i = 0; i < count; i++) use(helper, player, new ItemStack(item), pos);
    }

    private static String key(Component component) {
        return component.getContents() instanceof TranslatableContents contents ? contents.getKey() : "";
    }

    private static BlockState mortared(boolean refractory, boolean cured) {
        return (refractory ? LimeModule.MORTARED_REFRACTORY_BRICKS : LimeModule.MORTARED_BRICKS).get().defaultBlockState()
                .setValue(MasonryTags.CURED, cured);
    }

    private static ItemStack find(FakePlayer player, Item item) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(item)) return player.getInventory().getItem(slot);
        }
        return ItemStack.EMPTY;
    }

    @GameTest(template = "empty")
    public static void limeRecipesAreUniqueAndHandCraftable(GameTestHelper helper) {
        Item brick = Items.BRICK, stone = TRTRItems.LOOSE_STONE.get(), clay = TRTRItems.TEMPERED_CLAY.get();
        Item firebrick = LimeModule.REFRACTORY_BRICK.get(), putty = LimeModule.LIME_PUTTY.get(), ash = LimeModule.WOOD_ASH.get();
        helper.assertTrue(craftedItems(helper, brick, clay, brick, brick).is(LimeModule.KILN_HEARTH_ITEM.get()), "Kiln hearth");
        helper.assertTrue(craftedItems(helper, brick, brick, stone, stone).is(LimeModule.SLAKING_PIT_ITEM.get()), "Slaking pit");
        helper.assertTrue(craftedItems(helper, brick, brick, brick, stone).is(LimeModule.ANNEALING_OVEN_ITEM.get()), "Annealing oven");
        helper.assertTrue(craftedItems(helper, firebrick, firebrick, firebrick, TRTRItems.CRUCIBLE.get())
                .is(LimeModule.GLASS_FURNACE_ITEM.get()), "Glass furnace");
        helper.assertTrue(craftedItems(helper, firebrick, firebrick, firebrick, firebrick)
                .is(LimeModule.REFRACTORY_BRICKS_ITEM.get()), "Refractory bricks");
        ItemStack raw = craftedItems(helper, LimeModule.FIRECLAY_BALL.get(), LimeModule.GROG.get(), LimeModule.GROG.get(),
                LimeModule.FIRECLAY_BALL.get());
        helper.assertTrue(raw.is(LimeModule.RAW_REFRACTORY_BRICK.get()) && raw.getCount() == 4, "Two fireclay and two grog make four bricks");
        ItemStack mortar = craftedItems(helper, putty, Items.SAND, Items.SAND, Items.SAND);
        helper.assertTrue(mortar.is(LimeModule.LIME_MORTAR.get()) && mortar.getCount() == 4, "Putty and three sand make four mortar");
        helper.assertTrue(craftedItems(helper, LimeModule.HYDRAULIC_LIME.get(), Items.SAND, Items.SAND, Items.SAND)
                .is(LimeModule.HYDRAULIC_MORTAR.get()), "Hydraulic mortar");
        helper.assertTrue(craftedItems(helper, putty, Items.CLAY_BALL, Items.SAND, Items.SAND).is(LimeModule.TABBY_ITEM.get()), "Tabby");
        helper.assertTrue(craftedItems(helper, putty, Items.WATER_BUCKET).is(LimeModule.LIMEWASH.get()), "Limewash");
        helper.assertTrue(craftedItems(helper, ash, ash, ash, Items.WATER_BUCKET).is(LimeModule.POTASH.get()), "Potash");
        helper.assertTrue(craftedItems(helper, Items.COPPER_INGOT, null, Items.COPPER_INGOT, null).is(LimeModule.BLOWPIPE.get()), "Blowpipe");
        helper.assertTrue(craftedItems(helper, clay, clay, clay, null).is(LimeModule.RAW_CROCK.get()), "Crock blank");
        helper.assertTrue(craftedItems(helper, ash, Items.CLAY_BALL).is(LimeModule.ASH_GLAZE.get()), "Ash glaze");
        ItemStack glazed = craftedItems(helper, LimeModule.RAW_CROCK.get(), LimeModule.ASH_GLAZE.get());
        helper.assertTrue(glazed.is(LimeModule.RAW_CROCK.get()) && LimeModule.glazeOf(glazed) == LimeRules.Glaze.ASH, "Glazing a blank");
        // Batches carry their composition, and the lime-free one is a different thing.
        ItemStack batch = craftedItems(helper, Items.SAND, LimeModule.POTASH.get(), LimeModule.QUICKLIME.get());
        helper.assertTrue(batch.is(LimeModule.GLASS_BATCH.get()) && GlassRules.type(Compositions.of(batch)) == GlassRules.GlassType.POTASH_LIME,
                "Sand, potash and lime make a potash-lime batch");
        helper.assertTrue(Math.abs(Compositions.of(batch).amountOf(TRTRSubstances.SILICA) - GlassRules.BATCH_SILICA_MOL) < 1e-6, "Batch silica");
        ItemStack clear = craftedItems(helper, Items.QUARTZ, LimeModule.POTASH.get(), LimeModule.SLAKED_LIME.get());
        helper.assertTrue(GlassRules.color(GlassRules.melt(Compositions.of(clear), 1500)) == GlassRules.GlassColor.CLEAR, "Quartz batch is clear");
        ItemStack limeless = craftedItems(helper, Items.SAND, LimeModule.POTASH.get());
        helper.assertTrue(GlassRules.type(Compositions.of(limeless)) == GlassRules.GlassType.WATER_GLASS, "No lime: water glass");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void dryShaftBurnsLimeWhichIsSlakedAgedAndMadeIntoMortar(GameTestHelper helper) {
        FakePlayer player = player(helper);
        KilnHearthBlockEntity kiln = build(helper, LimeModule.KILN_HEARTH.get(), Blocks.BRICKS.defaultBlockState());
        MasonryScan scan = kiln.scan();
        helper.assertTrue(scan.valid() && scan.volume() == 3 && scan.height() == 3 && scan.openTop(), "Three-high open shaft: " + scan.failure());
        helper.assertTrue(!scan.mortared() && scan.minRatingK() == 1500, "Dry-laid red brick");
        helper.assertTrue(kiln.slots() == 9, "Three slots per cavity block");

        use(helper, player, new ItemStack(LimeModule.LIMESTONE_ITEM.get(), 4), CORE);
        helper.assertTrue(player.getMainHandItem().isEmpty(), "Limestone goes into the kiln");
        use(helper, player, new ItemStack(LimeModule.MARLY_LIMESTONE_ITEM.get(), 1), CORE);
        use(helper, player, new ItemStack(Items.TORCH), CORE);
        helper.assertBlockProperty(CORE, FurnaceCoreBlock.LIT, false);
        fuel(helper, player, CORE, Items.CHARCOAL, 3);
        use(helper, player, new ItemStack(Items.TORCH), CORE);
        helper.assertBlockProperty(CORE, FurnaceCoreBlock.LIT, true);
        run(kiln, 30, false);
        use(helper, player, ItemStack.EMPTY, CORE);
        helper.assertTrue(player.getInventory().countItem(LimeModule.QUICKLIME.get()) == 0, "Not burnt after half a minute");
        // The unburnt stone that came out goes back in.
        ItemStack early = player.getInventory().removeItemNoUpdate(0);
        use(helper, player, early, CORE);
        run(kiln, 180, false);
        helper.assertTrue(kiln.temperature() > 1170 && kiln.temperature() < 1360.5, "Dry shaft: " + kiln.temperature());
        player.getInventory().clearContent();
        use(helper, player, ItemStack.EMPTY, CORE);
        use(helper, player, ItemStack.EMPTY, CORE);
        helper.assertTrue(player.getInventory().countItem(LimeModule.QUICKLIME.get()) == 4, "Four limestone, four quicklime");
        helper.assertTrue(player.getInventory().countItem(LimeModule.HYDRAULIC_LIME.get()) == 1, "Marl burns to hydraulic lime");
        helper.assertTrue(kiln.isEmpty(), "Everything came out exactly once");

        // Slaking: water first, then lime; one bucket is enough for three pieces.
        helper.setBlock(PIT, LimeModule.SLAKING_PIT.get());
        SlakingPitBlockEntity pit = helper.getBlockEntity(PIT);
        use(helper, player, new ItemStack(LimeModule.QUICKLIME.get(), 4), PIT);
        helper.assertTrue(player.getMainHandItem().getCount() == 4 && pit.putty() == 0, "A dry pit does not slake");
        use(helper, player, new ItemStack(Items.WATER_BUCKET), PIT);
        helper.assertTrue(player.getMainHandItem().is(Items.BUCKET), "The bucket comes back empty");
        ItemStack lime = new ItemStack(LimeModule.QUICKLIME.get(), 4);
        for (int i = 0; i < 4; i++) use(helper, player, lime, PIT);
        helper.assertTrue(lime.getCount() == 1 && pit.putty() == 3, "One bucket slakes three pieces, putty " + pit.putty());
        long now = helper.getLevel().getGameTime();
        player.getInventory().clearContent();
        use(helper, player, ItemStack.EMPTY, PIT);
        helper.assertTrue(pit.putty() == 3 && !pit.aged(now), "Unaged putty stays in the pit");
        helper.assertTrue(pit.aged(now + LimeRules.AGEING_TICKS) && !pit.aged(now + LimeRules.AGEING_TICKS - 1), "Five minutes of ageing");
        ItemStack putty = pit.take(now + LimeRules.AGEING_TICKS);
        helper.assertTrue(putty.is(LimeModule.LIME_PUTTY.get()) && putty.getCount() == 3 && pit.putty() == 0, "Aged putty, taken once");
        use(helper, player, new ItemStack(LimeModule.QUICKLIME.get()), PIT);
        helper.assertTrue(pit.putty() == 0, "The water is used up");
        use(helper, player, new ItemStack(Items.WATER_BUCKET), PIT);
        use(helper, player, new ItemStack(LimeModule.QUICKLIME.get()), PIT);
        helper.assertTrue(pit.take(now).is(LimeModule.FRESH_LIME_PUTTY.get()), "Taken early it is fresh putty");

        // Mortar: pointing a brick turns it into mortared brick, which counts once it has set.
        ItemStack mortar = crafted(helper, new ItemStack(LimeModule.LIME_PUTTY.get()), new ItemStack(Items.SAND),
                new ItemStack(Items.SAND), new ItemStack(Items.SAND));
        BlockPos wall = CORE.offset(1, 1, 0);
        player.setItemInHand(InteractionHand.MAIN_HAND, mortar);
        mortar.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit(helper, wall, Direction.EAST)));
        helper.assertBlockPresent(LimeModule.MORTARED_BRICKS.get(), wall);
        helper.assertBlockProperty(wall, MasonryTags.CURED, false);
        helper.assertTrue(mortar.getCount() == 3, "One mortar per block");
        helper.assertTrue(!kiln.scan().mortared(), "One pointed block does not make a mortared kiln");
        double dry = kiln.params().targetK(FurnaceFuel.CHARCOAL, false);
        walls(helper, mortared(false, false));
        helper.assertTrue(!kiln.scan().mortared(), "Wet mortar does not count yet");
        walls(helper, mortared(false, true));
        helper.assertTrue(kiln.scan().valid() && kiln.scan().mortared(), "Set mortar counts; the scan follows block changes");
        helper.assertTrue(dry == 1360 && kiln.params().targetK(FurnaceFuel.CHARCOAL, false) == 1420, "Mortar restores the full draught");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void brokenShaftReportsWhyAndRecoversWhenRepaired(GameTestHelper helper) {
        FakePlayer player = player(helper);
        KilnHearthBlockEntity kiln = build(helper, LimeModule.KILN_HEARTH.get(), Blocks.BRICKS.defaultBlockState());
        BlockPos gap = CORE.offset(1, 1, 0);
        helper.setBlock(gap, Blocks.AIR);
        helper.assertTrue(kiln.scan().failure() == MasonryScan.Failure.NOT_ENCLOSED, "A gap at the foot: " + kiln.scan().failure());
        helper.assertTrue(key(kiln.status()).equals("message.trtr.masonry.not_enclosed"), "Status names the reason: " + key(kiln.status()));
        helper.assertTrue(kiln.slots() == 0, "No cavity, no room");
        use(helper, player, new ItemStack(LimeModule.LIMESTONE_ITEM.get(), 2), CORE);
        helper.assertTrue(player.getMainHandItem().getCount() == 2, "Nothing goes into an open shaft");
        fuel(helper, player, CORE, Items.CHARCOAL, 1);
        use(helper, player, new ItemStack(Items.TORCH), CORE);
        helper.assertBlockProperty(CORE, FurnaceCoreBlock.LIT, false);

        helper.setBlock(gap, Blocks.DIRT);
        helper.assertTrue(kiln.scan().failure() == MasonryScan.Failure.WALL_NOT_RATED, "Dirt is not a furnace wall");
        helper.assertTrue(kiln.scan().failureAt().equals(pos(helper.absolutePos(gap))), "The offending block is reported");
        helper.assertTrue(key(kiln.status()).equals("message.trtr.masonry.wall_not_rated"), "Status: " + key(kiln.status()));

        helper.setBlock(gap, Blocks.BRICKS);
        helper.assertTrue(kiln.scan().valid(), "Repaired");
        use(helper, player, new ItemStack(Items.TORCH), CORE);
        helper.assertBlockProperty(CORE, FurnaceCoreBlock.LIT, true);
        run(kiln, 20, false);
        // Knock a hole in a burning kiln: it goes out and cools, and the charge falls out, none lost and none doubled.
        use(helper, player, new ItemStack(LimeModule.LIMESTONE_ITEM.get(), 2), CORE);
        helper.setBlock(CORE.offset(0, 1, 1), Blocks.AIR);
        double before = kiln.temperature();
        run(kiln, 5, false);
        helper.assertBlockProperty(CORE, FurnaceCoreBlock.LIT, false);
        helper.assertTrue(kiln.temperature() < before, "An open kiln cools");
        helper.assertTrue(kiln.isEmpty(), "Nothing stays in a kiln with no cavity");
        helper.assertItemEntityCountIs(LimeModule.LIMESTONE_ITEM.get(), CORE, 2, 2);
        helper.succeed();
    }

    private static MasonryScan.Pos pos(BlockPos pos) {
        return new MasonryScan.Pos(pos.getX(), pos.getY(), pos.getZ());
    }

    @GameTest(template = "empty")
    public static void refractoryBrickNeedsBellowsAndWearsARedBrickKiln(GameTestHelper helper) {
        FakePlayer player = player(helper);
        KilnHearthBlockEntity kiln = build(helper, LimeModule.KILN_HEARTH.get(), mortared(false, true));
        helper.assertTrue(kiln.scan().valid() && kiln.scan().mortared(), "Mortared shaft");
        ItemStack ashGlazed = new ItemStack(LimeModule.RAW_CROCK.get());
        ashGlazed.set(LimeModule.GLAZE.get(), "ash");
        ItemStack leadGlazed = new ItemStack(LimeModule.RAW_CROCK.get());
        leadGlazed.set(LimeModule.GLAZE.get(), "lead");
        ItemStack saltGlazed = new ItemStack(LimeModule.RAW_CROCK.get());
        saltGlazed.set(LimeModule.GLAZE.get(), "salt");
        use(helper, player, new ItemStack(LimeModule.FIRECLAY_BALL.get(), 2), CORE);
        use(helper, player, new ItemStack(LimeModule.RAW_REFRACTORY_BRICK.get(), 4), CORE);
        use(helper, player, ashGlazed, CORE);
        use(helper, player, leadGlazed, CORE);
        use(helper, player, saltGlazed, CORE);
        use(helper, player, new ItemStack(LimeModule.RAW_CROCK.get()), CORE);
        helper.assertTrue(player.getMainHandItem().isEmpty(), "Six kinds of ware fit in nine slots");
        fuel(helper, player, CORE, Items.CHARCOAL, 8);
        use(helper, player, new ItemStack(Items.TORCH), CORE);

        // Natural draught: 1420 K. Chamotte and the lead glaze are done; nothing that needs 1500 K is.
        run(kiln, 200, false);
        helper.assertTrue(kiln.temperature() > 1400 && kiln.temperature() < 1420.5, "Natural draught: " + kiln.temperature());
        helper.assertTrue(kiln.furnace().liningWear() == 0, "Within the red brick's rating");
        player.getInventory().clearContent();
        use(helper, player, ItemStack.EMPTY, CORE);
        use(helper, player, ItemStack.EMPTY, CORE);
        helper.assertTrue(player.getInventory().countItem(LimeModule.CHAMOTTE.get()) == 2, "Fireclay fired to chamotte");
        ItemStack crock = find(player, LimeModule.CROCK.get());
        helper.assertTrue(crock.getCount() == 1 && LimeModule.glazeOf(crock) == LimeRules.Glaze.LEAD, "Only the lead glaze matures in a low fire");
        helper.assertTrue(player.getInventory().countItem(LimeModule.REFRACTORY_BRICK.get()) == 0, "No refractory brick yet");

        // Hammer in one hand, chamotte in the other: grog.
        ItemStack hammer = new ItemStack(TRTRItems.STONE_HAMMER.get());
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND, hammer);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(LimeModule.CHAMOTTE.get(), 2));
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND));
        helper.assertTrue(player.getInventory().countItem(LimeModule.GROG.get()) == 1 && player.getOffhandItem().getCount() == 1
                && hammer.getDamageValue() == 1, "One chamotte crushed to one grog for one point of wear");
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);

        // Bellows against the hearth: the generic furnace takes the blast.
        BlockPos bellows = CORE.offset(0, 0, -1);
        helper.setBlock(bellows, TRTRBlocks.BELLOWS.get().defaultBlockState().setValue(BellowsBlock.FACING, Direction.SOUTH));
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND,
                helper.absolutePos(bellows), hit(helper, bellows, Direction.UP)));
        helper.assertTrue(kiln.furnace().blastSeconds() == 5, "One pump, five seconds of blast");
        run(kiln, 45, true);
        helper.assertTrue(kiln.temperature() > 1500, "Charcoal and bellows: " + kiln.temperature());
        helper.assertTrue(kiln.furnace().liningWear() > 0 && kiln.furnace().liningLeft(kiln.params()) > 0,
                "Firing refractory in red brick shortens the kiln's life: " + kiln.furnace().liningWear());
        player.getInventory().clearContent();
        for (int i = 0; i < 4; i++) use(helper, player, ItemStack.EMPTY, CORE);
        helper.assertTrue(player.getInventory().countItem(LimeModule.REFRACTORY_BRICK.get()) == 4, "Four refractory bricks");
        int crocks = 0, glazed = 0;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (stack.is(LimeModule.CROCK.get())) {
                crocks += stack.getCount();
                if (LimeModule.glazeOf(stack) != null) glazed += stack.getCount();
            }
        }
        helper.assertTrue(crocks == 3 && glazed == 2, "Ash- and salt-glazed and plain stoneware: " + crocks + "/" + glazed);
        helper.assertTrue(kiln.isEmpty(), "Nothing left, nothing duplicated");

        // Run it on until the lining is spent: the weakest wall block bursts and the charge spills.
        use(helper, player, new ItemStack(LimeModule.RAW_REFRACTORY_BRICK.get(), 2), CORE);
        for (int round = 0; round < 12 && kiln.scan().valid(); round++) {
            fuel(helper, player, CORE, Items.CHARCOAL, 4);
            use(helper, player, new ItemStack(Items.TORCH), CORE);
            run(kiln, 90, true);
        }
        helper.assertTrue(!kiln.scan().valid(), "The overdriven kiln gives way");
        helper.assertTrue(kiln.isEmpty(), "The charge spilled");
        helper.assertItemEntityCountIs(LimeModule.REFRACTORY_BRICK.get(), CORE, 2, 2);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void firewoodLeavesAshInTheHearth(GameTestHelper helper) {
        FakePlayer player = player(helper);
        KilnHearthBlockEntity kiln = build(helper, LimeModule.KILN_HEARTH.get(), Blocks.BRICKS.defaultBlockState());
        fuel(helper, player, CORE, TRTRItems.FIREWOOD.get(), 9);
        use(helper, player, new ItemStack(Items.TORCH), CORE);
        run(kiln, 7 * 40, false);
        helper.assertTrue(kiln.ash() == 0, "Seven pieces burnt: no ash yet");
        run(kiln, 40, false);
        helper.assertTrue(kiln.ash() == 1, "Eight pieces of firewood leave one ash");
        player.getInventory().clearContent();
        use(helper, player, ItemStack.EMPTY, CORE);
        use(helper, player, ItemStack.EMPTY, CORE);
        helper.assertTrue(player.getInventory().countItem(LimeModule.WOOD_ASH.get()) == 1 && kiln.ash() == 0, "Ash is taken once");
        helper.destroyBlock(CORE);
        helper.assertItemEntityNotPresent(LimeModule.WOOD_ASH.get(), CORE, 2);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void glassIsMeltedGatheredBlownAndAnnealed(GameTestHelper helper) {
        FakePlayer player = player(helper);
        GlassFurnaceBlockEntity furnace = build(helper, LimeModule.GLASS_FURNACE.get(), mortared(true, true));
        helper.assertTrue(furnace.scan().valid() && furnace.scan().minRatingK() == 1850, "Refractory chamber");
        ItemStack batch = Compositions.with(LimeModule.GLASS_BATCH.get(), GlassRules.potashBatch(false));
        batch.setCount(3);
        for (int i = 0; i < 3; i++) use(helper, player, batch, CORE);
        helper.assertTrue(batch.isEmpty(), "Three batches charged");
        use(helper, player, new ItemStack(Items.COPPER_INGOT), CORE);
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "Copper is not glass");
        fuel(helper, player, CORE, Items.CHARCOAL, 6);
        use(helper, player, new ItemStack(Items.TORCH), CORE);

        ItemStack pipe = new ItemStack(LimeModule.BLOWPIPE.get());
        run(furnace, 200, false);
        helper.assertTrue(GlassRules.reacted(furnace.glass()) && !furnace.ready(), "Reacted but too cold to work at " + furnace.temperature());
        use(helper, player, pipe, CORE);
        helper.assertTrue(!BlowpipeItem.hasGather(pipe), "Nothing to gather yet");
        run(furnace, 120, true);
        helper.assertTrue(furnace.temperature() > 1500 && furnace.ready(), "Bellows bring it to working heat: " + furnace.temperature());
        helper.assertTrue(furnace.furnace().liningWear() == 0, "Refractory brick takes it");
        helper.assertTrue(key(furnace.status()).equals("message.trtr.glass_furnace_status"), "Status: " + key(furnace.status()));

        double before = furnace.glass().totalMoles();
        use(helper, player, pipe, CORE);
        helper.assertTrue(BlowpipeItem.hasGather(pipe), "Gathered");
        double gathered = pipe.get(LimeModule.GATHER.get()).toMixture().totalMoles();
        helper.assertTrue(Math.abs(before - furnace.glass().totalMoles() - gathered) < 1e-2 && Math.abs(gathered - GlassRules.GATHER_MOL) < 1e-2
                && Math.abs(before - 3 * GlassRules.melt(GlassRules.potashBatch(false), 1500).totalMoles()) < 1e-6,
                "The gather is exactly what left the pot: " + gathered);
        use(helper, player, pipe, CORE);
        helper.assertTrue(Math.abs(before - furnace.glass().totalMoles() - gathered) < 1e-2, "A loaded pipe does not gather again");

        // Hold and release: 25 ticks gives even walls.
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND, pipe);
        pipe.releaseUsing(helper.getLevel(), player, BlowpipeItem.MAX_USE_TICKS - 25);
        ItemStack bottle = find(player, Items.GLASS_BOTTLE);
        helper.assertTrue(bottle.getCount() == 1 && Glassware.unannealed(bottle) && Glassware.wall(bottle) == GlassRules.Wall.EVEN,
                "A bottle, even-walled, not yet annealed");
        helper.assertTrue(GlassRules.color(Glassware.glassOf(bottle)) == GlassRules.GlassColor.GREEN
                && GlassRules.type(Glassware.glassOf(bottle)) == GlassRules.GlassType.POTASH_LIME, "Green forest glass");
        helper.assertTrue(!BlowpipeItem.hasGather(pipe), "The gather is used up");
        pipe.releaseUsing(helper.getLevel(), player, BlowpipeItem.MAX_USE_TICKS - 25);
        helper.assertTrue(player.getInventory().countItem(Items.GLASS_BOTTLE) == 1, "No glass, no second bottle");

        // A cylinder, blown too long, for window glass.
        BlowpipeItem.setShape(pipe, Glassware.Shape.CYLINDER);
        use(helper, player, pipe, CORE);
        pipe.releaseUsing(helper.getLevel(), player, BlowpipeItem.MAX_USE_TICKS - 60);
        ItemStack cylinder = find(player, LimeModule.GLASS_CYLINDER.get());
        helper.assertTrue(cylinder.getCount() == 1 && Glassware.wall(cylinder) == GlassRules.Wall.THIN, "Thin-walled cylinder");
        use(helper, player, pipe, CORE);
        helper.assertTrue(BlowpipeItem.hasGather(pipe) && furnace.glass().totalMoles() < 1e-2, "Three batches, three gathers, pot empty");
        pipe.remove(LimeModule.GATHER.get());

        // Unannealed glass may shatter in the pack; annealed glass does not.
        ItemStack spare = bottle.copy();
        player.getInventory().add(spare);
        helper.assertTrue(!LimeEvents.checkGlass(player, 0.5, false), "A lucky roll");
        helper.assertTrue(LimeEvents.checkGlass(player, 0.0, false) && player.getInventory().countItem(Items.GLASS_BOTTLE) == 1, "An unlucky one");

        helper.setBlock(OVEN, LimeModule.ANNEALING_OVEN.get());
        AnnealingOvenBlockEntity oven = helper.getBlockEntity(OVEN);
        use(helper, player, find(player, Items.GLASS_BOTTLE), OVEN);
        use(helper, player, find(player, LimeModule.GLASS_CYLINDER.get()), OVEN);
        helper.assertTrue(!oven.accepts(new ItemStack(Items.GLASS_BOTTLE)), "Only unannealed ware goes in");
        player.getInventory().clearContent();
        fuel(helper, player, OVEN, TRTRItems.FIREWOOD.get(), 4);
        use(helper, player, new ItemStack(Items.TORCH), OVEN);
        run(oven, 40, false);
        helper.assertTrue(oven.temperature() < GlassRules.ANNEAL_K + 100.5, "The oven never gets hotter than 900 K");
        run(oven, 100, false);
        player.getInventory().clearContent();
        use(helper, player, ItemStack.EMPTY, OVEN);
        use(helper, player, ItemStack.EMPTY, OVEN);
        ItemStack annealed = find(player, Items.GLASS_BOTTLE);
        helper.assertTrue(annealed.getCount() == 1 && !Glassware.unannealed(annealed), "Annealed bottle");
        helper.assertTrue(player.getInventory().countItem(Items.GREEN_STAINED_GLASS_PANE) == Glassware.PANES_PER_CYLINDER,
                "The cylinder flattens into four green panes");
        helper.assertTrue(!LimeEvents.checkGlass(player, 0.0, false), "Annealed glass is safe");

        // Water glass looks fine until it gets wet.
        ItemStack soluble = Glassware.blown(Glassware.Shape.FLASK, GlassRules.melt(GlassRules.limelessBatch(), 1500), GlassRules.Wall.EVEN);
        soluble.remove(LimeModule.UNANNEALED.get());
        player.getInventory().add(soluble);
        helper.assertTrue(!LimeEvents.checkGlass(player, 0.5, false) && LimeEvents.checkGlass(player, 0.5, true)
                && player.getInventory().countItem(LimeModule.GLASS_FLASK.get()) == 0, "Water glass dissolves in the rain");
        helper.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void quicklimeDroppedInWaterSlakes(GameTestHelper helper) {
        BlockPos pool = new BlockPos(4, 2, 4);
        helper.setBlock(pool.below(), Blocks.STONE);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            helper.setBlock(pool.relative(side), Blocks.STONE);
        }
        helper.setBlock(pool, Blocks.WATER);
        var dry = helper.spawnItem(LimeModule.QUICKLIME.get(), new Vec3(1.5, 2.2, 1.5));
        dry.getItem().setCount(2);
        var wet = helper.spawnItem(LimeModule.QUICKLIME.get(), Vec3.atCenterOf(pool));
        wet.getItem().setCount(3);
        helper.succeedWhen(() -> {
            helper.assertTrue(wet.getItem().is(LimeModule.SLAKED_LIME.get()) && wet.getItem().getCount() == 3, "Wet quicklime slakes, piece for piece");
            helper.assertTrue(dry.getItem().is(LimeModule.QUICKLIME.get()) && dry.getItem().getCount() == 2, "Dry quicklime keeps");
        });
    }
}
