package com.trtr.engine;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.fluid.Atmosphere;
import com.trtr.process.EngineRules;
import com.trtr.process.EngineRules.Cycle;
import com.trtr.process.EngineRules.Model;
import com.trtr.process.EngineRules.Motor;
import com.trtr.process.RoadRules;
import com.trtr.settler.Facilities;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.Vec3;

/**
 * 装着内燃机的车（docs/040）：发动机和机座上的同一套规则（{@link Motor}），走多快由功率、重量、路面和轮胎算。
 * 坐上去按前后左右开；停着时发动机没有起动机就得拿摇把摇。潜行右键打开货厢。没人在车上半分钟，发动机自己停。
 *
 * <p>车不是实心的（不覆写 canBeCollidedWith），和牛车一样：寻路只看方块，看不见实体，实心的车是一堵走不过去又绕不开的墙，
 * 下了车的车夫、牵着的牛都会顶在上面。
 */
public abstract class MotorVehicle extends VehicleEntity implements ContainerEntity, com.trtr.upkeep.Serviced {
    private static final EntityDataAccessor<Boolean> RUNNING = SynchedEntityData.defineId(MotorVehicle.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Float> STEERING = SynchedEntityData.defineId(MotorVehicle.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<ItemStack> TYRES = SynchedEntityData.defineId(MotorVehicle.class, EntityDataSerializers.ITEM_STACK);
    /** 前轮打到底时转弯的半径，m。 */
    private static final double TURNING_CIRCLE = 3.5;
    private static final int LEFT_ALONE_TICKS = 600;

    protected final Motor motor;
    private NonNullList<ItemStack> items;
    private ResourceKey<LootTable> lootTable;
    private long lootTableSeed;
    /** 沿车头方向的速度，格/秒。 */
    private double speed;
    private double workJoules;
    private double travelled;
    private int alone;
    private long pulled;

    private int lerpSteps;
    private double lerpX, lerpY, lerpZ, lerpYaw;
    private float turned;
    /** 走过的路，车轮按它转（只在客户端用）。 */
    public float roll, rollBefore;

    protected MotorVehicle(EntityType<? extends MotorVehicle> type, Level level, Model model, int slots) {
        super(type, level);
        motor = new Motor(model);
        motor.setRadiator(true);
        items = NonNullList.withSize(slots, ItemStack.EMPTY);
    }

    // ---------------------------------------------------------------- 各车自己的

    /** 要几条胎。 */
    protected abstract int tyreCount();

    protected abstract double tonnes();

    /** 没装胎时轮子的样子：载货汽车是光轮辋，拖拉机是带抓地齿的铁轮。 */
    protected abstract Tyres.Tyre bareWheels();

    /** 驱动轮抓得住多少，见 {@link EngineRules#LORRY_GRIP}。 */
    protected abstract double grip();

    /** 变速箱最多跑这么快，m/s。 */
    protected abstract double topGear();

    /** 除重量以外的拖拽，N。 */
    protected double drag() {
        return 0;
    }

    /** 走过一段路以后的活（犁、收割）。 */
    protected void worked(ServerLevel level) {}

    /** 这一刻的载重，0（空车）～1（照设计装满），超载就大于 1：胎的 {@link Tyres.Tyre#heavyWear} 按它折磨损。 */
    protected double ladenFraction() {
        return 0;
    }

    // ---------------------------------------------------------------- 状态

    public Motor motor() { return motor; }
    public boolean running() { return entityData.get(RUNNING); }
    /** 前轮打的角，度，左正右负。 */
    public float steering() { return entityData.get(STEERING); }
    public ItemStack tyres() { return entityData.get(TYRES); }
    /** 现在的速度，格/秒，往前为正。 */
    public double speed() { return speed; }

    public void fitTyres(ItemStack tyres) {
        ItemStack fresh = tyres.copy();
        Tyres.Tyre tyre = Tyres.of(fresh);
        double worn = com.trtr.forge.Workpieces.wear(fresh);
        travelled = tyre == null || worn <= 0 ? 0 : worn * tyre.lifeMetres(); // from here on the vehicle keeps the count
        com.trtr.forge.Workpieces.setWear(fresh, 0);
        entityData.set(TYRES, fresh);
    }

    protected final Tyres.Tyre wheels() {
        Tyres.Tyre tyre = Tyres.of(tyres());
        return tyre == null ? bareWheels() : tyre;
    }

    /** 车下的路面：一格的一半高的路板，车自己就在那一格里。 */
    public RoadRules.Surface road() {
        var below = Facilities.surface(level().getBlockState(getBlockPosBelowThatAffectsMyMovement()));
        var here = Facilities.surface(level().getBlockState(blockPosition()));
        return here.quality() > below.quality() ? here : below;
    }

    public double topSpeed() {
        return Math.min(topGear(), Math.min(wheels().topSpeed(), EngineRules.roadLimit(road())));
    }

    /** 按几下起动钮；没有起动机、电瓶没电返回 false。 */
    public boolean startItself() {
        if (motor.running()) return true;
        if (!motor.canStartItself()) return false;
        boolean caught = motor.electricStart();
        if (caught) playSound(SoundEvents.FIREWORK_ROCKET_BLAST, 0.5F, 0.7F);
        entityData.set(RUNNING, caught);
        return caught;
    }

    /** 摇一把。 */
    public boolean crank(double joules) {
        boolean caught = motor.crank(joules);
        playSound(caught ? SoundEvents.FIREWORK_ROCKET_BLAST : SoundEvents.PISTON_CONTRACT, 0.5F, 0.7F);
        entityData.set(RUNNING, caught);
        return caught;
    }

    public Component status() {
        return Servicing.status(motor);
    }

    private Component dashboard() {
        return Component.translatable("message.trtr.vehicle.dashboard", String.format(Locale.ROOT, "%.0f", Math.abs(speed) * 3.6), status());
    }

    // ---------------------------------------------------------------- 玩家

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        InteractionResult result = super.interact(player, hand);
        if (result != InteractionResult.PASS) return result;
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        ItemStack held = player.getItemInHand(hand);
        if (held.is(EngineModule.STARTING_HANDLE.get())) {
            if (!motor.running() && level().getGameTime() - pulled >= Servicing.PULL_TICKS) {
                pulled = level().getGameTime();
                player.causeFoodExhaustion(Servicing.PULL_EXHAUSTION);
                crank(Servicing.PULL_JOULES);
            }
            player.displayClientMessage(status(), true);
        } else if (Tyres.of(held) != null) {
            changeTyres(player, held);
        } else if (Servicing.wants(held)) {
            player.displayClientMessage(Servicing.apply(motor, player, hand, held), true);
        } else if (!equip(player, held)) {
            if (player.isSecondaryUseActive()) return interactWithContainerVehicle(player);
            if (!motor.running() && !startItself()) player.displayClientMessage(status(), true);
            return player.startRiding(this) ? InteractionResult.CONSUME : InteractionResult.PASS;
        }
        return InteractionResult.CONSUME;
    }

    /** 胎磨到只剩这么几成，看得见帘布，就该备一套了。 */
    private static final double BALD = 0.15;

    /** 发动机的毛病，和快磨穿的胎。 */
    @Override
    @org.jetbrains.annotations.Nullable
    public com.trtr.upkeep.Fault due() {
        Tyres.Tyre tyre = Tyres.of(tyres());
        var treads = new com.trtr.upkeep.Fault.Spare(held -> Tyres.of(held) != null && com.trtr.forge.Workpieces.wear(held) < 0.5, new ItemStack(tyres().getItem()), tyreCount());
        boolean moving = getDeltaMovement().horizontalDistanceSqr() > 1e-4;
        com.trtr.upkeep.Fault bald = tyre == null || travelled < (1 - BALD) * tyre.lifeMetres() ? null
                : com.trtr.upkeep.Fault.of(this, "tyres", "tyres", com.trtr.upkeep.Fault.Urgency.SOON, moving ? com.trtr.upkeep.Fault.First.STOP : com.trtr.upkeep.Fault.First.NOTHING, 500,
                        java.util.List.of(treads), who -> who.click(this, treads.part()));
        return com.trtr.upkeep.Serviced.worse(Servicing.due(blockPosition(), getDisplayName(), motor, (who, part) -> who.click(this, part)), bald);
    }

    /** 挂农具之类；不是这车用的东西返回 false。 */
    protected boolean equip(Player player, ItemStack held) {
        return false;
    }

    /** 卸下来的那一套：跑薄的还是薄的。 */
    private ItemStack takenOff() {
        ItemStack old = tyres().copy();
        Tyres.Tyre tyre = Tyres.of(old);
        if (tyre != null && Double.isFinite(tyre.lifeMetres())) com.trtr.forge.Workpieces.setWear(old, travelled / tyre.lifeMetres());
        return old;
    }

    private void changeTyres(Player player, ItemStack held) {
        if (held.getCount() < tyreCount() && !player.hasInfiniteMaterials()) {
            player.displayClientMessage(Component.translatable("message.trtr.vehicle.tyres_needed", tyreCount()), true);
            return;
        }
        ItemStack old = takenOff();
        fitTyres(held.copyWithCount(tyreCount()));
        held.consume(tyreCount(), player);
        if (!old.isEmpty()) com.trtr.crafting.KnappingMenu.give(player, old);
        playSound(SoundEvents.SMITHING_TABLE_USE, 0.6F, 0.9F);
        player.displayClientMessage(Component.translatable("message.trtr.vehicle.tyres_fitted", tyres().getHoverName()), true);
    }

    // ---------------------------------------------------------------- 行走

    /** 这一刻的操纵：油门 -1～1，方向 -1（右）～1（左）。没人开是 null。 */
    protected double[] controls() {
        if (!(getFirstPassenger() instanceof Player driver)) return null;
        return new double[] {Math.signum(Math.round(driver.zza * 10)), Math.signum(Math.round(driver.xxa * 10))};
    }

    @Override
    public void tick() {
        if (getHurtTime() > 0) setHurtTime(getHurtTime() - 1);
        if (getDamage() > 0) setDamage(getDamage() - 1);
        super.tick();
        if (level().isClientSide()) {
            glide();
            return;
        }
        ServerLevel level = (ServerLevel) level();
        double[] controls = controls();
        alone = controls == null ? alone + 1 : 0;
        if (alone > LEFT_ALONE_TICKS && motor.running()) motor.stop("switched_off");
        if (getFluidHeight(FluidTags.WATER) > 0.7 && motor.running()) motor.stop("drowned");
        if (controls == null) stand();
        else drive(controls[0], controls[1]);
        if (tickCount % 20 == 0) second(level);
        entityData.set(RUNNING, motor.running());
    }

    /** 没人开，或者停在那儿等：拉着手刹。 */
    protected final void stand() {
        speed = Mth.approach((float) speed, 0, (float) (EngineRules.BRAKE / 20));
        entityData.set(STEERING, Mth.approach(steering(), 0, 6));
        roll(Vec3.directionFromRotation(0, getYRot()).scale(speed / 20));
    }

    protected void drive(double pedal, double wheel) {
        entityData.set(STEERING, Mth.approach(steering(), (float) (wheel * 30), 6));
        var surface = road();
        double rolling = EngineRules.rolling(surface) * wheels().rolling();
        double tonnes = tonnes();
        double watts = motor.model.watts * motor.strength();
        double top = topSpeed();
        double before = speed;
        speed += EngineRules.acceleration(motor.running() ? pedal : 0, speed, watts, tonnes, rolling, drag(), grip()) / 20;
        if (before * speed < 0) speed = 0; // braked or rolled to a stand
        speed = Mth.clamp(speed, -top * 0.4, top);
        if (pedal != 0 && motor.running() && pedal * speed > 0) {
            // flat out until it has the speed it wants, after that only what the road takes
            workJoules += (Math.abs(speed) < top * (speed < 0 ? 0.4 : 1) - 1e-6 ? watts : Math.min(watts, EngineRules.cruisingWatts(speed, tonnes, rolling, drag()))) / 20;
        }
        double step = speed / 20;
        setYRot(getYRot() - (float) Mth.clamp(Math.toDegrees(step / TURNING_CIRCLE) * steering() / 30, -6, 6));
        Vec3 way = Vec3.directionFromRotation(0, getYRot()).scale(step);
        roll(way);
    }

    /** 走一刻：way 是水平的位移。撞上东西就停。 */
    protected final void roll(Vec3 way) {
        double x = getX();
        double z = getZ();
        double fall = isInWater() ? -0.04 : getDeltaMovement().y - getGravity();
        setDeltaMovement(way.x, fall, way.z);
        move(MoverType.SELF, getDeltaMovement());
        if (onGround()) setDeltaMovement(Vec3.ZERO);
        double moved = Math.hypot(getX() - x, getZ() - z);
        if (moved < way.horizontalDistance() * 0.5) speed *= 0.3;
        wearTyres(moved);
        if (moved > 0.001 && level() instanceof ServerLevel level) worked(level);
    }

    /** 自动驾驶直接给速度（{@link Chauffeur}）。 */
    final void setSpeed(double metresPerSecond) {
        speed = metresPerSecond;
    }

    final void burnFor(double watts) {
        workJoules += watts / 20;
    }

    private void wearTyres(double metres) {
        Tyres.Tyre tyre = Tyres.of(tyres());
        if (tyre == null) return;
        // 载重下胎里生热，生热多的胶掉块掉得快（丁苯）；跑不热的（天然）满载也按原样磨
        travelled += metres * (1 + (tyre.heavyWear() - 1) * Math.max(0, ladenFraction()));
        if (travelled < tyre.lifeMetres()) return;
        entityData.set(TYRES, ItemStack.EMPTY);
        travelled = 0;
        playSound(SoundEvents.ITEM_BREAK, 1.0F, 0.6F);
        if (getFirstPassenger() instanceof Player driver) driver.displayClientMessage(Component.translatable("message.trtr.vehicle.tyres_worn"), true);
    }

    private void second(ServerLevel level) {
        boolean turning = motor.running();
        Mixture gas = motor.step(workJoules / motor.model.watts, Atmosphere.ambientK(level(), blockPosition()));
        boolean loaded = workJoules > motor.model.watts * 0.1;
        workJoules = 0;
        if (!turning) return;
        Atmosphere.releaseUp(level, blockPosition(), gas);
        boolean diesel = motor.model.cycle == Cycle.DIESEL;
        if (motor.running()) {
            playSound(SoundEvents.PISTON_EXTEND, motor.knocking() ? 0.6F : 0.3F, diesel ? 0.6F : 1.1F);
            Vec3 pipe = position().add(Vec3.directionFromRotation(0, getYRot()).scale(-getBbWidth() * 0.7));
            if (motor.smokesBlue()) level.sendParticles(Servicing.BLUE_SMOKE, pipe.x, pipe.y + 0.1, pipe.z, 3, 0.1, 0.1, 0.1, 0);
            level.sendParticles(diesel || motor.knocking() ? ParticleTypes.LARGE_SMOKE : ParticleTypes.SMOKE, pipe.x, pipe.y + 0.4, pipe.z, loaded ? 3 : 1, 0.1, 0.1, 0.1, 0.01);
        } else {
            playSound(motor.stopped().equals("seized") ? SoundEvents.ANVIL_LAND : SoundEvents.FIRE_EXTINGUISH, 0.8F, 0.6F);
        }
        if (getFirstPassenger() instanceof Player driver) driver.displayClientMessage(dashboard(), true);
        if (loaded && proves()) EngineModule.prove(level, blockPosition(), motor.model);
    }

    /** 车上有活（拉着货、拖着犁）才算带动了负荷。 */
    protected boolean proves() {
        return !isEmpty();
    }

    // ---------------------------------------------------------------- 客户端：平滑，司机跟着车头转

    private void glide() {
        double x = getX();
        double z = getZ();
        float yaw = getYRot();
        if (lerpSteps > 0) {
            lerpPositionAndRotationStep(lerpSteps, lerpX, lerpY, lerpZ, lerpYaw, 0);
            lerpSteps--;
        }
        turned = Mth.wrapDegrees(getYRot() - yaw);
        Vec3 forward = Vec3.directionFromRotation(0, getYRot());
        rollBefore = roll;
        roll += (float) ((getX() - x) * forward.x + (getZ() - z) * forward.z);
    }

    @Override
    protected void positionRider(Entity passenger, MoveFunction move) {
        super.positionRider(passenger, move);
        if (!(passenger instanceof Player)) {
            passenger.setYRot(getYRot());
            passenger.setYHeadRot(getYRot());
            if (passenger instanceof LivingEntity living) living.setYBodyRot(getYRot());
        } else if (level().isClientSide()) {
            passenger.setYRot(passenger.getYRot() + turned);
            passenger.setYHeadRot(passenger.getYHeadRot() + turned);
        }
    }

    @Override
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        lerpX = x;
        lerpY = y;
        lerpZ = z;
        lerpYaw = yaw;
        lerpSteps = steps + 1;
    }

    @Override public double lerpTargetX() { return lerpSteps > 0 ? lerpX : getX(); }
    @Override public double lerpTargetY() { return lerpSteps > 0 ? lerpY : getY(); }
    @Override public double lerpTargetZ() { return lerpSteps > 0 ? lerpZ : getZ(); }
    @Override public float lerpTargetYRot() { return lerpSteps > 0 ? (float) lerpYaw : getYRot(); }

    @Override
    public float maxUpStep() {
        return 1.0F;
    }

    @Override
    protected double getDefaultGravity() {
        return 0.08;
    }

    @Override
    public boolean causeFallDamage(float distance, float multiplier, DamageSource source) {
        return false;
    }

    @Override
    protected MovementEmission getMovementEmission() {
        return MovementEmission.EVENTS;
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    /** 从旁边下车，不是从车顶。 */
    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        for (float turn : new float[] {90, -90, 180, 0}) {
            Vec3 off = getCollisionHorizontalEscapeVector(getBbWidth() * Mth.SQRT_OF_TWO, passenger.getBbWidth(), getYRot() + turn);
            for (int up = 1; up >= -1; up--) {
                BlockPos ground = BlockPos.containing(getX() + off.x, getY() + up, getZ() + off.z);
                double floor = level().getBlockFloorHeight(ground);
                if (!DismountHelper.isBlockFloorValid(floor)) continue;
                Vec3 at = new Vec3(getX() + off.x, ground.getY() + floor, getZ() + off.z);
                if (DismountHelper.canDismountTo(level(), at, passenger, passenger.getPose())) return at;
            }
        }
        return super.getDismountLocationForPassenger(passenger);
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengers().size() < 2;
    }

    // ---------------------------------------------------------------- 货物与存档

    private final com.trtr.haulage.Load load = new com.trtr.haulage.Load(this);

    /** 车上的货，吨。 */
    protected double cargoTonnes() {
        return load.kg(tickCount) / 1000;
    }

    @Override
    public ItemStack getPickResult() {
        return new ItemStack(getDropItem());
    }

    @Override
    protected void destroy(DamageSource source) {
        super.destroy(source);
        chestVehicleDestroyed(source, level(), this);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide() && reason.shouldDestroy()) {
            Containers.dropContents(level(), this, this);
            motor.setRadiator(false); // part of the vehicle itself
            Servicing.dropFittings(motor, level(), blockPosition());
            Containers.dropItemStack(level(), getX(), getY(), getZ(), takenOff());
        }
        super.remove(reason);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(RUNNING, false);
        builder.define(STEERING, 0F);
        builder.define(TYRES, ItemStack.EMPTY);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        addChestVehicleSaveData(tag, registryAccess());
        tag.put("Motor", MotorTag.write(motor));
        if (!tyres().isEmpty()) tag.put("Tyres", tyres().save(registryAccess()));
        tag.putDouble("Travelled", travelled);
        tag.putDouble("Speed", speed);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        readChestVehicleSaveData(tag, registryAccess());
        MotorTag.read(motor, tag.getCompound("Motor"));
        entityData.set(TYRES, ItemStack.parseOptional(registryAccess(), tag.getCompound("Tyres")));
        entityData.set(RUNNING, motor.running());
        travelled = tag.getDouble("Travelled");
        speed = tag.getDouble("Speed");
    }

    @Override public int getContainerSize() { return items.size(); }
    @Override public ItemStack getItem(int slot) { return getChestVehicleItem(slot); }
    @Override public ItemStack removeItem(int slot, int amount) { return removeChestVehicleItem(slot, amount); }
    @Override public ItemStack removeItemNoUpdate(int slot) { return removeChestVehicleItemNoUpdate(slot); }
    @Override public void setItem(int slot, ItemStack stack) { setChestVehicleItem(slot, stack); }
    @Override public void setChanged() {}
    @Override public boolean stillValid(Player player) { return isChestVehicleStillValid(player); }
    @Override public void clearContent() { clearChestVehicleContent(); }
    @Override public ResourceKey<LootTable> getLootTable() { return lootTable; }
    @Override public void setLootTable(ResourceKey<LootTable> table) { lootTable = table; }
    @Override public long getLootTableSeed() { return lootTableSeed; }
    @Override public void setLootTableSeed(long seed) { lootTableSeed = seed; }
    @Override public NonNullList<ItemStack> getItemStacks() { return items; }
    @Override public void clearItemStacks() { items = NonNullList.withSize(items.size(), ItemStack.EMPTY); }

    /** 自己的格数对应的界面。 */
    protected abstract AbstractContainerMenu menu(int id, Inventory inventory);

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        unpackChestVehicleLootTable(player);
        return menu(id, inventory);
    }

    /** 车的物品：对着地面用，车头朝着玩家看的方向。 */
    public static final class VehicleItem extends Item {
        private final java.util.function.Supplier<? extends EntityType<? extends MotorVehicle>> type;

        public VehicleItem(Properties properties, java.util.function.Supplier<? extends EntityType<? extends MotorVehicle>> type) {
            super(properties);
            this.type = type;
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
            MotorVehicle vehicle = type.get().create(level);
            Vec3 at = context.getClickLocation();
            vehicle.moveTo(at.x, at.y, at.z, context.getRotation(), 0);
            if (!level.noCollision(vehicle, vehicle.getBoundingBox().deflate(0.05).move(0, 0.06, 0))) {
                if (context.getPlayer() != null) context.getPlayer().displayClientMessage(Component.translatable("message.trtr.vehicle.no_room"), true);
                return InteractionResult.FAIL;
            }
            ItemStack stack = context.getItemInHand();
            vehicle.setCustomName(stack.get(DataComponents.CUSTOM_NAME));
            level.addFreshEntity(vehicle);
            stack.consume(1, context.getPlayer());
            return InteractionResult.CONSUME;
        }
    }
}
