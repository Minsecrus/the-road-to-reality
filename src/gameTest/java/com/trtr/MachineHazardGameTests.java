package com.trtr;

import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.integration.MachineHazards;
import com.trtr.ironworks.DeviceBlock;
import com.trtr.ironworks.IronworksModule;
import com.trtr.lime.KilnHearthBlockEntity;
import com.trtr.lime.LimeModule;
import com.trtr.power.PowerModule;
import com.trtr.power.SourceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 热炉膛、铁水、重型机械和雷雨里的风车：冷的、停着的、收了帆的都没事，热的、转着的、张着帆的才有后果。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class MachineHazardGameTests {
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void hotAndMovingMachineryHurtsAndColdOrIdleDoesNot(GameTestHelper helper) {
        // A three-high brick shaft with a pig in it.
        BlockPos core = new BlockPos(3, 1, 3);
        helper.setBlock(core, LimeModule.KILN_HEARTH.get());
        for (int y = 1; y <= 3; y++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dz != 0) helper.setBlock(core.offset(dx, y, dz), Blocks.BRICKS);
                }
            }
        }
        KilnHearthBlockEntity kiln = helper.getBlockEntity(core);
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, core.above());
        float whole = pig.getHealth();
        kiln.stepSecond();
        helper.assertTrue(kiln.scan().valid() && pig.getHealth() == whole, "A cold shaft is safe to stand in: " + kiln.scan().failure());
        MachineHazards.hotShaft(helper.getLevel(), kiln.scan(), 1300);
        helper.assertTrue(pig.getHealth() == whole - 2, "The hearth of a hot one is not: " + pig.getHealth());

        helper.assertTrue(MachineHazards.underfoot(PowerModule.STAMP_MILL.get().defaultBlockState()) == 0, "An idle stamp mill is a step");
        helper.assertTrue(MachineHazards.underfoot(PowerModule.STAMP_MILL.get().defaultBlockState()
                .setValue(com.trtr.block.RunningState.RUNNING, true)) > 0, "a running one is not");
        helper.assertTrue(MachineHazards.underfoot(IronworksModule.SAND_BED.get().defaultBlockState()) == 0
                && MachineHazards.underfoot(IronworksModule.SAND_BED.get().defaultBlockState().setValue(DeviceBlock.LIT, true)) > 0,
                "Fresh iron burns the feet, an empty bed does not");

        // The windmill: a minute and a half of storm on set sails tears them, a piece of canvas mends them.
        BlockPos millPos = new BlockPos(6, 4, 6);
        helper.setBlock(millPos, PowerModule.WINDMILL.get());
        SourceBlockEntity mill = helper.getBlockEntity(millPos);
        mill.strain(helper.getLevel(), 1000, true);
        mill.strain(helper.getLevel(), 1000 + SourceBlockEntity.STORM_TICKS - 20, true);
        mill.strain(helper.getLevel(), 1000 + SourceBlockEntity.STORM_TICKS, false);
        mill.strain(helper.getLevel(), 1000 + SourceBlockEntity.STORM_TICKS + 20, true);
        helper.assertFalse(mill.torn(), "Furled for a moment, the count starts again");
        mill.strain(helper.getLevel(), 1020 + 2L * SourceBlockEntity.STORM_TICKS, true);
        helper.assertTrue(mill.torn() && mill.supplyWatts() == 0, "Sails left set in a storm tear");
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "miller"));
        player.setGameMode(GameType.SURVIVAL);
        ItemStack canvas = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "canvas")), 2);
        helper.assertTrue(!canvas.is(Items.AIR) && mill.wants(canvas), "Torn sails want canvas");
        mill.use(player, InteractionHand.MAIN_HAND, canvas);
        helper.assertTrue(!mill.torn() && canvas.getCount() == 1 && !mill.wants(canvas), "One piece mends them");
        player.setShiftKeyDown(true);
        mill.useEmpty(player);
        helper.assertTrue(mill.furled() && mill.supplyWatts() == 0, "Furled sails do no work");
        mill.useEmpty(player);
        helper.assertFalse(mill.furled(), "and are set again");
        helper.succeed();
    }
}
