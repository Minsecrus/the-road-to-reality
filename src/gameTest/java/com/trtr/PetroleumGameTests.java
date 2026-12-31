package com.trtr;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.PetroleumSubstances;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.network.PowerSettlement;
import com.trtr.petroleum.ColumnBlockEntity;
import com.trtr.petroleum.OilWellBlockEntity;
import com.trtr.petroleum.PetroleumBlocks;
import com.trtr.petroleum.PetroleumEntities;
import com.trtr.petroleum.PetroleumModule;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.PetroleumRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 石油链的两条端到端测试（docs/039）。规则的数值由 PetroleumRulesTest 盖住；这里只验流程走通：
 * 钻井—井喷—压井—自喷—分离—储存一条，分馏—裂化—脱硫—点灯一条。设备直接 stepSecond / settled 推进。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class PetroleumGameTests {
    /** 富余的机械功率：ratio = 1。 */
    private static final PowerSettlement.Result FULL = new PowerSettlement.Result(10_000, 3_000, 3_000, 0, 1);

    @SuppressWarnings("unchecked")
    private static <T> T place(GameTestHelper helper, BlockPos pos, BlockState state) {
        helper.setBlock(pos, state);
        Object entity = helper.getBlockEntity(pos);
        if (entity instanceof MechanicalBlockEntity mechanical) mechanical.ensureJoined();
        return (T) entity;
    }

    private static BlockState facing(Block block, Direction direction) {
        return block.defaultBlockState().setValue(MachineBlock.FACING, direction);
    }

    /** 井架下埋一小块油气藏：顶一格盖层，下面一层含气砂岩、两层含油砂岩。 */
    private static void bury(GameTestHelper helper, BlockPos derrick) {
        helper.setBlock(derrick.below(1), Blocks.STONE.defaultBlockState());
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                helper.setBlock(derrick.offset(dx, -2, dz), PetroleumModule.GAS_SANDSTONE.get().defaultBlockState());
                helper.setBlock(derrick.offset(dx, -3, dz), PetroleumModule.OIL_SANDSTONE.get().defaultBlockState());
                helper.setBlock(derrick.offset(dx, -4, dz), PetroleumModule.OIL_SANDSTONE.get().defaultBlockState());
            }
        }
    }

    private static Mixture barite(double mol) {
        return Mixture.of(Heat.AMBIENT_K, com.trtr.chem.LateChemSubstances.BARITE, mol);
    }

    /**
     * 井的一生：重泥浆钻开气顶就是一口受控的自喷井，油走管道进分离器，气顶放出、盐水沉进下面的缸、
     * 油进铁罐。旁边第二口井拿清水当泥浆，一钻穿就井喷，火把一照就烧；snuff（等价于井边放炮）灭火后
     * 灌重泥浆压死，井回到受控。
     */
    @GameTest(template = "yard", timeoutTicks = 600)
    public void oilWell(GameTestHelper helper) {
        // —— 受控的井
        BlockPos head = new BlockPos(4, 5, 4);
        bury(helper, head);
        OilWellBlockEntity well = place(helper, head, facing(PetroleumModule.OIL_DERRICK.get(), Direction.NORTH));
        well.charge(1, PetroleumRules.BLOCKS_PER_BIT, 2000, barite(8)); // 比重 > 1.4：什么油田都压得住
        helper.assertTrue(well.mudDensity() > PetroleumRules.killDensity(well.field()),
                "the weighted mud must out-weigh the formation");
        for (int i = 0; i < 40 && !well.struck(); i++) well.settled(FULL);
        helper.assertTrue(well.struck(), "forty powered seconds must reach the pay at depth 2");
        helper.assertTrue(well.phase() == PetroleumBlocks.WellPhase.FLOWING, "heavy mud means a controlled well, got " + well.phase());
        // 井口管线：分离器、下面的缸、再往东的铁罐
        helper.setBlock(new BlockPos(5, 5, 4), FluidModule.CAST_IRON_PIPE.get().defaultBlockState());
        VesselBlockEntity brineVat = place(helper, new BlockPos(6, 4, 4), FluidModule.block(VesselKind.STONEWARE_VAT).defaultBlockState());
        PetroleumEntities.SeparatorBlockEntity separator = place(helper, new BlockPos(6, 5, 4),
                facing(PetroleumModule.SEPARATOR.get(), Direction.NORTH));
        helper.setBlock(new BlockPos(7, 5, 4), FluidModule.CAST_IRON_PIPE.get().defaultBlockState());
        helper.setBlock(new BlockPos(8, 5, 4), FluidModule.CAST_IRON_PIPE.get().defaultBlockState());
        VesselBlockEntity tank = place(helper, new BlockPos(8, 4, 4), FluidModule.block(VesselKind.IRON_TANK).defaultBlockState());
        for (int i = 0; i < 30; i++) {
            well.settled(FULL);
            separator.stepSecond();
        }
        helper.assertTrue(well.extractedMol() > 0, "the well must produce");
        helper.assertTrue(Oils.volumeMb(Oils.layer(tank.solution())) > 10, "oil must reach the tank, got " + tank.solution());
        helper.assertTrue(tank.solution().waterMb() < 1e-6, "no brine may ride with the oil");
        helper.assertTrue(brineVat.solution().waterMb() > 1, "the brine must drop into the vat below the separator");
        helper.assertTrue(Oils.layer(brineVat.solution()).isEmpty(), "no oil may leave with the water leg");

        // —— 井喷
        BlockPos wild = new BlockPos(4, 5, 12);
        bury(helper, wild);
        OilWellBlockEntity gusher = place(helper, wild, facing(PetroleumModule.OIL_DERRICK.get(), Direction.NORTH));
        gusher.charge(1, PetroleumRules.BLOCKS_PER_BIT, 2000, Mixture.empty(Heat.AMBIENT_K)); // 清水压不住
        for (int i = 0; i < 40 && !gusher.struck(); i++) gusher.settled(FULL);
        helper.assertTrue(gusher.phase() == PetroleumBlocks.WellPhase.BLOWING, "water for mud means a blowout, got " + gusher.phase());
        helper.setBlock(new BlockPos(6, 5, 12), Blocks.TORCH.defaultBlockState());
        gusher.settled(FULL);
        helper.assertTrue(gusher.phase() == PetroleumBlocks.WellPhase.BURNING, "a torch by the gusher must light it");
        // 泥浆灌不进着火的井：先灭火（测试直接调 snuff，世界里由井边的爆炸触发）
        gusher.snuff();
        helper.assertTrue(gusher.phase() == PetroleumBlocks.WellPhase.BLOWING, "snuffed back to a cold blowout");
        gusher.fill(Solution.of(500, Mixture.empty(Heat.AMBIENT_K), barite(10), Heat.AMBIENT_K));
        helper.assertTrue(gusher.phase() == PetroleumBlocks.WellPhase.FLOWING || gusher.phase() == PetroleumBlocks.WellPhase.DEAD,
                "enough heavy mud kills the well, got " + gusher.phase());
        helper.succeed();
    }

    /**
     * 炼制：塔一次切出几段（蜡、柴油与润滑油、煤油带着硫、汽油），沥青留在釜底；柴油段在裂化釜里断成
     * 汽油和烯烃气；含硫的煤油点灯冒烟，加氢脱硫后点得干净；燃油喷嘴把油雾喂进点着的锅炉。
     */
    @GameTest(template = "yard", timeoutTicks = 600)
    public void refining(GameTestHelper helper) {
        // —— 分馏塔：釜 + 六节板，篝火在下
        helper.setBlock(new BlockPos(1, 1, 1), Blocks.SMOOTH_STONE.defaultBlockState());
        helper.setBlock(new BlockPos(1, 2, 1), Blocks.CAMPFIRE.defaultBlockState());
        ColumnBlockEntity reboiler = place(helper, new BlockPos(1, 3, 1), facing(PetroleumModule.COLUMN_REBOILER.get(), Direction.NORTH));
        ColumnBlockEntity[] trays = new ColumnBlockEntity[8];
        for (int i = 0; i < 8; i++) {
            trays[i] = place(helper, new BlockPos(1, 4 + i, 1), facing(PetroleumModule.COLUMN_TRAY.get(), Direction.NORTH));
        }
        PetroleumRules.Field field = new PetroleumRules.Field(PetroleumRules.Character.PARAFFINIC, 0.105, 0, 0.02, 0);
        reboiler.fill(Oils.of(field.crude(20, Heat.AMBIENT_K)));
        for (int i = 0; i < 120; i++) reboiler.stepSecond();
        helper.assertTrue(reboiler.pot().solutes().amountOf(PetroleumSubstances.BITUMEN) > 0, "bitumen stays in the bottoms");
        int petrol = trayOf(trays, Oils.OCTANE);
        int kerosene = trayOf(trays, Oils.DODECANE);
        int gasOil = trayOf(trays, Oils.HEXADECANE);
        helper.assertTrue(petrol > kerosene && kerosene > gasOil,
                "the cuts must stack by boiling point, got petrol " + petrol + ", kerosene " + kerosene + ", gas oil " + gasOil);
        helper.assertTrue(trayOf(trays, PetroleumSubstances.BENZOTHIOPHENE) == kerosene,
                "the sulfur rides with the kerosene: the column cannot take it out");

        // —— 裂化：柴油段进火上的铁釜，断成汽油；烯烃气放走（真实装置接储气柜）
        helper.setBlock(new BlockPos(4, 1, 1), Blocks.SMOOTH_STONE.defaultBlockState());
        helper.setBlock(new BlockPos(4, 2, 1), Blocks.CAMPFIRE.defaultBlockState());
        PetroleumEntities.CrackingStillBlockEntity still = place(helper, new BlockPos(4, 3, 1),
                facing(PetroleumModule.CRACKING_STILL.get(), Direction.NORTH));
        still.fill(Oils.of(Mixture.of(Heat.AMBIENT_K, Oils.HEXADECANE, 3))); // 879 mB：装得进 1000 mB 的釜
        for (int i = 0; i < 60; i++) still.stepSecond();
        helper.assertTrue(still.charge().amountOf(Oils.OCTANE) > 2.5, "cracking must give petrol, got " + still.charge());
        helper.assertTrue(still.charge().amountOf(Oils.HEXADECANE) < 1e-6, "the gas oil must be gone");
        helper.assertTrue(still.charge().amountOf(PetroleumSubstances.ETHYLENE) < 1e-6, "the olefins leave as gas");

        // —— 加氢脱硫：含硫煤油 + 氢，硫走成硫化氢，油里多出乙苯
        helper.setBlock(new BlockPos(7, 1, 1), Blocks.SMOOTH_STONE.defaultBlockState());
        helper.setBlock(new BlockPos(7, 2, 1), Blocks.CAMPFIRE.defaultBlockState());
        PetroleumEntities.HydrotreaterBlockEntity treater = place(helper, new BlockPos(7, 3, 1),
                facing(PetroleumModule.HYDROTREATER.get(), Direction.NORTH));
        Mixture sour = Mixture.of(Heat.AMBIENT_K, Oils.DODECANE, 4).plus(PetroleumSubstances.BENZOTHIOPHENE, 0.4); // 957 mB
        helper.assertTrue(!PetroleumRules.lampKerosene(sour), "sour kerosene is no lamp oil");
        treater.fill(Oils.of(sour));
        treater.receiveGas(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.HYDROGEN, 10));
        for (int i = 0; i < 60; i++) treater.stepSecond();
        helper.assertTrue(treater.charge().amountOf(PetroleumSubstances.BENZOTHIOPHENE) < 1e-6, "the sulfur must be gone");
        helper.assertTrue(treater.charge().amountOf(PetroleumSubstances.ETHYLBENZENE) > 0.3, "ethylbenzene is what remains of it");
        helper.assertTrue(Math.abs(treater.hydrogenMol() - (10 - 3 * 0.4)) < 1e-6, "three hydrogen per sulfur");
        helper.assertTrue(PetroleumRules.lampKerosene(treater.charge()), "hydrotreated kerosene is lamp oil");

        // —— 煤油灯：加油、点火、烧起来
        PetroleumEntities.KeroseneBurnerBlockEntity lamp = place(helper, new BlockPos(4, 1, 4),
                facing(PetroleumModule.KEROSENE_LAMP.get(), Direction.NORTH)
                        .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT, false));
        net.minecraft.world.item.ItemStack jar = new net.minecraft.world.item.ItemStack(FluidModule.item(VesselKind.GLAZED_JAR));
        FluidItems.setContent(jar, Oils.of(Mixture.of(Heat.AMBIENT_K, Oils.DODECANE, 1.07))); // 约 250 mB
        FakeHands.use(helper, lamp, jar);
        helper.assertTrue(lamp.fuelMb() > 100, "the lamp must take the kerosene, got " + lamp.fuelMb());
        FakeHands.use(helper, lamp, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH));
        helper.assertTrue(helper.getBlockState(new BlockPos(4, 1, 4))
                .getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT), "the lamp must light");
        double before = lamp.fuelMb();
        for (int i = 0; i < 90; i++) lamp.stepSecond();
        helper.assertTrue(lamp.fuelMb() < before, "a burning lamp eats its oil");

        // —— 燃油进锅炉：喷嘴旁边一座点着的锅炉收油雾
        BlockPos boilerPos = new BlockPos(7, 1, 4);
        com.trtr.ironworks.BoilerBlockEntity boiler = place(helper, boilerPos,
                com.trtr.ironworks.IronworksModule.STEEL_BOILER.get().defaultBlockState());
        boiler.boiler().addWater(3000, false);
        boiler.boiler().addFuel(3e6);
        boiler.boiler().ignite();
        boiler.setChanged();
        PetroleumEntities.OilBurnerBlockEntity burner = place(helper, new BlockPos(8, 1, 4),
                facing(PetroleumModule.OIL_BURNER.get(), Direction.WEST));
        burner.fill(Oils.of(Mixture.of(Heat.AMBIENT_K, Oils.HEXADECANE, 2)));
        double fuelBefore = Oils.volumeMb(burner.fuel());
        for (int i = 0; i < 20; i++) {
            boiler.stepSecond();
            burner.stepSecond();
        }
        helper.assertTrue(Oils.volumeMb(burner.fuel()) < fuelBefore - 1, "the lit boiler must take the oil mist");
        helper.succeed();
    }

    private static int trayOf(ColumnBlockEntity[] trays, com.trtr.chem.Substance substance) {
        for (int index = trays.length - 1; index >= 0; index--) {
            if (trays[index].holdup().amountOf(substance) > 1e-9) return index;
        }
        return -1;
    }

    /** 假手：直接走设备的 wants/use，与方块右键同一段代码。 */
    private static final class FakeHands {
        static void use(GameTestHelper helper, Object device, net.minecraft.world.item.ItemStack held) {
            if (!(device instanceof PetroleumBlocks.Device target) || held == null) return;
            var player = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(helper.getLevel());
            if (target.wants(held)) target.use(player, net.minecraft.world.InteractionHand.MAIN_HAND, held);
        }
    }
}
