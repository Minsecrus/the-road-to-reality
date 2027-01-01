package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.component.Compositions;
import com.trtr.geology.GeoOres;
import com.trtr.handwork.HandworkBlockEntity;
import com.trtr.handwork.HandworkModule;
import com.trtr.handwork.RestingSieveBlock;
import com.trtr.item.SieveItem;
import com.trtr.life.LifeGaps;
import com.trtr.process.Ores;
import com.trtr.process.geo.OreType;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 手工活（docs/056）：同一批料双手做和在工位上做，产物、磨损、工夫一样；做到一半存盘、换人也一样；打掉了料不丢。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class HandworkGameTests {
    private static final BlockPos ROCK = new BlockPos(1, 1, 1), POOL = new BlockPos(3, 2, 3), BEAM = new BlockPos(6, 1, 1);

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "handwork-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8; // keep the hand apart from where products land
        Vec3 stand = helper.absoluteVec(new Vec3(3.5, 3, 5.5));
        player.setPos(stand.x, stand.y, stand.z);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, helper.absoluteVec(new Vec3(3.5, 2.85, 3.5)));
        return player;
    }

    /** Wait out the cooldown of a tool; how long that took. */
    private static int rest(Player player, ItemStack tool) {
        int ticks = 0;
        for (; player.getCooldowns().isOnCooldown(tool.getItem()); ticks++) player.getCooldowns().tick();
        return ticks;
    }

    /** Both hands full, held down until the material is gone. Returns the ticks it took. */
    private static int byHand(GameTestHelper helper, Player player, ItemStack tool, ItemStack material) {
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        player.setItemInHand(InteractionHand.OFF_HAND, material);
        int ticks = 0;
        for (int click = 0; !player.getOffhandItem().isEmpty(); click++) {
            helper.assertTrue(click < 64, "The held material goes down: " + player.getOffhandItem());
            ((FakePlayer) player).gameMode.useItem((FakePlayer) player, helper.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
            ticks += rest(player, tool);
        }
        return ticks;
    }

    private static void click(GameTestHelper helper, FakePlayer player, BlockPos pos, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos at = helper.absolutePos(pos);
        player.gameMode.useItemOn(player, helper.getLevel(), held, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atBottomCenterOf(at.above()), Direction.UP, at, false));
    }

    private static HandworkBlockEntity bench(GameTestHelper helper, BlockPos pos) {
        return (HandworkBlockEntity) helper.getBlockEntity(pos);
    }

    /** The chunk goes to disk and comes back. */
    private static void reload(GameTestHelper helper, BlockPos pos) {
        var registries = helper.getLevel().registryAccess();
        BlockEntity before = helper.getBlockEntity(pos);
        BlockEntity after = BlockEntity.loadStatic(before.getBlockPos(), before.getBlockState(), before.saveWithFullMetadata(registries), registries);
        helper.assertTrue(after != null, "The workplace loads");
        helper.getLevel().setBlockEntity(after);
    }

    /** Work what lies there, one worker relieving the other and the world reloaded half way through a piece. Returns the ticks. */
    private static int atBench(GameTestHelper helper, BlockPos pos, FakePlayer first, FakePlayer second, ItemStack tool, ItemStack inHand) {
        int ticks = 0;
        for (int stroke = 0; !bench(helper, pos).raw().isEmpty(); stroke++) {
            helper.assertTrue(stroke < 200, "The heap goes down: " + bench(helper, pos).raw());
            if (stroke == 4) {
                int worked = bench(helper, pos).worked();
                reload(helper, pos);
                helper.assertTrue(worked != 0 && bench(helper, pos).worked() == worked, "A piece half done is still half done after a reload");
            }
            FakePlayer worker = stroke < 4 ? first : second;
            click(helper, worker, pos, inHand);
            ticks += rest(worker, tool);
            worker.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
        return ticks;
    }

    private static List<ItemStack> sorted(List<ItemStack> stacks) {
        List<ItemStack> heap = new ArrayList<>();
        for (ItemStack stack : stacks) {
            if (stack.isEmpty()) continue;
            heap.stream().filter(there -> ItemStack.isSameItemSameComponents(there, stack)).findFirst()
                    .ifPresentOrElse(there -> there.grow(stack.getCount()), () -> heap.add(stack.copy()));
        }
        return heap;
    }

    private static void same(GameTestHelper helper, String what, List<ItemStack> quick, List<ItemStack> slow) {
        List<ItemStack> a = sorted(quick), b = sorted(slow);
        helper.assertTrue(!a.isEmpty() && a.size() == b.size() && a.stream().allMatch(stack -> b.stream().anyMatch(other -> ItemStack.matches(stack, other))),
                what + ": by hand " + a + ", at the workplace " + b);
    }

    private static List<ItemStack> takeAll(Player player) {
        List<ItemStack> all = player.getInventory().items.stream().filter(stack -> !stack.isEmpty()).map(ItemStack::copy).toList();
        player.getInventory().clearContent();
        return all;
    }

    @GameTest(template = "empty")
    public static void workplacesAndBothHandsGiveTheSame(GameTestHelper helper) {
        for (BlockPos pos : BlockPos.betweenClosed(2, 1, 2, 4, 2, 4)) helper.setBlock(pos, Blocks.STONE);
        helper.setBlock(POOL, Blocks.WATER);
        helper.setBlock(ROCK, Blocks.STONE);
        helper.setBlock(BEAM, HandworkModule.SCRAPING_BEAM.get());
        FakePlayer quick = player(helper), first = player(helper), second = player(helper);

        // Ore: a good oxide and a sulfide that coarse crushing does not set free.
        List<ItemStack> batch = List.of(Compositions.with(TRTRItems.MALACHITE_CHUNK.get(), Ores.malachite(Ores.Grade.RICH)).copyWithCount(3),
                GeoOres.chunk(OreType.MOLYBDENITE, Ores.Grade.MEDIUM).copyWithCount(2));
        ItemStack quickHammer = new ItemStack(TRTRItems.STONE_HAMMER.get()), hammer = quickHammer.copy();
        int quickTicks = 0;
        for (ItemStack chunks : batch) quickTicks += byHand(helper, quick, quickHammer, chunks.copy());
        quick.getInventory().setItem(8, ItemStack.EMPTY);
        List<ItemStack> quickCrushed = takeAll(quick);

        BlockPos ore = ROCK.above();
        click(helper, first, ROCK, batch.get(0).copy());
        helper.assertTrue(helper.getBlockState(ore).is(HandworkModule.ORE_ON_ROCK.get()) && first.getMainHandItem().isEmpty(), "The ore lies on the rock");
        click(helper, first, ore, batch.get(1).copy());
        int ticks = atBench(helper, ore, first, second, hammer, hammer);
        helper.assertTrue(ticks == quickTicks && quickHammer.getDamageValue() == 5 && hammer.getDamageValue() == 5,
                "The same time and wear: " + quickTicks + " / " + ticks + " ticks, " + quickHammer.getDamageValue() + " / " + hammer.getDamageValue());
        click(helper, second, ore, ItemStack.EMPTY);
        helper.assertTrue(takeAll(second).isEmpty(), "A button still held down does not sweep up what has just been made");
        click(helper, first, ore, ItemStack.EMPTY);
        List<ItemStack> crushed = takeAll(first);
        same(helper, "Crushed ore", quickCrushed, crushed);
        helper.assertTrue(helper.getBlockState(ore).isAir(), "An empty rock is just a rock");

        // Washing.
        ItemStack quickSieve = new ItemStack(TRTRItems.SIEVE.get());
        quickTicks = 0;
        for (ItemStack feed : sorted(quickCrushed)) quickTicks += byHand(helper, quick, quickSieve, feed);
        quick.getInventory().setItem(8, ItemStack.EMPTY);
        first.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TRTRItems.SIEVE.get()));
        first.gameMode.useItem(first, helper.getLevel(), first.getMainHandItem(), InteractionHand.MAIN_HAND);
        helper.assertTrue(helper.getBlockState(POOL).is(HandworkModule.RESTING_SIEVE.get()) && helper.getBlockState(POOL).getValue(RestingSieveBlock.WATERLOGGED)
                && first.getMainHandItem().isEmpty(), "The sieve rests in the water");
        for (ItemStack feed : sorted(crushed)) click(helper, first, POOL, feed);
        helper.assertBlockProperty(POOL, RestingSieveBlock.SILT, 3);
        ticks = atBench(helper, POOL, second, quick, bench(helper, POOL).sieve(), ItemStack.EMPTY);
        helper.assertBlockProperty(POOL, RestingSieveBlock.SILT, 0);
        ItemStack worn = bench(helper, POOL).sieve();
        helper.assertTrue(ticks == quickTicks && quickSieve.getDamageValue() == 5 && worn.getDamageValue() == 5,
                "The same time and wear: " + quickTicks + " / " + ticks + " ticks, " + quickSieve.getDamageValue() + " / " + worn.getDamageValue());
        List<ItemStack> quickWashed = takeAll(quick);
        click(helper, first, POOL, ItemStack.EMPTY);
        same(helper, "Concentrate", quickWashed, takeAll(first));
        click(helper, second, POOL, ItemStack.EMPTY);
        helper.assertTrue(ItemStack.matches(takeAll(second).getFirst(), quickSieve) && helper.getBlockState(POOL).is(Blocks.WATER),
                "The sieve comes out of the water as worn as the one in the hand");

        // Over gravel the sieve pans, unless there is ore to wash about the player.
        helper.setBlock(POOL.below(), Blocks.GRAVEL);
        first.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(TRTRItems.SIEVE.get()));
        helper.assertTrue(SieveItem.restingPlace(helper.getLevel(), first, InteractionHand.MAIN_HAND) == null, "Gravel is panned as before");
        first.getInventory().add(quickCrushed.getFirst().copy());
        helper.assertTrue(helper.absolutePos(POOL).equals(SieveItem.restingPlace(helper.getLevel(), first, InteractionHand.MAIN_HAND)), "With ore to wash it is set down");
        first.getInventory().clearContent();

        // Hides, with a blade twice as keen as flint.
        ItemStack quickFlake = new ItemStack(LifeGaps.OBSIDIAN_FLAKE.get()), flake = quickFlake.copy();
        quickTicks = byHand(helper, quick, quickFlake, new ItemStack(TRTRItems.HIDE.get(), 4));
        quick.getInventory().setItem(8, ItemStack.EMPTY);
        click(helper, first, BEAM, new ItemStack(TRTRItems.HIDE.get(), 3));
        click(helper, second, BEAM, new ItemStack(TRTRItems.HIDE.get()));
        ticks = 0;
        for (int stroke = 0; stroke < 8; stroke++) {
            click(helper, first, BEAM, flake);
            ticks += rest(first, flake);
        }
        helper.assertTrue(bench(helper, BEAM).raw().isEmpty() && ticks == quickTicks && quickFlake.getDamageValue() == 4 && flake.getDamageValue() == 4,
                "The same time and wear: " + quickTicks + " / " + ticks + " ticks, " + quickFlake.getDamageValue() + " / " + flake.getDamageValue());
        click(helper, second, BEAM, ItemStack.EMPTY);
        same(helper, "Scraped hides", takeAll(quick), takeAll(second));

        // Knocked down half way: what lay on it falls out as it was.
        first.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        ItemStack knife = new ItemStack(TRTRItems.FLINT_KNIFE.get());
        click(helper, second, BEAM, new ItemStack(TRTRItems.HIDE.get(), 5));
        for (int stroke = 0; stroke < 4; stroke++) {
            click(helper, first, BEAM, knife);
            rest(first, knife);
        }
        helper.assertTrue(bench(helper, BEAM).worked() != 0, "One hide done, the next begun");
        first.gameMode.destroyBlock(helper.absolutePos(BEAM));
        List<ItemStack> dropped = new ArrayList<>();
        for (ItemEntity entity : helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(helper.absolutePos(BEAM)).inflate(1))) {
            dropped.add(entity.getItem().copy());
            entity.discard();
        }
        same(helper, "What falls out", List.of(new ItemStack(TRTRItems.HIDE.get(), 4), new ItemStack(TRTRItems.SCRAPED_HIDE.get()),
                new ItemStack(HandworkModule.SCRAPING_BEAM_ITEM.get())), dropped);
        helper.succeed();
    }
}
