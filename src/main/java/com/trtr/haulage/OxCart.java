package com.trtr.haulage;

import java.util.ArrayDeque;
import java.util.UUID;

import com.trtr.mineworks.MineGearEvents;
import com.trtr.power.SourceBlockEntity;
import com.trtr.process.EngineRules;
import com.trtr.process.HaulageRules;
import com.trtr.process.Muscle;
import com.trtr.settler.Facilities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 牛车（docs/018 固体物流）：54 格，一头牛或马拉。车跟在牲口后面 {@link HaulageRules#SHAFT} 格，快慢看脚下的路
 * （{@link HaulageRules#cartSpeed}）。牵着牲口右键车套上；坐上车往前走就是赶车，朝看的方向去；拿拴绳右键解开。
 * 没人牵、没人赶、也没有车夫领着时牲口站着不动。车停着就是一只 54 格的箱子，漏斗能装能卸。
 */
public final class OxCart extends VehicleEntity implements ContainerEntity {
    public static final int SLOTS = 54;
    /** 牲口离车这么远就脱套。 */
    public static final double BREAK_AWAY = 12;
    /** 车辕着地时的俯角。 */
    private static final float SHAFTS_DOWN = 20;
    /** 比划算的重出这么多，走得只剩空车的四分之一，就告诉赶车的人。 */
    private static final double OVERLOADED = 1.5;
    private static final int TELL_TICKS = 100;
    private static final ResourceLocation PACE = HaulageModule.id("cart_pace");
    private static final EntityDataAccessor<Boolean> HITCHED = SynchedEntityData.defineId(OxCart.class, EntityDataSerializers.BOOLEAN);

    private NonNullList<ItemStack> items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    private final Load load = new Load(this);
    private ResourceKey<LootTable> lootTable;
    private long lootTableSeed;
    private UUID animalId;
    /** 走在牲口前面领路的车夫（居民），到 guideUntil 那一刻为止；不存档，他每走一步都会再说一次。 */
    private Mob guide;
    private int guideUntil;

    private int lerpSteps;
    private double lerpX;
    private double lerpY;
    private double lerpZ;
    private double lerpYaw;
    private double lerpPitch;
    /** 车轮转过的角度，弧度（只在客户端用）。 */
    public float wheelAngle;
    public float wheelAngleBefore;

    public OxCart(EntityType<? extends OxCart> type, Level level) {
        super(type, level);
    }

    // ---------------------------------------------------------------- 套车

    /** 套着的牲口；没套、或它所在的区块没加载时返回 null。 */
    public Mob animal() {
        return animalId != null && level() instanceof ServerLevel server && server.getEntity(animalId) instanceof Mob mob && mob.isAlive() ? mob : null;
    }

    public boolean hitched() {
        return entityData.get(HITCHED);
    }

    public static boolean canPull(Entity entity) {
        return MineGearEvents.draught(entity) && !((Mob) entity).isBaby() && (!(entity instanceof AbstractHorse horse) || horse.isTamed());
    }

    public void hitch(Mob mob) {
        unhitch();
        animalId = mob.getUUID();
        trail.clear();
        entityData.set(HITCHED, true);
    }

    public void unhitch() {
        Mob mob = animal();
        if (mob != null) setPace(mob, 0);
        animalId = null;
        entityData.set(HITCHED, false);
    }

    /** 车夫走在前头领着：此后两秒里牲口跟着他走。拴在桩上的先解下来。 */
    public void leadBy(Mob carter) {
        Mob animal = animal();
        if (animal == null) return;
        if (animal.isLeashed() && !(animal.getLeashHolder() instanceof Player)) animal.dropLeash(true, true);
        guide = carter;
        guideUntil = tickCount + 40;
    }

    /** 连牲口一起出现在 at，车头朝 yaw，牲口在车辕前头。 */
    public void arrive(Vec3 at, float yaw) {
        Mob animal = animal();
        teleportTo(at.x, at.y, at.z);
        setYRot(yaw);
        trail.clear();
        if (animal == null) return;
        if (animal.isLeashed()) animal.dropLeash(true, true);
        Vec3 front = inFront(at, yaw);
        animal.getNavigation().stop();
        animal.teleportTo(front.x, front.y, front.z);
        animal.setYRot(yaw);
    }

    /** 车在 at、朝 yaw 时牲口站的地方。 */
    public static Vec3 inFront(Vec3 at, float yaw) {
        return at.add(Vec3.directionFromRotation(0, yaw).scale(HaulageRules.SHAFT));
    }

    private static void setPace(Mob mob, double factor) {
        AttributeInstance speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) return;
        AttributeModifier current = speed.getModifier(PACE);
        if (current != null && Math.abs(current.amount() - factor) < 0.001) return;
        speed.removeModifier(PACE);
        if (factor != 0) speed.addTransientModifier(new AttributeModifier(PACE, factor, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
    }

    /** 玩家手里牵着的、附近能拉车的牲口。 */
    private Mob ledBy(Player player) {
        for (Mob mob : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(8), OxCart::canPull)) {
            if (mob.isLeashed() && mob.getLeashHolder() == player) return mob;
        }
        return null;
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        InteractionResult result = super.interact(player, hand);
        if (result != InteractionResult.PASS) return result;
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        if (player.isSecondaryUseActive()) return interactWithContainerVehicle(player);
        if (animal() == null) {
            Mob led = ledBy(player);
            if (led != null) {
                hitch(led);
                player.displayClientMessage(Component.translatable("message.trtr.haulage_hitched", led.getName()), true);
                return InteractionResult.CONSUME;
            }
        } else if (player.getItemInHand(hand).is(Items.LEAD)) {
            unhitch();
            player.displayClientMessage(Component.translatable("message.trtr.haulage_unhitched"), true);
            return InteractionResult.CONSUME;
        }
        if (animal() == null) player.displayClientMessage(Component.translatable("message.trtr.cart_no_animal"), true);
        return player.startRiding(this) ? InteractionResult.CONSUME : InteractionResult.PASS;
    }

    // ---------------------------------------------------------------- 行走

    @Override
    public void tick() {
        if (getHurtTime() > 0) setHurtTime(getHurtTime() - 1);
        if (getDamage() > 0) setDamage(getDamage() - 1);
        super.tick();
        if (level().isClientSide()) {
            double x = getX();
            double z = getZ();
            if (lerpSteps > 0) {
                lerpPositionAndRotationStep(lerpSteps, lerpX, lerpY, lerpZ, lerpYaw, lerpPitch);
                lerpSteps--;
            }
            Vec3 forward = Vec3.directionFromRotation(0, getYRot());
            wheelAngleBefore = wheelAngle;
            wheelAngle += (float) (((getX() - x) * forward.x + (getZ() - z) * forward.z) / HaulageRules.WHEEL_RADIUS);
            return;
        }
        Mob animal = animal();
        if (animalId != null && animal == null && tickCount % 20 == 0 && ownerGone()) unhitch();
        if (animal != null && animal.distanceTo(this) > BREAK_AWAY) {
            unhitch();
            animal = null;
        }
        Vec3 pull = Vec3.ZERO;
        if (animal != null) {
            double pace = pace(animal);
            drive(animal, pace);
            pull = follow(animal, pace);
        } else if (animalId == null) {
            setXRot(Mth.approachDegrees(getXRot(), SHAFTS_DOWN, 3));
        }
        double fall = isInWater() ? -0.02 : getDeltaMovement().y - getGravity();
        setDeltaMovement(pull.x, fall, pull.z);
        move(MoverType.SELF, getDeltaMovement());
        if (onGround()) setDeltaMovement(Vec3.ZERO);
    }

    /** 牲口所在的区块已加载却找不到它：死了，或被带走了。 */
    private boolean ownerGone() {
        return level() instanceof ServerLevel server && server.areEntitiesLoaded(chunkPosition().toLong()) && tickCount > 200;
    }

    /** 最近走过的路有多难走：滚动阻力占重量的几成，按走过的路程平均。车夫照它装车（{@link #best}）；0 是还没走过。 */
    private double going;
    /** 平均大约最近这么多米。 */
    private static final double REMEMBERED_METRES = 100;

    /** 走了 metres 米滚动阻力是 rolling 的路。隔着没加载的地走过去的也要说一声。 */
    public void rolled(double rolling, double metres) {
        going = going <= 0 ? rolling : rolling + (going - rolling) * Math.exp(-metres / REMEMBERED_METRES);
    }

    /** 套着的是哪种大牲口；没套着按牛算。 */
    public Muscle.Beast beast() {
        Muscle.Beast beast = animal() == null ? null : SourceBlockEntity.beast(animal());
        return beast == null ? Muscle.Beast.OX : beast;
    }

    /** 照最近走过的路，装多重一天运得最多，千克。 */
    public double best() {
        return HaulageRules.cartBest(going > 0 ? going : EngineRules.rolling(level() instanceof ServerLevel server ? Facilities.ground(server, blockPosition()) : com.trtr.process.RoadRules.Surface.NONE), beast());
    }

    /** 现在该走多快，格/秒：看车下的路面、牲口、载重。 */
    private double pace(Mob animal) {
        BlockPos below = getBlockPosBelowThatAffectsMyMovement();
        BlockState road = level().getBlockState(below);
        // a path or slab road is lower than a block: the entity's own cell is the road
        BlockState own = level().getBlockState(blockPosition());
        var surface = Facilities.surface(own).quality() > Facilities.surface(road).quality() ? Facilities.surface(own) : Facilities.surface(road);
        double rolling = EngineRules.rolling(surface), kg = load.kg(tickCount);
        rolled(rolling, Math.sqrt(getDeltaMovement().horizontalDistanceSqr()));
        double speed = HaulageRules.cartSpeed(rolling, beast(), kg), fair = HaulageRules.cartBest(rolling, beast());
        if (kg > OVERLOADED * fair && tickCount % TELL_TICKS == 0) {
            Player told = getFirstPassenger() instanceof Player driver ? driver : animal.getLeashHolder() instanceof Player leader ? leader : null;
            if (told != null) told.displayClientMessage(Component.translatable("message.trtr.cart_heavy", Math.round(kg), Math.round(fair)), true);
        }
        return isInWater() ? speed * 0.4 : speed;
    }

    /** 牲口的步子按车速调；车上有人就由他赶，没人牵也没人赶就站住。 */
    private void drive(Mob animal, double pace) {
        double base = animal.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
        boolean ridden = animal.getControllingPassenger() instanceof Player;
        if (base > 0) setPace(animal, HaulageRules.walkAttribute(pace, ridden) / base - 1);
        if (ridden) return;
        if (getFirstPassenger() instanceof Player driver) {
            if (animal.isLeashed()) animal.dropLeash(true, true);
            if (driver.zza > 0) {
                if (tickCount % 5 == 0) {
                    Vec3 ahead = animal.position().add(Vec3.directionFromRotation(0, driver.getYRot()).scale(6));
                    animal.getNavigation().moveTo(ahead.x, ahead.y, ahead.z, 1.0);
                }
            } else {
                animal.getNavigation().stop();
            }
        } else if (!animal.isLeashed() && guide != null && guide.isAlive() && tickCount < guideUntil) {
            if (animal.distanceTo(guide) <= HaulageRules.SHAFT) animal.getNavigation().stop();
            else if (tickCount % 5 == 0) animal.getNavigation().moveTo(guide, 1.0);
        } else if (!animal.isLeashed()) {
            standInTheShafts(animal);
        }
    }

    /** 没人牵也没人赶：牲口在车辕里朝前站着，不转身、不往车厢里走，头还能左右看。 */
    private void standInTheShafts(Mob animal) {
        animal.getNavigation().stop();
        Vec3 off = position().add(Vec3.directionFromRotation(0, getYRot()).scale(HaulageRules.SHAFT)).subtract(animal.position()).multiply(1, 0, 1);
        if (off.length() > 0.05) animal.move(MoverType.SELF, off.length() > 0.1 ? off.normalize().scale(0.1) : off);
        animal.setDeltaMovement(0, animal.getDeltaMovement().y, 0);
        animal.setYRot(Mth.approachDegrees(animal.getYRot(), getYRot(), 15));
        animal.setYBodyRot(animal.getYRot());
        animal.setYHeadRot(Mth.rotateIfNecessary(animal.getYHeadRot(), getYRot(), 40));
    }

    /** 牲口走过的地方，从旧到新；不存档。 */
    private final ArrayDeque<Vec3> trail = new ArrayDeque<>();
    private static final int TRAIL = 40;

    /** 这个车身停在 at（或高一级台阶）碰不碰墙。 */
    private boolean fits(Vec3 at) {
        AABB hull = getDimensions(getPose()).makeBoundingBox(at).deflate(0.01);
        return level().noCollision(this, hull) || level().noCollision(this, hull.move(0, 1, 0));
    }

    /** 牲口贴着墙走得过去，车比它宽：让开半格。 */
    private Vec3 room(Vec3 at) {
        if (fits(at)) return at;
        for (double off : new double[] {0.3, 0.6}) {
            for (int side = 0; side < 8; side++) {
                Vec3 beside = at.add(off * Math.signum(Math.round(Math.cos(side * Math.PI / 4))), 0, off * Math.signum(Math.round(Math.sin(side * Math.PI / 4))));
                if (fits(beside)) return beside;
            }
        }
        return at;
    }

    private boolean straight(Vec3 to) {
        int steps = (int) Math.ceil(position().distanceTo(to) / 0.4);
        for (int i = 1; i <= steps; i++) {
            if (!fits(position().lerp(to, i / (double) steps))) return false;
        }
        return true;
    }

    /** 车往哪儿走：走得直就直奔牲口；中间隔着墙角、门垛就循着它走过的路，不然车会卡在墙后头。 */
    private Vec3 aim(Mob animal) {
        Vec3 at = animal.position();
        if (trail.isEmpty() || trail.getLast().distanceToSqr(at) > 0.16) trail.addLast(room(at));
        if (trail.size() > TRAIL) trail.removeFirst();
        if (straight(at)) {
            trail.clear();
            return at;
        }
        while (trail.size() > 1 && trail.getFirst().subtract(position()).horizontalDistance() < 0.2) trail.removeFirst();
        for (var newest = trail.descendingIterator(); newest.hasNext();) {
            Vec3 point = newest.next();
            if (point.subtract(position()).horizontalDistance() < 0.2 || !straight(point)) continue;
            while (trail.getFirst() != point) trail.removeFirst();
            return point;
        }
        return trail.getFirst();
    }

    /** 车辕拉着车头朝向牲口，超出辕长的部分这一刻补上，但快不过该有的车速；牲口冲得太前就被车拽住。 */
    private Vec3 follow(Mob animal, double pace) {
        double excess = animal.position().subtract(position()).horizontalDistance() - HaulageRules.SHAFT;
        Vec3 gap = aim(animal).subtract(position());
        double distance = gap.horizontalDistance();
        if (distance < 0.1) return Vec3.ZERO;
        if (excess > 0.02) {
            setYRot(Mth.approachDegrees(getYRot(), (float) (Mth.atan2(gap.z, gap.x) * Mth.RAD_TO_DEG) - 90, 8));
        }
        setXRot(Mth.approachDegrees(getXRot(), (float) Mth.clamp(-Mth.atan2(gap.y, distance) * Mth.RAD_TO_DEG, -30, 30), 3));
        if (excess <= 0) return Vec3.ZERO;
        if (excess > 1) animal.setDeltaMovement(animal.getDeltaMovement().multiply(0.4, 1, 0.4));
        double step = Math.min(distance, Math.min(excess, pace / 20 * 1.25));
        return new Vec3(gap.x / distance * step, 0, gap.z / distance * step);
    }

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
    public void lerpTo(double x, double y, double z, float yaw, float pitch, int steps) {
        lerpX = x;
        lerpY = y;
        lerpZ = z;
        lerpYaw = yaw;
        lerpPitch = pitch;
        lerpSteps = steps + 1;
    }

    @Override
    public double lerpTargetX() {
        return lerpSteps > 0 ? lerpX : getX();
    }

    @Override
    public double lerpTargetY() {
        return lerpSteps > 0 ? lerpY : getY();
    }

    @Override
    public double lerpTargetZ() {
        return lerpSteps > 0 ? lerpZ : getZ();
    }

    @Override
    public float lerpTargetXRot() {
        return lerpSteps > 0 ? (float) lerpPitch : getXRot();
    }

    @Override
    public float lerpTargetYRot() {
        return lerpSteps > 0 ? (float) lerpYaw : getYRot();
    }

    @Override
    public boolean isPickable() {
        return !isRemoved();
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengers().size() < 2;
    }

    // ---------------------------------------------------------------- 货物与存档

    @Override
    protected Item getDropItem() {
        return HaulageModule.OX_CART_ITEM.get();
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
            unhitch();
            Containers.dropContents(level(), this, this);
        }
        super.remove(reason);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(HITCHED, false);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        addChestVehicleSaveData(tag, registryAccess());
        if (animalId != null) tag.putUUID("Animal", animalId);
        if (going > 0) tag.putDouble("Going", going);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        readChestVehicleSaveData(tag, registryAccess());
        animalId = tag.hasUUID("Animal") ? tag.getUUID("Animal") : null;
        entityData.set(HITCHED, animalId != null);
        going = tag.getDouble("Going");
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        unpackChestVehicleLootTable(player);
        return ChestMenu.sixRows(id, inventory, this);
    }

    @Override
    public int getContainerSize() {
        return SLOTS;
    }

    @Override
    public ItemStack getItem(int slot) {
        return getChestVehicleItem(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        return removeChestVehicleItem(slot, amount);
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return removeChestVehicleItemNoUpdate(slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        setChestVehicleItem(slot, stack);
    }

    @Override
    public void setChanged() {}

    @Override
    public boolean stillValid(Player player) {
        return isChestVehicleStillValid(player);
    }

    @Override
    public void clearContent() {
        clearChestVehicleContent();
    }

    @Override
    public ResourceKey<LootTable> getLootTable() {
        return lootTable;
    }

    @Override
    public void setLootTable(ResourceKey<LootTable> table) {
        lootTable = table;
    }

    @Override
    public long getLootTableSeed() {
        return lootTableSeed;
    }

    @Override
    public void setLootTableSeed(long seed) {
        lootTableSeed = seed;
    }

    @Override
    public NonNullList<ItemStack> getItemStacks() {
        return items;
    }

    @Override
    public void clearItemStacks() {
        items = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    }

    /** 牛车的物品：对着地面用，车头朝着玩家看的方向。 */
    public static final class CartItem extends Item {
        public CartItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResult useOn(net.minecraft.world.item.context.UseOnContext context) {
            if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
            OxCart cart = new OxCart(HaulageModule.OX_CART.get(), level);
            Vec3 at = context.getClickLocation();
            cart.moveTo(at.x, at.y, at.z, context.getRotation(), 0);
            if (!level.noCollision(cart, cart.getBoundingBox().deflate(0.05).move(0, 0.06, 0))) return InteractionResult.FAIL;
            ItemStack stack = context.getItemInHand();
            cart.setCustomName(stack.get(DataComponents.CUSTOM_NAME));
            level.addFreshEntity(cart);
            stack.consume(1, context.getPlayer());
            return InteractionResult.CONSUME;
        }
    }
}
