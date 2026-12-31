package com.trtr;

import static com.trtr.SettlerGameTests.assign;
import static com.trtr.SettlerGameTests.civ;
import static com.trtr.SettlerGameTests.finish;

import com.trtr.forge.ForgeHearthBlockEntity;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.ToolKind;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.ironworks.IronworksModule;
import com.trtr.process.SteamRules;
import com.trtr.rockbreak.RockBreakModule;
import com.trtr.settler.FlagBlock;
import com.trtr.settler.Mastery;
import com.trtr.settler.MineFlagBlock;
import com.trtr.settler.Profession;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import com.trtr.settler.Settlements;
import com.trtr.settler.Store;
import com.trtr.settler.WorkOrderItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 真实寻路下的整轮工作：没有 {@code workStep}，工人自己走、自己等、自己回仓库。
 * 场景是 26×14×26 的院子：y 0～7 是岩石和土，人站在 y 8。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class SettlerWalkGameTests {
    private static final int GROUND = 8;
    private static final BlockPos FLAG = at(3, 2);
    private static final BlockPos BARREL = at(2, 2);

    private static BlockPos at(int x, int z) {
        return new BlockPos(x, GROUND, z);
    }

    private static void fill(GameTestHelper helper, BlockPos from, BlockPos to, Block block) {
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) helper.setBlock(pos, block);
    }

    /** Ground, a hut round the store with a wooden door in it, and a settlement over the whole yard. */
    private static Settlement yard(GameTestHelper helper, FakePlayer owner, ItemStack... goods) {
        ServerLevel level = helper.getLevel();
        level.setDayTime(1000);
        fill(helper, new BlockPos(0, 0, 0), new BlockPos(25, GROUND - 2, 25), Blocks.STONE);
        fill(helper, new BlockPos(0, GROUND - 1, 0), new BlockPos(25, GROUND - 1, 25), Blocks.DIRT);
        for (int i = 0; i <= 6; i++) {
            for (BlockPos foot : new BlockPos[] {at(6, i), at(i, 6)}) fill(helper, foot, foot.above(1), Blocks.OAK_PLANKS);
        }
        var door = Blocks.OAK_DOOR.defaultBlockState().setValue(net.minecraft.world.level.block.DoorBlock.FACING, Direction.EAST);
        helper.setBlock(at(6, 3), door);
        helper.setBlock(at(6, 3).above(), door.setValue(net.minecraft.world.level.block.DoorBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        Settlement settlement = Settlements.found(level, helper.absolutePos(at(12, 12)), owner.getUUID());
        settlement.setRadius(18);
        com.trtr.environment.Pollution.clear(level, new net.minecraft.world.level.ChunkPos(helper.absolutePos(at(12, 12))));
        for (BlockPos flag : java.util.List.copyOf(settlement.storageFlags())) settlement.removeStorage(flag);
        helper.setBlock(BARREL, Blocks.BARREL);
        helper.setBlock(BARREL.south(2), Blocks.BARREL);
        helper.setBlock(FLAG, SettlerModule.STORAGE_FLAG.get());
        settlement.addStorage(helper.absolutePos(FLAG));
        BarrelBlockEntity barrel = helper.getBlockEntity(BARREL);
        int slot = 0;
        for (ItemStack stack : goods) barrel.setItem(slot++, stack);
        return settlement;
    }

    private static int stored(GameTestHelper helper, Settlement settlement, java.util.function.Predicate<ItemStack> what) {
        return Store.count(helper.getLevel(), settlement, what);
    }

    private static SettlerEntity hire(GameTestHelper helper, FakePlayer owner, Settlement settlement, Profession trade, BlockPos station) {
        SettlerEntity settler = Settlements.spawnSettler(helper.getLevel(), settlement, helper.absolutePos(at(10, 6)));
        Mastery.grant(helper.getLevel(), owner.getUUID(), trade.id());
        owner.setPos(helper.absolutePos(station).getCenter());
        var refusal = assign(helper, owner, settler, station);
        helper.assertTrue(refusal == null && settler.profession() == trade, trade.id() + " refused: "
                + (refusal == null ? "taken for " + settler.profession() : refusal.getString()));
        return settler;
    }

    private static String where(GameTestHelper helper, SettlerEntity... settlers) {
        StringBuilder text = new StringBuilder();
        for (SettlerEntity settler : settlers) {
            text.append(settler.profession() == null ? "idle" : settler.profession().id()).append(" at ")
                    .append(settler.blockPosition().subtract(helper.absolutePos(BlockPos.ZERO)).toShortString()).append(" carrying ")
                    .append(settler.inventory().getItems().stream().filter(stack -> !stack.isEmpty()).toList())
                    .append(" health ").append(settler.getHealth()).append("; ");
        }
        for (BlockPos barrel : new BlockPos[] {BARREL, BARREL.south(2)}) {
            BarrelBlockEntity store = helper.getBlockEntity(barrel);
            text.append(barrel.toShortString()).append(": ");
            for (int slot = 0; slot < store.getContainerSize(); slot++) {
                if (!store.getItem(slot).isEmpty()) text.append(store.getItem(slot)).append(' ');
            }
        }
        return text.toString();
    }

    /** 五个行当各走一趟：绕墙、开门、爬梯子上台、下竖井，做完一轮把东西送回仓库。 */
    @GameTest(template = "yard", batch = "settler_yard", timeoutTicks = 9000)
    public static void fiveTradesWalkToTheirStationsWorkARoundAndBringItHome(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer owner = SettlerGameTests.player(helper, "yard-owner");
        civ(helper, 6);
        Settlement settlement = yard(helper, owner, new ItemStack(ToolKind.HAMMER.tool()), new ItemStack(ForgeModule.IRON_TONGS.get()),
                new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get(), 2), new ItemStack(Items.CHARCOAL, 64), new ItemStack(Items.WATER_BUCKET),
                new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.WATER_BUCKET), new ItemStack(IronworksModule.WATER_GAUGE.get()),
                new ItemStack(IronworksModule.SAFETY_VALVE.get()), new ItemStack(Items.COPPER_INGOT), new ItemStack(ToolKind.PICKAXE.tool()),
                new ItemStack(Items.LADDER, 8), new ItemStack(TRTRItems.STONE_HAMMER.get()), new ItemStack(RockBreakModule.WOODEN_WEDGE.get(), 4),
                new ItemStack(RockBreakModule.COPPER_CHISEL.get()), com.trtr.fluid.WaterPails.fullWooden(), new ItemStack(Items.BREAD, 64));

        // The smithy: hearth and anvil behind an L of wall; he must not try to walk through his own anvil.
        BlockPos hearth = at(21, 3);
        BlockPos anvil = at(21, 5);
        helper.setBlock(hearth, ForgeModule.FORGE_HEARTH.get());
        helper.setBlock(anvil, ForgeModule.IRON_ANVIL.get());
        for (int i = 0; i <= 8; i++) fill(helper, at(17, i), at(17, i).above(1), Blocks.STONE_BRICKS);
        for (int x = 17; x <= 23; x++) fill(helper, at(x, 8), at(x, 8).above(1), Blocks.STONE_BRICKS);
        // The boiler house: walled on three sides, open to the far side.
        BlockPos boiler = at(21, 20);
        helper.setBlock(boiler, IronworksModule.COPPER_BOILER.get());
        for (int i = 17; i <= 23; i++) {
            fill(helper, at(i, 17), at(i, 17).above(1), Blocks.STONE_BRICKS);
            fill(helper, at(17, i), at(17, i).above(1), Blocks.STONE_BRICKS);
        }
        // The lathe loft, three blocks up a ladder.
        fill(helper, at(10, 20), at(12, 22).above(2), Blocks.OAK_PLANKS);
        for (int y = 0; y < 3; y++) {
            helper.setBlock(at(13, 21).above(y), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST));
        }
        BlockPos lathe = at(10, 21).above(3);
        helper.setBlock(lathe, IronworksModule.TREADLE_LATHE.get());
        // The mine: a winze to be sunk six blocks, with one slice to drive at the bottom before bedrock stops him.
        BlockPos mine = at(3, 14);
        helper.setBlock(mine, SettlerModule.MINE_FLAG.get().defaultBlockState().setValue(FlagBlock.FACING, Direction.SOUTH)
                .setValue(MineFlagBlock.WAY, MineFlagBlock.Way.SINK));
        fill(helper, new BlockPos(0, 1, 17), new BlockPos(6, 5, 17), Blocks.BEDROCK);
        // The quarry: one block of sandstone behind a wall.
        BlockPos quarry = at(12, 12);
        helper.setBlock(quarry, SettlerModule.QUARRY_FLAG.get());
        helper.setBlock(at(13, 13), Blocks.SANDSTONE);
        for (int x = 8; x <= 15; x++) fill(helper, at(x, 10), at(x, 10).above(1), Blocks.STONE_BRICKS);

        SettlerEntity smith = hire(helper, owner, settlement, Professions.SMITH, hearth);
        smith.giveSheet(WorkOrderItem.of("forge/hoe_head"));
        SettlerEntity stoker = hire(helper, owner, settlement, Professions.STOKER, boiler);
        SettlerEntity machinist = hire(helper, owner, settlement, Professions.MACHINIST, lathe);
        machinist.giveSheet(WorkOrderItem.of("machine/turned_bushing"));
        SettlerEntity miner = hire(helper, owner, settlement, Professions.MINER, mine);
        SettlerEntity mason = hire(helper, owner, settlement, Professions.MASON, quarry);

        helper.startSequence().thenWaitUntil(() -> {
            String now = where(helper, smith, stoker, machinist, miner, mason);
            helper.assertTrue(stored(helper, settlement, stack -> stack.is(ToolKind.HOE.head())) == 1, "No hoe head yet (fire " + ((ForgeHearthBlockEntity) helper.getBlockEntity(hearth)).temperature() + " K): " + now);
            BoilerBlockEntity boiling = helper.getBlockEntity(boiler);
            helper.assertTrue(boiling.boiler().waterFraction() >= 0.5 && boiling.hasWaterGauge() && boiling.boiler().safetyValve()
                    && stored(helper, settlement, stack -> stack.is(Items.BUCKET)) >= 1, "The boiler is not in steam: " + now);
            helper.assertTrue(stored(helper, settlement, stack -> stack.is(IronworksModule.TURNED_BUSHING.get())) == 1, "No bushing yet: " + now);
            for (int side = 2; side <= 4; side++) helper.assertBlockPresent(Blocks.AIR, new BlockPos(side, 2, 16));
            helper.assertTrue(stored(helper, settlement, stack -> stack.is(ToolKind.PICKAXE.tool())) == 1 && miner.getY() > helper.absolutePos(at(0, 0)).getY() - 1,
                    "The miner is not home from the new level: " + now);
            helper.assertTrue(stored(helper, settlement, stack -> stack.is(RockBreakModule.SQUARED_STONE.get())) == 1, "No squared stone yet: " + now);
        }).thenExecute(() -> finish(helper, settlement));
    }

    /**
     * 要命的两行：矿工打眼放炮（清场、躲炮、等烟、再进去清碎石，人不受伤），
     * 司炉看着水位计撤火（水快干了又没水可添），有了水再升火。
     */
    @GameTest(template = "yard", batch = "settler_shots", timeoutTicks = 12000)
    public static void minerBlastsGraniteFromCoverAndStokerDrawsTheFireAtLowWater(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer owner = SettlerGameTests.player(helper, "shot-owner");
        civ(helper, 6);
        Settlement settlement = yard(helper, owner, new ItemStack(RockBreakModule.DRILL_STEEL.get()), new ItemStack(RockBreakModule.BLACK_POWDER.get(), 3),
                new ItemStack(RockBreakModule.FUSE.get(), 24), new ItemStack(Items.CLAY_BALL, 4), new ItemStack(Items.TORCH, 4),
                new ItemStack(TRTRItems.STONE_HAMMER.get()), new ItemStack(TRTRItems.STONE_HAMMER.get()), new ItemStack(TRTRItems.STONE_HAMMER.get()),
                new ItemStack(ToolKind.SHOVEL.tool()), new ItemStack(Items.CHARCOAL, 32), new ItemStack(Items.BREAD, 64));
        // A granite outcrop two blocks high and one thick, open behind: one shot, then the hammer for what is left.
        BlockPos mine = at(12, 15);
        helper.setBlock(mine, SettlerModule.MINE_FLAG.get().defaultBlockState().setValue(FlagBlock.FACING, Direction.SOUTH));
        fill(helper, at(11, 16), at(13, 16).above(1), Blocks.GRANITE);
        BlockPos pot = at(20, 5);
        helper.setBlock(pot, IronworksModule.COPPER_BOILER.get());
        BoilerBlockEntity boiler = helper.getBlockEntity(pot);
        owner.setPos(helper.absolutePos(pot).getCenter());
        boiler.use(owner, net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(IronworksModule.WATER_GAUGE.get()));
        boiler.boiler().setSafetyValve(true);
        boiler.boiler().addWater(0.05 * SteamRules.WATER_CAPACITY_MB, true);
        boiler.boiler().addFuel(1.0e9);
        boiler.boiler().ignite();

        SettlerEntity miner = hire(helper, owner, settlement, Professions.MINER, mine);
        SettlerEntity stoker = hire(helper, owner, settlement, Professions.STOKER, pot);
        helper.startSequence().thenWaitUntil(() -> {
            helper.assertTrue(!boiler.boiler().lit(), "Five per cent in the glass and no water to be had: he must draw the fire; "
                    + where(helper, stoker));
            helper.assertTrue(Profession.reported(stoker).equals("message.trtr.stoker_no_water"), "and say why");
        }).thenExecute(() -> {
            BarrelBlockEntity barrel = helper.getBlockEntity(BARREL.south(2));
            barrel.setItem(0, new ItemStack(Items.WATER_BUCKET));
            barrel.setItem(1, new ItemStack(Items.WATER_BUCKET));
        }).thenWaitUntil(() -> {
            helper.assertTrue(boiler.boiler().lit() && boiler.boiler().waterFraction() >= 0.5, "With water he fills it and lights up again: "
                    + boiler.boiler().waterFraction() + "; " + where(helper, stoker));
        }).thenWaitUntil(() -> {
            String now = where(helper, miner);
            helper.assertTrue(stored(helper, settlement, stack -> stack.is(RockBreakModule.BLACK_POWDER.get())) < 3, "No shot charged yet: " + now);
            for (BlockPos pos : BlockPos.betweenClosed(at(11, 16), at(13, 16).above(1))) helper.assertBlockPresent(Blocks.AIR, pos);
            helper.assertTrue(stored(helper, settlement, stack -> stack.is(TRTRItems.LOOSE_STONE.get())) >= 32, "The rubble is not in the store yet: " + now);
            helper.assertTrue(miner.getHealth() == miner.getMaxHealth() && miner.offWorkDays() == 0 && !miner.injuredToday(), "He was in cover: " + now);
        }).thenExecute(() -> {
            boiler.boiler().extinguish();
            finish(helper, settlement);
        });
    }
}
