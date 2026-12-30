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
        for (Direction side : Direction.values()) { // pumps beside it turn at full power, as if on a shaft
            if (helper.getLevel().getBlockEntity(absolute.relative(side)) instanceof com.trtr.fluid.PumpBlockEntity pump) pump.supplied(1);
        }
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
        // 淋的是清水，头一段时间塔里的酸还稀，一部分 SO3 成了酸雾（LateHazards.mistFraction），所以前半程出酸少
        helper.assertTrue(acidAtHalf > 50, "Acid reaches the vats in the first half: " + acidAtHalf);
        helper.assertTrue(acidInVats - acidAtHalf > 50, "and keeps coming in the second half: " + (acidInVats - acidAtHalf));
        double strength = massFraction(helper, vats, FluidSubstances.SULFURIC_ACID);
        helper.assertTrue(strength > 0.45, "A trough's trickle makes strong acid: " + strength);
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
        double tail = lost.amountOf(FluidSubstances.SULFUR_TRIOXIDE);
        helper.assertTrue(tail >= made * slip / (1 - slip) - 0.02 * made, "Tail gas is at least the tower's 0.6^n: " + tail);
        helper.assertTrue(tail <= 0.65 * (made + tail), "and the acid mist of a water-fed tower on top of it (up to half of what each pass absorbs) is bounded: " + tail + " of " + (made + tail));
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
        brine.setSolution(Solution.of(7500, FluidSubstances.SODIUM_CHLORIDE, 40));
        VesselBlockEntity reserve = vessel(helper, reservePos, VesselKind.LARGE_BARREL);
        reserve.setSolution(Solution.of(7500, FluidSubstances.SODIUM_CHLORIDE, 40));
        helper.setBlock(reservePos.east(), FluidModule.PUMP.get().defaultBlockState()
                .setValue(com.trtr.fluid.PumpBlock.FACING, Direction.EAST));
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

    // —— 氯碱 ——

    private static com.trtr.electric.CellBlockEntity cell(GameTestHelper helper, BlockPos pos, Block block) {
        com.trtr.electric.CellBlockEntity cell = put(helper, pos, block);
        cell.setRating(com.trtr.electric.CellBlockEntity.RATINGS.length - 1);
        return cell;
    }

    /**
     * 三只隔膜槽排成一列，各架在一只釉陶罐上：盐水从高位木桶沿陶管自流进罐，转化到一半槽子才松手，
     * 碱液流进低处的陶缸，新盐水随之补上。氢沿东侧的气管进储气柜；氯沿西侧的气管进漂白粉室，
     * 室上的漏斗添熟石灰，室下的漏斗接漂白粉，室收不下的氯进另一只储气柜。每槽 1000 A，跑 10 分钟。
     */
    @GameTest(template = PLANT, timeoutTicks = 400)
    public static void chlorAlkaliLineTakesBrineAndGivesLiquorHydrogenAndBleach(GameTestHelper helper) {
        BlockPos brinePos = new BlockPos(6, 5, 4);
        List<BlockPos> liquorVats = List.of(new BlockPos(3, 1, 7), new BlockPos(2, 1, 6), new BlockPos(4, 1, 6));
        BlockPos chamberPos = new BlockPos(3, 3, 2);
        List<BlockPos> cells = List.of(new BlockPos(4, 3, 3), new BlockPos(4, 3, 4), new BlockPos(4, 3, 5));
        List<BlockPos> jars = cells.stream().map(BlockPos::below).toList();

        VesselBlockEntity brine = vessel(helper, brinePos, VesselKind.LARGE_BARREL);
        brine.setSolution(Solution.of(7500, FluidSubstances.SODIUM_CHLORIDE, 40));
        line(helper, FluidModule.CERAMIC_PIPE.get(), new BlockPos(6, 4, 4), new BlockPos(6, 3, 4), new BlockPos(6, 2, 4),
                new BlockPos(5, 2, 4), new BlockPos(5, 2, 3), new BlockPos(5, 2, 5));
        for (BlockPos pos : cells) {
            vessel(helper, pos.below(), VesselKind.GLAZED_JAR);
            cell(helper, pos, com.trtr.electric.ElectricModule.DIAPHRAGM_CELL.get());
            helper.setBlock(pos.east(), FluidModule.GAS_PIPE.get());
            helper.setBlock(pos.west(), FluidModule.FLUE.get()); // wet chlorine: brick, not iron
        }
        line(helper, FluidModule.CERAMIC_PIPE.get(), new BlockPos(3, 2, 3), new BlockPos(3, 2, 4), new BlockPos(3, 2, 5),
                new BlockPos(3, 2, 6), new BlockPos(3, 1, 6));
        for (BlockPos pos : liquorVats) {
            vessel(helper, pos, VesselKind.STONEWARE_VAT);
        }
        GasHolderBlockEntity hydrogen = put(helper, new BlockPos(5, 3, 2), FluidModule.GAS_HOLDER.get());
        com.trtr.chemworks.BleachChamberBlockEntity chamber = put(helper, chamberPos, ChemWorksModule.BLEACH_CHAMBER.get());
        GasHolderBlockEntity chlorine = put(helper, new BlockPos(2, 3, 3), FluidModule.GAS_HOLDER.get());
        HopperBlockEntity lime = hopper(helper, chamberPos.above(), Direction.DOWN, new ItemStack(com.trtr.lime.LimeModule.SLAKED_LIME.get(), 4));
        HopperBlockEntity bleach = hopper(helper, chamberPos.below(), Direction.DOWN);

        List<BlockPos> wet = new java.util.ArrayList<>(jars);
        wet.add(brinePos);
        wet.addAll(liquorVats);
        Mixture ventedBefore = vented;
        java.util.function.ToDoubleFunction<Element> total = element -> atoms(helper, wet, element)
                + atoms(hydrogen.gas(), element) + atoms(chlorine.gas(), element) + atoms(lime, element) + atoms(bleach, element)
                + (element == Element.CL ? 2 * chamber.chlorine() + 4 * chamber.powder() : 0)
                + (element == Element.CA ? chamber.lime() + 2 * chamber.powder() : 0)
                + atoms(minus(vented, ventedBefore), element);
        Element[] tracked = {Element.NA, Element.CL, Element.CA};
        double[] before = new double[tracked.length];
        for (int i = 0; i < tracked.length; i++) {
            before[i] = total.applyAsDouble(tracked[i]);
        }

        double atHalf = 0;
        int seconds = 600;
        for (int second = 1; second <= seconds; second++) {
            step(helper, chamberPos.above());
            step(helper, brinePos);
            for (BlockPos pos : cells) {
                com.trtr.electric.CellBlockEntity cell = helper.getBlockEntity(pos);
                cell.electrolyse(cell.ratedAmperes(), 1);
                step(helper, pos.below());
            }
            step(helper, chamberPos);
            step(helper, chamberPos.below());
            if (second == seconds / 2) {
                atHalf = amount(helper, liquorVats, FluidSubstances.SODIUM_HYDROXIDE);
            }
        }
        double caustic = amount(helper, liquorVats, FluidSubstances.SODIUM_HYDROXIDE);
        double salt = amount(helper, liquorVats, FluidSubstances.SODIUM_CHLORIDE);
        helper.assertTrue(atHalf > 1, "Caustic liquor reaches the vat in the first five minutes: " + atHalf);
        helper.assertTrue(caustic - atHalf > 1.5, "and keeps running in the next five: " + (caustic - atHalf));
        near(helper, caustic, salt, 0.02 * caustic, "A diaphragm cell lets its liquor go at half conversion");
        helper.assertTrue(brine.volumeMb() < 8000 - 1500 && brine.volumeMb() > 0, "Fresh brine follows by gravity: " + brine.volumeMb());
        double causticEverywhere = amount(helper, wet, FluidSubstances.SODIUM_HYDROXIDE);
        double flatOut = 3 * seconds * com.trtr.process.Electrolysis.electronMol(1000, 1);
        helper.assertTrue(causticEverywhere > 0.95 * flatOut && causticEverywhere <= flatOut + 1e-6,
                "Three cells at 1000 A hardly ever wait for brine: " + causticEverywhere + " of " + flatOut);
        near(helper, causticEverywhere / 2, hydrogen.gas().amountOf(TRTRSubstances.HYDROGEN), 1e-6, "Hydrogen is all in its holder");
        helper.assertTrue(hydrogen.gas().components().size() == 1, "and nothing else is: " + hydrogen.gas().asMap());
        helper.assertTrue(count(bleach, ChemWorksModule.BLEACHING_POWDER.get()) >= 2, "Bleaching powder drops into the hopper");
        helper.assertTrue(count(lime, com.trtr.lime.LimeModule.SLAKED_LIME.get()) < 4, "The hopper spreads the lime");
        near(helper, 0, atoms(minus(vented, ventedBefore), Element.CL), 1e-9, "No chlorine gets loose");
        for (int i = 0; i < tracked.length; i++) {
            near(helper, before[i], total.applyAsDouble(tracked[i]), 1e-6 * before[i], tracked[i] + " balance");
        }
        helper.succeed();
    }

    /**
     * 汞阴极槽：盐水自流进槽下的罐，出尽了盐的淡盐水才放走；纯烧碱落进槽背面的解汞缸（缸里的水是管道送来的），成碱液。
     * 电解水的槽：碱液留在罐里不放，耗掉的水由管道补上，氢、氧各走各的气管。
     */
    @GameTest(template = PLANT, timeoutTicks = 400)
    public static void mercuryCellAndWaterElectrolyserKeepOrReleaseTheirLiquor(GameTestHelper helper) {
        BlockPos cellPos = new BlockPos(4, 3, 4);
        BlockPos brinePos = new BlockPos(6, 5, 4);
        BlockPos sodaPos = cellPos.south();
        BlockPos waterPos = new BlockPos(4, 5, 6);
        BlockPos spentPos = new BlockPos(2, 1, 4);
        VesselBlockEntity jar = vessel(helper, cellPos.below(), VesselKind.GLAZED_JAR);
        com.trtr.electric.CellBlockEntity mercury = cell(helper, cellPos, com.trtr.electric.ElectricModule.MERCURY_CELL.get());
        mercury.addMercury(2);
        VesselBlockEntity brine = vessel(helper, brinePos, VesselKind.LARGE_BARREL);
        brine.setSolution(Solution.of(4000, FluidSubstances.SODIUM_CHLORIDE, 20));
        line(helper, FluidModule.CERAMIC_PIPE.get(), brinePos.below(), brinePos.below(2), brinePos.below(3), new BlockPos(5, 2, 4));
        line(helper, FluidModule.CERAMIC_PIPE.get(), new BlockPos(3, 2, 4), new BlockPos(3, 1, 4));
        VesselBlockEntity spent = vessel(helper, spentPos, VesselKind.STONEWARE_VAT);
        VesselBlockEntity soda = vessel(helper, sodaPos, VesselKind.STONEWARE_VAT);
        VesselBlockEntity water = vessel(helper, waterPos, VesselKind.WOODEN_BUCKET);
        water.setSolution(Solution.water(1000));
        line(helper, FluidModule.WOODEN_TROUGH.get(), waterPos.north(), waterPos.north().below());
        GasHolderBlockEntity hydrogen = put(helper, cellPos.east(), FluidModule.GAS_HOLDER.get());
        GasHolderBlockEntity chlorine = put(helper, cellPos.west(), FluidModule.GAS_HOLDER.get());

        for (int second = 0; second < 30; second++) {
            step(helper, waterPos);
            step(helper, brinePos);
        }
        near(helper, 1000, soda.volumeMb(), 1e-6, "The trough fills the soda box with water");
        near(helper, 250, jar.volumeMb(), 1e-6, "and the pipe fills the cell jar with brine");
        int seconds = 420;
        for (int second = 0; second < seconds; second++) {
            step(helper, brinePos);
            mercury.electrolyse(mercury.ratedAmperes(), 1);
            step(helper, cellPos.below());
            step(helper, sodaPos);
            helper.assertTrue(mercury.causticMol() == 0, "Caustic never piles up in the cell");
        }
        double made = atoms(soda, Element.NA);
        near(helper, seconds * com.trtr.process.Electrolysis.electronMol(1000, 1), made, 0.02 * made, "Caustic falls into the soda box all the while");
        near(helper, made, soda.solution().solutes().amountOf(FluidSubstances.SODIUM_HYDROXIDE), 1e-6, "and dissolves to lye");
        near(helper, 0, atoms(soda, Element.CL), 1e-9, "with no salt in it");
        near(helper, made / 2, hydrogen.gas().amountOf(TRTRSubstances.HYDROGEN), 1e-6, "Hydrogen to the left");
        near(helper, made / 2, chlorine.gas().amountOf(FluidSubstances.CHLORINE), 1e-6, "chlorine to the right");
        helper.assertTrue(spent.volumeMb() > 200, "Brine with its salt taken out runs to the low vat: " + spent.volumeMb());
        double spentStrength = spent.solution().concentration(FluidSubstances.SODIUM_CHLORIDE);
        helper.assertTrue(spentStrength < com.trtr.process.Electrolysis.MERCURY_SPENT_BRINE + 0.6,
                "and it is depleted brine, half the strength it came in with: " + spentStrength);
        near(helper, 20, atoms(brine, Element.NA) + atoms(jar, Element.NA) + atoms(spent, Element.NA) + made, 1e-6, "Sodium balance");
        near(helper, 2 - made * com.trtr.process.Electrolysis.MERCURY_LOSS_PER_MOL, mercury.mercuryMol(), 1e-9, "Mercury goes with the caustic");

        // 电解水：碱液不走，水自己补
        BlockPos waterCellPos = new BlockPos(10, 3, 4);
        VesselBlockEntity lyeJar = vessel(helper, waterCellPos.below(), VesselKind.GLAZED_JAR);
        // 碱液要够浓（≥ 5 mol/L）：稀了溶液电阻大，压降的热会把水烧开跑掉（process.CellVoltage）
        lyeJar.setSolution(Solution.of(200, FluidSubstances.POTASSIUM_HYDROXIDE, 1.5));
        com.trtr.electric.CellBlockEntity splitter = cell(helper, waterCellPos, com.trtr.electric.ElectricModule.WATER_ELECTROLYSER.get());
        VesselBlockEntity feed = vessel(helper, new BlockPos(12, 4, 4), VesselKind.WOODEN_BUCKET);
        feed.setSolution(Solution.water(1000));
        line(helper, FluidModule.CERAMIC_PIPE.get(), new BlockPos(12, 3, 4), new BlockPos(12, 2, 4), new BlockPos(11, 2, 4));
        line(helper, FluidModule.CERAMIC_PIPE.get(), new BlockPos(9, 2, 4), new BlockPos(9, 1, 4));
        VesselBlockEntity low = vessel(helper, new BlockPos(8, 1, 4), VesselKind.STONEWARE_VAT);
        line(helper, FluidModule.GAS_PIPE.get(), waterCellPos.east(), waterCellPos.east().north(), waterCellPos.west(), waterCellPos.west().north());
        GasHolderBlockEntity light = put(helper, waterCellPos.east().north().north(), FluidModule.GAS_HOLDER.get());
        GasHolderBlockEntity heavy = put(helper, waterCellPos.west().north().north(), FluidModule.GAS_HOLDER.get());
        double waterBefore = atoms(feed, Element.H) + atoms(lyeJar, Element.H);
        for (int second = 0; second < 300; second++) {
            step(helper, new BlockPos(12, 4, 4));
            splitter.electrolyse(splitter.ratedAmperes(), 1);
            step(helper, waterCellPos.below());
        }
        helper.assertTrue(low.solution().isEmpty(), "A working water cell keeps its lye");
        near(helper, 1.5, lyeJar.solution().solutes().amountOf(FluidSubstances.POTASSIUM_HYDROXIDE), 1e-9, "all of it");
        double split = 300 * com.trtr.process.Electrolysis.electronMol(1000, 1) / 2;
        near(helper, split, light.gas().amountOf(TRTRSubstances.HYDROGEN), 1e-6, "Hydrogen down one pipe");
        near(helper, split / 2, heavy.gas().amountOf(TRTRSubstances.OXYGEN), 1e-6, "oxygen down the other");
        helper.assertTrue(feed.volumeMb() < 1000 - 10, "The pipe tops the jar up with water: " + feed.volumeMb());
        near(helper, waterBefore, atoms(feed, Element.H) + atoms(lyeJar, Element.H) + 2 * light.gas().amountOf(TRTRSubstances.HYDROGEN),
                1e-6, "Hydrogen balance");
        helper.succeed();
    }

    // —— 合成氨 ——

    private static final com.trtr.network.PowerSettlement.Result FULL_POWER =
            new com.trtr.network.PowerSettlement.Result(20_000, 15_000, 15_000, 0, 1.0);

    /**
     * 六只装着 3:1 氢氮气的储气柜贴着一条气管，红石开着：压缩机收多少柜里放多少（封闭管线，不放空），
     * 打进篝火开车的合成塔；回路里没反应的气体一直循环，氨经氨冷器一阵一阵地分出，进铅衬洗涤塔，
     * 洗剩的尾气沿气管再过第二座。水由泵从备用桶打进高位桶，沿木槽淋进第二座，逆着气流溢进第一座，
     * 氨水再溢进低处的陶缸。跑 300 秒。
     */
    @GameTest(template = PLANT, timeoutTicks = 400)
    public static void ammoniaLoopRunsOnPipedMakeUpGasAndWashesItsAmmoniaOut(GameTestHelper helper) {
        BlockPos compressorPos = new BlockPos(7, 3, 4);
        BlockPos converterPos = new BlockPos(8, 3, 4);
        BlockPos firstPos = new BlockPos(10, 3, 4);
        BlockPos secondPos = new BlockPos(11, 4, 4);
        BlockPos headerPos = new BlockPos(11, 9, 4);
        BlockPos reservePos = new BlockPos(13, 9, 4);
        List<BlockPos> holderCells = List.of(new BlockPos(3, 3, 3), new BlockPos(4, 3, 3), new BlockPos(5, 3, 3),
                new BlockPos(3, 3, 5), new BlockPos(4, 3, 5), new BlockPos(5, 3, 5));
        List<BlockPos> vats = List.of(new BlockPos(9, 2, 4), new BlockPos(11, 2, 4), new BlockPos(10, 2, 3), new BlockPos(10, 2, 5));

        line(helper, FluidModule.GAS_PIPE.get(), new BlockPos(3, 3, 4), new BlockPos(4, 3, 4), new BlockPos(5, 3, 4), new BlockPos(6, 3, 4));
        List<GasHolderBlockEntity> holders = new java.util.ArrayList<>();
        for (BlockPos pos : holderCells) {
            GasHolderBlockEntity holder = put(helper, pos, FluidModule.GAS_HOLDER.get());
            holder.accept(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.HYDROGEN, 30).plus(FluidSubstances.NITROGEN, 10));
            holders.add(holder);
        }
        helper.setBlock(compressorPos, com.trtr.synthesis.SynthesisModule.GAS_COMPRESSOR.get().defaultBlockState()
                .setValue(com.trtr.power.MachineBlock.FACING, Direction.EAST));
        com.trtr.synthesis.CompressorBlockEntity compressor = helper.getBlockEntity(compressorPos);
        helper.setBlock(converterPos.below(), Blocks.CAMPFIRE);
        var east = net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
        helper.setBlock(converterPos, com.trtr.synthesis.SynthesisModule.AMMONIA_CONVERTER.get().defaultBlockState().setValue(east, Direction.EAST));
        com.trtr.synthesis.AmmoniaConverterBlockEntity converter = helper.getBlockEntity(converterPos);
        helper.setBlock(converterPos.east(), com.trtr.synthesis.SynthesisModule.AMMONIA_CONDENSER.get());
        helper.setBlock(firstPos, com.trtr.synthesis.SynthesisModule.LEAD_SCRUBBER.get().defaultBlockState().setValue(east, Direction.EAST));
        helper.setBlock(firstPos.east(), FluidModule.GAS_PIPE.get());
        helper.setBlock(secondPos, com.trtr.synthesis.SynthesisModule.LEAD_SCRUBBER.get().defaultBlockState().setValue(east, Direction.EAST));
        com.trtr.synthesis.ScrubberBlockEntity first = helper.getBlockEntity(firstPos);
        com.trtr.synthesis.ScrubberBlockEntity second = helper.getBlockEntity(secondPos);
        VesselBlockEntity header = vessel(helper, headerPos, VesselKind.LARGE_BARREL);
        VesselBlockEntity reserve = vessel(helper, reservePos, VesselKind.LARGE_BARREL);
        header.setSolution(Solution.water(8000));
        reserve.setSolution(Solution.water(8000));
        helper.setBlock(headerPos.east(), FluidModule.PUMP.get().defaultBlockState().setValue(com.trtr.fluid.PumpBlock.FACING, Direction.WEST));
        line(helper, FluidModule.WOODEN_TROUGH.get(), headerPos.below(), headerPos.below(2), headerPos.below(3), headerPos.below(4));
        line(helper, FluidModule.LEAD_PIPE.get(), firstPos.above(), firstPos.below());
        for (BlockPos pos : vats) {
            vessel(helper, pos, VesselKind.STONEWARE_VAT);
        }

        // 开车：装触媒和内衬，篝火把塔烧到 700 K 上下；两座洗涤塔先淋满半塔水
        helper.assertTrue(converter.installCatalyst(new ItemStack(com.trtr.synthesis.SynthesisModule.IRON_CATALYST.get()))
                && converter.installLiner(new ItemStack(com.trtr.synthesis.SynthesisModule.SOFT_IRON_LINER.get())), "Catalyst and liner fitted");
        for (int i = 0; i < 300; i++) {
            converter.stepSecond();
        }
        helper.assertTrue(converter.temperatureK() > 650, "Campfire start-up: " + converter.temperatureK());
        List<BlockPos> wet = List.of(reservePos, headerPos, secondPos, firstPos);
        for (int i = 0; i < 60; i++) {
            second(helper, wet);
        }
        helper.assertTrue(first.solution().volumeMb() >= 999 && second.solution().volumeMb() >= 999,
                "Water runs through the tail scrubber into the first and stands half a tower deep in both");

        List<BlockPos> liquids = new java.util.ArrayList<>(vats);
        liquids.add(headerPos);
        liquids.add(reservePos);
        Mixture ventedBefore = vented;
        java.util.function.ToDoubleFunction<Element> total = element -> {
            double sum = atoms(helper, liquids, element) + atoms(compressor.intake(), element) + atoms(converter.loop(), element)
                    + atoms(first.solution(), element) + atoms(first.inlet(), element)
                    + atoms(second.solution(), element) + atoms(second.inlet(), element)
                    + atoms(minus(vented, ventedBefore), element);
            for (GasHolderBlockEntity holder : holders) {
                sum += atoms(holder.gas(), element);
            }
            return sum;
        };
        double nitrogenBefore = total.applyAsDouble(Element.N);
        double hydrogenBefore = total.applyAsDouble(Element.H);
        for (BlockPos pos : holderCells) {
            helper.setBlock(pos.below(), Blocks.REDSTONE_BLOCK);
        }
        java.util.function.DoubleSupplier washed = () -> amount(helper, vats, FluidSubstances.AMMONIA)
                + first.solution().solutes().amountOf(FluidSubstances.AMMONIA) + second.solution().solutes().amountOf(FluidSubstances.AMMONIA);
        double atHalf = 0;
        double inVatsAtHalf = 0;
        int seconds = 300;
        for (int tick = 1; tick <= seconds; tick++) {
            second(helper, holderCells);
            compressor.settled(FULL_POWER);
            helper.<com.trtr.synthesis.AmmoniaCondenserBlockEntity>getBlockEntity(converterPos.east()).settled(FULL_POWER);
            converter.stepSecond();
            second(helper, wet);
            second(helper, vats);
            helper.assertTrue(converter.pressureAtm() <= com.trtr.process.AmmoniaLoop.MAX_ATM + 1e-6, "Never above 200 atm");
            if (tick == 200) {
                atHalf = washed.getAsDouble();
                inVatsAtHalf = amount(helper, vats, FluidSubstances.AMMONIA);
            }
        }
        double inVats = amount(helper, vats, FluidSubstances.AMMONIA);
        helper.assertTrue(atHalf > 10, "The loop is up to pressure and ammonia is being washed out by 200 s: " + atHalf);
        helper.assertTrue(washed.getAsDouble() - atHalf > 20, "and it keeps coming: " + (washed.getAsDouble() - atHalf));
        helper.assertTrue(inVats - inVatsAtHalf > 10, "Ammonia water overflows to the vats: " + inVatsAtHalf + " then " + inVats);
        helper.assertTrue(converter.attackedSeconds() == 0, "A lined shell does not suffer");
        double left = 0;
        for (GasHolderBlockEntity holder : holders) {
            left += holder.gas().totalMoles();
        }
        near(helper, 240 - left, compressor.delivered() + compressor.intake().totalMoles(), 1e-6,
                "The holders gave only what the compressor took: a closed line vents nothing");
        helper.assertTrue(compressor.delivered() > 0.95 * seconds * com.trtr.process.AmmoniaLoop.compressorMol(1),
                "The compressor never waited for gas: " + compressor.delivered());
        Mixture lost = minus(vented, ventedBefore);
        near(helper, 0, lost.amountOf(TRTRSubstances.HYDROGEN) + lost.amountOf(FluidSubstances.NITROGEN), 1e-9, "No make-up gas is vented");
        helper.assertTrue(lost.amountOf(FluidSubstances.AMMONIA) < 0.05 * converter.ammoniaMade(),
                "Two scrubbers in series let little past: " + lost.amountOf(FluidSubstances.AMMONIA) + " of " + converter.ammoniaMade());
        near(helper, converter.ammoniaMade(), washed.getAsDouble() + atoms(first.inlet(), Element.N) + atoms(second.inlet(), Element.N)
                + lost.amountOf(FluidSubstances.AMMONIA), 1e-6, "Every mole the condenser gave is washed, waiting or gone up the vent");
        near(helper, nitrogenBefore, total.applyAsDouble(Element.N), 1e-6 * nitrogenBefore, "Nitrogen balance");
        near(helper, hydrogenBefore, total.applyAsDouble(Element.H), 1e-6 * hydrogenBefore, "Hydrogen balance");
        helper.succeed();
    }

    /**
     * 从木炭、水、空气到氨，没有预装的气：发生炉 → 变换炉 → 两座加了熟石灰的碱液塔 → 地下的管子 → 三只氢柜；空气分馏机 → 一只氮柜；
     * 四只都满了一起放空，贴着它们的管子在另一头通到压缩机。三轮：气里没有一氧化碳，塔里还是三比一，第一轮以后每轮出六七十 mol 以上的氨。
     */
    @GameTest(template = PLANT, timeoutTicks = 400)
    public static void ammoniaWorksRunsOnCharcoalWaterAndAir(GameTestHelper helper) {
        var facing = net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;
        BlockPos producerPos = new BlockPos(1, 3, 3);
        BlockPos shiftPos = new BlockPos(2, 3, 3);
        List<BlockPos> towers = List.of(new BlockPos(3, 3, 3), new BlockPos(4, 3, 3));
        List<BlockPos> hydrogen = List.of(new BlockPos(6, 3, 3), new BlockPos(7, 3, 3), new BlockPos(8, 3, 3));
        BlockPos nitrogenPos = new BlockPos(9, 3, 3);
        BlockPos converterPos = new BlockPos(6, 3, 6);
        line(helper, FluidModule.CHIMNEY.get(), producerPos.above(), producerPos.above(2), producerPos.above(3));
        line(helper, Blocks.CAMPFIRE, shiftPos.below(), converterPos.below());
        line(helper, FluidModule.GAS_PIPE.get(), new BlockPos(5, 3, 3), new BlockPos(5, 2, 3), new BlockPos(6, 2, 3), new BlockPos(7, 2, 3),
                new BlockPos(8, 2, 3), new BlockPos(6, 3, 4), new BlockPos(7, 3, 4), new BlockPos(8, 3, 4), new BlockPos(9, 3, 4));
        helper.setBlock(producerPos, com.trtr.synthesis.SynthesisModule.GAS_PRODUCER.get().defaultBlockState().setValue(facing, Direction.EAST));
        helper.setBlock(shiftPos, com.trtr.synthesis.SynthesisModule.SHIFT_CONVERTER.get().defaultBlockState().setValue(facing, Direction.EAST));
        com.trtr.synthesis.GasProducerBlockEntity producer = helper.getBlockEntity(producerPos);
        com.trtr.synthesis.ShiftConverterBlockEntity shift = helper.getBlockEntity(shiftPos);
        shift.install(new ItemStack(com.trtr.synthesis.SynthesisModule.SHIFT_CATALYST.get()));
        for (BlockPos pos : towers) {
            helper.setBlock(pos, com.trtr.synthesis.SynthesisModule.GAS_SCRUBBER.get().defaultBlockState().setValue(facing, Direction.EAST));
            com.trtr.synthesis.ScrubberBlockEntity tower = helper.getBlockEntity(pos);
            tower.fill(Solution.of(3000, FluidSubstances.SODIUM_HYDROXIDE, 20));
            tower.addSolids(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CALCIUM_HYDROXIDE, 300));
        }
        List<BlockPos> holderCells = new java.util.ArrayList<>(hydrogen);
        holderCells.add(nitrogenPos);
        List<GasHolderBlockEntity> holders = new java.util.ArrayList<>();
        for (BlockPos pos : holderCells) {
            holders.add(put(helper, pos, FluidModule.GAS_HOLDER.get()));
        }
        helper.setBlock(nitrogenPos.east(), com.trtr.latechem.LateChemModule.AIR_LIQUEFIER.get().defaultBlockState()
                .setValue(com.trtr.power.MachineBlock.FACING, Direction.EAST));
        com.trtr.latechem.AirLiquefierBlockEntity liquefier = helper.getBlockEntity(nitrogenPos.east());
        helper.setBlock(converterPos.north(), com.trtr.synthesis.SynthesisModule.GAS_COMPRESSOR.get().defaultBlockState()
                .setValue(com.trtr.power.MachineBlock.FACING, Direction.SOUTH));
        com.trtr.synthesis.CompressorBlockEntity compressor = helper.getBlockEntity(converterPos.north());
        helper.setBlock(converterPos, com.trtr.synthesis.SynthesisModule.AMMONIA_CONVERTER.get().defaultBlockState().setValue(facing, Direction.SOUTH));
        com.trtr.synthesis.AmmoniaConverterBlockEntity converter = helper.getBlockEntity(converterPos);
        helper.setBlock(converterPos.south(), com.trtr.synthesis.SynthesisModule.AMMONIA_CONDENSER.get());
        com.trtr.synthesis.AmmoniaCondenserBlockEntity condenser = helper.getBlockEntity(converterPos.south());
        helper.assertTrue(converter.installCatalyst(new ItemStack(com.trtr.synthesis.SynthesisModule.IRON_CATALYST.get()))
                && converter.installLiner(new ItemStack(com.trtr.synthesis.SynthesisModule.SOFT_IRON_LINER.get())), "Catalyst and liner fitted");

        // 先把两座炉子烧热，再点发生炉
        for (int i = 0; i < 180; i++) {
            shift.stepSecond();
            converter.stepSecond();
        }
        producer.charge(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CARBON, 600));
        helper.assertTrue(producer.ignite(), "The producer lights");
        List<BlockPos> plant = new java.util.ArrayList<>(List.of(producerPos, shiftPos));
        plant.addAll(towers);
        plant.addAll(holderCells);
        plant.add(converterPos);
        Runnable second = () -> {
            producer.addWater(4000);
            shift.addWater(4000);
            second(helper, plant);
            liquefier.settled(FULL_POWER);
            compressor.settled(FULL_POWER);
            condenser.settled(FULL_POWER);
        };
        double afterFirst = 0;
        for (int round = 1; round <= 3; round++) {
            for (int i = 0; i < 600 && holders.stream().anyMatch(holder -> holder.gas().totalMoles() < 40 - 1e-6); i++) {
                if (producer.temperatureK() < com.trtr.chem.SynthesisReactions.WATER_GAS_K && !producer.blowing()) {
                    producer.pump();
                }
                second.run();
            }
            for (GasHolderBlockEntity holder : holders) {
                near(helper, 40, holder.gas().totalMoles(), 1e-3, "Every holder fills, round " + round);
                near(helper, 0, holder.gas().amountOf(TRTRSubstances.CARBON_MONOXIDE), 1e-9, "No carbon monoxide gets through");
            }
            holderCells.forEach(pos -> helper.setBlock(pos.above(), Blocks.REDSTONE_BLOCK));
            for (int i = 0; i < 400 && holders.stream().anyMatch(holder -> holder.gas().totalMoles() > 1e-6); i++) {
                second.run();
            }
            holderCells.forEach(pos -> helper.setBlock(pos.above(), Blocks.AIR));
            if (round == 1) {
                afterFirst = converter.ammoniaMade();
            }
        }
        for (int i = 0; i < 120; i++) {
            second.run();
        }
        near(helper, 480, compressor.delivered() + compressor.intake().totalMoles(), 1e-2, "All the make-up gas goes to the compressor");
        double ratio = com.trtr.process.SynGas.hydrogenToNitrogen(converter.loop());
        helper.assertTrue(ratio > 2.5 && ratio < 3.5, "The loop keeps three hydrogen to one nitrogen: " + ratio);
        helper.assertTrue(converter.ammoniaMade() - afterFirst > 130, "Two more rounds of gas become ammonia: "
                + afterFirst + " then " + converter.ammoniaMade());
        helper.succeed();
    }

    // —— 其余接了液口的设备 ——

    /** 一只高位水桶沿陶管给锅炉、变换炉、煤气发生炉上水：先灌满最低的，再轮到高处的；盐水它们不收。 */
    @GameTest(template = PLANT, timeoutTicks = 400)
    public static void boilerShiftConverterAndGasProducerTakeFeedWaterFromAPipe(GameTestHelper helper) {
        BlockPos barrelPos = new BlockPos(4, 6, 4);
        BlockPos boilerPos = new BlockPos(3, 2, 4);
        BlockPos shiftPos = new BlockPos(5, 3, 4);
        BlockPos producerPos = new BlockPos(4, 4, 6);
        VesselBlockEntity barrel = vessel(helper, barrelPos, VesselKind.LARGE_BARREL);
        line(helper, FluidModule.CERAMIC_PIPE.get(), new BlockPos(4, 5, 4), new BlockPos(4, 4, 4), new BlockPos(4, 3, 4),
                new BlockPos(4, 2, 4), new BlockPos(4, 4, 5));
        com.trtr.ironworks.BoilerBlockEntity boiler = put(helper, boilerPos, com.trtr.ironworks.IronworksModule.IRON_BOILER.get());
        com.trtr.synthesis.ShiftConverterBlockEntity shift = put(helper, shiftPos, com.trtr.synthesis.SynthesisModule.SHIFT_CONVERTER.get());
        com.trtr.synthesis.GasProducerBlockEntity producer = put(helper, producerPos, com.trtr.synthesis.SynthesisModule.GAS_PRODUCER.get());
        HopperBlockEntity coke = hopper(helper, producerPos.above(), Direction.DOWN, new ItemStack(Items.CHARCOAL, 12));

        barrel.setSolution(Solution.of(1000, FluidSubstances.SODIUM_CHLORIDE, 3));
        barrel.stepSecond();
        helper.assertTrue(shift.waterMb() == 0 && producer.waterMb() == 0 && boiler.boiler().waterMb() == 0,
                "Brine is not feed water for any of them");
        near(helper, 3, barrel.solution().solutes().amountOf(FluidSubstances.SODIUM_CHLORIDE), 1e-9, "It stays in the barrel");
        barrel.setSolution(Solution.water(8000));
        for (int second = 0; second < 30; second++) {
            barrel.stepSecond();
        }
        helper.assertTrue(boiler.boiler().waterMb() > 2500 && shift.waterMb() < 100,
                "The lowest takes the pipe's hundred a second first: boiler " + boiler.boiler().waterMb() + ", converter " + shift.waterMb());
        for (int second = 0; second < 100; second++) {
            barrel.stepSecond();
        }
        near(helper, com.trtr.process.SteamRules.WATER_CAPACITY_MB, boiler.boiler().waterMb(), 1e-6, "The boiler is full");
        near(helper, com.trtr.synthesis.ShiftConverterBlockEntity.MAX_WATER_MB, shift.waterMb(), 1e-6, "then the shift converter");
        near(helper, 8000 - com.trtr.process.SteamRules.WATER_CAPACITY_MB - com.trtr.synthesis.ShiftConverterBlockEntity.MAX_WATER_MB
                - barrel.volumeMb(), producer.waterMb(), 1e-6, "and the rest went to the gas producer: nothing made, nothing lost");
        step(helper, producerPos.above());
        step(helper, producerPos.above());
        near(helper, (12 - count(coke, Items.CHARCOAL)) * 10.0, producer.carbonMol(), 1e-6, "The hopper charges the producer with charcoal");
        helper.assertTrue(producer.carbonMol() >= 40, "several pieces a couple of seconds: " + producer.carbonMol());
        helper.succeed();
    }

    /** 拜耳溶出器和铅甑接管：碱液、硫酸自流进去，漏斗添矿；溶出器通了红石才沿管道放料。 */
    @GameTest(template = PLANT, timeoutTicks = 400)
    public static void digesterAndLeadRetortAreChargedByPipeAndHopper(GameTestHelper helper) {
        BlockPos lyePos = new BlockPos(3, 5, 3);
        BlockPos digesterPos = new BlockPos(3, 3, 3);
        BlockPos slurryPos = new BlockPos(5, 1, 3);
        VesselBlockEntity lye = vessel(helper, lyePos, VesselKind.IRON_TANK);
        lye.setSolution(Solution.of(3000, FluidSubstances.SODIUM_HYDROXIDE, 30));
        helper.setBlock(lyePos.below(), FluidModule.CAST_IRON_PIPE.get());
        com.trtr.synthesis.DigesterBlockEntity digester = put(helper, digesterPos, com.trtr.synthesis.SynthesisModule.BAYER_DIGESTER.get());
        line(helper, FluidModule.CAST_IRON_PIPE.get(), digesterPos.east(), digesterPos.east().below(), digesterPos.east().below(2));
        VesselBlockEntity slurry = vessel(helper, slurryPos, VesselKind.IRON_TANK);
        double sodium = atoms(lye, Element.NA);
        for (int second = 0; second < 15; second++) {
            lye.stepSecond();
            digester.stepSecond();
        }
        near(helper, sodium, atoms(digester.solution(), Element.NA), 1e-6, "The lye runs down into the digester");
        helper.assertTrue(slurry.solution().isEmpty(), "and stays there: no signal, no discharge");
        helper.setBlock(digesterPos.above(), Blocks.REDSTONE_BLOCK);
        for (int second = 0; second < 15; second++) {
            digester.stepSecond();
        }
        near(helper, sodium, atoms(slurry, Element.NA), 1e-6, "With a redstone signal the charge runs off down the pipe, all of it");
        helper.assertTrue(digester.solution().isEmpty(), "The digester is empty");

        BlockPos acidPos = new BlockPos(9, 5, 3);
        BlockPos retortPos = new BlockPos(9, 3, 3);
        VesselBlockEntity acid = vessel(helper, acidPos, VesselKind.LEAD_TANK);
        acid.setSolution(AcidRules.acidOfFraction(4, 0.65));
        helper.setBlock(acidPos.below(), FluidModule.LEAD_PIPE.get());
        com.trtr.synthesis.LeadRetortBlockEntity retort = put(helper, retortPos, com.trtr.synthesis.SynthesisModule.LEAD_RETORT.get());
        ItemStack fluorite = com.trtr.component.Compositions.with(FluidModule.CRYSTALS.get(),
                Mixture.of(Heat.AMBIENT_K, com.trtr.chem.SynthesisSubstances.FLUORITE, 2));
        fluorite.setCount(3);
        HopperBlockEntity feed = hopper(helper, retortPos.east(), Direction.WEST, fluorite);
        for (int second = 0; second < 10; second++) {
            acid.stepSecond();
            step(helper, retortPos.east());
        }
        near(helper, 4, retort.solution().solutes().amountOf(FluidSubstances.SULFURIC_ACID), 1e-6, "Chamber acid runs into the lead retort");
        near(helper, 6, retort.solids().amountOf(com.trtr.chem.SynthesisSubstances.FLUORITE), 1e-6, "and the hopper drops in the fluorspar");
        helper.assertTrue(feed.isEmpty() && acid.solution().isEmpty(), "Nothing is left behind");
        helper.succeed();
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
        tank.fill(Solution.water(3000)); // headroom: dissolved salt adds volume, and a brim-full tank now runs over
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

    /**
     * 一条真的无人生产线（docs/035 第 4 节："矿进去、金属出来"）：炉甘石、木炭和燃料由三只漏斗喂进点着的
     * 蒸馏罐，锌锭从罐下的漏斗接走。全程没有玩家点击（只有开工点火那一下）。
     */
    @GameTest(template = PLANT)
    public static void oreGoesInByHopperAndZincIngotsComeOutByHopper(GameTestHelper helper) {
        BlockPos retortPos = new BlockPos(5, 2, 5);
        helper.setBlock(retortPos, LeadSilverModule.ZINC_RETORT.get());
        com.trtr.leadsilver.RetortBlockEntity retort = helper.getBlockEntity(retortPos);
        // ore and reductant from above (the charge hole), fuel from the side (the fire box), ingots out below
        ItemStack calamine = com.trtr.geology.GeoOres.chunk(com.trtr.process.geo.OreType.SMITHSONITE, com.trtr.process.Ores.Grade.MEDIUM);
        calamine.setCount(3);
        HopperBlockEntity oreFeed = hopper(helper, retortPos.above(), Direction.DOWN, calamine, new ItemStack(Items.CHARCOAL, 4));
        HopperBlockEntity fuelFeed = hopper(helper, retortPos.north(), Direction.SOUTH, new ItemStack(Items.CHARCOAL, 12));
        HopperBlockEntity taker = hopper(helper, retortPos.below(), Direction.NORTH);
        // light it once: starting the fire stays a hand's work by design
        retort.ignite();
        for (int second = 0; second < 400 && count(taker, LeadSilverModule.ZINC_INGOT.get()) == 0; second++) {
            step(helper, retortPos.above());
            step(helper, retortPos.north());
            step(helper, retortPos);
            step(helper, retortPos.below());
            if (!retort.isLit()) retort.ignite(); // the fuel hopper keeps it burning; relight between loads
        }
        helper.assertTrue(oreFeed.isEmpty(), "The ore hopper emptied itself into the pot");
        helper.assertTrue(count(taker, LeadSilverModule.ZINC_INGOT.get()) >= 1,
                "Zinc came out below without a player: " + count(taker, LeadSilverModule.ZINC_INGOT.get()));
        helper.succeed();
    }
}
