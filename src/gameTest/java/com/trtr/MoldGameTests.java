package com.trtr;

import com.trtr.TRTRItems.CastShape;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.crafting.MoldStroke;
import com.trtr.process.FurnaceFuel;
import com.trtr.scene.MoldMenu;
import com.trtr.scene.MoldModule;
import com.trtr.scene.ScenePayloads;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 制范（docs/056 实施顺序第 2 步）：没有剑也做得出第一只剑范，有了剑条就能压第二只。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class MoldGameTests {
    private static final BlockPos POS = new BlockPos(3, 2, 3);

    /** 照着剑的轮廓刮四刀：茎、刃的上下两半、尖。每行是起点和终点，单位是格。少一刀都不算成。 */
    public static final double[][] SWORD = {{7.5, 20, 19, 20}, {22.5, 17, 62.5, 17}, {22.5, 22.5, 62.5, 22.5}, {62, 20, 71.5, 20}};

    private static MoldMenu open(GameTestHelper helper, ServerPlayer player) {
        player.getItemInHand(InteractionHand.MAIN_HAND).use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        if (player.containerMenu instanceof MoldMenu menu) return menu;
        throw new net.minecraft.gametest.framework.GameTestAssertException("A mold blank used on the air opens the carving table");
    }

    private static void click(MoldMenu menu, ServerPlayer player, int part) {
        menu.act(player, new ScenePayloads.Act(menu.containerId, part, 0, false, 0, new byte[0]));
    }

    private static void scrape(MoldMenu menu, ServerPlayer player, int number) {
        MoldStroke stroke = new MoldStroke(ScenePayloads.Act.MAX_DATA);
        double[] line = SWORD[number];
        stroke.move(line[0], line[1], (a, b, c, d) -> {});
        stroke.move(line[2], line[3], (a, b, c, d) -> {});
        menu.act(player, new ScenePayloads.Act(menu.containerId, MoldMenu.CLAY, 0, false, number + 1, stroke.bytes()));
    }

    private static int count(ServerPlayer player, net.minecraft.world.item.Item item) {
        return player.getInventory().countItem(item);
    }

    @GameTest(template = "empty")
    public static void firstSwordMoldIsCarvedAndTheSecondPressed(GameTestHelper helper) {
        for (CastShape shape : CastShape.values()) helper.assertTrue(!shape.open() || MoldMenu.STYLES.contains(shape), "An open mould has an outline to carve: " + shape);
        ServerPlayer player = TestPlayers.mock(helper, "mold-maker");
        player.setGameMode(GameType.SURVIVAL);
        Vec3 beside = Vec3.atCenterOf(helper.absolutePos(POS.south(2)));
        player.setPos(beside.x, beside.y, beside.z);
        player.getInventory().clearContent();
        net.minecraft.world.item.Item blank = TRTRItems.MOLD_BLANK.get(), raw = CastShape.SWORD.rawMold();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(blank, 4));

        // looking and leaving costs nothing, and the blank goes back on its stack
        MoldMenu menu = open(helper, player);
        helper.assertTrue(menu.hasBlank() && player.getMainHandItem().getCount() == 3, "One blank is on the table");
        click(menu, player, MoldMenu.STYLE + MoldMenu.STYLES.indexOf(CastShape.SWORD));
        player.closeContainer();
        helper.assertTrue(player.getMainHandItem().getCount() == 4, "An untouched blank stacks again: " + player.getMainHandItem());

        // half a sword, put away, saved, and taken up again from the other hand
        menu = open(helper, player);
        click(menu, player, MoldMenu.STYLE + MoldMenu.STYLES.indexOf(CastShape.SWORD));
        scrape(menu, player, 0);
        scrape(menu, player, 1);
        click(menu, player, MoldMenu.CLAY);
        helper.assertTrue(menu.hasBlank() && count(player, raw) == 0, "The server judges: half a sword is not taken off");
        var half = menu.clay();
        player.closeContainer();
        ItemStack begun = player.getInventory().items.stream().filter(stack -> stack.has(MoldModule.CARVED_CLAY.get())).findFirst().orElse(ItemStack.EMPTY);
        helper.assertTrue(begun.getCount() == 1 && count(player, blank) == 4, "The begun blank lies apart from the three others");
        var registries = helper.getLevel().registryAccess();
        ItemStack loaded = ItemStack.parseOptional(registries, (net.minecraft.nbt.CompoundTag) begun.save(registries));
        helper.assertTrue(ItemStack.matches(begun, loaded), "It is saved as it was left");
        begun.shrink(1);
        ItemStack others = player.getMainHandItem().copy();
        player.setItemInHand(InteractionHand.MAIN_HAND, loaded);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(net.minecraft.world.item.Items.BRICK));
        menu = open(helper, player); // a pattern in the other hand does not press away what is carved
        helper.assertTrue(menu.shape() == CastShape.SWORD && menu.clay().equals(half), "and goes on where it was left");
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        menu.setCarried(new ItemStack(CastShape.SWORD.head()));
        click(menu, player, MoldMenu.CLAY);
        helper.assertTrue(menu.clay().equals(half), "Scratched clay takes no impression");
        menu.setCarried(ItemStack.EMPTY);
        scrape(menu, player, 2);
        scrape(menu, player, 3);
        click(menu, player, MoldMenu.CLAY);
        click(menu, player, MoldMenu.CLAY);
        player.closeContainer();
        helper.assertTrue(count(player, raw) == 1 && count(player, blank) == 0, "Four strokes of the scraper make one sword mould, once: " + player.getInventory().items);
        int lies = 0;
        while (!player.getInventory().getItem(lies).is(raw)) lies++;
        ItemStack carved = player.getInventory().removeItem(lies, 1);
        helper.assertTrue(com.trtr.clay.Clays.wetness(carved, helper.getLevel().getGameTime()) > 0 && com.trtr.clay.Clays.settle(carved, Long.MAX_VALUE), "Fresh from the knife it is damp, and dries");
        player.getInventory().setItem(20, carved); // out of the hand that held the blank

        // fired in the kiln it is a mould like any other
        helper.setBlock(POS, TRTRBlocks.KILN.get());
        KilnBlockEntity kiln = (KilnBlockEntity) helper.getBlockEntity(POS);
        kiln.insert(carved.copy());
        for (int fuel = 0; fuel < 3; fuel++) kiln.addFuel(FurnaceFuel.CHARCOAL);
        kiln.ignite();
        for (int second = 0; second < 120; second++) kiln.stepSecond();
        helper.assertTrue(kiln.getItem(2).is(CastShape.SWORD.mold()), "The kiln fires it: " + kiln.getItem(2));

        // with the blade it casts, the next is pressed: on the table or with both hands, and all of them are the same thing
        ItemStack blade = new ItemStack(CastShape.SWORD.head());
        player.setItemInHand(InteractionHand.MAIN_HAND, others);
        menu = open(helper, player);
        menu.setCarried(blade);
        click(menu, player, MoldMenu.CLAY);
        helper.assertTrue(menu.finished() && menu.getCarried() == blade && blade.getCount() == 1, "The blade leaves its outline and is not used up");
        menu.setCarried(ItemStack.EMPTY);
        click(menu, player, MoldMenu.CLAY);
        player.closeContainer();
        player.setItemInHand(InteractionHand.OFF_HAND, blade);
        player.getMainHandItem().use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (com.trtr.clay.Clays.settle(player.getInventory().getItem(slot), Long.MAX_VALUE)) com.trtr.haulage.Carried.regroup(player, slot);
        }
        helper.assertTrue(count(player, raw) == 3 && carved.getCount() == 3 && count(player, blank) == 1, "Dry, carved and pressed moulds stack: " + carved);

        // whoever drops off the line leaves his work at his feet: his pockets are saved by then
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        menu = open(helper, player);
        scrape(menu, player, 0);
        player.disconnect();
        menu.removed(player);
        helper.assertTrue(count(player, blank) == 0, "Nothing goes into pockets that are saved already");
        helper.assertTrue(helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, player.getBoundingBox().inflate(3),
                item -> item.getItem().has(MoldModule.CARVED_CLAY.get())).size() == 1, "The carved blank lies on the ground");
        player.getServer().getPlayerList().remove(player);
        helper.succeed();
    }
}
