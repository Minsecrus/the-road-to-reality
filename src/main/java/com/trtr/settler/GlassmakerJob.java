package com.trtr.settler;

import java.util.function.Predicate;

import com.trtr.chem.Mixture;
import com.trtr.lime.AnnealingOvenBlockEntity;
import com.trtr.lime.GlassFurnaceBlockEntity;
import com.trtr.lime.Glassware;
import com.trtr.lime.LimeModule;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.GlassRules;
import com.trtr.process.SettlerRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 玻璃匠（docs/021 职业表；docs/017 玻璃）：工位是一座玻璃窑的窑膛（{@code glass_furnace}）。
 *
 * <ol>
 * <li>装 {@value #BATCHES} 份玻璃配合料、{@value #FUEL_PER_FIRING} 份燃料，点火；烧着的时候守着压风箱
 * （鼓风快用完才压一次，钾钙玻璃不鼓风化不开）。</li>
 * <li>澄清好了就挑料吹制：器形看手里的订单（{@code glass/…}），没有订单吹瓶子。
 * 手生的会吹坏（{@link #spoilChance}）：一半吹得太厚或太薄（只少用几次），一半吹破了，碎玻璃扔回坩埚重化；
 * 干满 {@code SettlerRules.SKILL_FULL_DAYS} 天就不再失手。</li>
 * <li>吹成的制品送进 {@value #OVEN_RANGE} 格内的退火窑，加柴点火，退完火取出交货；没有退火窑就把未退火的制品直接交仓库。</li>
 * </ol>
 * "带徒弟"的凭据：主人背包里有过退了火的玻璃制品。
 */
public final class GlassmakerJob extends Profession {
    public static final int BATCHES = 3;
    public static final int FUEL_PER_FIRING = 16;
    /** 窑里还有活，火膛里剩到这么多就去添：玻璃窑断了火，料就凝在坩埚里。 */
    private static final int LOW_FUEL = 8;
    public static final int OVEN_FUEL = 4;
    public static final int OVEN_RANGE = 4;
    private static final String ANNEALING = "annealing";
    private static final Predicate<ItemStack> BATCH = stack -> stack.is(LimeModule.GLASS_BATCH.get());
    private static final Predicate<ItemStack> FUEL = stack -> FurnaceBlockEntity.fuelOf(stack) != null;
    private static final Predicate<ItemStack> HOT_WARE = Glassware::unannealed;

    GlassmakerJob() {
        super("glassmaker");
    }

    /** 鼓风一断窑就凉。 */
    @Override
    public int pause() {
        return 20;
    }

    /** 锅里有料、火还没灭，或者手里的玻璃还没进退火窑。 */
    @Override
    public boolean busy(SettlerEntity worker, ServerLevel level, BlockPos station) {
        return level.getBlockEntity(station) instanceof GlassFurnaceBlockEntity furnace && (furnace.isLit() && melted(furnace)
                || worker.carried(HOT_WARE) > 0 && oven(level, station) != null);
    }

    private static boolean melted(GlassFurnaceBlockEntity furnace) {
        return furnace.glass().totalMoles() + 1e-6 >= GlassRules.GATHER_MOL;
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(LimeModule.GLASS_FURNACE.get());
    }

    @Override
    public boolean proof(ItemStack stack) {
        return Glassware.glassOf(stack) != null && !Glassware.unannealed(stack);
    }

    @Nullable
    private static AnnealingOvenBlockEntity oven(ServerLevel level, BlockPos station) {
        BlockPos pos = Work.nearest(level, station, OVEN_RANGE, 2, station,
                (at, state) -> state.is(LimeModule.ANNEALING_OVEN.get()));
        return pos != null && level.getBlockEntity(pos) instanceof AnnealingOvenBlockEntity oven ? oven : null;
    }

    /** 新手十件里坏三件，随熟练度降到零。 */
    public static double spoilChance(int workDays) {
        return 0.3 * (1 - SettlerRules.skill(workDays));
    }

    private static void blow(SettlerEntity worker, ServerLevel level, GlassFurnaceBlockEntity furnace) {
        Mixture gather = furnace.gather();
        Glassware.Shape shape = WorkOrderItem.glass(worker.sheet());
        GlassRules.Wall wall = GlassRules.Wall.EVEN;
        double chance = spoilChance(worker.workDays());
        double roll = level.getRandom().nextDouble();
        if (roll < chance) wall = roll < chance / 4 ? GlassRules.Wall.THIN : GlassRules.Wall.THICK;
        ItemStack ware = Glassware.blown(shape == null ? Glassware.Shape.BOTTLE : shape, gather, wall);
        if (roll < chance && roll >= chance / 2) {
            // It burst on the pipe: the cullet goes back into the pot.
            level.playSound(null, furnace.getBlockPos(), SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 0.7F, 1.0F);
            if (furnace.charge(ware)) return;
        }
        worker.carry(ware);
    }

    private static boolean stoke(SettlerEntity worker, FurnaceBlockEntity furnace, int upTo) {
        boolean added = false;
        while (furnace.fuelCount() < upTo) {
            ItemStack fuel = worker.takeCarried(FUEL);
            FurnaceFuel kind = FurnaceBlockEntity.fuelOf(fuel);
            if (kind == null || !furnace.addFuel(kind)) {
                if (!fuel.isEmpty()) worker.carry(fuel);
                break;
            }
            added = true;
        }
        return added;
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        if (!(level.getBlockEntity(station) instanceof GlassFurnaceBlockEntity furnace) || !furnace.structureValid()) return null;
        AnnealingOvenBlockEntity oven = oven(level, station);
        // ---- the annealing oven comes first: ware must not go cold on the bench
        if (oven != null) {
            boolean annealing = worker.jobData().getBoolean(ANNEALING);
            if (annealing && !oven.isLit()) {
                return new Task(oven.getBlockPos(), 20, () -> {
                    for (ItemStack taken = oven.takeOut(); !taken.isEmpty(); taken = oven.takeOut()) worker.carry(taken);
                    worker.jobData().putBoolean(ANNEALING, false);
                });
            }
            if (!annealing && worker.carried(HOT_WARE) > 0 && !furnace.ready()) {
                if (oven.fuelCount() < OVEN_FUEL && worker.carried(FUEL) == 0) {
                    Task fuel = fetch(worker, level, FUEL, OVEN_FUEL - oven.fuelCount());
                    if (fuel != null) return fuel;
                }
                return new Task(oven.getBlockPos(), 20, () -> {
                    for (ItemStack ware = worker.findCarried(HOT_WARE); !ware.isEmpty(); ware = worker.findCarried(HOT_WARE)) {
                        if (!oven.useItem(ware, null, InteractionHand.MAIN_HAND)) break;
                    }
                    stoke(worker, oven, OVEN_FUEL);
                    if (oven.ignite()) worker.jobData().putBoolean(ANNEALING, true);
                });
            }
        }
        // ---- gather and blow
        if (furnace.ready()) {
            return new Task(station, 40, () -> blow(worker, level, furnace));
        }
        Predicate<ItemStack> keep = BATCH.or(FUEL).or(oven != null ? HOT_WARE : stack -> false);
        if (worker.carried(keep.negate()) > 0) {
            Task deposit = deposit(worker, level, keep);
            if (deposit != null) return deposit;
        }
        if (!furnace.isLit() && enough(worker, WorkOrderItem.icon(worker.sheet()))) return worker.carriedCount() > 0 ? deposit(worker, level, stack -> false) : null;
        boolean melt = melted(furnace);
        if (!melt && !level.isDay()) return null; // too late in the day to begin another pot
        if (!melt) {
            if (worker.carried(BATCH) > 0) {
                return new Task(station, 20, () -> {
                    for (int i = 0; i < BATCHES; i++) {
                        ItemStack batch = worker.findCarried(BATCH);
                        if (batch.isEmpty() || !furnace.charge(batch.copyWithCount(1))) break;
                        batch.shrink(1);
                    }
                });
            }
            // An empty pot is filled again while the furnace is still hot.
            Task batch = fetch(worker, level, BATCH, BATCHES);
            if (batch != null || !furnace.isLit()) return batch;
        }
        if (furnace.isLit()) {
            // Tend the bellows: one stroke when the last is nearly spent.
            if (melt && furnace.furnace().blastSeconds() <= 1) return new Task(station, 10, () -> com.trtr.block.Bellows.tend(level, station, furnace));
            if (!melt || furnace.fuelCount() > LOW_FUEL) return null;
            return worker.carried(FUEL) > 0 ? new Task(station, 10, () -> stoke(worker, furnace, FUEL_PER_FIRING))
                    : fetch(worker, level, FUEL, FUEL_PER_FIRING - furnace.fuelCount());
        }
        if (furnace.fuelCount() >= FUEL_PER_FIRING) {
            return new Task(station, 10, furnace::ignite);
        }
        if (worker.carried(FUEL) > 0) {
            return new Task(station, 10, () -> stoke(worker, furnace, FUEL_PER_FIRING));
        }
        return fetch(worker, level, FUEL, FUEL_PER_FIRING - furnace.fuelCount());
    }
}
