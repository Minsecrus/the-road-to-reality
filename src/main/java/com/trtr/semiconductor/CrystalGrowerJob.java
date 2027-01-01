package com.trtr.semiconductor;

import java.util.function.Predicate;

import com.trtr.settler.Profession;
import com.trtr.settler.SettlerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 拉晶工。工位是一台单晶炉，顺带照看 {@value #ROUND} 格内的区熔炉。
 *
 * <ol>
 * <li>装炉：硅棒或锗条、石英坩埚、籽晶、掺杂丸，都从仓库取；掺几粒按目标浓度算（{@link #pelletsFor}），
 * 仓库里有磷就拉 n 型，没有磷拿硼拉 p 型。</li>
 * <li>化透下了籽晶，先热先快，拉出一段细颈；位错走光了，慢慢降温放大，长到正好的粗细就稳住。</li>
 * <li>以后守着炉子看弯月面：粗了加热，细了降温，随着液面下沉把加热一档档往回调。手艺生的看得慢，粗细晃得厉害。</li>
 * <li>拉完取下来，用四探针量过再交仓库（籽晶用完了就从刚拉的那根上切）；锅底料下一炉回炉。</li>
 * </ol>
 * "带徒弟"的凭据：主人自己拉出过一根半炉以上的单晶。
 */
public final class CrystalGrowerJob extends Profession {
    public static final int ROUND = 6;
    /** 目标浓度，每立方厘米：几欧姆厘米，做晶体管和二极管都合适。 */
    public static final double TARGET = 3e15;
    private static final Predicate<ItemStack> CRUCIBLE = stack -> stack.is(SemiconductorModule.QUARTZ_CRUCIBLE.get());
    private static final Predicate<ItemStack> SAW = stack -> stack.is(SemiconductorModule.WIRE_SAW.get());

    CrystalGrowerJob() {
        super("crystal_grower");
    }

    /** 直径不等人。 */
    @Override
    public int pause() {
        return 20;
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(SemiconductorModule.CRYSTAL_PULLER.get());
    }

    /** 晶体正往上提：旋钮没人拧，天一亮就是一根废棒。 */
    @Override
    public boolean busy(SettlerEntity worker, ServerLevel level, BlockPos station) {
        return level.getBlockEntity(station) instanceof CrystalPullerBlockEntity puller && puller.pull() != null;
    }

    private static boolean feed(ItemStack stack) {
        Crystal crystal = stack.get(Samples.CRYSTAL.get());
        return crystal != null && !crystal.single();
    }

    private static Predicate<ItemStack> pellet(Dopant dopant) {
        return stack -> stack.is(SemiconductorModule.DOPING_PELLET.get()) && stack.get(SemiconductorModule.DOPANT.get()) == dopant;
    }

    private static Predicate<ItemStack> seedFor(@Nullable Semiconductor material) {
        return stack -> stack.is(SemiconductorModule.SILICON_SEED.get()) && material != Semiconductor.GERMANIUM
                || stack.is(SemiconductorModule.GERMANIUM_SEED.get()) && material == Semiconductor.GERMANIUM;
    }

    /** 这么多料里掺几粒，头上正好是目标浓度：粒数 = 目标 ÷ k × 体积 ÷ 每粒的原子数。 */
    public static int pelletsFor(Semiconductor material, Dopant dopant, int cells) {
        double k = dopant.segregation(material);
        return (int) Math.max(1, Math.min(32, Math.round(TARGET / k * cells * Crystal.cellVolume(material) / Lab.PELLET_ATOMS)));
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        if (!(level.getBlockEntity(station) instanceof CrystalPullerBlockEntity puller)) return null;
        if (puller.pull() != null) return tend(worker, puller, station);
        if (!puller.product().isEmpty() || !puller.extractItem(1, true).isEmpty()) {
            return new Task(station, 40, () -> unload(worker, puller));
        }
        Task refiner = refiner(worker, level, station);
        if (refiner != null) return refiner;
        Predicate<ItemStack> keep = stack -> feed(stack) || CRUCIBLE.test(stack) || SAW.test(stack) || stack.has(SemiconductorModule.SEED.get())
                || stack.is(SemiconductorModule.DOPING_PELLET.get());
        if (worker.carried(keep.negate()) > 0) {
            Task deposit = deposit(worker, level, keep);
            if (deposit != null) return deposit;
        }
        return charge(worker, level, station, puller);
    }

    /** 手脚：每来一次把两只旋钮往该在的地方拧一档。 */
    private static Task tend(SettlerEntity worker, CrystalPullerBlockEntity puller, BlockPos station) {
        return new Task(station, 5, () -> {
            CrystalPull pull = puller.pull();
            if (pull == null) return;
            boolean necking = pull.cells() == 0 && pull.dislocations() > 0 && pull.single();
            double speed = necking ? 2 : 1;
            // What the melt has to be over its melting point for this girth, less what the sinking level adds by itself.
            double wanted = necking ? 5 : 3.5 - 8 * pull.progress() + 4 * (pull.diameter() - 1);
            if (Math.abs(puller.speed() - speed) > 0.1) puller.trimSpeed(Math.copySign(CrystalPull.SPEED_STEP, speed - puller.speed()));
            if (Math.abs(puller.heat() - wanted) >= 0.5) puller.trimHeat(Math.copySign(Math.min(CrystalPull.HEAT_STEP, Math.abs(wanted - puller.heat())), wanted - puller.heat()));
        });
    }

    private static void unload(SettlerEntity worker, CrystalPullerBlockEntity puller) {
        for (ItemStack taken = puller.extractItem(1, false); !taken.isEmpty(); taken = puller.extractItem(1, false)) {
            Crystal crystal = taken.get(Samples.CRYSTAL.get());
            if (crystal != null && crystal.single()) {
                if (worker.carried(seedFor(crystal.material())) == 0 && crystal.length() > 2 && worker.carried(SAW) > 0) {
                    Crystal[] halves = WireSawItem.cut(crystal, 1, false);
                    worker.carry(SemiconductorModule.seed(crystal.material(), crystal.dislocations(), WireSawItem.SEEDS));
                    crystal = halves[0];
                }
                taken = SemiconductorModule.stack(crystal.asTested());
            }
            worker.carry(taken);
        }
    }

    /** 走满了的区熔炉换料。 */
    @Nullable
    private static Task refiner(SettlerEntity worker, ServerLevel level, BlockPos station) {
        for (BlockPos pos : BlockPos.betweenClosed(station.offset(-ROUND, -2, -ROUND), station.offset(ROUND, 2, ROUND))) {
            if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof ZoneRefinerBlockEntity refiner)) continue;
            BlockPos at = pos.immutable();
            if (refiner.done()) {
                return new Task(at, 20, () -> {
                    Crystal bar = Samples.crystal(refiner.takeBar());
                    if (bar == null) return;
                    // He knows what the passes have done: the tail quarter goes back for another melt.
                    if (bar.length() < 8) {
                        worker.carry(SemiconductorModule.stack(bar));
                        return;
                    }
                    Crystal[] halves = WireSawItem.cut(bar, bar.length() / 4, bar.dirtierAtTail());
                    worker.carry(SemiconductorModule.stack(halves[0].asTested()));
                    worker.carry(SemiconductorModule.stack(halves[1].asTested()));
                });
            }
        }
        return null;
    }

    @Nullable
    private static Task charge(SettlerEntity worker, ServerLevel level, BlockPos station, CrystalPullerBlockEntity puller) {
        Semiconductor material = puller.material();
        Predicate<ItemStack> bar = stack -> feed(stack) && (material == null || Samples.crystal(stack).material() == material);
        if (puller.cells() < Crystal.LENGTH) {
            if (worker.carried(bar) > 0) return new Task(station, 20, () -> put(worker, puller, bar));
            Task fetched = fetch(worker, level, bar, 2);
            if (fetched == null && puller.cells() < CrystalPullerBlockEntity.MIN_CELLS) report(worker, level, "message.trtr.crystal_grower_no_charge");
            if (fetched != null || puller.cells() < CrystalPullerBlockEntity.MIN_CELLS) return fetched;
        }
        settled(worker);
        if (puller.needsCrucible()) {
            if (worker.carried(CRUCIBLE) > 0) return new Task(station, 20, () -> put(worker, puller, CRUCIBLE));
            Task fetched = fetch(worker, level, CRUCIBLE, 1);
            if (fetched == null) report(worker, level, "message.trtr.crystal_grower_no_crucible");
            return fetched;
        }
        if (puller.pelletCount() == 0) {
            for (Dopant dopant : new Dopant[] {Dopant.PHOSPHORUS, Dopant.ARSENIC, Dopant.BORON, Dopant.GALLIUM, Dopant.INDIUM}) {
                int wanted = pelletsFor(material, dopant, puller.cells());
                if (worker.carried(pellet(dopant)) >= wanted) {
                    return new Task(station, 20, () -> {
                        for (int i = 0; i < wanted; i++) put(worker, puller, pellet(dopant));
                    });
                }
                Task fetched = fetch(worker, level, pellet(dopant), wanted - worker.carried(pellet(dopant)));
                if (fetched != null) return fetched;
            }
        }
        if (puller.needsSeed()) {
            Predicate<ItemStack> seed = seedFor(material);
            if (worker.carried(seed) > 0) {
                return new Task(station, 20, () -> {
                    // Hot and quick to begin with: the neck comes first.
                    puller.trimHeat(5 - puller.heat());
                    puller.trimSpeed(2 - puller.speed());
                    put(worker, puller, seed);
                });
            }
            if (worker.carried(SAW) == 0) {
                Task saw = fetch(worker, level, SAW, 1);
                if (saw != null) return saw;
            }
            Task fetched = fetch(worker, level, seed, 1);
            if (fetched == null) report(worker, level, "message.trtr.crystal_grower_no_seed");
            return fetched;
        }
        return null;
    }

    private static void put(SettlerEntity worker, CrystalPullerBlockEntity puller, Predicate<ItemStack> what) {
        ItemStack stack = worker.findCarried(what);
        if (!stack.isEmpty() && puller.insertItem(stack.copyWithCount(1), false)) stack.shrink(1);
    }
}
