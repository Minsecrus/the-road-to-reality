package com.trtr;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import com.trtr.block.Looks;
import com.mojang.authlib.GameProfile;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.electric.ApplianceBlockEntity;
import com.trtr.electric.BatteryBlockEntity;
import com.trtr.electric.ElectricEndpoint;
import com.trtr.electric.ElectricModule;
import com.trtr.engine.EngineModule;
import com.trtr.engine.Lorry;
import com.trtr.grid.GridModule;
import com.trtr.grid.LineData;
import com.trtr.grid.LineSpan;
import com.trtr.grid.LineSupport;
import com.trtr.grid.SupportBlock;
import com.trtr.grid.SupportBlockEntity;
import com.trtr.haulage.HaulageModule;
import com.trtr.haulage.OxCart;
import com.trtr.process.RoadRules;
import com.trtr.process.WatchRules;
import com.trtr.settler.CarterJob;
import com.trtr.settler.Professions;
import com.trtr.settler.RouteFlagBlock;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.settler.Settlements;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import com.trtr.settler.Watch;
import com.trtr.settler.Watches;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.RedstoneWallTorchBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 值班（docs/021 值班）：没有玩家在旁边，厂子照常运转，直到粮食吃完。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class WatchGameTests {
    private static final int DAY = 24_000, DUSK = 12_000;

    /** The scene: a store, and thirty chunks from it a works with a clock or a drum, two bunks, and a lamp on a battery in the corner chunk of its square. */
    private static final class Scene {
        final GameTestHelper helper;
        final ServerLevel level;
        final BlockPos home, works, battery, comparator;
        final int corner;
        final ServerPlayer player;
        final int id;
        UUID first;
        double joules;
        OxCart cart;
        Horse horse;
        Lorry lorry;

        Scene(GameTestHelper helper, Block post, int corner, int north) {
            this.helper = helper;
            this.corner = corner;
            level = helper.getLevel();
            // Each in the middle of a chunk: the test server's own simulation distance is nought, only the chunk a player stands in ticks.
            BlockPos away = helper.absolutePos(new BlockPos(0, 40, -north));
            home = new ChunkPos(away).getBlockAt(8, away.getY(), 8);
            works = home.offset(480, 0, 0);
            ChunkPos centre = new ChunkPos(works);
            battery = new ChunkPos(centre.x + corner, centre.z - corner).getBlockAt(8, works.getY(), 8);
            player = TestPlayers.mock(helper);
            player.setNoGravity(true);

            Settlement settlement = Settlements.found(level, home, player.getUUID());
            settlement.setRadius(7);
            id = settlement.id();
            floor(home);
            set(home.east(3), Blocks.CHEST);
            set(home.east(2), SettlerModule.STORAGE_FLAG.get());
            stock(new ItemStack(Items.BREAD, 2), new ItemStack(SettlerModule.COIN.get(), 32));
            // a market, so that wages are due
            set(home.east(3).south(2), SettlerModule.MARKET_STALL.get());
            while (settlement.population() < com.trtr.process.SettlerRules.MARKET_POPULATION) settlement.addResident(java.util.UUID.randomUUID());
            com.trtr.settler.Growth.household(level, settlement, com.trtr.settler.Facilities.survey(level, settlement), 0);

            floor(works);
            set(works, post);
            comparator = works.north();
            level.setBlockAndUpdate(comparator, Blocks.COMPARATOR.defaultBlockState().setValue(ComparatorBlock.FACING, Direction.SOUTH));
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
            helper.assertTrue(watch != null, "Somebody is posted there");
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

        /** The whole square is up: the post shows its light and the corner chunk ticks. */
        void running(UUID onDuty) {
            helper.assertTrue(onDuty != null && onDuty.equals(watch().onDuty()), "The right man is on duty: " + watch().why());
            helper.assertTrue(level.isPositionEntityTicking(works) && level.isPositionEntityTicking(battery), "The square runs, its corner too");
            helper.assertTrue(level.getBlockState(works).getValue(Looks.RUNNING), "The post shows that somebody is there");
            helper.assertTrue(level.getBlockState(comparator).getValue(ComparatorBlock.POWERED), "and a comparator reads it");
        }

        /** Running, and not a chunk further: the next one holds its entities still, the one after the next two is not loaded. */
        void runsNoFurther() {
            running(first);
            helper.assertTrue(!level.isPositionEntityTicking(works.offset(16 * (corner + 1), 0, 0)), "Entities outside the square stand still");
            helper.assertTrue(!level.isLoaded(works.offset(16 * (corner + 3), 0, 0)), "and a little further nothing is loaded");
        }

        /** Leaves the world as it was for the tests that follow. */
        void end() {
            MinecraftServer server = level.getServer();
            server.getGameRules().getRule(SettlerModule.RULE_WATCH_RADIUS).set(WatchRules.DEFAULT_RADIUS, server);
            server.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(true, server);
            Settlements.residents(level, settlement()).forEach(SettlerEntity::discard);
            SettlementData.get(level).remove(settlement());
            server.getPlayerList().remove(player);
            SettlerGameTests.civ(helper, 0);
        }
    }

    /**
     * 架空线从更鼓旁边拉到两百多格外，那头有一台按着电键的电报机、一个采集工和一处工地仓库，两头的路线旗连着，这头有个车夫。这头的电报机一直收着，红石火把就灭着；收不到了火把亮、铃响。
     * 比较器读着更鼓，按着这头电报机的电键：那头一直收着，就是有人在值。
     */
    private static final class Line {
        /** 有玩家远远看得见、却不运转的区块：读得到，不动。 */
        private static final TicketType<ChunkPos> IN_SIGHT = TicketType.create("trtr_test_in_sight", Comparator.comparingLong(ChunkPos::toLong));
        final ServerLevel level;
        final BlockPos[] towers = new BlockPos[3];
        final BlockPos near, far, torch, flag, stoneOutside, depot, landing;
        final UUID gatherer, carter;
        long due;
        final ApplianceBlockEntity instrument;

        Line(Scene scene) {
            level = scene.level;
            LineData data = LineData.get(level);
            SupportBlock head = GridModule.TOWER_HEAD.get();
            for (int i = 0; i < towers.length; i++) {
                towers[i] = scene.works.offset(1 + 120 * i, 4, -2); // clear of the floor of the works
                scene.set(towers[i].below(), Blocks.STONE);
                level.setBlockAndUpdate(towers[i], head.shown(head.defaultBlockState(), 0, 2));
                ((ElectricEndpoint) level.getBlockEntity(towers[i])).ensureElectricJoined();
                Component problem = i == 0 ? null : SupportBlockEntity.string(data.support(towers[i - 1]), data.support(towers[i]), coil());
                scene.helper.assertTrue(problem == null, "Span " + i + ": " + (problem == null ? "" : problem.getString()));
            }
            near = towers[0].offset(-1, -3, 0);
            far = towers[2].west();
            torch = near.north(3);
            for (int up = 1; up <= 3; up++) {
                scene.set(near.above(up), ElectricModule.BUSBAR.get());
                // Boxed in: the bar is bare, and a man who touches it is off sick for two days.
                for (Direction side : Direction.Plane.HORIZONTAL) if (up < 3) scene.set(near.above(up).relative(side), Blocks.STONE);
            }
            scene.set(towers[0].north(), ElectricModule.LEAD_ACID_BATTERY.get());
            BatteryBlockEntity battery = (BatteryBlockEntity) level.getBlockEntity(towers[0].north());
            battery.fill();
            battery.setStoredJoules(battery.capacityJoules());
            for (int z = 0; z <= 4; z++) scene.set(near.offset(0, -1, -z), Blocks.STONE); // the first of them is driven by the comparator on the drum
            scene.set(near, ElectricModule.TELEGRAPH.get());
            scene.set(near.north(2), Blocks.STONE);
            scene.set(near.north(), Blocks.REDSTONE_WIRE);
            level.setBlockAndUpdate(torch, Blocks.REDSTONE_WALL_TORCH.defaultBlockState().setValue(RedstoneWallTorchBlock.FACING, Direction.NORTH));
            scene.set(torch.north(), Blocks.BELL);

            // His flag stands in the last column that runs; the nearer of the two stones lies beyond it.
            flag = new ChunkPos(new ChunkPos(far).x + 1, new ChunkPos(far).z).getBlockAt(15, far.getY(), far.getZ() & 15);
            // The ground begins a little way off: the bare line comes in at the height of a man's head.
            BlockPos.betweenClosed(far.offset(5, -1, -4), flag.offset(10, -1, 4)).forEach(pos -> scene.set(pos, Blocks.STONE));
            scene.set(far.below(), Blocks.STONE);
            scene.set(far, ElectricModule.TELEGRAPH.get());
            ((ApplianceBlockEntity) level.getBlockEntity(far)).setKey(true);
            scene.set(flag, SettlerModule.GATHER_FLAG.get());
            stoneOutside = flag.east(6);
            scene.set(stoneOutside, TRTRBlocks.LOOSE_STONE.get());
            scene.set(flag.west(9), TRTRBlocks.LOOSE_STONE.get());
            SettlerEntity worker = Settlements.spawnSettler(level, scene.settlement(), flag.west());
            worker.assign(Professions.GATHERER, flag);
            gatherer = worker.getUUID();
            instrument = (ApplianceBlockEntity) level.getBlockEntity(near);

            // A site store there, and a route to it from a barrel in the works. Neither end lies in the settlement.
            BlockPos storage = flag.west(5);
            scene.set(storage.north(), Blocks.CHEST);
            scene.set(storage, SettlerModule.STORAGE_FLAG.get());
            SettlerModule.STORAGE_FLAG.get().setPlacedBy(level, storage, level.getBlockState(storage), scene.player, ItemStack.EMPTY);
            landing = storage.west(3);
            depot = scene.works.offset(4, 0, 4);
            scene.set(landing, SettlerModule.ROUTE_FLAG.get());
            scene.set(depot, SettlerModule.ROUTE_FLAG.get());
            scene.set(depot.east(), Blocks.BARREL);
            Component refused = RouteFlagBlock.link(level, scene.player, depot, landing);
            scene.helper.assertTrue(refused == null, "The route is linked: " + (refused == null ? "" : refused.getString()));
            SettlerEntity driver = Settlements.spawnSettler(level, scene.settlement(), depot.west());
            driver.assign(Professions.CARTER, depot);
            carter = driver.getUUID();
        }

        private static ItemStack coil() {
            return Compositions.with(GridModule.CONDUCTOR_COIL.get(), Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 10));
        }

        private LineSupport support(int tower) {
            return LineData.get(level).support(towers[tower]);
        }

        SettlerEntity carter() {
            return (SettlerEntity) level.getEntity(carter);
        }

        Container goods() {
            return (Container) level.getBlockEntity(depot.east());
        }

        double metres() {
            return Math.sqrt(depot.distSqr(landing));
        }

        /** What has arrived in the chest at the far end. */
        int landed(Item item) {
            return ((Container) level.getBlockEntity(flag.west(5).north())).countItem(item);
        }

        /** How the carter is, for the messages. */
        String state() {
            return carter() == null ? "he is gone" : carter().status().getString() + ", off " + carter().offWorkDays() + ", at " + carter().blockPosition().subtract(depot).toShortString()
                    + " with " + carter().jobData() + ", the far end runs " + level.isPositionEntityTicking(landing) + ", day time " + level.getDayTime();
        }

        private long arrives = -1, setOut, delivered = -1;
        private boolean under;

        /**
         * Every tick: notes when he sets out and when the charcoal is there, as it happens. The steps below also wait for chunks to be
         * unloaded, and the server does that only when it has time to spare: on a busy machine they get round to looking long after.
         */
        void watch() {
            if (carter() != null) {
                long now = carter().jobData().contains("arrives") ? carter().jobData().getLong("arrives") : -1;
                if (now >= 0 && arrives < 0) {
                    setOut = level.getGameTime();
                    under = true;
                }
                if (now >= 0) lastDue = now;
                arrives = now;
            }
            if (delivered < 0 && level.isPositionEntityTicking(far) && landed(Items.CHARCOAL) == 40) delivered = level.getGameTime();
        }

        private long lastDue;

        /** He has set out with his load, or empty for home: remembers when he should be there. */
        void setsOut(GameTestHelper helper, int ticks) {
            helper.assertTrue(under, "The carter sets out: " + state());
            due = lastDue;
            helper.assertTrue(Math.abs(due - setOut - ticks) < 5, "He will need " + ticks + " ticks, not " + (due - setOut));
            under = false;
        }

        /** Not before his time, and not long after. */
        void onTime(GameTestHelper helper) {
            long late = level.getGameTime() - due;
            helper.assertTrue(late >= 0 && late < 20, "He arrives when he should, not " + late + " ticks later");
        }

        /** The world is closed and opened again while he is on the way. */
        void restart() {
            SettlerEntity before = carter();
            CompoundTag saved = before.saveWithoutId(new CompoundTag());
            before.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            SettlerEntity after = SettlerModule.SETTLER.get().create(level);
            after.load(saved);
            level.addFreshEntity(after);
        }

        void cut() {
            LineData.get(level).fall(support(1).spans().getFirst(), LineSpan.Down.ICE);
        }

        /** Somebody goes to the tower in the middle and splices it; the near side is live, this one is not. */
        void mend(GameTestHelper helper) {
            FakePlayer hand = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "line-mender"));
            ((SupportBlockEntity) level.getBlockEntity(towers[1])).use(hand, InteractionHand.MAIN_HAND, coil());
            helper.assertTrue(support(1).spans().stream().allMatch(LineSpan::isUp), "The span is spliced");
        }

        void hold(boolean held) {
            ChunkPos at = new ChunkPos(far);
            if (held) level.getChunkSource().addRegionTicket(IN_SIGHT, at, 0, at);
            else level.getChunkSource().removeRegionTicket(IN_SIGHT, at, 0, at);
        }

        /** The near instrument hears the key at the far end and the lamp is out, or the line is silent and the lamp burns and has rung the bell. */
        void hears(GameTestHelper helper, boolean signal) {
            helper.assertTrue(instrument.isReceiving() == signal && level.getBlockState(torch).getValue(RedstoneWallTorchBlock.LIT) != signal
                    && level.getBlockState(torch.north()).getValue(BellBlock.POWERED) != signal, "The near instrument hears the far key: " + signal + ", but it is " + instrument.isReceiving() + ", the lamp " + level.getBlockState(torch).getValue(RedstoneWallTorchBlock.LIT)
                            + ", the bell " + level.getBlockState(torch.north()).getValue(BellBlock.POWERED) + ", at " + level.getDayTime() + " with the far end " + level.isPositionEntityTicking(far) + level.isLoaded(far));
        }

        /** The far end runs, its man with it, and the chunks between are not even loaded. */
        void farEndRuns(GameTestHelper helper) {
            helper.assertTrue(level.isPositionEntityTicking(far) && !level.isLoaded(towers[1]), "The far end runs: " + level.isPositionEntityTicking(far) + ", the middle is not loaded: " + !level.isLoaded(towers[1]));
            helper.assertTrue(level.getEntity(gatherer) instanceof SettlerEntity man && level.isPositionEntityTicking(man.blockPosition()) && man.blockPosition().closerThan(flag, Watches.BUNK_RANGE + 2),
                    "The worker lives at his flag and keeps to the chunks that run");
            hears(helper, true);
            helper.assertTrue(((ApplianceBlockEntity) level.getBlockEntity(far)).isReceiving(), "and hears from the comparator on the drum that the watch is kept");
        }
    }

    /** A lorry ready for the road, with petrol for there and back. */
    private static Lorry lorry(ServerLevel level) {
        Lorry lorry = new Lorry(EngineModule.LORRY.get(), level);
        lorry.motor().addWater(2000);
        lorry.motor().addOil(1000);
        lorry.motor().addFuel(Mixture.of(Heat.AMBIENT_K, Oils.OCTANE, 100));
        lorry.fitTyres(new ItemStack(EngineModule.LEATHER_TYRE.get(), 4));
        return lorry;
    }

    /**
     * 更鼓只管四周五个区块：第五个照常运转，第六个里的实体不动，第八个没有加载。存盘记得它是鼓，没写种类的旧存档是钟；
     * 游戏规则调得比它还小，它就跟着缩小。
     *
     * <p>架空线伸出这一片：远处的终端也在运转，那里的工人不走出去，天天从仓库吃饭；线断了、那头停了、这头没电，电报都哑，接好了自己恢复。
     */
    @GameTest(template = "empty", batch = "watch_drum", timeoutTicks = 20_000)
    public static void aDrumKeepsASmallerSquareAndTheFarEndOfItsLineRunning(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        MinecraftServer server = level.getServer();
        GameRules rules = server.getGameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, server);
        long day = Settlements.day(level) + 1;
        level.setDayTime(day * DAY + 1000);
        Scene scene = new Scene(helper, SettlerModule.WATCH_DRUM.get(), 5, 8000);
        Line line = new Line(scene);
        helper.onEachTick(line::watch);
        scene.stock(new ItemStack(Items.BREAD, 6));
        scene.goTo(scene.works);

        helper.startSequence()
                .thenWaitUntil(() -> {
                    helper.assertTrue(scene.watch().onDuty() != null, "One of the two takes the day watch");
                    scene.first = scene.watch().onDuty();
                    scene.running(scene.first);
                })
                .thenExecute(() -> scene.goTo(helper.absolutePos(new BlockPos(4, 4, 4))))
                .thenIdle(200)
                .thenWaitUntil(() -> {
                    scene.runsNoFurther();
                    line.farEndRuns(helper);
                    helper.assertTrue(line.landed(TRTRItems.LOOSE_STONE.get()) == 1 && !level.isEmptyBlock(line.stoneOutside),
                            "He has picked up the stone that lies in the chunks that run, not the nearer one outside, and handed it in there");
                })
                .thenExecute(() -> { // the server restarts
                    CompoundTag saved = SettlementData.get(level).save(new CompoundTag(), level.registryAccess());
                    CompoundTag old = saved.copy();
                    for (Tag each : old.getList("settlements", Tag.TAG_COMPOUND)) {
                        for (Tag watch : ((CompoundTag) each).getList("watches", Tag.TAG_COMPOUND)) {
                            ((CompoundTag) watch).remove("kind");
                            ((CompoundTag) watch).putString("told", "FOOD");
                        }
                    }
                    helper.assertTrue(SettlementData.load(old, level.registryAccess()).byId(scene.id).watch(scene.works).kind() == Watch.Kind.CLOCK,
                            "A watch saved before there were drums is a clock's");
                    level.getDataStorage().set(SettlementData.NAME, SettlementData.load(saved, level.registryAccess()));
                    helper.assertTrue(scene.watch().kind() == Watch.Kind.DRUM, "The save knows a drum from a clock");
                    BlockPos beyond = line.stoneOutside;
                    ((SettlerEntity) level.getEntity(line.gatherer)).getNavigation().moveTo(beyond.getX(), beyond.getY(), beyond.getZ(), 1); // even sent there he stops short
                    scene.time(day + 1, 0);
                })
                .thenExecuteFor(120, () -> helper.assertTrue(level.getBlockState(scene.comparator).getValue(ComparatorBlock.POWERED), "The comparator does not drop while the watch changes"))
                .thenWaitUntil(() -> {
                    scene.first = scene.watch().onDuty();
                    scene.runsNoFurther();
                    line.farEndRuns(helper);
                    helper.assertTrue(scene.chest().countItem(Items.BREAD) == 4, "Four men, four loaves: " + scene.chest().countItem(Items.BREAD));
                    line.goods().setItem(0, new ItemStack(Items.CHARCOAL, 40));
                })
                // Nobody can walk there: he is on the way for as long as the walk would take, over a restart and a broken line.
                .thenWaitUntil(() -> {
                    helper.assertTrue(line.carter().carriedCount() == 40, "The carter takes the charcoal");
                    line.setsOut(helper, CarterJob.tripTicks(level, line.depot, line.landing));
                })
                .thenWaitUntil(() -> helper.assertTrue(level.getGameTime() > line.due - CarterJob.tripTicks(level, line.depot, line.landing) / 4, "He is most of the way"))
                .thenExecute(line::restart)
                .thenIdle(40)
                .thenExecute(line::cut)
                .thenWaitUntil(() -> {
                    line.hears(helper, false);
                    helper.assertTrue(!level.isLoaded(line.far), "Without the line the far end stops");
                    scene.runsNoFurther();
                })
                .thenWaitUntil(() -> helper.assertTrue(level.getGameTime() > line.due + 20, "His time is up"))
                .thenExecute(() -> {
                    helper.assertTrue(line.carter().carriedCount() == 40 && line.carter().blockPosition().closerThan(line.depot, Watches.BUNK_RANGE + 2), "but the far end stands still, so he waits with the load: " + line.carter().carriedCount() + " at " + line.carter().blockPosition().subtract(line.depot));
                    line.due = level.getGameTime();
                    line.mend(helper);
                })
                .thenWaitUntil(() -> {
                    line.farEndRuns(helper);
                    helper.assertTrue(line.landed(Items.CHARCOAL) == 40 && line.goods().isEmpty() && line.carter().carriedCount() == 0, "The charcoal is in the site store, all of it and once");
                    helper.assertTrue(line.delivered - line.due < 0.6 * CarterJob.tripTicks(level, line.depot, line.landing), "He did not start afresh after the restart: " + (line.delivered - line.due));
                    line.setsOut(helper, CarterJob.tripTicks(level, line.depot, line.landing));
                })
                .thenWaitUntil(() -> helper.assertTrue(line.carter() != null && line.carter().blockPosition().closerThan(line.depot, 5), "The carter is back"))
                .thenExecute(() -> {
                    line.onTime(helper);
                    for (int slot = 0; slot < 3; slot++) line.goods().setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
                    scene.cart = new OxCart(HaulageModule.OX_CART.get(), level);
                    scene.cart.moveTo(Vec3.atBottomCenterOf(scene.works.offset(5, 0, 1)), 180, 0);
                    level.addFreshEntity(scene.cart);
                    scene.horse = EntityType.HORSE.create(level);
                    scene.horse.setTamed(true);
                    scene.horse.moveTo(Vec3.atBottomCenterOf(scene.works.offset(5, 0, -1)), 180, 0);
                    level.addFreshEntity(scene.horse);
                    scene.cart.hitch(scene.horse);
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(scene.cart.countItem(Items.COBBLESTONE) == 3 * 64, "He loads the cart: " + line.state());
                    line.setsOut(helper, RoadRules.cartTicks(line.metres(), 0, com.trtr.process.Muscle.Beast.HORSE, com.trtr.component.Weights.kg(scene.cart)));
                })
                .thenExecute(() -> scene.time(day + 1, DUSK + 1000))
                .thenWaitUntil(() -> helper.assertTrue(line.carter() != null && line.carter().blockPosition().closerThan(line.landing, 5), "The carter is there"))
                .thenExecute(() -> line.onTime(helper))
                .thenIdle(300) // night: he unloads in the morning, and stays by the flag till then
                .thenExecute(() -> {
                    helper.assertTrue(line.landing.equals(line.carter().getRestrictCenter()) && line.carter().blockPosition().closerThan(line.landing, Watches.BUNK_RANGE + 2), "He spends the night by the flag at the far end");
                    scene.time(day + 2, 0);
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(line.landed(Items.COBBLESTONE) == 3 * 64 && line.goods().isEmpty() && scene.cart.isEmpty(), "The stone is in the site store");
                    helper.assertTrue(scene.cart.hitched() && scene.cart.position().closerThan(line.landing.getCenter(), 9) && scene.horse.distanceTo(scene.cart) < 5, "Cart and horse have come with him");
                    line.setsOut(helper, RoadRules.cartTicks(line.metres(), 0, com.trtr.process.Muscle.Beast.HORSE, 0));
                })
                .thenWaitUntil(() -> helper.assertTrue(line.carter() != null && line.carter().blockPosition().closerThan(line.depot, 5), "The carter is home with the cart"))
                // And once more with a lorry in the cart's place.
                .thenExecute(() -> {
                    line.onTime(helper);
                    helper.assertTrue(scene.cart.isEmpty() && scene.cart.hitched() && scene.cart.position().closerThan(line.depot.getCenter(), 9) && scene.horse.distanceTo(scene.cart) < 5, "Cart and horse are home too");
                    scene.cart.unhitch();
                    scene.cart.discard();
                    scene.horse.discard();
                    scene.lorry = lorry(level);
                    scene.lorry.moveTo(Vec3.atBottomCenterOf(scene.works.offset(5, 0, 1)), 180, 0);
                    level.addFreshEntity(scene.lorry);
                    for (int slot = 0; slot < 3; slot++) line.goods().setItem(slot, new ItemStack(Items.GRAVEL, 64));
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(scene.lorry.countItem(Items.GRAVEL) == 3 * 64, "He loads the lorry: " + line.state() + " " + scene.lorry.status().getString() + " at " + scene.lorry.blockPosition().subtract(line.depot));
                    line.setsOut(helper, scene.lorry.tripTicks(line.metres(), 0));
                })
                .thenWaitUntil(() -> helper.assertTrue(line.carter() != null && line.carter().blockPosition().closerThan(line.landing, 5), "The carter is there with the lorry"))
                .thenExecute(() -> {
                    line.onTime(helper);
                    Lorry same = lorry(level);
                    for (int slot = 0; slot < 3; slot++) same.setItem(slot, new ItemStack(Items.GRAVEL, 64));
                    same.burnTrip(line.metres(), 0);
                    double left = Oils.joules(scene.lorry.motor().fuel());
                    helper.assertTrue(left < Oils.joules(lorry(level).motor().fuel()) && Math.abs(left / Oils.joules(same.motor().fuel()) - 1) < 1e-9, "It has burnt the fuel of one trip: " + left);
                })
                .thenWaitUntil(() -> helper.assertTrue(line.landed(Items.GRAVEL) == 3 * 64 && line.landed(Items.COBBLESTONE) == 3 * 64 && line.goods().isEmpty() && scene.lorry.isEmpty()
                        && scene.lorry.position().closerThan(line.landing.getCenter(), 9), "The gravel is in the site store, and the lorry beside it"))
                // The line is whole, but the far end stands still, in sight of somebody who does not come near.
                .thenExecute(() -> {
                    line.hold(true);
                    rules.getRule(GridModule.RULE_KEEP_LOADED).set(false, server);
                })
                .thenWaitUntil(() -> {
                    helper.assertTrue(level.isLoaded(line.far) && !level.isPositionEntityTicking(line.far), "The far end stands still");
                    line.hears(helper, false);
                })
                .thenExecute(() -> level.updateNeighborsAt(line.near.above(), Blocks.AIR))
                .thenExecuteFor(40, () -> line.hears(helper, false))
                .thenExecute(() -> {
                    line.hold(false);
                    rules.getRule(GridModule.RULE_KEEP_LOADED).set(true, server);
                })
                .thenWaitUntil(() -> line.farEndRuns(helper))
                .thenExecute(() -> scene.set(line.towers[0].north(), Blocks.AIR))
                .thenWaitUntil(() -> {
                    line.hears(helper, false);
                    helper.assertTrue(level.isPositionEntityTicking(line.far), "A dead line keeps its ends running all the same");
                    scene.first = scene.watch().onDuty();
                    helper.assertTrue(scene.first != null && scene.chest().countItem(Items.BREAD) == 0 && scene.chest().countItem(TRTRItems.LOOSE_STONE.get()) == 0, "Nobody has eaten twice, and no stone has flown home");
                })
                .thenExecute(() -> rules.getRule(SettlerModule.RULE_WATCH_RADIUS).set(3, server))
                .thenWaitUntil(() -> {
                    helper.assertTrue(!level.isPositionEntityTicking(scene.battery) && !level.isPositionEntityTicking(scene.works.offset(16 * 4, 0, 0)), "The game rule draws the square in");
                    helper.assertTrue(scene.first.equals(scene.watch().onDuty()) && level.isPositionEntityTicking(scene.works.offset(16 * 3, 0, 0)), "and the watch goes on");
                })
                .thenExecute(() -> {
                    for (BlockPos tower : line.towers) scene.set(tower, Blocks.AIR);
                    scene.lorry.discard();
                    scene.end();
                })
                .thenSucceed();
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
        Scene scene = new Scene(helper, SettlerModule.WATCHMAN_CLOCK.get(), 9, 4000);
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
                .thenWaitUntil(() -> helper.assertTrue(scene.watch().why() == Watch.Stop.FOOD && !level.getBlockState(scene.comparator).getValue(ComparatorBlock.POWERED),
                        "No food, no watch, and the comparator says so: " + scene.watch().why()))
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
                .thenExecute(scene::end)
                .thenSucceed();
    }
}
