package com.trtr;

import java.util.ArrayList;
import java.util.List;

import com.trtr.bronze.BronzeModule;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.clay.ClayModule;
import com.trtr.clay.Clays;
import com.trtr.clay.Glazing;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.Workpieces;
import com.trtr.ironworks.Castings;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.OpenHearthBlockEntity;
import com.trtr.ironworks.RollingMillBlockEntity;
import com.trtr.lime.LimeModule;
import com.trtr.network.PowerSettlement;
import com.trtr.power.MachineBlock;
import com.trtr.process.ClayBody;
import com.trtr.process.Fusing;
import com.trtr.process.GlassRules;
import com.trtr.process.MachineTools;
import com.trtr.process.MaterialCompatibility.Material;
import com.trtr.process.Rolling;
import com.trtr.process.Size;
import com.trtr.process.SteelCasting;
import com.trtr.process.Steelmaking;
import com.trtr.steel.Dies;
import com.trtr.steel.DropHammerBlockEntity;
import com.trtr.steel.SteelModule;
import com.trtr.steel.StrandRollsBlockEntity;
import com.trtr.steel.Tapping;
import com.trtr.synthesis.LadleBlockEntity;
import com.trtr.synthesis.SynthesisModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 钢和釉（docs/012 釉，docs/014 钢锭与连铸、模锻）：每一步的选择，到用的时候都有后果。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public final class SteelGameTests {
    private static ItemStack craft(ServerLevel level, ItemStack... grid) {
        List<ItemStack> cells = new ArrayList<>(List.of(grid));
        while (cells.size() < 9) cells.add(ItemStack.EMPTY);
        return MatterGameTests.craft(level, 3, 3, cells);
    }

    private static ItemStack dry(ItemStack raw) {
        raw.remove(ClayModule.DRYING.get());
        return raw;
    }

    private static void reload(GameTestHelper helper, BlockEntity entity) {
        var registries = helper.getLevel().registryAccess();
        entity.loadWithComponents(entity.saveWithFullMetadata(registries), registries);
    }

    @GameTest(template = "empty")
    public static void glassStaysOnWhatShrinksWithIt(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ItemStack sand = Clays.with(new ItemStack(ClayModule.RAW_TEST_TILE.get()), new ClayBody(ClayBody.Clay.RIVER, ClayBody.Temper.SAND, 30, ClayBody.Wall.COILED)),
                grog = Clays.with(new ItemStack(ClayModule.RAW_TEST_TILE.get()), new ClayBody(ClayBody.Clay.RIVER, ClayBody.Temper.GROG, 40, ClayBody.Wall.COILED));
        // A dipped tile says before the jar is made whether the glaze will stay on that clay.
        ItemStack good = dry(craft(level, sand, new ItemStack(LimeModule.ASH_GLAZE.get()))), bad = dry(craft(level, grog, new ItemStack(LimeModule.ASH_GLAZE.get())));
        helper.assertTrue(good.is(ClayModule.RAW_TEST_TILE.get()) && Clays.body(bad).temper() == 40 && KilnRecipes.result(good, 1300) == null, "Dipped it is the same tile, and wants the fire its glaze wants");
        good = KilnRecipes.result(good, 1510);
        bad = KilnRecipes.result(bad, 1510);
        helper.assertTrue(Glazing.fit(good) == Fusing.Fit.SOUND && Glazing.fit(bad) == Fusing.Fit.CRAZED, "The grog body shrinks too little and the glaze crazes: " + Glazing.fit(good) + Glazing.fit(bad));

        // So does the jar: the crazed one weeps.
        for (boolean sound : new boolean[] {true, false}) {
            ItemStack jar = Clays.with(new ItemStack(BronzeModule.JAR.get()), Clays.body(sound ? good : bad));
            ItemStack glazed = KilnRecipes.result(craft(level, jar, new ItemStack(LimeModule.WOOD_ASH.get())), 1510);
            VesselBlockEntity vessel = vessel(helper, new BlockPos(sound ? 1 : 3, 2, 1), VesselKind.GLAZED_JAR, glazed);
            vessel.setSolution(Solution.water(200));
            vessel.corrodeMinute();
            helper.assertTrue(sound == (vessel.volumeMb() > 199.9) && vessel.volumeMb() > 190, (sound ? "A sound glaze holds: " : "A crazed one weeps: ") + vessel.volumeMb());
        }

        // Enamel: window glass stays on iron, laboratory glass springs off it.
        ItemStack tank = new ItemStack(FluidModule.item(VesselKind.IRON_TANK));
        ItemStack[] made = new ItemStack[2];
        for (int i = 0; i < 2; i++) {
            ItemStack flask = Compositions.with(LimeModule.GLASS_FLASK.get(), GlassRules.melt(i == 0 ? GlassRules.sodaBatch(true) : GlassRules.borosilicateBatch(), 1900));
            ItemStack slip = craft(level, flask, new ItemStack(Items.CLAY_BALL)).copyWithCount(1);
            ItemStack coated = craft(level, tank.copy(), slip, slip.copy());
            helper.assertTrue(coated.is(ClayModule.UNFIRED_ENAMELLED_TANK.get()) && KilnRecipes.result(coated, 1000) == null, "Two coats of slip, and a cherry-red fire");
            made[i] = KilnRecipes.result(coated, 1150);
        }
        VesselBlockEntity white = vessel(helper, new BlockPos(1, 2, 3), VesselKind.ENAMELLED_TANK, made[0]), bare = vessel(helper, new BlockPos(3, 2, 3), VesselKind.ENAMELLED_TANK, made[1]);
        Solution acid = Solution.of(4000, FluidSubstances.HYDROCHLORIC_ACID, 12);
        helper.assertTrue(white.wall() == Material.GLASS && bare.wall() == Material.IRON, "One is glass inside, the other iron: " + white.wall() + bare.wall());
        for (VesselBlockEntity vessel : List.of(white, bare)) {
            vessel.setSolution(acid);
            vessel.corrodeMinute();
        }
        helper.assertTrue(white.integrity() == 100 && bare.integrity() < 100, "Acid passes the enamel by and eats the shell where it is off: " + white.integrity() + ", " + bare.integrity());
        white.setSolution(Solution.of(4000, TRTRSubstances.byId("sodium_hydroxide"), 12));
        int minutes = 0;
        for (; minutes < 200 && white.wall() == Material.GLASS; minutes++) {
            white.corrodeMinute();
            if (minutes == 20) reload(helper, white);
        }
        helper.assertTrue(minutes == Glazing.THICKNESS && white.integrity() == 100, "Lye gnaws the glass through in an hour, reload or no: " + minutes);
        white.setSolution(acid);
        white.corrodeMinute();
        helper.assertTrue(white.integrity() < 100, "and then the iron is bare");
        helper.succeed();
    }

    private static VesselBlockEntity vessel(GameTestHelper helper, BlockPos at, VesselKind kind, ItemStack stack) {
        helper.setBlock(at, FluidModule.block(kind));
        VesselBlockEntity vessel = helper.getBlockEntity(at);
        vessel.applyComponentsFromItemStack(stack);
        return vessel;
    }

    /** 同样一包钢：浇锭，六分之一是锭头；连铸，头尾各一根，热着进轧机。拉急了漏钢。 */
    @GameTest(template = "empty")
    public static void aStrandSavesTheHeadsAndBurstsIfHurried(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos foot = new BlockPos(3, 2, 3), mould = foot.above(3), top = mould.above();
        helper.setBlock(foot, SteelModule.STRAND_ROLLS.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        helper.setBlock(foot.above(), SteelModule.STRAND_GUIDE.get());
        helper.setBlock(foot.above(2), SteelModule.STRAND_GUIDE.get());
        helper.setBlock(mould, SteelModule.STRAND_MOULD.get());
        helper.setBlock(top, SynthesisModule.STEEL_LADLE.get());
        VesselBlockEntity barrel = vessel(helper, mould.east(), VesselKind.LARGE_BARREL, ItemStack.EMPTY);
        barrel.setSolution(Solution.water(8000));
        LadleBlockEntity ladle = helper.getBlockEntity(top);
        StrandRollsBlockEntity rolls = helper.getBlockEntity(foot);

        // A blown heat goes into the ladle beside the furnace; what is still in it boils till it is killed there.
        Mixture blown = Steelmaking.pig(400, 0.4, 0, 0, 0).plus(IronworksChemistry.WUSTITE, 4);
        Mixture rest = Tapping.into(level, List.of(helper.absolutePos(top.north(3)), helper.absolutePos(top)), blown, 1880);
        helper.assertTrue(rest.isEmpty() && SteelCasting.boil(ladle.melt()) > 0.5, "All of it is in the ladle, and wild");
        Mixture slag = ladle.alloy(Mixture.of(1880, IronworksChemistry.SILICON, 6));
        helper.assertTrue(slag != null && slag.amountOf(TRTRSubstances.SILICA) > 1.9 && SteelCasting.boil(ladle.melt()) == 0, "Silicon kills it and floats out as slag: " + slag);
        Mixture killed = ladle.melt();
        double kelvin = ladle.temperatureK();

        int heads = 0, bars = 0;
        double mass = 0;
        for (ItemStack stack : ladle.cast()) {
            mass += Compositions.of(stack).totalMass() * stack.getCount();
            if (!Workpieces.isBar(stack)) continue;
            bars += stack.getCount();
            if (Castings.flaw(stack).shrink() > 0) heads += stack.getCount();
        }
        helper.assertTrue(bars == 40 && heads == 7 && Math.abs(mass - killed.totalMass()) < 2, "Cast as ingots seven of forty are heads: " + heads + " of " + bars + ", " + mass + " g of " + killed.totalMass());

        // With hot tops on the moulds half of that is saved, and the bricks wear.
        ladle.fitHotTops(new ItemStack(SteelModule.HOT_TOPS.get()));
        ladle.pour(killed, kelvin);
        int topped = ladle.cast().stream().filter(stack -> Castings.flaw(stack).shrink() > 0).mapToInt(ItemStack::getCount).sum();
        helper.assertTrue(topped == 3 && ladle.hotTops().getDamageValue() == 4, "Three heads of forty under hot tops: " + topped + ", " + ladle.hotTops());

        // The same steel through the mould, into the mill that stands in front of it.
        helper.setBlock(foot.north(), IronworksModule.ROLLING_MILL.get());
        RollingMillBlockEntity mill = helper.getBlockEntity(foot.north());
        ladle.pour(killed, kelvin);
        rolls.setSpeed(0);
        int seconds = 0;
        for (; seconds < 120 && !ladle.melt().isEmpty() && !rolls.leaked(); seconds++) {
            rolls.settled(PowerSettlement.Result.turning(1));
            if (seconds == 20) {
                helper.assertTrue(level.getBlockState(helper.absolutePos(mould)).getValue(com.trtr.block.RunningState.RUNNING), "The strand glows through the rolls");
                reload(helper, rolls);
            }
        }
        rolls.settled(PowerSettlement.Result.turning(1));
        helper.assertTrue(!rolls.leaked() && ladle.melt().isEmpty(), "It runs through in " + seconds + " s: " + rolls.status().getString());
        List<ItemStack> out = new ArrayList<>(List.of(mill.input()));
        for (ItemEntity lying : level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(helper.absolutePos(foot)).inflate(4))) {
            out.add(lying.getItem().copy());
            lying.discard();
        }
        int strandHeads = 0, strandBars = 0;
        mass = 0;
        for (ItemStack stack : out) {
            mass += Compositions.of(stack).totalMass() * stack.getCount();
            if (!Workpieces.isBar(stack)) continue;
            strandBars += stack.getCount();
            if (Castings.flaw(stack).shrink() > 0) strandHeads += stack.getCount();
        }
        helper.assertTrue(strandBars >= 39 && strandHeads == 2 && Math.abs(mass - killed.totalMass()) < 2, "The strand gives " + strandBars + " bars and loses its two ends, " + mass + " g");
        helper.assertTrue(mill.input().getCount() > 30 && Workpieces.temperature(mill.input(), level.getGameTime()) > 1300, "and they lie in the mill at a rolling heat: " + mill.input());
        ItemStack head = Castings.with(mill.input().copyWithCount(2), SteelCasting.head());
        helper.assertTrue(Rolling.check(Rolling.Product.RAIL, 2, 1400, 0, 8, 2) == Rolling.Refusal.PIPED && Rolling.check(Rolling.Product.RAIL, 2, 1400, 0, 0, 2) == Rolling.Refusal.NONE
                && Castings.flaw(Workpieces.convert(head, ForgeModule.IRON_PLATE.get(), 1)).shrink() > 0, "A head splits in the rail pass, and leaves its seam in a plate");

        // The shaft stops for a moment and it goes on; it stops for half a minute and the strand has set in the rolls.
        ladle.pour(killed, kelvin);
        for (int second = 0; second < 60 && !rolls.leaked(); second++) {
            rolls.settled(second < 5 || second >= 8 && second < 12 ? PowerSettlement.Result.turning(1) : PowerSettlement.Result.IDLE);
            helper.assertTrue(second > 15 || !rolls.leaked(), "Three seconds do not freeze it");
        }
        helper.assertTrue(rolls.leaked(), "Half a minute does");
        rolls.dropContents();
        ladle.cast();
        level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(helper.absolutePos(foot)).inflate(4)).forEach(ItemEntity::discard);

        // Hurried, the shell is not through when the billet leaves the rolls.
        ladle.pour(killed, kelvin);
        rolls.setSpeed(4);
        double before = ladle.melt().totalMass();
        for (int i = 0; i < 5 && !rolls.leaked(); i++) rolls.settled(PowerSettlement.Result.turning(1));
        helper.assertTrue(rolls.leaked() && ladle.melt().totalMass() < before, "It breaks out");
        rolls.dropContents();
        double spilt = 0;
        for (ItemEntity lying : level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(helper.absolutePos(foot)).inflate(4))) spilt += Compositions.of(lying.getItem()).totalMass() * lying.getItem().getCount();
        helper.assertTrue(Math.abs(spilt + ladle.melt().totalMass() - before) < 2, "and every gram of it is there as scrap: " + spilt);
        helper.succeed();
    }

    /** 刻一副模要四根钢，往后几秒一件，件件实在。 */
    @GameTest(template = "empty")
    public static void aDiePaysForItselfInABatch(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ItemStack steel = Workpieces.barOf(Steelmaking.pig(10, 0.8, 0.2, 0.5, 0));
        ItemStack sample = new ItemStack(IronworksModule.GEAR_BLANK.get());
        ItemStack blank = craft(level, steel.copy(), steel.copy(), sample, steel.copy(), steel.copy());
        helper.assertTrue(blank.is(SteelModule.DIE_BLANK.get()) && Dies.shape(blank).bars() == 2, "Four bars and a sample: " + blank);
        IronworksModule.Machined cut = IronworksModule.machining(MachineTools.Tool.PLANER, blank, null, new Size(0, 50));
        helper.assertTrue(cut.part().is(SteelModule.FORGING_DIE.get()) && Dies.shape(cut.part()) != null, "The planer sinks it: " + cut.part());
        ItemStack soft = cut.part(), hard = soft.copy();
        Workpieces.setTemperature(hard, 1100, level.getGameTime());
        hard = Workpieces.quench(hard, com.trtr.chem.IronProperties.Quench.OIL, level.getGameTime(), net.minecraft.util.RandomSource.create(5)).stack();
        hard = tempered(hard, 550); // left glass-hard it may fly apart at any blow
        int[] wear = new int[2];
        for (int i = 0; i < 2; i++) {
            BlockPos at = new BlockPos(2 + 3 * i, 2, 2);
            helper.setBlock(at, SteelModule.DROP_HAMMER.get());
            DropHammerBlockEntity hammer = helper.getBlockEntity(at);
            hammer.fit((i == 0 ? soft : hard).copy());
            ItemStack bars = steel.copyWithCount(4);
            hammer.insert(bars.copy());
            hammer.settled(PowerSettlement.Result.turning(1));
            helper.assertTrue(hammer.demandWatts() == 0 && hammer.output().isEmpty(), "Cold bars do not flow");
            hammer.dropContents();
            hammer.fit((i == 0 ? soft : hard).copy());
            Workpieces.setTemperature(bars, 1450, level.getGameTime());
            hammer.insert(bars);
            for (int second = 0; second < 60; second++) hammer.settled(PowerSettlement.Result.turning(1));
            ItemStack made = hammer.takeOutput();
            helper.assertTrue(made.is(IronworksModule.GEAR_BLANK.get()) && made.getCount() == 2 && Castings.flaw(made).voids() == 0
                    && Math.abs(Compositions.of(made).totalMass() - 2 * 0.9 * Compositions.of(steel).totalMass()) < 0.1, "Two sound gear blanks, a tenth gone in flash: " + made);
            wear[i] = hammer.die().getDamageValue();
        }
        helper.assertTrue(wear[0] > 2 * wear[1] && wear[1] > 0, "A quenched die outlasts a soft one: " + wear[0] + ", " + wear[1]);
        helper.assertTrue(Dies.copied(new ItemStack(Items.STICK)) == null && Dies.copied(new ItemStack(ForgeModule.IRON_CHAIN.get())) == null, "What has to be welded cannot be stamped");
        helper.succeed();
    }

    /** 两家作坊的螺纹拧不到一起；转接头接得上；照着老丝锥攻的新丝锥还是老螺纹。 */
    @GameTest(template = "empty")
    public static void pipesOfTwoShopsWantAnAdapter(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ItemStack ours = com.trtr.steel.Threading.with(new ItemStack(SteelModule.TAPS_AND_DIES.get()), List.of(0)), theirs = com.trtr.steel.Threading.with(ours.copy(), List.of(200));
        ItemStack tube = new ItemStack(ForgeModule.IRON_PIPE.get());
        ItemStack a = craft(level, ours.copy(), tube.copy(), tube.copy()), b = craft(level, theirs.copy(), tube.copy());
        helper.assertTrue(a.getCount() == 2 && a.is(SteelModule.SCREWED_PIPE_ITEM.get()) && craft(level, ours.copy(), a.copyWithCount(1)).isEmpty(), "Two pipes of our thread, and nothing to cut on them again");
        ItemStack adapter = craft(level, theirs.copy(), a.copyWithCount(1)), copied = craft(level, theirs.copy(), Workpieces.barOf(Steelmaking.pig(10, 0.8, 0.2, 0.5, 0)));
        helper.assertTrue(com.trtr.steel.Threading.threads(adapter).equals(List.of(0, 200)) && com.trtr.steel.Threading.threads(copied).equals(List.of(200)), "An adapter has both threads, a copy has its master's");
        for (ItemStack middle : List.of(b, adapter)) {
            VesselBlockEntity high = vessel(helper, new BlockPos(1, 3, 1), VesselKind.IRON_TANK, ItemStack.EMPTY), low = vessel(helper, new BlockPos(5, 2, 1), VesselKind.IRON_TANK, ItemStack.EMPTY);
            high.setSolution(Solution.water(2000));
            low.setSolution(Solution.EMPTY);
            lay(helper, new BlockPos(2, 3, 1), a);
            lay(helper, new BlockPos(3, 3, 1), middle);
            lay(helper, new BlockPos(4, 3, 1), b);
            lay(helper, new BlockPos(5, 3, 1), b);
            for (int second = 0; second < 10; second++) com.trtr.fluid.FluidTransport.push(high);
            boolean joined = middle == adapter;
            BlockState seen = level.getBlockState(helper.absolutePos(new BlockPos(2, 3, 1)));
            helper.assertTrue(joined == (low.volumeMb() > 1) && joined == seen.getValue(com.trtr.fluid.ConnectedBlock.SIDES.get(Direction.EAST)), (joined ? "Through the adapter it runs: " : "Strange threads do not screw up: ") + low.volumeMb() + seen);
        }
        // Gas pipes and valves take a thread too; those without one, as in every old world, join anything.
        ItemStack gas = new ItemStack(FluidModule.GAS_PIPE.get()), ownGas = craft(level, ours.copy(), tube.copy(), gas.copy()), theirGas = craft(level, theirs.copy(), gas.copy());
        helper.assertTrue(ownGas.getCount() == 3 && com.trtr.steel.Threading.threads(ownGas).equals(List.of(0)) && com.trtr.steel.Threading.threads(theirGas).equals(List.of(200)), "Cut from a tube after a pattern, or a thread on an old one");
        ItemStack[] line = {ownGas, theirGas, gas};
        for (int i = 0; i < 3; i++) {
            BlockPos from = helper.absolutePos(new BlockPos(1, 2, 3 + i)), to = from.east();
            lay(level, from, FluidModule.GAS_PIPE.get(), ownGas);
            lay(level, to, FluidModule.GAS_PIPE.get(), line[i]);
            boolean joins = i != 1;
            helper.assertTrue(joins == level.getBlockState(from).getValue(com.trtr.fluid.ConnectedBlock.SIDES.get(Direction.EAST)) && joins == com.trtr.steel.Threading.joined(level, from, to), "Gas pipe " + i + " joins: " + joins);
            level.removeBlock(from, false);
            level.removeBlock(to, false);
        }
        ItemStack valve = craft(level, ours.copy(), new ItemStack(FluidModule.VALVE.get()));
        BlockPos at = helper.absolutePos(new BlockPos(1, 2, 3));
        lay(level, at, FluidModule.VALVE.get(), new ItemStack(FluidModule.VALVE.get()));
        int flanged = com.trtr.fluid.ValveBlock.maxHead(level, at);
        level.removeBlock(at, false);
        lay(level, at, FluidModule.VALVE.get(), valve);
        helper.assertTrue(com.trtr.fluid.ValveBlock.maxHead(level, at) > flanged, "A screwed valve stands more head than a flanged one");
        level.removeBlock(at, false);
        level.setBlockAndUpdate(at, FluidModule.VALVE.get().defaultBlockState()); // as an old world has it: nobody noted the joint
        helper.assertTrue(com.trtr.fluid.ValveBlock.maxHead(level, at) > com.trtr.fluid.ValveBlock.maxHead(valve), "A valve of an old world never bursts where it stood");
        helper.succeed();
    }

    private static void lay(ServerLevel level, BlockPos pos, net.minecraft.world.level.block.Block block, ItemStack stack) {
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        level.getBlockEntity(pos).applyComponentsFromItemStack(stack);
        block.setPlacedBy(level, pos, level.getBlockState(pos), null, stack);
    }

    private static void lay(GameTestHelper helper, BlockPos at, ItemStack pipe) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(at);
        level.setBlockAndUpdate(pos, SteelModule.SCREWED_PIPE.get().defaultBlockState());
        level.getBlockEntity(pos).applyComponentsFromItemStack(pipe);
        SteelModule.SCREWED_PIPE.get().setPlacedBy(level, pos, level.getBlockState(pos), null, pipe);
    }

    /** 废钢一路分过来：磁选机把铜挑出去，罐头盒先退锡；没分的混进炉里，轧的时候裂。每一克都还在。 */
    @GameTest(template = "empty")
    public static void unsortedScrapCracksInTheRolls(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        // A tin can is an iron plate still, with its tin on it; the furnace would take both.
        ItemStack plate = Workpieces.convert(Workpieces.barOf(Steelmaking.pig(10, 0.2, 0, 0.3, 0)), ForgeModule.IRON_PLATE.get(), 1);
        ItemStack tinned = com.trtr.steel.Scrap.tinned(plate, new ItemStack(com.trtr.life.Provisions.TINPLATE.get()), Mixture.of(600, TRTRSubstances.TIN, 0.5));
        ItemStack cans = craft(level, tinned.copy(), tinned.copy(), new ItemStack(com.trtr.leadsilver.LeadSilverModule.SOLDER.get()));
        helper.assertTrue(cans.is(com.trtr.life.Provisions.TIN_CAN.get()) && Math.abs(Compositions.of(cans).amountOf(TRTRSubstances.TIN) * cans.getCount() - 1) < 1e-3, "Two plates' tin in six cans: " + Compositions.of(cans));
        helper.assertTrue(com.trtr.steel.Scrap.charge(tinned).amountOf(TRTRSubstances.TIN) > 0.4 && com.trtr.steel.Scrap.charge(new ItemStack(Items.COPPER_INGOT)) != null && com.trtr.steel.Scrap.charge(new ItemStack(Items.IRON_INGOT)) != null
                && com.trtr.steel.Scrap.charge(new ItemStack(IronworksModule.ROLLING_MILL.get())) == null && com.trtr.steel.Scrap.charge(new ItemStack(Items.STICK)) == null, "Tinplate and copper go in as they are, whole machines and sticks do not");

        ItemStack axe = new ItemStack(Items.IRON_AXE);
        Workpieces.setComposition(axe, Compositions.of(plate));
        helper.assertTrue(com.trtr.steel.Scrap.charge(axe) == null && com.trtr.steel.Scrap.refusal(axe) != null && com.trtr.steel.Scrap.refusal(tinned) == null, "A good axe stays in the hand, and it says why");
        axe.setDamageValue(axe.getMaxDamage() - 1);
        helper.assertTrue(com.trtr.steel.Scrap.charge(axe) != null && com.trtr.steel.Scrap.refusal(axe) == null, "Worn out it is scrap");

        // Boiled in hot lye the iron comes out clean, and acid brings the tin down as ore.
        VesselBlockEntity vat = vessel(helper, new BlockPos(1, 2, 1), VesselKind.STONEWARE_VAT, ItemStack.EMPTY);
        vat.setSolution(Solution.of(1000, FluidSubstances.SODIUM_HYDROXIDE, 4).atTemperature(360));
        var player = TestPlayers.survivor(helper, "detinner");
        ItemStack held = tinned.copyWithCount(3);
        helper.assertTrue(com.trtr.steel.Scrap.detin(player, vat, held) != null && held.isEmpty(), "Three plates are stripped");
        ItemStack bare = player.getInventory().getItem(0);
        helper.assertTrue(bare.is(ForgeModule.IRON_PLATE.get()) && bare.getCount() == 3 && Compositions.of(bare).amountOf(TRTRSubstances.TIN) == 0
                && Math.abs(vat.solution().solutes().amountOf(com.trtr.chem.TinChemistry.SODIUM_STANNATE) - 1.5) < 1e-3, "clean iron, and the tin is in the lye: " + vat.solution());
        vat.setSolution(vat.solution().withSolutes(vat.solution().solutes().plus(FluidSubstances.HYDROCHLORIC_ACID, 6)));
        for (int second = 0; second < 30; second++) VesselBlockEntity.serverTick(level, vat.getBlockPos(), vat.getBlockState(), vat);
        vat.stepSecond();
        double oxide = vat.sediment().amountOf(com.trtr.chem.BronzeSubstances.CASSITERITE) + vat.solution().suspended().amountOf(com.trtr.chem.BronzeSubstances.CASSITERITE);
        helper.assertTrue(Math.abs(oxide - 1.5) < 1e-3, "Acid throws it down as tin oxide: " + oxide);

        // The magnet: a mixed feed parts into two chests.
        BlockPos at = new BlockPos(4, 2, 1);
        helper.setBlock(at, com.trtr.dressing.DressingModule.MAGNETIC_SEPARATOR.get()); // faces north: its left is the east
        helper.setBlock(at.east(), Blocks.CHEST);
        helper.setBlock(at.west(), Blocks.CHEST);
        com.trtr.dressing.MagneticSeparatorBlockEntity magnet = helper.getBlockEntity(at);
        ItemStack copper = new ItemStack(Items.COPPER_INGOT, 2), iron = Workpieces.barOf(Steelmaking.pig(10, 0.3, 0.1, 0.4, 0)).copyWithCount(2);
        for (ItemStack feed : List.of(copper, iron)) {
            helper.assertTrue(magnet.insertItem(0, feed.copy(), false).isEmpty(), "It takes " + feed);
            for (int second = 0; second < 6; second++) {
                magnet.settled(new com.trtr.network.ElectricSettlement.Result(2000, 400, 0, 0, 1), 1, 4);
                magnet.stepSecond();
            }
        }
        var left = (net.minecraft.world.Container) helper.getBlockEntity(at.east());
        var right = (net.minecraft.world.Container) helper.getBlockEntity(at.west());
        helper.assertTrue(left.countItem(ForgeModule.WROUGHT_IRON_BAR.get()) == 2 && left.countItem(Items.COPPER_INGOT) == 0 && right.countItem(Items.COPPER_INGOT) == 2, "Iron to the left, copper to the right");

        // And what it costs not to sort: six parts of copper in a thousand.
        Mixture clean = Steelmaking.pig(10, 0.2, 0.1, 0.4, 0);
        for (boolean dirty : new boolean[] {false, true}) {
            ItemStack bars = Workpieces.barOf(dirty ? clean.plus(TRTRSubstances.COPPER, clean.totalMass() * 0.007 / 63.546) : clean).copyWithCount(40);
            Workpieces.setTemperature(bars, 1450, level.getGameTime());
            BlockPos there = new BlockPos(dirty ? 2 : 5, 2, 4);
            helper.setBlock(there, IronworksModule.ROLLING_MILL.get());
            RollingMillBlockEntity mill = helper.getBlockEntity(there);
            mill.addRoll(new ItemStack(IronworksModule.MILL_ROLL.get()));
            mill.addRoll(new ItemStack(IronworksModule.MILL_ROLL.get()));
            mill.insert(bars);
            for (int second = 0; second < 130; second++) mill.settled(PowerSettlement.Result.turning(1));
            int plates = mill.output().getCount(), scrap = 0;
            for (ItemEntity lying : level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(helper.absolutePos(there)).inflate(1))) if (lying.getItem().is(ForgeModule.IRON_SCRAP.get())) scrap += lying.getItem().getCount();
            helper.assertTrue(plates + scrap == 40 && (dirty ? scrap >= 2 && plates >= 10 : scrap == 0), (dirty ? "Coppery steel cracks: " : "Clean steel rolls: ") + plates + " plates, " + scrap + " cracked");
        }
        helper.succeed();
    }

    /** 一炉电弧炉钢照次序炼：吹氧、扒渣、白渣、最后加铬铁，出来是镇静的铬钢；炉子存了再读还接着炼。每一种料都对得上账。 */
    @GameTest(template = "empty")
    public static void anArcFurnaceHeatInItsOrder(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = new BlockPos(3, 2, 3);
        helper.setBlock(at.below(), SynthesisModule.STEEL_LADLE.get());
        helper.setBlock(at, com.trtr.electric.ElectricModule.ARC_FURNACE.get());
        com.trtr.electric.ElectricFurnaceBlockEntity arc = helper.getBlockEntity(at);
        arc.insert(new ItemStack(com.trtr.electric.ElectricModule.GRAPHITE_ELECTRODE.get()));
        Mixture charge = Steelmaking.pig(10, 0.9, 0.3, 0.5, 0.1).plus(TRTRSubstances.TROILITE, 0.015);
        for (int i = 0; i < 25; i++) helper.assertTrue(arc.insert(Workpieces.barOf(charge)), "Scrap goes in");
        Mixture oxygen = Mixture.of(300, TRTRSubstances.OXYGEN, 0.2);
        helper.assertTrue(arc.receiveGas(oxygen).amountOf(TRTRSubstances.OXYGEN) == 0.2, "A cold furnace takes no oxygen");
        arc.setSetpoint(1900);
        arc.setOn(true);
        for (int second = 0; second < 900 && !arc.fluid(); second++) step(arc);
        helper.assertTrue(arc.fluid(), "It melts down: " + arc.temperature());
        for (int i = 0; i < 2; i++) arc.insert(Compositions.with(LimeModule.QUICKLIME.get(), Mixture.of(300, TRTRSubstances.CALCIUM_OXIDE, 8)));
        for (int second = 0; second < 300 && !arc.fluid(); second++) step(arc); // the cold lime has chilled it
        for (int second = 0; second < 40; second++) {
            helper.assertTrue(arc.receiveGas(oxygen).isEmpty(), "Molten it takes what the pipe brings");
            step(arc);
        }
        for (int second = 0; second < 60; second++) step(arc);
        var black = arc.reading();
        helper.assertTrue(black.carbon() < 0.6 && black.phosphorus() < 0.05 && arc.receiveGas(Mixture.of(300, com.trtr.chem.IronworksChemistry.NITROGEN, 1)).totalMoles() > 0.9, "Oxidised: " + black);
        double metal = com.trtr.chem.IronProperties.metalPart(arc.bath()).totalMoles(), slag = arc.bath().totalMoles() - metal;
        double raked = arc.rakeSlag().stream().mapToDouble(stack -> Compositions.of(stack).totalMoles() * stack.getCount()).sum();
        helper.assertTrue(Math.abs(raked + arc.bath().totalMoles() - metal - slag) < 0.05 && raked > 0.9 * slag, "What is raked off leaves the furnace: " + raked + " of " + slag);
        reload(helper, arc);
        arc.insert(Compositions.with(LimeModule.QUICKLIME.get(), Mixture.of(300, TRTRSubstances.CALCIUM_OXIDE, 8)));
        arc.insert(com.trtr.electric.ElectricModule.metal(Mixture.of(300, IronworksChemistry.SILICON, 3).plus(TRTRSubstances.IRON, 1)));
        var foretold = new com.trtr.process.SteelTrial.Arc(arc.furnace().copy(), arc.stepParams(), arc.setpoint(), 1, arc.electrodeSeconds(), arc.beside(), Mixture.empty(300));
        for (int second = 0; second < 180; second++) {
            step(arc);
            foretold.second();
        }
        var white = arc.reading();
        var said = foretold.now().reading();
        helper.assertTrue(said.slag() == white.slag() && Math.abs(said.sulfur() - white.sulfur()) < 0.002 && Math.abs(said.phosphorus() - white.phosphorus()) < 0.002 && Math.abs(said.carbon() - white.carbon()) < 0.01
                && Math.abs(foretold.now().kelvin() - arc.temperature()) < 5, "The trial said so beforehand: " + said + " and it was " + white);
        helper.assertTrue(white.slag() == com.trtr.process.Refining.SlagColour.WHITE && white.sulfur() < black.sulfur() / 2 && white.phosphorus() < 0.05, "Under a white slag: " + white);
        arc.insert(com.trtr.electric.ElectricModule.metal(Mixture.of(300, com.trtr.chem.ElectricSubstances.CHROMIUM, 4).plus(TRTRSubstances.IRON, 2)));
        for (int second = 0; second < 60; second++) step(arc);
        arc.setOn(false);
        arc.tap();
        LadleBlockEntity ladle = helper.getBlockEntity(at.below());
        helper.assertTrue(ladle.molten() && ladle.melt().amountOf(com.trtr.chem.ElectricSubstances.CHROMIUM) > 3.9 && ladle.melt().amountOf(TRTRSubstances.TROILITE) > 0 && SteelCasting.boil(ladle.melt()) == 0, "Killed chrome steel in the ladle, its last traces of sulfur with it: " + ladle.melt());
        helper.succeed();
    }

    private static void step(com.trtr.electric.ElectricFurnaceBlockEntity arc) {
        arc.supply(1);
        arc.stepSecond();
    }

    /** 轴调质以后照样车得动、比退火的耐弯；齿轮渗碳淬火，翘了磨正；不回火的自己裂；烧过头的正火救得回来。 */
    @GameTest(template = "empty")
    public static void partsAreAsGoodAsTheirHeatTreatment(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        long now = level.getGameTime();
        net.minecraft.util.RandomSource luck = net.minecraft.util.RandomSource.create(4);
        ItemStack bar = Workpieces.barOf(Steelmaking.pig(10, 0.45, 0.3, 0.7, 0)), hard = quenched(bar, now, luck);
        helper.assertTrue("too_hard".equals(IronworksModule.refusal(MachineTools.Tool.SCREW_LATHE, hard)) || Workpieces.hardness(hard) <= MachineTools.CUTTABLE, "Straight from the water the cutter will not have it");
        ItemStack tough = tempered(hard, 700);
        ItemStack shaft = IronworksModule.machining(MachineTools.Tool.SCREW_LATHE, tough, IronworksModule.STEEL_SHAFT.get(), new Size(0, 40)).part();
        ItemStack plain = IronworksModule.machining(MachineTools.Tool.SCREW_LATHE, bar, IronworksModule.STEEL_SHAFT.get(), new Size(0, 40)).part();
        helper.assertTrue(Workpieces.isPiece(shaft) && Workpieces.treatment(shaft).equals(Workpieces.treatment(tough)) && Workpieces.endurance(shaft) > 1.2 * Workpieces.endurance(plain)
                && com.trtr.fit.Parts.hardness(shaft) > com.trtr.fit.Parts.hardness(plain), "A shaft keeps the treatment of its bar and stands more bending: " + Workpieces.endurance(shaft));

        ItemStack gear = com.trtr.component.Compositions.with(IronworksModule.CUT_GEAR.get(), Steelmaking.pig(20, 0.12, 0.2, 0.5, 0));
        Workpieces.setCarbon(gear, new com.trtr.process.Carburising.Profile(0.9, 0.12, false));
        ItemStack cased = quenched(gear, now, luck);
        helper.assertTrue(com.trtr.fit.Parts.size(cased).form() > com.trtr.fit.Parts.size(gear).form() + 10, "Quenching warps it: " + com.trtr.fit.Parts.size(cased));
        ItemStack ground = IronworksModule.machining(MachineTools.Tool.GRINDER, cased, null, new Size(0, 10)).part();
        helper.assertTrue(ground.is(IronworksModule.CUT_GEAR.get()) && com.trtr.fit.Parts.size(ground).form() == 10 && Workpieces.treatment(ground).hardened() && Workpieces.carbon(ground).surface() > 0.8, "Ground true again with its case on: " + ground);
        helper.assertTrue(com.trtr.fit.Parts.weakness(ground) < 0.5, "Hard outside, tough inside, it holds");

        ItemStack glass = quenched(Workpieces.convert(Workpieces.barOf(Steelmaking.pig(10, 0.8, 0.3, 0.7, 0)), IronworksModule.STEEL_SHAFT.get(), 1), now, luck);
        helper.assertTrue(com.trtr.fit.Parts.weakness(glass) > 0.9, "Glass-hard it cracks of itself: " + com.trtr.fit.Parts.weakness(glass));
        // Overheated, and put right by heating it once more to cherry red.
        ItemStack burnt = bar.copy();
        for (int second = 0; second < 90; second++) burnt = Workpieces.heatStep(burnt, 1440, now, 293);
        burnt.remove(com.trtr.forge.ForgeComponents.TEMPERATURE.get());
        helper.assertTrue(Workpieces.treatment(burnt).coarse() && Workpieces.appearance(burnt).equals("overheated") && Workpieces.toughness(burnt, false) < 0.7 * Workpieces.toughness(bar, false), "Overheated: " + burnt);
        for (int second = 0; second < 90; second++) burnt = Workpieces.heatStep(burnt, 1150, now, 293);
        burnt.remove(com.trtr.forge.ForgeComponents.TEMPERATURE.get());
        helper.assertTrue(Workpieces.treatment(burnt).equals(com.trtr.chem.IronProperties.Treatment.NONE) && ItemStack.isSameItemSameComponents(burnt, bar), "Normalised it is the bar it was: " + burnt.getComponentsPatch());
        helper.succeed();
    }

    private static ItemStack quenched(ItemStack piece, long now, net.minecraft.util.RandomSource luck) {
        ItemStack hot = piece.copy();
        Workpieces.setTemperature(hot, 1100, now);
        return Workpieces.quench(hot, com.trtr.chem.IronProperties.Quench.OIL, now, luck).stack();
    }

    /** 机车的弹簧：车床上绕的是软的，装上去阀早早放汽，攒不起压力；淬火、回到蓝的才撑得住，存档、拆下再放都还是那一只。 */
    @GameTest(template = "empty")
    public static void aLocomotiveNeedsATemperedSpring(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ItemStack bar = Workpieces.barOf(com.trtr.process.Steelmaking.pig(10, 0.65, 0.2, 0.6, 0));
        var job = IronworksModule.job(com.trtr.process.MachineTools.Tool.SCREW_LATHE, bar, IronworksModule.STEEL_SPRING.get());
        ItemStack soft = IronworksModule.machining(com.trtr.process.MachineTools.Tool.SCREW_LATHE, bar, job.part(), com.trtr.process.Size.of(0, 50)).part();
        ItemStack red = soft.copy();
        Workpieces.setTemperature(red, 1100, level.getGameTime());
        ItemStack hard = Workpieces.quench(red, com.trtr.chem.IronProperties.Quench.OIL, level.getGameTime(), net.minecraft.util.RandomSource.create(5)).stack();
        ItemStack blue = tempered(hard, 590);
        double slack = IronworksModule.springHolds(soft), brittle = IronworksModule.springHolds(hard), good = IronworksModule.springHolds(blue);
        helper.assertTrue(slack < 0.7 && brittle < 0.8 && good > 0.95, "Soft it sags, glass-hard it snaps, blue it holds: " + slack + ", " + brittle + ", " + good);

        ItemStack made = MatterGameTests.craft(level, 3, 2, List.of(soft, new ItemStack(IronworksModule.SAFETY_VALVE.get()), new ItemStack(IronworksModule.IRON_BOILER.get()),
                ItemStack.EMPTY, new ItemStack(IronworksModule.HIGH_PRESSURE_ENGINE.get()), new ItemStack(Items.MINECART)));
        BlockPos rail = new BlockPos(3, 2, 3);
        helper.setBlock(rail.below(), Blocks.STONE);
        helper.setBlock(rail, Blocks.RAIL);
        var player = TestPlayers.mock(helper);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, made);
        made.useOn(new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.phys.BlockHitResult(helper.absolutePos(rail).getCenter(), net.minecraft.core.Direction.UP, helper.absolutePos(rail), false)));
        var engine = level.getEntitiesOfClass(com.trtr.haulage.SteamLocomotive.class, new net.minecraft.world.phys.AABB(helper.absolutePos(rail)).inflate(1)).getFirst();
        double low = pressure(engine);
        net.minecraft.nbt.CompoundTag saved = engine.saveWithoutId(new net.minecraft.nbt.CompoundTag());
        engine.discard();
        engine = new com.trtr.haulage.SteamLocomotive(com.trtr.haulage.HaulageModule.STEAM_LOCOMOTIVE.get(), level);
        engine.load(saved);
        helper.assertTrue(Math.abs(pressure(engine) - low) < 1e-6, "The same spring after loading");
        ItemStack old = engine.fitSpring(blue);
        double high = pressure(engine);
        helper.assertTrue(ItemStack.isSameItemSameComponents(old, soft) && low < 0.75 * high && high > 0.95 * engine.boiler().tier().ratedGaugeAtm(), "It blows off early on a soft spring: " + low + " against " + high);
        player.getServer().getPlayerList().remove(player);
        helper.succeed();
    }

    /** 烧到安全阀放汽，锅里是几个大气压。 */
    private static double pressure(com.trtr.haulage.SteamLocomotive engine) {
        engine.boiler().addWater(20000, true);
        engine.boiler().addFuel(com.trtr.process.FurnaceFuel.COAL);
        engine.boiler().ignite();
        double top = 0;
        for (int second = 0; second < 600; second++) {
            if (engine.boiler().fuelJoules() < 1e7) engine.boiler().addFuel(com.trtr.process.FurnaceFuel.COAL);
            engine.boiler().step(293);
            top = engine.boiler().gaugeAtm();
        }
        return top;
    }

    private static ItemStack tempered(ItemStack hard, double kelvin) {
        ItemStack warm = hard.copy();
        Workpieces.setTreatment(warm, Workpieces.treatment(warm).heatedTo(kelvin));
        return warm;
    }

    /** 雇来的分拣工：从仓库领废料，碰磁铁、蹭砂轮，一类归一只箱子；没有空箱子就停下来说，不送回仓库。 */
    @GameTest(template = "empty")
    public static void aHiredSorterPartsTheScrap(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        SettlerGameTests.civ(helper, 2);
        SettlerGameTests.floor(helper, Blocks.STONE);
        var owner = SettlerGameTests.player(helper, "scrap-owner");
        var settlement = SettlerGameTests.settlement(helper, owner);
        BlockPos store = SettlerGameTests.CHEST, wheel = new BlockPos(store.getX() <= 4 ? 8 : 0, 2, store.getZ() <= 4 ? 8 : 0);
        int in = wheel.getX() == 8 ? -1 : 1, along = wheel.getZ() == 8 ? -1 : 1;
        helper.setBlock(wheel, Blocks.GRINDSTONE);
        BlockPos first = wheel.offset(in, 0, 0), second = wheel.offset(0, 0, along);
        helper.setBlock(first, Blocks.CHEST);
        ItemStack clean = IronworksModule.chips(Steelmaking.pig(5, 0.3, 0.1, 0.4, 0)).copyWithCount(20);
        ItemStack stainless = IronworksModule.chips(Steelmaking.pig(5, 0.1, 0.3, 0.6, 0).plus(com.trtr.chem.ElectricSubstances.CHROMIUM, 1.4).plus(com.trtr.chem.ElectricSubstances.NICKEL, 0.7)).copyWithCount(6);
        SettlerGameTests.stock(helper, clean.copy(), stainless.copy(), new ItemStack(com.trtr.dressing.DressingModule.HAND_LODESTONE.get()), new ItemStack(Items.BREAD, 3));
        var job = com.trtr.settler.Professions.get(com.trtr.steel.ScrapSorterJob.ID);
        var worker = SettlerGameTests.settler(helper, settlement);
        helper.assertTrue(SettlerGameTests.assign(helper, owner, worker, wheel) != null, "Not before his master has struck a spark himself");
        com.trtr.steel.Scrap.spark(level, helper.absolutePos(wheel), TestPlayers.survivor(helper, "sparks"), clean); // somebody else's sparks do not count
        com.trtr.settler.Mastery.grant(level, owner.getUUID(), job.id());
        var refusal = SettlerGameTests.assign(helper, owner, worker, wheel);
        helper.assertTrue(refusal == null && worker.profession() == job, "He takes the grindstone: " + refusal);
        work(job, worker, level, helper.absolutePos(wheel));
        int iron = count(helper, first, clean) + count(helper, second, clean), nickel = count(helper, first, stainless);
        helper.assertTrue((iron == 20) != (nickel == 6) && worker.carried(com.trtr.steel.Scrap::isRefuse) > 0 && !com.trtr.settler.Profession.reported(worker).isEmpty(),
                "One chest takes one kind, and with no other he stands and says so: " + iron + " iron, " + nickel + " stainless");
        helper.setBlock(second, Blocks.CHEST);
        work(job, worker, level, helper.absolutePos(wheel));
        boolean ironFirst = count(helper, first, clean) == 20;
        helper.assertTrue(count(helper, ironFirst ? first : second, clean) == 20 && count(helper, ironFirst ? second : first, stainless) == 6 && worker.carried(com.trtr.steel.Scrap::isRefuse) == 0,
                "A chest of iron and a chest of stainless, not a piece lost");
        helper.assertTrue(SettlerGameTests.stored(helper, com.trtr.dressing.DressingModule.HAND_LODESTONE.get()) == 1 && SettlerGameTests.stored(helper, Items.BREAD) == 3, "The magnet is back on its shelf");
        SettlerGameTests.finish(helper, settlement);
    }

    private static void work(com.trtr.settler.Profession job, com.trtr.settler.SettlerEntity worker, ServerLevel level, BlockPos station) {
        for (int step = 0; step < 200; step++) {
            var task = job.plan(worker, level, station);
            if (task == null) return;
            task.action().run();
        }
    }

    private static int count(GameTestHelper helper, BlockPos at, ItemStack like) {
        if (!(helper.getLevel().getBlockEntity(helper.absolutePos(at)) instanceof net.minecraft.world.Container box)) return 0;
        int total = 0;
        for (int slot = 0; slot < box.getContainerSize(); slot++) if (ItemStack.isSameItemSameComponents(box.getItem(slot), like)) total += box.getItem(slot).getCount();
        return total;
    }

    /** 有孔的齿坯刨出来的齿轮，装上机器照样转，转着转着崩了牙；换上锻的就没事。 */
    @GameTest(template = "empty")
    public static void aHollowGearStripsUnderLoad(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        for (boolean hollow : new boolean[] {true, false}) {
            ItemStack gear = new ItemStack(IronworksModule.CUT_GEAR.get());
            gear.set(TRTRComponents.COMPOSITION.get(), com.trtr.component.Composition.of(Steelmaking.pig(16, 3.5, 2, 0, 0.1)));
            if (hollow) Castings.with(gear, com.trtr.process.Flaw.of(5, 0));
            ItemStack mill = craft(level, new ItemStack(IronworksModule.MILL_ROLL.get()), new ItemStack(IronworksModule.MILL_ROLL.get()), ItemStack.EMPTY, gear, new ItemStack(IronworksModule.CUT_GEAR.get()),
                    ItemStack.EMPTY, new ItemStack(IronworksModule.MACHINED_FRAME.get()));
            helper.assertTrue(mill.is(SteelModule.STRAND_ROLLS_ITEM.get()), "Withdrawal rolls: " + mill);
            BlockPos at = new BlockPos(hollow ? 2 : 5, 2, 2);
            helper.setBlock(at, SteelModule.STRAND_ROLLS.get());
            StrandRollsBlockEntity rolls = helper.getBlockEntity(at);
            rolls.applyComponentsFromItemStack(mill);
            int seconds = 0;
            for (; seconds < 7200 && !rolls.bearingStuck(); seconds++) {
                rolls.settled(PowerSettlement.Result.turning(1, 2000, 2000));
                if (seconds == 300) reload(helper, rolls);
            }
            helper.assertTrue(hollow ? seconds > 600 && seconds < 7200 && rolls.bearingFeel().equals("broken_gear") : seconds == 7200, (hollow ? "It strips: " : "It runs on: ") + seconds + " s, " + rolls.bearingFeel());
        }
        helper.succeed();
    }

    /** 真客户端拍的那几处摆设，在这里先搭一遍。 */
    @GameTest(template = "empty")
    public static void theScenesForThePhotographsStand(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(1, 2, 2));
        StrandRollsBlockEntity drawing = com.trtr.clientcheck.SteelScenes.strand(level, at, false), leaked = com.trtr.clientcheck.SteelScenes.strand(level, at.east(4), true);
        helper.assertTrue(!drawing.leaked() && level.getBlockState(at.above()).getValue(com.trtr.block.RunningState.RUNNING) && leaked.leaked()
                && level.getBlockState(at.east(4).above()).getValue(com.trtr.steel.StrandPartBlock.CLOGGED), "One strand glows, the other is clogged with what broke out");
        helper.assertTrue(com.trtr.clientcheck.SteelScenes.jars(level, at.south(3)).size() == 5 && level.getBlockState(at.south(3).east(2)).getValue(com.trtr.fluid.GlazedJarBlock.GLAZE) == com.trtr.fluid.GlazedJarBlock.Glaze.CRAZED
                && level.getBlockState(at.south(3).east(8)).getValue(com.trtr.fluid.EnamelledTankBlock.CHIPPED), "The jars show their glaze and the tank its chips");
        com.trtr.clientcheck.SteelScenes.hammers(level, at.south(5));
        helper.assertTrue(com.trtr.clientcheck.SteelScenes.pieces().size() > 20, "and the sheet of pieces is full");
        helper.succeed();
    }

    private SteelGameTests() {}
}
