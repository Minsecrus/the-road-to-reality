package com.trtr.vacuum;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import com.trtr.lime.Glassware;
import com.trtr.lime.LimeModule;
import com.trtr.settler.Hands;
import com.trtr.settler.Profession;
import com.trtr.settler.SettlerEntity;
import com.trtr.vacuum.VacuumRules.Getter;
import com.trtr.vacuum.ValveRules.Cathode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 灯管匠：工位是制管台或排气台，一人守一处，和真的灯泡厂一样各管一道。
 *
 * <ul>
 * <li><b>制管台</b>：照着台上最近封好的那一只做。料由仓库出，芯柱要主人或玻璃匠压好退过火的；尺寸用同一套模子，一档不差。</li>
 * <li><b>排气台</b>：架满一批，抽气、烘烤、烧电极，每一步守到真空计不再往下掉才走下一步，封口，收下成品和废管。
 * 管路上没有真空计他不干：不知道抽没抽好。</li>
 * </ul>
 */
public final class ValveMakerJob extends Profession {
    /** 压力回到泵的底的这么多倍以内，就是没什么可放的了。 */
    private static final double SETTLED = 1.3;
    /** 每一步至少守这么久（步进次数由 {@link #pause} 决定，这里按台上的炉温判断烤热了没有）。 */
    private static final double OVEN_HOT_K = 600, GLOW_HOT_K = 1150;

    ValveMakerJob() {
        super("valve_maker", 8);
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.is(VacuumModule.VALVE_BENCH.get()) || state.is(VacuumModule.EXHAUST_BENCH.get());
    }

    /** 主人做成过一只电子管或钨丝灯。 */
    @Override
    public boolean proof(ItemStack stack) {
        return stack.has(VacuumModule.BUILD.get()) && !stack.has(VacuumModule.FAULT.get()) && !stack.is(VacuumModule.VALVE_STEM.get())
                && !stack.is(VacuumModule.VALVE_BLANK.get()) || stack.is(VacuumModule.TUNGSTEN_LAMP.asItem()) || stack.is(VacuumModule.GAS_FILLED_LAMP.asItem());
    }

    @Override
    public int pause() {
        return 40;
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        if (level.getBlockEntity(station) instanceof ExhaustBenchBlockEntity bench) return exhaust(worker, level, station, bench);
        return level.getBlockEntity(station) instanceof ValveBenchBlockEntity bench ? assemble(worker, level, station, bench) : null;
    }

    // ---- 制管台

    private static Predicate<ItemStack> cathode(Cathode kind) {
        return kind == Cathode.OXIDE ? stack -> stack.is(VacuumModule.COATED_CATHODE.get())
                : stack -> stack.is(VacuumModule.FINE_WIRE.get()) && MetalStockItem.metal(stack).equals(kind == Cathode.THORIATED ? "thoriated" : "tungsten");
    }

    /** 照样子做一只，按装的次序要哪几件。 */
    private static List<Predicate<ItemStack>> parts(ValveBuild want) {
        List<Predicate<ItemStack>> parts = new ArrayList<>();
        parts.add(stack -> {
            ValveBuild stem = stack.is(VacuumModule.VALVE_STEM.get()) ? stack.get(VacuumModule.BUILD.get()) : null;
            return stem != null && !Glassware.unannealed(stack) && stem.glass().equals(want.glass()) && stem.withAnnealed(true).sealed();
        });
        parts.add(cathode(want.cathode()));
        if (want.pitch() >= 0) parts.add(stack -> stack.is(VacuumModule.FINE_WIRE.get()) && MetalStockItem.metal(stack).equals("molybdenum"));
        parts.add(stack -> stack.is(switch (want.anode()) {
            case NICKEL -> VacuumModule.NICKEL_ANODE.get();
            case MOLYBDENUM -> VacuumModule.MOLYBDENUM_ANODE.get();
            case TARGET -> VacuumModule.TUNGSTEN_TARGET.get();
        }));
        if (want.getter() != Getter.NONE) {
            parts.add(stack -> stack.is(want.getter() == Getter.BARIUM ? VacuumModule.BARIUM_GETTER.get() : VacuumModule.MAGNESIUM_GETTER.get()));
        }
        parts.add(want.screen() ? stack -> stack.is(VacuumModule.SCREEN_FLASK.get())
                : stack -> stack.is(LimeModule.GLASS_FLASK.get()) && !Glassware.unannealed(stack) && bulb(stack).equals(bulbGlass(want)));
        return parts;
    }

    private static String bulb(ItemStack flask) {
        var glass = Glassware.glassOf(flask);
        return glass != null && com.trtr.process.GlassRules.type(glass) == com.trtr.process.GlassRules.GlassType.BOROSILICATE ? "hard" : "soft";
    }

    private static String bulbGlass(ValveBuild want) {
        return want.glass().equals("borosilicate") ? "hard" : "soft";
    }

    /** 台上已经装了几件（芯柱算一件）；和样子对不上返回 -1。 */
    private static int fitted(ValveBuild now, ValveBuild want) {
        if (now.cathode() == null) return 1;
        if (now.cathode() != want.cathode()) return -1;
        int count = 2;
        if (now.pitch() >= 0) {
            if (want.pitch() < 0) return -1;
            count++;
        }
        if (now.anode() == null) return count;
        if (now.anode() != want.anode() || now.pitch() >= 0 != want.pitch() >= 0) return -1;
        return now.getter() == Getter.NONE ? count + 1 : now.getter() == want.getter() ? count + 2 : -1;
    }

    /** 刚装上那件的尺寸还没拨到样子那一档。 */
    private static boolean needsAdjusting(ValveBuild now, ValveBuild want) {
        if (now.cathode() == null || now.getter() != Getter.NONE) return false;
        if (now.anode() != null) return now.gap() != want.gap();
        if (now.pitch() >= 0) return now.pitch() != want.pitch();
        return now.cathode() != Cathode.OXIDE && now.filament() != want.filament();
    }

    @Nullable
    private static Task assemble(SettlerEntity worker, ServerLevel level, BlockPos station, ValveBenchBlockEntity bench) {
        ValveBuild want = bench.pattern();
        if (want == null) {
            report(worker, level, "message.trtr.valve_maker.no_pattern");
            return deposit(worker, level, stack -> false);
        }
        List<Predicate<ItemStack>> parts = parts(want);
        Predicate<ItemStack> any = parts.stream().reduce(stack -> false, Predicate::or);
        ValveBuild now = bench.draft();
        if (now == null) {
            if (bench.flame() < 2 * ValveBenchBlockEntity.FLAME_MOL) {
                report(worker, level, "message.trtr.valve_maker.no_gas");
                return deposit(worker, level, any);
            }
            Need[] needs = parts.stream().map(part -> new Need(part, 1)).toArray(Need[]::new);
            if (!available(worker, level, needs)) {
                report(worker, level, "message.trtr.valve_maker.no_parts");
                return deposit(worker, level, any);
            }
            Task trip = equip(worker, level, any, needs);
            if (trip != null) return trip;
            settled(worker);
            return new Task(station, 40, () -> Hands.click(worker, level, station, parts.get(0)));
        }
        int done = bench.mounted() ? fitted(now, want) : -1;
        if (done < 0) return null; // the owner's own work is on the bench
        if (needsAdjusting(now, want)) return new Task(station, 20, () -> Hands.click(worker, level, station, Direction.UP, null, true));
        if (done >= parts.size()) return null;
        Predicate<ItemStack> next = parts.get(done);
        if (worker.carried(next) > 0) return new Task(station, 60, () -> Hands.click(worker, level, station, next));
        return fetch(worker, level, next, 1);
    }

    // ---- 排气台

    @Nullable
    private static Task exhaust(SettlerEntity worker, ServerLevel level, BlockPos station, ExhaustBenchBlockEntity bench) {
        Predicate<ItemStack> blanks = stack -> Exhaustible.of(stack) != null;
        if (bench.stage() == ExhaustBenchBlockEntity.Stage.AGE) return null;
        if (!bench.done().isEmpty()) return new Task(station, 20, () -> Hands.click(worker, level, station, null));
        if (bench.load().isEmpty()) {
            if (worker.carried(blanks) > 0) return new Task(station, 40, () -> {
                // One kind at a time: what does not match the first stays in his basket.
                ItemStack first = worker.findCarried(blanks);
                ItemStack kind = first.copyWithCount(1);
                Hands.click(worker, level, station, stack -> ItemStack.isSameItemSameComponents(stack, kind));
            });
            Task delivery = deposit(worker, level, blanks);
            return delivery != null ? delivery : fetch(worker, level, blanks, ExhaustBenchBlockEntity.CAPACITY);
        }
        VacuumLine line = VacuumLine.at(level, station);
        if (!line.gauged()) {
            report(worker, level, "message.trtr.valve_maker.no_gauge");
            return null;
        }
        Runnable press = () -> Hands.click(worker, level, station, null);
        double floor = line.pull().pa();
        return switch (bench.stage()) {
            case IDLE -> new Task(station, 20, press);
            case PUMP -> {
                if (line.pull().litresPerSecond() <= 0) {
                    report(worker, level, "message.trtr.valve_maker.no_pump");
                    yield null;
                }
                settled(worker);
                yield bench.gas().pa <= Math.max(50, SETTLED * floor) ? new Task(station, 20, press) : null;
            }
            case BAKE -> bench.gas().ovenK >= OVEN_HOT_K && bench.gas().pa <= SETTLED * floor || bench.gas().leaking && bench.gas().ovenK >= OVEN_HOT_K
                    ? new Task(station, 20, press) : null;
            case GLOW -> bench.gas().glowK >= GLOW_HOT_K && bench.gas().pa <= SETTLED * floor || bench.gas().leaking && bench.gas().glowK >= GLOW_HOT_K
                    ? new Task(station, 20, press) : null;
            default -> null;
        };
    }
}
