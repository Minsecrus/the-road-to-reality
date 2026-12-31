package com.trtr.barge;

import com.trtr.mineworks.MineGearEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HasCustomInventoryScreen;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 驳船。浮力、被水流推着走、拴绳都是原版船的；不同在于没有桨，船上的人划不动它：
 * 拿拴绳拖（人、牛、马，或拴在栅栏、系船柱上停泊），或者顺着流水漂。上了岸就拖不动。
 * 前后两个舱，各 54 格。
 */
public class BargeEntity extends Boat implements HasCustomInventoryScreen {
    public static final int HOLD_SLOTS = 54;
    /** 拖着走的速度（格/刻）：空船、满船。玩家步行是 0.216，满船也跟得上。 */
    private static final double EMPTY_SPEED = com.trtr.process.RoadRules.BARGE_EMPTY;
    private static final double LADEN_SPEED = com.trtr.process.RoadRules.BARGE_LADEN;
    /** 水里每刻剩下的速度（Boat.floatBoat）：匀速时每刻要补上速度的九分之一。 */
    private static final double WATER_DRAG = 0.9;
    /** 纤绳比牵牲口的绳长：拉开这么远才脱。 */
    private static final double LINE_BREAKS = 16;
    private static final float TURN = 4;

    private static final EntityDataAccessor<Boolean> LADEN = SynchedEntityData.defineId(BargeEntity.class, EntityDataSerializers.BOOLEAN);

    private final SimpleContainer cargo = new SimpleContainer(2 * HOLD_SLOTS) {
        @Override
        public boolean stillValid(Player player) {
            return !isRemoved() && player.canInteractWithEntity(getBoundingBox(), 4.0);
        }
    };

    public BargeEntity(EntityType<? extends BargeEntity> type, Level level) {
        super(type, level);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(LADEN, false);
    }

    public SimpleContainer cargo() {
        return cargo;
    }

    /** 甲板上看得见货；客户端也知道。 */
    public boolean laden() {
        return entityData.get(LADEN);
    }

    // ---------------------------------------------------------------- moving

    /** 没有人在划：始终由服务端推着走，原版的桨也就收着。 */
    @Override
    public LivingEntity getControllingPassenger() {
        return null;
    }

    @Override
    public void tick() {
        Vec3 before = position();
        super.tick();
        if (level().isClientSide()) return;
        Vec3 way = position().subtract(before);
        if (way.horizontalDistanceSqr() > 0.0004) {
            float course = (float) (Mth.atan2(way.z, way.x) * Mth.RAD_TO_DEG) - 90;
            float off = Mth.wrapDegrees(course - getYRot());
            if (!isLeashed() && Math.abs(off) > 90) off = Mth.wrapDegrees(off + 180); // both ends are alike: adrift, either may lead
            setYRot(getYRot() + Mth.clamp(off, -TURN, TURN));
        }
        if (tickCount % 20 == 0) entityData.set(LADEN, !cargo.isEmpty());
    }

    private double towSpeed() {
        int used = 0;
        for (ItemStack stack : cargo.getItems()) {
            if (!stack.isEmpty()) used++;
        }
        return Mth.lerp(used / (double) cargo.getContainerSize(), EMPTY_SPEED, LADEN_SPEED);
    }

    @Override
    public void elasticRangeLeashBehaviour(Entity holder, float distance) {
        if (!isInWater()) return;
        Vec3 pull = holder.position().subtract(position()).multiply(1, 0, 1).normalize();
        setDeltaMovement(getDeltaMovement().add(pull.scale(towSpeed() * (1 - WATER_DRAG) / WATER_DRAG)));
    }

    @Override
    public void leashTooFarBehaviour() {
        Entity holder = getLeashHolder();
        if (holder == null || distanceTo(holder) > LINE_BREAKS) super.leashTooFarBehaviour();
        else elasticRangeLeashBehaviour(holder, distanceTo(holder));
    }

    // ---------------------------------------------------------------- people and cargo

    /** 岸边的牲口碰着船不会自己跳上来（原版的船会）。 */
    @Override
    public boolean hasEnoughSpaceFor(Entity entity) {
        return false;
    }

    /** 人坐在甲板上，第一个在船尾。 */
    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
        double along = getPassengers().indexOf(passenger) > 0 ? 1.35 : -1.35;
        return new Vec3(0, 0.58, along).yRot(-getYRot() * Mth.DEG_TO_RAD);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (held.is(Items.LEAD) && getLeashHolder() != player) {
            if (level().isClientSide()) return InteractionResult.SUCCESS;
            if (isLeashed()) {
                dropLeash(true, true);
                return InteractionResult.CONSUME;
            }
            for (Mob animal : level().getEntitiesOfClass(Mob.class, getBoundingBox().inflate(8), MineGearEvents::draught)) {
                if (animal.getLeashHolder() != player) continue;
                setLeashedTo(animal, true);
                held.consume(1, player);
                player.displayClientMessage(Component.translatable("message.trtr.barge_hitched", animal.getName()), true);
                return InteractionResult.CONSUME;
            }
        }
        if (player.isSecondaryUseActive() && getLeashHolder() != player && !held.is(Items.LEAD)) {
            openCustomInventoryScreen(player);
            return InteractionResult.sidedSuccess(level().isClientSide());
        }
        return super.interact(player, hand);
    }

    /** 离哪头近就开哪头的舱；坐在船上时看着哪头开哪头。 */
    @Override
    public void openCustomInventoryScreen(Player player) {
        if (level().isClientSide()) return;
        Vec3 toward = player.getVehicle() == this ? player.getLookAngle() : player.position().subtract(position());
        boolean fore = toward.dot(Vec3.directionFromRotation(0, getYRot())) >= 0;
        player.openMenu(new SimpleMenuProvider((id, inventory, viewer) -> ChestMenu.sixRows(id, inventory, new Hold(cargo, fore ? 0 : HOLD_SLOTS)),
                Component.translatable(fore ? "container.trtr.barge_fore" : "container.trtr.barge_aft")));
    }

    /** 一个舱：整船货物里的 54 格。 */
    private record Hold(SimpleContainer cargo, int first) implements Container {
        @Override
        public int getContainerSize() {
            return HOLD_SLOTS;
        }

        @Override
        public boolean isEmpty() {
            for (int slot = 0; slot < HOLD_SLOTS; slot++) {
                if (!getItem(slot).isEmpty()) return false;
            }
            return true;
        }

        @Override
        public ItemStack getItem(int slot) {
            return cargo.getItem(first + slot);
        }

        @Override
        public ItemStack removeItem(int slot, int amount) {
            return cargo.removeItem(first + slot, amount);
        }

        @Override
        public ItemStack removeItemNoUpdate(int slot) {
            return cargo.removeItemNoUpdate(first + slot);
        }

        @Override
        public void setItem(int slot, ItemStack stack) {
            cargo.setItem(first + slot, stack);
        }

        @Override
        public void setChanged() {
            cargo.setChanged();
        }

        @Override
        public boolean stillValid(Player player) {
            return cargo.stillValid(player);
        }

        @Override
        public void clearContent() {
            for (int slot = 0; slot < HOLD_SLOTS; slot++) setItem(slot, ItemStack.EMPTY);
        }
    }

    // ---------------------------------------------------------------- breaking up, saving

    @Override
    public Item getDropItem() {
        return BargeModule.BARGE_ITEM.get();
    }

    @Override
    protected Component getTypeName() {
        return getType().getDescription();
    }

    @Override
    public void remove(Entity.RemovalReason reason) {
        if (!level().isClientSide() && reason.shouldDestroy()) Containers.dropContents(level(), this, cargo);
        super.remove(reason);
    }

    /** 从堰上落下来接着漂，不像原版的船那样摔成木板。 */
    @Override
    protected void checkFallDamage(double y, boolean onGround, BlockState state, BlockPos pos) {
        resetFallDistance();
        super.checkFallDamage(y, onGround, state, pos);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        ContainerHelper.saveAllItems(tag, cargo.getItems(), registryAccess());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        cargo.clearContent();
        ContainerHelper.loadAllItems(tag, cargo.getItems(), registryAccess());
        entityData.set(LADEN, !cargo.isEmpty());
    }
}
