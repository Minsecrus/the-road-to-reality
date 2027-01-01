package com.trtr;

import java.util.ArrayList;
import java.util.List;

import com.trtr.block.KilnBlock;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.bronze.BronzeModule;
import com.trtr.chem.Mixture;
import com.trtr.civ.CivModule;
import com.trtr.clay.ClayModule;
import com.trtr.clay.Clays;
import com.trtr.clay.PottersWheelBlockEntity;
import com.trtr.clay.TestTileItem;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.fit.Assembly;
import com.trtr.ironworks.Castings;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.SandBedBlockEntity;
import com.trtr.ironworks.SteamEngineBlockEntity;
import com.trtr.lime.LimeModule;
import com.trtr.network.PowerSettlement;
import com.trtr.process.CastForm;
import com.trtr.process.ClayBody;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.MachineTools;
import com.trtr.process.Size;
import com.trtr.process.Steelmaking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 泥料（docs/012 陶）和铸件（docs/014 铸铁）：从和泥、舂砂型起，到用坏为止，中间每一步的选择都看得到后果。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public final class ClayGameTests {
    private static ItemStack kneaded(ServerLevel level, Item clay, int clays, Item temper, int tempers) {
        List<ItemStack> grid = new ArrayList<>();
        for (int i = 0; i < 9; i++) grid.add(i < clays ? new ItemStack(clay) : i < clays + tempers ? new ItemStack(temper) : ItemStack.EMPTY);
        return MatterGameTests.craft(level, 3, 3, grid);
    }

    private static ItemStack crafted(ServerLevel level, ItemStack clay, int width, int height, int... cells) {
        List<ItemStack> grid = new ArrayList<>();
        for (int cell : cells) grid.add(cell == 1 ? clay.copyWithCount(1) : ItemStack.EMPTY);
        return MatterGameTests.craft(level, width, height, grid);
    }

    private static ItemStack dry(ItemStack raw) {
        ItemStack dry = raw.copy();
        dry.remove(ClayModule.DRYING.get());
        return dry;
    }

    /** 烧一窑，返回 {完好的, 碎陶}。 */
    private static int[] fire(GameTestHelper helper, BlockPos at, ItemStack raw) {
        helper.setBlock(at, TRTRBlocks.KILN.get());
        KilnBlockEntity kiln = helper.getBlockEntity(at);
        kiln.insert(raw.copy());
        for (int i = 0; i < 12; i++) kiln.addFuel(FurnaceFuel.CHARCOAL);
        kiln.ignite();
        for (int second = 0; second < 1200 && (kiln.isLit() || kiln.temperature() > 400); second++) kiln.stepSecond();
        KilnBlock.Pulled pulled = kiln.nextOut() < 0 ? new KilnBlock.Pulled(ItemStack.EMPTY, kiln.takeSherds()) : KilnBlock.pull(kiln, kiln.nextOut(), 64);
        helper.assertTrue(pulled.whole().isEmpty() || !pulled.whole().is(Clays.GREENWARE), "It was fired: " + pulled.whole());
        return new int[] {pulled.whole().getCount(), pulled.cracked()};
    }

    @GameTest(template = "empty")
    public static void theClayDecidesWhatThePotIsGoodFor(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Item grog = CivModule.POTSHERD.get(), ball = Items.CLAY_BALL;
        ItemStack usual = kneaded(level, ball, 3, Items.SAND, 1), rich = kneaded(level, ball, 8, Items.SAND, 1), lean = kneaded(level, ball, 5, grog, 4),
                fire = kneaded(level, LimeModule.FIRECLAY_BALL.get(), 5, grog, 4);
        helper.assertTrue(usual.getCount() == 4 && !usual.has(ClayModule.BODY.get()) && rich.getCount() == 9 && lean.getCount() == 9, "What goes into the heap comes out of it; the old mixture is the old clay");
        helper.assertTrue(kneaded(level, ball, 3, grog, 1).getCount() == 4 && Clays.body(kneaded(level, ball, 3, grog, 1)).kind() == ClayBody.Temper.GROG, "Three to one remembers what was mixed in, too");

        // Tiles of each tell them apart before a pot is made; cracked ones are not lost in the kiln, they are the answer.
        ItemStack richTile = crafted(level, rich, 1, 1, 1), leanTile = crafted(level, lean, 1, 1, 1);
        helper.assertTrue(richTile.getCount() == 4 && TestTileItem.cracks(richTile) == 2 && TestTileItem.pores(richTile) == 0
                && TestTileItem.cracks(leanTile) == 0 && TestTileItem.pores(leanTile) == 2, "The rich tile is cracked and tight, the lean one sound and open");
        helper.assertTrue(fire(helper, new BlockPos(1, 2, 1), dry(richTile.copyWithCount(4)))[0] == 4, "Every tile comes back");

        // Jars: rich clay tears in the kiln, the usual clay does not, and what is put in wet bursts.
        int[] jars = {0, 1, 1, 0, 1, 1};
        ItemStack richJar = crafted(level, rich, 2, 2, 1, 0, 1, 1), usualJar = crafted(level, usual, 2, 2, 1, 0, 1, 1);
        helper.assertTrue(richJar.is(BronzeModule.RAW_JAR.get()) && Clays.wetness(richJar, level.getGameTime()) == 1 && Clays.body(richJar).temper() == 11, "A jar of that clay, fresh from the hands and wet");
        int[] torn = fire(helper, new BlockPos(3, 2, 1), dry(richJar).copyWithCount(16)), sound = fire(helper, new BlockPos(5, 2, 1), dry(usualJar).copyWithCount(16)),
                burst = fire(helper, new BlockPos(1, 2, 3), usualJar.copyWithCount(16));
        helper.assertTrue(torn[0] + torn[1] == 16 && torn[1] >= 1 && torn[0] >= 1, "Some of the sixteen are sherds now: " + torn[0] + " + " + torn[1]);
        helper.assertTrue(sound[0] == 16 && sound[1] == 0 && burst[0] + burst[1] == 16 && burst[1] >= 1, "dry and tempered they all stand, wet they do not: " + burst[0] + " + " + burst[1]);

        // A crucible and a mould of lean grog clay outlast the old ones; fireclay wants a hotter kiln.
        ItemStack rawLean = dry(crafted(level, lean, 2, 2, 1, 1, 1, 1)), rawFire = dry(crafted(level, fire, 2, 2, 1, 1, 1, 1));
        ItemStack crucible = KilnRecipes.result(rawLean, 1290), hot = KilnRecipes.result(rawFire, 1290);
        helper.assertTrue(crucible != null && crucible.is(TRTRItems.CRUCIBLE.get()) && hot == null && KilnRecipes.result(rawFire, 1400) != null, "River clay is fired where fireclay stays raw");
        int life = CrucibleFurnaceBlockEntity.lifeOf(crucible);
        helper.assertTrue(life > 40 && CrucibleFurnaceBlockEntity.lifeOf(KilnRecipes.result(rawFire, 1400)) > life, "It stands twice the heats: " + life);
        ItemStack furnace = MatterGameTests.craft(level, 2, 2, List.of(new ItemStack(Items.BRICK), new ItemStack(Items.BRICK), crucible.copy(), new ItemStack(Items.BRICK)));
        BlockPos pot = new BlockPos(5, 2, 5);
        helper.setBlock(pot, TRTRBlocks.CRUCIBLE_FURNACE.get());
        CrucibleFurnaceBlockEntity placed = helper.getBlockEntity(pot);
        placed.applyComponentsFromItemStack(furnace);
        placed.stepSecond();
        helper.assertTrue(placed.heatsLeft() == life, "The furnace built round it knows it: " + placed.heatsLeft());
        placed.loadWithComponents(placed.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
        helper.assertTrue(placed.heatsLeft() == life, "and still does after a reload");
        ItemStack blank = crafted(level, lean, 2, 1, 1, 1);
        ItemStack mold = KilnRecipes.result(Clays.shaped(blank, new ItemStack(TRTRItems.CastShape.AXE.rawMold()), level, helper.absolutePos(pot)), 1200);
        helper.assertTrue(mold != null && mold.getMaxDamage() > 2 * TRTRItems.CastShape.MOLD_USES, "A mould of it takes more pours: " + mold);

        // The wheel: two lumps for what took three by hand, thin and even; lean clay tears on it.
        BlockPos at = new BlockPos(3, 2, 5);
        helper.setBlock(at, ClayModule.POTTERS_WHEEL.get());
        PottersWheelBlockEntity wheel = helper.getBlockEntity(at);
        ItemStack heap = rich.copyWithCount(8);
        helper.assertTrue(wheel.insert(heap) == 8 && !Clays.body(lean).throwable(), "Rich clay on the wheel");
        for (int second = 0; second < 40; second++) {
            wheel.kick();
            wheel.settled(PowerSettlement.Result.IDLE);
        }
        ItemStack thrown = wheel.takeMade();
        helper.assertTrue(thrown.is(BronzeModule.RAW_JAR.get()) && thrown.getCount() == 4 && wheel.clay().isEmpty() && Clays.body(thrown).wall() == ClayBody.Wall.THROWN
                && ClayModule.loss(dry(thrown), 0) < ClayModule.loss(dry(richJar), 0) / 2, "Four jars of eight lumps, and fewer will crack: " + thrown);
        helper.succeed();
    }

    /** 气缸：白口铁没扎冒口，里面一个大缩孔；灰口铁扎一只冒口、砂型晾干，实实在在。上了机器，前一只顶不了多久就裂。 */
    @GameTest(template = "empty")
    public static void aHollowCylinderCracksInTheEngine(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ItemStack pattern = com.trtr.ironworks.PatternItem.of(CastForm.CYLINDER), flask = new ItemStack(IronworksModule.MOLDING_FLASK.get()), sand = new ItemStack(IronworksModule.MOLDING_SAND.get());
        ItemStack green = MatterGameTests.craft(level, 2, 2, List.of(flask, sand, pattern, new ItemStack(Items.STICK)));
        ItemStack baked = KilnRecipes.result(green, 700);
        helper.assertTrue(baked != null && Clays.wetness(baked, level.getGameTime()) == 0 && Castings.risers(baked) == 1 && KilnRecipes.finished(baked), "A gentle fire bakes the mould dry");
        helper.assertTrue(Castings.risers(green) == 1 && Clays.wetness(green, level.getGameTime()) == 1, "A stick in the sand makes a riser; the sand is green");
        helper.assertTrue(com.trtr.ironworks.PatternItem.copied(new ItemStack(IronworksModule.ROUGH_CYLINDER.get())) == CastForm.CYLINDER
                && com.trtr.ironworks.PatternItem.copied(new ItemStack(TRTRItems.CastShape.AXE.head())) == CastForm.AXE
                && TRTRItems.CastShape.ofPattern(com.trtr.ironworks.PatternItem.of(CastForm.AXE)) == TRTRItems.CastShape.AXE, "A pattern is cut from any sample and presses clay as well as sand");

        Mixture grey = Steelmaking.pig(100, 3.5, 2.0, 0, 0.1), white = Steelmaking.pig(100, 3.5, 0.5, 0, 0.1);
        ItemStack good = cast(helper, new BlockPos(1, 2, 1), dry(green), grey), blown = cast(helper, new BlockPos(3, 2, 1), green, grey),
                hollow = cast(helper, new BlockPos(5, 2, 1), IronworksModule.sandMold(CastForm.CYLINDER), white);
        helper.assertTrue(Castings.flaw(good).voids() == 0 && Castings.flaw(blown).gas() > 0 && Castings.flaw(blown).shrink() == 0 && Castings.flaw(hollow).shrink() > 35,
                "Dry and fed it is sound, green it is blown, unfed white iron is hollow: " + Castings.flaw(good) + Castings.flaw(blown) + Castings.flaw(hollow));

        // Bored, the hole is still in it, and five atmospheres find it.
        ItemStack softHollow = Castings.with(good.copy(), Castings.flaw(hollow));
        ItemStack bored = IronworksModule.machining(MachineTools.Tool.BORING_MILL, softHollow, null, new Size(0, 90)).part();
        helper.assertTrue(Castings.flaw(bored).equals(Castings.flaw(hollow)), "The cutter does not fill it");
        for (boolean sound : new boolean[] {true, false}) {
            ItemStack cylinder = sound ? IronworksModule.machining(MachineTools.Tool.BORING_MILL, good, null, new Size(0, 90)).part() : bored;
            ItemStack built = MatterGameTests.craft(level, 2, 2, List.of(new ItemStack(IronworksModule.STEEL_SHAFT.get()), new ItemStack(IronworksModule.CUT_GEAR.get()), cylinder,
                    new ItemStack(IronworksModule.MACHINED_FRAME.get())));
            BlockPos at = new BlockPos(2, 2, sound ? 4 : 6);
            helper.setBlock(at.west(), IronworksModule.IRON_BOILER.get());
            helper.setBlock(at, IronworksModule.HIGH_PRESSURE_ENGINE.get());
            SteamEngineBlockEntity engine = helper.getBlockEntity(at);
            engine.applyComponentsFromItemStack(built);
            helper.setBlock(at.east(), com.trtr.power.PowerModule.FLYWHEEL.get().defaultBlockState().setValue(com.trtr.power.ShaftBlock.AXIS, net.minecraft.core.Direction.Axis.X));
            engine.ensureJoined();
            engine.fitGovernor();
            ((com.trtr.power.MechanicalBlockEntity) helper.getBlockEntity(at.east())).ensureJoined();
            com.trtr.ironworks.BoilerBlockEntity boiler = helper.getBlockEntity(at.west());
            double before = engine.kept();
            int second = 0;
            for (; second < 3600 && engine.kept() > 0.05; second++) {
                boiler.boiler().restore(3000, 1e8, 1e8, 0, 0, false, true, true, 0);
                com.trtr.power.MechanicalNetwork.settle(level, helper.absolutePos(at));
            }
            helper.assertTrue(sound ? before > 0.8 && second == 3600 && engine.kept() == before : before < 0.7 && second < 3600 && second > 60,
                    (sound ? "A sound cylinder does an hour and is as good as ever: " : "A hollow one splits within it: ") + before + " to " + engine.kept() + " after " + second + " s");
            helper.assertTrue(sound || Assembly.parts(engine).stream().anyMatch(part -> Castings.flaw(part).broken()), "and comes out of the engine cracked");
            helper.assertTrue(!engine.bearingStuck(), "The gear and the shaft were sound");
            boiler.boiler().extinguish();
            helper.setBlock(at.west(), net.minecraft.world.level.block.Blocks.AIR);
        }
        helper.succeed();
    }

    /** 浇一件，连冒口一起过秤。 */
    private static ItemStack cast(GameTestHelper helper, BlockPos at, ItemStack mold, Mixture iron) {
        helper.setBlock(at, IronworksModule.SAND_BED.get());
        SandBedBlockEntity bed = helper.getBlockEntity(at);
        helper.assertTrue(bed.setMold(mold), "The mould is set");
        double poured = bed.accept(iron, 1600, helper.getLevel().getGameTime() - 100_000);
        double mass = bed.metal().totalMass();
        helper.assertTrue(Math.abs(poured - CastForm.CYLINDER.mol() * (1 + 0.25 * Castings.risers(mold))) < 1e-6, "It takes the casting and its risers: " + poured);
        ItemStack made = bed.takeOut(), sawn = bed.takeRisers();
        helper.assertTrue(made.is(IronworksModule.ROUGH_CYLINDER.get()) && sawn.isEmpty() == (Castings.risers(mold) == 0)
                && Math.abs(Compositions.of(made).totalMass() + Compositions.of(sawn).totalMass() - mass) < 0.05, "and casting and risers weigh what was poured");
        made.remove(com.trtr.forge.ForgeComponents.TEMPERATURE.get());
        helper.assertTrue(!made.has(DataComponents.DAMAGE), "");
        return made;
    }

    private ClayGameTests() {}
}
