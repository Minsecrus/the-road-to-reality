package com.trtr;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.block.BellowsBlock;
import com.trtr.component.Compositions;
import com.trtr.lime.AnnealingOvenBlockEntity;
import com.trtr.lime.BlowpipeItem;
import com.trtr.lime.FurnaceCoreBlock;
import com.trtr.lime.GlassFurnaceBlockEntity;
import com.trtr.lime.Glassware;
import com.trtr.lime.KilnHearthBlockEntity;
import com.trtr.scene.LimeMenu;
import com.trtr.scene.LimeState;
import com.trtr.scene.ScenePayloads;
import net.minecraft.server.level.ServerPlayer;
import com.trtr.lime.LimeEvents;
import com.trtr.lime.LimeModule;
import com.trtr.lime.MortarSetting;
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

    /** Use the main-hand item on the block at the given position; an empty hand sneaks, so that it takes out what is done instead of opening the screen. */
    private static void use(GameTestHelper helper, FakePlayer player, ItemStack held, BlockPos relative) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.setShiftKeyDown(held.isEmpty());
        BlockState state = helper.getBlockState(relative);
        BlockHitResult hit = hit(helper, relative, Direction.NORTH);
        var result = state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        if (result == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            state.useWithoutItem(helper.getLevel(), player, hit);
        }
        player.setShiftKeyDown(false);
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

    /** 砂浆按钟点硬化：没人看着、区块没跑也照样干；泡水就停，水退了从头算；生灰砂浆永远不干。 */
    @GameTest(template = "empty")
    public static void mortarSetsByTheClockWhoeverIsLooking(GameTestHelper helper) {
        var level = helper.getLevel();
        long now = level.getGameTime();
        BlockState wet = mortared(false, false);
        KilnHearthBlockEntity kiln = build(helper, LimeModule.KILN_HEARTH.get(), wet);
        List<BlockPos> walls = BlockPos.betweenClosedStream(new BlockPos(0, 0, 0), new BlockPos(8, 8, 8)).map(BlockPos::immutable)
                .filter(pos -> helper.getBlockState(pos).is(LimeModule.MORTARED_BRICKS.get())).toList();
        // Laid long ago, in a chunk nobody has ticked since: the blocks still look wet, and the furnace already holds.
        for (BlockPos pos : walls) MortarSetting.lay(level, helper.absolutePos(pos), null, now - LimeRules.MORTAR_CURE_TICKS + 1);
        kiln.markStructureDirty();
        helper.assertTrue(kiln.scan().valid() && !kiln.scan().mortared(), "One tick short of ten minutes");
        for (BlockPos pos : walls) MortarSetting.lay(level, helper.absolutePos(pos), null, now - LimeRules.MORTAR_CURE_TICKS);
        kiln.markStructureDirty();
        helper.assertTrue(kiln.scan().mortared(), "Ten minutes: every joint at once");
        BlockPos joint = walls.getFirst();
        helper.assertBlockProperty(joint, MasonryTags.CURED, false);
        helper.getBlockState(joint).randomTick(level, helper.absolutePos(joint), level.getRandom());
        helper.assertBlockProperty(joint, MasonryTags.CURED, true);

        // The trowel starts the clock; water holds it, and it starts again from nothing when the water is gone.
        FakePlayer player = player(helper);
        BlockPos brick = new BlockPos(7, 1, 7);
        BlockPos at = helper.absolutePos(brick);
        helper.setBlock(brick, Blocks.BRICKS);
        ItemStack mortar = new ItemStack(LimeModule.LIME_MORTAR.get(), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, mortar);
        mortar.useOn(new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND, hit(helper, brick, Direction.UP)));
        helper.assertTrue(mortar.getCount() == 1 && !helper.getBlockState(brick).getValue(MasonryTags.CURED), "Pointed, and wet");
        long due = now + LimeRules.MORTAR_CURE_TICKS;
        helper.setBlock(brick.above(), Blocks.WATER);
        MortarSetting.settle(level, at, helper.getBlockState(brick), due);
        helper.assertBlockProperty(brick, MasonryTags.CURED, false);
        helper.setBlock(brick.above(), Blocks.AIR);
        MortarSetting.settle(level, at, helper.getBlockState(brick), due - 1);
        helper.assertBlockProperty(brick, MasonryTags.CURED, false);
        MortarSetting.settle(level, at, helper.getBlockState(brick), due);
        helper.assertBlockProperty(brick, MasonryTags.CURED, true);

        // Mortar of unaged putty never sets: its joint bursts and leaves the brick dry-laid.
        helper.setBlock(brick, Blocks.BRICKS);
        ItemStack raw = new ItemStack(LimeModule.RAW_LIME_MORTAR.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, raw);
        raw.useOn(new net.minecraft.world.item.context.UseOnContext(player, InteractionHand.MAIN_HAND, hit(helper, brick, Direction.UP)));
        MortarSetting.settle(level, at, helper.getBlockState(brick), due * 2);
        helper.assertBlockProperty(brick, MasonryTags.CURED, false);
        helper.getBlockState(brick).tick(level, at, level.getRandom());
        helper.assertBlockPresent(Blocks.BRICKS, brick);
        helper.succeed();
    }

    /**
     * 漏斗架在窑口上：窑照样成立、照样敞口，石灰岩和木炭一件不少地下去。火种只放三块炭，没人管也烧得下去；
     * 漏斗空了火灭了，窑口又被人扔满了石头，再来一漏斗炭、一支火把，照样救得回来。
     */
    @GameTest(template = "empty")
    public static void aHopperOnTheMouthChargesTheShaft(GameTestHelper helper) {
        KilnHearthBlockEntity kiln = build(helper, LimeModule.KILN_HEARTH.get(), Blocks.BRICKS.defaultBlockState());
        var top = kiln.scan().interior().stream().max(java.util.Comparator.comparingInt(com.trtr.multiblock.MasonryScan.Pos::y)).orElseThrow();
        BlockPos mouth = new BlockPos(top.x(), top.y() + 1, top.z());
        helper.getLevel().setBlockAndUpdate(mouth, Blocks.HOPPER.defaultBlockState());
        net.minecraft.world.level.block.entity.HopperBlockEntity hopper = (net.minecraft.world.level.block.entity.HopperBlockEntity) helper.getLevel().getBlockEntity(mouth);
        hopper.setItem(0, new ItemStack(LimeModule.LIMESTONE_ITEM.get(), 12));
        hopper.setItem(1, new ItemStack(Items.CHARCOAL, 4));
        helper.assertTrue(kiln.scan().valid() && kiln.scan().openTop(), "Still an open shaft: " + kiln.scan().failure());
        run(kiln, 30, false);
        int left = hopper.getItem(0).getCount() + hopper.getItem(1).getCount();
        helper.assertTrue(left < 16 && kiln.column().size() + kiln.fuelCount() == 16 - left && hopper.getItem(1).getCount() < 4,
                "Laid in layers: " + kiln.column() + " over " + kiln.fuelCount() + ", left " + left);

        for (int i = 0; i < 2; i++) kiln.addFuel(FurnaceFuel.CHARCOAL);
        helper.assertTrue(kiln.ignite(), "It lights");
        int lime = 0;
        for (int minute = 0; minute < 40; minute++) {
            hopper.setItem(0, new ItemStack(LimeModule.LIMESTONE_ITEM.get(), 64));
            hopper.setItem(1, new ItemStack(Items.CHARCOAL, 64));
            run(kiln, 60, false);
            for (ItemStack out = kiln.extractItem(64, false); !out.isEmpty(); out = kiln.extractItem(64, false)) {
                helper.assertTrue(out.is(LimeModule.QUICKLIME.get()), "Nothing half-burnt comes out: " + out);
                lime += out.getCount();
            }
            helper.assertTrue(kiln.isLit(), "Nobody tends it and it burns on: out after " + minute + " min, " + kiln.temperature() + " K, " + kiln.column());
        }
        helper.assertTrue(lime > 20, "Forty minutes of lime: " + lime);

        hopper.clearContent();
        run(kiln, 3600, false);
        helper.assertTrue(!kiln.isLit() && kiln.fuelCount() == 0, "No more charcoal, no more fire");
        while (kiln.chargeColumn(new ItemStack(LimeModule.LIMESTONE_ITEM.get()))) {}
        hopper.setItem(0, new ItemStack(Items.CHARCOAL, 64));
        run(kiln, 30, false);
        helper.assertTrue(kiln.fuelCount() > 0 && kiln.ignite(), "Charcoal finds its way down a shaft full of stone: " + kiln.fuelCount());
        while (!kiln.extractItem(64, false).isEmpty()) {}
        for (int minute = 0; minute < 25 && kiln.extractItem(64, true).isEmpty(); minute++) run(kiln, 60, false);
        helper.assertTrue(kiln.isLit() && kiln.extractItem(64, true).is(LimeModule.QUICKLIME.get()), "Lit again it makes lime again: " + kiln.temperature() + " K");
        helper.succeed();
    }

    private static void touch(ServerPlayer player, int part, int button, ItemStack carried) {
        LimeMenu menu = (LimeMenu) player.containerMenu;
        menu.setCarried(carried);
        menu.act(player, new ScenePayloads.Act(menu.containerId, part, button, false, 0, new byte[0]));
        menu.broadcastChanges();
    }

    /** 一柱石灰只用界面烧成：说缺几块炭、多久落完都兑现；往后一直添着，烧一块石头用的炭也是牌子上写的那么多。 */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void aShaftIsBurntFromTheScreen(GameTestHelper helper) {
        KilnHearthBlockEntity kiln = build(helper, LimeModule.KILN_HEARTH.get(), Blocks.BRICKS.defaultBlockState());
        ServerPlayer player = TestPlayers.survivor(helper, "lime-screen");
        player.setPos(Vec3.atBottomCenterOf(helper.absolutePos(CORE.offset(0, 0, -2))));
        player.getInventory().setItem(20, new ItemStack(Items.TORCH));
        player.getInventory().setItem(9, new ItemStack(Items.CHARCOAL, 64));
        helper.assertTrue(kiln.open(player) && player.containerMenu instanceof LimeMenu, "An empty hand opens the kiln");
        LimeMenu menu = (LimeMenu) player.containerMenu;
        ItemStack stone = new ItemStack(LimeModule.LIMESTONE_ITEM.get(), 64), charcoal = new ItemStack(Items.CHARCOAL, 64);

        touch(player, LimeMenu.COLUMN, 1, stone);
        helper.assertTrue(kiln.columnSize() == 1 && stone.getCount() == 63, "The right button lays one");
        touch(player, LimeMenu.COLUMN, 0, stone);
        touch(player, LimeMenu.COLUMN, 0, charcoal);
        helper.assertTrue(kiln.columnSize() == 12 && stone.getCount() == 60 && charcoal.getCount() == 56, "The left button lays two of charcoal to a stone: " + kiln.column());
        touch(player, LimeMenu.COLUMN, 0, ItemStack.EMPTY);
        helper.assertTrue(kiln.columnSize() == 11, "A cold kiln gives the top piece back");
        touch(player, LimeMenu.COLUMN, 0, charcoal);

        com.trtr.process.LimeTrial<ItemStack> trial = com.trtr.lime.LimePieces.trial();
        var plan = LimeState.read(menu.lime().write(helper.getLevel().registryAccess()), helper.getLevel().registryAccess()).column(trial);
        helper.assertTrue(plan.through() && plan.missing() > 0, "A cold kiln wants more charcoal than the burden has: " + plan);
        menu.setCarried(ItemStack.EMPTY);
        menu.quickMoveStack(player, 0);
        helper.assertTrue(kiln.fuelCount() == plan.missing(), "Shift-click adds just what is missing: " + kiln.fuelCount() + ", " + plan);
        plan = menu.lime().column(trial);
        helper.assertTrue(plan.missing() == 0, "and then nothing is: " + plan);
        touch(player, LimeMenu.FIRE, 0, ItemStack.EMPTY);
        helper.assertTrue(kiln.isLit(), "Lit with the torch that is carried");
        int seconds = 0;
        for (; kiln.isLit() && kiln.drawnCount() < 4 && seconds < 3600; seconds++) kiln.stepSecond();
        helper.assertTrue(Math.abs(seconds - plan.seconds()) <= 3, "Down as soon as foretold: " + seconds + " s, " + plan);
        touch(player, LimeMenu.LIME, 0, ItemStack.EMPTY);
        helper.assertTrue(player.getInventory().countItem(LimeModule.QUICKLIME.get()) == 4, "Four pieces of lime");

        // Kept full from now on: count the charcoal that goes in, after one column to settle down.
        var thrift = trial.thrift(kiln.columnCapacity(), kiln.openParams());
        helper.assertTrue(thrift.once() > 1.3 * thrift.going(), "Going cold between columns costs charcoal: " + thrift);
        int laid = 0, from = 0;
        double before = 0;
        for (int next = 0; kiln.drawnCount() < 16; seconds++) {
            for (; kiln.columnSize() < kiln.columnCapacity(); next++) {
                boolean isStone = next % 3 == 0;
                touch(player, LimeMenu.COLUMN, 1, new ItemStack(isStone ? LimeModule.LIMESTONE_ITEM.get() : Items.CHARCOAL));
                if (!isStone) laid++;
            }
            kiln.stepSecond();
            helper.assertTrue(kiln.isLit() && seconds < 9000, "It burns on");
            if (from == 0 && kiln.drawnCount() >= 4) {
                from = kiln.drawnCount();
                before = laid - inKiln(kiln);
            }
        }
        double each = (laid - inKiln(kiln) - before) / (kiln.drawnCount() - from);
        helper.assertTrue(Math.abs(each - thrift.going()) < 0.35, "As much charcoal to a stone as the board says: " + each + ", " + thrift);

        // The shelves work slot by slot, as in the pottery kiln.
        ItemStack crocks = new ItemStack(LimeModule.RAW_CROCK.get(), 3);
        touch(player, 4, 0, crocks);
        helper.assertTrue(kiln.wareAt(4).getCount() == 3 && crocks.isEmpty(), "Set down where it was pointed");
        touch(player, 4, 1, ItemStack.EMPTY);
        helper.assertTrue(kiln.wareAt(4).getCount() == 2, "The right button takes one");
        kiln.dropContents();
        player.closeContainer();
        helper.succeed();
    }

    /** 窑里还没烧的炭，块。 */
    private static double inKiln(KilnHearthBlockEntity kiln) {
        return kiln.fuelCount() + (kiln.furnace().burning() == null ? 0 : kiln.furnace().left()) + kiln.column().stream().filter(piece -> piece.is(Items.CHARCOAL)).count();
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
        fuel(helper, player, CORE, Items.CHARCOAL, 16);
        use(helper, player, new ItemStack(Items.TORCH), CORE);

        // Natural draught: a little under 1400 K. Chamotte and the lead glaze are done; nothing that needs 1500 K is.
        run(kiln, 300, false);
        helper.assertTrue(kiln.temperature() > 1350 && kiln.temperature() < 1420, "Natural draught: " + kiln.temperature());
        fuel(helper, player, CORE, Items.CHARCOAL, 20);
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
        helper.getBlockState(bellows).useWithoutItem(helper.getLevel(), player, hit(helper, bellows, Direction.UP));
        helper.assertTrue(kiln.furnace().blastSeconds() == 5, "One pump, five seconds of blast");
        run(kiln, 100, true);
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
        fuel(helper, player, CORE, Items.CHARCOAL, 16);
        use(helper, player, new ItemStack(Items.TORCH), CORE);

        ItemStack pipe = new ItemStack(LimeModule.BLOWPIPE.get());
        run(furnace, 200, false);
        helper.assertTrue(!furnace.ready() && furnace.glass().contains(com.trtr.chem.LimeChemistry.POTASSIUM_SILICATE), "The alkali has taken the sand, but it is too cold to work at " + furnace.temperature() + ": " + furnace.glass().asMap());
        use(helper, player, pipe, CORE);
        helper.assertTrue(!BlowpipeItem.hasGather(pipe), "Nothing to gather yet");
        fuel(helper, player, CORE, Items.CHARCOAL, 8);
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
}
