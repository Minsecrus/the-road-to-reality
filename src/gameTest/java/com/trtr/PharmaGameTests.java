package com.trtr;

import com.trtr.chem.ChemWorksSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.OrganicSubstances;
import com.trtr.chem.PharmaSubstances;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.life.LifeModule;
import com.trtr.organic.OrganicModule;
import com.trtr.organic.WoodRetortBlockEntity;
import com.trtr.pharma.FermenterBlockEntity;
import com.trtr.pharma.PharmaModule;
import com.trtr.process.MedicineRules;
import com.trtr.synthesis.SynthesisModule;
import com.trtr.synthesis.TubeFurnaceBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 药一章的接线测试（docs/050）。两条端到端：
 * 木醋液里的醋酸 → 乙烯酮 → 乙酸酐 → 阿司匹林，再顺着染料厂那条链做出磺胺；
 * 发酵罐没有冷源就把自己烧坏，有冰窖才长出青霉素，浓缩后结晶刮成一支。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class PharmaGameTests {
    private static VesselBlockEntity vessel(GameTestHelper helper, BlockPos pos, VesselKind kind) {
        helper.setBlock(pos, FluidModule.block(kind));
        return helper.getBlockEntity(pos);
    }

    private static Mixture mix(Substance substance, double moles) {
        return Mixture.of(Heat.AMBIENT_K, substance, moles);
    }

    private static void run(VesselBlockEntity vessel, int seconds) {
        for (int i = 0; i < seconds; i++) vessel.stepSecond();
    }

    /** 溶液里、悬浮着、沉了底的都算做出来了。 */
    private static double made(VesselBlockEntity vessel, Substance substance) {
        return vessel.solution().solutes().amountOf(substance) + vessel.solution().suspended().amountOf(substance)
                + vessel.sediment().amountOf(substance);
    }

    /** 木醋液里的醋酸经乙烯酮成酐，乙酰上水杨酸是阿司匹林；苯胺那头走到磺胺。 */
    @GameTest(template = "empty", timeoutTicks = 800)
    public static void woodVinegarBecomesAspirinAndTheDyeChainBecomesSulfanilamide(GameTestHelper helper) {
        ServerPlayer player = TestPlayers.mock(helper);

        // 木干馏釜：木醋液里现在有醋酸（docs/050 第一节）。
        BlockPos retortAt = new BlockPos(1, 2, 1);
        helper.setBlock(retortAt.below(), Blocks.CAMPFIRE);
        helper.setBlock(retortAt, OrganicModule.WOOD_RETORT.get());
        WoodRetortBlockEntity retort = helper.getBlockEntity(retortAt);
        helper.setBlock(retortAt.east(), FluidModule.CONDENSER.get());
        VesselBlockEntity receiver = vessel(helper, retortAt.east().below(), VesselKind.LARGE_BARREL);
        retort.use(player, InteractionHand.MAIN_HAND, new ItemStack(Items.OAK_LOG, WoodRetortBlockEntity.CAPACITY_LOGS));
        for (int i = 0; i < 600 && retort.charcoal() == 0; i++) retort.stepSecond();
        double acetic = receiver.solution().solutes().amountOf(PharmaSubstances.ACETIC_ACID);
        helper.assertTrue(acetic > 5, "The pyroligneous liquor carries acetic acid: " + acetic);

        // 管式炉：炉子烧上来的路上穿过 700～750 ℃ 的窗口，醋酸蒸气裂解成乙烯酮；
        // 炉口那一面的吸收塔里装着醋酸，乙烯酮进去就成酐。
        BlockPos tubeAt = new BlockPos(5, 2, 3);
        helper.setBlock(tubeAt.below(), Blocks.BLAST_FURNACE.defaultBlockState().setValue(AbstractFurnaceBlock.LIT, true));
        helper.setBlock(tubeAt, SynthesisModule.TUBE_FURNACE.get());
        TubeFurnaceBlockEntity tube = helper.getBlockEntity(tubeAt);
        tube.add(mix(com.trtr.chem.ElectricSubstances.TRICALCIUM_PHOSPHATE, 1)); // 料舟里的磷酸盐，催化剂，不消耗
        VesselBlockEntity tower = vessel(helper, tubeAt.north(), VesselKind.ABSORPTION_TOWER);
        tower.fill(Solution.of(400, mix(PharmaSubstances.ACETIC_ACID, 12), Heat.AMBIENT_K));
        for (int i = 0; i < 150; i++) {
            tube.receiveGas(mix(PharmaSubstances.ACETIC_ACID, 1));
            tube.stepSecond();
            tower.stepSecond();
        }
        double anhydride = made(tower, PharmaSubstances.ACETIC_ANHYDRIDE);
        helper.assertTrue(anhydride > 0.5, "Ketene closes to the anhydride in the tower: " + anhydride
                + " at " + Math.round(tube.temperatureK()) + " K");
        helper.assertTrue(tube.charge().contains(com.trtr.chem.ElectricSubstances.TRICALCIUM_PHOSPHATE), "The catalyst is not used up");

        // 阿司匹林：水杨酸 + 乙酸酐 + 一滴硫酸，水浴上 353～373 K；结晶刮出来有名字。
        BlockPos aspirinAt = new BlockPos(1, 2, 5);
        helper.setBlock(aspirinAt.below(), Blocks.CAMPFIRE);
        VesselBlockEntity aspirinVat = vessel(helper, aspirinAt, VesselKind.STONEWARE_VAT);
        aspirinVat.fill(Solution.of(600, mix(OrganicSubstances.SALICYLIC_ACID, 3)
                .plus(PharmaSubstances.ACETIC_ANHYDRIDE, 3).plus(FluidSubstances.SULFURIC_ACID, 0.2), Heat.AMBIENT_K));
        run(aspirinVat, 120);
        helper.assertTrue(made(aspirinVat, PharmaSubstances.ASPIRIN) > 2.5,
                "Aspirin comes out of the vat: " + made(aspirinVat, PharmaSubstances.ASPIRIN));
        // 浑液放进沉降池落底，刮出来才有名字（和染料那一章一个规矩）。
        VesselBlockEntity settling = vessel(helper, new BlockPos(1, 2, 7), VesselKind.SETTLING_TANK);
        settling.fill(aspirinVat.drain(2000));
        run(settling, 120);
        ItemStack packet = settling.scrape();
        helper.assertTrue(packet.is(PharmaModule.ASPIRIN.get()), "The crystals have a name: " + packet
                + " from " + settling.sediment().asMap());

        // 乙酰苯胺：苯胺和醋酸在火上回流。
        BlockPos anilineAt = new BlockPos(3, 2, 5);
        helper.setBlock(anilineAt.below(), Blocks.CAMPFIRE);
        VesselBlockEntity acetVat = vessel(helper, anilineAt, VesselKind.STONEWARE_VAT);
        acetVat.fill(Solution.of(400, mix(OrganicSubstances.ANILINE, 2)
                .plus(PharmaSubstances.ACETIC_ACID, 2), Heat.AMBIENT_K));
        run(acetVat, 60);
        helper.assertTrue(made(acetVat, PharmaSubstances.ACETANILIDE) > 1.5,
                "Acetanilide: " + made(acetVat, PharmaSubstances.ACETANILIDE));

        // 氯磺化：乙酰苯胺和一块炭装进料舟，底下不生火；三氧化硫和干氯化氢进来，
        // 氯磺酸就地成、就地把它磺上氯。粗磺酰氯留在舟里。
        BlockPos coldTube = new BlockPos(5, 2, 7);
        helper.setBlock(coldTube, SynthesisModule.TUBE_FURNACE.get());
        TubeFurnaceBlockEntity cold = helper.getBlockEntity(coldTube);
        cold.add(mix(com.trtr.chem.TRTRSubstances.CARBON, 2).plus(PharmaSubstances.ACETANILIDE, 2));
        // 气只通够用的量：多通的氯磺酸留在舟里，一碰水就是一舟硫酸，下一步的氨全被它吃掉。
        for (int i = 0; i < 5; i++) {
            cold.receiveGas(mix(FluidSubstances.SULFUR_TRIOXIDE, 1).plus(FluidSubstances.HYDROCHLORIC_ACID, 1));
            cold.stepSecond();
        }
        double sulfonyl = cold.charge().amountOf(PharmaSubstances.ACETSULFANILYL_CHLORIDE);
        helper.assertTrue(sulfonyl > 1.5, "A cold packed tube chlorosulfonates: " + cold.charge().asMap()
                + " at " + Math.round(cold.temperatureK()) + " K");

        // 同样一份料沾了水就全完：氯磺酸先水解回硫酸。
        VesselBlockEntity wet = vessel(helper, new BlockPos(5, 2, 5), VesselKind.STONEWARE_VAT);
        wet.fill(Solution.of(500, mix(PharmaSubstances.ACETANILIDE, 2)
                .plus(PharmaSubstances.CHLOROSULFONIC_ACID, 4), Heat.AMBIENT_K));
        run(wet, 20);
        helper.assertTrue(made(wet, PharmaSubstances.CHLOROSULFONIC_ACID) < 1e-6
                && made(wet, PharmaSubstances.ACETSULFANILYL_CHLORIDE) < 1e-6,
                "Water hydrolyses the acid away: " + wet.solution().solutes().asMap());

        // 舟里的那包刮出来，投进装着冷氨水的缸：氨解 → 稀酸里回流水解，磺胺结晶。
        Mixture crude = cold.charge();
        BlockPos amideAt = new BlockPos(9, 2, 5);
        VesselBlockEntity amide = vessel(helper, amideAt, VesselKind.STONEWARE_VAT);
        // 氨水给足：舟里带过来的酸先吃掉一截，剩下的才轮到磺酰氯。
        amide.fill(Solution.of(1500, mix(FluidSubstances.AMMONIA, 20), Heat.AMBIENT_K));
        amide.addSolids(crude);
        run(amide, 20);
        helper.assertTrue(made(amide, PharmaSubstances.ACETSULFANILAMIDE) > 1.0,
                "Cold ammonia gives the amide: " + amide.solution().solutes().asMap() + " / " + amide.sediment().asMap());

        // 稀盐酸要给足：先中和掉剩下的氨，多出来的才是水解的催化剂。
        helper.setBlock(amideAt.below(), Blocks.CAMPFIRE);
        amide.fill(Solution.of(1000, mix(FluidSubstances.HYDROCHLORIC_ACID, 18), Heat.AMBIENT_K));
        run(amide, 180);
        double sulfa = made(amide, PharmaSubstances.SULFANILAMIDE);
        helper.assertTrue(sulfa > 1.0, "Refluxed in dilute acid it is sulfanilamide: " + sulfa
                + " / " + amide.solution().solutes().asMap() + " / " + amide.sediment().asMap());
        helper.succeed();
    }

    /** 发酵罐：灭菌、放凉、接种；没有冷源烧坏，有冰窖长出青霉素；浓缩结晶刮成一支。 */
    @GameTest(template = "empty", timeoutTicks = 900)
    public static void theFermenterGrowsPenicillinOnlyWhenItIsKeptCold(GameTestHelper helper) {
        ServerPlayer player = TestPlayers.mock(helper);
        BlockPos at = new BlockPos(3, 2, 3);
        helper.setBlock(at, PharmaModule.FERMENTER.get());
        FermenterBlockEntity vat = helper.getBlockEntity(at);

        charge(helper, vat, player);
        helper.setBlock(at.below(), Blocks.CAMPFIRE);
        for (int i = 0; i < 300 && vat.phase() != FermenterBlockEntity.Phase.STERILE; i++) vat.stepSecond();
        helper.assertTrue(vat.phase() == FermenterBlockEntity.Phase.STERILE, "Boiled long enough: " + vat.phase());

        helper.setBlock(at.below(), Blocks.STONE);
        for (int i = 0; i < 1500 && vat.broth().temperatureK() > MedicineRules.SEED_K; i++) vat.stepSecond(); // a full tank, nothing but air round it
        helper.assertTrue(vat.broth().temperatureK() <= MedicineRules.SEED_K,
                "It cools to seeding heat: " + Math.round(vat.broth().temperatureK()));

        // 没有冷源：代谢的热把罐子捂热，杂菌长得比霉快，先占满罐子。
        vat.use(player, InteractionHand.MAIN_HAND, new ItemStack(PharmaModule.MOULD_CULTURE.get()));
        helper.assertTrue(vat.phase() == FermenterBlockEntity.Phase.GROWING, "Seeded: " + vat.phase());
        for (int i = 0; i < 4 * MedicineRules.GROW_SECONDS && vat.phase() == FermenterBlockEntity.Phase.GROWING; i++) vat.stepSecond();
        helper.assertTrue(vat.phase() == FermenterBlockEntity.Phase.SPOILED,
                "With no cooling the spoilers win the tank: " + vat.phase());

        // 砌一间冰窖，换一台罐重来一炉。
        helper.setBlock(at.east(), Blocks.PACKED_ICE);
        helper.setBlock(at.west(), Blocks.PACKED_ICE);
        helper.setBlock(at, Blocks.AIR);
        helper.setBlock(at, PharmaModule.FERMENTER.get());
        vat = helper.getBlockEntity(at);
        helper.assertTrue(vat.phase() == FermenterBlockEntity.Phase.CHARGING, "A fresh tank: " + vat.phase());
        helper.assertTrue(vat.coldStore(), "The ice house counts as cold");
        charge(helper, vat, player);
        helper.setBlock(at.below(), Blocks.CAMPFIRE);
        for (int i = 0; i < 300 && vat.phase() != FermenterBlockEntity.Phase.STERILE; i++) vat.stepSecond();
        helper.setBlock(at.below(), Blocks.STONE);
        for (int i = 0; i < 120 && vat.phase() == FermenterBlockEntity.Phase.STERILE
                && vat.broth().temperatureK() > MedicineRules.SEED_K; i++) {
            vat.stepSecond();
        }
        vat.use(player, InteractionHand.MAIN_HAND, new ItemStack(PharmaModule.MOULD_CULTURE.get()));
        for (int i = 0; i < 4 * MedicineRules.GROW_SECONDS && vat.phase() == FermenterBlockEntity.Phase.GROWING; i++) {
            vat.stepSecond();
        }
        helper.assertTrue(vat.phase() == FermenterBlockEntity.Phase.DONE, "Beside the ice it finishes: " + vat.phase());
        double grown = vat.broth().solutes().amountOf(PharmaSubstances.PENICILLIN);
        double wanted = MedicineRules.penicillinMol(MedicineRules.FEED_PER_BATCH * MedicineRules.STARCH_MOL_PER_FEED);
        helper.assertTrue(grown > wanted * 0.9, "A batch grows about " + wanted + " mol: " + grown);

        // 提取：培养液进蒸发锅，不生火晾着浓缩，青霉素结晶出来刮成一支。
        VesselBlockEntity pan = vessel(helper, new BlockPos(6, 2, 3), VesselKind.EVAPORATING_PAN);
        pan.fill(vat.drain(1000));
        for (int i = 0; i < 60 && pan.sediment().amountOf(PharmaSubstances.PENICILLIN) < PharmaModule.PENICILLIN_MOL; i++) {
            pan.evaporate(10, false);
            pan.stepSecond();
        }
        helper.assertTrue(pan.sediment().amountOf(PharmaSubstances.PENICILLIN) >= PharmaModule.PENICILLIN_MOL,
                "It crystallises as the water goes: " + pan.sediment().asMap());
        ItemStack vial = pan.scrape();
        helper.assertTrue(vial.is(PharmaModule.PENICILLIN.get()), "A vial with a name: " + vial);

        // 热了就毁掉：同样一份培养液架在火上，青霉素水解成废物。
        VesselBlockEntity hot = vessel(helper, new BlockPos(8, 2, 3), VesselKind.STONEWARE_VAT);
        helper.setBlock(new BlockPos(8, 1, 3), Blocks.CAMPFIRE);
        hot.fill(vat.drain(800));
        run(hot, 60);
        helper.assertTrue(made(hot, PharmaSubstances.PENICILLIN) < 1e-6,
                "Heat opens the ring: " + hot.solution().solutes().asMap());
        helper.succeed();
    }

    /** 像玩家那样配一炉：两桶水、八份面粉、一份硫酸铵、一块滤布。 */
    private static void charge(GameTestHelper helper, FermenterBlockEntity vat, ServerPlayer player) {
        for (int i = 0; i < 2; i++) {
            vat.use(player, InteractionHand.MAIN_HAND, new ItemStack(Items.WATER_BUCKET));
        }
        vat.use(player, InteractionHand.MAIN_HAND,
                new ItemStack(LifeModule.FLOUR.get(), MedicineRules.FEED_PER_BATCH));
        vat.use(player, InteractionHand.MAIN_HAND,
                new ItemStack(LifeModule.AMMONIUM_SULFATE.get(), MedicineRules.NUTRIENT_SALT_PER_BATCH));
        vat.use(player, InteractionHand.MAIN_HAND, new ItemStack(FluidModule.FILTER_CLOTH.get()));
        helper.assertTrue(vat.charged(), "A batch is charged: " + vat.broth());
        helper.assertTrue(vat.broth().solutes().amountOf(ChemWorksSubstances.AMMONIUM_SULFATE) > 0,
                "The nitrogen went in: " + vat.broth().solutes().asMap());
    }

    /** 药效保质期：青霉素常温一个月失效，玩家和医馆都拒用过期药，新鲜药照常起效；冷却塔也能给发酵罐降温长成青霉素。 */
    @GameTest(template = "empty", timeoutTicks = 400)
    public static void medicineExpiresInWarmthAndCoolingTowerChillsFermenter(GameTestHelper helper) {
        var level = helper.getLevel();
        ItemStack fresh = new ItemStack(PharmaModule.PENICILLIN.get());
        com.trtr.life.Perishables.stamp(fresh, level);
        helper.assertTrue(!com.trtr.life.Perishables.spoiled(fresh, level)
                && com.trtr.life.Perishables.daysLeft(fresh, com.trtr.life.Perishables.today(level)) >= 25, "Fresh penicillin is active");

        ItemStack expired = fresh.copy();
        expired.set(com.trtr.life.LifeModule.MADE_DAY.get(), com.trtr.life.Perishables.today(level) - 45);
        helper.assertTrue(com.trtr.life.Perishables.spoiled(expired, level), "45-day warm penicillin is expired");

        // 受伤玩家吃过期青霉素被拒且不消耗；新鲜的照常生效。
        ServerPlayer injured = TestPlayers.survivor(helper, "pharma-patient");
        injured.setHealth(6.0F);
        injured.setItemInHand(InteractionHand.MAIN_HAND, expired.copy());
        var rejected = expired.getItem().use(level, injured, InteractionHand.MAIN_HAND);
        helper.assertTrue(!rejected.getResult().consumesAction() && injured.getMainHandItem().getCount() == 1, "Expired penicillin is refused");
        injured.setItemInHand(InteractionHand.MAIN_HAND, fresh.copy());
        var taken = fresh.getItem().use(level, injured, InteractionHand.MAIN_HAND);
        helper.assertTrue(taken.getResult().consumesAction(), "Fresh penicillin is accepted");
        injured.discard();

        // 医馆跳过过期青霉素，只用新鲜的。
        SettlerGameTests.floor(helper, Blocks.STONE);
        var owner = SettlerGameTests.player(helper, "clinic-owner");
        var settlement = SettlerGameTests.settlement(helper, owner);
        var patient = SettlerGameTests.settler(helper, settlement);
        patient.setOffWorkDays(3);
        SettlerGameTests.stock(helper, expired.copy());
        helper.assertTrue(com.trtr.pharma.Clinic.treat(level, patient, true) == 0 && patient.offWorkDays() == 3, "Clinic skips expired medicine");
        SettlerGameTests.stock(helper, fresh.copy());
        helper.assertTrue(com.trtr.pharma.Clinic.treat(level, patient, true) == 3 && patient.offWorkDays() == 0, "Clinic uses fresh penicillin");

        // 发酵罐紧挨湿冷却塔：冷却塔经 WasteHeat.chill 接走代谢热，罐温不破上限并长出青霉素。
        ServerPlayer brewer = TestPlayers.mock(helper);
        BlockPos vatPos = new BlockPos(5, 2, 5);
        BlockPos towerBase = vatPos.east();
        helper.setBlock(towerBase.below(), Blocks.WATER);
        helper.setBlock(towerBase, com.trtr.heat.HeatModule.COOLING_TOWER.get());
        helper.setBlock(towerBase.above(), com.trtr.heat.HeatModule.COOLING_TOWER.get());
        com.trtr.heat.CoolingTower tower = helper.getBlockEntity(towerBase);
        tower.stepSecond();
        helper.setBlock(vatPos, PharmaModule.FERMENTER.get());
        FermenterBlockEntity vat = helper.getBlockEntity(vatPos);
        helper.assertTrue(vat.waterJacket() && !vat.coldStore(), "Wet cooling tower counts as jacket cooling");
        charge(helper, vat, brewer);
        helper.setBlock(vatPos.below(), Blocks.CAMPFIRE);
        for (int i = 0; i < 300 && vat.phase() != FermenterBlockEntity.Phase.STERILE; i++) vat.stepSecond();
        helper.setBlock(vatPos.below(), Blocks.STONE);
        for (int i = 0; i < 200 && vat.broth().temperatureK() > MedicineRules.SEED_K; i++) {
            vat.stepSecond();
            tower.stepSecond();
        }
        vat.use(brewer, InteractionHand.MAIN_HAND, new ItemStack(PharmaModule.MOULD_CULTURE.get()));
        double evaporated = 0;
        for (int i = 0; i < 4 * MedicineRules.GROW_SECONDS && vat.phase() == FermenterBlockEntity.Phase.GROWING; i++) {
            vat.stepSecond();
            tower.stepSecond();
            evaporated += tower.evaporating();
        }
        helper.assertTrue(vat.phase() == FermenterBlockEntity.Phase.DONE && evaporated > 0,
                "Cooling tower kept the fermenter cool (" + vat.phase() + ") and evaporated " + evaporated + " mB");
        SettlerGameTests.finish(helper, settlement);
    }
}
