package com.trtr;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Heat;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.PetroleumSubstances;
import com.trtr.chem.PolymerSubstances;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Composition;
import com.trtr.engine.Tyres;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.fluid.VesselKind;
import com.trtr.network.PowerSettlement;
import com.trtr.polymer.CalenderBlockEntity;
import com.trtr.polymer.ExtruderBlockEntity;
import com.trtr.polymer.PolymerEntities;
import com.trtr.polymer.PolymerModule;
import com.trtr.power.MachineBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 聚合物链的两条端到端测试（docs/046）。数值由 PolymerRulesTest 盖住；这里只验流程走通：
 * 胶乳—酸凝—压延—硫化—轮胎一条，聚合釜—挤出—电缆与薄膜、塑料罐装酸一条。设备直接 stepSecond / settled 推进。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class PolymerGameTests {
    private static final PowerSettlement.Result FULL = new PowerSettlement.Result(10_000, 5_000, 5_000, 0, 1);

    private static void steps(com.trtr.petroleum.PetroleumBlocks.Device device, int seconds) {
        for (int i = 0; i < seconds; i++) device.stepSecond();
    }

    private static net.neoforged.neoforge.common.util.FakePlayer player(GameTestHelper helper) {
        var player = new net.neoforged.neoforge.common.util.FakePlayer(helper.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "polymer-test"));
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.getInventory().selected = 8;
        var origin = net.minecraft.world.phys.Vec3.atCenterOf(helper.absolutePos(new BlockPos(4, 4, 4)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    /** 像玩家那样对方块用一下手里的东西（织机的装纱和取布）。 */
    private static void use(GameTestHelper helper, net.neoforged.neoforge.common.util.FakePlayer player,
            ItemStack held, BlockPos pos) {
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, held);
        BlockPos absolute = helper.absolutePos(pos);
        var hit = new net.minecraft.world.phys.BlockHitResult(
                net.minecraft.world.phys.Vec3.atCenterOf(absolute), Direction.UP, absolute, false);
        var state = helper.getBlockState(pos);
        var result = state.useItemOn(held, helper.getLevel(), player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
        if (result == net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) {
            state.useWithoutItem(helper.getLevel(), player, hit);
        }
    }

    private static int count(net.neoforged.neoforge.common.util.FakePlayer player, net.minecraft.world.item.Item item) {
        return player.getInventory().items.stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    /**
     * 天然橡胶的一生：胶乳滴了酸在沉降池里凝成生胶、刮出来；压延成片；
     * 片和硫黄在夹层锅里硫化成软胶，加够炭黑就是胎面料；轮胎真的登记在车的轮胎表里。
     */
    @GameTest(template = "yard", timeoutTicks = 400)
    public void rubberChain(GameTestHelper helper) {
        // 1. 酸凝与沉降
        BlockPos vatPos = new BlockPos(2, 2, 2);
        helper.setBlock(vatPos, FluidModule.block(VesselKind.SETTLING_TANK));
        VesselBlockEntity vat = helper.getBlockEntity(vatPos);
        vat.fill(Solution.of(800, Mixture.of(Heat.AMBIENT_K, PolymerSubstances.LATEX_RUBBER, 6)
                .plus(FluidSubstances.SULFURIC_ACID, 1), Heat.AMBIENT_K));
        for (int i = 0; i < 120; i++) vat.stepSecond();
        ItemStack scraped = vat.scrape();
        helper.assertTrue(scraped.is(PolymerModule.RUBBER_COAGULUM.get()),
                "acid must curdle the latex into coagulum, got " + scraped);

        // 2. 压延成片，再贴布
        BlockPos rolls = new BlockPos(4, 2, 2);
        helper.setBlock(rolls, PolymerModule.CALENDER.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        CalenderBlockEntity calender = helper.getBlockEntity(rolls);
        helper.assertTrue(calender.insertItem(new ItemStack(PolymerModule.RUBBER_COAGULUM.get()), false), "the rolls take coagulum");
        for (int i = 0; i < 8; i++) calender.settled(FULL);
        ItemStack sheet = calender.extractItem(64, false);
        helper.assertTrue(sheet.is(PolymerModule.RUBBER_SHEET.get()), "the rolls turn coagulum into sheet, got " + sheet);
        helper.assertTrue(calender.insertItem(sheet.copyWithCount(1), false), "sheet goes back in");
        helper.assertTrue(calender.insertItem(new ItemStack(com.trtr.life.LifeModule.CLOTH.get()), false), "with cloth");
        for (int i = 0; i < 8; i++) calender.settled(FULL);
        helper.assertTrue(calender.extractItem(64, false).is(PolymerModule.RUBBERISED_FABRIC.get()),
                "sheet on cloth is rubberised fabric");

        // 3. 硫化：2% 以下的硫怎么保温都不熟；配好硫和炭黑出胎面料
        BlockPos panPos = new BlockPos(6, 3, 2);
        helper.setBlock(panPos.below(), Blocks.CAMPFIRE.defaultBlockState());
        helper.setBlock(panPos, PolymerModule.VULCANISING_PAN.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        PolymerEntities.VulcanisingPanBlockEntity pan = helper.getBlockEntity(panPos);
        pan.insertItem(new ItemStack(PolymerModule.RUBBER_SHEET.get()), false);
        steps(pan, 80);
        helper.assertTrue(pan.extractItem(64, false).isEmpty(), "without sulfur the pan cures nothing");
        pan.insertItem(FluidItems.crystals(Mixture.of(Heat.AMBIENT_K, IronworksChemistry.SULFUR, 0.13)), false);
        pan.insertItem(new ItemStack(PolymerModule.CARBON_BLACK.get()), false);
        pan.insertItem(new ItemStack(PolymerModule.CARBON_BLACK.get()), false);
        steps(pan, 60);
        ItemStack cured = pan.extractItem(64, false);
        helper.assertTrue(cured.is(PolymerModule.REINFORCED_RUBBER.get()),
                "sulfur and black at the cure window give tread stock, got " + cured);

        // 4. 丁苯：带水的釜里丁二烯配苯乙烯共聚出碎胶；同一口锅配硫加炭黑，熟出记着自己胶种的胎面料
        BlockPos sbrPos = new BlockPos(2, 3, 6);
        helper.setBlock(sbrPos.below(), Blocks.CAMPFIRE.defaultBlockState());
        helper.setBlock(sbrPos, PolymerModule.AUTOCLAVE.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        PolymerEntities.AutoclaveBlockEntity sbrPot = helper.getBlockEntity(sbrPos);
        sbrPot.fillWater(com.trtr.process.PolymerRules.AUTOCLAVE_WATER_MB);
        sbrPot.inject(Mixture.of(Heat.AMBIENT_K, PetroleumSubstances.BUTADIENE, 6)
                .plus(PolymerSubstances.STYRENE, 1).plus(TRTRSubstances.OXYGEN, 0.05));
        steps(sbrPot, 80);
        ItemStack crumb = sbrPot.extractItem(64, false);
        helper.assertTrue(crumb.is(PolymerModule.SBR_RUBBER.get()),
                "butadiene and styrene in the water pot make SBR crumb, got " + crumb);
        pan.insertItem(crumb.copyWithCount(1), false);
        pan.insertItem(FluidItems.crystals(Mixture.of(Heat.AMBIENT_K, IronworksChemistry.SULFUR, 0.3)), false);
        pan.insertItem(new ItemStack(PolymerModule.CARBON_BLACK.get()), false);
        pan.insertItem(new ItemStack(PolymerModule.CARBON_BLACK.get()), false);
        steps(pan, 60);
        ItemStack tread = pan.extractItem(64, false);
        helper.assertTrue(tread.is(PolymerModule.SBR_TREAD.get()), "SBR with black cures to SBR tread, got " + tread);
        helper.assertTrue(com.trtr.component.Compositions.of(tread).amountOf(PolymerSubstances.SBR) > 0,
                "the tread remembers its rubber");

        // 5. 轮胎登记在案，三种胶各有脾气：充气胎快过实心；丁苯空车命长、满载磨得快；丁钠胎又慢又短命
        Tyres.Tyre solid = Tyres.of(new ItemStack(PolymerModule.SOLID_TYRE.get()));
        Tyres.Tyre pneumatic = Tyres.of(new ItemStack(PolymerModule.PNEUMATIC_TYRE.get()));
        Tyres.Tyre sbr = Tyres.of(new ItemStack(PolymerModule.SBR_TYRE.get()));
        Tyres.Tyre buna = Tyres.of(new ItemStack(PolymerModule.BUNA_TYRE.get()));
        helper.assertTrue(solid != null && pneumatic != null && sbr != null && buna != null, "all four tyres are registered");
        helper.assertTrue(pneumatic.topSpeed() > solid.topSpeed(), "the pneumatic tyre is the fast one");
        helper.assertTrue(sbr.lifeMetres() > pneumatic.lifeMetres(), "unladen, SBR tread outwears natural");
        helper.assertTrue(sbr.lifeMetres() / sbr.heavyWear() < pneumatic.lifeMetres() / pneumatic.heavyWear(),
                "laden, natural rubber runs cooler and outlasts SBR");
        helper.assertTrue(buna.lifeMetres() < pneumatic.lifeMetres() && buna.topSpeed() < pneumatic.topSpeed(),
                "the sodium-rubber tyre is the stopgap");
        // 尼龙帘布（1947）：同样的丁苯胎面换上尼龙帘线，满载跑不热——拉重货数它走得远
        Tyres.Tyre nylon = Tyres.of(new ItemStack(PolymerModule.NYLON_TYRE.get()));
        helper.assertTrue(nylon != null && nylon.heavyWear() < sbr.heavyWear(), "nylon cord runs cooler laden");
        helper.assertTrue(nylon.lifeMetres() / nylon.heavyWear() > pneumatic.lifeMetres() / pneumatic.heavyWear()
                && nylon.lifeMetres() / nylon.heavyWear() > sbr.lifeMetres() / sbr.heavyWear(),
                "laden, the nylon-cord tyre outlasts both cotton-cord tyres");
        helper.succeed();
    }

    /**
     * 塑料的一生：压缩机级别的乙烯和痕量氧在热釜里压成聚乙烯粉；氧配多了釜炸开。
     * 树脂进挤出机吹膜、给裸线包皮成不电人的电缆；聚乙烯罐装稀硫酸一分钟不掉一点完好度。
     */
    @GameTest(template = "yard", timeoutTicks = 400)
    public void plasticsChain(GameTestHelper helper) {
        // 1. 高压聚合
        BlockPos potPos = new BlockPos(2, 3, 2);
        helper.setBlock(potPos.below(), Blocks.CAMPFIRE.defaultBlockState());
        helper.setBlock(potPos, PolymerModule.AUTOCLAVE.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        PolymerEntities.AutoclaveBlockEntity pot = helper.getBlockEntity(potPos);
        pot.inject(Mixture.of(Heat.AMBIENT_K, PetroleumSubstances.ETHYLENE, 120).plus(TRTRSubstances.OXYGEN, 3));
        steps(pot, 80);
        ItemStack resin = pot.extractItem(64, false);
        helper.assertTrue(resin.is(PolymerModule.POLYETHYLENE.get()),
                "ethylene under pressure with a trace of oxygen falls out as polythene, got " + resin);

        // 2. 氧配多了：飞温爆釜
        BlockPos burstPos = new BlockPos(6, 3, 6);
        helper.setBlock(burstPos.below(), Blocks.CAMPFIRE.defaultBlockState());
        helper.setBlock(burstPos, PolymerModule.AUTOCLAVE.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        PolymerEntities.AutoclaveBlockEntity doomed = helper.getBlockEntity(burstPos);
        doomed.inject(Mixture.of(Heat.AMBIENT_K, PetroleumSubstances.ETHYLENE, 100).plus(TRTRSubstances.OXYGEN, 12));
        for (int i = 0; i < 80 && helper.getBlockState(burstPos).is(PolymerModule.AUTOCLAVE.get()); i++) {
            // helper.getBlockEntity 在方块炸没以后会直接判失败，这里自己查
            if (helper.getLevel().getBlockEntity(helper.absolutePos(burstPos))
                    instanceof PolymerEntities.AutoclaveBlockEntity alive) {
                alive.stepSecond();
            }
        }
        helper.assertTrue(!(helper.getBlockState(burstPos).is(PolymerModule.AUTOCLAVE.get())),
                "too much oxygen must burst the pot");

        // 3. 挤出：薄膜，然后给裸线包皮
        BlockPos screwPos = new BlockPos(4, 3, 2);
        helper.setBlock(screwPos.below(), Blocks.CAMPFIRE.defaultBlockState());
        helper.setBlock(screwPos, PolymerModule.EXTRUDER.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        ExtruderBlockEntity screw = helper.getBlockEntity(screwPos);
        screw.setDie(ExtruderBlockEntity.Die.FILM);
        helper.assertTrue(screw.insertItem(new ItemStack(PolymerModule.POLYETHYLENE.get()), false), "the screw takes resin");
        for (int i = 0; i < 8; i++) screw.settled(FULL);
        helper.assertTrue(screw.extractItem(64, false).is(PolymerModule.FILM.get()), "polythene blows into film");
        screw.setDie(ExtruderBlockEntity.Die.CABLE);
        ItemStack wire = new ItemStack(com.trtr.electric.ElectricModule.OVERHEAD_WIRE.asItem());
        wire.set(TRTRComponents.COMPOSITION.get(), Composition.of(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 5)));
        helper.assertTrue(screw.insertItem(wire, false), "the screw takes bare wire");
        for (int i = 0; i < 8; i++) screw.settled(FULL);
        ItemStack cable = screw.extractItem(64, false);
        helper.assertTrue(cable.is(PolymerModule.INSULATED_CABLE.asItem()), "wire and resin make insulated cable, got " + cable);
        helper.assertTrue("polyethylene".equals(cable.get(PolymerModule.INSULATION.get())), "the cable remembers its skin");
        Composition metal = cable.get(TRTRComponents.COMPOSITION.get());
        helper.assertTrue(metal != null && metal.toMixture().amountOf(TRTRSubstances.COPPER) > 0, "the copper travels with the cable");

        // 4. 聚乙烯罐装稀硫酸：一分钟过去完好如初（铁罐这一分钟就掉完好度）
        BlockPos tankPos = new BlockPos(6, 2, 2);
        helper.setBlock(tankPos, FluidModule.block(VesselKind.PLASTIC_TANK));
        VesselBlockEntity tank = helper.getBlockEntity(tankPos);
        tank.fill(Solution.of(2000, Mixture.of(Heat.AMBIENT_K, FluidSubstances.SULFURIC_ACID, 8), Heat.AMBIENT_K));
        for (int i = 0; i < 70; i++) tank.stepSecond();
        helper.assertTrue(tank.integrity() == com.trtr.process.Corrosion.FULL_INTEGRITY,
                "dilute acid must not touch polythene, integrity " + tank.integrity());

        // 5. 低压聚乙烯（Phillips）：铬绿入带水的釜、几十个大气压、不放氧；硬料从管口模出压力管
        BlockPos phillipsPos = new BlockPos(2, 3, 6);
        helper.setBlock(phillipsPos.below(), Blocks.CAMPFIRE.defaultBlockState());
        helper.setBlock(phillipsPos, PolymerModule.AUTOCLAVE.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        PolymerEntities.AutoclaveBlockEntity phillips = helper.getBlockEntity(phillipsPos);
        phillips.fillWater(com.trtr.process.PolymerRules.AUTOCLAVE_WATER_MB);
        phillips.inject(Mixture.of(Heat.AMBIENT_K, PetroleumSubstances.ETHYLENE, 8)
                .plus(com.trtr.chem.SynthesisSubstances.CHROMIA, 0.2));
        steps(phillips, 80);
        ItemStack hard = phillips.extractItem(64, false);
        helper.assertTrue(hard.is(PolymerModule.HDPE.get()),
                "ethylene over chromia at tens of atmospheres falls out as hard polythene, got " + hard);
        screw.setDie(ExtruderBlockEntity.Die.PIPE);
        helper.assertTrue(screw.insertItem(new ItemStack(PolymerModule.HDPE.get()), false), "the screw takes the hard resin");
        for (int i = 0; i < 8; i++) screw.settled(FULL);
        helper.assertTrue(screw.extractItem(64, false).is(PolymerModule.HDPE_PIPE.asItem()),
                "the pipe die turns hard polythene into pressure pipe");
        helper.assertTrue(((com.trtr.fluid.PipeBlock) PolymerModule.HDPE_PIPE.get()).maxHead()
                > ((com.trtr.fluid.PipeBlock) PolymerModule.PVC_PIPE.get()).maxHead(),
                "the hard pipe holds more head than PVC");

        // 6. 硬罐装滚烫的卤水：软罐 350 K 就软了，这只完好
        BlockPos hotPos = new BlockPos(6, 2, 6);
        helper.setBlock(hotPos, FluidModule.block(VesselKind.HDPE_TANK));
        VesselBlockEntity hot = helper.getBlockEntity(hotPos);
        hot.fill(Solution.of(3000, Mixture.of(370, FluidSubstances.SODIUM_CHLORIDE, 12), 370));
        for (int i = 0; i < 70; i++) hot.stepSecond();
        helper.assertTrue(hot.integrity() == com.trtr.process.Corrosion.FULL_INTEGRITY,
                "boiling brine must not soften the hard tank, integrity " + hot.integrity());

        // 7. 两种纤维（docs/046）。尼龙：酸和胺在干釜里 540 K 缩聚，切片从纺丝口模熔纺，
        //    锭子上冷拉成纱，织机四绞织一匹；芳纶：酰氯和二胺在冷缸里缩出 PPTA，
        //    配浓硫酸的原液常温湿纺。两匹布都带 materials 标签（防弹衣是别的模块的事）。
        BlockPos nylonPos = new BlockPos(4, 3, 6);
        helper.setBlock(nylonPos.below(), Blocks.CAMPFIRE.defaultBlockState());
        helper.setBlock(nylonPos, PolymerModule.AUTOCLAVE.get().defaultBlockState().setValue(MachineBlock.FACING, Direction.NORTH));
        PolymerEntities.AutoclaveBlockEntity nylonPot = helper.getBlockEntity(nylonPos);
        nylonPot.inject(Mixture.of(Heat.AMBIENT_K, PolymerSubstances.ADIPIC_ACID, 1)
                .plus(PolymerSubstances.HEXAMETHYLENEDIAMINE, 1));
        steps(nylonPot, 80);
        ItemStack chips = nylonPot.extractItem(64, false);
        helper.assertTrue(chips.is(PolymerModule.NYLON_CHIPS.get()),
                "the dry pot at its jacket heat condenses the salt pair to nylon, got " + chips);
        screw.setDie(ExtruderBlockEntity.Die.SPINNERET);
        helper.assertTrue(screw.insertItem(chips.copyWithCount(1), false), "the screw takes nylon chips");
        for (int i = 0; i < 8; i++) screw.settled(FULL);
        ItemStack filament = screw.extractItem(64, false);
        helper.assertTrue(filament.is(PolymerModule.NYLON_FILAMENT.get()),
                "the spinneret melt-spins undrawn filament, got " + filament);
        ItemStack drawn = com.trtr.life.LifeItems.SpindleItem.spun(filament);
        helper.assertTrue(drawn.is(PolymerModule.NYLON_YARN.get()), "the spindle cold-draws filament to yarn");

        BlockPos coldPos = new BlockPos(2, 2, 4);
        helper.setBlock(coldPos, FluidModule.block(VesselKind.SETTLING_TANK));
        VesselBlockEntity cold = helper.getBlockEntity(coldPos);
        cold.fill(Solution.of(500, Mixture.of(Heat.AMBIENT_K, PolymerSubstances.TEREPHTHALOYL_CHLORIDE, 1)
                .plus(PolymerSubstances.PHENYLENEDIAMINE, 1), Heat.AMBIENT_K));
        for (int i = 0; i < 120; i++) cold.stepSecond();
        ItemStack ppta = cold.scrape();
        helper.assertTrue(ppta.is(PolymerModule.PPTA_RESIN.get()),
                "the cold vat condenses the pair to PPTA, got " + ppta);
        var player = player(helper);
        helper.assertTrue(screw.insertItem(ppta.copyWithCount(1), false), "the screw takes PPTA for the dope");
        ItemStack jar = new ItemStack(FluidModule.item(VesselKind.GLAZED_JAR));
        FluidItems.setContent(jar, Solution.of(20, Mixture.of(Heat.AMBIENT_K, FluidSubstances.SULFURIC_ACID, 3), Heat.AMBIENT_K));
        screw.use(player, net.minecraft.world.InteractionHand.MAIN_HAND, jar);
        for (int i = 0; i < 8; i++) screw.settled(FULL);
        ItemStack aramidYarn = screw.extractItem(64, false);
        helper.assertTrue(aramidYarn.is(PolymerModule.ARAMID_YARN.get()),
                "PPTA in strong acid wet-spins to aramid yarn, got " + aramidYarn);

        BlockPos loomPos = new BlockPos(4, 2, 4);
        helper.setBlock(loomPos, com.trtr.life.LifeModule.HAND_LOOM.get().defaultBlockState());
        for (int i = 0; i < 4; i++) use(helper, player, new ItemStack(PolymerModule.NYLON_YARN.get()), loomPos);
        use(helper, player, ItemStack.EMPTY, loomPos);
        helper.assertTrue(count(player, PolymerModule.NYLON_CLOTH.get()) == 1, "four drawn yarns weave one nylon cloth");
        var nylonTag = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "materials/nylon_cloth"));
        var aramidTag = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "materials/aramid_cloth"));
        helper.assertTrue(new ItemStack(PolymerModule.NYLON_CLOTH.get()).is(nylonTag)
                && new ItemStack(PolymerModule.ARAMID_CLOTH.get()).is(aramidTag),
                "both cloths carry their materials tags for the armour maker");
        helper.succeed();
    }
}
