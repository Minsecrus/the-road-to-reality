package com.trtr.settler;

import java.util.Comparator;
import java.util.EnumSet;

import com.trtr.process.TownRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** 干活以外的一天（docs/021 过日子）：早上提水，天冷烤火，夜里睡在床上，病了躺着。 */
final class Habits {
    /** 走到一处，待一会儿，做一件事。 */
    private abstract static class Errand extends Goal {
        final SettlerEntity settler;
        final Reach reach;
        int restUntil;
        int wait;

        Errand(SettlerEntity settler) {
            this.settler = settler;
            reach = new Reach(settler);
            setFlags(EnumSet.of(Goal.Flag.MOVE, Goal.Flag.LOOK));
        }

        @Nullable
        ServerLevel awake() {
            return settler.level() instanceof ServerLevel server && !settler.isTrader() && settler.settlement() != null && settler.tickCount >= restUntil && !settler.isPassenger() ? server : null;
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }

        @Override
        public void stop() {
            settler.getNavigation().stop();
        }
    }

    /**
     * 镇上着了火：提得动桶的都去，打水、跑、泼，一趟一趟，火灭了才散。没有水、没有桶，就只能看着它烧。
     */
    static final class Douse extends Errand {
        private static final int FAR = 48, POUR_TICKS = 5;
        private BlockPos fire;
        private Amenities.WaterPoint point;
        private boolean full;

        Douse(SettlerEntity settler) {
            super(settler);
        }

        @Override
        public boolean canUse() {
            ServerLevel level = awake();
            if (level == null || settler.offWorkDays() > 0 || !settler.settlement().contains(settler.blockPosition())) return false;
            fire = nearest(level);
            if (fire == null) return false;
            point = full ? null : Amenities.of(level, settler.settlement()).nearest(level, settler.blockPosition(), TownRules.PAIL_MB);
            return full || point != null;
        }

        private BlockPos nearest(ServerLevel level) {
            return com.trtr.town.FireWatch.burning(level, settler.settlement()).stream().filter(each -> each.closerThan(settler.blockPosition(), FAR))
                    .min(Comparator.comparingDouble(each -> each.distSqr(settler.blockPosition()))).orElse(null);
        }

        @Override
        public void start() {
            if (settler.isSleeping()) settler.stopSleeping();
            go();
        }

        private void go() {
            settler.hold(new ItemStack(full ? Items.WATER_BUCKET : Items.BUCKET), 1200);
            reach.start(full ? fire : point.at());
            wait = full ? POUR_TICKS : TownRules.FILL_TICKS;
        }

        @Override
        public boolean canContinueToUse() {
            return fire != null;
        }

        @Override
        public void tick() {
            if (fire == null) return;
            ServerLevel level = (ServerLevel) settler.level();
            if (settler.tickCount % 10 == 0 && full && !(level.getBlockState(fire).getBlock() instanceof net.minecraft.world.level.block.BaseFireBlock)) {
                fire = nearest(level);
                if (fire == null) return;
                go();
            }
            BlockPos target = full ? fire : point.at();
            settler.getLookControl().setLookAt(target.getCenter());
            if (!reach.arrived()) {
                if (reach.step()) return;
                fire = null;
                restUntil = settler.tickCount + 200;
                return;
            }
            settler.getNavigation().stop();
            if (--wait > 0) return;
            settler.swing(InteractionHand.MAIN_HAND);
            if (full) {
                com.trtr.town.FireWatch.douse(level, fire);
                full = false;
            } else {
                full = point.draw(level, TownRules.PAIL_MB, 1) >= TownRules.PAIL_MB - 1e-3;
            }
            fire = nearest(level);
            if (fire == null) return;
            if (!full) point = Amenities.of(level, settler.settlement()).nearest(level, settler.blockPosition(), TownRules.PAIL_MB);
            if (!full && point == null) fire = null;
            else go();
        }
    }

    /**
     * 河水漫上来、或者照眼下的雨很快要漫岸：离开低处，往镇里高一点的干地去，等水退了再回来。
     */
    static final class FleeFlood extends Errand {
        private static final int SEARCH = 16, CLIMB = 8;
        @Nullable
        private BlockPos refuge;

        FleeFlood(SettlerEntity settler) {
            super(settler);
        }

        @Override
        public boolean canUse() {
            ServerLevel level = awake();
            if (level == null || !settler.settlement().contains(settler.blockPosition())) return false;
            if (!com.trtr.town.FloodWatch.threatened(level, settler.blockPosition())) return false;
            refuge = highGround(level, settler.blockPosition(), settler.settlement());
            if (refuge == null) {
                restUntil = settler.tickCount + 100;
                return false;
            }
            return true;
        }

        @Nullable
        private static BlockPos highGround(ServerLevel level, BlockPos from, Settlement settlement) {
            BlockPos best = null;
            double bestScore = Double.NEGATIVE_INFINITY;
            int minY = from.getY() + 1, maxY = from.getY() + CLIMB;
            for (int dx = -SEARCH; dx <= SEARCH; dx++) {
                for (int dz = -SEARCH; dz <= SEARCH; dz++) {
                    if (dx * dx + dz * dz > SEARCH * SEARCH) continue;
                    int x = from.getX() + dx, z = from.getZ() + dz;
                    for (int y = maxY; y >= minY; y--) {
                        BlockPos pos = new BlockPos(x, y, z);
                        if (!level.isLoaded(pos) || !settlement.contains(pos)) continue;
                        if (com.trtr.water.Waters.flooded(level, pos)) continue;
                        if (!level.getBlockState(pos.below()).blocksMotion() || !level.getBlockState(pos).isAir() || !level.getBlockState(pos.above()).isAir()) continue;
                        double score = (y - from.getY()) * 4.0 - Math.sqrt(dx * dx + dz * dz);
                        if (score > bestScore) {
                            bestScore = score;
                            best = pos;
                        }
                        break;
                    }
                }
            }
            return best;
        }

        @Override
        public void start() {
            if (settler.isSleeping()) settler.stopSleeping();
            reach.start(refuge);
        }

        @Override
        public boolean canContinueToUse() {
            return refuge != null && settler.level() instanceof ServerLevel level
                    && (com.trtr.town.FloodWatch.threatened(level, settler.blockPosition()) || !reach.arrived());
        }

        @Override
        public void tick() {
            if (refuge == null) return;
            if (!reach.arrived()) {
                if (!reach.step()) {
                    refuge = null;
                    restUntil = settler.tickCount + 100;
                }
            } else {
                settler.getNavigation().stop();
                if (settler.tickCount % 40 == 0 && settler.level() instanceof ServerLevel level
                        && !com.trtr.town.FloodWatch.threatened(level, settler.blockPosition())
                        && !com.trtr.water.Waters.flooded(level, settler.settlement().center())) {
                    refuge = null;
                }
            }
        }
    }

    /** 一天提一桶水：井、水龙头、溪边，离得远就多走几步。打不上来就提着空桶等。 */
    static final class FetchWater extends Errand {
        @Nullable
        private Amenities.WaterPoint point;
        private static final int ASK_AGAIN = 400;

        FetchWater(SettlerEntity settler) {
            super(settler);
        }

        @Override
        public boolean canUse() {
            ServerLevel level = awake();
            if (level == null || !level.isDay() || settler.offWorkDays() > 0 || settler.drankOn(Settlements.day(level)) || settler.busy()) return false;
            Settlement settlement = settler.settlement();
            if (!settlement.contains(settler.blockPosition())) return false; // out at a site: he drinks what they have there
            Amenities places = Amenities.of(level, settlement);
            if (places.water().isEmpty()) return false;
            point = places.nearest(level, settler.blockPosition(), TownRules.WATER_MB);
            boolean dry = point == null;
            if (dry) point = places.water().stream().min(Comparator.comparingDouble(each -> each.at().distSqr(settler.blockPosition()))).orElseThrow();
            if (dry && !settler.thirsty()) settler.thirst(true);
            restUntil = settler.tickCount + ASK_AGAIN;
            return Awake.joined(level, settler.blockPosition(), point.at());
        }

        @Override
        public void start() {
            reach.start(point.at());
            wait = TownRules.FILL_TICKS;
            settler.hold(new ItemStack(Items.BUCKET), 2400);
        }

        @Override
        public boolean canContinueToUse() {
            return point != null;
        }

        @Override
        public void tick() {
            if (point == null) return;
            settler.getLookControl().setLookAt(point.at().getCenter());
            if (!reach.arrived()) {
                if (reach.step()) return;
                point = null;
                return;
            }
            settler.getNavigation().stop();
            if (--wait > 0) return;
            ServerLevel level = (ServerLevel) settler.level();
            double got = point.draw(level, TownRules.WATER_MB, 1);
            settler.swing(InteractionHand.MAIN_HAND);
            if (got >= TownRules.WATER_MB - 1e-3) {
                settler.drink(Settlements.day(level));
                settler.hold(new ItemStack(Items.WATER_BUCKET), 200);
                settler.playSound(net.minecraft.sounds.SoundEvents.BUCKET_FILL, 0.6F, 1);
            } else {
                settler.thirst(true);
                settler.hold(new ItemStack(Items.BUCKET), ASK_AGAIN);
            }
            point = null;
        }
    }

    /** 夜里上床睡；病了白天也躺着。床不够的围着营火坐。 */
    static final class Rest extends Errand {
        @Nullable
        private BlockPos bed;

        Rest(SettlerEntity settler) {
            super(settler);
        }

        private boolean due(ServerLevel level) {
            boolean night = !level.isDay() && !(settler.profession() != null && settler.profession().roundTheClock()) && !settler.busy();
            return night || settler.offWorkDays() > 0;
        }

        @Override
        public boolean canUse() {
            ServerLevel level = awake();
            if (level == null || !due(level)) return false;
            restUntil = settler.tickCount + 200;
            Settlement settlement = settler.settlement();
            if (!settlement.contains(settler.blockPosition()) || Watches.bunkedOut(settlement, settler)) return false;
            bed = Amenities.of(level, settlement).beds().stream().filter(each -> free(level, each)).min(Comparator.comparingDouble(each -> each.distSqr(settler.blockPosition()))).orElse(null);
            return bed != null && Awake.joined(level, settler.blockPosition(), bed);
        }

        private static boolean free(ServerLevel level, BlockPos bed) {
            BlockState state = level.isLoaded(bed) ? level.getBlockState(bed) : null;
            if (state == null || !(state.getBlock() instanceof BedBlock) || state.getValue(BedBlock.OCCUPIED)) return false;
            // The bed somebody of flesh and blood gets up from in the morning is his.
            return level.getServer().getPlayerList().getPlayers().stream().noneMatch(player -> player.getRespawnPosition() != null && player.getRespawnPosition().distManhattan(bed) <= 1);
        }

        @Override
        public void start() {
            reach.start(bed);
        }

        @Override
        public boolean canContinueToUse() {
            return bed != null && settler.level() instanceof ServerLevel level && due(level);
        }

        @Override
        public void tick() {
            if (bed == null || settler.isSleeping()) return;
            if (reach.arrived()) {
                ServerLevel level = (ServerLevel) settler.level();
                if (free(level, bed)) {
                    settler.getNavigation().stop();
                    settler.hold(ItemStack.EMPTY, 1);
                    settler.startSleeping(bed);
                } else bed = null; // somebody was quicker
            } else if (!reach.step()) {
                bed = null;
                restUntil = settler.tickCount + 600;
            }
        }

        @Override
        public void stop() {
            super.stop();
            if (settler.isSleeping()) settler.stopSleeping();
            bed = null;
        }
    }

    /** 屋里没火：收工以后、上工以前都挤在营火边上。 */
    static final class WarmUp extends Errand {
        private static final int NEAR = 3;

        WarmUp(SettlerEntity settler) {
            super(settler);
        }

        private boolean due() {
            long hour = settler.level().getDayTime() % 24000;
            return settler.plight() == Plight.COLD && (hour > 11_000 && hour < 13_500 || hour < 800) && !settler.busy();
        }

        @Override
        public boolean canUse() {
            ServerLevel level = awake();
            return level != null && due() && Settlements.isLitCampfire(level, settler.settlement().center());
        }

        @Override
        public void start() {
            reach.start(settler.settlement().center());
        }

        @Override
        public boolean canContinueToUse() {
            return due();
        }

        @Override
        public void tick() {
            BlockPos fire = settler.settlement().center();
            settler.getLookControl().setLookAt(fire.getCenter());
            if (settler.blockPosition().closerThan(fire, NEAR)) settler.getNavigation().stop();
            else if (!reach.step()) restUntil = settler.tickCount + 200;
        }
    }

    private Habits() {}
}
