package com.trtr.engine;

import com.trtr.TRTRItems;
import com.trtr.life.LifeItems;
import com.trtr.life.SoilEvents;
import com.trtr.process.EngineRules;
import com.trtr.process.EngineRules.Model;
import com.trtr.settler.FarmerJob;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

/**
 * 拖拉机：柴油机，后面挂犁，前面挂收割机，一趟三格宽。犁开过去的地，斗里有种子就跟着播上；收割机割下来的都进斗。
 * 农具用按键放下、提起；放下犁时走得多快由功率除以犁的阻力得出。
 */
public final class Tractor extends MotorVehicle {
    public static final int SLOTS = 27;
    /** 农具离车中心，格。 */
    private static final double HITCH = 1.9;
    private static final EntityDataAccessor<ItemStack> IMPLEMENT = SynchedEntityData.defineId(Tractor.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Boolean> LOWERED = SynchedEntityData.defineId(Tractor.class, EntityDataSerializers.BOOLEAN);

    public Tractor(EntityType<? extends Tractor> type, Level level) {
        super(type, level, Model.TRACTOR, SLOTS);
    }

    public ItemStack implement() { return entityData.get(IMPLEMENT); }
    public boolean lowered() { return entityData.get(LOWERED); }

    /** 拖着放下的农具就是重活：满算（拖拉机的胎吃的就是牵引的热）。 */
    @Override
    protected double ladenFraction() {
        return lowered() && !implement().isEmpty() ? 1 : 0;
    }
    private boolean ploughing() { return lowered() && implement().is(EngineModule.TRACTOR_PLOUGH.get()); }
    private boolean reaping() { return lowered() && implement().is(EngineModule.REAPER.get()); }

    /** 放下或提起农具。 */
    public void lower(boolean down) {
        if (implement().isEmpty()) return;
        entityData.set(LOWERED, down);
        playSound(SoundEvents.PISTON_EXTEND, 0.5F, 0.5F);
        if (getFirstPassenger() instanceof Player driver) {
            driver.displayClientMessage(Component.translatable(down ? "message.trtr.tractor.lowered" : "message.trtr.tractor.raised", implement().getHoverName()), true);
        }
    }

    @Override
    protected boolean equip(Player player, ItemStack held) {
        if (!held.is(EngineModule.TRACTOR_PLOUGH.get()) && !held.is(EngineModule.REAPER.get())) return false;
        ItemStack old = implement().copy();
        entityData.set(IMPLEMENT, held.copyWithCount(1));
        entityData.set(LOWERED, false);
        held.consume(1, player);
        if (!old.isEmpty()) com.trtr.crafting.KnappingMenu.give(player, old);
        playSound(SoundEvents.CHAIN_PLACE, 0.8F, 0.8F);
        player.displayClientMessage(Component.translatable("message.trtr.tractor.hitched", implement().getHoverName()), true);
        return true;
    }

    @Override
    protected int tyreCount() {
        return 4;
    }

    @Override
    protected double tonnes() {
        return EngineRules.TRACTOR_TONNES + cargoStacks() * 0.02;
    }

    /** 带抓地齿的铁轮：地里走得动，上了硬路颠得厉害。 */
    @Override
    protected Tyres.Tyre bareWheels() {
        return new Tyres.Tyre(2.5, 1, Double.POSITIVE_INFINITY);
    }

    @Override
    protected double grip() {
        return EngineRules.TRACTOR_GRIP;
    }

    @Override
    protected double topGear() {
        return reaping() || ploughing() ? 2.2 : 6;
    }

    @Override
    protected double drag() {
        return ploughing() ? EngineRules.PLOUGH_NEWTONS : reaping() ? EngineRules.REAPER_NEWTONS : 0;
    }

    @Override
    protected boolean proves() {
        return ploughing() || reaping();
    }

    // ---------------------------------------------------------------- 地里的活

    @Override
    protected void worked(ServerLevel level) {
        if (!lowered() || speed() <= 0 || !motor.running()) return;
        boolean plough = ploughing();
        Vec3 ahead = Vec3.directionFromRotation(0, getYRot());
        Vec3 aside = new Vec3(-ahead.z, 0, ahead.x);
        Vec3 middle = position().add(ahead.scale(plough ? -HITCH : HITCH));
        for (int side = -1; side <= 1; side++) {
            Vec3 at = middle.add(aside.scale(side));
            // farmland is a sixteenth lower than a block: a little below the wheels is the soil itself
            BlockPos soil = BlockPos.containing(at.x, getY() - 0.2, at.z);
            if (level.getBlockState(soil.above()).isSolidRender(level, soil.above())) soil = soil.above();
            else if (level.getBlockState(soil).isAir()) soil = soil.below();
            if (getFirstPassenger() instanceof Player driver && !level.mayInteract(driver, soil)) continue;
            if (plough) plough(level, soil);
            else reap(level, soil.above());
        }
    }

    private void plough(ServerLevel level, BlockPos soil) {
        BlockPos above = soil.above();
        if (LifeItems.PloughItem.tillable(level, soil)) {
            if (!level.getBlockState(above).isAir()) level.destroyBlock(above, true, this);
            level.setBlock(soil, Blocks.FARMLAND.defaultBlockState(), Block.UPDATE_ALL);
            level.playSound(null, soil, SoundEvents.HOE_TILL, SoundSource.BLOCKS, 0.6F, 0.7F);
        }
        if (!level.getBlockState(soil).is(Blocks.FARMLAND) || !level.getBlockState(above).isAir()) return;
        for (int slot = 0; slot < SLOTS; slot++) {
            ItemStack seed = getItem(slot);
            if (!FarmerJob.SEED.test(seed)) continue;
            BlockSnapshot before = BlockSnapshot.create(level.dimension(), level, above);
            level.setBlock(above, ((BlockItem) seed.getItem()).getBlock().defaultBlockState(), Block.UPDATE_ALL);
            if (EventHooks.onBlockPlace(this, before, Direction.UP)) before.restore();
            else seed.shrink(1);
            return;
        }
    }

    private void reap(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof CropBlock crop) || !crop.isMaxAge(state)) return;
        List<ItemStack> cut = new ArrayList<>(SoilEvents.settleHarvest(level, pos, state, Block.getDrops(state, level, pos, null, this, ItemStack.EMPTY)));
        if (state.is(Blocks.WHEAT)) cut.add(new ItemStack(TRTRItems.PLANT_FIBER.get(), 2)); // the straw, as the farmer gets it
        InvWrapper bin = new InvWrapper(this);
        for (ItemStack stack : cut) {
            ItemStack left = ItemHandlerHelper.insertItemStacked(bin, stack, false);
            if (!left.isEmpty()) Block.popResource(level, pos, left);
        }
        level.destroyBlock(pos, false, this);
    }

    // ---------------------------------------------------------------- 掉落与存档

    @Override
    protected Item getDropItem() {
        return EngineModule.TRACTOR_ITEM.get();
    }

    @Override
    protected AbstractContainerMenu menu(int id, Inventory inventory) {
        return ChestMenu.threeRows(id, inventory, this);
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide() && reason.shouldDestroy()) Containers.dropItemStack(level(), getX(), getY(), getZ(), implement().copy());
        super.remove(reason);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(IMPLEMENT, ItemStack.EMPTY);
        builder.define(LOWERED, false);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (!implement().isEmpty()) tag.put("Implement", implement().save(registryAccess()));
        tag.putBoolean("Lowered", lowered());
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(IMPLEMENT, ItemStack.parseOptional(registryAccess(), tag.getCompound("Implement")));
        entityData.set(LOWERED, tag.getBoolean("Lowered"));
    }
}
