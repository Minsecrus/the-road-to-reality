package com.trtr.upkeep;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

import com.trtr.engine.EngineModule;
import com.trtr.engine.MotorLocomotive;
import com.trtr.engine.MotorVehicle;
import com.trtr.fit.Assembly;
import com.trtr.fit.FitModule;
import com.trtr.fit.Parts;
import com.trtr.haulage.Brakes;
import com.trtr.haulage.HaulageModule;
import com.trtr.haulage.Locomotive;
import com.trtr.ironworks.IronworksModule;
import com.trtr.power.ClutchBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.EngineRules;
import com.trtr.settler.Hands;
import com.trtr.settler.SettlerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * 检修（docs/018 磨损与检修）：哪些东西会坏、坏了是什么样、拿什么修，由各模块自己登记（{@link #register}），检修牌和维修工只问这里。
 * 毛病都是站在跟前听得见、看得见的那些：咯噔响、冒烟、转不动、闸瓦磨光，不是看不见的寿命数。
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
        return faults;
    }

    // ---- 停机

    /**
     * 停这台机器该扳哪根拉杆：和它在同一根轴上、还合着的离合器，旁边两格内的那根。tried 是试过不管用的。没有返回 null。
     */
    @Nullable
    static BlockPos lever(ServerLevel level, MechanicalBlockEntity machine, long[] tried) {
        var line = machine.networkComponent();
        if (line == null) return null;
        for (BlockPos pos : line.nodes()) {
            if (!level.isLoaded(pos) || !(level.getBlockState(pos).getBlock() instanceof ClutchBlock) || level.getBlockState(pos).getValue(ClutchBlock.POWERED)) continue;
            for (BlockPos near : BlockPos.betweenClosed(pos.offset(-2, -2, -2), pos.offset(2, 2, 2))) {
                long at = near.asLong();
                if (level.getBlockState(near).getBlock() instanceof LeverBlock && java.util.Arrays.stream(tried).noneMatch(each -> each == at)) return near.immutable();
            }
        }
        return null;
    }

    /** 扳一下，旁边的离合器脱开了就成；没脱开是扳错了，扳回去。 */
    static boolean disengage(ServerLevel level, BlockPos lever) {
        pull(level, lever);
        for (BlockPos near : BlockPos.betweenClosed(lever.offset(-2, -2, -2), lever.offset(2, 2, 2))) {
            BlockState state = level.getBlockState(near);
            if (state.getBlock() instanceof ClutchBlock && state.getValue(ClutchBlock.POWERED)) return true;
        }
        pull(level, lever);
        return false;
    }

    static void pull(ServerLevel level, BlockPos lever) {
        if (level.getBlockState(lever).getBlock() instanceof LeverBlock block) block.pull(level.getBlockState(lever), level, lever, null);
    }

    // ---- 已经会修的

    private static Component sign(String key) {
        return Component.translatable("sign.trtr." + key);
    }

    /** 轴瓦：旷了咯噔响，冒烟，磨穿、抱死了转不动，换一副新的；新机器太紧转不动，锉一锉。 */
    @Nullable
    private static Fault bearing(ServerLevel level, BlockPos pos, BlockEntity entity) {
        if (!(entity instanceof MechanicalBlockEntity machine) || machine.bearing() == null) return null;
        String feel = machine.bearingFeel();
        Component name = machine.getBlockState().getBlock().getName();
        if (feel.equals("stuck")) {
            return new Fault(pos, name, sign("bearing.stuck"), 3, FitModule::isFile, new ItemStack(com.trtr.forge.ToolKind.FILE.tool()), 1, true, (world, worker) -> mend(worker, world, machine, FitModule::isFile));
        }
        boolean broken = machine.bearingStuck();
        if (!broken && !feel.equals("knocking") && !machine.bearing().smoking()) return null;
        int count = Math.max(1, Assembly.parts(machine).stream().filter(part -> Parts.feature(part) == Parts.Feature.SEAT).mapToInt(ItemStack::getCount).sum());
        Predicate<ItemStack> shell = stack -> Parts.feature(stack) == Parts.Feature.SEAT;
        return new Fault(pos, name, sign(broken ? "bearing.broken" : machine.bearing().smoking() ? "bearing.smoking" : "bearing.knocking"), broken ? 3 : 2,
                shell, new ItemStack(IronworksModule.TURNED_BUSHING.get()), count, true, (world, worker) -> mend(worker, world, machine, shell));
    }

    private static void mend(SettlerEntity worker, ServerLevel level, MechanicalBlockEntity machine, Predicate<ItemStack> with) {
        Hands.with(worker, level, hands -> {
            ItemStack held = worker.takeCarried(with, 64);
            hands.setItemInHand(InteractionHand.MAIN_HAND, held);
            for (int strokes = 0; strokes < 20 && !hands.getMainHandItem().isEmpty(); strokes++) {
                FitModule.mend(machine, hands, InteractionHand.MAIN_HAND, hands.getMainHandItem());
                if (!FitModule.isFile(hands.getMainHandItem()) || !machine.bearingStuck()) break;
            }
        });
    }

    /** 闸瓦磨到只剩两成。 */
    @Nullable
    private static Fault brakes(ServerLevel level, Entity entity) {
        if (!(entity instanceof AbstractMinecart cart) || cart instanceof Locomotive || !Brakes.fitted(cart) || Brakes.wear(cart) < 0.8 || cart.getDeltaMovement().lengthSqr() > 1e-4) return null;
        return new Fault(cart.blockPosition(), cart.getDisplayName(), sign("brake"), Brakes.wear(cart) >= 1 ? 3 : 1, stack -> stack.is(HaulageModule.BRAKE_GEAR.get()),
                new ItemStack(HaulageModule.BRAKE_GEAR.get()), 1, false, (world, worker) -> {
            ItemStack gear = worker.takeCarried(stack -> stack.is(HaulageModule.BRAKE_GEAR.get()));
            if (!gear.isEmpty() && cart.isAlive()) Brakes.fit(cart, gear);
        });
    }

    /** 发动机：机油快没了，活塞环磨得漏气。 */
    @Nullable
    private static Fault engine(Component name, BlockPos pos, EngineRules.Motor motor, java.util.function.BiConsumer<net.minecraft.world.entity.player.Player, InteractionHand> use) {
        Predicate<ItemStack> oil = stack -> stack.is(EngineModule.LUBRICANTS), piston = stack -> stack.is(EngineModule.PISTON.get());
        boolean dry = motor.oil() < EngineRules.SUMP_MB / 3;
        if (!dry && motor.wear() < 0.5) return null;
        return new Fault(pos, name, sign(dry ? "engine.dry" : "engine.worn"), dry ? 2 : 1, dry ? oil : piston,
                dry ? new ItemStack(com.trtr.life.LifeModule.TALLOW.get()) : new ItemStack(EngineModule.PISTON.get()), 1, !dry, (world, worker) -> Hands.with(worker, world, hands -> {
            hands.setItemInHand(InteractionHand.MAIN_HAND, worker.takeCarried(dry ? oil : piston));
            use.accept(hands, InteractionHand.MAIN_HAND);
        }));
    }

    static void bootstrap() {
        register((MachineInspector) Upkeep::bearing);
        register((VehicleInspector) Upkeep::brakes);
        register((level, entity) -> entity instanceof MotorVehicle vehicle ? engine(vehicle.getDisplayName(), vehicle.blockPosition(), vehicle.motor(), (hands, hand) -> vehicle.interact(hands, hand))
                : entity instanceof MotorLocomotive locomotive ? engine(locomotive.getDisplayName(), locomotive.blockPosition(), locomotive.motor(), (hands, hand) -> locomotive.interact(hands, hand)) : null);
        register((MachineInspector) (level, pos, entity) -> entity instanceof com.trtr.engine.EngineBlockEntity engine
                ? engine(engine.getBlockState().getBlock().getName(), pos, engine.motor(), (hands, hand) -> engine.use(hands, hand, hands.getItemInHand(hand))) : null);
    }

    private Upkeep() {}
}
