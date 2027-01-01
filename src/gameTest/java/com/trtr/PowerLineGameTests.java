package com.trtr;

import com.mojang.authlib.GameProfile;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.electric.AlternatorBlockEntity;
import com.trtr.electric.ApplianceBlockEntity;
import com.trtr.electric.BatteryBlockEntity;
import com.trtr.electric.ElectricBlock;
import com.trtr.electric.ElectricEndpoint;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.electric.ElectricModule;
import com.trtr.electric.ElectricNetwork;
import com.trtr.electric.TransformerCoilBlockEntity;
import com.trtr.grid.GridModule;
import com.trtr.grid.LineData;
import com.trtr.grid.LineSpan;
import com.trtr.grid.LineSupport;
import com.trtr.grid.OilBreakerBlockEntity;
import com.trtr.grid.SupportBlock;
import com.trtr.grid.SupportBlockEntity;
import com.trtr.life.LifeModule;
import com.trtr.network.ElectricSettlement;
import com.trtr.network.PowerSettlement;
import com.trtr.process.Conductors;
import com.trtr.process.ElectricHeat;
import com.trtr.process.PowerLines;
import com.trtr.ropeway.RopewayModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 架空线从立杆到断线：手工立杆、放线、线损、过载、断路器、雷，以及中间没加载的长线。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class PowerLineGameTests {
    private static final Mixture COPPER = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 10);

    /** 手里剩下的东西。 */
    private static ItemStack use(GameTestHelper helper, FakePlayer player, BlockPos relative, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        BlockPos pos = helper.absolutePos(relative);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);
        BlockState state = helper.getBlockState(relative);
        ItemInteractionResult result = state.useItemOn(held, helper.getLevel(), player, InteractionHand.MAIN_HAND, hit);
        if (result == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION) state.useWithoutItem(helper.getLevel(), player, hit);
        return player.getMainHandItem();
    }

    private static <T> T place(GameTestHelper helper, BlockPos pos, Block block) {
        helper.setBlock(pos, block);
        return join(helper, pos);
    }

    @SuppressWarnings("unchecked")
    private static <T> T join(GameTestHelper helper, BlockPos pos) {
        Object entity = helper.getBlockEntity(pos);
        if (entity instanceof ElectricEndpoint endpoint) endpoint.ensureElectricJoined();
        return (T) entity;
    }

    private static ElectricSettlement.Result settle(GameTestHelper helper, BlockPos pos) {
        ElectricSettlement.Result result = ElectricNetwork.settle(helper.getLevel(), helper.absolutePos(pos));
        helper.assertTrue(result != null, "There is a grid at " + pos);
        return result;
    }

    @GameTest(template = "empty")
    public static void aLineStrungByHandCarriesPowerAndIsMended(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        FakePlayer player = new FakePlayer(level, new GameProfile(java.util.UUID.randomUUID(), "line-test"));
        player.setGameMode(GameType.SURVIVAL);
        BlockPos footA = new BlockPos(1, 1, 1), footB = new BlockPos(7, 1, 7), a = footA.above(3), b = footB.above(3);
        for (BlockPos foot : new BlockPos[] {footA, footB}) {
            helper.setBlock(foot, GridModule.POLE.get());
            ItemStack left = use(helper, player, foot, new ItemStack(GridModule.POLE.get(), 2));
            left = use(helper, player, foot, left);
            use(helper, player, foot, new ItemStack(GridModule.POLE_HEAD.get()));
            helper.assertBlockPresent(GridModule.POLE_HEAD.get(), foot.above(3));
            helper.assertTrue(left.isEmpty(), "Every length went on top");
        }
        ItemStack coils = Compositions.with(GridModule.CONDUCTOR_COIL.get(), COPPER).copyWithCount(3);
        helper.assertTrue(!use(helper, player, footA, coils.copy()).has(RopewayModule.ROPE_END.get()), "No wire on a pole without insulators");
        use(helper, player, footA, new ItemStack(ElectricModule.PORCELAIN_INSULATOR.get(), 2));
        use(helper, player, footB, new ItemStack(ElectricModule.PORCELAIN_INSULATOR.get(), 2));
        ItemStack rest = use(helper, player, footB, use(helper, player, footA, coils));
        LineData data = LineData.get(level);
        LineSupport first = data.support(helper.absolutePos(a));
        helper.assertTrue(first.spans().size() == 1 && rest.getCount() == 3 - PowerLines.coils(first.spans().getFirst().length), "The span took two of three coils, left " + rest);
        LineSpan span = first.spans().getFirst();

        // Battery, breaker, line, load.
        BatteryBlockEntity battery = place(helper, a.east(2), ElectricModule.LEAD_ACID_BATTERY.get());
        battery.fill();
        battery.setStoredJoules(battery.capacityJoules());
        OilBreakerBlockEntity breaker = place(helper, a.east(), GridModule.OIL_BREAKER.get());
        use(helper, player, a.east(), ItemStack.EMPTY);
        helper.assertTrue(breaker.isOpen(), "Without oil it does not close");
        use(helper, player, a.east(), new ItemStack(LifeModule.PLANT_OIL.get(), OilBreakerBlockEntity.OIL));
        helper.assertTrue(breaker.command() == null && !breaker.isOpen(), "A solenoid closes it once it has its oil");
        BlockPos load = b.west();
        ElectricFurnaceBlockEntity furnace = place(helper, load, ElectricModule.ARC_FURNACE.get());
        ApplianceBlockEntity lamp = place(helper, b.north(), ElectricModule.ARC_LAMP.get());
        ElectricSettlement.Result lit = settle(helper, b);
        double amperes = 500 / 110.0;
        helper.assertTrue(lamp.ratio() == 1 && Math.abs(lit.lineLoss() - amperes * amperes * span.length * Conductors.wireOhm(1)) < 0.01,
                "The lamp burns, and the span loses I²R by its length: " + lit);

        // Lightning: no earth wire, the line trips. With one it does not.
        strike(level, a, helper);
        helper.assertTrue(breaker.isOpen(), "Lightning on a bare pole trips the line");
        breaker.command();
        ItemStack rope = use(helper, player, footB, use(helper, player, footA, new ItemStack(RopewayModule.WIRE_ROPE.get(), 1)));
        helper.assertTrue(rope.is(RopewayModule.WIRE_ROPE.get()) && !span.earthed(), "Nobody works on a live line");
        breaker.trip(com.trtr.electric.Faults.Cause.HAND);
        settle(helper, b);
        use(helper, player, footB, use(helper, player, footA, new ItemStack(RopewayModule.WIRE_ROPE.get(), 1)));
        helper.assertTrue(span.earthed(), "The earth wire goes up when the line is dead");
        breaker.command();
        strike(level, a, helper);
        helper.assertTrue(!breaker.isOpen() && first.layers() == 1, "The earth wire takes the next stroke");

        // Overload: the breaker opens and the line stays up; without a breaker the span burns through and can be spliced.
        // One battery's plates will not let hundreds of amperes through: it takes a bank.
        for (BlockPos more : new BlockPos[] {a.east(2).above(), a.east(2).above(2), a.east(3), a.east(3).above(), a.east(3).above(2)}) {
            BatteryBlockEntity cell = place(helper, more, ElectricModule.LEAD_ACID_BATTERY.get());
            cell.fill();
            cell.setStoredJoules(cell.capacityJoules());
        }
        join(helper, a.east(2));
        furnace.insert(new ItemStack(ElectricModule.GRAPHITE_ELECTRODE.get()));
        furnace.setSetpoint(ElectricHeat.ARC_K);
        furnace.setOn(true);
        settle(helper, b);
        helper.assertTrue(breaker.isOpen() && span.isUp(), "Hundreds of amperes open the breaker first");
        helper.setBlock(a.east(), ElectricModule.BUSBAR.get());
        join(helper, a.east());
        settle(helper, b);
        helper.assertTrue(span.down() == LineSpan.Down.OVERLOAD, "With nothing to open, the span parts: " + span.down());
        helper.assertTrue(settle(helper, b).ratio() == 0, "And the far side is dark");
        var saved = LineData.FACTORY.deserializer().apply(data.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
        LineSpan read = saved.support(helper.absolutePos(a)).spans().getFirst();
        helper.assertTrue(read.down() == span.down() && read.earthed() && read.metal.equals(span.metal), "A fallen span is saved as it lies");
        furnace.setOn(false);
        use(helper, player, footB, rest.copyWithCount(1));
        helper.assertTrue(span.isUp() && settle(helper, b).ratio() == 1 && player.getInventory().countItem(ElectricModule.METAL_BUTTON.get()) == 1,
                "One coil splices it, the ruined length comes back as metal");

        helper.setBlock(footA, Blocks.AIR); // the whole pole comes down
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(data.support(helper.absolutePos(a)) == null && data.support(helper.absolutePos(b)).spans().isEmpty(), "No pole, no line");
            for (BlockPos pos : new BlockPos[] {footB, load, b.north(), a.east(), a.east(2)}) helper.setBlock(pos, Blocks.AIR);
            helper.succeed();
        });
    }

    private static void strike(ServerLevel level, BlockPos head, GameTestHelper helper) {
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        bolt.moveTo(Vec3.atBottomCenterOf(helper.absolutePos(head).offset(4, 0, 3)));
        level.addFreshEntity(bolt);
    }

    /** 2200 V 上只有一层瓷瓶：有断路器的那条跳闸，瓷瓶没事；没有保护的那条瓷瓶裂光，线掉下来。 */
    @GameTest(template = "empty", timeoutTicks = 900)
    public static void tooFewInsulatorsFlashOver(GameTestHelper helper) {
        BlockPos alternatorPos = new BlockPos(1, 1, 1);
        AlternatorBlockEntity alternator = place(helper, alternatorPos, ElectricModule.ALTERNATOR.get());
        for (int x = 2; x <= 3; x++) {
            BlockPos pos = new BlockPos(x, 1, 1);
            helper.setBlock(pos, ElectricModule.TRANSFORMER_COIL.get().defaultBlockState().setValue(ElectricBlock.FACING, x == 2 ? Direction.WEST : Direction.EAST));
            TransformerCoilBlockEntity coil = join(helper, pos);
            coil.wind(x == 2 ? 2 : 40, COPPER.scaled(0.125));
        }
        OilBreakerBlockEntity breaker = place(helper, new BlockPos(4, 1, 1), GridModule.OIL_BREAKER.get());
        breaker.use(new FakePlayer(helper.getLevel(), new GameProfile(java.util.UUID.randomUUID(), "line-test")), InteractionHand.MAIN_HAND,
                new ItemStack(LifeModule.PLANT_OIL.get(), OilBreakerBlockEntity.OIL));
        LineData data = LineData.get(helper.getLevel());
        BlockPos[] ends = {new BlockPos(5, 1, 1), new BlockPos(5, 1, 7), new BlockPos(3, 2, 1), new BlockPos(3, 1, 7)};
        for (BlockPos end : ends) {
            helper.setBlock(end, GridModule.BUSHING.get().shown(GridModule.BUSHING.get().defaultBlockState(), 0, 1));
            join(helper, end);
        }
        LineSupport guarded = data.support(helper.absolutePos(ends[0])), bare = data.support(helper.absolutePos(ends[2]));
        for (int i = 0; i < 4; i += 2) {
            var problem = SupportBlockEntity.string(data.support(helper.absolutePos(ends[i])), data.support(helper.absolutePos(ends[i + 1])),
                    Compositions.with(GridModule.CONDUCTOR_COIL.get(), COPPER));
            helper.assertTrue(problem == null, problem == null ? "" : problem.getString());
        }
        LineSpan safe = guarded.spans().getFirst(), lost = bare.spans().getFirst();
        helper.assertTrue(breaker.command() == null, "The breaker closes");
        helper.onEachTick(() -> {
            double asked = alternator.demandWatts();
            alternator.settled(PowerSettlement.Result.turning(1, asked));
            // Last, because settling joins it to its shaft again: with nothing on it the shaft would stop it, and if both networks
            // came due in the same tick the line would never see a volt.
            alternator.leaveNetwork();
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(breaker.isOpen(), "The breaker clears the arc");
            helper.assertTrue(safe.isUp() && guarded.layers() == 1, "and its line keeps insulators and wire");
            helper.assertTrue(lost.down() == LineSpan.Down.FLASHOVER, "the unprotected one comes down: " + bare.volts() + " V, layers " + bare.layers());
        });
    }

    /** 三档 150 米：中间那座塔的区块卸掉了，对面的电池还在供电，因为近处有人。 */
    @GameTest(template = "empty", timeoutTicks = 6000)
    public static void aLongLineCrossesUnloadedChunks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos near = new BlockPos(4, 60, 4);
        BlockPos[] towers = new BlockPos[4];
        for (int i = 0; i < towers.length; i++) {
            towers[i] = near.offset(0, 0, -150 * i);
            helper.setBlock(towers[i], Blocks.AIR);
            helper.setBlock(towers[i].below(), Blocks.STONE);
            SupportBlock head = GridModule.TOWER_HEAD.get();
            helper.setBlock(towers[i], head.shown(head.defaultBlockState(), 0, 2));
            join(helper, towers[i]);
        }
        LineData data = LineData.get(level);
        ItemStack coil = Compositions.with(GridModule.CONDUCTOR_COIL.get(), COPPER);
        for (int i = 1; i < towers.length; i++) {
            var problem = SupportBlockEntity.string(data.support(helper.absolutePos(towers[i - 1])), data.support(helper.absolutePos(towers[i])), coil);
            helper.assertTrue(problem == null, "Span " + i + ": " + (problem == null ? "" : problem.getString()));
        }
        BlockPos lampPos = near.east(), batteryPos = towers[3].east();
        ApplianceBlockEntity lamp = place(helper, lampPos, ElectricModule.INCANDESCENT_LAMP.get());
        BatteryBlockEntity battery = place(helper, batteryPos, ElectricModule.LEAD_ACID_BATTERY.get());
        battery.fill();
        battery.setStoredJoules(battery.capacityJoules());
        ServerPlayer player = TestPlayers.mock(helper);
        player.teleportTo(level, helper.absolutePos(near).getX() + 0.5, helper.absolutePos(near).getY() + 2, helper.absolutePos(near).getZ() + 0.5, 0, 0);
        player.setNoGravity(true);
        // Not after so many ticks: the server puts chunks away only when it has time to spare. What was read in for building goes as well,
        // the far end too, until the line asks for it (every two seconds); from then on it has to stay.
        helper.startSequence().thenWaitUntil(() -> helper.assertTrue(!level.isLoaded(helper.absolutePos(towers[2])), "The chunks in between are not gone yet")).thenIdle(80).thenWaitUntil(() ->
            helper.assertTrue(level.isLoaded(helper.absolutePos(batteryPos)) && helper.<BatteryBlockEntity>getBlockEntity(batteryPos).networkComponent() != null, "The far end has not been fetched yet")
        ).thenIdle(200).thenExecute(() -> {
            boolean middle = level.isLoaded(helper.absolutePos(towers[2])); // the player still sees the first one, 150 m off
            boolean far = level.isLoaded(helper.absolutePos(towers[3]));
            ElectricSettlement.Result result = settle(helper, near);
            level.getServer().getPlayerList().remove(player);
            for (BlockPos tower : towers) helper.setBlock(tower, Blocks.AIR);
            helper.setBlock(lampPos, Blocks.AIR);
            helper.setBlock(batteryPos, Blocks.AIR);
            helper.assertTrue(!middle, "The chunks in between stay gone");
            helper.assertTrue(far && result.ratio() == 1 && lamp.ratio() == 1, "The far end is kept running and lights the lamp: loaded=" + far + " " + result);
            helper.assertTrue(result.lineLoss() > 1, "450 m of copper cost something: " + result.lineLoss());
            helper.succeed();
        });
    }
}
