package com.trtr;

import static com.trtr.SettlerGameTests.assign;
import static com.trtr.SettlerGameTests.civ;
import static com.trtr.SettlerGameTests.finish;

import java.util.ArrayList;
import java.util.List;

import com.trtr.block.FirewoodStackBlock;
import com.trtr.bronze.BronzeModule;
import com.trtr.bronze.JarItem;
import com.trtr.process.DressingSubstances;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.chemworks.ChemWorksModule;
import com.trtr.component.Compositions;
import com.trtr.dressing.DressingModule;
import com.trtr.electric.BatteryBlockEntity;
import com.trtr.electric.ConductorBlockEntity;
import com.trtr.electric.ElectricModule;
import com.trtr.fluid.FluidItems;
import com.trtr.forge.Blooms;
import com.trtr.forge.ForgeHearthBlockEntity;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.ToolKind;
import com.trtr.forge.Workpieces;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.ironworks.IronworksModule;
import com.trtr.knowledge.KnowledgeModule;
import com.trtr.life.LifeBlockEntities.VatBlockEntity;
import com.trtr.life.LifeItems;
import com.trtr.life.LifeModule;
import com.trtr.lime.AnnealingOvenBlockEntity;
import com.trtr.lime.GlassFurnaceBlockEntity;
import com.trtr.lime.Glassware;
import com.trtr.lime.KilnHearthBlockEntity;
import com.trtr.lime.LimeModule;
import com.trtr.multiblock.MasonryTags;
import com.trtr.power.PowerModule;
import com.trtr.power.WoodworkingBenchBlockEntity;
import com.trtr.process.Blasting;
import com.trtr.process.CharcoalHeap;
import com.trtr.process.GlassRules;
import com.trtr.process.SettlerRules;
import com.trtr.process.SteamRules;
import com.trtr.rockbreak.DrillHoleBlockEntity;
import com.trtr.rockbreak.RockBreakModule;
import com.trtr.settler.BlueprintItem;
import com.trtr.settler.Facilities;
import com.trtr.settler.FlagBlock;
import com.trtr.settler.Mastery;
import com.trtr.settler.MineFlagBlock;
import com.trtr.settler.Profession;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import com.trtr.settler.Settlements;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import com.trtr.settler.WorkOrderItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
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
        return settlement.store(helper.getLevel()).count(what);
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

    /** 五个行当各走一趟：绕墙、开门、爬梯子上台、下竖井，做完一轮把东西送回仓库。锻工手里只有一块铁坯：先锤成条，再打成锄头。 */
    @GameTest(template = "yard", batch = "settler_yard", timeoutTicks = 14000)
    public static void fiveTradesWalkToTheirStationsWorkARoundAndBringItHome(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer owner = SettlerGameTests.player(helper, "yard-owner");
        civ(helper, 6);
        ItemStack bloom = new ItemStack(ForgeModule.IRON_BLOOM.get());
        Workpieces.setComposition(bloom, Blooms.typical(25));
        Workpieces.setSlag(bloom, 5); // hammered most of the way: three welding blows are left
        Settlement settlement = yard(helper, owner, new ItemStack(ToolKind.HAMMER.tool()), new ItemStack(ForgeModule.IRON_TONGS.get()), bloom, new ItemStack(Items.CHARCOAL, 64), new ItemStack(Items.CHARCOAL, 64), new ItemStack(Items.WATER_BUCKET),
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
            helper.assertTrue(stored(helper, settlement, stack -> stack.is(ToolKind.HOE.head())) == 1, "No hoe head yet (fire " + ((ForgeHearthBlockEntity) helper.getBlockEntity(hearth)).temperature() + " K, " + ((ForgeHearthBlockEntity) helper.getBlockEntity(hearth)).fuelCount() + " charcoal, in it " + ((ForgeHearthBlockEntity) helper.getBlockEntity(hearth)).getPiece(0) + ", on the anvil " + ((com.trtr.forge.ForgeAnvilBlockEntity) helper.getBlockEntity(anvil)).piece() + "): " + now);
            BoilerBlockEntity boiling = helper.getBlockEntity(boiler);
            helper.assertTrue(boiling.boiler().waterFraction() >= 0.1 && boiling.hasWaterGauge() && boiling.boiler().safetyValve()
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
            for (int slot = 0; slot < 8; slot++) barrel.setItem(slot, new ItemStack(Items.WATER_BUCKET));
        }).thenWaitUntil(() -> {
            helper.assertTrue(boiler.boiler().lit() && boiler.boiler().waterFraction() >= 0.35, "With water he fills it and lights up again: "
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

    /**
     * 出了毛病的矿井、锅炉和电池：矿工接手一个刚哑的炮眼，等它凉了再点，掏水仓，把涌进来的水一桶桶提出去，空桶带回来；
     * 司炉撤火、用酸洗掉四成厚的水垢、软化硬水、再升火；电工换熔丝，给铅酸电池灌一陶罐酸，丹尼尔电池用乏了舀掉废液换新的。
     */
    @GameTest(template = "yard", batch = "settler_trouble", timeoutTicks = 13500)
    public static void aDudAFloodedDriveAScaledBoilerAndSpentCellsAreAllPutRight(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer owner = SettlerGameTests.player(helper, "trouble-owner");
        civ(helper, 8);
        ItemStack hydrochloric = jar(Solution.of(200, TRTRSubstances.byId("hydrochloric_acid"), 0.5));
        Solution strong = Solution.of(200, FluidSubstances.SULFURIC_ACID, 1.2);
        ItemStack sulfuric = jar(strong.scaled(JarItem.CAPACITY_MB / strong.volumeMb()));
        List<ItemStack> goods = new ArrayList<>(List.of(new ItemStack(RockBreakModule.FUSE.get(), 12), new ItemStack(Items.TORCH, 2),
                new ItemStack(ToolKind.PICKAXE.tool()), new ItemStack(ToolKind.SHOVEL.tool()), new ItemStack(Items.BUCKET), hydrochloric, sulfuric,
                new ItemStack(ChemWorksModule.SODA_ASH.get()), new ItemStack(Items.CHARCOAL, 16), new ItemStack(ElectricModule.FUSE_LINK.get()),
                ElectricModule.metal(Mixture.of(Heat.AMBIENT_K, ElectricSubstances.ZINC, 5))));
        for (int i = 0; i < 4; i++) goods.add(jar(Solution.of(240, FluidSubstances.COPPER_SULFATE, 0.3)));
        Settlement settlement = yard(helper, owner, goods.toArray(ItemStack[]::new));

        // A drive two slices long, below the water table, with somebody else's misfire in the face.
        BlockPos mine = at(12, 14);
        BlockPos sump = at(11, 15).below();
        fill(helper, at(11, 15).below(), at(13, 16).above(2), Blocks.STONE);
        fill(helper, at(11, 17), at(13, 17).above(1), Blocks.BEDROCK);
        // The water stands just under the floor of the drive: the sump is wet and he has to dig it, whether the shot breaks that stone or not.
        com.trtr.water.Waters.layTable(level, new net.minecraft.world.level.ChunkPos(helper.absolutePos(sump)), helper.absolutePos(mine).getY());
        helper.setBlock(mine, SettlerModule.MINE_FLAG.get().defaultBlockState().setValue(FlagBlock.FACING, Direction.SOUTH));
        BlockPos hole = at(12, 15);
        helper.setBlock(hole, RockBreakModule.DRILL_HOLE.get());
        DrillHoleBlockEntity dud = helper.getBlockEntity(hole);
        dud.addCharge();
        dud.addCharge();
        dud.tamp();
        dud.addFuse();
        dud.detonate(level, 0);
        long cold = level.getGameTime() + Blasting.DUD_TICKS;
        helper.onEachTick(() -> helper.assertTrue(level.getGameTime() >= cold || helper.getBlockState(hole).is(RockBreakModule.DRILL_HOLE.get()),
                "He poked at a live misfire"));
        // The boiler: hard water, scale two fifths thick, and the fire burning.
        BlockPos pot = at(20, 5);
        helper.setBlock(pot, IronworksModule.COPPER_BOILER.get());
        BoilerBlockEntity boiler = helper.getBlockEntity(pot);
        boiler.boiler().restore(SteamRules.WATER_CAPACITY_MB - 300, boiler.boiler().drumJoules(), 2.0e7, 0, 0.42, true, true, true, 0);
        // The battery room.
        BlockPos daniell = at(20, 12);
        BlockPos leadAcid = at(20, 14);
        BlockPos fuseBox = at(20, 16);
        helper.setBlock(daniell, ElectricModule.DANIELL_CELL.get());
        helper.setBlock(leadAcid, ElectricModule.LEAD_ACID_BATTERY.get());
        helper.setBlock(fuseBox, ElectricModule.FUSE_BOX.get());
        BatteryBlockEntity cell = helper.getBlockEntity(daniell);
        cell.pour(Solution.of(1000, ElectricSubstances.ZINC_SULFATE, 1.2));
        BatteryBlockEntity battery = helper.getBlockEntity(leadAcid);
        ConductorBlockEntity fuse = helper.getBlockEntity(fuseBox);
        fuse.trip(com.trtr.electric.Faults.Cause.OVERLOAD);

        SettlerEntity miner = hire(helper, owner, settlement, Professions.MINER, mine);
        SettlerEntity stoker = hire(helper, owner, settlement, Professions.STOKER, pot);
        SettlerEntity electrician = hire(helper, owner, settlement, Professions.ELECTRICIAN, daniell);
        helper.startSequence().thenWaitUntil(() -> {
            String now = where(helper, miner, stoker, electrician);
            helper.assertTrue(boiler.boiler().lit() && boiler.boiler().scale() < 0.01 && !boiler.boiler().hardWater(), "Not washed and softened: scale " + boiler.boiler().scale() + ", water " + boiler.boiler().waterMb() + ", fuel " + boiler.boiler().fuelJoules() + ", " + Profession.reported(stoker) + "; " + now);
            helper.assertTrue(!fuse.isOpen() && battery.isFilled() && cell.zincMol() == 5
                    && cell.solution().solutes().amountOf(FluidSubstances.COPPER_SULFATE) > 0.25, "The cells: " + cell.status().getString() + "; " + now);
            for (BlockPos pos : BlockPos.betweenClosed(at(11, 15), at(13, 16).above(1))) helper.assertBlockPresent(Blocks.AIR, pos);
            helper.assertBlockPresent(Blocks.AIR, sump);
            helper.assertTrue(miner.carriedCount() == 0 && miner.getHealth() == miner.getMaxHealth(), "The drive is not done: " + now);
        }).thenExecute(() -> {
            helper.setBlock(sump, Blocks.WATER);
            helper.setBlock(at(13, 16), Blocks.WATER);
        }).thenWaitUntil(() -> {
            for (BlockPos pos : BlockPos.betweenClosed(at(10, 13).below(), at(14, 16).above(1))) {
                helper.assertTrue(helper.getBlockState(pos).getFluidState().isEmpty(), "Water at " + pos.toShortString() + "; " + where(helper, miner));
            }
            helper.assertTrue(stored(helper, settlement, stack -> stack.is(Items.BUCKET)) == 1, "The empty pail is not home: " + where(helper, miner));
        }).thenExecute(() -> {
            com.trtr.water.Waters.layTable(level, new net.minecraft.world.level.ChunkPos(helper.absolutePos(sump)), Double.NaN);
            boiler.boiler().extinguish();
            finish(helper, settlement);
        });
    }

    /** 炮眼装好了，旁边有人：歇着的、工位就在炮眼边上的都听见喊声走开；玩家不走，就不点，眼前写着他在等谁；玩家一走，炮就响，谁也没伤着。 */
    @GameTest(template = "yard", batch = "settler_shot", timeoutTicks = 4000)
    public static void nobodyIsBesideTheHoleWhenTheShotGoesOff(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer owner = SettlerGameTests.player(helper, "shot-owner");
        Settlement settlement = yard(helper, owner, new ItemStack(RockBreakModule.FUSE.get(), 12), new ItemStack(Items.TORCH, 2), new ItemStack(ToolKind.PICKAXE.tool()),
                new ItemStack(ToolKind.SHOVEL.tool()));
        BlockPos mine = at(12, 14), hole = at(12, 15), beside = at(14, 13);
        fill(helper, at(11, 15), at(13, 16).above(2), Blocks.STONE);
        fill(helper, at(11, 17), at(13, 17).above(1), Blocks.BEDROCK);
        helper.setBlock(mine, SettlerModule.MINE_FLAG.get().defaultBlockState().setValue(FlagBlock.FACING, Direction.SOUTH));
        helper.setBlock(hole, RockBreakModule.DRILL_HOLE.get());
        DrillHoleBlockEntity charge = helper.getBlockEntity(hole);
        charge.addCharge();
        charge.addCharge();
        charge.tamp();
        helper.setBlock(beside, SettlerModule.GATHER_FLAG.get());
        for (int z = 11; z <= 12; z++) helper.setBlock(at(14, z), TRTRBlocks.LOOSE_STONE.get());
        SettlerEntity miner = hire(helper, owner, settlement, Professions.MINER, mine), gatherer = hire(helper, owner, settlement, Professions.GATHERER, beside);
        SettlerEntity idle = Settlements.spawnSettler(level, settlement, helper.absolutePos(at(10, 14)));
        net.minecraft.server.level.ServerPlayer visitor = TestPlayers.survivor(helper, "shot-visitor");
        visitor.teleportTo(helper.absoluteVec(at(10, 15).getBottomCenter()).x, helper.absoluteVec(at(10, 15).getBottomCenter()).y, helper.absoluteVec(at(10, 15).getBottomCenter()).z);
        java.util.function.BooleanSupplier lit = () -> helper.getBlockState(hole).getOptionalValue(com.trtr.rockbreak.DrillHoleBlock.LIT).orElse(false);
        boolean[] fired = {false};
        helper.onEachTick(() -> {
            if (!lit.getAsBoolean()) return;
            fired[0] = true;
            for (SettlerEntity one : new SettlerEntity[] {gatherer, idle}) helper.assertTrue(one.distanceToSqr(helper.absoluteVec(hole.getCenter())) > 16, "Somebody is beside a burning fuse: " + where(helper, one));
        });
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(charge.fuse() > 0, "The hole is made ready: " + where(helper, miner)))
                .thenIdle(400)
                .thenExecute(() -> {
                    helper.assertTrue(!fired[0] && helper.getBlockState(hole).is(RockBreakModule.DRILL_HOLE.get()), "He lights nothing while the visitor stands there");
                    for (SettlerEntity one : new SettlerEntity[] {gatherer, idle}) {
                        helper.assertTrue(one.distanceToSqr(helper.absoluteVec(hole.getCenter())) > 25, "They have gone at his call: " + where(helper, one));
                    }
                    visitor.teleportTo(helper.absoluteVec(at(2, 20).getBottomCenter()).x, helper.absoluteVec(at(2, 20).getBottomCenter()).y, helper.absoluteVec(at(2, 20).getBottomCenter()).z);
                })
                .thenWaitUntil(() -> helper.assertTrue(fired[0] && !helper.getBlockState(hole).is(RockBreakModule.DRILL_HOLE.get()), "The shot goes off: " + where(helper, miner)))
                .thenExecute(() -> {
                    helper.assertTrue(visitor.getHealth() == visitor.getMaxHealth() && !gatherer.injuredToday() && !idle.injuredToday() && !miner.injuredToday(), "and nobody is hurt");
                    finish(helper, settlement);
                });
    }

    private static ItemStack jar(Solution content) {
        ItemStack jar = new ItemStack(BronzeModule.JAR.get());
        FluidItems.setContent(jar, content);
        return jar;
    }

    /** 田里、林子里、院子里的八个行当同时干活，共用一个仓库；料进多少，货出多少。 */
    @GameTest(template = "yard", batch = "settler_country", timeoutTicks = 9000)
    public static void eightCountryTradesShareOneStoreAndLoseNothing(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer owner = SettlerGameTests.player(helper, "country-owner");
        civ(helper, 4);
        Settlement settlement = yard(helper, owner, new ItemStack(Items.WHEAT_SEEDS, 8), new ItemStack(Items.CHARCOAL, 12), new ItemStack(Items.DIRT, 5),
                new ItemStack(Items.CLAY_BALL, 20), new ItemStack(TRTRItems.CastShape.AXE.rawMold()), new ItemStack(Items.OAK_PLANKS, 9),
                new ItemStack(Items.WHEAT, 2), new ItemStack(RockBreakModule.SQUARED_STONE.get(), 8));
        BlockPos field = at(10, 3);
        helper.setBlock(field, SettlerModule.FIELD_FLAG.get());
        BlockPos forest = at(20, 3);
        helper.setBlock(forest, SettlerModule.FOREST_FLAG.get());
        BlockPos stump = at(23, 3);
        fill(helper, stump, stump.above(2), Blocks.OAK_LOG);
        helper.setBlock(stump.above(3), Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true));
        helper.setBlock(at(20, 5), Blocks.SPRUCE_LOG); // a post, not a tree: it stays
        BlockPos pit = at(3, 20);
        BlockPos heap = at(5, 20);
        helper.setBlock(pit, SettlerModule.HEAP_FLAG.get().defaultBlockState().setValue(FlagBlock.FACING, Direction.EAST));
        BlockPos kiln = at(10, 22);
        helper.setBlock(kiln, TRTRBlocks.KILN.get());
        BlockPos bench = at(15, 22);
        helper.setBlock(bench, PowerModule.WOODWORKING_BENCH.get());
        WoodworkingBenchBlockEntity joinery = helper.getBlockEntity(bench);
        for (String tool : new String[] {"iron_saw", "hand_plane", "iron_chisel"}) {
            joinery.hang(new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(TRTR.MODID, tool))));
        }
        BlockPos pen = at(21, 21);
        helper.setBlock(pen, LifeModule.MANURE_PEN.get());
        var herd = List.of(helper.spawnWithNoFreeWill(EntityType.COW, pen.east()), helper.spawnWithNoFreeWill(EntityType.COW, pen.west()),
                helper.spawnWithNoFreeWill(EntityType.SHEEP, pen.north()));
        BlockPos yard = at(12, 12);
        helper.setBlock(yard, SettlerModule.QUARRY_FLAG.get());
        BlockPos gather = at(20, 13);
        helper.setBlock(gather, SettlerModule.GATHER_FLAG.get());
        for (int z = 11; z <= 13; z++) helper.setBlock(at(23, z), TRTRBlocks.LOOSE_STONE.get());

        SettlerEntity farmer = hire(helper, owner, settlement, Professions.FARMER, field);
        farmer.setWorkRadius(1);
        SettlerEntity woodcutter = hire(helper, owner, settlement, Professions.WOODCUTTER, forest);
        woodcutter.setWorkRadius(4);
        SettlerEntity burner = hire(helper, owner, settlement, Professions.CHARCOAL_BURNER, pit);
        SettlerEntity potter = hire(helper, owner, settlement, Professions.POTTER, kiln);
        SettlerEntity carpenter = hire(helper, owner, settlement, Professions.CARPENTER, bench);
        SettlerEntity herder = hire(helper, owner, settlement, Professions.HERDER, pen);
        SettlerEntity mason = hire(helper, owner, settlement, Professions.MASON, yard);
        ItemStack plan = new ItemStack(SettlerModule.BLUEPRINT.get());
        plan.set(SettlerModule.WALL_PLAN.get(), new BlueprintItem.Wall(helper.absolutePos(at(10, 15)), helper.absolutePos(at(13, 15)), 2, true));
        mason.giveSheet(plan);
        SettlerEntity gatherer = hire(helper, owner, settlement, Professions.GATHERER, gather);
        gatherer.setWorkRadius(4);
        boolean[] paired = {false};
        helper.onEachTick(() -> paired[0] |= herd.get(0).isInLove() && herd.get(1).isInLove());
        SettlerEntity[] all = {farmer, woodcutter, burner, potter, carpenter, herder, mason, gatherer};

        List<BlockPos> plots = new ArrayList<>();
        for (BlockPos plot : BlockPos.betweenClosed(field.offset(-1, 0, -1), field.offset(1, 0, 1))) if (!plot.equals(field)) plots.add(plot.immutable());
        helper.startSequence().thenWaitUntil(() -> {
            for (BlockPos plot : plots) helper.assertBlockPresent(Blocks.WHEAT, plot);
            helper.assertTrue(helper.getBlockState(heap).getOptionalValue(FirewoodStackBlock.LIT).orElse(false)
                    && FirewoodStackBlock.openFaces(level, helper.absolutePos(heap)) == 0, "The heap is not burning under its dirt: " + where(helper, all));
        }).thenExecute(() -> {
            for (BlockPos plot : plots) helper.setBlock(plot, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
            for (int step = 0; step < CharcoalHeap.STEPS; step++) helper.getBlockState(heap).tick(level, helper.absolutePos(heap), level.random);
        }).thenWaitUntil(() -> {
            String now = where(helper, all);
            helper.assertTrue(stored(helper, settlement, stack -> stack.is(Items.WHEAT)) == 8 && paired[0],
                    "Eight sheaves in, two fed to the cows, of ten: " + now);
            for (BlockPos plot : plots) {
                helper.assertTrue(!(helper.getBlockState(plot).getBlock() instanceof CropBlock crop) || !crop.isMaxAge(helper.getBlockState(plot)), "Ripe wheat stands");
            }
            helper.assertBlockPresent(com.trtr.life.LifeWorks.COPPICE_STOOL.get(), stump); // an oak felled at the root sprouts again (life.Woodland)
            helper.assertBlockPresent(Blocks.SPRUCE_LOG, at(20, 5));
            helper.assertTrue(stored(helper, settlement, stack -> stack.is(Items.CHARCOAL)) >= 3 && stored(helper, settlement, stack -> stack.is(Items.OAK_LOG)) == 0,
                    "Three charcoal out of the heap: " + now);
            helper.assertTrue(stored(helper, settlement, stack -> stack.is(Items.BRICK)) == 20
                    && stored(helper, settlement, stack -> stack.is(TRTRItems.CastShape.AXE.mold())) == 1, "The kiln is not drawn: " + now);
            helper.assertTrue(stored(helper, settlement, stack -> stack.is(PowerModule.WOODEN_GEAR.get())) == 2
                    && stored(helper, settlement, stack -> stack.is(Items.OAK_PLANKS)) == 1, "Two gears from eight planks: " + now);
            helper.assertTrue(((Sheep) herd.get(2)).isSheared() && stored(helper, settlement, stack -> stack.is(ItemTags.WOOL)) == 1, "No fleece yet: " + now);
            for (BlockPos stone : BlockPos.betweenClosed(at(10, 15), at(13, 15).above(1))) helper.assertBlockPresent(SettlerModule.ASHLAR.get(), stone);
            helper.assertTrue(stored(helper, settlement, stack -> stack.is(TRTRItems.LOOSE_STONE.get())) == 3, "Three loose stones: " + now);
        }).thenExecute(() -> {
            herd.forEach(net.minecraft.world.entity.Entity::discard);
            finish(helper, settlement);
        });
    }

    /** 作坊里的六个行当：鞣皮、织布、选矿、化验、烧石灰、吹玻璃（手生的会吹破，碎玻璃回炉，不丢料）。窑和池子的时间拨快。 */
    @GameTest(template = "yard", batch = "settler_crafts", timeoutTicks = 10000)
    public static void sixWorkshopTradesShareOneStoreAndLoseNothing(GameTestHelper helper) {
        FakePlayer owner = SettlerGameTests.player(helper, "craft-owner");
        civ(helper, 5);
        ItemStack batch = Compositions.with(LimeModule.GLASS_BATCH.get(), GlassRules.potashBatch(false));
        batch.setCount(3);
        ItemStack chunks = Compositions.with(TRTRItems.MALACHITE_CHUNK.get(),
                Mixture.of(Heat.AMBIENT_K, DressingSubstances.CHALCOPYRITE, 6).plus(TRTRSubstances.SILICA, 14));
        chunks.setCount(4);
        ItemStack skin = new ItemStack(LifeModule.WATER_SKIN.get());
        LifeItems.WaterVesselItem.setWater(skin, 1000);
        Settlement settlement = yard(helper, owner, new ItemStack(TRTRItems.SCRAPED_HIDE.get(), 2), new ItemStack(LifeModule.AGRICULTURAL_LIME.get()),
                new ItemStack(LifeModule.BARK.get(), 4), skin, new ItemStack(LifeModule.FLAX_FIBER.get(), 6), new ItemStack(LifeModule.THREAD.get(), 3),
                chunks, new ItemStack(KnowledgeModule.ASSAY_REAGENT.get()), new ItemStack(LimeModule.LIMESTONE_ITEM.get(), 4), batch,
                new ItemStack(Items.CHARCOAL, 64), new ItemStack(Items.CHARCOAL, 64));
        BlockPos pit = at(10, 3);
        helper.setBlock(pit, LifeModule.TANNING_PIT.get());
        VatBlockEntity vat = helper.getBlockEntity(pit);
        BlockPos loom = at(16, 3);
        helper.setBlock(loom, LifeModule.HAND_LOOM.get());
        BlockPos table = at(3, 20);
        helper.setBlock(table, DressingModule.SORTING_TABLE.get());
        helper.setBlock(at(3, 22).below(), Blocks.WATER); // no sluice: he sieves at the pond
        BlockPos assayBench = at(8, 22);
        helper.setBlock(assayBench, KnowledgeModule.ASSAY_BENCH.get());
        BlockPos lime = at(14, 21).below();
        helper.setBlock(lime, LimeModule.KILN_HEARTH.get());
        shaft(helper, lime, Blocks.BRICKS.defaultBlockState());
        KilnHearthBlockEntity limeKiln = helper.getBlockEntity(lime);
        BlockPos glass = at(21, 12).below();
        helper.setBlock(glass, LimeModule.GLASS_FURNACE.get());
        shaft(helper, glass, LimeModule.MORTARED_REFRACTORY_BRICKS.get().defaultBlockState().setValue(MasonryTags.CURED, true));
        GlassFurnaceBlockEntity furnace = helper.getBlockEntity(glass);
        BlockPos ovenPos = at(21, 15);
        helper.setBlock(ovenPos, LimeModule.ANNEALING_OVEN.get());
        AnnealingOvenBlockEntity oven = helper.getBlockEntity(ovenPos);
        helper.onEachTick(() -> {
            vat.advance(1000);
            for (int second = 0; second < 40; second++) limeKiln.stepSecond();
            for (int second = 0; second < 10; second++) oven.stepSecond();
        });

        SettlerEntity glassmaker = hire(helper, owner, settlement, Professions.GLASSMAKER, glass);
        glassmaker.giveSheet(WorkOrderItem.of("glass/flask"));
        SettlerEntity[] all = {glassmaker, hire(helper, owner, settlement, Professions.TANNER, pit), hire(helper, owner, settlement, Professions.WEAVER, loom),
                hire(helper, owner, settlement, Professions.ORE_DRESSER, table), hire(helper, owner, settlement, Professions.ASSAYER, assayBench),
                hire(helper, owner, settlement, Professions.LIME_BURNER, lime)};
        helper.startSequence().thenWaitUntil(() -> {
            String now = where(helper, all);
            helper.assertTrue(stored(helper, settlement, stack -> stack.is(LifeModule.TANNED_LEATHER.get())) == 2, "Two hides, two leathers: " + vat.mode() + "; " + now);
            helper.assertTrue(stored(helper, settlement, stack -> stack.is(LifeModule.CLOTH.get())) == 2, "Eight threads, two cloths: " + now);
            helper.assertTrue(stored(helper, settlement, stack -> stack.is(TRTRItems.MALACHITE_CHUNK.get()) || stack.is(TRTRItems.CRUSHED_ORE.get())) == 0
                    && stored(helper, settlement, stack -> stack.is(TRTRItems.ORE_CONCENTRATE.get())) > 0, "The ore is not dressed: " + now);
            helper.assertTrue(stored(helper, settlement, stack -> stack.is(KnowledgeModule.ASSAY_SLIP.get())) == 1
                    && stored(helper, settlement, stack -> stack.is(KnowledgeModule.ASSAY_REAGENT.get())) == 0, "One dose, one slip: " + now);
            helper.assertTrue(stored(helper, settlement, stack -> stack.is(LimeModule.QUICKLIME.get())) == 4, "Four stones, four quicklime: "
                    + limeKiln.temperature() + " K; " + now);
            helper.assertTrue(furnace.glass().isEmpty() && stored(helper, settlement, stack -> stack.is(LimeModule.GLASS_FLASK.get()) && !Glassware.unannealed(stack)) == 3,
                    "Three gathers in the pot, three flasks annealed, however many burst: " + furnace.glass().totalMoles() + " mol; " + now);
        }).thenExecute(() -> finish(helper, settlement));
    }

    private static BlockPos lodging(GameTestHelper helper, int x, int z) {
        SettlerGameTests.bed(helper, at(x, z), true);
        return at(x + 1, z);
    }

    /**
     * 一个聚落从没人到住满：篝火灭着、床不够都没人来，来了的走到篝火旁；有几张床就住几个人；五个人起补屋顶、种菜园；
     * 缺盐、没井不高兴；医馆让伤好得快一倍，烟尘只放倒一部分人，学堂教过的新人带着熟练来。
     */
    @GameTest(template = "yard", batch = "settler_home", skyAccess = true, timeoutTicks = 2400)
    public static void driftersFillEveryBedAndKeepHouseThere(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer owner = SettlerGameTests.player(helper, "home-owner");
        civ(helper, 1);
        ItemStack[] goods = new ItemStack[10];
        java.util.Arrays.fill(goods, new ItemStack(Items.BREAD, 64));
        for (int i = 0; i < goods.length; i++) goods[i] = goods[i].copy();
        goods[8] = new ItemStack(Items.OAK_PLANKS, 2);
        goods[9] = new ItemStack(Items.WHEAT_SEEDS, 2);
        Settlement settlement = yard(helper, owner, goods);
        settlement.setRadius(11);
        BlockPos fire = at(12, 12);
        long[] day = {Settlements.day(level)};
        java.util.function.IntConsumer pass = days -> {
            for (int i = 0; i < days; i++) Settlements.newDay(level, settlement, ++day[0]);
        };
        for (int z : new int[] {8, 11, 14}) lodging(helper, 8, z);
        BlockPos leaking = at(9, 14).above(2);

        helper.setBlock(fire, Blocks.CAMPFIRE.defaultBlockState().setValue(net.minecraft.world.level.block.CampfireBlock.LIT, false));
        pass.accept(1);
        helper.assertTrue(settlement.population() == 0, "A dead fire draws nobody");
        helper.setBlock(fire, Blocks.CAMPFIRE);
        helper.setBlock(leaking, Blocks.AIR);
        pass.accept(SettlerRules.ARRIVAL_INTERVAL_DAYS);
        helper.assertTrue(settlement.population() == 0, "Two roofed beds draw nobody");
        helper.setBlock(leaking, Blocks.OAK_PLANKS);
        pass.accept(SettlerRules.ARRIVAL_INTERVAL_DAYS);
        helper.assertTrue(settlement.population() == 3, "Food for a year and three beds under a roof: " + settlement.population());

        helper.setBlock(at(8, 20), Blocks.LANTERN); // where the infirmary will be: by day's end somebody has to see what he is doing in there
        List<SettlerEntity> first = Settlements.residents(level, settlement);
        java.util.Set<SettlerEntity> home = new java.util.HashSet<>();
        helper.onEachTick(() -> first.stream().filter(settler -> settler.distanceToSqr(helper.absolutePos(fire).getCenter()) < 25).forEach(home::add));
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(home.size() == 3, "Not at the fire yet: " + where(helper, first.toArray(SettlerEntity[]::new))))
                .thenExecute(() -> {
            civ(helper, 1);
            for (int z = 8; z <= 18; z += 2) lodging(helper, 14, z);
            lodging(helper, 19, 18);
            // The last bed stands in a room three high, with a hole in its ceiling.
            BlockPos bed = at(20, 18);
            BlockPos hole = bed.above(3);
            fill(helper, hole.offset(-1, 0, -1), hole.offset(1, 0, 1), Blocks.SPRUCE_PLANKS);
            helper.setBlock(hole, Blocks.AIR);
            helper.setBlock(bed.above(2), Blocks.AIR);
            pass.accept(4 * SettlerRules.ARRIVAL_INTERVAL_DAYS);
            helper.assertTrue(settlement.population() == 10 && Settlements.emptyBeds(level, settlement) == 0,
                    "A man to every bed, whatever the age: " + settlement.population());
            helper.assertBlockPresent(Blocks.OAK_PLANKS, hole);
            List<BlockPos> plots = new ArrayList<>();
            for (BlockPos pos : BlockPos.betweenClosed(at(0, 0), at(25, 25))) {
                if (helper.getBlockState(pos).is(Blocks.WHEAT)) plots.add(pos.immutable());
            }
            helper.assertTrue(plots.size() == 2, "Ten people keep two garden plots: " + plots);
            for (BlockPos plot : plots) helper.setBlock(plot, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, CropBlock.MAX_AGE));
            pass.accept(1);
            helper.assertTrue(stored(helper, settlement, stack -> stack.is(Items.WHEAT)) == 2, "The ripe wheat is in the store");

            List<SettlerEntity> all = Settlements.residents(level, settlement);
            SettlerEntity one = all.getFirst();
            helper.assertTrue(one.satisfaction() == 40, "Fed and housed, but on bread alone without salt, and no clean water: " + one.satisfaction());
            BlockPos well = at(12, 20);
            SettlerGameTests.well(helper, well);
            BarrelBlockEntity barrel = helper.getBlockEntity(BARREL.south(2));
            barrel.setItem(20, new ItemStack(LifeModule.SALT.get()));
            pass.accept(1);
            helper.assertTrue(one.satisfaction() == 60, "A well, and the one portion of salt ten people eat in a day: " + one.satisfaction());
            pass.accept(1);
            SettlerEntity last = all.getLast();
            helper.assertTrue(last.satisfaction() == 50, "No salt left: " + last.satisfaction());
            helper.setBlock(well, Blocks.AIR);
            pass.accept(1);
            helper.assertTrue(last.satisfaction() == 40, "nor a well: " + last.satisfaction());

            civ(helper, 5);
            Runnable rockfall = () -> {
                one.invulnerableTime = 0;
                one.hurt(level.damageSources().fallingBlock(null), 4.0F);
            };
            rockfall.run();
            pass.accept(2);
            helper.assertTrue(one.offWorkDays() == 1, "Hurt: two days off, one of them over: " + one.offWorkDays());
            BlockPos infirmary = at(9, 20);
            BlockPos school = at(6, 20);
            // A sign that does not count says what it wants, one thing at a time, and the day's reckoning knows of it.
            BlockPos dark = at(2, 11);
            helper.setBlock(dark, SettlerModule.INFIRMARY_SIGN.get());
            java.util.function.Supplier<String> lacks = () -> Facilities.lacking(level, helper.absolutePos(dark)).stream()
                    .map(line -> ((net.minecraft.network.chat.contents.TranslatableContents) line.getContents()).getKey()).collect(java.util.stream.Collectors.joining(" "));
            helper.assertTrue(lacks.get().equals("message.trtr.sign.no_roof message.trtr.sign.dark"), "Out in the open and unlit: " + lacks.get());
            helper.setBlock(dark.above(2), Blocks.OAK_PLANKS);
            helper.assertTrue(lacks.get().equals("message.trtr.sign.dark"), "Under a roof it only wants a torch: " + lacks.get());
            Facilities.Survey unlit = Facilities.survey(level, settlement);
            helper.assertTrue(!unlit.infirmary() && unlit.idle().size() == 1 && Facilities.idleSigns(level, unlit).size() == 1, "and it is no infirmary until then");
            helper.setBlock(dark, Blocks.AIR);
            helper.setBlock(dark.above(2), Blocks.AIR);
            helper.setBlock(infirmary, SettlerModule.INFIRMARY_SIGN.get());
            helper.setBlock(infirmary.above(2), Blocks.OAK_PLANKS);
            pass.accept(1);
            rockfall.run();
            pass.accept(2);
            helper.assertTrue(one.offWorkDays() == 0, "The infirmary has him back a day sooner");

            // 仓库里备上药（docs/050）：一包磺胺再少躺一天，躺得久的一支青霉素当晚就好。
            barrel.setItem(21, new ItemStack(com.trtr.pharma.PharmaModule.SULFANILAMIDE.get(), 4));
            rockfall.run();
            pass.accept(1);
            helper.assertTrue(one.offWorkDays() == 1, "A tin of sulfanilamide takes a day off the two: " + one.offWorkDays());
            helper.assertTrue(stored(helper, settlement, stack -> stack.is(com.trtr.pharma.PharmaModule.SULFANILAMIDE.get())) == 3,
                    "The infirmary used one tin");
            barrel.setItem(22, new ItemStack(com.trtr.pharma.PharmaModule.PENICILLIN.get(), 2));
            one.setOffWorkDays(5);
            pass.accept(1);
            helper.assertTrue(one.offWorkDays() == 0, "One vial of penicillin cures him outright: " + one.offWorkDays());
            helper.assertTrue(stored(helper, settlement, stack -> stack.is(com.trtr.pharma.PharmaModule.PENICILLIN.get())) == 1,
                    "One vial of penicillin, not two");
            barrel.setItem(21, ItemStack.EMPTY); // 药用完了，下面看没有药的时候烟尘放倒多少人
            barrel.setItem(22, ItemStack.EMPTY);

            com.trtr.environment.Pollution.addAirborne(level, helper.absolutePos(fire), 0, 400, 0, 0);
            pass.accept(1);
            long ill = all.stream().filter(settler -> settler.offWorkDays() > 0).count();
            var chunk = new net.minecraft.world.level.ChunkPos(helper.absolutePos(fire));
            for (int dx = -6; dx <= 6; dx++) {
                for (int dz = -6; dz <= 6; dz++) com.trtr.environment.Pollution.clear(level, new net.minecraft.world.level.ChunkPos(chunk.x + dx, chunk.z + dz));
            }
            helper.assertTrue(ill > 0 && ill < all.size() / 2, "Smoke over the fire lays some of them up, not everybody: " + ill);

            helper.setBlock(school, SettlerModule.SCHOOL_SIGN.get());
            helper.setBlock(school.above(2), Blocks.OAK_PLANKS);
            List<SettlerEntity> before = Settlements.residents(level, settlement);
            for (SettlerEntity gone : first) {
                settlement.removeResident(gone.getUUID());
                gone.discard();
            }
            pass.accept(SettlerRules.ARRIVAL_INTERVAL_DAYS);
            List<SettlerEntity> taught = Settlements.residents(level, settlement).stream().filter(settler -> !before.contains(settler)).toList();
            helper.assertTrue(!taught.isEmpty() && taught.stream().allMatch(settler -> settler.workDays() == SettlerRules.SCHOOL_START_DAYS),
                    "The newcomers have been to school: " + taught.size());
            finish(helper, settlement);
        });
    }

    /**
     * 五个行当走着干：手选台的矿进捣矿机，碎矿上一节溜槽，一份也不冲走；机工换上订单要的丝杠；农夫只上地里缺的那样肥；
     * 玻璃匠趁窑还热着再装一锅。锻工没有火钳：手套拿得住五百来度的铁，拿不住红的，松手掉在脚边，人受了伤。
     */
    @GameTest(template = "yard", batch = "settler_mill", timeoutTicks = 14000)
    public static void oreIsStampedAndWashedAScrewChangedAHungryPlotManuredAHotPotRefilledAndHotIronDropped(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer owner = SettlerGameTests.player(helper, "mill-owner");
        civ(helper, 6);
        ItemStack chunks = Compositions.with(TRTRItems.MALACHITE_CHUNK.get(),
                Mixture.of(Heat.AMBIENT_K, DressingSubstances.CHALCOPYRITE, 6).plus(TRTRSubstances.SILICA, 14));
        ItemStack crushed = com.trtr.dressing.Grains.crushed(chunks, com.trtr.process.GrainSize.COARSE);
        crushed.setCount(12);
        chunks.setCount(4);
        ItemStack batch = Compositions.with(LimeModule.GLASS_BATCH.get(), GlassRules.potashBatch(false));
        batch.setCount(6);
        Settlement settlement = yard(helper, owner, chunks, crushed, batch, new ItemStack(Items.CHARCOAL, 64), new ItemStack(ToolKind.HAMMER.tool()),
                new ItemStack(IronworksModule.LEAD_SCREW.get()), new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get()),
                new ItemStack(LifeModule.MANURE.get(), 6), new ItemStack(Items.BONE_MEAL, 4));

        // A sorting table with a stamp mill beside it; a sluice of one box under a walled race.
        BlockPos table = at(8, 20);
        helper.setBlock(table, DressingModule.SORTING_TABLE.get());
        helper.setBlock(table.east(), PowerModule.STAMP_MILL.get());
        com.trtr.power.ProcessorBlockEntity mill = helper.getBlockEntity(table.east());
        BlockPos sluice = at(14, 19);
        fill(helper, sluice.north(3).west(), sluice.north().east(), Blocks.OAK_PLANKS);
        helper.setBlock(sluice.north(), Blocks.AIR);
        helper.setBlock(sluice, DressingModule.SLUICE.get().defaultBlockState().setValue(com.trtr.dressing.SluiceBlock.FACING, Direction.SOUTH));
        helper.setBlock(sluice.north(2), Blocks.WATER);
        com.trtr.water.Waters.openSpring(helper.getLevel(), helper.absolutePos(sluice.north(2)), 400_000);
        // A screw lathe with the crude screw in it, a better one in the store, and an order for a truer one yet.
        BlockPos lathePos = at(14, 3);
        helper.setBlock(lathePos, IronworksModule.SCREW_LATHE.get());
        com.trtr.ironworks.MachineToolBlockEntity lathe = helper.getBlockEntity(lathePos);
        lathe.installScrew(new ItemStack(IronworksModule.CRUDE_LEAD_SCREW.get()));
        // A plot short of nitrogen only.
        BlockPos field = at(10, 3);
        helper.setBlock(field, SettlerModule.FIELD_FLAG.get());
        BlockPos plot = helper.absolutePos(at(11, 3).below());
        helper.setBlock(at(11, 3).below(), Blocks.FARMLAND);
        helper.setBlock(at(11, 3), Blocks.WHEAT);
        var soil = com.trtr.life.Soils.get(level, plot);
        com.trtr.life.Soils.set(level, plot, com.trtr.process.SoilRules.Soil.filled(10, 60, 60, soil.ph()));
        BlockPos glass = at(21, 12).below();
        helper.setBlock(glass, LimeModule.GLASS_FURNACE.get());
        shaft(helper, glass, LimeModule.MORTARED_REFRACTORY_BRICKS.get().defaultBlockState().setValue(MasonryTags.CURED, true));
        GlassFurnaceBlockEntity furnace = helper.getBlockEntity(glass);
        BlockPos ovenPos = at(21, 15);
        helper.setBlock(ovenPos, LimeModule.ANNEALING_OVEN.get());
        AnnealingOvenBlockEntity oven = helper.getBlockEntity(ovenPos);
        BlockPos hearth = at(20, 3);
        helper.setBlock(hearth, ForgeModule.FORGE_HEARTH.get());
        helper.setBlock(at(22, 3), ForgeModule.IRON_ANVIL.get());

        SettlerEntity glassmaker = hire(helper, owner, settlement, Professions.GLASSMAKER, glass);
        glassmaker.giveSheet(WorkOrderItem.of("glass/flask"));
        glassmaker.setWorkDays(SettlerRules.SKILL_FULL_DAYS); // a beginner bursts one in seven, and each has to be melted again: how long that takes is luck
        SettlerEntity machinist = hire(helper, owner, settlement, Professions.MACHINIST, lathePos);
        machinist.giveSheet(WorkOrderItem.of("machine/precision_lead_screw"));
        SettlerEntity farmer = hire(helper, owner, settlement, Professions.FARMER, field);
        farmer.setWorkRadius(2);
        SettlerEntity smith = hire(helper, owner, settlement, Professions.SMITH, hearth);
        SettlerEntity[] all = {glassmaker, machinist, farmer, smith, hire(helper, owner, settlement, Professions.ORE_DRESSER, table),
                hire(helper, owner, settlement, Professions.ORE_DRESSER, sluice)};
        boolean[] refilled = {false, false};
        var turning = com.trtr.network.PowerSettlement.Result.turning(1);
        helper.onEachTick(() -> {
            for (int second = 0; second < 10; second++) oven.stepSecond();
            if (level.getGameTime() % 20 == 0) {
                mill.settled(turning);
                lathe.settled(turning);
            }
            if (!refilled[0] && stored(helper, settlement, stack -> stack.is(LimeModule.GLASS_BATCH.get())) == 0
                    && glassmaker.carried(stack -> stack.is(LimeModule.GLASS_BATCH.get())) == 0) {
                refilled[0] = true;
                refilled[1] = furnace.isLit();
            }
        });

        for (ItemStack gear : new ItemStack[] {new ItemStack(LifeModule.LEATHER_GLOVES.get()), new ItemStack(LifeModule.THICK_BOOTS.get())}) {
            owner.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, gear);
            smith.interact(owner, net.minecraft.world.InteractionHand.MAIN_HAND);
        }
        helper.assertTrue(!smith.hurt(level.damageSources().hotFloor(), 2.0F), "Thick boots on hot ground");
        ItemStack bar = new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get());
        Workpieces.setTemperature(bar, 550, level.getGameTime());
        smith.carry(bar);
        helper.startSequence().thenIdle(45).thenExecute(() -> {
            helper.assertTrue(smith.carried(Workpieces::isBar) == 1 && smith.getHealth() == smith.getMaxHealth(), "Gloves hold black-hot iron: " + where(helper, smith));
            smith.takeCarried(Workpieces::isBar);
            ItemStack red = new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get());
            Workpieces.setTemperature(red, 1300, level.getGameTime());
            smith.carry(red);
        }).thenIdle(25).thenExecute(() -> {
            helper.assertTrue(smith.carried(Workpieces::isBar) == 0 && smith.injuredToday() && smith.getHealth() == smith.getMaxHealth() - 1,
                    "Red-hot iron burns through them, once: " + where(helper, smith));
            var dropped = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, smith.getBoundingBox().inflate(4), item -> Workpieces.isBar(item.getItem()));
            helper.assertTrue(dropped.size() == 1, "It lies at his feet: " + dropped);
        }).thenWaitUntil(() -> {
            String now = where(helper, all);
            int washed = stored(helper, settlement, stack -> stack.is(TRTRItems.ORE_CONCENTRATE.get()));
            helper.assertTrue(washed == 16, "Sixteen portions of ore, sixteen of concentrate: " + washed + "; " + now);
            helper.assertTrue(stored(helper, settlement, stack -> stack.is(IronworksModule.CRUDE_LEAD_SCREW.get())) == 1
                    && (lathe.screw().is(IronworksModule.PRECISION_LEAD_SCREW.get()) || stored(helper, settlement, stack -> stack.is(IronworksModule.PRECISION_LEAD_SCREW.get())) == 1)
                    && Profession.reported(machinist).equals("message.trtr.machinist_no_stock"),
                    "The crude screw came out, the better one cut a truer one yet, and then he says he wants iron: " + lathe.screw() + "; " + now);
            helper.assertTrue(com.trtr.life.Soils.get(level, plot).fullN() >= 0.5 && stored(helper, settlement, stack -> stack.is(Items.BONE_MEAL)) == 4
                    && stored(helper, settlement, stack -> stack.is(LifeModule.MANURE.get())) == 5, "One load of dung, no bone meal: " + now);
            helper.assertTrue(furnace.glass().isEmpty() && stored(helper, settlement, stack -> stack.is(LimeModule.GLASS_FLASK.get()) && !Glassware.unannealed(stack)) == 6,
                    "Six gathers, six flasks: " + furnace.glass().totalMoles() + " mol, " + furnace.temperature() + " K; " + now);
            helper.assertTrue(refilled[1], "The pot was filled again before the fire went out");
        }).thenExecute(() -> finish(helper, settlement));
    }

    /** The three-high shaft of a furnace round the cell above its hearth. */
    private static void shaft(GameTestHelper helper, BlockPos core, BlockState wall) {
        for (int y = 1; y <= 3; y++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dz != 0) helper.setBlock(core.offset(dx, y, dz), wall);
                }
            }
        }
    }
}
