package com.trtr.ropeway;

import com.trtr.network.TorqueCurve;
import com.trtr.power.MachineBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.Ropeway;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * 索道塔架。两座塔架用钢丝绳连成一对，先系绳的那座是主塔（{@link #home}）：吊斗的位置和货都记在它身上，
 * 所以吊斗不是实体，哪一头的区块卸载了它就停在半路，货不会丢。轴接在哪一头都行，两头都接就快一倍。
 *
 * <p>两头的站各有一只进料仓、一只出料仓（漏斗从任意一面进出）。吊斗到站先把货卸进出料仓，卸空了再装进料仓里的东西，
 * 装满或等够 {@link Ropeway#DWELL_SECONDS} 秒就走；自己这头没货而那头有货时空着过去取。
 */
public class RopewayTowerBlockEntity extends MechanicalBlockEntity {
    private static final double GRIP = 1.5; // the bucket stops this far short of a tower

    private BlockPos partner;
    private boolean home;
    private final ItemStackHandler inbound = store();
    private final ItemStackHandler outbound = store();
    // the bucket; only the home tower's counts
    private final ItemStackHandler bucket = store();
    private double travelled;
    private int heading; // 1 away from the home tower, -1 back to it, 0 at a station
    private boolean unloaded = true;
    private int waited;
    private BlockPos obstacle;
    // what the client draws the movement from
    private double speed;
    private double reported;
    private long received;

    private final IItemHandler port = new IItemHandler() {
        @Override
        public int getSlots() {
            return 2 * Ropeway.BUCKET_SLOTS;
        }

        @Override
        public ItemStack getStackInSlot(int slot) {
            return slot < Ropeway.BUCKET_SLOTS ? inbound.getStackInSlot(slot) : outbound.getStackInSlot(slot - Ropeway.BUCKET_SLOTS);
        }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return slot < Ropeway.BUCKET_SLOTS ? inbound.insertItem(slot, stack, simulate) : stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return slot < Ropeway.BUCKET_SLOTS ? ItemStack.EMPTY : outbound.extractItem(slot - Ropeway.BUCKET_SLOTS, amount, simulate);
        }

        @Override
        public int getSlotLimit(int slot) {
            return 64;
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return slot < Ropeway.BUCKET_SLOTS;
        }
    };

    public RopewayTowerBlockEntity(BlockPos pos, BlockState state) {
        super(RopewayModule.TOWER_ENTITY.get(), pos, state);
    }

    private ItemStackHandler store() {
        return new ItemStackHandler(Ropeway.BUCKET_SLOTS) {
            @Override
            protected void onContentsChanged(int slot) {
                setChanged();
            }
        };
    }

    /** 0～8 格只进（进料仓），9～17 格只出（出料仓）。 */
    public IItemHandler port() {
        return port;
    }

    public BlockPos partner() {
        return partner;
    }

    public boolean isHome() {
        return home;
    }

    /** 吊斗离主塔多少格；给测试和渲染用。 */
    public double travelled() {
        return travelled;
    }

    @Override
    public boolean connects(Direction side, MechanicalBlockEntity other) {
        return super.connects(side, other) && !other.isReciprocating();
    }

    // ---------------------------------------------------------------- the rope

    public static Vec3 grip(BlockPos tower) {
        return new Vec3(tower.getX() + 0.5, tower.getY() + 0.8, tower.getZ() + 0.5);
    }

    /** 缆绳上离 from 那头 part（0～1）处的点。 */
    public static Vec3 ropePoint(BlockPos from, BlockPos to, double part) {
        Vec3 a = grip(from);
        Vec3 b = grip(to);
        return a.lerp(b, part).subtract(0, Ropeway.sag(a.distanceTo(b), part), 0);
    }

    public double span() {
        return partner == null ? 0 : grip(worldPosition).distanceTo(grip(partner));
    }

    /** 吊斗停在两头各离塔架一格半的地方，走的是中间这一段。 */
    public double run() {
        return Math.max(1, span() - 2 * GRIP);
    }

    /** 吊斗走了 distance 格时，在缆绳上的位置占全长的比例。 */
    public double part(double distance) {
        return (GRIP + distance) / Math.max(1, span());
    }

    /** 挡着缆绳或吊斗的第一格；路上没有东西返回 null。 */
    private static BlockPos blocked(Level level, BlockPos from, BlockPos to) {
        double span = grip(from).distanceTo(grip(to));
        for (double at = 2; at <= span - 2; at += 0.5) {
            BlockPos cell = BlockPos.containing(ropePoint(from, to, at / span));
            for (BlockPos pos : new BlockPos[] {cell, cell.below()}) {
                if (level.isLoaded(pos) && !pos.equals(from) && !pos.equals(to)
                        && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) return pos;
            }
        }
        return null;
    }

    private RopewayTowerBlockEntity partnerTower() {
        if (partner == null || level == null || !level.isLoaded(partner)) return null;
        return level.getBlockEntity(partner) instanceof RopewayTowerBlockEntity other && worldPosition.equals(other.partner) ? other : null;
    }

    private RopewayTowerBlockEntity homeTower() {
        return home ? this : partnerTower();
    }

    /** 从这座塔架放绳到 there。架成返回 null，否则返回原因。 */
    public Component link(BlockPos there) {
        if (!level.isLoaded(there) || !(level.getBlockEntity(there) instanceof RopewayTowerBlockEntity first) || first == this) {
            return Component.translatable("message.trtr.cableway_end_gone");
        }
        if (partner != null || first.partner != null) return Component.translatable("message.trtr.cableway_taken");
        double span = grip(worldPosition).distanceTo(grip(there));
        if (span < Ropeway.MIN_SPAN || span > Ropeway.MAX_SPAN) {
            return Component.translatable("message.trtr.cableway_span", (int) span, Ropeway.MIN_SPAN, Ropeway.MAX_SPAN);
        }
        BlockPos obstacle = blocked(level, there, worldPosition);
        if (obstacle != null) return blockedAt(obstacle);
        first.tie(worldPosition, true);
        tie(there, false);
        return null;
    }

    private void tie(BlockPos other, boolean asHome) {
        partner = other;
        home = asHome;
        travelled = 0;
        heading = 0;
        waited = 0;
        unloaded = true;
        speed = 0;
        BlockPos gap = other.subtract(worldPosition);
        level.setBlock(worldPosition, getBlockState().setValue(MachineBlock.FACING,
                Direction.getNearest(gap.getX(), 0, gap.getZ())), Block.UPDATE_ALL);
        sync();
    }

    /** 另一头没了：收起吊斗，里面的货放进出料仓，放不下的掉在地上。 */
    private void untie() {
        partner = null;
        heading = 0;
        speed = 0;
        for (int slot = 0; slot < bucket.getSlots(); slot++) {
            drop(ItemHandlerHelper.insertItemStacked(outbound, take(bucket, slot), false));
        }
        home = false;
        sync();
    }

    private static ItemStack take(ItemStackHandler from, int slot) {
        ItemStack stack = from.getStackInSlot(slot);
        from.setStackInSlot(slot, ItemStack.EMPTY);
        return stack;
    }

    // ---------------------------------------------------------------- running

    /** 绳轮慢慢转。 */
    @Override
    public double ratedSpeed() {
        return com.trtr.process.Shafting.MILL;
    }

    @Override
    public double demandWatts() {
        RopewayTowerBlockEntity owner = homeTower();
        return owner == null || owner.partnerTower() == null || owner.heading == 0 ? 0 : Math.max(0, owner.watts());
    }

    /** 满斗往坡下走，货自己往下坠，带着绳轮转。 */
    @Override
    public TorqueCurve drive() {
        RopewayTowerBlockEntity owner = homeTower();
        double given = owner == null || owner.partnerTower() == null || owner.heading == 0 ? 0 : -owner.watts();
        return given > 0 ? TorqueCurve.lowered(given / ratedSpeed(), ratedSpeed()) : null;
    }

    private double watts() {
        boolean outward = heading > 0 || heading == 0 && travelled <= 0;
        int rise = outward ? partner.getY() - worldPosition.getY() : worldPosition.getY() - partner.getY();
        return Ropeway.watts(span(), rise, kg(bucket));
    }

    @Override
    protected boolean showsRunning(double ratio) {
        RopewayTowerBlockEntity owner = homeTower();
        return owner != null && owner.speed != 0;
    }

    @Override
    protected void work(double ratio) {
        if (partner == null) return;
        RopewayTowerBlockEntity other = partnerTower();
        if (other == null) {
            if (level.isLoaded(partner)) untie();
            else if (home) report(); // the far end is not loaded: the bucket hangs where it is
            return;
        }
        RopewayTowerBlockEntity owner = home ? this : other;
        if (owner.heading != 0) owner.advance(ratio);
        if (home) {
            if (heading == 0) atStation(travelled <= 0 ? this : other, travelled <= 0 ? other : this);
            report();
        }
    }

    private void advance(double ratio) {
        if (ratio <= 0) return;
        travelled = Math.clamp(travelled + heading * Ropeway.SPEED * ratio, 0, run());
        if (travelled <= 0 || travelled >= run()) {
            heading = 0;
            waited = 0;
            unloaded = false;
            level.playSound(null, travelled <= 0 ? worldPosition : partner, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.8F, 0.6F);
        }
        setChanged();
    }

    /** 一秒的装卸：先卸空，再装，然后看走不走。 */
    private void atStation(RopewayTowerBlockEntity here, RopewayTowerBlockEntity there) {
        if (!unloaded) {
            for (int slot = 0; slot < bucket.getSlots(); slot++) {
                bucket.setStackInSlot(slot, ItemHandlerHelper.insertItemStacked(here.outbound, take(bucket, slot), false));
            }
            unloaded = isEmpty(bucket);
            if (!unloaded) return;
        }
        for (int slot = 0; slot < here.inbound.getSlots(); slot++) {
            here.inbound.setStackInSlot(slot, ItemHandlerHelper.insertItemStacked(bucket, take(here.inbound, slot), false));
        }
        waited++;
        boolean empty = isEmpty(bucket);
        boolean go = empty ? !isEmpty(there.inbound) && waited >= Ropeway.EMPTY_DWELL_SECONDS
                : !isEmpty(here.inbound) || isFull(bucket) || waited >= Ropeway.DWELL_SECONDS;
        if (!go) {
            if (empty) waited = Math.min(waited, Ropeway.EMPTY_DWELL_SECONDS); // the wait for a full load starts with the first of it
            return;
        }
        obstacle = blocked(level, worldPosition, partner);
        if (obstacle == null) heading = travelled <= 0 ? 1 : -1;
        setChanged();
    }

    private static double kg(ItemStackHandler store) {
        double kg = 0;
        for (int slot = 0; slot < store.getSlots(); slot++) kg += com.trtr.component.Weights.kg(store.getStackInSlot(slot));
        return kg;
    }

    private static boolean isEmpty(ItemStackHandler store) {
        for (int slot = 0; slot < store.getSlots(); slot++) {
            if (!store.getStackInSlot(slot).isEmpty()) return false;
        }
        return true;
    }

    private static boolean isFull(ItemStackHandler store) {
        for (int slot = 0; slot < store.getSlots(); slot++) {
            ItemStack stack = store.getStackInSlot(slot);
            if (stack.getCount() < stack.getMaxStackSize()) return false;
        }
        return true;
    }

    /** 把这一秒走的路告诉客户端，它按这个速度接着画下一秒。 */
    private void report() {
        double moved = travelled - reported;
        if (moved != 0 || speed != 0) {
            speed = moved;
            reported = travelled;
            sync();
        }
    }

    private void sync() {
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** 客户端：此刻吊斗离主塔多少格。上一秒走了多远，这一秒就接着走多远，所以画出来的比真的晚一秒。 */
    public double shownTravel(float partialTick) {
        if (level == null) return travelled;
        double since = Math.clamp((level.getGameTime() - received + partialTick) / 20.0, 0, 1);
        return travelled - speed + speed * since;
    }

    // ---------------------------------------------------------------- hands

    @Override
    public boolean wants(ItemStack held) {
        return held.is(RopewayModule.WIRE_ROPE.get());
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        BlockPos end = held.get(RopewayModule.ROPE_END.get());
        if (end == null || end.equals(worldPosition)) {
            if (end != null) {
                held.remove(RopewayModule.ROPE_END.get());
                player.displayClientMessage(Component.translatable("message.trtr.cableway_untied"), true);
            } else if (partner != null) {
                player.displayClientMessage(Component.translatable("message.trtr.cableway_taken"), true);
            } else {
                held.set(RopewayModule.ROPE_END.get(), worldPosition.immutable());
                player.displayClientMessage(Component.translatable("message.trtr.cableway_tied"), true);
            }
            return;
        }
        int coils = Ropeway.coils(grip(worldPosition).distanceTo(grip(end)));
        if (held.getCount() < coils && !player.hasInfiniteMaterials()) {
            player.displayClientMessage(Component.translatable("message.trtr.cableway_coils", coils), true);
            return;
        }
        Component problem = link(end);
        held.remove(RopewayModule.ROPE_END.get());
        if (problem == null) {
            held.consume(coils, player);
            level.playSound(null, worldPosition, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 1.0F, 0.8F);
            problem = Component.translatable("message.trtr.cableway_linked", (int) Math.round(span()), watts(Ropeway.watts(span(), 0, 0)));
        }
        player.displayClientMessage(problem, true);
    }

    @Override
    public void useEmpty(Player player) {
        player.displayClientMessage(line(), true);
    }

    private Component line() {
        if (partner == null) return Component.translatable("message.trtr.cableway_no_rope");
        RopewayTowerBlockEntity owner = homeTower();
        if (owner == null || owner.partnerTower() == null) return Component.translatable("message.trtr.cableway_far_end");
        if (owner.obstacle != null) return blockedAt(owner.obstacle);
        Component state = Component.translatable(owner.heading != 0 ? "message.trtr.cableway_moving"
                : !owner.unloaded ? "message.trtr.cableway_unload" : "message.trtr.cableway_waiting");
        double needs = owner.watts();
        return Component.translatable(needs < 0 ? "message.trtr.cableway_gives" : "message.trtr.cableway_status", state, watts(Math.abs(needs)), status());
    }

    private static Component blockedAt(BlockPos pos) {
        return Component.translatable("message.trtr.cableway_blocked", pos.getX(), pos.getY(), pos.getZ());
    }

    // ---------------------------------------------------------------- taking down, saving

    @Override
    public void dropContents() {
        for (ItemStackHandler store : new ItemStackHandler[] {inbound, outbound, bucket}) {
            for (int slot = 0; slot < store.getSlots(); slot++) drop(take(store, slot));
        }
        if (partner == null) return;
        drop(new ItemStack(RopewayModule.WIRE_ROPE.get(), Ropeway.coils(span())));
        RopewayTowerBlockEntity other = partnerTower();
        partner = null;
        if (other != null) other.untie();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        saveLine(tag);
        tag.put("in", inbound.serializeNBT(registries));
        tag.put("out", outbound.serializeNBT(registries));
        tag.put("bucket", bucket.serializeNBT(registries));
        tag.putBoolean("unloaded", unloaded);
        tag.putInt("waited", waited);
    }

    private void saveLine(CompoundTag tag) {
        if (partner != null) tag.putLong("partner", partner.asLong());
        tag.putBoolean("home", home);
        tag.putDouble("travelled", travelled);
        tag.putInt("heading", heading);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        partner = tag.contains("partner") ? BlockPos.of(tag.getLong("partner")) : null;
        home = tag.getBoolean("home");
        travelled = reported = tag.getDouble("travelled");
        heading = tag.getInt("heading");
        speed = tag.getDouble("speed");
        received = level == null ? 0 : level.getGameTime();
        if (!tag.contains("bucket")) return; // the line alone, sent to a client
        inbound.deserializeNBT(registries, tag.getCompound("in"));
        outbound.deserializeNBT(registries, tag.getCompound("out"));
        bucket.deserializeNBT(registries, tag.getCompound("bucket"));
        unloaded = tag.getBoolean("unloaded");
        waited = tag.getInt("waited");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        saveLine(tag);
        tag.putDouble("speed", speed);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
