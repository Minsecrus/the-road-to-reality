package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import com.mojang.authlib.GameProfile;
import com.trtr.block.BellowsBlock;
import com.trtr.block.CrucibleFurnaceBlock;
import com.trtr.block.KilnBlock;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.block.entity.ThermalBlockEntity;
import com.trtr.bronze.BronzeInteractions;
import com.trtr.bronze.BronzeModule;
import com.trtr.bronze.JarItem;
import com.trtr.chem.BronzeSubstances;
import com.trtr.chem.CopperAlloy;
import com.trtr.chem.Heat;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.mining.RockHardness;
import com.trtr.process.BronzeSmelting;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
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

/** M2c 青铜模块的接线测试（docs/012 第六节）。数值规则由 JUnit 覆盖。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class BronzeGameTests {
    private static final BlockPos POS = new BlockPos(3, 2, 3);

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "bronze-test"));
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

    /** Right-click with the main-hand item the way the game does: the event first, the item itself if nobody took it. */
    private static boolean rightClick(GameTestHelper helper, FakePlayer player) {
        var event = new PlayerInteractEvent.RightClickItem(player, InteractionHand.MAIN_HAND);
        NeoForge.EVENT_BUS.post(event);
        if (!event.isCanceled()) {
            ItemStack held = player.getMainHandItem();
            var result = held.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
            player.setItemInHand(InteractionHand.MAIN_HAND, result.getObject());
        }
        player.getCooldowns().removeCooldown(player.getMainHandItem().getItem());
        return event.isCanceled();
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

    private static void run(com.trtr.multiblock.FurnaceBlockEntity entity, int seconds) {
        for (int i = 0; i < seconds; i++) entity.stepSecond();
    }

    private static void run(ThermalBlockEntity entity, int seconds) {
        for (int i = 0; i < seconds; i++) entity.stepSecond();
    }

    private static ItemStack find(FakePlayer player, Item item) {
        return player.getInventory().items.stream().filter(stack -> stack.is(item)).findFirst().orElse(ItemStack.EMPTY);
    }

    private static Mixture bronze(double mol, double tinPercent) {
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, mol * (100 - tinPercent) / 100)
                .plus(TRTRSubstances.TIN, mol * tinPercent / 100);
    }

    @GameTest(template = "empty")
    public static void sievePansPlacerTinOnlyOverAGravelBed(GameTestHelper helper) {
        FakePlayer player = player(helper);
        helper.setBlock(POS.below(), Blocks.STONE);
        helper.setBlock(POS, Blocks.WATER);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(helper.absolutePos(POS)));
        ItemStack sieve = new ItemStack(TRTRItems.SIEVE.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, sieve);
        for (int i = 0; i < 40; i++) {
            helper.assertTrue(!rightClick(helper, player), "A stone bed is none of this module's business");
        }
        helper.assertTrue(sieve.getDamageValue() == 0 && player.getInventory().countItem(BronzeModule.TIN_CONCENTRATE.get()) == 0,
                "Nothing happens over a stone bed");

        helper.setBlock(POS.below(), Blocks.GRAVEL);
        helper.assertTrue(BronzeInteractions.overPlacerBed(helper.getLevel(), helper.absolutePos(POS)), "Gravel bed below the water");
        // Placer tin comes down from a lode (geology decides what the river sand holds): one is registered upstream of here.
        BlockPos site = helper.absolutePos(POS);
        com.trtr.geology.GeologyWorld.of(helper.getLevel()).field().addForced(com.trtr.process.geo.DepositInstance.create(
                com.trtr.geology.DepositLoader.type("trtr:greisen_tin"), 9, site.getX() - 60, 80, site.getZ()));
        int tries = 0;
        int wear = 0;
        while (player.getInventory().countItem(BronzeModule.TIN_CONCENTRATE.get()) == 0 && tries < 2000) {
            if (player.getMainHandItem().isEmpty()) {
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TRTRItems.SIEVE.get()));
            }
            int before = player.getMainHandItem().getDamageValue();
            helper.assertTrue(rightClick(helper, player), "Panning over gravel is handled here");
            ItemStack after = player.getMainHandItem();
            wear += after.isEmpty() ? 1 : after.getDamageValue() - before;
            tries++;
        }
        helper.assertTrue(player.getInventory().countItem(BronzeModule.TIN_CONCENTRATE.get()) == 1,
                "Below a tin lode, tin must turn up well within 2000 tries");
        helper.assertTrue(wear == tries, "Every try costs one durability: " + wear + " of " + tries);
        Mixture tin = Compositions.of(find(player, BronzeModule.TIN_CONCENTRATE.get()));
        helper.assertTrue(Math.abs(tin.amountOf(BronzeSubstances.CASSITERITE) - BronzeSmelting.TIN_CONCENTRATE_MOL) < 1e-9, "Placer tin is cassiterite");

        // Washing crushed ore still belongs to the sieve itself, gravel bed or not.
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TRTRItems.SIEVE.get()));
        player.setItemInHand(InteractionHand.OFF_HAND, Compositions.with(TRTRItems.CRUSHED_ORE.get(), BronzeSmelting.tennantiteOre()));
        helper.assertTrue(!rightClick(helper, player), "Crushed ore in the other hand means washing");
        ItemStack concentrate = find(player, TRTRItems.ORE_CONCENTRATE.get());
        helper.assertTrue(!concentrate.isEmpty() && BronzeSmelting.isArsenical(Compositions.of(concentrate)), "Tennantite is heavy and stays");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void tinSmeltsAndAlloysWithCopperIntoBronzeTools(GameTestHelper helper) {
        FakePlayer player = player(helper);
        helper.setBlock(POS, TRTRBlocks.CRUCIBLE_FURNACE.get());
        helper.setBlock(POS.south(), TRTRBlocks.BELLOWS.get().defaultBlockState().setValue(BellowsBlock.FACING, Direction.NORTH));
        CrucibleFurnaceBlockEntity furnace = (CrucibleFurnaceBlockEntity) helper.getBlockEntity(POS);

        // ---- tin: two parts of placer tin, two pieces of charcoal, an unblown charcoal fire
        for (int i = 0; i < 8; i++) use(helper, player, new ItemStack(Items.CHARCOAL), Direction.EAST);
        use(helper, player, ItemStack.EMPTY, Direction.UP);
        use(helper, player, new ItemStack(BronzeModule.TIN_CONCENTRATE.get(), 2), Direction.UP);
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "One piece per use");
        use(helper, player, player.getMainHandItem(), Direction.UP);
        helper.assertTrue(Math.abs(furnace.crucible().contents().amountOf(BronzeSubstances.CASSITERITE) - 10) < 1e-9, "Placer tin is chargeable");
        for (int i = 0; i < 2; i++) use(helper, player, new ItemStack(Items.CHARCOAL), Direction.UP);
        use(helper, player, ItemStack.EMPTY, Direction.UP);
        use(helper, player, new ItemStack(Items.TORCH), Direction.EAST);
        helper.assertBlockProperty(POS, CrucibleFurnaceBlock.LIT, true);
        run(furnace, 25);
        helper.assertTrue(furnace.temperature() < 1200 && !furnace.crucible().contents().contains(TRTRSubstances.TIN),
                "No tin below 1200 K, at " + furnace.temperature());
        run(furnace, 60);
        helper.assertTrue(Math.abs(furnace.crucible().metal().amountOf(TRTRSubstances.TIN) - 10) < 1e-6,
                "Charcoal heat alone reduces cassiterite: " + furnace.crucible().contents().asMap());
        helper.assertTrue(furnace.crucible().molten(furnace.temperature()), "Tin is liquid long before copper would be");
        use(helper, player, ItemStack.EMPTY, Direction.UP);
        player.getInventory().clearContent();
        use(helper, player, new ItemStack(TRTRItems.CastShape.INGOT.mold()), Direction.UP);
        helper.assertTrue(player.getInventory().countItem(BronzeModule.TIN_INGOT.get()) == 1, "An ingot mold casts a tin ingot");
        helper.assertTrue(furnace.crucible().isEmpty(), "Ten moles in, one ingot out");

        // ---- bronze: nine copper ingots and that tin ingot, still without the bellows
        for (int i = 0; i < 9; i++) use(helper, player, new ItemStack(Items.COPPER_INGOT), Direction.UP);
        helper.assertTrue(!furnace.crucible().molten(furnace.temperature()), "Plain copper does not melt in an unblown fire");
        use(helper, player, find(player, BronzeModule.TIN_INGOT.get()).copy(), Direction.UP);
        helper.assertTrue(Math.abs(furnace.crucible().contents().totalMoles() - 100) < 1e-9, "A tin ingot is ten moles");
        use(helper, player, ItemStack.EMPTY, Direction.UP);
        run(furnace, 30);
        helper.assertTrue(furnace.temperature() < MaterialProperties.COPPER_MELT_K && furnace.crucible().molten(furnace.temperature()),
                "Ten percent tin lowers the liquidus below the charcoal fire: " + furnace.temperature());
        use(helper, player, ItemStack.EMPTY, Direction.UP);
        player.getInventory().clearContent();
        use(helper, player, new ItemStack(TRTRItems.CastShape.AXE.mold()), Direction.UP);
        use(helper, player, new ItemStack(TRTRItems.CastShape.INGOT.mold()), Direction.UP);
        ItemStack head = find(player, TRTRItems.CastShape.AXE.head());
        ItemStack ingot = find(player, BronzeModule.BRONZE_INGOT.get());
        helper.assertTrue(!head.isEmpty() && !ingot.isEmpty(), "Bronze casts a tool head and a bronze ingot");
        helper.assertTrue(player.getInventory().countItem(TRTRItems.CRUDE_COPPER.get()) == 0, "and not crude copper");
        helper.assertTrue(Math.abs(CopperAlloy.tin(Compositions.of(head)) - 10) < 1e-6 && Math.abs(Compositions.of(head).totalMoles() - 30) < 1e-6,
                "The head keeps the melt's composition");
        helper.assertTrue(Math.abs(CopperAlloy.tin(Compositions.of(ingot)) - 10) < 1e-6, "So does the ingot");
        helper.assertTrue(head.getHoverName().equals(Component.translatable("item.trtr.bronze_axe_head")), "The head is named bronze");
        helper.assertTrue(Math.abs(furnace.crucible().contents().totalMoles() - 60) < 1e-6, "Sixty moles stay in the crucible");
        use(helper, player, ingot.copy(), Direction.UP);
        helper.assertTrue(Math.abs(furnace.crucible().contents().totalMoles() - 70) < 1e-6
                && Math.abs(CopperAlloy.tin(furnace.crucible().metal()) - 10) < 1e-6, "A bronze ingot goes back in unchanged");

        // ---- cold-work to the limit, assemble, and read the tool
        ItemStack hammer = new ItemStack(TRTRItems.STONE_HAMMER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, hammer);
        player.setItemInHand(InteractionHand.OFF_HAND, head.copy());
        for (int i = 0; i < 5; i++) {
            helper.assertTrue(!rightClick(helper, player), "Tool bronze works like copper: the hammer's own rule");
        }
        ItemStack worked = player.getOffhandItem().copy();
        helper.assertTrue(Compositions.workHardening(worked) == 5, "Five blows for ten percent tin");
        ItemStack axe = crafted(helper, worked, null, new ItemStack(TRTRItems.ROPE.get()), new ItemStack(Items.STICK));
        helper.assertTrue(axe.is(TRTRItems.COPPER_AXE.get()), "Bronze is not a separate item");
        helper.assertTrue(axe.getHoverName().equals(Component.translatable("item.trtr.bronze_axe")), "but it is called a bronze axe");
        helper.assertTrue(axe.getMaxDamage() == 320, "Bronze family durability: " + axe.getMaxDamage());
        helper.assertTrue(Math.abs(RockHardness.ofTool(axe) - 5.5) < 1e-9, "Fully worked tool bronze: " + RockHardness.ofTool(axe));
        double speed = 5.0 * MaterialProperties.copperSpeedFactor(Compositions.of(axe), 5) * RockHardness.speedFactor(axe);
        helper.assertTrue(Math.abs(speed - 5.5) < 1e-4, "Bronze family speed: " + speed);

        // Pure copper is untouched by the alloy rules.
        ItemStack copper = crafted(helper, Compositions.with(TRTRItems.CastShape.AXE.head(), Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 30)),
                null, new ItemStack(TRTRItems.ROPE.get()), new ItemStack(Items.STICK));
        helper.assertTrue(copper.getMaxDamage() == 180 && copper.get(DataComponents.ITEM_NAME) == null
                && Math.abs(RockHardness.speedFactor(copper) - 1.0) < 1e-6 && Math.abs(RockHardness.ofTool(copper) - 3.0) < 1e-9,
                "A copper axe stays a copper axe");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void highTinBronzeCracksEarlyUnderTheHammer(GameTestHelper helper) {
        FakePlayer player = player(helper);
        ItemStack hammer = new ItemStack(TRTRItems.STONE_HAMMER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, hammer);
        player.setItemInHand(InteractionHand.OFF_HAND, Compositions.with(TRTRItems.CastShape.KNIFE.head(), bronze(10, 15)));
        helper.assertTrue(rightClick(helper, player) && rightClick(helper, player), "High-tin bronze follows the alloy limit");
        ItemStack worked = player.getOffhandItem().copy();
        helper.assertTrue(TRTRItems.CastShape.ofHead(worked) != null && Compositions.workHardening(worked) == 2, "Two blows are fine at 15% tin");
        ItemStack knife = crafted(helper, worked, null, new ItemStack(TRTRItems.ROPE.get()), new ItemStack(Items.STICK));
        helper.assertTrue(Math.abs(RockHardness.ofTool(knife) - 5.2) < 1e-9, "High-tin bronze tops out at 5.2: " + RockHardness.ofTool(knife));
        helper.assertTrue(knife.getMaxDamage() == 205, "320 x 0.8 toughness x 0.8 for a knife: " + knife.getMaxDamage());
        helper.assertTrue(rightClick(helper, player), "The third blow is also ours");
        helper.assertTrue(player.getOffhandItem().is(TRTRItems.CRUDE_COPPER.get()), "and it cracks the head");
        helper.assertTrue(Math.abs(Compositions.of(player.getOffhandItem()).totalMoles() - 10) < 1e-6, "No metal is lost");
        helper.assertTrue(hammer.getDamageValue() == 3, "Each blow wears the hammer: " + hammer.getDamageValue());

        player.setItemInHand(InteractionHand.OFF_HAND, Compositions.with(TRTRItems.CastShape.KNIFE.head(), bronze(10, 22)));
        rightClick(helper, player);
        helper.assertTrue(player.getOffhandItem().is(TRTRItems.CRUDE_COPPER.get()), "Bell metal cannot be worked at all");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void tennantiteOreIsMinedCrushedAndRoastedWithPoisonousFumes(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockState ore = BronzeModule.TENNANTITE_ORE.get().defaultBlockState();
        helper.setBlock(POS, ore);
        helper.assertTrue(RockHardness.of(ore, helper.getLevel(), helper.absolutePos(POS)) == BronzeModule.H_TENNANTITE, "Ore hardness");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TRTRItems.CRUDE_STONE_PICKAXE.get()));
        player.gameMode.destroyBlock(helper.absolutePos(POS));
        var drops = helper.getEntities(net.minecraft.world.entity.EntityType.ITEM, POS, 2.0);
        helper.assertTrue(drops.size() == 1 && drops.getFirst().getItem().is(BronzeModule.TENNANTITE_CHUNK.get()), "One chunk drops");
        ItemStack chunk = drops.getFirst().getItem().copy();
        drops.getFirst().discard();

        ItemStack hammer = new ItemStack(TRTRItems.STONE_HAMMER.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, hammer);
        player.setItemInHand(InteractionHand.OFF_HAND, chunk);
        helper.assertTrue(rightClick(helper, player), "The hammer crushes tennantite");
        ItemStack crushed = find(player, TRTRItems.CRUSHED_ORE.get());
        helper.assertTrue(!crushed.isEmpty() && player.getOffhandItem().isEmpty() && hammer.getDamageValue() == 1, "One chunk, one durability");
        helper.assertTrue(Math.abs(Compositions.of(crushed).amountOf(BronzeSubstances.TENNANTITE) - 0.5) < 1e-9, "Crushing keeps the composition");

        helper.setBlock(POS, TRTRBlocks.KILN.get());
        KilnBlockEntity kiln = (KilnBlockEntity) helper.getBlockEntity(POS);
        helper.assertTrue(kiln.insert(crushed.copy()) == 1, "Arsenical ore goes in the kiln");
        kiln.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
        kiln.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
        helper.assertTrue(!BronzeInteractions.applyFumes(player), "A cold kiln is harmless");
        kiln.ignite();
        helper.assertBlockProperty(POS, KilnBlock.LIT, true);
        run(kiln, 20);
        helper.assertTrue(kiln.temperature() >= 900 && BronzeSmelting.isArsenical(Compositions.of(kiln.getItem(0))), "Hot, still roasting");
        helper.assertTrue(BronzeInteractions.fuming(kiln), "A roasting kiln without a chimney fumes");
        Vec3 far = Vec3.atCenterOf(helper.absolutePos(POS.offset(0, 0, BronzeSmelting.FUME_RADIUS + 1)));
        player.setPos(far.x, far.y, far.z);
        helper.assertTrue(!BronzeInteractions.applyFumes(player) && !player.hasEffect(MobEffects.POISON), "Five blocks away is safe");
        Vec3 near = Vec3.atCenterOf(helper.absolutePos(POS.offset(0, 0, BronzeSmelting.FUME_RADIUS)));
        player.setPos(near.x, near.y, near.z);
        for (int i = 1; i <= 3; i++) helper.setBlock(POS.above(i), Blocks.BRICKS);
        helper.assertTrue(!BronzeInteractions.applyFumes(player) && !player.hasEffect(MobEffects.POISON), "A three-block chimney carries the fumes away");
        helper.setBlock(POS.above(3), Blocks.AIR);
        helper.assertTrue(BronzeInteractions.applyFumes(player) && player.hasEffect(MobEffects.POISON), "Two blocks of chimney are not enough");
        player.removeEffect(MobEffects.POISON);
        NeoForge.EVENT_BUS.post(new net.neoforged.neoforge.event.tick.PlayerTickEvent.Post(player));
        helper.assertTrue(player.hasEffect(MobEffects.POISON), "The player tick applies it (tickCount 0)");
        player.removeEffect(MobEffects.POISON);

        run(kiln, 40);
        Mixture roasted = Compositions.of(kiln.getItem(0));
        helper.assertTrue(!BronzeSmelting.isArsenical(roasted) && !roasted.contains(TRTRSubstances.CHALCOCITE), "Roasted through");
        helper.assertTrue(Math.abs(roasted.amountOf(BronzeSubstances.COPPER_ARSENATE) - 0.125) < 1e-3
                && Math.abs(roasted.amountOf(TRTRSubstances.COPPER_OXIDE) - 7.625) < 1e-3, "One eighth of the arsenic stays: " + roasted.asMap());
        helper.assertTrue(KilnRecipes.finished(kiln.getItem(0)) && !BronzeInteractions.fuming(kiln), "A finished charge no longer fumes");
        helper.assertTrue(!BronzeInteractions.applyFumes(player), "and the air is clear again");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void jarIsFiredFilledAndPouredWithoutPlacingWater(GameTestHelper helper) {
        FakePlayer player = player(helper);
        Item clay = TRTRItems.TEMPERED_CLAY.get();
        ItemStack raw = crafted(helper, new ItemStack(clay), null, new ItemStack(clay), new ItemStack(clay));
        helper.assertTrue(raw.is(BronzeModule.RAW_JAR.get()) && raw.getCount() == 1, "Three tempered clay make a jar blank");

        helper.setBlock(POS, TRTRBlocks.KILN.get());
        KilnBlockEntity kiln = (KilnBlockEntity) helper.getBlockEntity(POS);
        use(helper, player, new ItemStack(BronzeModule.RAW_JAR.get(), 2), Direction.NORTH);
        helper.assertTrue(player.getMainHandItem().isEmpty(), "Jar blanks go in the kiln");
        for (int i = 0; i < 4; i++) kiln.addFuel(com.trtr.process.FurnaceFuel.FIREWOOD);
        kiln.ignite();
        run(kiln, 20);
        helper.assertTrue(kiln.getItem(0).is(BronzeModule.RAW_JAR.get()), "Not yet hot enough for long enough");
        run(kiln, 80);
        helper.assertTrue(kiln.getItem(0).is(BronzeModule.JAR.get()) && kiln.getItem(0).getCount() == 2, "A firewood kiln fires jars");
        player.getInventory().clearContent();
        use(helper, player, ItemStack.EMPTY, Direction.NORTH);
        helper.assertTrue(player.getInventory().countItem(BronzeModule.JAR.get()) == 2 && kiln.isEmpty(), "Two blanks in, two jars out");

        // ---- fill one of a stack of two
        helper.setBlock(POS, Blocks.WATER);
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(BronzeModule.JAR.get(), 2));
        player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(helper.absolutePos(POS)));
        rightClick(helper, player);
        ItemStack empty = player.getMainHandItem();
        ItemStack full = player.getInventory().items.stream().filter(stack -> JarItem.water(stack) > 0).findFirst().orElse(ItemStack.EMPTY);
        helper.assertTrue(empty.is(BronzeModule.JAR.get()) && empty.getCount() == 1 && JarItem.water(empty) == 0, "One jar stays empty");
        helper.assertTrue(JarItem.water(full) == JarItem.CAPACITY_MB && full.getCount() == 1 && full.getMaxStackSize() == 1,
                "The other holds a quarter bucket and does not stack");
        helper.assertBlockPresent(Blocks.WATER, POS);

        // ---- pour it over a burning block
        AtomicReference<BlockPos> poured = new AtomicReference<>();
        JarItem.registerPourListener((level, pos, amount) -> {
            if (amount == JarItem.CAPACITY_MB) poured.set(pos.immutable());
        });
        helper.setBlock(POS, Blocks.NETHERRACK);
        helper.setBlock(POS.above(), Blocks.FIRE);
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND, full.copy());
        rightClick(helper, player);
        ItemStack emptied = player.getMainHandItem();
        helper.assertTrue(emptied.is(BronzeModule.JAR.get()) && JarItem.water(emptied) == 0 && emptied.getMaxStackSize() == 16,
                "Pouring empties the jar, which stacks again");
        helper.assertTrue(ItemStack.isSameItemSameComponents(emptied, new ItemStack(BronzeModule.JAR.get())),
                "An emptied jar is indistinguishable from a new one");
        helper.assertTrue(helper.absolutePos(POS).equals(poured.get()), "Listeners hear which block got wet: " + poured.get());
        helper.assertBlockPresent(Blocks.AIR, POS.above());
        helper.assertBlockPresent(Blocks.NETHERRACK, POS);
        rightClick(helper, player);
        helper.assertTrue(JarItem.water(player.getMainHandItem()) == 0, "An empty jar pours nothing");

        // The public entry point other modules call: same effect, no jar needed.
        helper.setBlock(POS.above(), Blocks.FIRE);
        poured.set(null);
        JarItem.pourWater(helper.getLevel(), helper.absolutePos(POS), JarItem.CAPACITY_MB);
        helper.assertBlockPresent(Blocks.AIR, POS.above());
        helper.assertTrue(helper.absolutePos(POS).equals(poured.get()), "pourWater notifies listeners");
        helper.succeed();
    }
}
