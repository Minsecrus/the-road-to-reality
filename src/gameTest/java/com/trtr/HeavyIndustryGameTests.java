package com.trtr;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.forge.ForgeModule;
import com.trtr.ironworks.ConverterBlockEntity;
import com.trtr.ironworks.DeviceBlock;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.PistonBlowerBlockEntity;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.ColdCharge;
import com.trtr.process.Steelmaking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 重工业补全的接线测试（docs/014 冷料重熔、调速器与自动给水、事故、煤的档次与洗选；docs/020 托马斯磷肥）。
 * 数值规则由 JUnit 覆盖（ColdChargeTest 等）。设备用 stepSecond / blow 直接推进，不等真实时间。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class HeavyIndustryGameTests {
    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "heavy-industry-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8;
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(new BlockPos(4, 1, 0)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    private static void use(GameTestHelper helper, FakePlayer player, ItemStack held, BlockPos relative) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos pos = helper.absolutePos(relative);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        BlockState state = helper.getBlockState(relative);
        var result = state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        if (result == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            state.useWithoutItem(helper.getLevel(), player, hit);
        }
    }

    private static List<ItemStack> dropped(GameTestHelper helper, Item item) {
        List<ItemStack> stacks = new ArrayList<>();
        AABB area = AABB.encapsulatingFullBlocks(helper.absolutePos(new BlockPos(-1, 0, -1)), helper.absolutePos(new BlockPos(9, 12, 9)));
        for (ItemEntity entity : helper.getLevel().getEntitiesOfClass(ItemEntity.class, area)) {
            if (entity.getItem().is(item)) stacks.add(entity.getItem());
        }
        return stacks;
    }

    private static int total(List<ItemStack> stacks) {
        return stacks.stream().mapToInt(ItemStack::getCount).sum();
    }

    private static void clearDrops(GameTestHelper helper) {
        AABB area = AABB.encapsulatingFullBlocks(helper.absolutePos(new BlockPos(-1, 0, -1)), helper.absolutePos(new BlockPos(9, 12, 9)));
        helper.getLevel().getEntitiesOfClass(ItemEntity.class, area).forEach(ItemEntity::discard);
    }

    @SuppressWarnings("unchecked")
    private static <T> T place(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.setBlock(pos, state);
        Object entity = helper.getBlockEntity(pos);
        if (entity instanceof MechanicalBlockEntity mechanical) {
            mechanical.ensureJoined();
        }
        return (T) entity;
    }

    private static BlockState facing(Block block, Direction facing) {
        return block.defaultBlockState().setValue(MachineBlock.FACING, facing);
    }

    private static ItemStack pigs(int count) {
        return IronworksModule.pigIngot(Steelmaking.standardPig(Steelmaking.INGOT_FE_MOL)).copyWithCount(count);
    }

    // ---- 1. cold pig iron in the converter

    @GameTest(template = "empty")
    public static void coldPigMeltsOnCokeAndTooMuchColdMetalChillsTheHeat(GameTestHelper helper) {
        clearDrops(helper);
        FakePlayer player = player(helper);

        // (a) an all-cold charge: twenty pigs and ten lumps of coke, melted by the blast before the blow proper
        BlockPos cupolaPos = new BlockPos(1, 1, 2);
        ConverterBlockEntity cupola = place(helper, cupolaPos, IronworksModule.ACID_CONVERTER.get().defaultBlockState());
        PistonBlowerBlockEntity blower = place(helper, cupolaPos.south(), facing(IronworksModule.PISTON_BLOWER.get(), Direction.NORTH));
        use(helper, player, pigs(20), cupolaPos);
        helper.assertTrue(player.getMainHandItem().isEmpty() && Math.abs(cupola.coldIronMol() - 200) < 1e-6 && !cupola.hasCharge(),
                "Twenty cold pigs lie in the vessel: " + cupola.coldIronMol());
        helper.assertTrue(blower.demandWatts() == 0, "Cold iron alone gives the blower nothing to do");
        cupola.blow(1);
        helper.assertTrue(cupola.meltSeconds() == 0 && cupola.blownSeconds() == 0 && !cupola.hasCharge(), "Blast on cold iron without fuel does nothing");
        use(helper, player, new ItemStack(IronworksModule.COKE.get(), 10), cupolaPos);
        helper.assertTrue(player.getMainHandItem().isEmpty() && Math.abs(cupola.cokeCarbonMol() - 100) < 1e-6, "Ten lumps of coke");
        helper.assertTrue(blower.demandWatts() == 2000 && cupola.wantsBlast(), "Now the blower has work");
        int seconds = 0;
        while (cupola.coldIronMol() > 1e-6 && seconds < 600) {
            cupola.blow(1);
            seconds++;
        }
        helper.assertTrue(seconds > 200 && seconds < 300, "Twenty pigs melt in about four minutes of blast: " + seconds);
        helper.assertTrue(cupola.meltSeconds() == seconds && cupola.blownSeconds() == 0, "Melting is not blowing");
        helper.assertTrue(helper.getBlockState(cupolaPos).getValue(DeviceBlock.LIT), "The vessel glows while it melts");
        double burnt = 100 - cupola.cokeCarbonMol();
        helper.assertTrue(Math.abs(burnt - 200 / ColdCharge.ironPerCarbon()) < 2, "Eight lumps of coke paid for the melting: " + burnt + " mol C");
        helper.assertTrue(Math.abs(Steelmaking.ironMol(cupola.bath()) - 200) < 1e-6 && cupola.hasCharge(), "All of it is hot metal now");
        helper.assertTrue(cupola.bath().amountOf(TRTRSubstances.TROILITE) > 0, "And it picked up the sulfur of the coke");
        helper.assertTrue(Math.abs(cupola.temperature() - Steelmaking.CHARGE_K) < 1 && cupola.chillK() == 0, "At charging heat: " + cupola.temperature());
        // the leftover coke goes on burning before the blow can start; then it blows like any heat
        int guard = 0;
        while (cupola.phase() != Steelmaking.Phase.END && guard++ < 400) cupola.blow(1);
        helper.assertTrue(cupola.phase() == Steelmaking.Phase.END && !cupola.frozen(), "Blown to the drop of the flame");
        int bars = cupola.pour();
        helper.assertTrue(bars >= 18 && bars <= 20, "Twenty pigs make nineteen or so bars of steel: " + bars);
        helper.assertTrue(total(dropped(helper, ForgeModule.WROUGHT_IRON_BAR.get())) == bars, "Poured in front");
        clearDrops(helper);

        // (b) hot metal with 5% cold pig: the blow pays for it
        BlockPos warmPos = new BlockPos(4, 1, 2);
        ConverterBlockEntity warm = place(helper, warmPos, IronworksModule.ACID_CONVERTER.get().defaultBlockState());
        helper.assertTrue(warm.accept(Steelmaking.standardPig(950)) == 950, "Ninety-five ingots of hot metal");
        use(helper, player, pigs(64), warmPos);
        helper.assertTrue(player.getMainHandItem().getCount() == 59 && Math.abs(warm.coldIronMol() - 50) < 1e-6,
                "The vessel holds a hundred: five cold pigs fit, the rest stay in hand");
        guard = 0;
        while (warm.phase() != Steelmaking.Phase.END && guard++ < 400) warm.blow(1);
        helper.assertTrue(!warm.frozen() && warm.coldIronMol() < 1e-6 && warm.phase() == Steelmaking.Phase.END, "The cold pigs melted in the blow");
        helper.assertTrue(warm.chillK() > 50 && warm.chillK() < 90, "They cost about 70 K: " + warm.chillK());
        helper.assertTrue(warm.temperature() > ColdCharge.freezingK(warm.bath()), "Still above freezing: " + warm.temperature());
        int warmBars = warm.pour();
        helper.assertTrue(warmBars >= 96 && warmBars <= 100, "A full heat of steel: " + warmBars);
        clearDrops(helper);

        // (c) 15% cold pig and no coke: the heat freezes
        BlockPos chilledPos = new BlockPos(7, 1, 2);
        ConverterBlockEntity chilled = place(helper, chilledPos, IronworksModule.ACID_CONVERTER.get().defaultBlockState());
        chilled.accept(Steelmaking.standardPig(850));
        use(helper, player, pigs(15), chilledPos);
        helper.assertTrue(Math.abs(chilled.coldIronMol() - 150) < 1e-6, "Fifteen cold pigs");
        guard = 0;
        while (!chilled.frozen() && guard++ < 400) chilled.blow(1);
        helper.assertTrue(chilled.frozen() && guard < 30, "Too much cold metal chills the heat within seconds: " + guard);
        int blown = chilled.blownSeconds();
        chilled.blow(1);
        helper.assertTrue(chilled.blownSeconds() == blown && !chilled.wantsBlast(), "A frozen heat cannot be blown");
        helper.assertTrue(chilled.pour() == 0 && chilled.accept(Steelmaking.standardPig(10)) == 0, "Nor poured, nor topped up");
        helper.assertTrue(!helper.getBlockState(chilledPos).getValue(DeviceBlock.LIT), "The vessel goes dark");
        use(helper, player, ItemStack.EMPTY, chilledPos);
        List<ItemStack> skull = dropped(helper, IronworksModule.PIG_IRON_ITEM.get());
        helper.assertTrue(total(skull) >= 98 && total(skull) <= 100, "The skull is dug out as pigs: " + total(skull));
        Mixture pig = Compositions.of(skull.getFirst());
        helper.assertTrue(Math.abs(IronProperties.ironMol(pig) - 10) < 1e-6 && IronProperties.carbonPercent(pig) > 3, "Still pig iron");
        helper.assertTrue(!chilled.frozen() && !chilled.hasCharge() && Math.abs(chilled.liningLeft() - 0.9) < 1e-6,
                "The vessel is free again, with a tenth of its lining gone: " + chilled.liningLeft());
        clearDrops(helper);
        for (BlockPos pos : List.of(cupolaPos, cupolaPos.south(), warmPos, chilledPos)) helper.setBlock(pos, Blocks.AIR);
        helper.succeed();
    }
}
