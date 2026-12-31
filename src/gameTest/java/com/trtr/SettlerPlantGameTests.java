package com.trtr;

import static com.trtr.SettlerGameTests.CENTER;
import static com.trtr.SettlerGameTests.assign;
import static com.trtr.SettlerGameTests.civ;
import static com.trtr.SettlerGameTests.click;
import static com.trtr.SettlerGameTests.finish;
import static com.trtr.SettlerGameTests.floor;
import static com.trtr.SettlerGameTests.player;
import static com.trtr.SettlerGameTests.settlement;
import static com.trtr.SettlerGameTests.settler;
import static com.trtr.SettlerGameTests.stock;
import static com.trtr.SettlerGameTests.stored;
import static com.trtr.SettlerGameTests.work;

import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.chemworks.ChemWorksModule;
import com.trtr.chemworks.SulfurBurnerBlockEntity;
import com.trtr.component.Compositions;
import com.trtr.electric.BatteryBlockEntity;
import com.trtr.electric.CellBlockEntity;
import com.trtr.electric.ElectricEndpoint;
import com.trtr.electric.ElectricModule;
import com.trtr.electric.ElectricNetwork;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.leadsilver.LeadSilverModule;
import com.trtr.process.ChargeSheetRules;
import com.trtr.process.Electrolysis;
import com.trtr.fluid.VesselKind;
import com.trtr.settler.ChargeSheet;
import com.trtr.settler.ChargeSheets;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import com.trtr.synthesis.SynthesisModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 移民模块里守着化工和电气设备的两个职业（docs/021 职业表）：化工照"设备通用"的配料单重放，电工看电解槽。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class SettlerPlantGameTests {
    private static Mixture mix(Object... parts) {
        Mixture mixture = Mixture.empty(Heat.AMBIENT_K);
        for (int i = 0; i < parts.length; i += 2) {
            mixture = mixture.plus((Substance) parts[i], ((Number) parts[i + 1]).doubleValue());
        }
        return mixture;
    }

    @GameTest(template = "empty")
    public static void chargeSheetsRecordAnyDeviceAndTheChemistReplaysThem(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "chemist-owner");
        Settlement settlement = settlement(helper, owner);
        civ(helper, 7);
        BlockPos burnerPos = CENTER;
        BlockPos abs = helper.absolutePos(burnerPos);
        helper.setBlock(burnerPos, ChemWorksModule.SULFUR_BURNER.get());
        SulfurBurnerBlockEntity burner = (SulfurBurnerBlockEntity) helper.getBlockEntity(burnerPos);

        // ---- the owner works one batch with a sheet recording: sulfur, charcoal, a light
        ItemStack sheet = new ItemStack(SettlerModule.CHARGE_SHEET.get());
        click(helper, owner, burnerPos, sheet, Direction.UP);
        helper.assertTrue(ChargeSheets.recording(level, abs), "A charge sheet records on a sulfur burner too");
        click(helper, owner, burnerPos, new ItemStack(Items.COPPER_INGOT), Direction.UP); // not burnable: leaves no trace
        ItemStack sulfur = new ItemStack(LeadSilverModule.SULFUR.get(), 3);
        click(helper, owner, burnerPos, sulfur, Direction.UP);
        click(helper, owner, burnerPos, sulfur, Direction.UP);
        int sulfurUsed = 3 - sulfur.getCount();
        ItemStack charcoal = new ItemStack(Items.CHARCOAL, 2);
        click(helper, owner, burnerPos, charcoal, Direction.UP);
        click(helper, owner, burnerPos, charcoal, Direction.UP);
        int charcoalUsed = 2 - charcoal.getCount();
        for (int second = 0; second < 3; second++) {
            burner.stepSecond();
            ChargeSheets.furnaceSecond(level, abs);
        }
        click(helper, owner, burnerPos, new ItemStack(Items.TORCH), Direction.UP);
        helper.assertTrue(burner.isLit() && sulfurUsed > 0 && charcoalUsed > 0, "The burner is charged and lit");
        double charged = burner.charge().totalMoles();
        int fuel = burner.fuelCount();
        for (int second = 0; second < 10; second++) {
            burner.stepSecond();
            ChargeSheets.furnaceSecond(level, abs);
        }
        click(helper, owner, burnerPos, sheet, Direction.UP);
        ChargeSheet written = sheet.get(SettlerModule.SHEET.get());
        helper.assertTrue(written != null && written.generic() && written.device().equals("trtr:sulfur_burner"),
                "The sheet names the device it was recorded on");
        helper.assertTrue(written.seconds() == 13 && written.ops().stream().allMatch(op -> op.kind() == ChargeSheetRules.Kind.CLICK),
                "Thirteen seconds of plain clicks: " + written.ops());
        var needs = ChargeSheetRules.requirements(written.ops());
        helper.assertTrue(needs.size() == 3 && needs.get("trtr:sulfur") == sulfurUsed && needs.get("minecraft:charcoal") == charcoalUsed
                && needs.get("minecraft:torch") == 1, "What it used up, and one torch to hold: " + needs);
        helper.assertTrue(written.ops().get(written.ops().size() - 1).second() == 3 && written.ops().get(written.ops().size() - 1).used() == 0,
                "The torch was put to it in the third second and is not used up");
        for (int second = 0; second < 900 && (burner.isLit() || !burner.charge().isEmpty()); second++) burner.stepSecond();
        helper.assertTrue(!burner.isLit() && burner.charge().isEmpty(), "The batch burns out");

        // ---- a chemist replays it
        SettlerEntity chemist = settler(helper, settlement);
        civ(helper, 6);
        helper.assertTrue(assign(helper, owner, chemist, burnerPos) != null, "Chemists come with sulfuric acid, level 7");
        civ(helper, 7);
        helper.assertTrue(assign(helper, owner, chemist, burnerPos) == null && chemist.profession() == Professions.CHEMIST, "A chemist");
        stock(helper, new ItemStack(LeadSilverModule.SULFUR.get(), sulfurUsed), new ItemStack(Items.CHARCOAL, charcoalUsed),
                new ItemStack(Items.TORCH));
        helper.assertTrue(!chemist.workStep(), "Without a sheet for this device he does nothing");
        owner.setItemInHand(InteractionHand.MAIN_HAND, sheet);
        chemist.interact(owner, InteractionHand.MAIN_HAND);
        work(helper, chemist);
        helper.assertTrue(stored(helper, LeadSilverModule.SULFUR.get()) == 0 && stored(helper, Items.TORCH) == 0 && !burner.isLit(),
                "He has fetched the charge and the torch and begun; the light comes in the third second");
        for (int second = 0; second < written.seconds(); second++) {
            burner.stepSecond();
            ChargeSheets.furnaceSecond(level, abs);
            if (second == 2) {
                helper.assertTrue(burner.isLit() && Math.abs(burner.charge().totalMoles() - charged) < 1e-6 && burner.fuelCount() == fuel,
                        "After the same three seconds: the same charge, the same fuel, lit — " + burner.charge().totalMoles());
            }
        }
        work(helper, chemist);
        helper.assertTrue(stored(helper, Items.TORCH) == 1 && chemist.carriedCount() == 0,
                "The batch done and nothing left to charge, the torch goes back to the store");

        // ---- the same sheet is no use on another kind of device; a vessel gets its own
        BlockPos tubPos = new BlockPos(7, 2, 4);
        helper.setBlock(tubPos, FluidModule.block(VesselKind.LARGE_BARREL));
        VesselBlockEntity tub = (VesselBlockEntity) helper.getBlockEntity(tubPos);
        helper.assertTrue(assign(helper, owner, chemist, tubPos) == null && !chemist.workStep(), "A burner's sheet does not run a barrel");
        ItemStack second = new ItemStack(SettlerModule.CHARGE_SHEET.get());
        click(helper, owner, tubPos, second, Direction.UP);
        click(helper, owner, tubPos, new ItemStack(Items.WATER_BUCKET), Direction.UP);
        double filled = tub.volumeMb();
        helper.assertTrue(filled > 0 && owner.getMainHandItem().is(Items.BUCKET), "A bucket of water into the barrel");
        click(helper, owner, tubPos, second, Direction.UP);
        ChargeSheet pour = second.get(SettlerModule.SHEET.get());
        helper.assertTrue(pour != null && pour.device().equals("trtr:large_barrel") && pour.ops().size() == 1 && pour.ops().get(0).used() == 1,
                "One click that used up one bucket of water: " + (pour == null ? null : pour.ops()));
        tub.drain(tub.volumeMb());
        owner.setItemInHand(InteractionHand.MAIN_HAND, second);
        chemist.interact(owner, InteractionHand.MAIN_HAND);
        stock(helper, new ItemStack(Items.WATER_BUCKET));
        work(helper, chemist);
        helper.assertTrue(Math.abs(tub.volumeMb() - filled) < 1e-6, "He pours the same bucket: " + tub.volumeMb());
        tub.stepSecond();
        ChargeSheets.furnaceSecond(level, helper.absolutePos(tubPos));
        work(helper, chemist);
        helper.assertTrue(stored(helper, Items.BUCKET) == 1 && stored(helper, Items.WATER_BUCKET) == 0, "And brings the empty bucket home");
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void smelterRunsACupellationFromADeviceSheetBellowsAndAll(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "cupel-owner");
        Settlement settlement = settlement(helper, owner);
        civ(helper, 4);
        BlockPos hearthPos = CENTER;
        BlockPos bellowsPos = CENTER.south();
        BlockPos abs = helper.absolutePos(hearthPos);
        helper.setBlock(hearthPos, LeadSilverModule.CUPELLATION_HEARTH.get());
        helper.setBlock(bellowsPos, TRTRBlocks.BELLOWS.get().defaultBlockState().setValue(com.trtr.block.BellowsBlock.FACING, Direction.NORTH));
        var hearth = (com.trtr.leadsilver.CupellationHearthBlockEntity) helper.getBlockEntity(hearthPos);

        // ---- the owner cupels two ingots of crude lead with a sheet recording
        ItemStack sheet = new ItemStack(SettlerModule.CHARGE_SHEET.get());
        click(helper, owner, hearthPos, sheet, Direction.UP);
        click(helper, owner, hearthPos, new ItemStack(LeadSilverModule.CUPEL.get()), Direction.UP);
        click(helper, owner, hearthPos, new ItemStack(LeadSilverModule.CRUDE_LEAD.get()), Direction.UP);
        click(helper, owner, hearthPos, new ItemStack(LeadSilverModule.CRUDE_LEAD.get()), Direction.UP);
        for (int i = 0; i < 4; i++) click(helper, owner, hearthPos, new ItemStack(Items.CHARCOAL), Direction.NORTH);
        click(helper, owner, hearthPos, new ItemStack(Items.TORCH), Direction.NORTH);
        helper.assertTrue(hearth.isLit() && hearth.hasCupel(), "Cupel set, lead on it, fire lit");
        for (int second = 0; second < 120; second++) {
            hearth.stepSecond();
            ChargeSheets.furnaceSecond(level, abs);
        }
        int strokes = 0;
        for (int second = 0; second < 60 && !hearth.flashed(); second++) {
            if (second % 4 == 0) {
                click(helper, owner, bellowsPos, ItemStack.EMPTY, Direction.UP);
                strokes++;
            }
            hearth.stepSecond();
            ChargeSheets.furnaceSecond(level, abs);
        }
        helper.assertTrue(hearth.flashed(), "Under the blast the lead goes into the cupel and the silver flashes");
        owner.getInventory().clearContent();
        click(helper, owner, hearthPos, ItemStack.EMPTY, Direction.UP);
        double silver = 0;
        for (int slot = 0; slot < owner.getInventory().getContainerSize(); slot++) {
            ItemStack stack = owner.getInventory().getItem(slot);
            if (stack.is(LeadSilverModule.SILVER_BUTTON.get())) silver = Compositions.of(stack).amountOf(com.trtr.chem.LeadSilverSubstances.SILVER);
        }
        helper.assertTrue(silver > 0 && !hearth.hasCupel(), "The owner takes his silver button: " + silver);
        owner.getInventory().clearContent();
        click(helper, owner, hearthPos, sheet, Direction.UP);
        ChargeSheet written = sheet.get(SettlerModule.SHEET.get());
        int pumps = strokes;
        helper.assertTrue(written != null && written.device().equals("trtr:cupellation_hearth")
                && written.ops().stream().filter(op -> op.kind() == ChargeSheetRules.Kind.PUMP).count() == pumps,
                "The sheet holds the clicks and every stroke of the bellows: " + (written == null ? null : written.ops().size()));
        var needs = ChargeSheetRules.requirements(written.ops());
        helper.assertTrue(needs.get("trtr:cupel") == 1 && needs.get("trtr:crude_lead") == 2 && needs.get("minecraft:charcoal") == 4
                && needs.get("minecraft:torch") == 1 && needs.size() == 4, "One cupel, two lead, four charcoal, a torch: " + needs);
        for (int second = 0; second < 900 && hearth.isLit(); second++) hearth.stepSecond();

        // ---- a smelter does the same batch from the sheet
        SettlerEntity smelter = settler(helper, settlement);
        helper.assertTrue(assign(helper, owner, smelter, hearthPos) == null && smelter.profession() == Professions.SMELTER,
                "The cupellation hearth is a smelter's post");
        owner.setItemInHand(InteractionHand.MAIN_HAND, sheet);
        smelter.interact(owner, InteractionHand.MAIN_HAND);
        stock(helper, new ItemStack(LeadSilverModule.CUPEL.get()), new ItemStack(LeadSilverModule.CRUDE_LEAD.get(), 2),
                new ItemStack(Items.CHARCOAL, 4), new ItemStack(Items.TORCH));
        work(helper, smelter);
        helper.assertTrue(hearth.isLit() && hearth.hasCupel() && stored(helper, LeadSilverModule.CRUDE_LEAD.get()) == 0, "He sets it up as recorded");
        for (int second = 0; second < written.seconds(); second++) {
            hearth.stepSecond();
            ChargeSheets.furnaceSecond(level, abs);
        }
        work(helper, smelter);
        ItemStack button = ItemStack.EMPTY;
        var chest = SettlerGameTests.chest(helper);
        for (int slot = 0; slot < chest.getContainerSize(); slot++) {
            if (chest.getItem(slot).is(LeadSilverModule.SILVER_BUTTON.get())) button = chest.getItem(slot);
        }
        helper.assertTrue(Math.abs(Compositions.of(button).amountOf(com.trtr.chem.LeadSilverSubstances.SILVER) - silver) < 1e-9,
                "The same silver, to the last grain: " + Compositions.of(button).amountOf(com.trtr.chem.LeadSilverSubstances.SILVER));
        helper.assertTrue(stored(helper, LeadSilverModule.SPENT_CUPEL.get()) == 1 && stored(helper, Items.TORCH) == 1 && smelter.carriedCount() == 0,
                "The spent cupel and the torch come home with it");
        finish(helper, settlement);
    }

    @GameTest(template = "empty")
    public static void electricianHangsAnodesFeedsAluminaAndTapsThePot(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        floor(helper, Blocks.DIRT);
        FakePlayer owner = player(helper, "electrician-owner");
        Settlement settlement = settlement(helper, owner);
        BlockPos potPos = CENTER;
        helper.setBlock(potPos, ElectricModule.HALL_HEROULT_CELL.get());
        helper.setBlock(potPos.south(), ElectricModule.LEAD_ACID_BATTERY.get());
        CellBlockEntity pot = (CellBlockEntity) helper.getBlockEntity(potPos);
        BatteryBlockEntity battery = (BatteryBlockEntity) helper.getBlockEntity(potPos.south());
        battery.fill();
        battery.setStoredJoules(com.trtr.process.ElectricSources.LEAD_ACID_JOULES);
        for (BlockPos pos : new BlockPos[] {potPos, potPos.south()}) {
            ElectricEndpoint endpoint = (ElectricEndpoint) helper.getBlockEntity(pos);
            endpoint.ensureElectricJoined();
            endpoint.refreshElectricLinks();
        }
        helper.assertTrue(pot.charge(mix(ElectricSubstances.CRYOLITE, 10, ElectricSubstances.ALUMINA, 6)), "The owner makes up the bath");

        SettlerEntity electrician = settler(helper, settlement);
        civ(helper, 7);
        helper.assertTrue(assign(helper, owner, electrician, potPos) != null, "No cell has made anything yet: no electricians");
        civ(helper, 8);
        helper.assertTrue(assign(helper, owner, electrician, potPos) == null && electrician.profession() == Professions.ELECTRICIAN, "An electrician");

        ItemStack alumina = FluidItems.crystals(mix(ElectricSubstances.ALUMINA, 3));
        alumina.setCount(2);
        stock(helper, new ItemStack(SynthesisModule.CARBON_ANODE.get(), 2), new ItemStack(Items.CHARCOAL, 4), alumina);
        work(helper, electrician);
        double anode = pot.anode().amountOf(TRTRSubstances.CARBON);
        helper.assertTrue(anode >= 15 && pot.ready() && stored(helper, SynthesisModule.CARBON_ANODE.get()) == 1 && stored(helper, Items.CHARCOAL) == 4,
                "He hangs one anode block, not the charcoal: " + anode);
        helper.assertTrue(stored(helper, stack -> stack.is(alumina.getItem())) == 2, "No alumina while the pot is content");

        for (int second = 0; second < 200 && pot.temperature() < 1230; second++) {
            helper.assertTrue(ElectricNetwork.settle(level, helper.absolutePos(potPos)) != null, "The pot is on the grid");
        }
        helper.assertTrue(pot.temperature() >= 1230, "Its own current melts the bath: " + pot.temperature());
        double faraday = Electrolysis.COULOMBS_PER_MOL;
        for (int second = 0; second < 40 && !pot.anodeEffect(); second++) pot.electrolyse(3 * faraday, 1);
        helper.assertTrue(pot.anodeEffect(), "Unfed, the pot starves into anode effect");
        double starved = pot.deposit().amountOf(ElectricSubstances.ALUMINUM);
        work(helper, electrician);
        helper.assertTrue(stored(helper, stack -> stack.is(alumina.getItem())) == 1, "He breaks the crust and feeds one measure of alumina");
        // The metal already made is tapped in the same visit: more than ten mol had collected.
        ItemStack metal = ItemStack.EMPTY;
        var chest = SettlerGameTests.chest(helper);
        for (int slot = 0; slot < chest.getContainerSize(); slot++) {
            if (chest.getItem(slot).is(ElectricModule.METAL_BUTTON.get())) metal = chest.getItem(slot);
        }
        helper.assertTrue(starved >= 10 && Math.abs(Compositions.of(metal).amountOf(ElectricSubstances.ALUMINUM) - starved) < 0.01
                && pot.deposit().isEmpty(), "Tapped aluminium is in the store: " + starved + " mol, got "
                + Compositions.of(metal).amountOf(ElectricSubstances.ALUMINUM));
        pot.electrolyse(3 * faraday, 1);
        helper.assertTrue(!pot.anodeEffect() && pot.deposit().amountOf(ElectricSubstances.ALUMINUM) > 0.99, "Fed again, it makes metal again");
        helper.assertTrue(!electrician.workStep() && electrician.carriedCount() == 0, "And he stands by");
        // On his round: a blown fuse gets a new link, an empty pile gets zinc.
        BlockPos fusePos = new BlockPos(7, 2, 7);
        BlockPos pilePos = new BlockPos(7, 2, 1);
        helper.setBlock(fusePos, ElectricModule.FUSE_BOX.get());
        helper.setBlock(pilePos, ElectricModule.VOLTAIC_PILE.get());
        var fuse = (com.trtr.electric.ConductorBlockEntity) helper.getBlockEntity(fusePos);
        var pile = (BatteryBlockEntity) helper.getBlockEntity(pilePos);
        fuse.trip();
        stock(helper, new ItemStack(ElectricModule.FUSE_LINK.get()), ElectricModule.metal(mix(ElectricSubstances.ZINC, 5)));
        work(helper, electrician);
        helper.assertTrue(!fuse.isOpen() && pile.zincMol() == 5, "Fuse replaced, pile recharged: " + fuse.isOpen() + ", " + pile.zincMol());
        finish(helper, settlement);
    }
}
