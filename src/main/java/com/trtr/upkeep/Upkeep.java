package com.trtr.upkeep;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

import com.trtr.TRTRItems;
import com.trtr.engine.EngineBlockEntity;
import com.trtr.engine.EngineModule;
import com.trtr.engine.MotorLocomotive;
import com.trtr.engine.MotorVehicle;
import com.trtr.fit.Assembly;
import com.trtr.fit.FitModule;
import com.trtr.forge.ToolKind;
import com.trtr.haulage.Brakes;
import com.trtr.haulage.HaulageModule;
import com.trtr.haulage.Locomotive;
import com.trtr.ironworks.IronworksModule;
import com.trtr.ironworks.RollingMillBlockEntity;
import com.trtr.life.LifeModule;
import com.trtr.petroleum.OilCanItem;
import com.trtr.power.Journal;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.PowerModule;
import com.trtr.power.TransmissionBlockEntity;
import com.trtr.process.EngineRules;
import com.trtr.process.Fits;
import com.trtr.process.Oiling;
import com.trtr.process.Rolling;
import com.trtr.settler.Hands;
import com.trtr.settler.SettlerEntity;
import com.trtr.upkeep.Fault.Spare;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * 检修（docs/018 磨损与检修）：哪些东西会坏、坏了是什么样、拿什么修，由各模块自己登记（{@link #register}），检修牌和维修工只问这里。
 * 毛病都是站在跟前听得见、看得见的那些：咯噔响、叫、冒烟、转不动、闸瓦磨光，不是看不见的寿命数。
 */
public final class Upkeep {
    /** 听得见响的距离，格。 */
    public static final int EARSHOT = 16;

    @FunctionalInterface
    public interface MachineInspector {
        /** 这台机器有毛病就说出来，没有返回 null。 */
        @Nullable
        Fault look(ServerLevel level, BlockPos pos, BlockEntity machine);
    }

    @FunctionalInterface
    public interface VehicleInspector {
        @Nullable
        Fault look(ServerLevel level, Entity vehicle);
    }

    private static final List<MachineInspector> MACHINES = new CopyOnWriteArrayList<>();
    private static final List<VehicleInspector> VEHICLES = new CopyOnWriteArrayList<>();

    /** 扩展点：登记一种会坏的机器。 */
    public static void register(MachineInspector inspector) {
        MACHINES.add(inspector);
    }

    /** 扩展点：登记一种会坏的车船。 */
    public static void register(VehicleInspector inspector) {
        VEHICLES.add(inspector);
    }

    /** center 听得见的范围里此刻的毛病，急的在前，近的在前。 */
    static List<Fault> around(ServerLevel level, BlockPos center) {
        List<Fault> faults = new ArrayList<>();
        int reach = EARSHOT;
        for (int x = SectionPos.blockToSectionCoord(center.getX() - reach); x <= SectionPos.blockToSectionCoord(center.getX() + reach); x++) {
            for (int z = SectionPos.blockToSectionCoord(center.getZ() - reach); z <= SectionPos.blockToSectionCoord(center.getZ() + reach); z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (BlockEntity machine : List.copyOf(chunk.getBlockEntities().values())) {
                    if (machine.isRemoved() || !machine.getBlockPos().closerThan(center, reach)) continue;
                    for (MachineInspector inspector : MACHINES) {
                        Fault fault = inspector.look(level, machine.getBlockPos(), machine);
                        if (fault != null) faults.add(fault);
                    }
                }
            }
        }
        for (Entity vehicle : level.getEntities((Entity) null, new AABB(center).inflate(reach))) {
            for (VehicleInspector inspector : VEHICLES) {
                Fault fault = inspector.look(level, vehicle);
                if (fault != null) faults.add(fault);
            }
        }
        faults.sort(Comparator.comparingInt((Fault fault) -> -fault.urgency()).thenComparingDouble(fault -> fault.at().distSqr(center)));
        // A line goes dry all along at once, and is oiled all along from where one stands: one entry is enough for it.
        java.util.Set<Object> dryLines = new java.util.HashSet<>();
        faults.removeIf(fault -> fault.sign().equals(sign("bearing.dry")) && level.getBlockEntity(fault.at()) instanceof MechanicalBlockEntity machine
                && machine.networkComponent() != null && !dryLines.add(machine.networkComponent()));
        return faults;
    }

    // ---- 已经会修的

    private static Component sign(String key) {
        return Component.translatable("sign.trtr." + key);
    }

    private static final Predicate<ItemStack> OIL = stack -> stack.is(EngineModule.LUBRICANTS) || stack.getItem() instanceof OilCanItem && OilCanItem.oilMb(stack) >= Oiling.OIL_MB;

    private static Spare hammer() {
        return new Spare(Journal::isHammer, new ItemStack(TRTRItems.STONE_HAMMER.get()), 1);
    }

    private static Spare grease() {
        return new Spare(OIL, new ItemStack(LifeModule.TALLOW.get()), 1);
    }

    /**
     * 轴承（{@link Journal}、{@link Fits}）：旷了咯噔响，磨穿了轴掉下来，抱死了转不动，都是拆开换一副瓦、找正、上油；太紧转不动、冒烟的锉一锉；
     * 歪了的敲正；快干了开始叫的，上油。
     */
    @Nullable
    private static Fault bearing(ServerLevel level, BlockPos pos, BlockEntity entity) {
        if (!(entity instanceof MechanicalBlockEntity machine)) return null;
        Fits.Bearing bearing = machine.bearing();
        Component name = machine.getBlockState().getBlock().getName();
        boolean through = bearing.fit().play() >= machine.wornOut(), broken = bearing.seized() || through;
        if (machine.apart() && !through) return null; // somebody has it open
        if (broken || machine.bearingFeel().equals("knocking")) {
            Predicate<ItemStack> shell = stack -> shell(machine, stack);
            return new Fault(pos, name, sign(broken ? "bearing.broken" : "bearing.knocking"), broken ? 3 : 2,
                    List.of(new Spare(shell, sampleShell(machine), Assembly.bushings(Assembly.parts(machine))), hammer(), grease()), true, 500, (world, worker) -> {
                for (int blows = 0; blows < MOST_BLOWS && !machine.apart(); blows++) tap(worker, world, machine);
                Hands.click(worker, world, pos, shell);
                align(worker, world, machine);
                Hands.click(worker, world, pos, OIL);
            });
        }
        if (bearing.stuck() || bearing.smoking() && machine.speed() > 0 && bearing.fit().tight() < Fits.EASY) {
            return new Fault(pos, name, sign(bearing.stuck() ? "bearing.stuck" : "bearing.hot"), bearing.stuck() ? 3 : 2,
                    List.of(new Spare(FitModule::isFile, new ItemStack(ToolKind.FILE.tool()), 1)), true, 200, (world, worker) -> {
                for (int strokes = 0; strokes < MOST_BLOWS && machine.bearing().fit().tight() < Fits.EASY; strokes++) Hands.click(worker, world, pos, FitModule::isFile);
            });
        }
        if (leaning(machine) != null) return new Fault(pos, name, sign("bearing.off"), 1, List.of(hammer()), true, 200, (world, worker) -> align(worker, world, machine));
        double dry = machine instanceof EngineBlockEntity ? 0 : machine.journal().oiling().dryness();
        return dry <= 0 ? null : new Fault(pos, name, sign("bearing.dry"), dry < 0.5 ? 1 : 2, List.of(grease()), false, 40, (world, worker) -> Hands.click(worker, world, pos, OIL));
    }

    /** 敲、锉到头也就这么多下；再不行就是做法不对，别没完没了。 */
    private static final int MOST_BLOWS = 40;

    /** 换得上、换了又比现在好的瓦；转起来和磨坏的一样旷的，不算备件。 */
    private static boolean shell(MechanicalBlockEntity machine, ItemStack stack) {
        return stack.is(Journal.SHELLS) ? FitModule.betters(machine, stack) : Assembly.parts(machine).isEmpty() && machine.journal().fits(stack);
    }

    private static ItemStack sampleShell(MechanicalBlockEntity machine) {
        for (ItemStack cheap : List.of(new ItemStack(Items.OAK_PLANKS), new ItemStack(PowerModule.WOODEN_GEAR.get()))) if (shell(machine, cheap)) return cheap;
        return new ItemStack(IronworksModule.TURNED_BUSHING.get());
    }

    /** 轴往哪一侧偏得看得出来；正着的是 null。 */
    @Nullable
    private static Direction leaning(MechanicalBlockEntity machine) {
        for (Direction side : Direction.values()) if (machine.journal().off(side) >= Oiling.OFF_SEEN_MM) return side;
        return null;
    }

    /** 拿锤子敲一下：歪着的往正里敲，正着的就是拆开。 */
    private static void tap(SettlerEntity worker, ServerLevel level, MechanicalBlockEntity machine) {
        Direction side = leaning(machine);
        Hands.click(worker, level, machine.getBlockPos(), side == null ? Direction.UP : side, Journal::isHammer, false);
    }

    private static void align(SettlerEntity worker, ServerLevel level, MechanicalBlockEntity machine) {
        for (int blows = 0; blows < MOST_BLOWS && !machine.apart() && leaning(machine) != null; blows++) tap(worker, level, machine);
    }

    /** 剪切销断了：后面有东西卡着，换上销还是断，要主人先去清。 */
    @Nullable
    private static Fault pins(ServerLevel level, BlockPos pos, BlockEntity entity) {
        return !(entity instanceof TransmissionBlockEntity shaft) || !shaft.sheared() ? null
                : new Fault(pos, shaft.getBlockState().getBlock().getName(), sign("pins"), 3, List.of(), false, 0, null);
    }

    /** 轧辊：磨薄了、断了一根，换上一对。 */
    @Nullable
    private static Fault rolls(ServerLevel level, BlockPos pos, BlockEntity entity) {
        if (!(entity instanceof RollingMillBlockEntity mill) || mill.rolls() >= Rolling.ROLLS && mill.rollWear() < 1) return null;
        boolean thin = mill.rollWear() >= 1;
        int count = thin ? Rolling.ROLLS : Rolling.ROLLS - mill.rolls();
        return new Fault(pos, mill.getBlockState().getBlock().getName(), sign(thin ? "rolls.thin" : "rolls.missing"), 3,
                List.of(new Spare(stack -> stack.is(IronworksModule.MILL_ROLL.get()), new ItemStack(IronworksModule.MILL_ROLL.get()), count)), true, 500, (world, worker) -> {
            if (thin) Hands.click(worker, world, pos, Direction.UP, null, true);
            for (int i = 0; i < count; i++) Hands.click(worker, world, pos, stack -> stack.is(IronworksModule.MILL_ROLL.get()));
        });
    }

    /** 闸瓦磨到只剩两成。 */
    @Nullable
    private static Fault brakes(ServerLevel level, Entity entity) {
        if (!(entity instanceof AbstractMinecart cart) || cart instanceof Locomotive || !Brakes.fitted(cart) || Brakes.wear(cart) < 0.8 || cart.getDeltaMovement().lengthSqr() > 1e-4) return null;
        Predicate<ItemStack> gear = stack -> stack.is(HaulageModule.BRAKE_GEAR.get()) && stack.getDamageValue() < stack.getMaxDamage() / 2;
        return new Fault(cart.blockPosition(), cart.getDisplayName(), sign("brake"), Brakes.wear(cart) >= 1 ? 3 : 1,
                List.of(new Spare(gear, new ItemStack(HaulageModule.BRAKE_GEAR.get()), 1)), false, 250, (world, worker) -> {
            ItemStack fresh = worker.takeCarried(gear);
            if (!fresh.isEmpty() && cart.isAlive()) Brakes.fit(cart, fresh);
        });
    }

    /** 发动机：机油快没了，活塞环磨得漏气。 */
    @Nullable
    private static Fault engine(Component name, BlockPos pos, EngineRules.Motor motor, java.util.function.BiConsumer<net.minecraft.world.entity.player.Player, InteractionHand> use) {
        boolean dry = motor.oil() < EngineRules.SUMP_MB / 3;
        if (!dry && motor.wear() < 0.5) return null;
        Spare need = dry ? new Spare(stack -> stack.is(EngineModule.LUBRICANTS), new ItemStack(LifeModule.TALLOW.get()), 1)
                : new Spare(stack -> stack.is(EngineModule.PISTON.get()), new ItemStack(EngineModule.PISTON.get()), 1);
        return new Fault(pos, name, sign(dry ? "engine.dry" : "engine.worn"), dry ? 2 : 1, List.of(need), !dry, dry ? 40 : 1000, (world, worker) -> Hands.with(worker, world, hands -> {
            hands.setItemInHand(InteractionHand.MAIN_HAND, worker.takeCarried(need.part()));
            use.accept(hands, InteractionHand.MAIN_HAND);
        }));
    }

    static void bootstrap() {
        register((MachineInspector) Upkeep::bearing);
        register((MachineInspector) Upkeep::rolls);
        register((MachineInspector) Upkeep::pins);
        register((VehicleInspector) Upkeep::brakes);
        register((level, entity) -> entity instanceof MotorVehicle vehicle ? engine(vehicle.getDisplayName(), vehicle.blockPosition(), vehicle.motor(), (hands, hand) -> vehicle.interact(hands, hand))
                : entity instanceof MotorLocomotive locomotive ? engine(locomotive.getDisplayName(), locomotive.blockPosition(), locomotive.motor(), (hands, hand) -> locomotive.interact(hands, hand)) : null);
        register((MachineInspector) (level, pos, entity) -> entity instanceof EngineBlockEntity engine
                ? engine(engine.getBlockState().getBlock().getName(), pos, engine.motor(), (hands, hand) -> engine.use(hands, hand, hands.getItemInHand(hand))) : null);
    }

    private Upkeep() {}
}
