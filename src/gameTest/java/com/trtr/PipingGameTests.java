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

    /** 漏斗、箱子里的物品按成分折算。 */
    private static double atoms(net.minecraft.world.Container container, Element element) {
        double total = 0;
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            if (!stack.isEmpty()) {
                total += stack.getCount() * atoms(com.trtr.component.Compositions.of(stack), element);
            }
        }
        return total;
    }

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("piping");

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

    // —— 索尔维循环 ——

    /**
     * 索尔维厂：泵把备用桶的盐水打进高位木桶，往下全靠自流——盐水淋进六段吸收塔（氨化），塔底流进碳化塔；CO2 从储气柜沿气管来；
     * 碳酸氢钠由塔下的漏斗接进箱子；母液流进下面生着火的蒸氨甑，漏斗往甑里添消石灰，
     * 氨沿气管回吸收塔，氯化钙废液放进陶缸。补氨的储气柜等塔淋湿了才开。
     */
    @GameTest(template = PLANT, timeoutTicks = 400)
    public static void solvayLoopCarriesItsAmmoniaRoundOnGravity(GameTestHelper helper) {
        BlockPos brinePos = new BlockPos(4, 9, 6);
        BlockPos absorberPos = new BlockPos(6, 4, 6);
        int segments = 6;
        BlockPos reservePos = new BlockPos(2, 9, 6);
        BlockPos towerPos = new BlockPos(6, 3, 7);
        BlockPos cropHopper = new BlockPos(6, 2, 7);
        BlockPos chestPos = new BlockPos(6, 2, 8);
        BlockPos stillPos = new BlockPos(4, 2, 7);
        BlockPos limeHopper = new BlockPos(4, 3, 7);
        BlockPos ammoniaHolderPos = new BlockPos(5, 4, 5);
        BlockPos carbonHolderPos = new BlockPos(8, 3, 7);
        BlockPos secondCarbonHolderPos = new BlockPos(7, 3, 8);
        List<BlockPos> wasteVats = List.of(new BlockPos(2, 1, 7), new BlockPos(3, 1, 8), new BlockPos(3, 1, 6));

        VesselBlockEntity brine = vessel(helper, brinePos, VesselKind.LARGE_BARREL);
        brine.setSolution(Solution.of(8000, FluidSubstances.SODIUM_CHLORIDE, 40));
        VesselBlockEntity reserve = vessel(helper, reservePos, VesselKind.LARGE_BARREL);
        reserve.setSolution(Solution.of(8000, FluidSubstances.SODIUM_CHLORIDE, 40));
        helper.setBlock(reservePos.east(), FluidModule.PUMP.get().defaultBlockState()
                .setValue(com.trtr.fluid.PumpBlock.FACING, Direction.EAST));
        helper.setBlock(reservePos.east().below(), Blocks.REDSTONE_BLOCK);
        line(helper, FluidModule.WOODEN_TROUGH.get(), new BlockPos(5, 9, 6), new BlockPos(5, 8, 6));
        List<BlockPos> absorber = new java.util.ArrayList<>();
        for (int i = segments - 1; i >= 0; i--) {
            vessel(helper, absorberPos.above(i), VesselKind.ABSORPTION_TOWER);
            absorber.add(absorberPos.above(i));
        }
        helper.setBlock(absorberPos.below(), FluidModule.CERAMIC_PIPE.get());
        com.trtr.chemworks.CarbonatingTowerBlockEntity tower = put(helper, towerPos, ChemWorksModule.CARBONATING_TOWER.get());
        HopperBlockEntity crop = hopper(helper, cropHopper, Direction.SOUTH);
        net.minecraft.world.level.block.entity.ChestBlockEntity chest = put(helper, chestPos, Blocks.CHEST);
        // CO2：两只储气柜贴着碳化塔旁的一节气管，红石开着
        helper.setBlock(towerPos.east(), FluidModule.GAS_PIPE.get());
        GasHolderBlockEntity carbon = put(helper, carbonHolderPos, FluidModule.GAS_HOLDER.get());
        GasHolderBlockEntity secondCarbon = put(helper, secondCarbonHolderPos, FluidModule.GAS_HOLDER.get());
        carbon.accept(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CARBON_DIOXIDE, 40));
        secondCarbon.accept(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CARBON_DIOXIDE, 40));
        helper.setBlock(carbonHolderPos.east(), Blocks.REDSTONE_BLOCK);
        helper.setBlock(secondCarbonHolderPos.south(), Blocks.REDSTONE_BLOCK);
        // 母液：碳化塔 → 陶管 → 蒸氨甑
        line(helper, FluidModule.CERAMIC_PIPE.get(), towerPos.west(), towerPos.west().below());
        helper.setBlock(stillPos.below(), Blocks.CAMPFIRE);
        VesselBlockEntity still = vessel(helper, stillPos, VesselKind.RETORT);
        HopperBlockEntity lime = hopper(helper, limeHopper, Direction.DOWN, new ItemStack(com.trtr.lime.LimeModule.SLAKED_LIME.get(), 6));
        // 氨：甑北面的气管上去，贴着吸收塔底段；补氨的储气柜也贴在这节气管上
        line(helper, FluidModule.GAS_PIPE.get(), stillPos.north(), stillPos.north().above(), stillPos.north().above(2),
                new BlockPos(5, 4, 6));
        GasHolderBlockEntity ammonia = put(helper, ammoniaHolderPos, FluidModule.GAS_HOLDER.get());
        ammonia.accept(Mixture.of(Heat.AMBIENT_K, FluidSubstances.AMMONIA, 20));
        // 废液：甑西面的陶管下去，两只陶缸
        line(helper, FluidModule.CERAMIC_PIPE.get(), stillPos.west(), stillPos.west().below());
        for (BlockPos vat : wasteVats) {
            vessel(helper, vat, VesselKind.STONEWARE_VAT);
        }

        List<BlockPos> plant = new java.util.ArrayList<>(
                List.of(limeHopper, carbonHolderPos, secondCarbonHolderPos, ammoniaHolderPos, reservePos, brinePos));
        plant.addAll(absorber);
        plant.addAll(List.of(towerPos, cropHopper, stillPos));
        plant.addAll(wasteVats);
        List<BlockPos> vessels = new java.util.ArrayList<>(absorber);
        vessels.addAll(List.of(reservePos, brinePos, stillPos));
        vessels.addAll(wasteVats);
        List<GasHolderBlockEntity> holders = List.of(carbon, secondCarbon, ammonia);
        Mixture ventedBefore = vented;
        java.util.function.ToDoubleFunction<Element> total = element -> {
            double sum = atoms(helper, vessels, element) + atoms(tower.liquor(), element) + atoms(tower.sediment(), element)
                    + atoms(crop, element) + atoms(chest, element) + atoms(lime, element) + atoms(minus(vented, ventedBefore), element);
            for (GasHolderBlockEntity holder : holders) {
                sum += atoms(holder.gas(), element);
            }
            return sum;
        };
        Element[] tracked = {Element.NA, Element.CL, Element.N, Element.CA};
        double[] before = new double[tracked.length];
        for (int i = 0; i < tracked.length; i++) {
            before[i] = total.applyAsDouble(tracked[i]);
        }
        double carbonBefore = atoms(carbon.gas(), Element.C) + atoms(secondCarbon.gas(), Element.C);

        java.util.function.DoubleSupplier bicarbonate = () -> tower.sediment().amountOf(FluidSubstances.SODIUM_BICARBONATE)
                + cropOf(crop, FluidSubstances.SODIUM_BICARBONATE) + cropOf(chest, FluidSubstances.SODIUM_BICARBONATE);
        double atHalf = 0;
        int seconds = 300;
        for (int second = 1; second <= seconds; second++) {
            if (second == 60) {
                // 吸收塔淋湿了，开补氨的柜
                helper.setBlock(ammoniaHolderPos.north(), Blocks.REDSTONE_BLOCK);
            }
            second(helper, plant);
            if (second == seconds / 2) {
                atHalf = bicarbonate.getAsDouble();
            }
            if (second % 30 == 0) {
                VesselBlockEntity bottom = helper.getBlockEntity(absorberPos);
                LOG.debug("solvay t={} wasteMb={} bicarb={} brine={} A0={}mB nh3={} nacl={} | C={}mB nh3={} nacl={} nh4cl={} co2={} | S={}mB {}K nh4cl={} sed={} | waste={} | ventN={}",
                        second, wasteVats.stream().mapToDouble(pos -> ((VesselBlockEntity) helper.getBlockEntity(pos)).volumeMb()).sum(),
                        bicarbonate.getAsDouble(), brine.volumeMb() + reserve.volumeMb(), bottom.volumeMb(),
                        bottom.solution().solutes().amountOf(FluidSubstances.AMMONIA), bottom.solution().solutes().amountOf(FluidSubstances.SODIUM_CHLORIDE),
                        tower.liquor().volumeMb(), tower.liquor().solutes().amountOf(FluidSubstances.AMMONIA),
                        tower.liquor().solutes().amountOf(FluidSubstances.SODIUM_CHLORIDE),
                        tower.liquor().solutes().amountOf(com.trtr.chem.ChemWorksSubstances.AMMONIUM_CHLORIDE), tower.co2(),
                        still.volumeMb(), still.solution().temperatureK(),
                        still.solution().solutes().amountOf(com.trtr.chem.ChemWorksSubstances.AMMONIUM_CHLORIDE), still.sediment().asMap(),
                        atoms(helper, wasteVats, Element.CL), atoms(minus(vented, ventedBefore), Element.N));
            }
        }
        double made = bicarbonate.getAsDouble();
        helper.assertTrue(atHalf > 3, "Bicarbonate drops in the first half: " + atHalf);
        helper.assertTrue(made - atHalf > 3, "and keeps dropping in the second: " + (made - atHalf));
        helper.assertTrue(cropOf(chest, FluidSubstances.SODIUM_BICARBONATE) + cropOf(crop, FluidSubstances.SODIUM_BICARBONATE) > 0.8 * made - 1,
                "The hopper carries the crop to the chest");
        helper.assertTrue(made > 1.5 * 20, "Twenty moles of ammonia make half as much again of bicarbonate: it goes round. Made " + made);
        helper.assertTrue(brine.volumeMb() > 0, "The header never ran dry");
        double ammoniaLost = atoms(minus(vented, ventedBefore), Element.N);
        helper.assertTrue(ammoniaLost < 0.4 * 20, "Tail gas of a six-segment absorber costs some ammonia, not most of it: " + ammoniaLost);
        helper.assertTrue(atoms(helper, wasteVats, Element.CL) > 5, "Calcium chloride liquor runs to waste: " + atoms(helper, wasteVats, Element.CL));
        helper.assertTrue(count(lime, com.trtr.lime.LimeModule.SLAKED_LIME.get()) < 6, "The hopper limes the still");
        // 晶体物品的成分取整到 0.001 mol（docs/027「物品上的溶液」），钠和碳的账按件数放宽；其余元素不经过物品，分毫不差。
        for (int i = 0; i < tracked.length; i++) {
            near(helper, before[i], total.applyAsDouble(tracked[i]), tracked[i] == Element.NA ? 0.05 : 1e-6 * before[i],
                    tracked[i] + " balance");
        }
        // 碳：柜里少掉的 CO2 都成了碳酸氢根（晶体、溶在各处液体里的）或还在塔里等着
        double carbonNow = atoms(carbon.gas(), Element.C) + atoms(secondCarbon.gas(), Element.C) + tower.co2()
                + atoms(helper, vessels, Element.C) + atoms(tower.liquor(), Element.C) + atoms(tower.sediment(), Element.C)
                + atoms(crop, Element.C) + atoms(chest, Element.C) + atoms(minus(vented, ventedBefore), Element.C);
        near(helper, carbonBefore, carbonNow, 0.05, "Carbon balance");
        helper.succeed();
    }

    private static double cropOf(net.minecraft.world.Container container, Substance substance) {
        double total = 0;
        for (int i = 0; i < container.getContainerSize(); i++) {
            ItemStack stack = container.getItem(i);
            total += stack.getCount() * com.trtr.component.Compositions.of(stack).amountOf(substance);
        }
        return total;
    }

    // —— 容器的漏斗口、甑的出液 ——

    /** 漏斗往浸出槽里添盐（沉底的不超过上限），结晶池下面的漏斗接走晶体；浸出槽里没溶完的料不让接走。 */
    @GameTest(template = "empty")
    public static void hoppersFeedDissolversAndTakeCropsFromPonds(GameTestHelper helper) {
        BlockPos tankPos = new BlockPos(2, 3, 2);
        VesselBlockEntity tank = vessel(helper, tankPos, VesselKind.LEACHING_TANK);
        HopperBlockEntity feed = hopper(helper, tankPos.above(), Direction.DOWN, new ItemStack(com.trtr.life.LifeModule.SALT.get(), 64));
        HopperBlockEntity under = hopper(helper, tankPos.below(), Direction.DOWN);
        for (int second = 0; second < 30; second++) {
            step(helper, tankPos.above());
            step(helper, tankPos.below());
            helper.assertTrue(tank.sediment().totalMoles() <= VesselBlockEntity.SOLIDS_PORT_MOL + 1e-9, "The hopper stops at the limit");
        }
        near(helper, VesselBlockEntity.SOLIDS_PORT_MOL, tank.sediment().amountOf(FluidSubstances.SODIUM_CHLORIDE), 1e-9,
                "A dry tank takes forty moles of salt and no more");
        helper.assertTrue(under.isEmpty(), "Charge in a leaching tank is not a crop");
        tank.fill(Solution.water(4000));
        for (int second = 0; second < 30; second++) {
            step(helper, tankPos.above());
            step(helper, tankPos);
        }
        double fed = 64 - count(feed, com.trtr.life.LifeModule.SALT.get());
        helper.assertTrue(fed > 50, "As the salt dissolves the hopper feeds more: " + fed);
        near(helper, fed, atoms(tank, Element.NA), 1e-6, "Every piece is in the tank");

        BlockPos pondPos = new BlockPos(5, 3, 2);
        VesselBlockEntity pond = vessel(helper, pondPos, VesselKind.CRYSTALLISING_POND);
        HopperBlockEntity taker = hopper(helper, pondPos.below(), Direction.DOWN);
        pond.addSolids(Mixture.of(Heat.AMBIENT_K, FluidSubstances.POTASSIUM_NITRATE, 0.5));
        step(helper, pondPos.below());
        helper.assertTrue(taker.isEmpty(), "Less than a mole of crystals stays put");
        pond.addSolids(Mixture.of(Heat.AMBIENT_K, FluidSubstances.POTASSIUM_NITRATE, 4.5));
        step(helper, pondPos.below());
        helper.assertTrue(pond.sediment().isEmpty(), "The hopper under the pond takes the crop");
        near(helper, 5, cropOf(taker, FluidSubstances.POTASSIUM_NITRATE), 1e-9, "all of it, once");
        helper.succeed();
    }

    /** 生着火的甑没烧到水的沸点不放釜液；火灭了照旧自流。 */
    @GameTest(template = "empty")
    public static void aLitStillHoldsItsChargeUntilItBoils(GameTestHelper helper) {
        BlockPos stillPos = new BlockPos(3, 3, 3);
        helper.setBlock(stillPos.below(), Blocks.CAMPFIRE);
        VesselBlockEntity still = vessel(helper, stillPos, VesselKind.RETORT);
        line(helper, FluidModule.CERAMIC_PIPE.get(), stillPos.east(), stillPos.east().below());
        VesselBlockEntity vat = vessel(helper, stillPos.east().below(2), VesselKind.STONEWARE_VAT);
        still.fill(Solution.of(900, FluidSubstances.AMMONIA, 12));
        still.stepSecond();
        still.stepSecond();
        helper.assertTrue(vat.solution().isEmpty(), "Ammonia is still coming over: the pot keeps its liquor");
        int guard = 0;
        while (vat.solution().isEmpty() && guard++ < 30) {
            still.stepSecond();
        }
        helper.assertTrue(!vat.solution().isEmpty() && guard > 2, "Once it boils the residue runs off");
        near(helper, 0, vat.solution().solutes().amountOf(FluidSubstances.AMMONIA), 1e-9, "with no ammonia left in it");
        helper.setBlock(stillPos.below(), Blocks.AIR);
        still.fill(Solution.of(500, FluidSubstances.AMMONIA, 3));
        still.stepSecond();
        helper.assertTrue(vat.solution().solutes().amountOf(FluidSubstances.AMMONIA) > 0.1,
                "A cold still drains at once like any vessel, ammonia and all");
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
