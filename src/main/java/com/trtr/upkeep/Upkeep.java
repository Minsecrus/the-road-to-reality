package com.trtr.upkeep;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

import com.trtr.TRTRItems;
import com.trtr.engine.EngineModule;
import com.trtr.haulage.Brakes;
import com.trtr.haulage.HaulageModule;
import com.trtr.haulage.Locomotive;
import com.trtr.life.LifeModule;
import com.trtr.petroleum.OilCanItem;
import com.trtr.power.Journal;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.Oiling;
import com.trtr.upkeep.Fault.First;
import com.trtr.upkeep.Fault.Spare;
import com.trtr.upkeep.Fault.Urgency;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * 检修（docs/018 磨损与检修）：哪台机器该修、修什么、要什么，只有 {@link #due} 一个问处。检修牌、维修工、机工、司炉、听棒都来这里问。
 *
 * <p>答的是机器自己（{@link Serviced}）。自己开不了口的——原版的矿车、别的模组的机器——由懂它的模块替它登记一个 {@link Inspector}。
 * 毛病都是站在跟前、贴着听棒听得见看得见的那些，不是看不见的寿命数。
 */
public final class Upkeep {
    /** 听得见响的距离，格。 */
    public static final int EARSHOT = 16;

    /** 替自己开不了口的东西看毛病：没有、不归它管的返回 null。thing 是方块实体或实体。 */
    @FunctionalInterface
    public interface Inspector {
        @Nullable
        Fault look(Object thing);
    }

    private static final List<Inspector> INSPECTORS = new CopyOnWriteArrayList<>();

    /** 扩展点：替原版的、别的模组的东西看毛病。自己的机器实现 {@link Serviced}，不用登记。 */
    public static void register(Inspector inspector) {
        INSPECTORS.add(inspector);
    }

    /** 这台机器、这辆车此刻最急的一处毛病；好好的返回 null。 */
    @Nullable
    public static Fault due(@Nullable Object thing) {
        if (thing == null || thing instanceof BlockEntity machine && machine.isRemoved() || thing instanceof Entity vehicle && !vehicle.isAlive()) return null;
        Fault worst = thing instanceof Serviced serviced ? serviced.due() : null;
        for (Inspector inspector : INSPECTORS) worst = Serviced.worse(worst, inspector.look(thing));
        return worst;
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
                    Fault fault = machine.getBlockPos().closerThan(center, reach) ? due(machine) : null;
                    if (fault != null) faults.add(fault);
                }
            }
        }
        for (Entity vehicle : level.getEntities((Entity) null, new AABB(center).inflate(reach))) {
            Fault fault = due(vehicle);
            if (fault != null) faults.add(fault);
        }
        faults.sort(Comparator.comparing(Fault::urgency).reversed().thenComparingDouble(fault -> fault.at().distSqr(center)));
        // A line goes dry all along at once, and is oiled all along from where one stands: one entry is enough for it.
        Set<Object> dryLines = new HashSet<>();
        // A flooded steam main is heard at every machine that stands on it: the place is the same, and so is the one entry.
        Set<String> said = new HashSet<>();
        faults.removeIf(fault -> !said.add(fault.at() + " " + fault.kind()));
        faults.removeIf(fault -> fault.job().equals(OILING) && level.getBlockEntity(fault.at()) instanceof MechanicalBlockEntity machine
                && machine.networkComponent() != null && !dryLines.add(machine.networkComponent()));
        return faults;
    }

    // ---- 常用的料和工具

    /** 上油那样活的名字。 */
    public static final String OILING = "oil";
    /** 抹得了轴承的：一件牛油、植物油，或者装着油的油壶。 */
    public static final Predicate<ItemStack> OIL = stack -> stack.is(EngineModule.LUBRICANTS) || stack.getItem() instanceof OilCanItem && OilCanItem.oilMb(stack) >= Oiling.OIL_MB;

    public static Spare hammer() {
        return new Spare(Journal::isHammer, new ItemStack(TRTRItems.STONE_HAMMER.get()), 1);
    }

    public static Spare grease() {
        return new Spare(OIL, new ItemStack(LifeModule.TALLOW.get()), 1);
    }

    /** count 件 item，别的不要。 */
    public static Spare just(Item item, int count) {
        return new Spare(stack -> stack.is(item), new ItemStack(item), count);
    }

    // ---- 原版的矿车

    /** 闸瓦磨到只剩两成。 */
    @Nullable
    private static Fault brakes(Object thing) {
        if (!(thing instanceof AbstractMinecart cart) || cart instanceof Locomotive || !Brakes.fitted(cart) || Brakes.wear(cart) < 0.8) return null;
        Predicate<ItemStack> gear = stack -> stack.is(HaulageModule.BRAKE_GEAR.get()) && stack.getDamageValue() < stack.getMaxDamage() / 2;
        return Fault.of(cart, "brake", "brake", Brakes.wear(cart) >= 1 ? Urgency.STOPPED : Urgency.SOON, cart.getDeltaMovement().lengthSqr() > 1e-4 ? First.STOP : First.NOTHING, 250,
                List.of(new Spare(gear, new ItemStack(HaulageModule.BRAKE_GEAR.get()), 1)), who -> who.click(cart, gear));
    }

    static void bootstrap() {
        register(Upkeep::brakes);
    }

    private Upkeep() {}
}
