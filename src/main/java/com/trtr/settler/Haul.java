package com.trtr.settler;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import com.trtr.barge.BargeEntity;
import com.trtr.component.Weights;
import com.trtr.engine.Chauffeur;
import com.trtr.engine.Lorry;
import com.trtr.haulage.OxCart;
import com.trtr.process.EngineRules;
import com.trtr.process.HaulageRules;
import com.trtr.process.RoadRules;
import com.trtr.storage.ToteItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Leashable;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

/**
 * 车夫、船工用的车船（docs/021 职业表；docs/018 固体物流）：停在路线旗旁、套好牲口的牛车（haulage.OxCart，54 格）、
 * 加了油的载货汽车（engine.Lorry，54 格），泊在码头边的驳船（barge.BargeEntity，108 格）。找车、认车、装卸和水路通不通都在这里；走哪一趟由 {@link CarterJob} 定。
 *
 * <p>一辆车一个车夫：谁先用上，车上就记着他，直到他不在了或改了行。玩家坐着、牵着的不碰。
 */
final class Haul {
    /** 车船离旗这么近算停在旗边，够得着装卸。 */
    static final int REACH = 9;
    /** 牲口落后这么远，车夫停下来等。 */
    private static final double WAIT_GAP = 5;
    /** 落后这么远，他回头去找。 */
    private static final double LOST_GAP = 10;
    /** 他那辆车离他这么远还认得；再远就当被人弄走了。 */
    private static final double STRAY = 64;
    /** 走到离车这么近就上车。 */
    private static final double BOARDING = 3.5;
    private static final String CREW = "trtr_crew";
    private static final String VEHICLE = "vehicle";
    /** 汽车开不过去：到这一刻为止不再试。 */
    private static final String NO_ROAD = "lorry_no_road_until";
    private static final int NO_ROAD_TICKS = 6000;
    private static final int BERTH = 5;
    /** 车停在离旗这么多格以内，斜着也还在 {@link #REACH} 里。 */
    private static final int PARKING = 6;
    private static final int MAX_WATER_CELLS = 60000;

    // ---- 找车找船

    /** 旗边能用的车：有开得了的汽车就不套牛。 */
    @Nullable
    static Entity wagon(SettlerEntity worker, ServerLevel level, BlockPos... stops) {
        Entity mine = worker.jobData().hasUUID(VEHICLE) ? level.getEntity(worker.jobData().getUUID(VEHICLE)) : null;
        if (mine instanceof OxCart loaded && !loaded.isEmpty()) return cart(worker, level, stops); // finish the trip he is on
        Lorry lorry = level.getGameTime() < worker.jobData().getLong(NO_ROAD) ? null : vehicle(Lorry.class, worker, level, Lorry::roadworthy, stops);
        return lorry != null ? lorry : cart(worker, level, stops);
    }

    @Nullable
    static OxCart cart(SettlerEntity worker, ServerLevel level, BlockPos... stops) {
        return vehicle(OxCart.class, worker, level, cart -> cart.animal() != null && !heldByPlayer(cart.animal())
                && !(cart.animal().getControllingPassenger() instanceof Player), stops);
    }

    @Nullable
    static BargeEntity barge(SettlerEntity worker, ServerLevel level, BlockPos... stops) {
        return vehicle(BargeEntity.class, worker, level, barge -> barge.isInWater()
                && (barge.getLeashHolder() == null || barge.getLeashHolder() instanceof LeashFenceKnotEntity), stops);
    }

    /** 已经在用的那辆优先（走在半路上时离哪面旗都远），否则是旗边没人用的最近一辆。 */
    @Nullable
    private static <T extends Entity> T vehicle(Class<T> kind, SettlerEntity worker, ServerLevel level, Predicate<T> usable, BlockPos... stops) {
        Predicate<T> free = vehicle -> vehicle.isAlive() && vehicle.getPassengers().stream().noneMatch(Player.class::isInstance)
                && usable.test(vehicle) && !takenByOther(level, vehicle, worker);
        if (worker.jobData().hasUUID(VEHICLE)) {
            Entity mine = level.getEntity(worker.jobData().getUUID(VEHICLE));
            if (kind.isInstance(mine) && mine.distanceToSqr(worker) <= STRAY * STRAY && free.test(kind.cast(mine))) return kind.cast(mine);
        }
        for (BlockPos stop : stops) {
            if (stop == null) continue;
            T best = null;
            for (T vehicle : level.getEntitiesOfClass(kind, new AABB(stop).inflate(REACH, 4, REACH), free)) {
                if (near(vehicle, stop) && (best == null || distance(vehicle, stop) < distance(best, stop))) best = vehicle;
            }
            if (best != null) return best;
        }
        return null;
    }

    private static boolean heldByPlayer(Mob animal) {
        return animal.getLeashHolder() instanceof Player;
    }

    @Nullable
    private static UUID crew(Entity vehicle) {
        return vehicle.getPersistentData().hasUUID(CREW) ? vehicle.getPersistentData().getUUID(CREW) : null;
    }

    static boolean crewed(ServerLevel level, Entity vehicle) {
        UUID crew = crew(vehicle);
        return crew != null && level.getEntity(crew) instanceof SettlerEntity man && man.isAlive() && man.profession() instanceof CarterJob;
    }

    private static boolean takenByOther(ServerLevel level, Entity vehicle, SettlerEntity worker) {
        UUID crew = crew(vehicle);
        return crew != null && !crew.equals(worker.getUUID()) && level.getEntity(crew) instanceof SettlerEntity other
                && other.isAlive() && other.profession() instanceof CarterJob;
    }

    static void claim(Entity vehicle, SettlerEntity worker) {
        vehicle.getPersistentData().putUUID(CREW, worker.getUUID());
        worker.jobData().putUUID(VEHICLE, vehicle.getUUID());
    }

    static double distance(Entity vehicle, BlockPos flag) {
        return Math.hypot(vehicle.getX() - flag.getX() - 0.5, vehicle.getZ() - flag.getZ() - 0.5);
    }

    static boolean near(Entity vehicle, BlockPos flag) {
        return distance(vehicle, flag) <= REACH && Math.abs(vehicle.getY() - flag.getY()) <= 4;
    }

    // ---- 装卸

    /** 这一趟要装什么：这样的东西还要几件；装上了说一声，好接着数。 */
    interface Order {
        Order EVERYTHING = stack -> Integer.MAX_VALUE;

        int wants(ItemStack stack);

        default void loaded(ItemStack stack) {}

        static Order of(Predicate<ItemStack> what) {
            return stack -> what.test(stack) ? Integer.MAX_VALUE : 0;
        }
    }

    /** 装多重就不再装了，千克：牛和船装到一天运得最多的那个数，汽车照额定的载重。背着走的看占几格，不看重量。 */
    private static double rated(@Nullable Entity vehicle) {
        return vehicle instanceof OxCart ? HaulageRules.cartBest() : vehicle instanceof BargeEntity ? RoadRules.bargeBest()
                : vehicle instanceof Lorry ? 1000 * EngineRules.LORRY_RATED_TONNES : Double.POSITIVE_INFINITY;
    }

    /**
     * 照单子往货舱里装，装到 vehicle 该装的重量为止；一口气最多 most 千克，一件就比这重的单独搬。返回装了多少千克，0 是没得装。
     * simulate 只估一口气装得了多少。
     */
    static double load(List<Store.Free> from, Container hold, @Nullable Entity vehicle, Order order, double most, boolean simulate) {
        double left = rated(vehicle) - (vehicle == null ? 0 : Weights.kg(hold)), moved = 0;
        for (Store.Free free : from) {
            if (moved >= most) break;
            ItemStack present = free.stack();
            int wanted = present.isEmpty() ? 0 : Math.min(free.count(), order.wants(present));
            if (wanted <= 0) continue;
            double each = Weights.kgEach(present);
            int bearable = (int) Math.min(wanted, Math.min(left, most - moved) / each);
            if (bearable <= 0 && moved == 0 && (left >= each || !laden(hold))) bearable = 1; // one thing heavier than a whole load still has to go
            int room = bearable <= 0 ? 0 : bearable - stow(hold, present.copyWithCount(bearable), vehicle != null, true).getCount();
            ItemStack taken = room <= 0 ? ItemStack.EMPTY : free.chest().extractItem(free.slot(), room, simulate);
            if (taken.isEmpty()) continue;
            left -= Weights.kg(taken);
            moved += Weights.kg(taken);
            if (simulate) continue;
            order.loaded(taken);
            stow(hold, taken, vehicle != null, false);
        }
        return moved;
    }

    /** 装进货舱：车船上有没封的周转箱就先装箱（crates），一箱一卸；背着走的不装，一个人抱不动几箱。返回装不下的。 */
    static ItemStack stow(Container hold, ItemStack stack, boolean crates, boolean simulate) {
        ItemStack rest = stack;
        for (int slot = 0; slot < hold.getContainerSize() && crates && !rest.isEmpty(); slot++) {
            if (!ToteItem.open(hold.getItem(slot))) continue;
            rest = ToteItem.insert(hold.getItem(slot), rest, simulate);
            if (!simulate) hold.setChanged();
        }
        return ItemHandlerHelper.insertItemStacked(new net.neoforged.neoforge.items.wrapper.InvWrapper(hold), rest, simulate);
    }

    /** 往 to 里放至多 budget 千克（一件也没搬过的时候，再重也搬一件）。返回剩下的。 */
    private static ItemStack put(ItemStack stack, List<IItemHandler> to, double[] budget, boolean simulate) {
        if (stack.isEmpty() || budget[0] <= 0) return stack;
        double each = Weights.kgEach(stack);
        int count = (int) Math.min(stack.getCount(), budget[0] / each);
        if (count <= 0 && budget[1] > 0) return stack;
        count = Math.max(1, count);
        ItemStack rest = stack.copyWithCount(count);
        for (IItemHandler handler : to) {
            if (rest.isEmpty()) break;
            rest = ItemHandlerHelper.insertItemStacked(handler, rest, simulate);
        }
        double kg = (count - rest.getCount()) * each;
        budget[0] -= kg;
        budget[1] += kg;
        return stack.copyWithCount(stack.getCount() - count + rest.getCount());
    }

    /**
     * 货舱里的东西卸进容器，一口气最多 most 千克，卸不下的留在车上。没封的周转箱把货取出来，空箱留在车上下趟用；封着的整箱交到。
     * 返回卸了多少千克，0 是一件也卸不下。simulate 只问。
     */
    static double unload(Container hold, List<IItemHandler> to, double most, boolean simulate) {
        double[] budget = {most, 0};
        for (int slot = 0; slot < hold.getContainerSize() && budget[0] > 0; slot++) {
            ItemStack present = hold.getItem(slot);
            if (present.isEmpty()) continue;
            if (ToteItem.open(present)) {
                if (ToteItem.empty(present)) continue;
                ItemStack box = present.copy();
                ToteItem.rewrite(box, inside -> put(inside, to, budget, simulate));
                if (!simulate) hold.setItem(slot, box);
            } else {
                ItemStack rest = put(present, to, budget, simulate);
                if (!simulate && rest.getCount() != present.getCount()) hold.setItem(slot, rest);
            }
        }
        return budget[1];
    }

    /** 车上有没有要卸的货；没封的空周转箱是家什，不算货。 */
    static boolean laden(Container hold) {
        for (int slot = 0; slot < hold.getContainerSize(); slot++) {
            ItemStack stack = hold.getItem(slot);
            if (!stack.isEmpty() && !(ToteItem.open(stack) && ToteItem.empty(stack))) return true;
        }
        return false;
    }

    /** 车上已经有几件合 what 的，周转箱里的也算。 */
    static int aboard(Container hold, Predicate<ItemStack> what) {
        int count = 0;
        for (int slot = 0; slot < hold.getContainerSize(); slot++) {
            ItemStack stack = hold.getItem(slot);
            if (ToteItem.open(stack)) {
                count += stack.getOrDefault(net.minecraft.core.component.DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.EMPTY)
                        .nonEmptyStream().filter(what).mapToInt(ItemStack::getCount).sum();
            } else if (!stack.isEmpty() && what.test(stack)) {
                count += stack.getCount();
            }
        }
        return count;
    }

    /** store 那处的常备牌还缺的，车上已经有的不再要：回程就带这些。 */
    static Order lacking(Store store, Container hold) {
        List<Stockroom.Card> cards = store.lacking();
        int[] left = cards.stream().mapToInt(card -> store.shortOf(card.sample()) - aboard(hold, card::matches)).toArray();
        return new Order() {
            @Override
            public int wants(ItemStack stack) {
                for (int i = 0; i < left.length; i++) if (left[i] > 0 && cards.get(i).matches(stack)) return left[i];
                return 0;
            }

            @Override
            public void loaded(ItemStack stack) {
                for (int i = 0; i < left.length; i++) {
                    if (left[i] <= 0 || !cards.get(i).matches(stack)) continue;
                    left[i] -= stack.getCount();
                    return;
                }
            }
        };
    }

    // ---- 牵车

    /**
     * 走一刻：牲口跟着他，落得远了他就慢下来、停下来等，再远就回头去牵。返回 true 时这一刻他不往前走。
     * 由 WorkGoal 在他走路时每刻调用。
     */
    static boolean leadOn(SettlerEntity worker, OxCart cart) {
        cart.leadBy(worker);
        Mob animal = cart.animal();
        if (animal == null) return false;
        double gap = worker.distanceTo(animal);
        if (gap > LOST_GAP) {
            if (worker.getNavigation().isDone() || worker.tickCount % 20 == 0) worker.getNavigation().moveTo(animal, 1.0);
            return true;
        }
        if (gap > WAIT_GAP) {
            worker.getNavigation().stop();
            return true;
        }
        worker.getNavigation().setSpeedModifier(gap > WAIT_GAP - 1.5 ? 0.6 : 0.9);
        return false;
    }

    // ---- 开车

    /** 开汽车去 target 的一刻：走到车边，起动，坐上去，到了下车，剩下几步自己走。返回 true 时这一刻他不走路。 */
    static boolean driveOn(SettlerEntity worker, Lorry lorry, BlockPos target) {
        if (worker.getVehicle() == lorry) {
            Chauffeur.Progress progress = lorry.driveTo(target);
            if (progress == Chauffeur.Progress.DRIVING) {
                lorry.startedBy(worker);
                return true;
            }
            worker.stopRiding();
            if (progress == Chauffeur.Progress.STUCK) worker.jobData().putLong(NO_ROAD, worker.level().getGameTime() + NO_ROAD_TICKS);
            return false;
        }
        if (near(lorry, target)) return false; // it stands where he is going
        if (worker.distanceTo(lorry) > BOARDING) {
            if (worker.getNavigation().isDone() || worker.tickCount % 20 == 0) worker.getNavigation().moveTo(lorry, 1.0);
            return true;
        }
        worker.getNavigation().stop();
        if (lorry.startedBy(worker)) worker.startRiding(lorry);
        return true;
    }

    // ---- 隔着停着的地

    /** 车到了 flag 那头停在哪儿：地方平、站得下车也站得下牲口、没停着别的车。找不到返回 null。 */
    @Nullable
    private static Parking parking(ServerLevel level, Entity vehicle, BlockPos flag) {
        Mob animal = vehicle instanceof OxCart cart ? cart.animal() : null;
        return BlockPos.betweenClosedStream(flag.offset(-PARKING, -2, -PARKING), flag.offset(PARKING, 2, PARKING)).map(BlockPos::immutable)
                .sorted(java.util.Comparator.comparingDouble(pos -> pos.distSqr(flag))).filter(pos -> Awake.at(level, pos))
                .flatMap(pos -> Direction.Plane.HORIZONTAL.stream().map(way -> new Parking(Vec3.atBottomCenterOf(pos), way.toYRot())))
                .filter(spot -> stands(level, vehicle, spot.at()) && (animal == null || stands(level, animal, OxCart.inFront(spot.at(), spot.yaw()))))
                .findFirst().orElse(null);
    }

    private record Parking(Vec3 at, float yaw) {}

    private static boolean stands(ServerLevel level, Entity body, Vec3 at) {
        AABB hull = body.getDimensions(Pose.STANDING).makeBoundingBox(at);
        return level.noCollision(body, hull) && !level.noCollision(body, hull.move(0, -0.5, 0)) && !level.containsAnyLiquid(hull)
                && level.getEntities(body, hull, other -> other instanceof Container).isEmpty();
    }

    /** 人和车一起出现在 flag 那头。那头停不下车返回 false，谁也没动。 */
    static boolean arrive(ServerLevel level, SettlerEntity worker, @Nullable Entity vehicle, BlockPos flag) {
        Parking spot = vehicle == null ? null : parking(level, vehicle, flag);
        if (vehicle != null && spot == null) return false;
        worker.stopRiding();
        worker.getNavigation().stop();
        worker.teleportTo(flag.getX() + 0.5, flag.getY(), flag.getZ() + 0.5);
        if (vehicle instanceof OxCart cart) {
            cart.arrive(spot.at(), spot.yaw());
        } else if (vehicle != null) {
            vehicle.teleportTo(spot.at().x, spot.at().y, spot.at().z);
            vehicle.setYRot(spot.yaw());
        }
        return true;
    }

    // ---- 走船

    /** 旗边停得下这条船的水面，离旗最近的一处；没有返回 null。 */
    @Nullable
    static Vec3 berth(ServerLevel level, BargeEntity barge, BlockPos flag) {
        Vec3 best = null;
        var size = barge.getDimensions(Pose.STANDING);
        for (BlockPos pos : BlockPos.betweenClosed(flag.offset(-BERTH, -3, -BERTH), flag.offset(BERTH, 0, BERTH))) {
            if (!surface(level, pos)) continue;
            for (double dx : new double[] {0, 0.5}) {
                for (double dz : new double[] {0, 0.5}) {
                    Vec3 at = new Vec3(pos.getX() + dx, pos.getY() + 0.55, pos.getZ() + dz);
                    double distance = at.distanceToSqr(Vec3.atBottomCenterOf(flag));
                    if (best != null && distance >= best.distanceToSqr(Vec3.atBottomCenterOf(flag))) continue;
                    AABB hull = size.makeBoundingBox(at);
                    if (level.noCollision(barge, hull) && afloat(level, hull, pos.getY())) best = at;
                }
            }
        }
        return best;
    }

    private static boolean afloat(ServerLevel level, AABB hull, int y) {
        for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(hull.minX + 0.05, y, hull.minZ + 0.05),
                BlockPos.containing(hull.maxX - 0.05, y, hull.maxZ - 0.05))) {
            if (!surface(level, pos)) return false;
        }
        return true;
    }

    private static boolean surface(ServerLevel level, BlockPos pos) {
        return level.getFluidState(pos).is(FluidTags.WATER) && !level.getFluidState(pos.above()).is(FluidTags.WATER);
    }

    /**
     * 两处水面之间有没有一条驳船走得过的水道：同一水位（船不会上坡）、处处至少两格宽。没加载的那一段看不见，当它通。
     * 只在两面旗围成的方框外扩 48 格里找。
     */
    static boolean connected(ServerLevel level, Vec3 from, Vec3 to) {
        BlockPos start = BlockPos.containing(from);
        BlockPos goal = BlockPos.containing(to);
        if (start.getY() != goal.getY()) return false;
        int minX = Math.min(start.getX(), goal.getX()) - 48, maxX = Math.max(start.getX(), goal.getX()) + 48;
        int minZ = Math.min(start.getZ(), goal.getZ()) - 48, maxZ = Math.max(start.getZ(), goal.getZ()) + 48;
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(List.of(start));
        Set<BlockPos> seen = new HashSet<>(queue);
        while (!queue.isEmpty() && seen.size() < MAX_WATER_CELLS) {
            BlockPos at = queue.poll();
            if (at.distManhattan(goal) <= 2) return true;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos next = at.relative(side);
                if (next.getX() < minX || next.getX() > maxX || next.getZ() < minZ || next.getZ() > maxZ || seen.contains(next)
                        || !wide(level, next)) {
                    continue;
                }
                seen.add(next);
                queue.add(next);
            }
        }
        return false;
    }

    /** 这一格在某个 2×2 的水面里。 */
    private static boolean wide(ServerLevel level, BlockPos pos) {
        for (int dx = -1; dx <= 0; dx++) {
            for (int dz = -1; dz <= 0; dz++) {
                if (water(level, pos.offset(dx, 0, dz)) && water(level, pos.offset(dx + 1, 0, dz))
                        && water(level, pos.offset(dx, 0, dz + 1)) && water(level, pos.offset(dx + 1, 0, dz + 1))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean water(ServerLevel level, BlockPos pos) {
        return !level.isLoaded(pos) || level.getFluidState(pos).is(FluidTags.WATER);
    }

    /** 船和货到了另一头的泊位；原来拴着的，到了照样拴在那边的系船柱上。 */
    static void sail(ServerLevel level, BargeEntity barge, BlockPos flag) {
        Vec3 berth = berth(level, barge, flag);
        if (berth == null) return;
        boolean moored = castOff(level, barge);
        barge.setDeltaMovement(Vec3.ZERO);
        barge.teleportTo(berth.x, berth.y, berth.z);
        if (!moored) return;
        BlockPos post = Work.nearest(level, flag, Facilities.DOCK_REACH, 1, flag, (pos, state) -> state.is(SettlerModule.MOORING_POST.get()));
        if (post != null) barge.setLeashedTo(LeashFenceKnotEntity.getOrCreateKnot(level, post), true);
    }

    /** 解缆：绳子船工收着，柱子上没拴别的就把绳结去掉。返回原来拴没拴着。 */
    private static boolean castOff(ServerLevel level, BargeEntity barge) {
        if (!(barge.getLeashHolder() instanceof LeashFenceKnotEntity knot)) return false;
        barge.dropLeash(true, false);
        if (level.getEntities(knot, knot.getBoundingBox().inflate(16),
                other -> other instanceof Leashable tied && tied.getLeashHolder() == knot).isEmpty()) {
            knot.discard();
        }
        return true;
    }

    private Haul() {}
}
