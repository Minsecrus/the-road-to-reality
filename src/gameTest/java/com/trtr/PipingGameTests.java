package com.trtr;

import java.util.List;
import java.util.Map;

import com.trtr.chem.Element;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.chemworks.ChemWorksModule;
import com.trtr.chemworks.ContactConverterBlockEntity;
import com.trtr.chemworks.DeviceBlock;
import com.trtr.chemworks.LeadChamberBlockEntity;
import com.trtr.chemworks.SulfurBurnerBlockEntity;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.GasHolderBlockEntity;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.leadsilver.LeadSilverModule;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.AcidRules;
import com.trtr.process.FurnaceFuel;
import com.trtr.synthesis.SynthesisBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 管道化的整厂测试（docs/030「流体管道接入设备」）：每座厂在测试世界里用方块搭出来，原料只经管道、泵和漏斗进厂，
 * 连续跑几分钟的游戏时间（直接调各设备的 stepSecond，漏斗每秒走 20 刻），断言持续出产并按元素核对物料守恒。
 * 散到露天的气体由 {@link Atmosphere#registerOpenAirListener} 记下来，算进守恒里。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class PipingGameTests {
    /** 16 × 10 × 16 的空场地。 */
    private static final String PLANT = "plant";

    private static Mixture vented = Mixture.empty(Heat.AMBIENT_K);

    static {
        Atmosphere.registerOpenAirListener((level, pos, gas) -> vented = vented.plusAll(gas));
    }

    // —— 搭厂 ——

    private static <T extends BlockEntity> T put(GameTestHelper helper, BlockPos pos, Block block) {
        helper.setBlock(pos, block);
        return helper.getBlockEntity(pos);
    }

    private static VesselBlockEntity vessel(GameTestHelper helper, BlockPos pos, VesselKind kind) {
        return put(helper, pos, FluidModule.block(kind));
    }

    private static void line(GameTestHelper helper, Block block, BlockPos... cells) {
        for (BlockPos cell : cells) {
            helper.setBlock(cell, block);
        }
    }

    /** 一只漏斗，嘴朝 facing；里面按顺序放好货。 */
    private static HopperBlockEntity hopper(GameTestHelper helper, BlockPos pos, Direction facing, ItemStack... stacks) {
        helper.setBlock(pos, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, facing));
        HopperBlockEntity hopper = helper.getBlockEntity(pos);
        for (int i = 0; i < stacks.length; i++) {
            hopper.setItem(i, stacks[i]);
        }
        return hopper;
    }

    private static int count(HopperBlockEntity hopper, Item item) {
        int total = 0;
        for (int i = 0; i < hopper.getContainerSize(); i++) {
            if (hopper.getItem(i).is(item)) {
                total += hopper.getItem(i).getCount();
            }
        }
        return total;
    }

    // —— 推进 ——

    /** 让一格里的设备走一秒；漏斗走 20 刻。 */
    private static void step(GameTestHelper helper, BlockPos pos) {
        BlockPos absolute = helper.absolutePos(pos);
        BlockEntity entity = helper.getLevel().getBlockEntity(absolute);
        if (entity instanceof VesselBlockEntity vessel) {
            vessel.stepSecond();
        } else if (entity instanceof FurnaceBlockEntity furnace) {
            furnace.stepSecond();
        } else if (entity instanceof DeviceBlock.Steppable device) {
            device.stepSecond();
        } else if (entity instanceof SynthesisBlockEntity device) {
            device.stepSecond();
        } else if (entity instanceof GasHolderBlockEntity holder) {
            holder.stepSecond();
        } else if (entity instanceof HopperBlockEntity hopper) {
            for (int tick = 0; tick < 20; tick++) {
                HopperBlockEntity.pushItemsTick(helper.getLevel(), absolute, helper.getLevel().getBlockState(absolute), hopper);
            }
        } else {
            throw new IllegalStateException("Nothing to step at " + pos + ": " + entity);
        }
    }

    private static void second(GameTestHelper helper, List<BlockPos> plant) {
        for (BlockPos pos : plant) {
            step(helper, pos);
        }
    }

    // —— 记账 ——

    private static double atoms(Mixture mixture, Element element) {
        double total = 0;
        for (Map.Entry<Substance, Double> entry : mixture.asMap().entrySet()) {
            Integer each = entry.getKey().formula().atoms().get(element);
            if (each != null) {
                total += each * entry.getValue();
            }
        }
        return total;
    }

    private static double atoms(Solution solution, Element element) {
        Integer inWater = TRTRSubstances.WATER.formula().atoms().get(element);
        return atoms(solution.solutes(), element) + atoms(solution.suspended(), element)
                + (inWater == null ? 0 : inWater * solution.waterMb() / Solution.WATER_MOLAR_MASS);
    }

    /** 一只容器里某元素的总量：溶液、沉底的、塔里等着上行的气。 */
    private static double atoms(VesselBlockEntity vessel, Element element) {
        return atoms(vessel.solution(), element) + atoms(vessel.sediment(), element) + atoms(vessel.gas(), element);
    }

    private static double atoms(GameTestHelper helper, List<BlockPos> vessels, Element element) {
        double total = 0;
        for (BlockPos pos : vessels) {
            total += atoms((VesselBlockEntity) helper.getBlockEntity(pos), element);
        }
        return total;
    }

    private static double amount(GameTestHelper helper, List<BlockPos> vessels, Substance substance) {
        double total = 0;
        for (BlockPos pos : vessels) {
            VesselBlockEntity vessel = helper.getBlockEntity(pos);
            total += vessel.solution().solutes().amountOf(substance);
        }
        return total;
    }

    private static Mixture minus(Mixture all, Mixture part) {
        Mixture rest = all;
        for (Map.Entry<Substance, Double> entry : part.asMap().entrySet()) {
            rest = rest.plus(entry.getKey(), -entry.getValue());
        }
        return rest;
    }

    /** 几只容器里的液体合起来，某溶质的质量分数。 */
    private static double massFraction(GameTestHelper helper, List<BlockPos> vessels, Substance substance) {
        double mass = 0;
        double solute = 0;
        for (BlockPos pos : vessels) {
            VesselBlockEntity vessel = helper.getBlockEntity(pos);
            mass += vessel.solution().waterMb() + vessel.solution().solutes().totalMass();
            solute += vessel.solution().solutes().amountOf(substance) * substance.molarMass();
        }
        return mass <= 0 ? 0 : solute / mass;
    }

    private static void near(GameTestHelper helper, double expected, double actual, double tolerance, String what) {
        helper.assertTrue(Math.abs(expected - actual) <= tolerance, what + ": expected " + expected + ", got " + actual);
    }

    // —— 硫酸厂（接触法）——

    /**
     * 漏斗 → 硫磺炉 → 气管 → 接触转化器（篝火保温）→ 气管 → 五段吸收塔；水从高位木桶沿木槽淋进塔顶，
     * 塔底的酸沿陶管自流进一排陶缸。跑 300 秒：硫每秒 1 mol，塔顶尾气按 0.6⁵ 逃逸（记在露天里）。
     */
    @GameTest(template = PLANT, timeoutTicks = 400)
    public static void sulfuricAcidPlantRunsOnHopperPipesAndGravity(GameTestHelper helper) {
        int civBefore = com.trtr.civ.Civilization.level(helper.getLevel());
        BlockPos hopperPos = new BlockPos(1, 2, 2);
        BlockPos burnerPos = new BlockPos(2, 2, 2);
        BlockPos converterPos = new BlockPos(4, 3, 2);
        BlockPos towerPos = new BlockPos(6, 2, 2);
        int segments = 5;
        BlockPos upperBarrel = new BlockPos(9, 9, 2);
        BlockPos lowerBarrel = new BlockPos(8, 8, 2);

        HopperBlockEntity hopper = hopper(helper, hopperPos, Direction.EAST,
                new ItemStack(Items.CHARCOAL, 24), new ItemStack(LeadSilverModule.SULFUR.get(), 64),
                new ItemStack(LeadSilverModule.SULFUR.get(), 64));
        SulfurBurnerBlockEntity burner = put(helper, burnerPos, ChemWorksModule.SULFUR_BURNER.get());
        line(helper, FluidModule.GAS_PIPE.get(), burnerPos.above(), burnerPos.above().east());
        helper.setBlock(converterPos.below(), Blocks.CAMPFIRE);
        ContactConverterBlockEntity converter = put(helper, converterPos, ChemWorksModule.CONTACT_CONVERTER.get());
        line(helper, FluidModule.GAS_PIPE.get(), converterPos.above(), converterPos.above().east());
        List<BlockPos> tower = new java.util.ArrayList<>();
        for (int i = segments - 1; i >= 0; i--) {
            vessel(helper, towerPos.above(i), VesselKind.ABSORPTION_TOWER);
            tower.add(towerPos.above(i));
        }
        // 水：上桶 → 陶管 → 下桶 → 木槽（每秒 50 mB）→ 塔顶
        VesselBlockEntity upper = vessel(helper, upperBarrel, VesselKind.LARGE_BARREL);
        VesselBlockEntity lower = vessel(helper, lowerBarrel, VesselKind.LARGE_BARREL);
        upper.setSolution(Solution.water(8000));
        lower.setSolution(Solution.water(8000));
        helper.setBlock(upperBarrel.below(), FluidModule.CERAMIC_PIPE.get());
        line(helper, FluidModule.WOODEN_TROUGH.get(), new BlockPos(7, 8, 2), new BlockPos(7, 7, 2), new BlockPos(7, 6, 2));
        // 酸：塔底 → 陶管 → 八只陶缸
        line(helper, FluidModule.CERAMIC_PIPE.get(), towerPos.below(), new BlockPos(7, 1, 2));
        List<BlockPos> vats = new java.util.ArrayList<>();
        for (int z = 3; z <= 6; z++) {
            helper.setBlock(new BlockPos(7, 1, z), FluidModule.CERAMIC_PIPE.get());
            vessel(helper, new BlockPos(6, 1, z), VesselKind.STONEWARE_VAT);
            vessel(helper, new BlockPos(8, 1, z), VesselKind.STONEWARE_VAT);
            vats.add(new BlockPos(6, 1, z));
            vats.add(new BlockPos(8, 1, z));
        }

        // 催化剂是开车时装的，不算进料
        converter.useItem(new ItemStack(ChemWorksModule.PLATINUM_NET.get()), null, null);
        for (int i = 0; i < 90; i++) {
            converter.stepSecond();
        }
        helper.assertTrue(AcidRules.inWindow(converter.temperature()), "The campfire holds the converter's window: " + converter.temperature());
        // 开车：漏斗先把炭送进火膛，点着
        step(helper, hopperPos);
        helper.assertTrue(burner.fuelCount() > 0, "The hopper stokes the burner");
        helper.assertTrue(burner.ignite(), "Lit once at start-up");

        List<BlockPos> plant = new java.util.ArrayList<>(List.of(hopperPos, burnerPos, converterPos, upperBarrel, lowerBarrel));
        plant.addAll(tower);
        plant.addAll(vats);
        List<BlockPos> liquids = new java.util.ArrayList<>(tower);
        liquids.addAll(vats);
        liquids.add(upperBarrel);
        liquids.add(lowerBarrel);
        Mixture ventedBefore = vented;
        double waterBefore = atoms(helper, liquids, Element.H);
        int sulfurBefore = count(hopper, LeadSilverModule.SULFUR.get());
        double acidAtHalf = 0;
        int seconds = 300;
        for (int second = 1; second <= seconds; second++) {
            second(helper, plant);
            if (second == seconds / 2) {
                acidAtHalf = amount(helper, vats, FluidSubstances.SULFURIC_ACID);
            }
            helper.assertTrue(burner.isLit(), "The hopper keeps the fire fed, second " + second);
        }
        double acidInVats = amount(helper, vats, FluidSubstances.SULFURIC_ACID);
        double acidInTower = amount(helper, tower, FluidSubstances.SULFURIC_ACID);
        helper.assertTrue(acidAtHalf > 80, "Acid reaches the vats in the first half: " + acidAtHalf);
        helper.assertTrue(acidInVats - acidAtHalf > 100, "and keeps coming in the second half: " + (acidInVats - acidAtHalf));
        double strength = massFraction(helper, vats, FluidSubstances.SULFURIC_ACID);
        helper.assertTrue(strength > 0.55, "A trough's trickle makes strong acid: " + strength);
        for (BlockPos pos : liquids) {
            VesselBlockEntity vessel = helper.getBlockEntity(pos);
            helper.assertTrue(vessel.integrity() == com.trtr.process.Corrosion.FULL_INTEGRITY, "Stoneware and wood stand it at " + pos);
        }

        // 硫守恒：漏斗里少掉的 = 炉里没烧的 + 转化器里的 + 塔和缸里的 + 散到露天的
        Mixture lost = minus(vented, ventedBefore);
        double fed = (sulfurBefore - count(hopper, LeadSilverModule.SULFUR.get())) * LeadSilverModule.SULFUR_MOL;
        double held = atoms(burner.charge(), Element.S) + converter.so2() + atoms(helper, liquids, Element.S);
        helper.assertTrue(fed > 280, "The burner took a mole a second: " + fed);
        near(helper, fed, held + atoms(lost, Element.S), 1e-6 * fed, "Sulfur balance (held " + held + ", vented " + atoms(lost, Element.S) + ")");
        // 尾气：每一批 SO3 过五段塔逃掉 0.6⁵，没有别的损失
        double made = acidInVats + acidInTower;
        double slip = Math.pow(0.6, segments);
        near(helper, made * slip / (1 - slip), lost.amountOf(FluidSubstances.SULFUR_TRIOXIDE), 0.02 * made, "Tail gas is the tower's 0.6^n");
        near(helper, 0, lost.amountOf(TRTRSubstances.SULFUR_DIOXIDE), 1e-6, "A hot converter lets no SO2 past");
        // 氢守恒：水只变成了酸，没有凭空多出来
        near(helper, waterBefore, atoms(helper, liquids, Element.H), 1e-6 * waterBefore, "Water balance");
        helper.assertTrue(upper.volumeMb() + lower.volumeMb() < 2000, "The header ran down through the trough");
        com.trtr.civ.Civilization.set(helper.getLevel().getServer(), com.trtr.process.CivLedger.SERVER, civBefore);
        helper.succeed();
    }

    // —— 铅室 ——

    /** 铅室接上水管、酸管和硝石漏斗：水自流进室，室酸到 60% 才放进下面的陶缸。 */
    @GameTest(template = PLANT, timeoutTicks = 400)
    public static void leadChamberTakesWaterAndNitreAndRunsItsAcidOff(GameTestHelper helper) {
        int civBefore = com.trtr.civ.Civilization.level(helper.getLevel());
        BlockPos burnerHopper = new BlockPos(1, 3, 2);
        BlockPos burnerPos = new BlockPos(2, 3, 2);
        BlockPos chamberPos = new BlockPos(4, 3, 2);
        BlockPos nitreHopper = new BlockPos(4, 4, 2);
        BlockPos barrelPos = new BlockPos(6, 5, 2);
        BlockPos vatPos = new BlockPos(4, 1, 3);
        BlockPos secondVatPos = new BlockPos(4, 1, 1);

        HopperBlockEntity sulfur = hopper(helper, burnerHopper, Direction.EAST,
                new ItemStack(Items.CHARCOAL, 8), new ItemStack(LeadSilverModule.SULFUR.get(), 40));
        SulfurBurnerBlockEntity burner = put(helper, burnerPos, ChemWorksModule.SULFUR_BURNER.get());
        line(helper, FluidModule.GAS_PIPE.get(), burnerPos.above(), burnerPos.above().east(), burnerPos.east());
        LeadChamberBlockEntity chamber = put(helper, chamberPos, ChemWorksModule.LEAD_CHAMBER.get());
        helper.setBlock(chamberPos.north(), ChemWorksModule.GLOVER_TOWER.get());
        helper.setBlock(chamberPos.south(), ChemWorksModule.GAY_LUSSAC_TOWER.get());
        HopperBlockEntity nitre = hopper(helper, nitreHopper, Direction.DOWN, new ItemStack(ChemWorksModule.SALTPETER.get(), 16));
        VesselBlockEntity barrel = vessel(helper, barrelPos, VesselKind.LARGE_BARREL);
        barrel.setSolution(Solution.water(8000));
        line(helper, FluidModule.WOODEN_TROUGH.get(), barrelPos.west(), barrelPos.west().below(), barrelPos.west().below(2));
        line(helper, FluidModule.CERAMIC_PIPE.get(), chamberPos.below(), chamberPos.below(2));
        VesselBlockEntity vat = vessel(helper, vatPos, VesselKind.STONEWARE_VAT);
        VesselBlockEntity secondVat = vessel(helper, secondVatPos, VesselKind.STONEWARE_VAT);

        step(helper, burnerHopper);
        helper.assertTrue(burner.ignite(), "Lit once at start-up");
        List<BlockPos> plant = List.of(burnerHopper, nitreHopper, burnerPos, barrelPos, chamberPos, vatPos, secondVatPos);
        Mixture ventedBefore = vented;
        for (int second = 0; second < 150; second++) {
            second(helper, plant);
            helper.assertTrue(chamber.acid().massFraction(FluidSubstances.SULFURIC_ACID) <= AcidRules.CHAMBER_ACID_FRACTION + 1e-9,
                    "Chamber acid never passes 65%");
        }
        double inVat = vat.solution().solutes().amountOf(FluidSubstances.SULFURIC_ACID)
                + secondVat.solution().solutes().amountOf(FluidSubstances.SULFURIC_ACID);
        helper.assertTrue(inVat > 50, "Chamber acid ran off into the vat: " + inVat);
        helper.assertTrue(vat.solution().massFraction(FluidSubstances.SULFURIC_ACID) >= LeadChamberBlockEntity.DISCHARGE_FRACTION - 1e-6,
                "and only at strength: " + vat.solution().massFraction(FluidSubstances.SULFURIC_ACID));
        helper.assertTrue(barrel.volumeMb() < 8000 - 1000, "Water came down the trough: " + barrel.volumeMb());
        helper.assertTrue(count(nitre, ChemWorksModule.SALTPETER.get()) < 16, "The hopper tops up the nitre");
        // 硫守恒：烧掉的硫 = 室里的 SO2 + 室酸 + 缸里的酸 + 室装不下时从气管口跑掉的
        Mixture lost = minus(vented, ventedBefore);
        double fed = (40 - count(sulfur, LeadSilverModule.SULFUR.get())) * LeadSilverModule.SULFUR_MOL;
        double held = atoms(burner.charge(), Element.S) + chamber.so2() + atoms(chamber.acid(), Element.S)
                + atoms(vat, Element.S) + atoms(secondVat, Element.S);
        near(helper, fed, held + atoms(lost, Element.S), 1e-6 * fed, "Sulfur balance");
        // 硝石：有两座塔时每 mol 酸 0.01 mol，漏斗里少掉的都在室里或用掉了
        double acidMade = atoms(chamber.acid(), Element.S) + atoms(vat, Element.S) + atoms(secondVat, Element.S);
        near(helper, (16 - count(nitre, ChemWorksModule.SALTPETER.get())) * com.trtr.process.NitreRules.SALTPETER_MOL,
                chamber.nitre() + acidMade * AcidRules.NITRE_PER_ACID_RECOVERED, 1e-6, "Nitre balance");
        com.trtr.civ.Civilization.set(helper.getLevel().getServer(), com.trtr.process.CivLedger.SERVER, civBefore);
        helper.succeed();
    }
}
