package com.trtr.haulage;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.trtr.process.HaulageRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.Vec3;

/**
 * 机车（docs/018 固体物流）：跑在任何轨道上的小机车，列车的力学在 {@link HaulageRules#trainAcceleration}，出力的是什么由子类定。
 * 坐上去按前后开关汽门（油门）；潜行空手右键把挨着的矿车挂成一列或摘开。挂几辆没有限制，拖不拖得动、停不停得住看重量和坡度：
 * 拖不动时轮子在原地打滑冒火星，停不住时冲过站、溜下坡。
 * 没通电的动力铁轨是站台，停在上面；通电的激活铁轨让它原地掉头开回去。熄着火的机车就是一辆普通矿车。
 */
public abstract class Locomotive extends AbstractMinecart {
    /** 车与车之间的距离，格。机车长一些。 */
    private static final double FIRST_GAP = 1.8;
    private static final double GAP = 1.5;
    /** 离前车这么远就脱钩。 */
    private static final double BREAK_AWAY = 5;
    /** 跟车的矿车要能追上来，机车只跑到轨道限速的九成。 */
    private static final double TOP = 0.9;

    private static final EntityDataAccessor<Boolean> FIRED = SynchedEntityData.defineId(Locomotive.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> REGULATOR = SynchedEntityData.defineId(Locomotive.class, EntityDataSerializers.INT);
    /** 车头的朝向，度。原版矿车的 yRot 会前后翻转，不能用。 */
    private static final EntityDataAccessor<Float> FRONT = SynchedEntityData.defineId(Locomotive.class, EntityDataSerializers.FLOAT);

    private final List<UUID> train = new ArrayList<>();
    /** 沿车头方向的速度，格/刻。 */
    private double speed;
    /** 这一秒里拉车做的功，J；子类每秒按它烧煤烧油。 */
    protected double workJoules;
    private int lastInput;
    private BlockPos turnedAt;

    protected Locomotive(EntityType<? extends Locomotive> type, Level level) {
        super(type, level);
    }

    /** 摆到 pos 这格轨道上，车头朝 yaw 那一头。 */
    protected final void placeOn(ServerLevel level, BlockPos pos, float yaw) {
        BlockState state = level.getBlockState(pos);
        RailShape shape = ((BaseRailBlock) state.getBlock()).getRailDirection(state, level, pos, null);
        moveTo(pos.getX() + 0.5, pos.getY() + (shape.isAscending() ? 0.5625 : 0.0625), pos.getZ() + 0.5);
        boolean eastWest = shape == RailShape.EAST_WEST || shape == RailShape.ASCENDING_EAST || shape == RailShape.ASCENDING_WEST;
        Vec3 look = Vec3.directionFromRotation(0, yaw);
        setFront(eastWest ? new Vec3(look.x < 0 ? -1 : 1, 0, 0) : new Vec3(0, 0, look.z < 0 ? -1 : 1));
    }

    // ---------------------------------------------------------------- 各机车自己的

    /** 火烧着、发动机转着。 */
    protected abstract boolean live();

    /** 此刻有汽、有劲。 */
    protected abstract boolean pulling();

    /** 机器此刻拿得出的功率，W。 */
    protected abstract double watts();

    /** 过一秒：烧掉 {@link #workJoules} 该烧的，再把它清零。 */
    protected abstract void second();

    /** 拿着东西右键：加煤加水、点火、起动。不是这车用的返回 false。 */
    protected abstract boolean serve(Player player, InteractionHand hand, ItemStack held);

    public abstract Component status();

    /** 客户端：冒烟。 */
    protected abstract void smoke();

    /** 走着的声音，每隔一段路一声。 */
    protected abstract void puff();

    // ---------------------------------------------------------------- 状态

    public int regulator() { return entityData.get(REGULATOR); }
    public boolean fired() { return entityData.get(FIRED); }
    public float frontYaw() { return entityData.get(FRONT); }
    /** 挂着几辆车。 */
    public int trainLength() { return train.size(); }
    /** 现在的速度，格/秒，往车头方向为正。 */
    public double speed() { return speed * 20; }

    public void setRegulator(int position) {
        entityData.set(REGULATOR, Mth.clamp(position, -1, 1));
    }

    protected final Vec3 front() {
        return Vec3.directionFromRotation(0, frontYaw());
    }

    private void setFront(Vec3 way) {
        entityData.set(FRONT, (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90);
    }

    // ---------------------------------------------------------------- 操作

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        InteractionResult result = super.interact(player, hand);
        if (result.consumesAction()) return result;
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        ItemStack held = player.getItemInHand(hand);
        if (serve(player, hand, held)) {
            entityData.set(FIRED, live());
        } else if (player.isSecondaryUseActive()) {
            if (train.isEmpty()) couple();
            else train.clear();
            playSound(SoundEvents.CHAIN_PLACE, 1.0F, 0.8F);
            player.displayClientMessage(Component.translatable("message.trtr.locomotive.train", train.size()), true);
            return InteractionResult.CONSUME;
        } else if (!isVehicle()) {
            player.startRiding(this);
        }
        player.displayClientMessage(status(), true);
        return InteractionResult.CONSUME;
    }

    /** 从机车起，一辆挨一辆地把两格之内的矿车挂上。 */
    public void couple() {
        AbstractMinecart last = this;
        while (true) {
            AbstractMinecart next = null;
            for (AbstractMinecart cart : level().getEntitiesOfClass(AbstractMinecart.class, last.getBoundingBox().inflate(2))) {
                if (cart instanceof Locomotive || train.contains(cart.getUUID()) || !cart.isOnRails() && !onARail(cart)) continue;
                if (cart.distanceTo(last) < 2.6 && (next == null || cart.distanceTo(last) < next.distanceTo(last))) next = cart;
            }
            if (next == null) return;
            train.add(next.getUUID());
            last = next;
        }
    }

    private static boolean onARail(AbstractMinecart cart) {
        return BaseRailBlock.isRail(cart.level(), cart.getCurrentRailPosition());
    }

    /** 坐着的人按前进往前推一档汽门，按后退往后拉一档。 */
    private void readDriver() {
        int input = getFirstPassenger() instanceof Player driver ? (int) Math.signum(Math.round(driver.zza * 10)) : 0;
        if (input != 0 && input != lastInput && getFirstPassenger() instanceof Player driver) {
            setRegulator(regulator() + input);
            playSound(SoundEvents.LEVER_CLICK, 0.6F, 0.8F);
            driver.displayClientMessage(status(), true);
        }
        lastInput = input;
    }

    // ---------------------------------------------------------------- 每刻

    @Override
    public void tick() {
        if (level().isClientSide()) {
            super.tick();
            if (fired() && random.nextInt(regulator() == 0 ? 10 : 3) == 0) smoke();
            return;
        }
        readDriver();
        if (tickCount % 20 == 0) {
            second();
            entityData.set(FIRED, live());
        }
        BlockPos rail = getCurrentRailPosition();
        BlockState track = level().getBlockState(rail);
        if (!BaseRailBlock.isRail(track)) {
            speed = 0;
            setRegulator(0);
            super.tick();
            return;
        }
        if (!live() && speed == 0) {
            super.tick(); // a cold engine is a heavy cart: anything may push, pull or winch it
            return;
        }
        List<AbstractMinecart> carts = carts();
        run(rail, track, carts);
        double x = getX();
        double z = getZ();
        Vec3 way = front().scale(speed);
        setDeltaMovement(way.x, getDeltaMovement().y, way.z);
        if (speed == 0) setDeltaMovement(Vec3.ZERO);
        super.tick();
        Vec3 moved = new Vec3(getX() - x, 0, getZ() - z);
        if (moved.length() > 0.01) setFront(speed < 0 ? moved.scale(-1) : moved);
        else if (Math.abs(speed) > 0.05) speed = 0; // against a buffer
        haul(carts);
        turnBeforeTheCartsRunOff(carts);
        if (Math.abs(speed) > 0.02 && tickCount % Math.max(4, (int) (1.6 / Math.abs(speed))) == 0) {
            puff();
        }
    }

    /** 汽门、坡度、载重定这一刻的速度。 */
    private void run(BlockPos rail, BlockState track, List<AbstractMinecart> carts) {
        int regulator = braking(track) ? 0 : regulator();
        if (turnedAt != null && !turnedAt.equals(rail)) turnedAt = null;
        double tonnes = HaulageRules.LOCOMOTIVE_TONNES;
        double climbing = tonnes * climb(this, front());
        double held = 0;
        AbstractMinecart next = this;
        for (AbstractMinecart cart : carts) {
            double weight = tonnes(cart);
            tonnes += weight;
            // a cart on a slope climbs when the train moves it towards the raised end
            climbing += weight * climb(cart, next.position().subtract(cart.position()));
            if (regulator == 0 && braking(level().getBlockState(cart.getCurrentRailPosition()))) held += weight;
            next = cart;
        }
        double top = getMaxSpeedWithRail() * TOP;
        double drive = pulling() ? regulator : 0;
        if (regulator == 0) {
            speed = Mth.clamp(HaulageRules.braked(speed * 20, tonnes, held, climbing, 0.05) / 20, -top, top);
            return;
        }
        double watts = watts();
        double before = speed;
        speed += HaulageRules.trainAcceleration(drive, speed * 20, tonnes, climbing, watts) / 400;
        if (before * regulator >= 0 && speed * regulator < 0) { // too much for it: the brake holds the train, if it can
            speed = HaulageRules.braked(before * 20, tonnes, 0, climbing, 0.05) / 20;
        }
        speed = Mth.clamp(speed, -top, top);
        workJoules += Math.abs(drive * HaulageRules.tractiveForce(speed * 20, watts) * 1000 * speed)
                * (Math.abs(speed) >= top - 1e-6 ? cruisingShare(tonnes, climbing, regulator, watts) : 1);
        if (drive != 0 && Math.abs(speed) < 0.001 && HaulageRules.resistance(tonnes, climbing * regulator) >= HaulageRules.adhesion()) slip();
    }

    /** 没通电的动力铁轨是站台：压在上面的车都被它抱住。 */
    private static boolean braking(BlockState track) {
        return track.getBlock() instanceof PoweredRailBlock powered && !powered.isActivatorRail() && !track.getValue(PoweredRailBlock.POWERED);
    }

    /** 拖不动：轮子在轨上空转，磨出火星。 */
    private void slip() {
        if (tickCount % 5 != 0 || !(level() instanceof ServerLevel server)) return;
        server.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK, getX(), getY() + 0.1, getZ(), 6, 0.35, 0.05, 0.35, 0.05);
        if (tickCount % 20 == 0) playSound(SoundEvents.GRINDSTONE_USE, 0.5F, 0.7F);
    }

    /** 到了限速以后汽门只开到抵得住阻力。 */
    private double cruisingShare(double tonnes, double climbing, int regulator, double watts) {
        return Mth.clamp(HaulageRules.resistance(tonnes, climbing * regulator) / HaulageRules.tractiveForce(speed * 20, watts), 0, 1);
    }

    /** 车在坡轨上、朝 way 走时：上坡 1，下坡 -1，平地 0。 */
    private static int climb(AbstractMinecart cart, Vec3 way) {
        BlockPos pos = cart.getCurrentRailPosition();
        BlockState state = cart.level().getBlockState(pos);
        if (!(state.getBlock() instanceof BaseRailBlock block)) return 0;
        RailShape shape = block.getRailDirection(state, cart.level(), pos, cart);
        Direction up = switch (shape) {
            case ASCENDING_EAST -> Direction.EAST;
            case ASCENDING_WEST -> Direction.WEST;
            case ASCENDING_NORTH -> Direction.NORTH;
            case ASCENDING_SOUTH -> Direction.SOUTH;
            default -> null;
        };
        return up == null ? 0 : (int) Math.signum(way.x * up.getStepX() + way.z * up.getStepZ());
    }

    /** 各辆车上的货，一秒称一次。 */
    private final java.util.Map<AbstractMinecart, Load> loads = new java.util.HashMap<>();

    /** 一辆车连货带人的重量，吨。 */
    private double tonnes(AbstractMinecart cart) {
        double tonnes = cart instanceof Locomotive ? HaulageRules.LOCOMOTIVE_TONNES : HaulageRules.CART_TONNES;
        if (cart.isVehicle()) tonnes += HaulageRules.RIDER_TONNES * cart.getPassengers().size();
        if (!(cart instanceof Container hold)) return tonnes;
        loads.keySet().removeIf(Entity::isRemoved);
        return tonnes + loads.computeIfAbsent(cart, key -> new Load(hold)).kg(tickCount) / 1000;
    }

    /** 挂着的车，从机车往后数；断了的那辆及它后面的都脱钩。刚载入时还没到齐，先等着。 */
    private List<AbstractMinecart> carts() {
        List<AbstractMinecart> carts = new ArrayList<>();
        AbstractMinecart last = this;
        for (UUID id : train) {
            Entity entity = ((ServerLevel) level()).getEntity(id);
            if (!(entity instanceof AbstractMinecart cart) || cart.isRemoved() || cart.distanceTo(last) > BREAK_AWAY) {
                if (tickCount > 100) {
                    while (train.size() > carts.size()) train.removeLast();
                }
                break;
            }
            carts.add(cart);
            last = cart;
        }
        return carts;
    }

    /** 每辆车跟着前一辆：离得远就赶上去，挤得近就让开，所以往回开时也推得动。 */
    private void haul(List<AbstractMinecart> carts) {
        AbstractMinecart leader = this;
        Vec3 leading = front().scale(speed);
        for (AbstractMinecart cart : carts) {
            Vec3 gap = leader.position().subtract(cart.position());
            double distance = gap.length();
            Vec3 way = gap.multiply(1, 0, 1).normalize();
            double pace = Math.signum(leading.dot(way)) * leading.length() + 0.25 * (distance - (leader == this ? FIRST_GAP : GAP));
            if (Math.abs(pace) < 0.005) pace = 0;
            leading = way.scale(pace);
            cart.setDeltaMovement(leading.x, cart.getDeltaMovement().y, leading.z);
            leader = cart;
        }
    }

    /** 倒着走时打头的是最后一辆车：它碰到通电的激活铁轨就掉头，不等机车自己压上去，否则车先出了轨。 */
    private void turnBeforeTheCartsRunOff(List<AbstractMinecart> carts) {
        if (speed >= 0 || carts.isEmpty()) return;
        BlockState track = level().getBlockState(carts.getLast().getCurrentRailPosition());
        if (track.getBlock() instanceof PoweredRailBlock powered && powered.isActivatorRail() && track.getValue(PoweredRailBlock.POWERED)) {
            speed = 0;
            setRegulator(-regulator());
        }
    }

    @Override
    public void activateMinecart(int x, int y, int z, boolean powered) {
        BlockPos here = new BlockPos(x, y, z);
        if (!powered || here.equals(turnedAt) || regulator() == 0) return;
        turnedAt = here;
        speed = 0;
        setRegulator(-regulator());
    }

    // ---------------------------------------------------------------- 矿车的行为改动

    /** 速度由 {@link #run} 定，原版的摩擦和坡度不再插手（没点火时照旧）。 */
    @Override
    protected void applyNaturalSlowdown() {
        if (!fired() && speed == 0) super.applyNaturalSlowdown();
    }

    @Override
    public double getSlopeAdjustment() {
        return !fired() && speed == 0 ? super.getSlopeAdjustment() : 0;
    }

    /** 原版载了人的矿车只走四分之三的速度，机车不减。 */
    @Override
    public void moveMinecartOnRail(BlockPos pos) {
        if (!fired() && speed == 0) {
            super.moveMinecartOnRail(pos);
            return;
        }
        double top = getMaxSpeedWithRail();
        Vec3 way = getDeltaMovement();
        move(net.minecraft.world.entity.MoverType.SELF, new Vec3(Mth.clamp(way.x, -top, top), 0, Mth.clamp(way.z, -top, top)));
    }

    @Override
    public void push(Entity entity) {
        if (!train.contains(entity.getUUID())) super.push(entity);
    }

    /** 牲口和人挡不住它，被它顶开。 */
    @Override
    public boolean canCollideWith(Entity entity) {
        return entity.canBeCollidedWith() && !isPassengerOfSameVehicle(entity);
    }

    @Override
    public AbstractMinecart.Type getMinecartType() {
        return AbstractMinecart.Type.FURNACE;
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return passenger instanceof Player && getPassengers().isEmpty();
    }

    /** 司机站在车尾的踏板上。 */
    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
        return front().scale(-0.75).add(0, 0.6, 0);
    }

    // ---------------------------------------------------------------- 掉落与存档

    @Override
    public ItemStack getPickResult() {
        return new ItemStack(getDropItem());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FIRED, false);
        builder.define(REGULATOR, 0);
        builder.define(FRONT, 0F);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putInt("Regulator", regulator());
        tag.putFloat("Front", frontYaw());
        tag.putDouble("Speed", speed);
        ListTag carts = new ListTag();
        for (UUID id : train) carts.add(NbtUtils.createUUID(id));
        tag.put("Train", carts);
        if (turnedAt != null) tag.put("TurnedAt", NbtUtils.writeBlockPos(turnedAt));
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        setRegulator(tag.getInt("Regulator"));
        entityData.set(FRONT, tag.getFloat("Front"));
        speed = tag.getDouble("Speed");
        train.clear();
        for (Tag cart : tag.getList("Train", Tag.TAG_INT_ARRAY)) train.add(NbtUtils.loadUUID(cart));
        turnedAt = NbtUtils.readBlockPos(tag, "TurnedAt").orElse(null);
        entityData.set(FIRED, live());
    }

    /** 机车的物品：对着轨道用，车头朝着玩家看的那一头。 */
    public static final class LocomotiveItem extends Item {
        private final Maker maker;

        /** 造一辆摆在这格轨道上的机车，还没加进世界。 */
        @FunctionalInterface
        public interface Maker {
            Locomotive onRail(ServerLevel level, BlockPos pos, float yaw);
        }

        public LocomotiveItem(Properties properties, Maker maker) {
            super(properties);
            this.maker = maker;
        }

        @Override
        public InteractionResult useOn(UseOnContext context) {
            BlockPos pos = context.getClickedPos();
            BlockState state = context.getLevel().getBlockState(pos);
            if (!(state.getBlock() instanceof BaseRailBlock)) return InteractionResult.FAIL;
            if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
            Locomotive engine = maker.onRail(level, pos, context.getRotation());
            ItemStack stack = context.getItemInHand();
            engine.setCustomName(stack.get(DataComponents.CUSTOM_NAME));
            level.addFreshEntity(engine);
            stack.consume(1, context.getPlayer());
            return InteractionResult.CONSUME;
        }
    }
}
