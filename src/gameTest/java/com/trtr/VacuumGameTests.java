package com.trtr;

import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.LateChemSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.RareMetals;
import com.trtr.chem.Substance;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.circuit.Part;
import com.trtr.component.Compositions;
import com.trtr.electric.ElectricModule;
import com.trtr.fluid.FluidItems;
import com.trtr.lime.LimeModule;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.ElectricSupply;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import com.trtr.synthesis.SynthesisModule;
import com.trtr.synthesis.TubeFurnaceBlockEntity;
import com.trtr.vacuum.ExhaustBenchBlockEntity;
import com.trtr.vacuum.FluoroscopeBlockEntity;
import com.trtr.vacuum.RotaryPumpBlockEntity;
import com.trtr.vacuum.SinteringBottleBlockEntity;
import com.trtr.vacuum.SwagingMachineBlockEntity;
import com.trtr.vacuum.VacuumChemistry;
import com.trtr.vacuum.VacuumModule;
import com.trtr.vacuum.VacuumRules;
import com.trtr.vacuum.ValveBenchBlockEntity;
import com.trtr.vacuum.ValveBuild;
import com.trtr.vacuum.ValveRules;
import com.trtr.vacuum.XRayApparatusBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 电真空（docs/043）：从三氧化钨到亮着的灯，从芯柱到三极管和一张 X 光片。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class VacuumGameTests {
    private static final ElectricSettlement.Result AC = new ElectricSettlement.Result(20_000, 1_000, 0, 0, 1,
            new ElectricSupply(ElectricSupply.LOW_VOLTS, 50), 1, 0, false, 20_000);

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "vacuum-test"));
        player.setGameMode(GameType.SURVIVAL);
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(new BlockPos(4, 1, 7)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    private static void use(GameTestHelper helper, FakePlayer player, BlockPos relative, ItemStack held, boolean sneak) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.setShiftKeyDown(sneak);
        BlockPos pos = helper.absolutePos(relative);
        player.gameMode.useItemOn(player, helper.getLevel(), held, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        player.setShiftKeyDown(false);
        ItemStack left = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        if (!left.isEmpty()) player.getInventory().add(left);
    }

    private static void use(GameTestHelper helper, FakePlayer player, BlockPos relative, ItemStack held) {
        use(helper, player, relative, held, false);
    }

    @SuppressWarnings("unchecked")
    private static <T> T place(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.setBlock(pos, state);
        return (T) helper.getBlockEntity(pos);
    }

    private static <T> T place(GameTestHelper helper, BlockPos pos, Block block) {
        return place(helper, pos, block.defaultBlockState());
    }

    private static ItemStack take(GameTestHelper helper, FakePlayer player, Item item) {
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            if (player.getInventory().getItem(slot).is(item)) return player.getInventory().removeItemNoUpdate(slot);
        }
        helper.fail("The player has no " + item);
        return ItemStack.EMPTY;
    }

    private static ItemStack solid(Substance substance, double mol) {
        return FluidItems.crystals(Mixture.of(Heat.AMBIENT_K, substance, mol));
    }

    private static ItemStack metal(Substance substance, double mol) {
        return ElectricModule.metal(Mixture.of(Heat.AMBIENT_K, substance, mol));
    }

    /** 在工作台上合成一次；返回成品，left 收剩在格子里的东西。 */
    private static ItemStack craft(GameTestHelper helper, java.util.List<ItemStack> left, ItemStack... parts) {
        java.util.List<ItemStack> grid = new java.util.ArrayList<>(java.util.List.of(parts));
        while (grid.size() < 9) grid.add(ItemStack.EMPTY);
        CraftingInput input = CraftingInput.of(3, 3, grid);
        var recipe = helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel());
        helper.assertTrue(recipe.isPresent(), "No recipe for " + java.util.List.of(parts));
        for (ItemStack rest : recipe.get().value().getRemainingItems(input)) if (!rest.isEmpty()) left.add(rest);
        return recipe.get().value().assemble(input, helper.getLevel().registryAccess());
    }

    private static Mixture gas(Substance substance, double mol) {
        return Mixture.of(Heat.AMBIENT_K, substance, mol);
    }

    /** Coolidge 的一条线：掺钍的氧化钨 → 粉 → 压条 → 自己烧结 → 锻拉成丝 → 灯；断了氢气烧成氧化物。 */
    @GameTest(template = "empty")
    public static void tungstenOxideBecomesALampThatOutlastsCarbon(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos fire = new BlockPos(1, 1, 1), tubeAt = new BlockPos(1, 2, 1);
        helper.setBlock(fire, Blocks.CAMPFIRE);
        TubeFurnaceBlockEntity tube = place(helper, tubeAt, SynthesisModule.TUBE_FURNACE.get());
        helper.setBlock(fire, Blocks.BLAST_FURNACE.defaultBlockState().setValue(net.minecraft.world.level.block.AbstractFurnaceBlock.LIT, true));
        use(helper, player, tubeAt, solid(SynthesisSubstances.TUNGSTEN_TRIOXIDE, 5));
        use(helper, player, tubeAt, solid(VacuumChemistry.THORIUM_NITRATE, 0.05));
        for (int i = 0; i < 120; i++) {
            tube.receiveGas(gas(TRTRSubstances.HYDROGEN, 6));
            tube.stepSecond();
        }
        helper.assertTrue(tube.charge().contains(VacuumChemistry.THORIUM_DIOXIDE) && !tube.charge().contains(VacuumChemistry.THORIUM_NITRATE),
                "The nitrate burns to thoria, which hydrogen leaves alone: " + tube.charge());
        use(helper, player, tubeAt, ItemStack.EMPTY);
        java.util.List<ItemStack> left = new java.util.ArrayList<>();
        ItemStack pressed = craft(helper, left, take(helper, player, com.trtr.fluid.FluidModule.CRYSTALS.get()), new ItemStack(VacuumModule.PRESSING_MOLD.get()));
        helper.assertTrue(pressed.is(VacuumModule.PRESSED_BAR.get()) && Compositions.of(pressed).contains(VacuumChemistry.THORIUM_DIOXIDE), "Pressed with its thoria: " + pressed);
        helper.assertTrue(left.stream().anyMatch(stack -> stack.is(VacuumModule.PRESSING_MOLD.get())), "The mould stays");

        BlockPos bottleAt = new BlockPos(3, 2, 1);
        SinteringBottleBlockEntity bottle = place(helper, bottleAt, VacuumModule.SINTERING_BOTTLE.get());
        use(helper, player, bottleAt, pressed.copy());
        helper.assertTrue(bottle.demandWatts() == 0, "No hydrogen, no current");
        bottle.receiveGas(gas(TRTRSubstances.HYDROGEN, 1));
        for (int i = 0; i < 20; i++) bottle.settled(AC, 1, 0);
        helper.assertTrue(Compositions.of(bottle.done()).amountOf(SynthesisSubstances.TUNGSTEN_TRIOXIDE) > 4.9, "The hydrogen ran out: the bar burnt to oxide, " + bottle.done());
        bottle.extractItem(1, false);
        for (int i = 0; i < 30; i++) bottle.settled(AC, 1, 0);
        use(helper, player, bottleAt, pressed.copy());
        for (int i = 0; i < 80; i++) {
            bottle.receiveGas(gas(TRTRSubstances.HYDROGEN, 1));
            bottle.settled(AC, 1, 0);
        }
        helper.assertTrue(bottle.done().is(VacuumModule.SINTERED_BAR.get()), "Sintered by its own current, " + bottle.temperatureK() + " K");

        SwagingMachineBlockEntity swager = place(helper, new BlockPos(5, 2, 1), VacuumModule.SWAGING_MACHINE.get());
        swager.insertItem(new ItemStack(VacuumModule.DIAMOND_DIE.get()), false);
        swager.insertItem(bottle.extractItem(1, false), false);
        helper.assertTrue(swager.demandWatts() == 0, "Cold tungsten is not struck");
        for (int i = 0; i < 70; i++) {
            swager.receiveGas(gas(TRTRSubstances.CARBON_MONOXIDE, 1));
            swager.settled(new com.trtr.network.PowerSettlement.Result(5000, 3000, 3000, 0, 1));
        }
        ItemStack wire = swager.extractItem(64, false);
        helper.assertTrue(wire.is(VacuumModule.FINE_WIRE.get()) && wire.getCount() == SwagingMachineBlockEntity.COILS, "Drawn to wire: " + wire);

        ItemStack platinum = metal(SynthesisSubstances.PLATINUM, 0.2), plate = new ItemStack(ElectricModule.DRAW_PLATE.get());
        ItemStack seal = craft(helper, left, platinum, new ItemStack(Items.COPPER_INGOT), plate);
        ItemStack blank = craft(helper, left, new ItemStack(LimeModule.GLASS_FLASK.get()), wire.copyWithCount(1), seal.copyWithCount(1), seal.copyWithCount(1),
                new ItemStack(ElectricModule.PORCELAIN_INSULATOR.get()));
        helper.assertTrue(blank.is(VacuumModule.TUNGSTEN_LAMP_BLANK.get()), "A lamp to exhaust: " + blank);
        com.trtr.electric.VacuumPumpBlockEntity sprengel = place(helper, new BlockPos(7, 2, 1), ElectricModule.MERCURY_VACUUM_PUMP.get());
        helper.assertTrue(sprengel.insertItem(blank, false) && !sprengel.insertItem(new ItemStack(ElectricModule.AIR_FILLED_LAMP.asItem()), true),
                "The old mercury pump takes tungsten lamps too, one kind at a time");
        for (int i = 0; i < 31; i++) sprengel.settled(new com.trtr.network.PowerSettlement.Result(100, 60, 60, 0, 1));
        ItemStack lamp = sprengel.extractItem(1, false);
        helper.assertTrue(lamp.is(VacuumModule.TUNGSTEN_LAMP.asItem()), "Exhausted: " + lamp);

        // Lit side by side, the carbon lamp is worn out first; a new bulb brings it back.
        BlockPos old = new BlockPos(1, 2, 5), fresh = new BlockPos(3, 2, 5);
        com.trtr.electric.ApplianceBlockEntity carbon = place(helper, old, ElectricModule.INCANDESCENT_LAMP.get());
        com.trtr.vacuum.VacuumLampBlockEntity tungsten = place(helper, fresh, VacuumModule.TUNGSTEN_LAMP.get());
        for (int i = 0; i < 31_000; i++) {
            carbon.settled(AC, 1, 0);
            tungsten.settled(AC, 1, 0);
        }
        helper.assertTrue(carbon.wornOut() && !tungsten.wornOut() && tungsten.demandWatts() < carbon.kind().watts(), "Carbon burns out first, and draws more");
        use(helper, player, old, new ItemStack(ElectricModule.INCANDESCENT_LAMP.asItem()));
        helper.assertTrue(!carbon.wornOut(), "A new bulb is fitted");
        helper.succeed();
    }

    /** 一只管子的部件，按装的次序。 */
    private static ItemStack[] triodeParts(GameTestHelper helper) {
        java.util.List<ItemStack> left = new java.util.ArrayList<>();
        ItemStack coated = craft(helper, left, metal(ElectricSubstances.NICKEL, 10), solid(LateChemSubstances.BARIUM_CARBONATE, 4), new ItemStack(ElectricModule.DRAW_PLATE.get()));
        helper.assertTrue(left.stream().anyMatch(stack -> Compositions.of(stack).amountOf(ElectricSubstances.NICKEL) > 9.8), "What the recipe does not use comes back: " + left);
        ItemStack molybdenum = Compositions.with(VacuumModule.FINE_WIRE.get(), Mixture.of(Heat.AMBIENT_K, RareMetals.MOLYBDENUM, 0.3125));
        return new ItemStack[] {coated.copyWithCount(1), molybdenum, new ItemStack(VacuumModule.NICKEL_ANODE.get())};
    }

    /** 制管台上装一只；getter 为空就不装。返回没抽气的毛坯。 */
    private static ItemStack build(GameTestHelper helper, FakePlayer player, BlockPos at, ItemStack stem, ItemStack[] parts, ItemStack getter) {
        ValveBenchBlockEntity bench = (ValveBenchBlockEntity) helper.getBlockEntity(at);
        bench.receiveGas(gas(TRTRSubstances.HYDROGEN, 5));
        use(helper, player, at, stem.copy());
        for (ItemStack part : parts) use(helper, player, at, part.copy());
        if (!getter.isEmpty()) use(helper, player, at, getter);
        helper.assertTrue(bench.draft() != null && bench.draft().complete(), "All fitted: " + bench.draft());
        use(helper, player, at, new ItemStack(LimeModule.GLASS_FLASK.get()));
        return take(helper, player, VacuumModule.VALVE_BLANK.get());
    }

    /** 排气台走一遍：抽、烤、烧、封、老练。 */
    private static ItemStack exhaust(GameTestHelper helper, FakePlayer player, BlockPos at, ItemStack blank, int bake, int glow) {
        ExhaustBenchBlockEntity bench = (ExhaustBenchBlockEntity) helper.getBlockEntity(at);
        RotaryPumpBlockEntity pump = (RotaryPumpBlockEntity) helper.getBlockEntity(at.east());
        use(helper, player, at, blank);
        for (int seconds : new int[] {15, bake, glow}) {
            use(helper, player, at, ItemStack.EMPTY);
            for (int i = 0; i < seconds; i++) {
                pump.settled(new com.trtr.network.PowerSettlement.Result(500, 400, 400, 0, 1));
                bench.settled(AC, 1, 0);
            }
        }
        use(helper, player, at, ItemStack.EMPTY);
        helper.assertTrue(bench.stage() == ExhaustBenchBlockEntity.Stage.AGE, "Sealed off: " + bench.stage());
        for (int i = 0; i < 12; i++) bench.settled(AC, 1, 0);
        return bench.extractItem(4, false);
    }

    /** 三极管从芯柱做到装得上电路板；偷懒的、封错的成废管，电极收得回来；X 光看得见矿里的钨和居民的断骨。 */
    @GameTest(template = "empty")
    public static void aTriodeIsBuiltExhaustedAndRatedAndMistakesMakeDuds(GameTestHelper helper) {
        FakePlayer player = player(helper);
        BlockPos benchAt = new BlockPos(1, 2, 1), exhaustAt = new BlockPos(3, 2, 1);
        ValveBenchBlockEntity bench = place(helper, benchAt, VacuumModule.VALVE_BENCH.get());
        place(helper, exhaustAt, VacuumModule.EXHAUST_BENCH.get());
        place(helper, exhaustAt.east(), VacuumModule.ROTARY_PUMP.get());
        ItemStack[] parts = triodeParts(helper);
        ItemStack sealWire = new ItemStack(VacuumModule.SEAL_WIRE.get());
        sealWire.set(VacuumModule.SEAL.get(), new com.trtr.vacuum.SealWire("platinum", ValveRules.PLATINUM_EXPANSION));
        bench.receiveGas(gas(TRTRSubstances.HYDROGEN, 5));
        use(helper, player, benchAt, new ItemStack(LimeModule.GLASS_TUBE.get()));
        use(helper, player, benchAt, sealWire);
        use(helper, player, benchAt, ItemStack.EMPTY);
        ItemStack stem = take(helper, player, VacuumModule.VALVE_STEM.get());
        helper.assertTrue(com.trtr.lime.Glassware.unannealed(stem), "A pressed stem wants annealing");
        ItemStack annealed = com.trtr.lime.Glassware.annealed(stem);

        ItemStack barium = new ItemStack(VacuumModule.BARIUM_GETTER.get());
        ItemStack blank = build(helper, player, benchAt, annealed, parts, barium.copy());
        ItemStack triode = exhaust(helper, player, exhaustAt, blank.copy(), 60, 60);
        Part part = Part.of(triode);
        helper.assertTrue(triode.is(VacuumModule.TRIODE.get()) && part != null && part.kind() == Part.Kind.TRIODE, "A good triode is a circuit part: " + triode);
        // At zero grid volts it passes a few milliamperes at 90 V, as valves of the twenties did.
        double milliamps = 1000 * part.a() * Math.pow(90, 1.5);
        helper.assertTrue(milliamps > 1 && milliamps < 10 && part.b() > 5 && part.b() < 12, "Rated from its build: " + part);

        ItemStack hasty = exhaust(helper, player, exhaustAt, blank.copy(), 2, 2);
        helper.assertTrue(hasty.is(VacuumModule.DUD_VALVE.get()) && "glow".equals(hasty.get(VacuumModule.FAULT.get())) && Part.of(hasty) == null, "Not baked: it glows blue and dies, " + hasty);
        ItemStack cracked = exhaust(helper, player, exhaustAt, build(helper, player, benchAt, stem, parts, barium.copy()), 60, 60);
        helper.assertTrue("leak".equals(cracked.get(VacuumModule.FAULT.get())), "A stem that was not annealed cracks: " + cracked);
        player.setItemInHand(InteractionHand.MAIN_HAND, cracked);
        player.setShiftKeyDown(true);
        cracked.use(helper.getLevel(), player, InteractionHand.MAIN_HAND);
        player.setShiftKeyDown(false);
        take(helper, player, VacuumModule.NICKEL_ANODE.get());

        // The X-ray room: the beam goes along the row to the screen.
        BlockPos tubeAt = new BlockPos(1, 2, 5), screenAt = new BlockPos(5, 2, 5);
        XRayApparatusBlockEntity apparatus = place(helper, tubeAt, VacuumModule.XRAY_APPARATUS.get().defaultBlockState()
                .setValue(com.trtr.electric.ElectricBlock.FACING, Direction.EAST));
        FluoroscopeBlockEntity screen = place(helper, screenAt, VacuumModule.FLUOROSCOPE.get().defaultBlockState()
                .setValue(com.trtr.electric.ElectricBlock.FACING, Direction.EAST));
        ItemStack tube = new ItemStack(VacuumModule.XRAY_TUBE.get());
        tube.set(VacuumModule.BUILD.get(), ValveBuild.stem("borosilicate", "tungsten", ValveRules.TUNGSTEN_EXPANSION, true)
                .withCathode(ValveRules.Cathode.TUNGSTEN, 1).withAnode(ValveRules.Anode.TARGET, 1).withGetter(VacuumRules.Getter.NONE));
        use(helper, player, tubeAt, tube);
        use(helper, player, screenAt, Compositions.with(com.trtr.geology.GeologyModule.ORE_CHUNK.get(), com.trtr.process.geo.OreType.SCHEELITE.composition(com.trtr.process.Ores.Grade.values()[0])));
        apparatus.expose();
        apparatus.settled(AC, 1, 0);
        helper.assertTrue(key(screen).equals("message.trtr.xray.black"), "Eighty kilovolts do not get through the lump: " + key(screen));
        use(helper, player, tubeAt, ItemStack.EMPTY, true);
        use(helper, player, tubeAt, ItemStack.EMPTY, true);
        apparatus.settled(AC, 1, 0);
        helper.assertTrue(key(screen).equals("message.trtr.xray.specks"), "At 140 the grains of tungsten show in the rock: " + key(screen));
        SettlerEntity patient = SettlerModule.SETTLER.get().create(helper.getLevel());
        Vec3 stand = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(3, 2, 5)));
        patient.moveTo(stand.x, stand.y, stand.z);
        patient.setNoAi(true);
        helper.getLevel().addFreshEntity(patient);
        patient.setOffWorkDays(4);
        apparatus.settled(AC, 1, 0);
        apparatus.settled(AC, 1, 0);
        helper.assertTrue(patient.offWorkDays() == 2 && key(screen).equals("message.trtr.xray.bone_set"), "The break is seen and set, once: " + patient.offWorkDays() + " " + key(screen));
        patient.discard();
        helper.succeed();
    }

    /** 灯管匠照主人留下的样子装一只，再到排气台上看着真空计把它抽好，交进仓库。 */
    @GameTest(template = "empty")
    public static void theValveMakerCopiesThePatternAndExhaustsByTheGauge(GameTestHelper helper) {
        SettlerGameTests.floor(helper, Blocks.STONE);
        FakePlayer owner = SettlerGameTests.player(helper, "valve-owner");
        var settlement = SettlerGameTests.settlement(helper, owner);
        BlockPos benchAt = SettlerGameTests.CENTER, exhaustAt = benchAt.south(2);
        ValveBenchBlockEntity bench = place(helper, benchAt, VacuumModule.VALVE_BENCH.get());
        ExhaustBenchBlockEntity exhaust = place(helper, exhaustAt, VacuumModule.EXHAUST_BENCH.get());
        RotaryPumpBlockEntity pump = place(helper, exhaustAt.east(), VacuumModule.ROTARY_PUMP.get());
        SettlerEntity maker = SettlerGameTests.settler(helper, settlement);
        SettlerGameTests.civ(helper, 8);
        helper.assertTrue(SettlerGameTests.assign(helper, owner, maker, benchAt) != null, "Nobody has made a valve here yet");

        // The owner's own triode, its grid wound one step wider than the bench sets it.
        ItemStack stem = new ItemStack(VacuumModule.VALVE_STEM.get());
        stem.set(VacuumModule.BUILD.get(), ValveBuild.stem("soda_lime", "platinum", ValveRules.PLATINUM_EXPANSION, true));
        ItemStack[] parts = triodeParts(helper);
        ItemStack getter = new ItemStack(VacuumModule.MAGNESIUM_GETTER.get()), bulb = new ItemStack(LimeModule.GLASS_FLASK.get());
        bench.receiveGas(gas(TRTRSubstances.HYDROGEN, 5));
        for (ItemStack part : new ItemStack[] {stem, parts[0], parts[1]}) use(helper, owner, benchAt, part.copy());
        use(helper, owner, benchAt, ItemStack.EMPTY, true);
        for (ItemStack part : new ItemStack[] {parts[2], getter, bulb}) use(helper, owner, benchAt, part.copy());
        ItemStack sample = take(helper, owner, VacuumModule.VALVE_BLANK.get());
        ItemStack triode = new ItemStack(VacuumModule.TRIODE.get());
        triode.set(VacuumModule.BUILD.get(), sample.get(VacuumModule.BUILD.get()));
        owner.getInventory().add(triode);
        com.trtr.settler.Mastery.scan(helper.getLevel(), owner);
        helper.assertTrue(SettlerGameTests.assign(helper, owner, maker, benchAt) == null, "Now he may learn it");
        SettlerGameTests.stock(helper, stem.copy(), parts[0].copy(), parts[1].copy(), parts[2].copy(), getter.copy(), bulb.copy());
        SettlerGameTests.work(helper, maker);
        helper.assertTrue(SettlerGameTests.stored(helper, stack -> ItemStack.isSameItemSameComponents(stack, sample)) == 1,
                "His valve is the owner's to the last turn of the grid: " + bench.draft() + ", " + com.trtr.settler.Profession.reported(maker));

        helper.assertTrue(SettlerGameTests.assign(helper, owner, maker, exhaustAt) == null, "To the pump");
        SettlerGameTests.work(helper, maker);
        helper.assertTrue(exhaust.stage() == ExhaustBenchBlockEntity.Stage.IDLE && !exhaust.load().isEmpty(), "Without a gauge he will not start");
        helper.setBlock(exhaustAt.west(), VacuumModule.MCLEOD_GAUGE.get());
        for (int second = 0; second < 400 && SettlerGameTests.stored(helper, VacuumModule.TRIODE.get()) == 0; second++) {
            SettlerGameTests.work(helper, maker);
            pump.settled(new com.trtr.network.PowerSettlement.Result(500, 400, 400, 0, 1));
            exhaust.settled(AC, 1, 0);
        }
        helper.assertTrue(SettlerGameTests.stored(helper, stack -> stack.is(VacuumModule.TRIODE.get()) && Part.of(stack) != null) == 1,
                "A good triode in the store: " + exhaust.stage() + ", " + exhaust.gas().pa + " Pa, " + exhaust.done());
        SettlerGameTests.finish(helper, settlement);
    }

    private static String key(FluoroscopeBlockEntity screen) {
        return screen.lastImage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents text ? text.getKey() : "";
    }
}
