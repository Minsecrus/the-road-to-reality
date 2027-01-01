package com.trtr;

import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.block.Bellows;
import com.trtr.block.CrucibleFurnaceBlock;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.power.PowerModule;
import com.trtr.power.ShaftBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 一只风箱从头用到尾（docs/056 第 5 步）：放反、原地转正、手压、脚踏、换成凸轮轴带，炉子和里面的铜一直没动，每种压法都把它烧化一遍。
 * 点击走真实的 {@code ServerPlayerGameMode.useItemOn}，脚踏和轴带按真实的世界刻走。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class BellowsGameTests {
    private static final BlockPos FURNACE = new BlockPos(4, 1, 3);
    private static final BlockPos BELLOWS = FURNACE.south();
    private static final BlockPos CAMSHAFT = BELLOWS.west();
    private static final int INGOTS = 4;

    private static FakePlayer player(GameTestHelper helper, String name) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), name));
        player.setGameMode(GameType.SURVIVAL);
        Vec3 at = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 1, 6)));
        player.setPos(at.x, at.y, at.z);
        return player;
    }

    /** Use one item (or an empty hand) on a face, the way a click from the client is handled. Returns what is left in the hand. */
    private static ItemStack click(GameTestHelper helper, FakePlayer player, BlockPos pos, Direction face, ItemStack held) {
        BlockPos at = helper.absolutePos(pos);
        Vec3 point = Vec3.atCenterOf(at).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5));
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.gameMode.useItemOn(player, helper.getLevel(), held, InteractionHand.MAIN_HAND, new BlockHitResult(point, face, at, false));
        ItemStack left = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return left;
    }

    private static void spend(GameTestHelper helper, FakePlayer player, BlockPos pos, Direction face, ItemLike item) {
        helper.assertTrue(click(helper, player, pos, face, new ItemStack(item)).isEmpty(), item + " goes on or in");
    }

    private static boolean has(FakePlayer player, Item item) {
        return player.getInventory().contains(stack -> stack.is(item));
    }

    @GameTest(template = "empty", timeoutTicks = 8000)
    public static void handFootAndShaftWorkTheSameBellows(GameTestHelper helper) {
        for (int x = 1; x <= 7; x++) {
            for (int z = 1; z <= 7; z++) helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        }
        FakePlayer smith = player(helper, "bellows-smith");
        FakePlayer mate = player(helper, "bellows-mate");
        helper.setBlock(FURNACE, TRTRBlocks.CRUCIBLE_FURNACE.get());
        CrucibleFurnaceBlockEntity furnace = helper.getBlockEntity(FURNACE);
        Runnable stoke = () -> {
            while (furnace.fuelCount() < 4) spend(helper, smith, FURNACE, Direction.NORTH, Items.CHARCOAL);
        };
        Runnable lid = () -> click(helper, smith, FURNACE, Direction.UP, ItemStack.EMPTY);
        java.util.function.BooleanSupplier molten = () -> furnace.crucible().molten(furnace.temperature());

        // Put down by someone who looks away from the furnace: the nozzle points at nothing.
        smith.setYRot(0);
        spend(helper, smith, BELLOWS.below(), Direction.UP, TRTRItems.BELLOWS);
        helper.assertBlockProperty(BELLOWS, Bellows.FACING, Direction.SOUTH);
        helper.assertBlockProperty(BELLOWS, Bellows.JOINED, false);

        stoke.run();
        lid.run();
        for (int i = 0; i < INGOTS; i++) spend(helper, smith, FURNACE, Direction.UP, Items.COPPER_INGOT);
        lid.run();
        click(helper, smith, FURNACE, Direction.NORTH, new ItemStack(Items.TORCH));
        helper.assertTrue(furnace.isLit() && !furnace.lidOpen(), "Charged, covered and lit");
        for (int second = 0; second < 165; second++) {
            stoke.run();
            if (second >= 120 && second % 5 == 0) click(helper, smith, BELLOWS, Direction.UP, ItemStack.EMPTY);
            furnace.stepSecond();
        }
        helper.assertBlockProperty(BELLOWS, Bellows.BAG, Bellows.Bag.SINKING);
        helper.assertTrue(furnace.furnace().blastSeconds() == 0 && !molten.getAsBoolean(), "The bag goes down and the furnace has none of it");
        helper.assertTrue(smith.getFoodData().getExhaustionLevel() == 0, "Blowing into the open costs nothing");

        // Turned where it stands. By hand:
        double heat = furnace.temperature(), charge = furnace.crucible().contents().totalMoles();
        smith.setShiftKeyDown(true);
        click(helper, smith, BELLOWS, Direction.UP, ItemStack.EMPTY);
        smith.setShiftKeyDown(false);
        helper.assertBlockProperty(BELLOWS, Bellows.FACING, Direction.NORTH);
        helper.assertBlockProperty(BELLOWS, Bellows.JOINED, true);
        helper.assertTrue(furnace.temperature() == heat && furnace.crucible().contents().totalMoles() == charge, "Furnace and charge are left alone");
        for (int second = 0; second < 45; second++) {
            stoke.run();
            if (second % 5 == 0) click(helper, smith, BELLOWS, Direction.UP, ItemStack.EMPTY);
            furnace.stepSecond();
        }
        helper.assertTrue(molten.getAsBoolean(), "Pressed by hand it melts the copper, at " + furnace.temperature());
        float byHand = smith.getFoodData().getExhaustionLevel();
        helper.assertTrue(byHand > 0, "and that is work");
        while (molten.getAsBoolean()) furnace.stepSecond();
        stoke.run();

        // By foot: on the treadle both hands are free, for the charcoal, the lid and the mould.
        spend(helper, smith, BELLOWS, Direction.UP, TRTRItems.BELLOWS_TREADLE);
        Vec3 treadle = Vec3.atBottomCenterOf(helper.absolutePos(BELLOWS)).add(0, 0.5, 0);
        int[] gaps = {0};
        Runnable tread = () -> smith.move(MoverType.SELF, new Vec3(0, -0.1, 0));
        Runnable listen = () -> {
            if (furnace.furnace().blastSeconds() == 0) gaps[0]++;
        };
        Direction[] ends = {Direction.NORTH, Direction.SOUTH};
        helper.startSequence()
                .thenExecute(() -> smith.setPos(treadle.x, treadle.y, treadle.z))
                .thenExecuteFor(45 * 20, () -> {
                    tread.run();
                    if (helper.getTick() % 200 == 0) stoke.run();
                })
                .thenExecute(() -> {
                    helper.assertTrue(molten.getAsBoolean(), "Trodden it melts the copper, at " + furnace.temperature());
                    helper.assertTrue(smith.getFoodData().getExhaustionLevel() > byHand, "The legs work too");
                    lid.run();
                    ItemStack mold = click(helper, smith, FURNACE, Direction.UP, new ItemStack(TRTRItems.CastShape.INGOT.mold()));
                    helper.assertTrue(mold.getDamageValue() == 1 && has(smith, Items.COPPER_INGOT), "He pours without stepping down");
                    lid.run();
                    helper.assertBlockProperty(FURNACE, CrucibleFurnaceBlock.OPEN, false);
                    Vec3 off = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(6, 1, 6)));
                    smith.setPos(off.x, off.y, off.z);
                })
                .thenWaitUntil(() -> helper.assertTrue(!molten.getAsBoolean(), "Nobody on the treadle: it sets"))
                // By the shaft: the same bellows under a rocking beam, beside a camshaft with a crank at each end.
                .thenExecute(() -> {
                    stoke.run();
                    ItemStack back = click(helper, smith, BELLOWS, Direction.UP, new ItemStack(PowerModule.BELLOWS_BEAM.get()));
                    helper.assertTrue(back.is(TRTRItems.BELLOWS_TREADLE.get()), "The beam goes on and the treadle comes back: " + back);
                    helper.assertBlockPresent(PowerModule.POWERED_BELLOWS.get(), BELLOWS);
                    helper.assertBlockProperty(BELLOWS, Bellows.FACING, Direction.NORTH);
                    helper.assertBlockProperty(BELLOWS, Bellows.JOINED, true);
                    helper.setBlock(CAMSHAFT, PowerModule.CAMSHAFT.get().defaultBlockState().setValue(ShaftBlock.AXIS, Direction.Axis.Z));
                    for (Direction end : ends) helper.setBlock(CAMSHAFT.relative(end), PowerModule.HAND_CRANK.get());
                    com.trtr.power.TransmissionBlockEntity cams = helper.getBlockEntity(CAMSHAFT);
                    cams.setCam(new com.trtr.process.Cam(1, 3, 0)); // one lobe: what a man can press at every turn
                })
                .thenExecuteFor(50 * 20, () -> {
                    if (helper.getTick() % 10 != 0) return;
                    click(helper, smith, CAMSHAFT.north(), Direction.UP, ItemStack.EMPTY);
                    click(helper, mate, CAMSHAFT.south(), Direction.UP, ItemStack.EMPTY);
                    stoke.run();
                })
                .thenExecute(() -> helper.assertTrue(molten.getAsBoolean(), "Two cranks melt it, at " + furnace.temperature()))
                // One crank alone has not the strength for the beam: it stands. A second bellows, pressed by hand, keeps the fire going.
                .thenExecuteFor(40 * 20, () -> {
                    if (helper.getTick() % 10 == 0) click(helper, smith, CAMSHAFT.north(), Direction.UP, ItemStack.EMPTY);
                    listen.run();
                })
                .thenExecute(() -> {
                    helper.assertTrue(gaps[0] > 200, "One crank stands and leaves the fire without wind, for " + gaps[0] + " ticks of 800");
                    gaps[0] = 0;
                    mate.setYRot(0);
                    spend(helper, mate, FURNACE, Direction.EAST, TRTRItems.BELLOWS);
                    helper.assertBlockProperty(FURNACE.east(), Bellows.FACING, Direction.WEST);
                    helper.assertBlockProperty(FURNACE.east(), Bellows.JOINED, true);
                    helper.assertBlockProperty(FURNACE, CrucibleFurnaceBlock.OPEN, false);
                })
                .thenExecuteFor(40 * 20, () -> {
                    if (helper.getTick() % 10 == 0) click(helper, smith, CAMSHAFT.north(), Direction.UP, ItemStack.EMPTY);
                    if (helper.getTick() % 80 == 0) click(helper, mate, FURNACE.east(), Direction.UP, ItemStack.EMPTY);
                    listen.run();
                })
                .thenExecute(() -> helper.assertTrue(gaps[0] < 200, "Bellows pressed by hand blow nearly without a break: " + gaps[0] + " ticks of 800"))
                .thenSucceed();
    }
}
