package com.trtr;

import net.minecraft.server.level.ServerPlayer;
import com.trtr.scene.ScenePayloads;
import com.trtr.scene.RectifyState;
import com.trtr.scene.RectifyMenu;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.LateChemSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.circuit.Part;
import com.trtr.electric.ElectricModule;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.process.RetortRules;
import com.trtr.process.Roasting;
import com.trtr.process.geo.OreType;
import com.trtr.semiconductor.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.Map;

/** 半导体的两条整线：锗从锌矿到合金管，硅从冶金硅到平面管、整流管、太阳电池和芯片。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class SemiconductorGameTests {
    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> T place(GameTestHelper helper, BlockPos pos, Block block) {
        helper.setBlock(pos, Blocks.AIR); // a second machine in the same place starts empty
        helper.setBlock(pos, block);
        return (T) helper.getLevel().getBlockEntity(helper.absolutePos(pos));
    }

    private static void run(LabBlockEntity device, int seconds) {
        for (int i = 0; i < seconds; i++) {
            device.supply(1);
            device.stepSecond();
        }
    }

    private static ItemStack take(LabBlockEntity device) {
        return device.extractItem(64, false);
    }

    private static void put(GameTestHelper helper, LabBlockEntity device, ItemStack stack) {
        for (int i = 0; i < stack.getCount(); i++) helper.assertTrue(device.insertItem(stack.copyWithCount(1), false), device.getBlockState().getBlock() + " takes " + stack);
    }

    /** 四氯化物过一遍柱，全装进瓶子。 */
    private static ItemStack distil(GameTestHelper helper, BlockPos pos, Mixture crude, int seconds) {
        RectifyingColumnBlockEntity column = place(helper, pos, SemiconductorModule.RECTIFYING_COLUMN.get());
        for (int i = 1; i <= 3; i++) helper.setBlock(pos.above(i), SemiconductorModule.COLUMN_SECTION.get());
        helper.assertTrue(column.fill(Solution.of(100, crude, Mixture.empty(Heat.AMBIENT_K), Heat.AMBIENT_K)) == 0, "Wet chloride is refused");
        helper.assertTrue(column.fill(Oils.of(crude)) > 0, "Dry chloride goes in");
        put(helper, column, new ItemStack(SemiconductorModule.REAGENT_BOTTLE.get(), 8));
        // What its screen says beforehand: a step of reflux tried is not yet a step taken, and the bottle comes out as clean and as soon as it was said to.
        ServerPlayer player = TestPlayers.survivor(helper, "column-" + seconds);
        player.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(helper.absolutePos(pos.north(2))));
        column.useEmpty(player);
        helper.assertTrue(player.containerMenu instanceof RectifyMenu, "An empty hand opens the column");
        RectifyMenu menu = (RectifyMenu) player.containerMenu;
        menu.act(player, new ScenePayloads.Act(menu.containerId, RectifyMenu.REFLUX, 0, false, 1, new byte[0]));
        RectifyState less = RectifyState.read(menu.column().write());
        menu.act(player, new ScenePayloads.Act(menu.containerId, RectifyMenu.REFLUX, 0, false, 2, new byte[0]));
        RectifyState state = RectifyState.read(menu.column().write());
        helper.assertTrue(less.reflux() == 1 && state.reflux() == 2 && state.secondsPerBottle(1) < state.secondsPerBottle(2) && RectifyState.worst(less.made(1, 1)) > RectifyState.worst(state.made(1, 2)), "More reflux, cleaner and slower");
        int warm = 0, first = 0;
        for (; warm < seconds && column.receiving() <= 0; warm++) run(column, 1);
        helper.assertTrue(RectifyState.of(column).kelvin() > state.topK() - 1 && RectifyState.of(column).topK() <= RectifyState.of(column).kelvin(), "The pot is hotter than the top");
        for (; warm + first < seconds && column.filled().isEmpty(); first++) run(column, 1);
        helper.assertTrue(Math.abs(first - state.secondsPerBottle(2)) <= 3, "A bottle in the time it was said to take: " + first + ", " + state.secondsPerBottle(2));
        Trace made = column.filled().getFirst().get(SemiconductorModule.TRACE.get());
        helper.assertTrue(made != null && Math.abs(RectifyState.worst(made) / RectifyState.worst(state.made(3, 2)) - 1) < 1e-6, "and as clean: " + made);
        player.closeContainer();
        player.discard();
        run(column, Math.max(0, seconds - warm - first));
        return take(column);
    }

    /** 拉一根：照着弯月面拧旋钮，和拉晶工一样。 */
    private static ItemStack pull(GameTestHelper helper, CrystalPullerBlockEntity puller) {
        for (int second = 0; second < 1200 && puller.product().isEmpty(); second++) {
            run(puller, 1);
            CrystalPull pull = puller.pull();
            if (pull == null) continue;
            boolean neck = pull.cells() == 0 && pull.dislocations() > 0;
            double speed = neck ? 2 : 1;
            double heat = neck ? 5 : 3.5 - 8 * pull.progress() + 4 * (pull.diameter() - 1);
            puller.trimSpeed(Math.max(-0.25, Math.min(0.25, speed - puller.speed())));
            puller.trimHeat(Math.max(-1, Math.min(1, heat - puller.heat())));
        }
        ItemStack crystal = take(puller);
        Crystal grown = Samples.crystal(crystal);
        helper.assertTrue(grown != null && grown.single() && grown.dislocations() == 0, "A single crystal without dislocations: " + grown);
        return crystal;
    }

    private static ItemStack slice(GameTestHelper helper, BlockPos pos, ItemStack crystal) {
        WaferSawBlockEntity saw = place(helper, pos, SemiconductorModule.WAFER_SAW.get());
        helper.assertTrue(saw.insertItem(crystal, false), "The crystal goes in the saw");
        helper.assertTrue(saw.insertItem(FluidItems.crystals(Mixture.of(Heat.AMBIENT_K, LateChemSubstances.SILICON_CARBIDE, 2)), false), "Grit");
        for (int i = 0; i < 200; i++) saw.saw(1);
        return saw.extractItem(4, false);
    }

    /** 片子在槽里过一遍。 */
    private static ItemStack bath(GameTestHelper helper, BlockPos pos, ItemStack wafers, Solution liquor) {
        EtchingSinkBlockEntity sink = place(helper, pos, SemiconductorModule.ETCHING_SINK.get());
        sink.fill(liquor);
        put(helper, sink, wafers);
        run(sink, 6);
        ItemStack out = take(sink);
        helper.assertTrue(out.getCount() == wafers.getCount(), "All come back from the bath: " + out);
        return out;
    }

    private static Solution polish() {
        return Solution.of(800, SynthesisSubstances.HYDROFLUORIC_ACID, 6).plusSolute(FluidSubstances.NITRIC_ACID, 3);
    }

    private static ItemStack bench(GameTestHelper helper, CleanBenchBlockEntity bench, ItemStack... parts) {
        for (ItemStack part : parts) put(helper, bench, part);
        run(bench, 4);
        ItemStack made = take(bench);
        helper.assertTrue(!made.isEmpty(), "The bench makes something of " + java.util.Arrays.toString(parts) + ": " + bench.trouble());
        return made;
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void germaniumFromZincWorksDustToAlloyTransistors(GameTestHelper helper) {
        // The ore's germanium goes through the roast and the zinc retort, half up the flue and half in the residue.
        Mixture ore = OreType.SPHALERITE.composition(com.trtr.process.Ores.Grade.MEDIUM);
        Mixture calcine = Roasting.hearth(ore).calcine().plus(TRTRSubstances.CARBON, 10);
        RetortRules.Result retort = RetortRules.step(calcine, 1250);
        double inDust = retort.lost().amountOf(SemiconductorSubstances.GERMANIUM_DIOXIDE);
        double inSlag = retort.residue().amountOf(SemiconductorSubstances.GERMANIUM_DIOXIDE);
        helper.assertTrue(inDust > 0.009 && Math.abs(inDust + inSlag - 0.02) < 1e-9, "Germanium: " + inDust + " in the dust, " + inSlag + " in the residue");

        // The short way: a glass retort with strong acid, run into cold water, gives the crude oxide.
        BlockPos still = new BlockPos(1, 2, 1);
        helper.setBlock(still.below(), Blocks.CAMPFIRE);
        VesselBlockEntity pot = place(helper, still, FluidModule.block(VesselKind.RETORT));
        helper.setBlock(still.east(), FluidModule.CONDENSER.get());
        VesselBlockEntity receiver = place(helper, still.east().below(), FluidModule.block(VesselKind.STONEWARE_VAT));
        receiver.fill(Solution.water(500));
        Mixture dirt = Mixture.of(Heat.AMBIENT_K, SemiconductorSubstances.GERMANIUM_DIOXIDE, 1.5).plus(SemiconductorSubstances.INDIUM_OXIDE, 0.2).plus(TRTRSubstances.SILICA, 2);
        pot.addSolids(dirt);
        pot.fill(Solution.of(800, FluidSubstances.HYDROCHLORIC_ACID, 10));
        for (int i = 0; i < 60 && pot.solution().waterMb() > 700; i++) {
            pot.stepSecond();
            receiver.stepSecond();
        }
        double oxide = receiver.solution().suspended().plusAll(receiver.sediment()).amountOf(SemiconductorSubstances.GERMANIUM_DIOXIDE);
        helper.assertTrue(oxide > 0.9 && pot.solution().solutes().amountOf(SemiconductorSubstances.INDIUM_CHLORIDE) > 0.35, "Crude oxide " + oxide + ", indium left in the pot: " + pot.solution() + pot.sediment().asMap() + receiver.solution());

        // The clean way: dry hydrogen chloride in the bed, and the column.
        ChlorinationBedBlockEntity bed = place(helper, new BlockPos(3, 1, 1), SemiconductorModule.CHLORINATION_BED.get());
        put(helper, bed, FluidItems.crystals(dirt.plus(com.trtr.chem.LeadSilverSubstances.ZINC_OXIDE, 1)));
        for (int i = 0; i < 60; i++) {
            bed.receiveGas(Mixture.of(Heat.AMBIENT_K, FluidSubstances.HYDROCHLORIC_ACID, 2));
            run(bed, 1);
        }
        Mixture chloride = bed.product();
        helper.assertTrue(Math.abs(chloride.amountOf(SemiconductorSubstances.GERMANIUM_TETRACHLORIDE) - 1.5) < 1e-6, "All the germanium: " + chloride.asMap());
        helper.assertTrue(com.trtr.component.Compositions.of(take(bed)).amountOf(SemiconductorSubstances.INDIUM_OXIDE) > 0.19, "The indium is in the ash");
        ItemStack bottles = distil(helper, new BlockPos(3, 1, 1), chloride, 400);
        helper.assertTrue(bottles.is(SemiconductorModule.GERMANIUM_TETRACHLORIDE_BOTTLE.get()) && bottles.getCount() == 2, "Two bottles: " + bottles);
        EtchingSinkBlockEntity sink = place(helper, new BlockPos(5, 1, 1), SemiconductorModule.ETCHING_SINK.get());
        sink.fill(Solution.water(900));
        put(helper, sink, bottles);
        run(sink, 12);
        helper.assertTrue(Math.abs(sink.tank().solutes().amountOf(FluidSubstances.HYDROCHLORIC_ACID) - 4) < 1e-6, "Four moles of acid left in the water");
        ItemStack powder = take(sink);
        helper.assertTrue(powder.is(SemiconductorModule.PURE_GERMANIUM_DIOXIDE.get()) && powder.getCount() == 2, "Pure oxide: " + powder);

        DiffusionFurnaceBlockEntity furnace = place(helper, new BlockPos(1, 1, 4), SemiconductorModule.DIFFUSION_FURNACE.get());
        put(helper, furnace, powder);
        furnace.setSetpoint(950);
        for (int i = 0; i < 200; i++) {
            furnace.receiveGas(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.HYDROGEN, 1));
            run(furnace, 1);
        }
        furnace.setSetpoint(1250);
        run(furnace, 120);
        ItemStack bar = take(furnace);
        helper.assertTrue(bar.is(SemiconductorModule.GERMANIUM_BAR.get()) && Samples.crystal(bar).length() == Crystal.LENGTH, "A whole bar: " + bar);

        ZoneRefinerBlockEntity refiner = place(helper, new BlockPos(3, 1, 4), SemiconductorModule.ZONE_REFINER.get());
        put(helper, refiner, bar);
        refiner.setProgram(0, 3);
        run(refiner, 1200);
        helper.assertTrue(refiner.done(), "Ten passes: " + refiner.passes());
        ItemStack refined = take(refiner);
        helper.assertTrue(Math.abs(Samples.crystal(refined).cells().get(4).net()) < 1e14, "Clean enough to conduct by itself: " + Samples.crystal(refined).cells().get(4));

        CrystalPullerBlockEntity puller = place(helper, new BlockPos(5, 1, 4), SemiconductorModule.CRYSTAL_PULLER.get());
        put(helper, puller, SemiconductorModule.stack(Samples.crystal(refined).part(0, 12)));
        put(helper, puller, SemiconductorModule.pellets(Dopant.ARSENIC, 1));
        put(helper, puller, SemiconductorModule.seed(Semiconductor.GERMANIUM, 1e5, 1));
        ItemStack crystal = pull(helper, puller);

        ItemStack wafers = bath(helper, new BlockPos(1, 1, 6), slice(helper, new BlockPos(6, 1, 6), crystal), polish());
        CleanBenchBlockEntity bench = place(helper, new BlockPos(3, 1, 6), SemiconductorModule.CLEAN_BENCH.get());
        ItemStack points = bench(helper, bench, wafers.copyWithCount(1), new ItemStack(SemiconductorModule.CAT_WHISKER.get(), 16), new ItemStack(SemiconductorModule.TRANSISTOR_HEADER.get(), 8));
        helper.assertTrue(points.is(SemiconductorModule.POINT_CONTACT_TRANSISTOR.get()) && points.getCount() == 8, "Point contacts: " + points);
        ItemStack beaded = bench(helper, bench, wafers.copyWithCount(1), FluidItems.crystals(Mixture.of(Heat.AMBIENT_K, SemiconductorSubstances.INDIUM, 0.05)));
        ItemStack alloyed = fire(helper, furnace, beaded, 825, 100, Planar.Ambient.INERT, ItemStack.EMPTY);
        ItemStack transistors = bench(helper, bench, alloyed, new ItemStack(SemiconductorModule.CAT_WHISKER.get(), 16), new ItemStack(SemiconductorModule.TRANSISTOR_HEADER.get(), 8));
        Part part = Part.of(transistors);
        helper.assertTrue(transistors.is(SemiconductorModule.ALLOY_TRANSISTOR.get()) && part.kind() == Part.Kind.TRANSISTOR && part.a() < -30 && part.b() > 1e-8 && part.b() < 1e-4,
                "An audio transistor: " + part);
        helper.succeed();
    }

    /** 氧化、涂胶、曝光、开窗：一块版走一遍。 */
    private static ItemStack print(GameTestHelper helper, CleanBenchBlockEntity bench, MaskAlignerBlockEntity aligner, ItemStack wafer) {
        ItemStack coated = bench(helper, bench, wafer, new ItemStack(SemiconductorModule.PHOTORESIST.get()));
        put(helper, aligner, coated);
        run(aligner, 4);
        return bath(helper, new BlockPos(1, 1, 6), take(aligner), Solution.of(800, SynthesisSubstances.HYDROFLUORIC_ACID, 4));
    }

    private static ItemStack fire(GameTestHelper helper, DiffusionFurnaceBlockEntity furnace, ItemStack wafers, double kelvin, int seconds, Planar.Ambient valve, ItemStack source) {
        furnace.setSetpoint(kelvin);
        for (int i = 0; i < 600 && Math.abs(furnace.temperatureK() - kelvin) > 3; i++) run(furnace, 1);
        furnace.setValve(valve);
        furnace.fill(Solution.water(1000));
        put(helper, furnace, wafers);
        if (!source.isEmpty()) put(helper, furnace, source);
        run(furnace, seconds);
        furnace.setValve(Planar.Ambient.INERT);
        return furnace.takeWafers();
    }

    @GameTest(template = "empty", timeoutTicks = 200)
    public static void siliconFromTheArcFurnaceToTheChip(GameTestHelper helper) {
        ChlorinationBedBlockEntity bed = place(helper, new BlockPos(1, 1, 1), SemiconductorModule.CHLORINATION_BED.get());
        put(helper, bed, ElectricModule.metal(Mixture.of(Heat.AMBIENT_K, SemiconductorSubstances.SILICON, 40)));
        for (int i = 0; i < 300; i++) {
            bed.receiveGas(Mixture.of(Heat.AMBIENT_K, FluidSubstances.HYDROCHLORIC_ACID, 4));
            run(bed, 1);
        }
        Mixture made = bed.product();
        double silane = made.amountOf(SemiconductorSubstances.TRICHLOROSILANE);
        helper.assertTrue(silane > 20 && silane > 5 * made.amountOf(SemiconductorSubstances.SILICON_TETRACHLORIDE), "Mostly trichlorosilane: " + made.asMap());
        helper.assertTrue(Math.abs(bed.silicon() + made.totalMoles() - 40) < 1e-6, "No silicon lost");

        ItemStack bottles = distil(helper, new BlockPos(3, 1, 1), Mixture.of(Heat.AMBIENT_K, SemiconductorSubstances.TRICHLOROSILANE, 20), 1200);
        helper.assertTrue(bottles.is(SemiconductorModule.TRICHLOROSILANE_BOTTLE.get()) && bottles.getCount() == 3, "Three bottles: " + bottles);
        SiemensReactorBlockEntity reactor = place(helper, new BlockPos(5, 1, 1), SemiconductorModule.SIEMENS_REACTOR.get());
        put(helper, reactor, bottles);
        for (int i = 0; i < 700; i++) {
            reactor.receiveGas(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.HYDROGEN, 1));
            run(reactor, 1);
        }
        ItemStack rod = ItemStack.EMPTY;
        for (ItemStack out = take(reactor); !out.isEmpty(); out = take(reactor)) if (out.is(SemiconductorModule.SILICON_ROD.get())) rod = out;
        helper.assertTrue(!rod.isEmpty() && Semiconductor.SILICON.resistivity(Samples.crystal(rod).mean()) > 300, "A rod of hundreds of ohm centimetres: " + rod);

        CrystalPullerBlockEntity puller = place(helper, new BlockPos(1, 1, 4), SemiconductorModule.CRYSTAL_PULLER.get());
        put(helper, puller, rod);
        put(helper, puller, new ItemStack(SemiconductorModule.QUARTZ_CRUCIBLE.get()));
        put(helper, puller, SemiconductorModule.pellets(Dopant.PHOSPHORUS, 1));
        put(helper, puller, SemiconductorModule.seed(Semiconductor.SILICON, 1e4, 1));
        ItemStack wafers = bath(helper, new BlockPos(1, 1, 6), slice(helper, new BlockPos(6, 1, 6), pull(helper, puller)), polish());
        helper.assertTrue(Samples.wafer(wafers).surface().damage() == 0 && Samples.wafer(wafers).body().net() > 1e15, "Polished n-type wafers");

        DiffusionFurnaceBlockEntity furnace = place(helper, new BlockPos(3, 1, 4), SemiconductorModule.DIFFUSION_FURNACE.get());
        CleanBenchBlockEntity bench = place(helper, new BlockPos(3, 1, 6), SemiconductorModule.CLEAN_BENCH.get());
        MaskAlignerBlockEntity aligner = place(helper, new BlockPos(5, 1, 4), SemiconductorModule.MASK_ALIGNER.get());

        // A rectifier first: one deep diffusion, no masks.
        ItemStack deep = fire(helper, furnace, wafers.split(1), 1450, 100, Planar.Ambient.INERT, SemiconductorModule.pellets(Dopant.BORON, 2));
        ItemStack diodes = bench(helper, bench, deep, new ItemStack(Items.COPPER_INGOT));
        helper.assertTrue(diodes.is(SemiconductorModule.POWER_DIODE.get()) && diodes.getOrDefault(SemiconductorModule.REVERSE_VOLTS.get(), 0.0) > 100, "Power diodes: " + diodes);

        // Then the planar transistor: three masks, two diffusions, the emitter shallower than the base. Half the wafers carry a circuit.
        for (boolean chip : new boolean[] {false, true}) {
            ItemStack mask = new ItemStack(SemiconductorModule.PHOTOMASK.get());
            ChipDesign design = new ChipDesign("flip-flop", Map.of(Part.Kind.TRANSISTOR, 2, Part.Kind.RESISTOR, 4), 20_000, 0, new CompoundTag());
            helper.assertTrue(design.refusal() == null, "Two transistors and four resistors fit on a chip");
            if (chip) mask.set(SemiconductorModule.DESIGN.get(), design);
            MaskAlignerBlockEntity printer = chip ? place(helper, new BlockPos(5, 1, 6), SemiconductorModule.MASK_ALIGNER.get()) : aligner;
            put(helper, printer, mask);
            ItemStack none = ItemStack.EMPTY;
            ItemStack w = fire(helper, furnace, wafers.split(1), 1400, 25, Planar.Ambient.STEAM, none);
            w = print(helper, bench, printer, w);
            w = fire(helper, furnace, w, 1250, 20, Planar.Ambient.INERT, SemiconductorModule.pellets(Dopant.BORON, 1));
            w = fire(helper, furnace, w, 1300, 50, Planar.Ambient.STEAM, none);
            w = print(helper, bench, printer, w);
            w = fire(helper, furnace, w, 1325, 20, Planar.Ambient.INERT, SemiconductorModule.pellets(Dopant.PHOSPHORUS, 1));
            w = fire(helper, furnace, w, 1300, 40, Planar.Ambient.STEAM, none);
            w = print(helper, bench, printer, w);
            w = bench(helper, bench, w, ElectricModule.metal(Mixture.of(Heat.AMBIENT_K, ElectricSubstances.ALUMINUM, 0.05)));
            helper.assertTrue(Samples.wafer(w).work().flaw().isEmpty(), "Nothing went wrong: " + Samples.wafer(w));
            ItemStack devices = bench(helper, bench, w, new ItemStack(SemiconductorModule.TRANSISTOR_HEADER.get(), 64));
            Part part = chip ? devices.get(Chip.CHIP.get()).transistor() : Part.of(devices);
            helper.assertTrue(part.a() > 20 && part.b() > 1e-17 && part.b() < 1e-12, "NPN silicon: " + part);
            helper.assertTrue(devices.is(chip ? SemiconductorModule.INTEGRATED_CIRCUIT.get() : SemiconductorModule.PLANAR_TRANSISTOR.get()), "The right thing: " + devices);
        }
        helper.succeed();
    }

    /** 拉晶工从仓库取齐料，自己拉出一根没有位错的单晶，量过交回，还切了籽晶。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void crystalGrowerPullsACrystalFromTheStore(GameTestHelper helper) {
        SettlerGameTests.floor(helper, Blocks.STONE);
        var owner = SettlerGameTests.player(helper, "crystal-owner");
        var settlement = SettlerGameTests.settlement(helper, owner);
        SettlerGameTests.civ(helper, 10);
        CrystalPullerBlockEntity puller = place(helper, SettlerGameTests.CENTER, SemiconductorModule.CRYSTAL_PULLER.get());
        var grower = SettlerGameTests.settler(helper, settlement);
        helper.assertTrue(SettlerGameTests.assign(helper, owner, grower, SettlerGameTests.CENTER) != null, "The owner has never pulled a crystal: no growers");
        com.trtr.settler.Mastery.grant(helper.getLevel(), owner.getUUID(), "crystal_grower");
        helper.assertTrue(SettlerGameTests.assign(helper, owner, grower, SettlerGameTests.CENTER) == null, "Now he can train one");
        Trace pure = Trace.of(Dopant.BORON, 1e12, Dopant.PHOSPHORUS, 3e12);
        SettlerGameTests.stock(helper, SemiconductorModule.stack(Crystal.even(Semiconductor.SILICON, pure, Crystal.LENGTH)),
                new ItemStack(SemiconductorModule.QUARTZ_CRUCIBLE.get()), SemiconductorModule.pellets(Dopant.PHOSPHORUS, 4),
                SemiconductorModule.seed(Semiconductor.SILICON, 1e4, 1), new ItemStack(SemiconductorModule.WIRE_SAW.get()));
        for (int second = 0; second < 900 && SettlerGameTests.stored(helper, SemiconductorModule.SILICON_CRYSTAL.get()) == 0; second++) {
            for (int step = 0; step < 12 && puller.pull() == null && grower.workStep(); step++) { }
            if (puller.pull() != null && second % 2 == 0) grower.workStep();
            run(puller, 1);
        }
        ItemStack crystal = ItemStack.EMPTY;
        var chest = SettlerGameTests.chest(helper);
        for (int slot = 0; slot < chest.getContainerSize(); slot++) if (chest.getItem(slot).is(SemiconductorModule.SILICON_CRYSTAL.get())) crystal = chest.getItem(slot);
        Crystal grown = Samples.crystal(crystal);
        helper.assertTrue(grown != null && grown.tested() && grown.single() && grown.dislocations() < 1e4 && grown.length() >= 10,
                "A measured single crystal in the store: " + grown + ", puller " + puller.status().getString());
        double head = grown.cells().getFirst().net();
        helper.assertTrue(head > 1e15 && head < 1e16, "Doped to what transistors want: " + head);
        SettlerGameTests.finish(helper, settlement);
    }
}
