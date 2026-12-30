package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.trtr.block.CharcoalHeapBlock;
import com.trtr.block.CrucibleFurnaceBlock;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.block.KilnBlock;
import com.trtr.block.MalachiteOreBlock;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.mining.RockHardness;
import com.trtr.process.CharcoalHeap;
import com.trtr.process.OreDressing;
import com.trtr.process.Ores;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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

/** M2 接线测试（docs/012）。数值规则由 JUnit 覆盖，这里验证方块、物品与规则的连接。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class M2GameTests {
    private static final BlockPos POS = new BlockPos(3, 2, 3);

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "M2-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8; // keep the hand apart from where picked-up items land
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(POS.offset(0, 0, 2)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    private static BlockHitResult hit(GameTestHelper helper, Direction face) {
        BlockPos pos = helper.absolutePos(POS);
        return new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false);
    }

    /** Use the main-hand item (or an empty hand) on the given face of the block at POS. */
    private static void use(GameTestHelper helper, FakePlayer player, ItemStack held, Direction face) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockState state = helper.getBlockState(POS);
        var result = state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit(helper, face));
        if (result == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            state.useWithoutItem(helper.getLevel(), player, hit(helper, face));
        }
    }

    private static ItemStack crafted(GameTestHelper helper, ItemStack... stacks) {
        List<ItemStack> slots = new ArrayList<>();
        for (ItemStack stack : stacks) slots.add(stack == null ? ItemStack.EMPTY : stack);
        CraftingInput input = CraftingInput.of(2, 2, slots);
        var matches = helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(recipe -> recipe.value().matches(input, helper.getLevel())).toList();
        helper.assertTrue(matches.size() == 1, "Recipe must have exactly one match, got " + matches.stream().map(r -> r.id().toString()).toList());
        return matches.getFirst().value().assemble(input, helper.getLevel().registryAccess());
    }

    private static ItemStack of(Item item) {
        return item == null ? null : new ItemStack(item);
    }

    private static Mixture pureCopper(double mol) {
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, mol);
    }

    @GameTest(template = "empty")
    public static void axeSplitsDebarkedLogsIntoFirewood(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ItemStack axe = new ItemStack(TRTRItems.FLINT_AXE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, axe);
        helper.setBlock(POS, Blocks.STRIPPED_OAK_LOG);
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(player, InteractionHand.MAIN_HAND,
                helper.absolutePos(POS), hit(helper, Direction.UP)));
        helper.assertBlockPresent(Blocks.AIR, POS);
        helper.assertItemEntityCountIs(TRTRItems.FIREWOOD.get(), POS, 2, 4);
        helper.assertTrue(axe.getDamageValue() == 1, "Splitting costs one durability");
        helper.succeed();
    }

    private static int burnHeap(GameTestHelper helper, boolean roofed) {
        for (Direction side : Direction.values()) {
            helper.setBlock(POS.relative(side), side == Direction.UP && !roofed ? Blocks.AIR : Blocks.DIRT);
        }
        helper.setBlock(POS, TRTRBlocks.FIREWOOD_STACK.get());
        BlockPos pos = helper.absolutePos(POS);
        FirewoodStackBlock.ignite(helper.getLevel(), pos, helper.getBlockState(POS));
        for (int step = 0; step < CharcoalHeap.STEPS; step++) {
            helper.getBlockState(POS).tick(helper.getLevel(), pos, helper.getLevel().random);
        }
        BlockState done = helper.getBlockState(POS);
        return done.is(TRTRBlocks.CHARCOAL_HEAP.get()) ? done.getValue(CharcoalHeapBlock.COUNT) : 0;
    }

    @GameTest(template = "empty")
    public static void sealedHeapBurnsToThreeCharcoalAndAnOpenFaceCostsTwo(GameTestHelper helper) {
        helper.assertTrue(burnHeap(helper, true) == 3, "A sealed heap must give three pieces");
        FakePlayer player = player(helper);
        player.gameMode.destroyBlock(helper.absolutePos(POS));
        helper.assertItemEntityCountIs(Items.CHARCOAL, POS, 2, 3);
        helper.assertTrue(burnHeap(helper, false) == 1, "One open face must leave a single piece");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void torchLightsStackAndFireSpreadsToNeighbours(GameTestHelper helper) {
        FakePlayer player = player(helper);
        helper.setBlock(POS, TRTRBlocks.FIREWOOD_STACK.get());
        helper.setBlock(POS.east(), TRTRBlocks.FIREWOOD_STACK.get());
        use(helper, player, new ItemStack(Items.TORCH), Direction.UP);
        helper.assertBlockProperty(POS, FirewoodStackBlock.LIT, true);
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "The torch is not consumed");
        helper.getBlockState(POS).tick(helper.getLevel(), helper.absolutePos(POS), helper.getLevel().random);
        helper.assertBlockProperty(POS.east(), FirewoodStackBlock.LIT, true);
        player.gameMode.destroyBlock(helper.absolutePos(POS));
        helper.assertItemEntityNotPresent(TRTRItems.FIREWOOD.get(), POS, 2);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void hammerCrushesAndSieveWashesOnlyAtWater(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ItemStack hammer = new ItemStack(TRTRItems.STONE_HAMMER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, hammer);
        player.setItemInHand(InteractionHand.OFF_HAND, MalachiteOreBlock.chunk(Ores.Grade.RICH));
        hammer.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        ItemStack crushed = player.getInventory().items.stream().filter(s -> s.is(TRTRItems.CRUSHED_ORE.get())).findFirst().orElse(ItemStack.EMPTY);
        helper.assertTrue(!crushed.isEmpty(), "Crushing must produce crushed ore");
        helper.assertTrue(Math.abs(Compositions.of(crushed).amountOf(TRTRSubstances.MALACHITE) - 7) < 1e-6, "Crushing keeps the grade");
        helper.assertTrue(hammer.getDamageValue() == 1 && player.getOffhandItem().isEmpty(), "One chunk, one durability");

        player.getInventory().clearContent();
        ItemStack sieve = new ItemStack(TRTRItems.SIEVE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, sieve);
        player.setItemInHand(InteractionHand.OFF_HAND, crushed.copy());
        helper.setBlock(POS, Blocks.STONE);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(helper.absolutePos(POS)));
        sieve.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.getInventory().countItem(TRTRItems.ORE_CONCENTRATE.get()) == 0, "No washing without water");
        helper.setBlock(POS, Blocks.WATER);
        sieve.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        ItemStack concentrate = player.getInventory().items.stream().filter(s -> s.is(TRTRItems.ORE_CONCENTRATE.get())).findFirst().orElse(ItemStack.EMPTY);
        helper.assertTrue(!concentrate.isEmpty(), "Washing at water must produce concentrate");
        Mixture washed = Compositions.of(concentrate);
        helper.assertTrue(Math.abs(washed.amountOf(TRTRSubstances.MALACHITE) - 7 * OreDressing.HEAVY_KEPT) < 1e-3
                && Math.abs(washed.amountOf(TRTRSubstances.SILICA) - 8 * OreDressing.LIGHT_KEPT) < 1e-3, "Density separation");
        helper.assertTrue(sieve.getDamageValue() == 1, "Only the successful wash costs durability");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void patternsPressMoldsWithoutBeingConsumed(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ItemStack blanks = new ItemStack(TRTRItems.MOLD_BLANK.get(), 3);
        player.setItemInHand(InteractionHand.MAIN_HAND, blanks);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(TRTRItems.FLINT_AXE.get()));
        blanks.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.BRICK));
        blanks.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.getInventory().countItem(TRTRItems.CastShape.AXE.rawMold()) == 1, "Axe pattern");
        helper.assertTrue(player.getInventory().countItem(TRTRItems.CastShape.INGOT.rawMold()) == 1, "Brick presses an ingot mold");
        helper.assertTrue(blanks.getCount() == 1 && player.getOffhandItem().is(Items.BRICK), "Blank consumed, pattern kept");
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.STICK));
        blanks.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(blanks.getCount() == 1, "A stick is not a pattern");
        helper.succeed();
    }

    private static KilnBlockEntity kiln(GameTestHelper helper) {
        helper.setBlock(POS, TRTRBlocks.KILN.get());
        return (KilnBlockEntity) helper.getBlockEntity(POS);
    }

    private static void run(net.minecraft.world.level.block.entity.BlockEntity entity, int seconds) {
        for (int i = 0; i < seconds; i++) {
            ((com.trtr.multiblock.FurnaceBlockEntity) entity).stepSecond();
        }
    }

    @GameTest(template = "empty")
    public static void charcoalKilnFiresBricksMoldsAndCrucibles(GameTestHelper helper) {
        FakePlayer player = player(helper);
        KilnBlockEntity kiln = kiln(helper);
        use(helper, player, new ItemStack(Items.CLAY_BALL, 20), Direction.NORTH);
        helper.assertTrue(player.getMainHandItem().isEmpty(), "Twenty clay balls spread over two slots");
        use(helper, player, new ItemStack(TRTRItems.RAW_CRUCIBLE.get()), Direction.NORTH);
        use(helper, player, new ItemStack(TRTRItems.CastShape.AXE.rawMold()), Direction.NORTH);
        use(helper, player, new ItemStack(Items.TORCH), Direction.NORTH);
        helper.assertBlockProperty(POS, KilnBlock.LIT, false);
        use(helper, player, new ItemStack(Items.CHARCOAL, 2), Direction.NORTH);
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "One piece of fuel per use");
        use(helper, player, new ItemStack(Items.CHARCOAL), Direction.NORTH);
        use(helper, player, new ItemStack(Items.TORCH), Direction.NORTH);
        helper.assertBlockProperty(POS, KilnBlock.LIT, true);
        run(kiln, 220); // burnt out and cooled: bricks pulled from a glowing kiln crack
        player.getInventory().clearContent();
        for (int i = 0; i < 4; i++) use(helper, player, ItemStack.EMPTY, Direction.NORTH);
        helper.assertTrue(player.getInventory().countItem(Items.BRICK) == 20, "Bricks: " + player.getInventory().countItem(Items.BRICK));
        helper.assertTrue(player.getInventory().countItem(TRTRItems.CRUCIBLE.get()) == 1, "Crucible fired");
        helper.assertTrue(player.getInventory().countItem(TRTRItems.CastShape.AXE.mold()) == 1, "Mold fired");
        helper.assertTrue(kiln.isEmpty(), "Everything was taken out exactly once");
        run(kiln, 120);
        helper.assertBlockProperty(POS, KilnBlock.LIT, false);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void firewoodKilnNeedsAChimneyForCrucibles(GameTestHelper helper) {
        KilnBlockEntity kiln = kiln(helper);
        kiln.insert(new ItemStack(TRTRItems.RAW_CRUCIBLE.get()));
        kiln.insert(new ItemStack(Items.CLAY_BALL));
        for (int i = 0; i < 12; i++) kiln.addFuel(com.trtr.process.FurnaceFuel.FIREWOOD);
        helper.assertTrue(kiln.ignite(), "Fuelled kiln must light");
        run(kiln, 200);
        helper.assertTrue(kiln.getItem(0).is(TRTRItems.RAW_CRUCIBLE.get()), "Bare firewood kiln is too cool for a crucible");
        helper.assertTrue(kiln.getItem(1).is(Items.BRICK), "but it fires brick");
        for (int i = 1; i <= 3; i++) helper.setBlock(POS.above(i), Blocks.BRICKS);
        helper.assertTrue(kiln.chimneyHeight() == 3, "Three brick blocks form the chimney");
        run(kiln, 150);
        helper.assertTrue(kiln.getItem(0).is(TRTRItems.CRUCIBLE.get()), "With the chimney the crucible fires");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void kilnRoastsOreAnnealsHeadsAndDropsContents(GameTestHelper helper) {
        FakePlayer player = player(helper);
        KilnBlockEntity kiln = kiln(helper);
        kiln.insert(Compositions.with(TRTRItems.CRUSHED_ORE.get(), Ores.chalcocite()));
        ItemStack head = Compositions.with(TRTRItems.CastShape.AXE.head(), pureCopper(30));
        head.set(TRTRComponents.WORK_HARDENING.get(), 3);
        kiln.insert(head);
        kiln.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
        kiln.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
        kiln.ignite();
        run(kiln, 100);
        Mixture roasted = Compositions.of(kiln.getItem(0));
        helper.assertTrue(!roasted.contains(TRTRSubstances.CHALCOCITE) && Math.abs(roasted.amountOf(TRTRSubstances.COPPER_OXIDE) - 8) < 1e-3,
                "Roasting must turn sulfide into oxide");
        helper.assertTrue(Compositions.workHardening(kiln.getItem(1)) == 0, "Annealing clears work hardening");
        helper.assertTrue(KilnRecipes.finished(kiln.getItem(0)), "Roasted ore is finished");
        player.gameMode.destroyBlock(helper.absolutePos(POS));
        helper.assertItemEntityPresent(TRTRItems.CRUSHED_ORE.get(), POS, 2);
        helper.assertItemEntityPresent(TRTRItems.CastShape.AXE.head(), POS, 2);
        helper.assertItemEntityPresent(TRTRItems.KILN.get(), POS, 2);
        helper.succeed();
    }

    private static ItemStack concentrate() {
        return Compositions.with(TRTRItems.ORE_CONCENTRATE.get(), OreDressing.wash(Ores.malachite(Ores.Grade.MEDIUM)));
    }

    /** Pump the bellows every few seconds, as a player would. */
    private static void blow(GameTestHelper helper, FakePlayer player, CrucibleFurnaceBlockEntity furnace, int seconds) {
        BlockState bellows = helper.getBlockState(POS.south());
        BlockPos pos = helper.absolutePos(POS.south());
        for (int i = 0; i < seconds; i++) {
            if (i % 4 == 0) {
                bellows.useWithoutItem(helper.getLevel(), player, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
            }
            furnace.stepSecond();
        }
    }

    @GameTest(template = "empty")
    public static void smeltingCastingAndRefiningCopper(GameTestHelper helper) {
        FakePlayer player = player(helper);
        helper.setBlock(POS, TRTRBlocks.CRUCIBLE_FURNACE.get());
        helper.setBlock(POS.south(), TRTRBlocks.BELLOWS.get().defaultBlockState()
                .setValue(com.trtr.block.BellowsBlock.FACING, Direction.NORTH));
        CrucibleFurnaceBlockEntity furnace = (CrucibleFurnaceBlockEntity) helper.getBlockEntity(POS);

        for (int i = 0; i < 4; i++) use(helper, player, new ItemStack(Items.CHARCOAL), Direction.EAST);
        helper.assertTrue(furnace.fuelCount() == 4 && furnace.crucible().isEmpty(), "Charcoal through the side is fuel");
        use(helper, player, concentrate(), Direction.UP);
        helper.assertTrue(furnace.crucible().isEmpty(), "A closed lid takes no charge");
        use(helper, player, ItemStack.EMPTY, Direction.UP);
        helper.assertBlockProperty(POS, CrucibleFurnaceBlock.OPEN, true);
        for (int i = 0; i < 4; i++) use(helper, player, concentrate(), Direction.UP);
        for (int i = 0; i < 2; i++) use(helper, player, new ItemStack(Items.CHARCOAL), Direction.UP);
        helper.assertTrue(furnace.fuelCount() == 4 && Math.abs(furnace.crucible().carbon() - 20) < 1e-6,
                "Charcoal through the mouth is reductant");
        use(helper, player, ItemStack.EMPTY, Direction.UP);
        use(helper, player, new ItemStack(Items.TORCH), Direction.EAST);
        helper.assertBlockProperty(POS, CrucibleFurnaceBlock.LIT, true);

        run(furnace, 120);
        helper.assertTrue(!furnace.crucible().molten(furnace.temperature()), "Charcoal without blast must not melt copper");
        blow(helper, player, furnace, 45);
        helper.assertTrue(furnace.crucible().molten(furnace.temperature()), "Blast must melt it, at " + furnace.temperature());
        helper.assertTrue(Math.abs(furnace.crucible().metal().amountOf(TRTRSubstances.COPPER) - 38) < 1e-3, "All copper reduced");

        ItemStack axeMold = new ItemStack(TRTRItems.CastShape.AXE.mold());
        use(helper, player, axeMold, Direction.UP);
        helper.assertTrue(player.getInventory().countItem(TRTRItems.CastShape.AXE.head()) == 0, "Cannot cast through a closed lid");
        use(helper, player, ItemStack.EMPTY, Direction.UP);
        player.getInventory().clearContent();
        use(helper, player, new ItemStack(TRTRItems.CastShape.KNIFE.mold()), Direction.UP);
        ItemStack knifeMold = player.getMainHandItem();
        ItemStack head = player.getInventory().items.stream().filter(s -> s.is(TRTRItems.CastShape.KNIFE.head())).findFirst().orElse(ItemStack.EMPTY);
        helper.assertTrue(!head.isEmpty() && knifeMold.getDamageValue() == 1, "Casting gives a head and wears the mold");
        helper.assertTrue(Math.abs(Compositions.of(head).totalMoles() - 10) < 1e-3, "A knife head holds ten moles");
        double iron = MaterialProperties.atomPercent(Compositions.of(head), Element.FE);
        helper.assertTrue(iron > 2.0, "Two pieces of charcoal over-reduce: iron " + iron);

        use(helper, player, new ItemStack(TRTRItems.CastShape.INGOT.mold()), Direction.UP);
        helper.assertTrue(player.getInventory().countItem(TRTRItems.CRUDE_COPPER.get()) == 1, "Iron-bearing melt casts crude copper");
        blow(helper, player, furnace, 4);
        use(helper, player, new ItemStack(TRTRItems.CastShape.INGOT.mold()), Direction.UP);
        helper.assertTrue(player.getInventory().countItem(Items.COPPER_INGOT) == 1, "After blowing, the same melt casts clean ingots");

        use(helper, player, axeMold, Direction.UP);
        helper.assertTrue(player.getInventory().countItem(TRTRItems.CastShape.AXE.head()) == 0 && axeMold.getDamageValue() == 0,
                "Too little melt for an axe: nothing cast, mold untouched");
        use(helper, player, new ItemStack(TRTRItems.FLINT_SHOVEL.get()), Direction.UP);
        helper.assertTrue(player.getInventory().countItem(TRTRItems.SLAG.get()) == 1, "A shovel skims the slag");
        helper.assertTrue(furnace.crucible().slag().isEmpty(), "Slag is gone from the crucible");

        double left = furnace.crucible().contents().totalMoles();
        player.gameMode.destroyBlock(helper.absolutePos(POS));
        helper.assertTrue(left > 1, "Metal remained in the crucible");
        helper.assertItemEntityPresent(TRTRItems.SLAG.get(), POS, 2);
        helper.assertItemEntityPresent(TRTRItems.CRUCIBLE_FURNACE.get(), POS, 2);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void coldWorkingHardensThenCracks(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ItemStack hammer = new ItemStack(TRTRItems.STONE_HAMMER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, hammer);
        player.setItemInHand(InteractionHand.OFF_HAND, Compositions.with(TRTRItems.CastShape.AXE.head(), pureCopper(30)));
        for (int i = 0; i < 5; i++) {
            hammer.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
            player.getCooldowns().removeCooldown(hammer.getItem());
        }
        ItemStack worked = player.getOffhandItem().copy();
        helper.assertTrue(Compositions.workHardening(worked) == 5, "Five blows reach the limit for pure copper");
        hammer.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        helper.assertTrue(player.getOffhandItem().is(TRTRItems.CRUDE_COPPER.get()), "The sixth blow cracks it");
        helper.assertTrue(Math.abs(Compositions.of(player.getOffhandItem()).totalMoles() - 30) < 1e-3, "No metal is lost");
        helper.assertTrue(hammer.getDamageValue() == 6, "Each blow wears the hammer");

        ItemStack axe = crafted(helper, worked, null, new ItemStack(TRTRItems.ROPE.get()), new ItemStack(Items.STICK));
        helper.assertTrue(axe.is(TRTRItems.COPPER_AXE.get()), "Head, cord and stick assemble an axe");
        helper.assertTrue(axe.getMaxDamage() == 180 && Compositions.workHardening(axe) == 5, "Durability and hardening carry over");
        helper.assertTrue(Math.abs(RockHardness.ofTool(axe) - 4.0) < 1e-9, "Fully worked copper has hardness 4");
        ItemStack soft = crafted(helper, Compositions.with(TRTRItems.CastShape.KNIFE.head(),
                pureCopper(9.6).plus(TRTRSubstances.IRON, 0.4)), null, new ItemStack(TRTRItems.ROPE.get()), new ItemStack(Items.STICK));
        helper.assertTrue(soft.is(TRTRItems.COPPER_KNIFE.get()) && soft.getMaxDamage() == 109, "Iron-rich knife: " + soft.getMaxDamage());
        helper.assertTrue(soft.get(DataComponents.MAX_DAMAGE) != null, "Durability is written on the stack");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void wornCopperToolsGoBackIntoTheCrucible(GameTestHelper helper) {
        FakePlayer player = player(helper);
        helper.setBlock(POS, TRTRBlocks.CRUCIBLE_FURNACE.get().defaultBlockState().setValue(CrucibleFurnaceBlock.OPEN, true));
        CrucibleFurnaceBlockEntity furnace = (CrucibleFurnaceBlockEntity) helper.getBlockEntity(POS);
        ItemStack axe = crafted(helper, Compositions.with(TRTRItems.CastShape.AXE.head(), pureCopper(30)), null,
                new ItemStack(TRTRItems.ROPE.get()), new ItemStack(Items.STICK));
        axe.setDamageValue(90);
        use(helper, player, axe, Direction.UP);
        helper.assertTrue(Math.abs(furnace.crucible().contents().amountOf(TRTRSubstances.COPPER) - 27) < 1e-3,
                "Half-worn axe returns ninety percent: " + furnace.crucible().contents().amountOf(TRTRSubstances.COPPER));
        helper.assertTrue(player.getInventory().countItem(Items.STICK) == 1 && player.getMainHandItem().isEmpty(), "The handle comes back");
        use(helper, player, new ItemStack(Items.COPPER_INGOT), Direction.UP);
        helper.assertTrue(Math.abs(furnace.crucible().contents().amountOf(TRTRSubstances.COPPER) - 37) < 1e-3, "An ingot is ten moles");
        use(helper, player, new ItemStack(TRTRItems.FIREWOOD.get()), Direction.UP);
        helper.assertTrue(furnace.fuelCount() == 0 && player.getMainHandItem().getCount() == 1, "Firewood does not go in the mouth");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void malachiteOreDropsItsGradeAndCrudeToolsMineIt(GameTestHelper helper) {
        FakePlayer player = player(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TRTRItems.CRUDE_STONE_PICKAXE.get()));
        BlockState rich = TRTRBlocks.MALACHITE_ORE.get().defaultBlockState().setValue(MalachiteOreBlock.GRADE, MalachiteOreBlock.Grade.RICH);
        helper.setBlock(POS, rich);
        helper.assertTrue(RockHardness.of(rich, helper.getLevel(), helper.absolutePos(POS)) == RockHardness.H_MALACHITE, "Malachite is soft");
        player.gameMode.destroyBlock(helper.absolutePos(POS));
        var drops = helper.getEntities(net.minecraft.world.entity.EntityType.ITEM, POS, 2.0);
        helper.assertTrue(drops.size() == 1 && drops.getFirst().getItem().is(TRTRItems.MALACHITE_CHUNK.get()), "One chunk drops");
        helper.assertTrue(Math.abs(Compositions.of(drops.getFirst().getItem()).amountOf(TRTRSubstances.MALACHITE) - 7) < 1e-6, "Rich grade");
        helper.assertTrue(player.getMainHandItem().getDamageValue() == 1, "No hardness penalty on soft ore");
        helper.setBlock(POS.below(), Blocks.DIRT);
        helper.setBlock(POS, TRTRBlocks.MALACHITE_FLOAT.get());
        helper.setBlock(POS.below(), Blocks.AIR);
        helper.assertBlockPresent(Blocks.AIR, POS);
        helper.succeed();
    }

    /** 迁到通用炉窑模型以前的存档：炉温、燃料、烧着的那份、木柴灰、装的东西和进度原样读回来，并接着烧。 */
    @GameTest(template = "empty")
    public static void furnacesFromBeforeTheSharedModelLoad(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        helper.setBlock(POS, TRTRBlocks.KILN.get().defaultBlockState().setValue(KilnBlock.LIT, true));
        KilnBlockEntity kiln = (KilnBlockEntity) helper.getBlockEntity(POS);
        net.minecraft.nbt.CompoundTag old = oldFurnace(1100, 3, 2, "FIREWOOD", 25, 15);
        net.minecraft.world.ContainerHelper.saveAllItems(old, net.minecraft.core.NonNullList.of(ItemStack.EMPTY,
                new ItemStack(Items.CLAY_BALL, 7), ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY), registries);
        old.putIntArray("soak", new int[] {29, 0, 0, 0});
        kiln.loadWithComponents(old, registries);
        helper.assertTrue(kiln.isLit() && kiln.temperature() == 1100 && kiln.fuelCount() == 5 && kiln.furnace().burnLeft() == 25
                && kiln.ash() == 1, "The fire, the fuel and the ash are as they were");
        kiln.loadWithComponents(kiln.saveWithoutMetadata(registries), registries); // and once more in the new form
        run(kiln, 1);
        helper.assertTrue(kiln.getItem(0).is(Items.BRICK) && kiln.getItem(0).getCount() == 7, "One more second finishes the soak");
        helper.assertTrue(kiln.takeAsh().getCount() == 1 && kiln.furnace().burnLeft() == 24, "The same piece of firewood burns on");

        BlockPos cruciblePos = POS.east();
        helper.setBlock(cruciblePos, TRTRBlocks.CRUCIBLE_FURNACE.get().defaultBlockState().setValue(CrucibleFurnaceBlock.LIT, true));
        CrucibleFurnaceBlockEntity furnace = (CrucibleFurnaceBlockEntity) helper.getBlockEntity(cruciblePos);
        old = oldFurnace(1500, 0, 6, "CHARCOAL", 80, 0);
        old.put("crucible", com.trtr.component.MixtureNbt.write(pureCopper(30)));
        old.putInt("blast", 7);
        old.putInt("heats", 12);
        old.putBoolean("hot", true);
        furnace.loadWithComponents(old, registries);
        furnace.loadWithComponents(furnace.saveWithoutMetadata(registries), registries);
        helper.assertTrue(furnace.isLit() && furnace.temperature() == 1500 && furnace.fuelCount() == 6 && furnace.blastSeconds() == 7
                && furnace.heatsLeft() == 8, "The blast and the wear of the crucible are as they were");
        run(furnace, 1);
        helper.assertTrue(furnace.temperature() > 1500 && furnace.canCast(TRTRItems.CastShape.INGOT)
                && Math.abs(furnace.crucible().contents().totalMoles() - 30) < 1e-9, "The copper is still molten and all there");

        BlockPos hearthPos = POS.west();
        helper.setBlock(hearthPos, com.trtr.forge.ForgeModule.FORGE_HEARTH.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT, true));
        var hearth = (com.trtr.forge.ForgeHearthBlockEntity) helper.getBlockEntity(hearthPos);
        old = oldFurnace(1550, 0, 4, "CHARCOAL", 60, 0);
        old.putInt("blast", 9);
        old.putInt("hard_blast", 4);
        hearth.loadWithComponents(old, registries);
        run(hearth, 1);
        helper.assertTrue(hearth.isLit() && hearth.blowingHard() && hearth.blastSeconds() == 8 && hearth.fuelCount() == 4
                && Math.abs(hearth.temperature() - 1562) < 1e-6, "The hard blast goes on heating the hearth towards 1750 K");
        helper.succeed();
    }

    private static net.minecraft.nbt.CompoundTag oldFurnace(double temperature, int firewood, int charcoal, String burning,
            int burnLeft, int woodBurnt) {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.putDouble("temperature", temperature);
        tag.putInt("firewood", firewood);
        tag.putInt("charcoal", charcoal);
        tag.putString("burning", burning);
        tag.putInt("burn_left", burnLeft);
        tag.putInt("wood_burnt", woodBurnt);
        return tag;
    }
}
