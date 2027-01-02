package com.trtr.clientcheck;

import java.util.ArrayList;
import java.util.List;

import com.trtr.TRTRComponents;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.clay.ClayModule;
import com.trtr.clay.Clays;
import com.trtr.clay.Glazing;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.Workpieces;
import com.trtr.ironworks.Castings;
import com.trtr.ironworks.IronworksModule;
import com.trtr.life.Provisions;
import com.trtr.lime.LimeModule;
import com.trtr.network.PowerSettlement;
import com.trtr.power.MachineBlock;
import com.trtr.process.ClayBody;
import com.trtr.process.GlassRules;
import com.trtr.process.Fusing;
import com.trtr.process.SteelCasting;
import com.trtr.process.Steelmaking;
import com.trtr.steel.Dies;
import com.trtr.steel.DropHammerBlockEntity;
import com.trtr.steel.SteelModule;
import com.trtr.steel.StrandRollsBlockEntity;
import com.trtr.steel.Threading;
import com.trtr.synthesis.LadleBlockEntity;
import com.trtr.synthesis.SynthesisModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** {@link ClientCheck} 拍钢和釉用的摆设，只在服务端搭；SteelGameTests 也搭一遍，免得到了真客户端才知道搭错了。 */
public final class SteelScenes {
    private static ItemStack steel(double carbon) {
        return Workpieces.barOf(Steelmaking.pig(10, carbon, 0.2, 0.5, 0));
    }

    /** 一台三段夹辊的连铸机，拉矫辊在 foot，朝南；拉了几秒，正红着。hurried：接着把它拉漏。 */
    public static StrandRollsBlockEntity strand(ServerLevel level, BlockPos foot, boolean hurried) {
        level.setBlock(foot, SteelModule.STRAND_ROLLS.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
        for (int i = 1; i <= 3; i++) level.setBlock(foot.above(i), SteelModule.STRAND_GUIDE.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(foot.above(4), SteelModule.STRAND_MOULD.get().defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(foot.above(5), SynthesisModule.STEEL_LADLE.get().defaultBlockState(), Block.UPDATE_ALL);
        vessel(level, foot.above(4).east(), VesselKind.LARGE_BARREL, ItemStack.EMPTY, Solution.water(8000));
        LadleBlockEntity ladle = (LadleBlockEntity) level.getBlockEntity(foot.above(5));
        ladle.pour(Steelmaking.pig(600, 0.3, 0.3, 0.6, 0), 1870);
        StrandRollsBlockEntity rolls = (StrandRollsBlockEntity) level.getBlockEntity(foot);
        for (int second = 0; second < 6; second++) rolls.settled(PowerSettlement.Result.turning(1));
        if (hurried) {
            rolls.setSpeed(SteelCasting.SPEEDS.length - 1);
            for (int second = 0; second < 3 && !rolls.leaked(); second++) rolls.settled(PowerSettlement.Result.turning(1));
        }
        com.trtr.block.RunningState.show(rolls, !hurried);
        return rolls;
    }

    /** 两台落锤：一台在锤，一台装着模等料。 */
    public static void hammers(ServerLevel level, BlockPos at) {
        for (int i = 0; i < 2; i++) {
            BlockPos pos = at.east(2 * i);
            level.setBlock(pos, SteelModule.DROP_HAMMER.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.SOUTH), Block.UPDATE_ALL);
            DropHammerBlockEntity hammer = (DropHammerBlockEntity) level.getBlockEntity(pos);
            hammer.fit(die());
            if (i == 1) continue;
            ItemStack bars = steel(0.5).copyWithCount(6);
            Workpieces.setTemperature(bars, 1450, level.getGameTime());
            hammer.insert(bars);
            blow(level, pos);
        }
    }

    /** 落锤锤一下；拍照的时候一秒一下，和真的一样。 */
    public static void blow(ServerLevel level, BlockPos hammer) {
        DropHammerBlockEntity machine = (DropHammerBlockEntity) level.getBlockEntity(hammer);
        machine.settled(PowerSettlement.Result.turning(1));
        com.trtr.block.RunningState.show(machine, true);
    }

    private static ItemStack die() {
        ItemStack blank = Compositions.with(SteelModule.DIE_BLANK.get(), Steelmaking.pig(40, 0.7, 0.3, 0.8, 0));
        blank.set(SteelModule.DIE.get(), "pickaxe_head");
        return Dies.sunk(blank, Compositions.with(SteelModule.FORGING_DIE.get(), Steelmaking.pig(32, 0.7, 0.3, 0.8, 0)));
    }

    private static final ClayBody SAND = new ClayBody(ClayBody.Clay.RIVER, ClayBody.Temper.SAND, 25, ClayBody.Wall.COILED),
            GROG = new ClayBody(ClayBody.Clay.RIVER, ClayBody.Temper.GROG, 40, ClayBody.Wall.COILED),
            FLINT = new ClayBody(ClayBody.Clay.RIVER, ClayBody.Temper.FLINT, 44, ClayBody.Wall.COILED);

    private static void vessel(ServerLevel level, BlockPos pos, VesselKind kind, ItemStack stack, Solution inside) {
        level.setBlock(pos, FluidModule.block(kind).defaultBlockState(), Block.UPDATE_ALL);
        VesselBlockEntity vessel = (VesselBlockEntity) level.getBlockEntity(pos);
        if (!stack.isEmpty()) vessel.applyComponentsFromItemStack(stack);
        vessel.setSolution(inside);
        BlockState look = FluidModule.block(kind) instanceof com.trtr.block.Looks.Source source ? source.look(vessel.getBlockState(), vessel) : vessel.getBlockState();
        level.setBlock(pos, look, Block.UPDATE_ALL);
    }

    /** 从西到东：釉陶罐好的、开片的、剥釉的，搪瓷罐好的、剥了瓷的。返回各是什么。 */
    public static List<String> jars(ServerLevel level, BlockPos at) {
        int x = 0;
        for (ClayBody body : List.of(SAND, GROG, FLINT)) {
            vessel(level, at.east(x), VesselKind.GLAZED_JAR, Clays.with(new ItemStack(FluidModule.item(VesselKind.GLAZED_JAR)), body), Solution.water(200));
            x += 2;
        }
        double iron = 12, soda = Fusing.glass(GlassRules.GlassType.SODA_LIME);
        for (int left : new int[] {Glazing.THICKNESS, 0}) {
            ItemStack tank = new ItemStack(FluidModule.item(VesselKind.ENAMELLED_TANK));
            tank.set(ClayModule.ENAMEL.get(), new Glazing.Enamel(soda, iron, false, left));
            vessel(level, at.east(x), VesselKind.ENAMELLED_TANK, tank, Solution.water(15000));
            x += 2;
        }
        return List.of("glazed jar, sound", "glazed jar, crazed", "glazed jar, flaked", "enamelled tank, sound", "enamelled tank, chipped");
    }

    /** 物品表：试片、罐子、锭头、锻模和废钢分拣用到的东西，连着各是什么。 */
    public static List<java.util.Map.Entry<ItemStack, String>> pieces() {
        List<java.util.Map.Entry<ItemStack, String>> cells = new ArrayList<>();
        int number = 0;
        for (var glaze : com.trtr.process.LimeRules.Glaze.values()) {
            for (ClayBody body : List.of(SAND, GROG, FLINT)) {
                ItemStack raw = Clays.with(new ItemStack(ClayModule.RAW_TEST_TILE.get()), body);
                raw.set(LimeModule.GLAZE.get(), glaze.key());
                ItemStack tile = KilnRecipes.result(raw, 1510);
                cells.add(java.util.Map.entry(tile, glaze.key() + " " + Glazing.fit(tile).key()));
            }
        }
        for (ClayBody body : List.of(SAND, GROG, new ClayBody(ClayBody.Clay.FIRE, ClayBody.Temper.SAND, 11, ClayBody.Wall.COILED), new ClayBody(ClayBody.Clay.RIVER, ClayBody.Temper.SAND, 60, ClayBody.Wall.COILED))) {
            cells.add(java.util.Map.entry(Clays.with(new ItemStack(ClayModule.TEST_TILE.get()), body), "bare tile " + ++number));
        }
        for (ClayBody body : List.of(SAND, GROG, FLINT)) {
            ItemStack crock = Clays.with(new ItemStack(LimeModule.CROCK.get()), body);
            crock.set(LimeModule.GLAZE.get(), "ash");
            cells.add(java.util.Map.entry(crock, "crock " + Glazing.fit(crock).key()));
            ItemStack jar = Clays.with(new ItemStack(FluidModule.item(VesselKind.GLAZED_JAR)), body);
            cells.add(java.util.Map.entry(jar, "jar " + Glazing.fit(jar).key()));
        }
        cells.add(java.util.Map.entry(steel(0.3), "steel bar"));
        cells.add(java.util.Map.entry(Castings.with(steel(0.3), SteelCasting.head()), "ingot head"));
        cells.add(java.util.Map.entry(new ItemStack(SteelModule.DIE_BLANK.get()), "die blank"));
        cells.add(java.util.Map.entry(die(), "forging die"));
        cells.add(java.util.Map.entry(new ItemStack(SteelModule.HOT_TOPS.get()), "hot tops"));
        cells.add(java.util.Map.entry(Threading.with(new ItemStack(SteelModule.TAPS_AND_DIES.get()), List.of(120)), "taps and dies"));
        cells.add(java.util.Map.entry(Threading.with(new ItemStack(SteelModule.SCREWED_PIPE.get()), List.of(0, 120)), "adapter"));
        cells.add(java.util.Map.entry(new ItemStack(Provisions.TINPLATE.get()), "tinplate"));
        cells.add(java.util.Map.entry(redShortPlate(), "red-short plate"));
        ItemStack fixture = new ItemStack(com.trtr.fit.FitModule.FIXTURE.get());
        fixture.set(com.trtr.fit.FitModule.HOLDS.get(), "trtr:steel_shaft");
        cells.add(java.util.Map.entry(fixture, "fixture"));
        cells.add(java.util.Map.entry(new ItemStack(IronworksModule.STEEL_SPRING.get()), "steel spring"));
        cells.add(java.util.Map.entry(new ItemStack(com.trtr.arms.ArmsModule.RAW_CERAMIC_BUSHING.get()), "green ceramic bushing"));
        cells.add(java.util.Map.entry(new ItemStack(com.trtr.arms.ArmsModule.CERAMIC_BUSHING.get()), "ceramic bushing"));
        return cells;
    }

    /** 掺了铜的钢轧的板：提示里说得出皮底下泛铜红。 */
    private static ItemStack redShortPlate() {
        ItemStack plate = new ItemStack(ForgeModule.IRON_PLATE.get());
        Mixture steel = Steelmaking.pig(10, 0.2, 0, 0.4, 0);
        plate.set(TRTRComponents.COMPOSITION.get(), Composition.of(steel.plus(com.trtr.chem.TRTRSubstances.COPPER, 0.1)));
        return plate;
    }

    /** 提示框那一页：锭头、模、螺纹、泛铜红的板。 */
    public static List<ItemStack> told() {
        return List.of(Castings.with(steel(0.3), SteelCasting.head()), die(), Threading.with(new ItemStack(SteelModule.SCREWED_PIPE.get()), List.of(0, 120)), redShortPlate());
    }

    /** 三台砂轮隔三格一台，从西到东蹭的是熟铁、高碳钢、生铁。 */
    public static final int WHEELS_APART = 3;

    public static void wheels(ServerLevel level, BlockPos at) {
        for (int i = 0; i < samples().size(); i++) wheel(level, at.east(WHEELS_APART * i));
    }

    /** 砂轮上蹭的那几样：软铁的长草黄线，高碳钢的满把星，生铁的短暗红。 */
    public static List<ItemStack> samples() {
        ItemStack pig = new ItemStack(IronworksModule.PIG_IRON_ITEM.get());
        pig.set(TRTRComponents.COMPOSITION.get(), Composition.of(Steelmaking.standardPig(10)));
        return List.of(new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get()), steel(1), pig);
    }

    private static void wheel(ServerLevel level, BlockPos at) {
        level.setBlock(at.below(), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(at, Blocks.GRINDSTONE.defaultBlockState(), Block.UPDATE_ALL);
    }

    private SteelScenes() {}
}
