package com.trtr;

import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.electric.ElectricModule;
import com.trtr.electric.VacuumPumpBlockEntity;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.SandBedBlockEntity;
import com.trtr.network.PowerSettlement;
import com.trtr.ordnance.GunCarriageBlock;
import com.trtr.ordnance.OrdnanceModule;
import com.trtr.process.CastIron.Casting;
import com.trtr.process.MachineTools;
import com.trtr.process.Steelmaking;
import com.trtr.rockbreak.RockBreakModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 冶金与电气尾项（docs/014）：一门炮从铁水到打穿墙；一只灯从抽气到点亮。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public final class MetalTailGameTests {
    private static void use(GameTestHelper helper, FakePlayer player, BlockPos pos, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos at = helper.absolutePos(pos);
        helper.getLevel().getBlockState(at).useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
    }

    /** 灰口铁水浇炮管、镗膛、装药装弹、引线点火：铁弹穿过木墙和砂岩，停在花岗岩前，铁弹还捡得回来。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void aCastGunShootsThroughTheWall(GameTestHelper helper) {
        BlockPos bed = new BlockPos(1, 1, 1);
        helper.setBlock(bed, IronworksModule.SAND_BED.get());
        SandBedBlockEntity sand = helper.getBlockEntity(bed);
        Mixture grey = Steelmaking.pig(200, 3.5, 2.0, 0, 0.1);
        helper.assertTrue(sand.setMold(Casting.CANNON) && sand.accept(grey, 1600, -10_000) == Casting.CANNON.ironMol(), "Ten ingots of iron fill the mould");
        ItemStack casting = sand.takeOut();
        ItemStack barrel = IronworksModule.machined(MachineTools.Tool.BORING_MILL, casting, 0);
        helper.assertTrue(barrel.is(OrdnanceModule.CANNON_BARREL.get()) && java.util.Objects.equals(barrel.get(TRTRComponents.COMPOSITION.get()), casting.get(TRTRComponents.COMPOSITION.get())), "The bored barrel keeps its iron: " + barrel);
        ItemStack white = Compositions.with(OrdnanceModule.CANNON_CASTING.get(), Steelmaking.pig(100, 3.5, 0.5, 0, 0.1));
        helper.assertTrue(IronworksModule.machined(MachineTools.Tool.BORING_MILL, white, 0).isEmpty(), "White iron cannot be bored");

        BlockPos gun = new BlockPos(1, 2, 4);
        helper.setBlock(gun, OrdnanceModule.GUN_CARRIAGE.get().defaultBlockState().setValue(GunCarriageBlock.FACING, Direction.EAST));
        for (int y = 1; y <= 3; y++) {
            helper.setBlock(new BlockPos(5, y, 4), Blocks.OAK_PLANKS);
            helper.setBlock(new BlockPos(6, y, 4), Blocks.SANDSTONE);
            helper.setBlock(new BlockPos(7, y, 4), Blocks.GRANITE);
        }
        FakePlayer player = FakePlayerFactory.getMinecraft(helper.getLevel());
        player.moveTo(Vec3.atCenterOf(helper.absolutePos(new BlockPos(1, 2, 7))));
        use(helper, player, gun, new ItemStack(OrdnanceModule.CANNON_BALL.get()));
        helper.assertTrue(!player.getMainHandItem().isEmpty(), "No ball without a barrel and powder");
        use(helper, player, gun, barrel);
        ItemStack powder = new ItemStack(RockBreakModule.BLACK_POWDER.get(), 2);
        use(helper, player, gun, powder);
        use(helper, player, gun, powder);
        ItemStack ball = new ItemStack(OrdnanceModule.CANNON_BALL.get());
        use(helper, player, gun, ball);
        ItemStack fuse = new ItemStack(RockBreakModule.FUSE.get());
        use(helper, player, gun, fuse);
        helper.assertTrue(powder.isEmpty() && ball.isEmpty() && fuse.isEmpty(), "Loaded");
        use(helper, player, gun, new ItemStack(Items.TORCH));
        helper.assertBlockPresent(Blocks.OAK_PLANKS, new BlockPos(5, 2, 4));
        helper.succeedWhen(() -> {
            boolean plank = false;
            boolean stone = false;
            for (int y = 1; y <= 3; y++) {
                plank |= helper.getBlockState(new BlockPos(5, y, 4)).isAir();
                stone |= helper.getBlockState(new BlockPos(6, y, 4)).isAir();
                helper.assertBlockPresent(Blocks.GRANITE, new BlockPos(7, y, 4));
            }
            helper.assertTrue(plank && stone, "The ball goes through timber and sandstone");
            helper.assertTrue(helper.getLevel().getEntitiesOfClass(ItemEntity.class, helper.getBounds().inflate(2),
                    entity -> entity.getItem().is(OrdnanceModule.CANNON_BALL.get())).size() == 1, "and lies in front of the granite");
            helper.assertBlockPresent(OrdnanceModule.GUN_CARRIAGE.get(), gun);
        });
    }

    /** 两只碳丝灯接同一个蓄电池：没抽气的烧断掉下灯座，过了真空泵的一直亮。 */
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void onlyAnExhaustedLampSurvives(GameTestHelper helper) {
        BlockPos pumpPos = new BlockPos(1, 1, 1);
        helper.setBlock(pumpPos, ElectricModule.MERCURY_VACUUM_PUMP.get());
        VacuumPumpBlockEntity pump = helper.getBlockEntity(pumpPos);
        ItemStack raw = new ItemStack(ElectricModule.AIR_FILLED_LAMP.asItem());
        helper.assertTrue(pump.insertItem(raw, false) && pump.extractItem(1, false).isEmpty(), "A lamp goes on the pump");
        for (int i = 0; i <= VacuumPumpBlockEntity.SECONDS_PER_LAMP; i++) pump.settled(new PowerSettlement.Result(100, 60, 60, 0, 1));
        ItemStack exhausted = pump.extractItem(1, false);
        helper.assertTrue(exhausted.is(ElectricModule.INCANDESCENT_LAMP.asItem()) && pump.extractItem(1, false).isEmpty(), "and comes off exhausted: " + exhausted);

        BlockPos battery = new BlockPos(4, 1, 4);
        BlockPos air = battery.west();
        BlockPos good = battery.east();
        helper.setBlock(battery, ElectricModule.LEAD_ACID_BATTERY.get());
        com.trtr.electric.BatteryBlockEntity cell = helper.getBlockEntity(battery);
        cell.fill();
        cell.setStoredJoules(cell.capacityJoules());
        helper.setBlock(air, ElectricModule.AIR_FILLED_LAMP.get());
        helper.setBlock(good, ElectricModule.INCANDESCENT_LAMP.get());
        helper.succeedWhen(() -> {
            helper.assertBlockPresent(Blocks.AIR, air);
            helper.assertItemEntityPresent(ElectricModule.PORCELAIN_INSULATOR.get(), air, 2);
            helper.assertTrue(helper.<com.trtr.electric.ApplianceBlockEntity>getBlockEntity(good).light() > 0, "The exhausted lamp burns on");
        });
    }

    private MetalTailGameTests() {}
}
