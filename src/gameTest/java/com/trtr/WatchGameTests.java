package com.trtr;

import java.util.List;
import java.util.UUID;

import com.trtr.block.Looks;
import com.trtr.electric.BatteryBlockEntity;
import com.trtr.electric.ElectricEndpoint;
import com.trtr.electric.ElectricModule;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.settler.Settlements;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import com.trtr.settler.Watch;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 值班（docs/021 值班）：没有玩家在旁边，厂子照常运转，直到粮食吃完。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class WatchGameTests {
    private static final int DAY = 24_000, DUSK = 12_000;

    /** The scene: a store, and thirty chunks from it a works with a clock, two bunks and a lamp on a battery nine chunks from the clock. */
    private static final class Scene {
        final GameTestHelper helper;
        final ServerLevel level;
        final BlockPos home, works, battery;
        final ServerPlayer player;
        final int id;
        UUID first;
        double joules;

        Scene(GameTestHelper helper) {
            this.helper = helper;
            level = helper.getLevel();
            // Each in the middle of a chunk: the test server's own simulation distance is nought, only the chunk a player stands in ticks.
            BlockPos away = helper.absolutePos(new BlockPos(0, 40, -4000));
            home = new ChunkPos(away).getBlockAt(8, away.getY(), 8);
            works = home.offset(480, 0, 0);
            ChunkPos centre = new ChunkPos(works);
            battery = new ChunkPos(centre.x + 9, centre.z - 9).getBlockAt(8, works.getY(), 8);
            player = TestPlayers.mock(helper);
            player.setNoGravity(true);

            Settlement settlement = Settlements.found(level, home, player.getUUID());
            settlement.setRadius(7);
            id = settlement.id();
            floor(home);
            set(home.east(3), Blocks.CHEST);
            set(home.east(2), SettlerModule.STORAGE_FLAG.get());
            stock(new ItemStack(Items.BREAD, 2), new ItemStack(SettlerModule.COIN.get(), 32));

            floor(works);
            set(works, SettlerModule.WATCHMAN_CLOCK.get());
            for (int z = -3; z <= 3; z += 6) {
                BlockPos foot = works.offset(-4, 0, z);
                var bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.EAST);
                level.setBlockAndUpdate(foot.east().above(2), Blocks.OAK_PLANKS.defaultBlockState());
                level.setBlock(foot, bed.setValue(BedBlock.PART, BedPart.FOOT), Block.UPDATE_CLIENTS);
                level.setBlock(foot.east(), bed.setValue(BedBlock.PART, BedPart.HEAD), Block.UPDATE_CLIENTS);
            }
            set(battery.below(), Blocks.STONE);
            set(battery, ElectricModule.LEAD_ACID_BATTERY.get());
            set(battery.east(), ElectricModule.INCANDESCENT_LAMP.get());
            set(battery.above(3), Blocks.OAK_LEAVES);
            for (BlockPos pos : List.of(battery, battery.east())) ((ElectricEndpoint) level.getBlockEntity(pos)).ensureElectricJoined();
            battery().fill();
            battery().setStoredJoules(battery().capacityJoules());
            for (int i = 0; i < 2; i++) {
                Settlements.spawnSettler(level, settlement, works.offset(2, 0, 1 + i)).assign(Professions.WATCHMAN, works);
            }
        }

        private void set(BlockPos pos, Block block) {
            level.setBlockAndUpdate(pos, block.defaultBlockState());
        }

        private void floor(BlockPos at) {
            BlockPos.betweenClosed(at.offset(-6, -1, -6), at.offset(6, -1, 6)).forEach(pos -> set(pos, Blocks.STONE));
        }

        Settlement settlement() {
            return SettlementData.get(level).byId(id);
        }

        Watch watch() {
            Watch watch = settlement().watch(works);
            helper.assertTrue(watch != null, "Somebody is posted at the clock");
            return watch;
        }

        BatteryBlockEntity battery() {
            return (BatteryBlockEntity) level.getBlockEntity(battery);
        }

        ChestBlockEntity chest() {
            return (ChestBlockEntity) level.getBlockEntity(home.east(3));
        }

        void stock(ItemStack... stacks) {
            for (ItemStack stack : stacks) {
                int slot = 0;
                while (!chest().getItem(slot).isEmpty()) slot++;
                chest().setItem(slot, stack);
            }
        }

        void goTo(BlockPos pos) {
            player.teleportTo(level, pos.getX() + 0.5, pos.getY() + 3, pos.getZ() + 0.5, 0, 0);
            level.getChunkSource().move(player);
        }

        void time(long day, int time) {
            level.setDayTime(day * DAY + time);
        }

        /** The whole square is up: the clock shows its light and the corner nine chunks away ticks. */
        void running(UUID onDuty) {
            helper.assertTrue(onDuty.equals(watch().onDuty()), "The right man is on duty: " + watch().why());
            helper.assertTrue(level.isPositionEntityTicking(works) && level.isPositionEntityTicking(battery), "The square runs, its corner too");
            helper.assertTrue(level.getBlockState(works).getValue(Looks.RUNNING), "The lamp on the clock is lit");
        }
    }

    /**
     * 两个人守一口钟，玩家在四千格外：十九个区块见方的角上，电池照样给灯供电；聚落停着，仓库还是一天一天少下去。
     * 第三天没吃的，值班断，区块卸掉；仓库里添上面包，下一班自己接着来。主人回家，补算的日子里没有人吃第二遍。
     */
    @GameTest(template = "empty", batch = "watch", timeoutTicks = 100_000)
    public static void aWatchKeepsTheWorksRunningUntilTheFoodIsGone(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        GameRules rules = server.getGameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        long day = Settlements.day(level) + 1;
        level.setDayTime(day * DAY + 1000);
        SettlerGameTests.civ(helper, 5); // wages are due
        Scene scene = new Scene(helper);
        scene.goTo(scene.works);

        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertTrue(scene.watch().onDuty() != null, "One of the two takes the day watch");
                    scene.first = scene.watch().onDuty();
                    scene.running(scene.first);
                })
                .thenExecute(() -> scene.goTo(helper.absolutePos(new BlockPos(4, 4, 4))))
                .thenIdle(400)
                .thenWaitUntil(() -> {
                    scene.running(scene.first);
                    helper.assertTrue(!level.isLoaded(scene.home), "The settlement itself stands still");
                    helper.assertTrue(!level.isLoaded(scene.works.offset(16 * 13, 0, 0)), "and nothing is loaded beyond the square");
                    scene.joules = scene.battery().storedJoules();
                })
                .thenIdle(100)
                .thenWaitUntil(() -> helper.assertTrue(scene.battery().storedJoules() < scene.joules, "The battery in the corner goes on feeding its lamp"))
                .thenExecute(() -> rules.getRule(GameRules.RULE_RANDOMTICKING).set(3, server)) // nought on the test server
                .thenWaitUntil(() -> helper.assertTrue(level.isEmptyBlock(scene.battery.above(3)), "Leaves without a tree wither there, so crops grow too"))
                .thenExecute(() -> rules.getRule(GameRules.RULE_RANDOMTICKING).set(0, server))
                .thenExecute(() -> { // the server restarts
                    SettlementData saved = SettlementData.load(SettlementData.get(level).save(new CompoundTag(), level.registryAccess()), level.registryAccess());
                    level.getDataStorage().set(SettlementData.NAME, saved);
                    scene.time(day, DUSK);
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(scene.watch().onDuty() != null && !scene.first.equals(scene.watch().onDuty()), "The other man relieves him at dusk");
                    scene.running(scene.watch().onDuty());
                })
                .thenExecute(() -> scene.time(day + 1, 0))
                .thenWaitUntil(() -> {
                    scene.running(scene.first);
                    helper.assertTrue(scene.chest().countItem(Items.BREAD) == 0, "Two men, two loaves");
                    helper.assertTrue(scene.chest().countItem(SettlerModule.COIN.get()) < 32, "and their wages");
                })
                .thenExecute(() -> scene.time(day + 1, DUSK))
                .thenWaitUntil(() -> helper.assertTrue(scene.watch().onDuty() != null && !scene.first.equals(scene.watch().onDuty()), "Relieved again"))
                .thenExecute(() -> scene.time(day + 2, 0))
                .thenWaitUntil(() -> {
                    helper.assertTrue(scene.watch().onDuty() == null && scene.watch().why() == Watch.Stop.FOOD, "No food, no watch: " + scene.watch().why());
                    helper.assertTrue(!level.isLoaded(scene.battery) && !level.isLoaded(scene.works), "The works stops and is unloaded");
                })
                .thenIdle(1000)
                .thenExecute(() -> {
                    helper.assertTrue(!level.isLoaded(scene.works) && !level.isLoaded(scene.home), "and stays so");
                    scene.stock(new ItemStack(Items.BREAD, 10));
                    scene.time(day + 2, DUSK);
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(scene.watch().onDuty() != null, "With food in the store the next watch is stood, though nobody went there: " + scene.watch().why());
                    scene.running(scene.watch().onDuty());
                    helper.assertTrue(scene.chest().countItem(Items.BREAD) == 8, "Each of the two has had his meal");
                })
                .thenExecute(() -> scene.goTo(scene.home))
                .thenWaitUntil(() -> helper.assertTrue(Settlements.running(level, scene.settlement()), "The owner is home"))
                .thenIdle(200)
                .thenExecute(() -> {
                    helper.assertTrue(scene.chest().countItem(Items.BREAD) == 8, "The days away are not charged twice: " + scene.chest().countItem(Items.BREAD));
                    rules.getRule(SettlerModule.RULE_WATCH_RADIUS).set(0, server);
                })
                .thenWaitUntil(() -> helper.assertTrue(!level.isLoaded(scene.works), "The game rule ends every watch"))
                .thenExecute(() -> {
                    rules.getRule(SettlerModule.RULE_WATCH_RADIUS).set(com.trtr.process.WatchRules.DEFAULT_RADIUS, server);
                    rules.getRule(GameRules.RULE_DAYLIGHT).set(true, server);
                    Settlements.residents(level, scene.settlement()).forEach(SettlerEntity::discard);
                    SettlementData.get(level).remove(scene.settlement());
                    server.getPlayerList().remove(scene.player);
                    SettlerGameTests.civ(helper, 0);
                })
                .thenSucceed();
    }
}
