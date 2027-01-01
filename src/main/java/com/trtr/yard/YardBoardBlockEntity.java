package com.trtr.yard;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import com.trtr.component.Weights;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.settler.Store;
import com.trtr.storage.StorageModule;
import com.trtr.storage.ToteLabel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;

/**
 * 货场牌（docs/018 换装站）：管着牌子四周 {@link Store#RADIUS} 格的货位和停在跟前的车船（{@link Berth}）。写着“装车”的把货位上的货装上车，
 * “卸车”的把车上的货卸到货位。同一堆货位两边各立一块，一样车卸下来的就由另一样车接走。
 *
 * <p>真动手的是装卸工（{@link StevedoreJob}）和吊车（{@link CraneBlockEntity}），都从 {@link #move} 走。牌子自己只看：货在等谁，等了多久，
 * 堵在哪一步。每两秒看一遍，写在牌面上，颜色分得出好坏，远远走过去就知道该管哪一块。
 */
public class YardBoardBlockEntity extends BlockEntity implements Notice {
    /** 货等在这里的缘由，就是牌子上写的那一句。 */
    public enum State {
        /** 没有货，也没有车。 */
        IDLE(0xB8B0A0),
        /** 正装着、卸着。 */
        WORKING(0x7BC96F),
        /** 有货，没车来。 */
        NO_VEHICLE(0xF0C04A),
        /** 车来了，没有货给它。 */
        NO_GOODS(0xF0C04A),
        /** 有货有车，没人动手。 */
        NO_HANDS(0xF07040),
        /** 车满了还占着位子。 */
        VEHICLE_FULL(0xF0C04A),
        /** 货位满了，车上的卸不下来。 */
        FULL(0xE04030);

        public final int colour;

        State(int colour) {
            this.colour = colour;
        }
    }

    private static final int LOOK_TICKS = 40;
    /** 这么久没动过一件货，就算没人动手。 */
    private static final int HANDS_TICKS = 600;

    private final List<ItemStack> only = new ArrayList<>();
    @Nullable
    private Component name;
    private State state = State.IDLE;
    private long lastMoved = -HANDS_TICKS, waitingSince = -1;
    private double waitingKg, movedKg;
    private List<Component> lines = List.of();

    public YardBoardBlockEntity(BlockPos pos, BlockState state) {
        super(YardModule.BOARD_ENTITY.get(), pos, state);
    }

    /** 加载着的牌子，各世界各一份。 */
    private static final java.util.Map<net.minecraft.world.level.Level, java.util.Set<BlockPos>> BOARDS = new java.util.WeakHashMap<>();

    @Override
    public void setLevel(net.minecraft.world.level.Level level) {
        super.setLevel(level);
        if (!level.isClientSide()) BOARDS.computeIfAbsent(level, key -> new java.util.HashSet<>()).add(worldPosition.immutable());
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && BOARDS.containsKey(level)) BOARDS.get(level).remove(worldPosition);
    }

    /** 离 at 最近的牌子是不是 board 这块。 */
    static boolean nearest(ServerLevel level, net.minecraft.world.phys.Vec3 at, BlockPos board) {
        double mine = board.getCenter().distanceToSqr(at);
        return BOARDS.getOrDefault(level, java.util.Set.of()).stream().noneMatch(other -> other.getCenter().distanceToSqr(at) < mine);
    }

    public boolean loading() {
        return getBlockState().getValue(YardBoardBlock.LOADING);
    }

    public State state() {
        return state;
    }

    @Override
    public List<Component> lines() {
        return lines;
    }

    @Override
    public int colour() {
        return state.colour;
    }

    /** 这块牌子叫什么：给它起的名字；没起是 null。封了的周转箱上写着这个名字的，只在这里卸。 */
    @Nullable
    public Component name() {
        return name;
    }

    /** 只管这几样货；再点一次去掉。空的什么都管。 */
    public void only(ItemStack sample) {
        if (!only.removeIf(each -> each.is(sample.getItem()))) only.add(sample.copyWithCount(1));
        setChanged();
        look();
    }

    public List<ItemStack> only() {
        return List.copyOf(only);
    }

    private boolean handles(ItemStack stack) {
        ToteLabel label = stack.get(StorageModule.TOTE_LABEL.get());
        if (!loading() && label != null && label.sealed() && !label.name().equals(Component.translatable("block.trtr.tote"))
                && (name == null || !label.name().getString().equals(name.getString()))) return false; // it is addressed to somewhere else
        return only.isEmpty() || only.stream().anyMatch(each -> each.is(stack.getItem()));
    }

    // ---- 货位和车船

    private Settlement owner(ServerLevel level) {
        return SettlementData.get(level).at(worldPosition);
    }

    private List<Store.Free> stock(ServerLevel level) {
        Settlement owner = owner(level);
        return Store.around(level, worldPosition, Store.RADIUS, Store.HEIGHT, NOBODY, settlement -> settlement == owner || owner == null, holder -> true, true).stream()
                .filter(free -> handles(free.stack())).toList();
    }

    private static final UUID NOBODY = new UUID(0, 0);

    private List<Store.Free> aboard(ServerLevel level) {
        List<Store.Free> goods = new ArrayList<>();
        for (Berth berth : Berth.around(level, worldPosition)) {
            for (int slot = 0; slot < berth.hold().getSlots(); slot++) {
                ItemStack stack = berth.hold().getStackInSlot(slot);
                int count = stack.isEmpty() || !handles(stack) ? 0 : berth.hold().extractItem(slot, stack.getCount(), true).getCount();
                if (count > 0) goods.add(new Store.Free(berth.hold(), slot, count, BlockPos.containing(berth.at()), berth.name()));
            }
        }
        return goods;
    }

    private List<IItemHandler> targets(ServerLevel level) {
        return loading() ? Berth.around(level, worldPosition).stream().map(Berth::hold).toList() : Store.room(level, worldPosition);
    }

    private static ItemStack put(List<IItemHandler> to, ItemStack stack, boolean simulate) {
        ItemStack rest = stack;
        for (IItemHandler hold : to) {
            if (rest.isEmpty()) break;
            rest = ItemHandlerHelper.insertItemStacked(hold, rest, simulate);
        }
        return rest;
    }

    /**
     * 搬一次，最多 limit 千克；一件就比这重的（装满的周转箱）单独搬一件。simulate 只问搬得动多少。返回千克数，0 是没得搬。
     */
    public double move(double limit, boolean simulate) {
        if (!(level instanceof ServerLevel server)) return 0;
        List<IItemHandler> to = targets(server);
        if (to.isEmpty()) return 0;
        double kg = 0;
        for (Store.Free free : loading() ? stock(server) : aboard(server)) {
            ItemStack stack = free.stack();
            if (stack.isEmpty()) continue;
            double each = Weights.kgEach(stack);
            int count = (int) Math.min(free.count(), (limit - kg) / each);
            if (count <= 0 && kg == 0) count = 1;
            if (count <= 0) break;
            count -= put(to, stack.copyWithCount(count), true).getCount();
            if (count <= 0) continue;
            if (!simulate) {
                ItemStack taken = free.chest().extractItem(free.slot(), count, false);
                ItemStack rest = put(to, taken, false);
                count = taken.getCount() - rest.getCount();
                ItemStack left = rest.isEmpty() ? rest : ItemHandlerHelper.insertItem(free.chest(), rest, false);
                if (!left.isEmpty()) Block.popResource(server, worldPosition, left); // neither place would have it: it lies at the board
            }
            kg += count * each;
            if (kg >= limit) break;
        }
        if (!simulate && kg > 0) {
            lastMoved = server.getGameTime();
            movedKg += kg;
            setChanged();
        }
        return kg;
    }

    /** 下一趟：搬的是什么，多重，从哪儿到哪儿。 */
    record Load(ItemStack sample, double kg, BlockPos from, BlockPos to) {}

    /** 一个人下一趟搬的，最多 limit 千克；没得搬返回 null。 */
    @Nullable
    Load next(double limit) {
        double kg = move(limit, true);
        if (kg <= 0 || !(level instanceof ServerLevel server)) return null;
        Store.Free first = null;
        for (Store.Free free : loading() ? stock(server) : aboard(server)) {
            if (free.stack().isEmpty() || put(targets(server), free.stack().copyWithCount(1), true).getCount() > 0) continue;
            first = free;
            break;
        }
        if (first == null) return null;
        BlockPos vehicle = workplace(), stand = loading() ? first.pos() : standNear(server, first.stack());
        return new Load(first.stack().copyWithCount(1), kg, loading() ? stand : vehicle, loading() ? vehicle : stand);
    }

    /** 收得下 stack 的最近一只货位。 */
    private BlockPos standNear(ServerLevel server, ItemStack stack) {
        return BlockPos.betweenClosedStream(worldPosition.offset(-Store.RADIUS, -Store.HEIGHT, -Store.RADIUS), worldPosition.offset(Store.RADIUS, Store.HEIGHT, Store.RADIUS))
                .map(BlockPos::immutable).sorted(java.util.Comparator.comparingDouble(pos -> pos.distSqr(worldPosition)))
                .filter(pos -> server.isLoaded(pos) && server.getBlockEntity(pos) instanceof BlockEntity entity && Store.storage(server, pos, entity) instanceof IItemHandler shelf
                        && put(List.of(shelf), stack.copyWithCount(1), true).isEmpty())
                .findFirst().orElse(worldPosition);
    }

    /** 下一件活在哪儿：车船跟前，没有就是牌子底下。 */
    BlockPos workplace() {
        if (!(level instanceof ServerLevel server)) return worldPosition;
        return Berth.around(server, worldPosition).stream().filter(berth -> berth.kind() != Berth.Kind.BARGE).findFirst().map(berth -> BlockPos.containing(berth.at())).orElse(worldPosition);
    }

    // ---- 看

    public static void tick(net.minecraft.world.level.Level level, BlockPos pos, BlockState state, YardBoardBlockEntity board) {
        if (!level.isClientSide() && (level.getGameTime() + pos.hashCode()) % LOOK_TICKS == 0) board.look();
    }

    private static MutableComponent text(String key, Object... args) {
        return Component.translatable("yard.trtr." + key, args);
    }

    /** 此刻的情形，连同牌面上的几行字。 */
    public void look() {
        if (!(level instanceof ServerLevel server)) return;
        long now = server.getGameTime();
        List<Berth> berths = Berth.around(server, worldPosition);
        List<Store.Free> goods = loading() ? stock(server) : aboard(server);
        waitingKg = goods.stream().mapToDouble(free -> free.count() * Weights.kgEach(free.stack())).sum();
        boolean movable = !goods.isEmpty() && !berths.isEmpty() && move(1, true) > 0;
        State next = loading()
                ? goods.isEmpty() ? berths.isEmpty() ? State.IDLE : State.NO_GOODS : berths.isEmpty() ? State.NO_VEHICLE : !movable ? State.VEHICLE_FULL : null
                : berths.isEmpty() ? State.IDLE : goods.isEmpty() ? State.NO_GOODS : !movable ? State.FULL : null;
        if (next == null) next = now - lastMoved < HANDS_TICKS ? State.WORKING : State.NO_HANDS;
        if (next == State.IDLE || next == State.WORKING || state == State.IDLE || state == State.WORKING || waitingSince < 0) waitingSince = now;
        state = next;

        List<Component> now_ = new ArrayList<>();
        now_.add(text(loading() ? "loading" : "unloading", name == null ? Component.translatable("block.trtr.yard_board") : name));
        MutableComponent who = Component.empty();
        for (Berth.Kind kind : berths.isEmpty() ? Berth.expected(server, worldPosition) : berths.stream().map(Berth::kind).distinct().toList()) {
            if (!who.getSiblings().isEmpty()) who.append(text("or"));
            who.append(kind.title());
        }
        now_.add(text("state." + (loading() || state != State.NO_GOODS ? state.name().toLowerCase(Locale.ROOT) : "emptied"), who));
        long minutes = (now - waitingSince) / 1200;
        if (waitingKg > 0) now_.add(text("waiting", tonnes(waitingKg), minutes));
        else if (movedKg > 0) now_.add(text("moved", tonnes(movedKg)));
        if (!only.isEmpty()) {
            MutableComponent list = Component.empty();
            for (ItemStack each : only) {
                if (!list.getSiblings().isEmpty()) list.append(text("or"));
                list.append(each.getHoverName());
            }
            now_.add(text("only", list));
        }
        if (!now_.equals(lines)) {
            lines = now_;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
    }

    private static String tonnes(double kg) {
        return kg < 1000 ? Math.round(kg) + " kg" : String.format(Locale.ROOT, "%.1f t", kg / 1000);
    }

    /** 空手看牌子：牌面上的字，加上占着位子的每一辆车。 */
    void tell(Player player) {
        if (!(level instanceof ServerLevel server)) return;
        look();
        for (Component line : lines) player.displayClientMessage(line, false);
        for (Berth berth : Berth.around(server, worldPosition)) {
            int used = 0;
            for (int slot = 0; slot < berth.hold().getSlots(); slot++) if (!berth.hold().getStackInSlot(slot).isEmpty()) used++;
            player.displayClientMessage(text("berth", berth.name(), used, berth.hold().getSlots()), false);
        }
    }

    /** 比较器：闲着 0，越要人管越大。 */
    int signal() {
        return switch (state) {
            case IDLE -> 0;
            case WORKING -> 3;
            case NO_GOODS -> 5;
            case NO_VEHICLE -> 8;
            case VEHICLE_FULL -> 10;
            case NO_HANDS -> 12;
            case FULL -> 15;
        };
    }

    // ---- 存档

    void rename(Component name) {
        this.name = name;
        setChanged();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (name != null) tag.putString("name", Component.Serializer.toJson(name, registries));
        ListTag samples = new ListTag();
        only.forEach(each -> samples.add(each.save(registries)));
        tag.put("only", samples);
        tag.putLong("last_moved", lastMoved);
        tag.putLong("waiting_since", waitingSince);
        tag.putDouble("moved", movedKg);
        tag.putInt("state", state.ordinal());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        name = tag.contains("name") ? Component.Serializer.fromJson(tag.getString("name"), registries) : null;
        only.clear();
        for (Tag each : tag.getList("only", Tag.TAG_COMPOUND)) ItemStack.parse(registries, each).ifPresent(only::add);
        lastMoved = tag.getLong("last_moved");
        waitingSince = tag.contains("waiting_since") ? tag.getLong("waiting_since") : -1;
        movedKg = tag.getDouble("moved");
        state = State.values()[Math.clamp(tag.getInt("state"), 0, State.values().length - 1)];
        if (!tag.contains("lines")) return;
        List<Component> shown = new ArrayList<>();
        for (Tag line : tag.getList("lines", Tag.TAG_STRING)) shown.add(Component.Serializer.fromJson(line.getAsString(), registries));
        lines = shown;
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = saveCustomOnly(registries);
        ListTag shown = new ListTag();
        lines.forEach(line -> shown.add(net.minecraft.nbt.StringTag.valueOf(Component.Serializer.toJson(line, registries))));
        tag.put("lines", shown);
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
