package com.trtr.engine;

import com.trtr.fluid.VesselBlockEntity;
import com.trtr.chem.Oils;
import com.trtr.process.EngineRules;
import com.trtr.process.EngineRules.Model;
import com.trtr.process.RoadRules;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 载货汽车：54 格，汽油机。玩家自己开；聚落的车夫也会开（{@link #driveTo}），他按两格宽找路，挑铺了路面的走。
 */
public final class Lorry extends MotorVehicle {
    public static final int SLOTS = 54;
    /** 车夫从旁边的油桶里加油，桶离车这么近，格。 */
    private static final int PUMP_REACH = 5;
    /** 车夫不会把油门踩到底，m/s。 */
    private static final double SETTLER_TOP = 8;

    /** 车夫这一刻要去哪儿；过了 orderedUntil 就是没人开了。 */
    private final Chauffeur chauffeur = new Chauffeur(this);
    private int orderedUntil = -1;
    private int lookedForFuel = -1000;

    public Lorry(EntityType<? extends Lorry> type, Level level) {
        super(type, level, Model.LORRY, SLOTS);
    }

    @Override
    protected int tyreCount() {
        return 4;
    }

    @Override
    protected double tonnes() {
        return EngineRules.LORRY_TONNES + cargoTonnes();
    }

    @Override
    protected double ladenFraction() {
        return cargoTonnes() / EngineRules.LORRY_RATED_TONNES;
    }

    @Override
    protected Tyres.Tyre bareWheels() {
        return Tyres.RIMS;
    }

    @Override
    protected double grip() {
        return EngineRules.LORRY_GRIP;
    }

    @Override
    protected double topGear() {
        return 16;
    }

    // ---------------------------------------------------------------- 车夫

    /** 车夫坐在车上让它开往 goal，每刻说一次。STUCK 是没有两格宽的路过去。 */
    public Chauffeur.Progress driveTo(BlockPos goal) {
        orderedUntil = tickCount + 5;
        return chauffeur.goal(goal);
    }

    /** 刚上车，还没说去哪儿：先等他说。 */
    @Override
    protected void addPassenger(net.minecraft.world.entity.Entity passenger) {
        super.addPassenger(passenger);
        orderedUntil = tickCount;
    }

    /** 车夫开得了：没坏，有油有机油有水，油不够先找旁边的桶加。 */
    public boolean roadworthy() {
        if (motor.fuelFraction() < 0.5) refuel();
        return motor.trouble() == null && motor.fuelFraction() > 0.05 && motor.oil() > 0 && motor.water() > 0.2 * motor.model.waterMb;
    }

    /** 车夫起动它：有起动机就按，没有就摇。 */
    public boolean startedBy(Mob driver) {
        if (motor.running() || startItself()) return true;
        if (tickCount % 10 != 0) return false;
        driver.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        return crank(Servicing.PULL_JOULES);
    }

    /** 从旁边放着的汽油桶、油罐里加满。 */
    private void refuel() {
        if (tickCount - lookedForFuel < 100) return;
        lookedForFuel = tickCount;
        BlockPos here = blockPosition();
        for (BlockPos pos : BlockPos.betweenClosed(here.offset(-PUMP_REACH, -1, -PUMP_REACH), here.offset(PUMP_REACH, 2, PUMP_REACH))) {
            if (motor.freeFuelMb() < 100) return;
            if (!level().isLoaded(pos) || !(level().getBlockEntity(pos) instanceof VesselBlockEntity vessel)) continue;
            var oil = Oils.layer(vessel.solution());
            if (oil.isEmpty() || vessel.solution().waterMb() > 1 || EngineRules.unsuited(motor.model.cycle, oil) > EngineRules.TOLERATED
                    || !oil.components().stream().allMatch(EngineRules::isFuel)) continue;
            Servicing.pour(motor, vessel.drain(Math.min(motor.freeFuelMb(), vessel.volumeMb())));
        }
    }

    /** 商队：去这么远、路修到几成好，平均跑多快，m/s。 */
    private double meanSpeed(double roadQuality) {
        double field = EngineRules.roadLimit(RoadRules.Surface.NONE);
        double paved = Math.min(SETTLER_TOP, wheels().topSpeed());
        return Math.min(paved, field + (paved - field) * roadQuality);
    }

    public int tripTicks(double metres, double roadQuality) {
        return (int) Math.ceil(metres / meanSpeed(roadQuality) * 20);
    }

    /** 载着 cargo 吨货跑这么远要烧的热，J。 */
    private double tripHeat(double metres, double roadQuality, double cargo) {
        double rolling = EngineRules.rolling(RoadRules.Surface.NONE) * (1 - roadQuality) + EngineRules.rolling(RoadRules.Surface.PAVED) * roadQuality;
        double load = EngineRules.cruisingWatts(meanSpeed(roadQuality), EngineRules.LORRY_TONNES + cargo,
                rolling * wheels().rolling(), 0) / motor.model.watts;
        return motor.model.heatWatts(load) * metres / meanSpeed(roadQuality);
    }

    /** 油箱里的够不够跑这一趟：还没装货就按照设计装满算。 */
    public boolean fuelledFor(double metres, double roadQuality) {
        return Oils.joules(motor.fuel()) >= tripHeat(metres, roadQuality, Math.max(cargoTonnes(), isEmpty() ? EngineRules.LORRY_RATED_TONNES : 0));
    }

    /** 一程跑完了：烧的油从油箱里扣，按眼下车上的货算。 */
    public void burnTrip(double metres, double roadQuality) {
        double held = Oils.joules(motor.fuel());
        if (held <= 0) return;
        var fuel = motor.drainFuel();
        motor.addFuel(fuel.scaled(Math.max(0, 1 - tripHeat(metres, roadQuality, cargoTonnes()) / held)));
    }

    @Override
    protected void drive(double pedal, double wheel) {
        if (!(getFirstPassenger() instanceof Mob driver)) {
            super.drive(pedal, wheel);
            return;
        }
        if (tickCount > orderedUntil + 100) {
            ejectPassengers();
        } else if (tickCount > orderedUntil || !motor.running()) {
            stand();
        } else {
            chauffeur.tick((ServerLevel) level(), driver);
        }
    }

    /** 自动驾驶的一刻：车头转向 next，沿直线开过去，快慢看路、看弯、看离终点多远。 */
    void follow(Vec3 next, double left) {
        Vec3 gap = next.subtract(position()).multiply(1, 0, 1);
        double distance = gap.length();
        if (distance < 1e-3) return;
        float yaw = (float) (Mth.atan2(gap.z, gap.x) * Mth.RAD_TO_DEG) - 90;
        double facing = Math.max(0, Math.cos(Math.toRadians(Mth.wrapDegrees(yaw - getYRot()))));
        setYRot(Mth.approachDegrees(getYRot(), yaw, 9));
        double limit = Math.min(Math.min(topSpeed(), SETTLER_TOP) * Math.max(0.15, facing), left + 1);
        double rolling = EngineRules.rolling(road()) * wheels().rolling();
        double gain = EngineRules.acceleration(1, Math.max(0, speed()), motor.model.watts * motor.strength(), tonnes(), rolling, 0, grip());
        double now = speed() > limit ? Math.max(limit, speed() - EngineRules.BRAKE / 20) : Math.min(limit, Math.max(0, speed()) + gain / 20);
        setSpeed(now);
        burnFor(Math.min(motor.model.watts, EngineRules.cruisingWatts(now, tonnes(), rolling, 0)));
        roll(gap.scale(Math.min(distance, now / 20) / distance));
    }

    @Override
    protected double[] controls() {
        return getFirstPassenger() instanceof Mob ? new double[] {0, 0} : super.controls();
    }

    @Override
    protected Item getDropItem() {
        return EngineModule.LORRY_ITEM.get();
    }

    @Override
    protected AbstractContainerMenu menu(int id, Inventory inventory) {
        return ChestMenu.sixRows(id, inventory, this);
    }
}
