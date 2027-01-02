package com.trtr.handwork;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.trtr.block.Looks;
import com.trtr.crafting.KnappingMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 一处手工活的工位（docs/056）：石面上的矿、水里的筛子、刮皮桩。记着还没做的料、做好的料和手上这一件做到第几份，
 * 谁都能接着做。每一下的工夫和最后的产物、磨损都由 {@link HandWork} 算，和双手做的一样。
 */
public final class HandworkBlockEntity extends BlockEntity {
    /** 点一下工位会做什么。 */
    public enum Act { PUT, WORK, TAKE, TAKE_BACK, LIFT }

    private static final int ALL = (1 << HandWork.PARTS) - 1;
    /** 按住右键时客户端每 4 刻点一次；隔得比这还近的算没松手，留两刻给网络的早晚。 */
    private static final int HOLD_TICKS = 6;
    private static final int STROKE_EVENT = 1;

    private final List<ItemStack> raw = new ArrayList<>();
    private final List<ItemStack> done = new ArrayList<>();
    /** 第一件料上已经做掉的份，一位一份。 */
    private int worked;
    /** 搁在水里的那只筛子；别的工位是空的。 */
    private ItemStack sieve = ItemStack.EMPTY;

    private UUID lastPlayer;
    private Act lastAct;
    private long lastClick;
    /** 客户端：最近一下是什么时候，筛子照它晃。 */
    private long strokeAt = Long.MIN_VALUE / 2;

    public HandworkBlockEntity(BlockPos pos, BlockState state) {
        super(HandworkModule.ENTITY.get(), pos, state);
    }

    public HandWork work() {
        return ((HandworkBlock) getBlockState().getBlock()).work();
    }

    public List<ItemStack> raw() {
        return raw;
    }

    public List<ItemStack> done() {
        return done;
    }

    public int worked() {
        return worked;
    }

    public ItemStack sieve() {
        return sieve;
    }

    public long strokeAt() {
        return strokeAt;
    }

    /** 玩家用这只手点下去会做什么；没什么可做返回 null。轮廓和真正动手都问它。 */
    @Nullable
    public Act act(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        HandWork work = work();
        if (work.takes(held)) return Act.PUT;
        if (canWork(player, hand)) return Act.WORK;
        if (hand == InteractionHand.OFF_HAND) return null;
        if (held.isEmpty() && (work.takes(player.getOffhandItem()) || canWork(player, InteractionHand.OFF_HAND))) return null; // the off hand's turn
        if (!done.isEmpty()) return Act.TAKE;
        if (!held.isEmpty()) return null;
        if (!raw.isEmpty()) return Act.TAKE_BACK;
        return work == HandWork.WASH ? Act.LIFT : null;
    }

    /** 筛子搁在水里，空着手摇；潜行就不摇，把东西收回来。别的活要拿着工具。 */
    private boolean canWork(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (raw.isEmpty()) return false;
        return work() == HandWork.WASH ? hand == InteractionHand.MAIN_HAND && held.isEmpty() && !player.isSecondaryUseActive()
                : work().isTool(held);
    }

    /** 点了一下。at：点在方块内的哪里。返回这一下归不归工位管。 */
    public boolean use(Player player, InteractionHand hand, Vec3 at) {
        Act act = act(player, hand);
        if (act == null || level == null) return false;
        if (level.isClientSide()) return true;
        boolean emptyHand = player.getItemInHand(hand).isEmpty();
        if (holding(player, act) && (act == Act.TAKE || act == Act.TAKE_BACK || act == Act.LIFT || act == Act.WORK && emptyHand)) return true;
        lastAct = act;
        switch (act) {
            case PUT -> put(player, player.getItemInHand(hand));
            case WORK -> stroke(player, hand, at);
            case TAKE -> give(player, done);
            case TAKE_BACK -> {
                worked = 0;
                give(player, raw);
            }
            case LIFT -> {
                KnappingMenu.give(player, sieve);
                sieve = ItemStack.EMPTY;
                clear();
            }
        }
        return true;
    }

    /** 右键按着没松，手空了、料做完了，不顺势换成做另一件事：要松手再点，免得刚放下就收回来。 */
    private boolean holding(Player player, Act act) {
        long now = level.getGameTime();
        boolean held = player.getUUID().equals(lastPlayer) && now - lastClick <= HOLD_TICKS && act != lastAct;
        lastPlayer = player.getUUID();
        lastClick = now;
        return held;
    }

    /** 手里的料整叠放上来。创造模式手里的不会少，一次只放一件。 */
    void put(Player player, ItemStack held) {
        merge(raw, held.consumeAndReturn(player.hasInfiniteMaterials() ? 1 : held.getCount(), player));
        lastPlayer = player.getUUID();
        lastClick = level.getGameTime();
        lastAct = Act.PUT;
        SoundEvent sound = switch (work()) {
            case CRUSH -> SoundEvents.STONE_PLACE;
            case WASH -> SoundEvents.GRAVEL_PLACE;
            case SCRAPE -> SoundEvents.ARMOR_EQUIP_LEATHER.value();
            case CHOP -> SoundEvents.WOOD_PLACE;
        };
        level.playSound(null, worldPosition, sound, SoundSource.BLOCKS, 0.7F, 1.0F);
        setChanged();
    }

    void rest(Player player, ItemStack held) {
        sieve = held.consumeAndReturn(1, player);
        lastPlayer = player.getUUID();
        lastClick = level.getGameTime();
        lastAct = Act.PUT;
        setChanged();
    }

    /** 做一下。 */
    void stroke(Player player, InteractionHand hand, Vec3 at) {
        HandWork work = work();
        if (work == HandWork.WASH && level.getFluidState(worldPosition).isEmpty()) {
            player.displayClientMessage(Component.translatable("message.trtr.sieve_needs_water"), true);
            return;
        }
        ItemStack tool = work == HandWork.WASH ? sieve : player.getItemInHand(hand);
        Item item = tool.getItem();
        if (raw.isEmpty() || player.getCooldowns().isOnCooldown(item)) return;
        int before = Integer.bitCount(worked);
        for (int parts = HandWork.reach(item); parts > 0 && worked != ALL; parts--) {
            worked |= 1 << ((HandworkBlock) getBlockState().getBlock()).nextPart(getBlockState(), worked, at);
        }
        player.getCooldowns().addCooldown(item, HandWork.ticks(item, before, Integer.bitCount(worked)));
        show(raw.getFirst());
        if (worked == ALL) {
            worked = 0;
            ItemStack piece = raw.getFirst().split(1);
            if (raw.getFirst().isEmpty()) raw.removeFirst();
            ItemStack left = work.leavings(piece);
            ItemStack made = work.finish(piece, tool, player, broken -> player.onEquippedItemBroken(broken, LivingEntity.getSlotForHand(hand)));
            if (!made.isEmpty()) merge(done, made);
            if (!left.isEmpty()) merge(done, left);
            if (work == HandWork.WASH && sieve.isEmpty()) { // worn through: what was in it falls out
                clear();
                return;
            }
        }
        setChanged();
    }

    private void show(ItemStack material) {
        ServerLevel server = (ServerLevel) level;
        level.blockEvent(worldPosition, getBlockState().getBlock(), STROKE_EVENT, 0);
        double x = worldPosition.getX() + 0.5, y = worldPosition.getY(), z = worldPosition.getZ() + 0.5;
        ParticleOptions bits = new ItemParticleOption(ParticleTypes.ITEM, material.copyWithCount(1));
        switch (work()) {
            case CRUSH -> {
                server.sendParticles(bits, x, y + 0.2, z, 6, 0.1, 0.05, 0.1, 0.06);
                level.playSound(null, worldPosition, SoundEvents.STONE_HIT, SoundSource.BLOCKS, 0.8F, 0.9F + 0.1F * level.random.nextFloat());
            }
            case WASH -> {
                server.sendParticles(bits, x, y + 0.6, z, 5, 0.25, 0.02, 0.25, 0.01); // the grit sinks away below
                server.sendParticles(ParticleTypes.SPLASH, x, y + 0.95, z, 8, 0.3, 0.05, 0.3, 0.05);
                level.playSound(null, worldPosition, SoundEvents.PLAYER_SPLASH, SoundSource.BLOCKS, 0.15F, 1.4F + 0.2F * level.random.nextFloat());
            }
            case SCRAPE -> {
                server.sendParticles(bits, x, y + 0.7, z, 4, 0.2, 0.1, 0.2, 0.03);
                level.playSound(null, worldPosition, SoundEvents.BRUSH_GENERIC, SoundSource.BLOCKS, 0.6F, 0.9F + 0.2F * level.random.nextFloat());
            }
            case CHOP -> {
                server.sendParticles(bits, x, y + 0.75, z, 6, 0.18, 0.1, 0.18, 0.06);
                level.playSound(null, worldPosition, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.85F, 0.85F + 0.15F * level.random.nextFloat());
            }
        }
    }

    private static void merge(List<ItemStack> heap, ItemStack added) {
        for (ItemStack there : heap) {
            if (added.isEmpty()) return;
            if (!ItemStack.isSameItemSameComponents(there, added)) continue;
            int moved = Math.min(added.getCount(), there.getMaxStackSize() - there.getCount());
            there.grow(moved);
            added.shrink(moved);
        }
        if (!added.isEmpty()) heap.add(added);
    }

    private void give(Player player, List<ItemStack> heap) {
        List<ItemStack> taken = List.copyOf(heap);
        heap.clear();
        taken.forEach(stack -> KnappingMenu.give(player, stack));
        level.playSound(null, worldPosition, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.3F, 1.2F);
        if (work() == HandWork.CRUSH && raw.isEmpty() && done.isEmpty()) clear();
        else setChanged();
    }

    /** 这一格收掉，水留下；还有东西就掉出来（见 {@link HandworkBlock#onRemove}）。 */
    private void clear() {
        level.setBlock(worldPosition, level.getFluidState(worldPosition).createLegacyBlock(), Block.UPDATE_ALL);
    }

    /** 方块没了：料、成品、筛子原样交出来。 */
    List<ItemStack> empty() {
        List<ItemStack> all = new ArrayList<>(raw);
        all.addAll(done);
        if (!sieve.isEmpty()) all.add(sieve);
        raw.clear();
        done.clear();
        sieve = ItemStack.EMPTY;
        return all;
    }

    @Override
    public boolean triggerEvent(int id, int value) {
        if (id != STROKE_EVENT) return super.triggerEvent(id, value);
        if (level != null) strokeAt = level.getGameTime();
        return true;
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (level == null || level.isClientSide() || isRemoved()) return;
        Looks.refresh(this);
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    private static ListTag save(List<ItemStack> heap, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (ItemStack stack : heap) list.add(stack.save(registries));
        return list;
    }

    private static void load(CompoundTag tag, String name, List<ItemStack> heap, HolderLookup.Provider registries) {
        heap.clear();
        for (Tag entry : tag.getList(name, Tag.TAG_COMPOUND)) {
            ItemStack stack = ItemStack.parseOptional(registries, (CompoundTag) entry);
            if (!stack.isEmpty()) heap.add(stack);
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("raw", save(raw, registries));
        tag.put("done", save(done, registries));
        tag.putInt("worked", worked);
        if (!sieve.isEmpty()) tag.put("sieve", sieve.save(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        load(tag, "raw", raw, registries);
        load(tag, "done", done, registries);
        worked = raw.isEmpty() ? 0 : tag.getInt("worked") & ALL;
        sieve = ItemStack.parseOptional(registries, tag.getCompound("sieve"));
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
