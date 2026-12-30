package com.trtr;

import java.util.function.Predicate;

import com.trtr.bronze.JarItem;
import com.trtr.geology.GeoOres;
import com.trtr.life.LifeModule;
import com.trtr.lime.LimeModule;
import com.trtr.process.Ores;
import com.trtr.process.StockpileRules;
import com.trtr.process.geo.OreType;
import com.trtr.stockpile.PileBlock;
import com.trtr.stockpile.PileBlockEntity;
import com.trtr.stockpile.Piles;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Bulk piles (docs/018): goods in, goods out, nothing lost; what rain and depth do to them. */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class StockpileGameTests {
    private static int inPiles(GameTestHelper helper, Predicate<ItemStack> goods) {
        int total = 0;
        for (BlockPos pos : BlockPos.betweenClosed(-1, -1, -1, 9, 6, 9)) {
            if (helper.getLevel().getBlockEntity(helper.absolutePos(pos)) instanceof PileBlockEntity pile) total += pile.count(goods);
        }
        return total;
    }

    private static int inBox(GameTestHelper helper, BlockPos pos) {
        int total = 0;
        Container box = helper.getBlockEntity(pos);
        for (int slot = 0; slot < box.getContainerSize(); slot++) total += box.getItem(slot).getCount();
        return total;
    }

    /** Hopper on top, hopper beneath, slumping in between: every lump is still there, with what it is made of. */
    @GameTest(template = "empty", timeoutTicks = 700)
    public static void pileSlumpsAndConservesTheOrePouredThroughIt(GameTestHelper helper) {
        ItemStack ore = GeoOres.chunk(OreType.HEMATITE, Ores.Grade.MEDIUM);
        Predicate<ItemStack> same = stack -> ItemStack.isSameItemSameComponents(stack, ore);
        BlockPos middle = new BlockPos(3, 2, 3);
        helper.setBlock(middle.below(2), Blocks.CHEST);
        helper.setBlock(middle.below(), Blocks.HOPPER);
        int poured = Piles.pour(helper.getLevel(), helper.absolutePos(middle), ore.copyWithCount(64));
        for (int i = 0; i < 3; i++) poured += Piles.pour(helper.getLevel(), helper.absolutePos(middle), ore.copyWithCount(64));
        helper.assertTrue(poured == 256, "One cell holds four stacks: " + poured);
        helper.setBlock(middle.above(), Blocks.HOPPER);
        ((Container) helper.getBlockEntity(middle.above())).setItem(0, ore.copyWithCount(64));
        helper.runAfterDelay(620, () -> {
            int stored = inBox(helper, middle.below(2)) + inBox(helper, middle.below()) + inBox(helper, middle.above());
            int lying = inPiles(helper, same);
            helper.assertTrue(stored + lying == 320, "Lost or made ore: " + stored + " boxed, " + lying + " lying");
            helper.assertTrue(inBox(helper, middle.below(2)) > 20, "Drawn off underneath: " + inBox(helper, middle.below(2))
                    + " + " + inBox(helper, middle.below()) + ", above " + inBox(helper, middle.above()));
            int heaps = 0;
            BlockEntity any = null;
            for (BlockPos pos : BlockPos.betweenClosed(-1, -1, -1, 9, 6, 9)) {
                if (helper.getLevel().getBlockEntity(helper.absolutePos(pos)) instanceof PileBlockEntity pile) {
                    heaps++;
                    any = pile;
                }
            }
            helper.assertTrue(heaps > 1, "The pile spread to its neighbours");
            var registries = helper.getLevel().registryAccess();
            PileBlockEntity read = (PileBlockEntity) BlockEntity.loadStatic(any.getBlockPos(), any.getBlockState(),
                    any.saveWithFullMetadata(registries), registries);
            helper.assertTrue(read.count(same) == ((PileBlockEntity) any).count(same) && read.count() > 0, "Reads back from the save");
            helper.succeed();
        });
    }

    /** Water slakes lime and carries salt off; a deep bin of coal smoulders and catches, a turned or shallow one does not. */
    @GameTest(template = "empty", timeoutTicks = 100)
    public static void wetGoodsSpoilAndDeepCoalCatchesFire(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos[] wet = {new BlockPos(1, 0, 1), new BlockPos(1, 0, 3)};
        BlockPos dry = new BlockPos(1, 0, 6);
        BlockPos deep = new BlockPos(5, 0, 1);
        BlockPos turned = new BlockPos(5, 0, 4);
        BlockPos shallow = new BlockPos(5, 0, 6);
        for (BlockPos at : new BlockPos[] {wet[0], wet[1], dry, deep, turned, shallow}) {
            for (BlockPos wall : new BlockPos[] {at.north(), at.south(), at.east(), at.west()}) {
                for (int up = 0; up < 3; up++) helper.setBlock(wall.above(up), Blocks.STONE);
            }
        }
        Piles.pour(level, helper.absolutePos(wet[0]), new ItemStack(LimeModule.QUICKLIME.get(), 64));
        Piles.pour(level, helper.absolutePos(wet[1]), new ItemStack(LifeModule.SALT.get(), 64));
        Piles.pour(level, helper.absolutePos(dry), new ItemStack(LimeModule.QUICKLIME.get(), 64));
        for (BlockPos at : wet) helper.setBlock(at.above(), Blocks.WATER);
        for (BlockPos at : new BlockPos[] {deep, turned}) {
            for (int i = 0; i < 7; i++) Piles.pour(level, helper.absolutePos(at), new ItemStack(Items.COAL, 64));
        }
        for (int i = 0; i < 4; i++) Piles.pour(level, helper.absolutePos(shallow), new ItemStack(Items.COAL, 64));

        PileBlockEntity lime = helper.getBlockEntity(wet[0]);
        PileBlockEntity salt = helper.getBlockEntity(wet[1]);
        PileBlockEntity kept = helper.getBlockEntity(dry);
        PileBlockEntity heart = helper.getBlockEntity(deep);
        PileBlockEntity tended = helper.getBlockEntity(turned);
        PileBlockEntity low = helper.getBlockEntity(shallow);
        boolean warned = false;
        int seconds = 0;
        var fire = level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOFIRETICK);
        fire.set(true, level.getServer()); // the test server switches it off
        while (!heart.burning() && seconds++ < 3000) {
            for (PileBlockEntity pile : new PileBlockEntity[] {lime, salt, kept, heart, tended, low}) pile.stepSecond();
            warned |= heart.warmth() >= StockpileRules.SMOKING && !heart.burning();
            if (seconds % 400 == 0) PileBlock.turn(level, helper.absolutePos(turned));
        }
        fire.set(false, level.getServer());
        helper.assertTrue(lime.count(stack -> stack.is(LimeModule.SLAKED_LIME.get())) == 64, "Wet lime slakes, all of it");
        helper.assertTrue(salt.count() < 64, "Salt washes away");
        helper.assertTrue(kept.count(stack -> stack.is(LimeModule.QUICKLIME.get())) == 64, "Dry lime keeps");
        helper.assertTrue(heart.burning() && warned, "Deep coal smokes, then burns");
        helper.assertTrue(!tended.burning() && !low.burning() && low.warmth() == 0, "Turned or shallow coal does not");
        int before = heart.count();
        for (int i = 0; i < 40; i++) heart.stepSecond();
        helper.assertTrue(heart.count() < before, "It burns away");
        JarItem.pourWater(level, helper.absolutePos(deep), 250);
        helper.assertTrue(!heart.burning(), "Water puts it out");
        helper.succeed();
    }
}
