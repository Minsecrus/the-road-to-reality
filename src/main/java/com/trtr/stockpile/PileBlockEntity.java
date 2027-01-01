package com.trtr.stockpile;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.component.Composition;
import com.trtr.TRTRComponents;
import com.trtr.environment.EnvironmentEvents;
import com.trtr.environment.EnvironmentModule;
import com.trtr.environment.Pollution;
import com.trtr.fluid.Atmosphere;
import com.trtr.geology.GeologyModule;
import com.trtr.knowledge.Cues;
import com.trtr.lime.LimeModule;
import com.trtr.lime.Scald;
import com.trtr.process.Roasting;
import com.trtr.process.SensoryCues;
import com.trtr.process.StockpileRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * 一格散料。料按倒下的先后从底到顶记成一条条“物品（连同组件）× 件数”；手和铲子从顶上拿，漏斗、皮带从底下抽。
 * 几何（落下、往旁边淌）在 {@link Piles}，数值在 {@link StockpileRules}。
 */
public class PileBlockEntity extends BlockEntity implements IItemHandler {
    /** item 的数量总是 1。 */
    private static final class Lot {
        final ItemStack item;
        int count;

        Lot(ItemStack item, int count) {
            this.item = item;
            this.count = count;
        }
    }

    private final List<Lot> lots = new ArrayList<>();
    private int count;
    /** 0～1，见 StockpileRules。 */
    private double warmth;
    private int seconds;
    private int colour = PileLooks.PLAIN;
    /** 客户端知道的最上面那一件。 */
    private ItemStack sent = ItemStack.EMPTY;
    /** 里面有没有会自热、怕水的东西；没有的堆每秒什么也不做。 */
    private boolean lively;
    private boolean surveyed;

    public PileBlockEntity(BlockPos pos, BlockState state) {
        super(StockpileModule.PILE_ENTITY.get(), pos, state);
    }

    // ---- 料

    public int count() {
        return count;
    }

    public int room() {
        return StockpileRules.CAPACITY - count;
    }

    public int count(Predicate<ItemStack> filter) {
        int total = 0;
        for (Lot lot : lots) if (filter.test(lot.item)) total += lot.count;
        return total;
    }

    public ItemStack top() {
        return lots.isEmpty() ? ItemStack.EMPTY : lots.get(lots.size() - 1).item;
    }

    public int colour() {
        return colour;
    }

    public double warmth() {
        return warmth;
    }

    public void setWarmth(double value) {
        warmth = Math.max(0, Math.min(1, value));
        changed();
    }

    public boolean burning() {
        return warmth >= 1;
    }

    /** 倒在顶上，返回收下的件数。 */
    public int add(ItemStack stack, int amount) {
        int taken = Math.min(amount, room());
        if (taken <= 0 || stack.isEmpty()) return 0;
        warmth *= burning() ? 1 : (double) count / (count + taken);
        put(stack, taken);
        changed();
        return taken;
    }

    private void put(ItemStack stack, int amount) {
        if (!lots.isEmpty() && ItemStack.isSameItemSameComponents(top(), stack)) {
            lots.get(lots.size() - 1).count += amount;
        } else {
            lots.add(new Lot(stack.copyWithCount(1), amount));
        }
        count += amount;
    }

    /** 从顶上（或底下）拿一种东西，至多 max 件，不超过一叠。拿空了堆就没了。 */
    public ItemStack take(int max, boolean fromTop) {
        if (lots.isEmpty() || max <= 0) return ItemStack.EMPTY;
        return take(fromTop ? lots.size() - 1 : 0, max);
    }

    private ItemStack take(int index, int max) {
        Lot lot = lots.get(index);
        int taken = Math.min(max, Math.min(lot.count, lot.item.getMaxStackSize()));
        ItemStack out = lot.item.copyWithCount(taken);
        remove(index, taken);
        changed();
        return out;
    }

    private void remove(int index, int amount) {
        Lot lot = lots.get(index);
        lot.count -= amount;
        count -= amount;
        if (lot.count <= 0) lots.remove(index);
    }

    /** 搬 amount 件到另一格的顶上。顶上的料先走，搬到下面一格时底下的先走。热跟着料走。 */
    void moveTo(PileBlockEntity target, int amount, boolean fromTop) {
        int left = Math.min(Math.min(amount, count), target.room());
        if (left <= 0) return;
        double heat = burning() ? Math.max(0.9, target.warmth)
                : (target.warmth * target.count + warmth * left) / (target.count + left);
        if (!target.burning()) target.warmth = heat;
        while (left > 0) {
            int index = fromTop ? lots.size() - 1 : 0;
            Lot lot = lots.get(index);
            int moved = Math.min(left, lot.count);
            target.put(lot.item, moved);
            remove(index, moved);
            left -= moved;
        }
        target.changed();
        changed();
    }

    /** 整格交给另一个空的格子（往下落一格）。 */
    void handOver(PileBlockEntity target) {
        for (Lot lot : lots) target.put(lot.item, lot.count);
        target.warmth = warmth;
        target.seconds = seconds;
        lots.clear();
        count = 0;
        target.changed();
        changed();
    }

    /** 拆掉时掉出来的全部。 */
    public List<ItemStack> empty() {
        List<ItemStack> out = new ArrayList<>();
        for (Lot lot : lots) {
            for (int left = lot.count; left > 0; left -= lot.item.getMaxStackSize()) {
                out.add(lot.item.copyWithCount(Math.min(left, lot.item.getMaxStackSize())));
            }
        }
        lots.clear();
        count = 0;
        return out;
    }

    /** 料变了：空了就撤掉方块，否则对上高度和颜色，再看看该不该塌。 */
    private void changed() {
        setChanged();
        if (!(level instanceof ServerLevel server) || isRemoved()) return;
        if (count <= 0) {
            server.removeBlock(worldPosition, false);
            return;
        }
        survey();
        BlockState state = getBlockState();
        BlockState shown = PileBlock.shown(state, this);
        int now = PileLooks.colour(top());
        boolean repaint = now != colour || !ItemStack.isSameItemSameComponents(top(), sent);
        colour = now;
        sent = top();
        if (shown != state) server.setBlock(worldPosition, shown, Block.UPDATE_ALL);
        if (repaint) server.sendBlockUpdated(worldPosition, shown, shown, Block.UPDATE_CLIENTS);
        Piles.stir(server, worldPosition);
        Piles.stir(server, worldPosition.above());
    }

    private void survey() {
        surveyed = true;
        lively = warmth > 0;
        for (Lot lot : lots) lively |= activity(lot.item) > 0 || spoils(lot.item);
    }

    // ---- 受潮与自燃

    private static boolean spoils(ItemStack stack) {
        return stack.is(LimeModule.QUICKLIME.get()) || stack.is(StockpileModule.WASHES_AWAY) || stack.is(EnvironmentModule.FOULS_WATER);
    }

    static double activity(ItemStack stack) {
        if (stack.is(StockpileModule.SELF_HEATING)) {
            return stack.is(GeologyModule.LIGNITE.get()) ? StockpileRules.LIGNITE_ACTIVITY : StockpileRules.COAL_ACTIVITY;
        }
        return StockpileRules.pyriteActivity(Compositions.of(stack));
    }

    /** 淋着雨，或挨着水（上面和四周）。 */
    public boolean wet() {
        if (level == null) return false;
        if (level.isRainingAt(worldPosition.above())) return true;
        for (Direction side : Direction.values()) {
            if (side != Direction.DOWN && level.getFluidState(worldPosition.relative(side)).is(FluidTags.WATER)) return true;
        }
        return false;
    }

    /** 这一格连同压在上面的件数。 */
    private int depth() {
        int depth = count;
        BlockPos.MutableBlockPos cursor = worldPosition.mutable();
        while (level.getBlockEntity(cursor.move(Direction.UP)) instanceof PileBlockEntity above) depth += above.count;
        return depth;
    }

    /** 一步 = 一秒。测试直接调用它。 */
    public void stepSecond() {
        if (!(level instanceof ServerLevel server) || count <= 0) return;
        if (!surveyed) survey();
        if (!lively) return;
        seconds++;
        boolean wet = wet();
        if (wet) soak(server);
        if (count <= 0 || isRemoved()) return;
        if (burning()) {
            burn(server);
            return;
        }
        double activity = 0;
        for (Lot lot : lots) activity += activity(lot.item) * lot.count;
        if (activity <= 0 && warmth <= 0) return;
        double before = warmth;
        warmth = Math.max(0, Math.min(1, warmth + StockpileRules.warming(activity / count, depth(), wet)));
        if (warmth >= 1 && !server.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK)) warmth = 0.99;
        if (warmth >= 1) {
            changed();
        } else if (warmth != before) {
            setChanged();
        }
        if (warmth >= StockpileRules.SMOKING && seconds % 2 == 0) {
            // 先是水汽，再是呛人的黑烟：看见烟还有十来分钟可以翻堆
            Cues.smoke(server, topCell(), warmth < 0.8 ? SensoryCues.Smoke.WHITE_LIGHT : SensoryCues.Smoke.BLACK_DENSE);
        }
    }

    private BlockPos topCell() {
        BlockPos top = worldPosition;
        while (level.getBlockEntity(top.above()) instanceof PileBlockEntity) top = top.above();
        return top;
    }

    private void soak(ServerLevel server) {
        int lime = topmost(stack -> stack.is(LimeModule.QUICKLIME.get()));
        if (lime >= 0) {
            replace(lime, StockpileRules.SLAKED_PER_SECOND, new ItemStack(LimeModule.SLAKED_LIME.get()));
            if (seconds % 5 == 0) {
                Scald.at(server, worldPosition);
                if (server.random.nextInt(6) == 0) kindle(server);
            }
            changed();
        }
        if (seconds % StockpileRules.WASH_SECONDS != 0) return;
        int soluble = topmost(stack -> stack.is(StockpileModule.WASHES_AWAY) || stack.is(EnvironmentModule.FOULS_WATER));
        if (soluble < 0) return;
        ItemStack lost = lots.get(soluble).item;
        if (lost.is(EnvironmentModule.FOULS_WATER) && Pollution.enabled(server)) {
            Pollution.addSludge(server, worldPosition, EnvironmentEvents.solids(lost.copyWithCount(1)));
        } else {
            wash(server, lost);
        }
        remove(soluble, 1);
        changed();
    }

    /** 雨化开的这一件没有消失：溶得动的进了水，肥料、灰、盐都算。 */
    private void wash(ServerLevel server, ItemStack lost) {
        var dissolved = Compositions.of(lost).filter(substance -> com.trtr.chem.Solubility.isSoluble(substance));
        if (!dissolved.isEmpty()) {
            com.trtr.water.Waters.discharge(server, worldPosition, com.trtr.chem.Solution.of(1000, dissolved,
                    com.trtr.fluid.Atmosphere.meanK(server, worldPosition)));
        }
    }

    private int topmost(Predicate<ItemStack> filter) {
        for (int i = lots.size() - 1; i >= 0; i--) if (filter.test(lots.get(i).item)) return i;
        return -1;
    }

    /** 一条料里的 amount 件变成 made，留在原来的层位。 */
    private void replace(int index, int amount, ItemStack made) {
        Lot lot = lots.get(index);
        int turned = Math.min(amount, lot.count);
        lot.count -= turned;
        Lot next = index + 1 < lots.size() ? lots.get(index + 1) : null;
        if (next != null && ItemStack.isSameItemSameComponents(next.item, made)) {
            next.count += turned;
        } else {
            lots.add(index + 1, new Lot(made.copyWithCount(1), turned));
        }
        if (lot.count <= 0) lots.remove(index);
    }

    private void burn(ServerLevel server) {
        BlockPos top = topCell();
        Cues.smoke(server, top, SensoryCues.Smoke.BLACK_DENSE);
        server.sendParticles(ParticleTypes.FLAME, top.getX() + 0.5, top.getY() + StockpileRules.layers(count) / 8.0, top.getZ() + 0.5,
                4, 0.3, 0.05, 0.3, 0.01);
        if (seconds % 4 == 0) Cues.sound(server, worldPosition, SensoryCues.Sound.CRACKLE);
        for (Direction side : Direction.values()) {
            if (level.getBlockEntity(worldPosition.relative(side)) instanceof PileBlockEntity next && !next.burning() && next.fuel()) {
                next.warmth = Math.min(1, next.warmth + StockpileRules.SPREAD_PER_SECOND);
                if (next.burning()) next.changed();
                else next.setChanged();
            }
        }
        if (seconds % 5 == 0) kindle(server);
        int coal = topmost(stack -> stack.is(StockpileModule.SELF_HEATING));
        int pyrite = topmost(stack -> !stack.is(StockpileModule.SELF_HEATING) && activity(stack) > 0);
        if (coal < 0 && pyrite < 0) {
            warmth = 0;
            changed();
            return;
        }
        if (coal >= 0 && seconds % StockpileRules.COAL_BURN_SECONDS == 0) {
            Mixture burnt = Compositions.of(lots.get(coal).item);
            double sulfur = burnt.asMap().entrySet().stream()
                    .mapToDouble(entry -> entry.getKey().formula().atoms().getOrDefault(Element.S, 0) * entry.getValue()).sum();
            Atmosphere.release(server, top.above(), Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CARBON_DIOXIDE,
                    burnt.amountOf(TRTRSubstances.CARBON)).plus(TRTRSubstances.SULFUR_DIOXIDE, sulfur));
            remove(coal, 1);
            changed();
        } else if (pyrite >= 0 && seconds % StockpileRules.PYRITE_BURN_SECONDS == 0) {
            ItemStack ore = lots.get(pyrite).item;
            Roasting.Roast roast = Roasting.heap(Compositions.of(ore));
            ItemStack cinder = ore.copy();
            cinder.set(TRTRComponents.COMPOSITION.get(), Composition.of(roast.solids()));
            Atmosphere.release(server, top.above(), TRTRSubstances.SULFUR_DIOXIDE, roast.sulfurDioxide());
            replace(pyrite, 1, cinder);
            changed();
        }
    }

    private boolean fuel() {
        for (Lot lot : lots) if (activity(lot.item) > 0) return true;
        return false;
    }

    /** 点着旁边的木头。 */
    private void kindle(ServerLevel server) {
        if (!server.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK)) return;
        BlockPos spot = worldPosition.offset(server.random.nextInt(3) - 1, server.random.nextInt(3), server.random.nextInt(3) - 1);
        if (!server.getBlockState(spot).isAir()) return;
        for (Direction side : Direction.values()) {
            BlockPos next = spot.relative(side);
            if (server.getBlockState(next).isFlammable(server, next, side.getOpposite())) {
                server.setBlockAndUpdate(spot, BaseFireBlock.getState(server, spot));
                return;
            }
        }
    }

    // ---- 物品口：逐叠列出料，最先倒的排在最前；最后一格是空的，用来往顶上倒

    private int stacks(Lot lot) {
        return (lot.count + lot.item.getMaxStackSize() - 1) / lot.item.getMaxStackSize();
    }

    @Override
    public int getSlots() {
        int slots = 1;
        for (Lot lot : lots) slots += stacks(lot);
        return slots;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        for (Lot lot : lots) {
            int stacks = stacks(lot);
            if (slot < stacks) {
                int max = lot.item.getMaxStackSize();
                return lot.item.copyWithCount(Math.min(max, lot.count - slot * max));
            }
            slot -= stacks;
        }
        return ItemStack.EMPTY;
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (slot != getSlots() - 1 || !(level instanceof ServerLevel server) || !Piles.isBulk(stack)) return stack;
        BlockPos spot = Piles.spot(server, worldPosition);
        if (spot == null) return stack;
        int taken = Math.min(stack.getCount(), Piles.room(server, spot));
        if (!simulate) taken = Piles.put(server, spot, stack, taken);
        return taken <= 0 ? stack : stack.copyWithCount(stack.getCount() - taken);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (amount <= 0) return ItemStack.EMPTY;
        ItemStack held = getStackInSlot(slot);
        if (held.isEmpty()) return ItemStack.EMPTY;
        if (simulate) return held.copyWithCount(Math.min(amount, held.getCount()));
        int index = 0;
        for (int left = slot; left >= stacks(lots.get(index)); index++) left -= stacks(lots.get(index));
        return take(index, Math.min(amount, held.getCount()));
    }

    @Override
    public int getSlotLimit(int slot) {
        return 64;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slot == getSlots() - 1 && Piles.isBulk(stack);
    }

    // ---- 存盘与同步

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("lots", save(lots, registries));
        tag.putDouble("warmth", warmth);
        tag.putInt("seconds", seconds);
        tag.putInt("colour", colour);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        lots.clear();
        count = 0;
        ListTag list = tag.getList("lots", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag entry = list.getCompound(i);
            ItemStack item = ItemStack.parseOptional(registries, entry.getCompound("item"));
            int amount = entry.getInt("count");
            if (item.isEmpty() || amount <= 0) continue;
            lots.add(new Lot(item.copyWithCount(1), amount));
            count += amount;
        }
        warmth = tag.getDouble("warmth");
        seconds = tag.getInt("seconds");
        colour = tag.getInt("colour");
    }

    private static ListTag save(List<Lot> lots, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Lot lot : lots) {
            CompoundTag entry = new CompoundTag();
            entry.put("item", lot.item.save(registries));
            entry.putInt("count", lot.count);
            list.add(entry);
        }
        return list;
    }

    /** 客户端只要颜色和最上面那一件（创造模式选取方块）。 */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("colour", colour);
        if (!lots.isEmpty()) tag.put("lots", save(List.of(lots.get(lots.size() - 1)), registries));
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet, HolderLookup.Provider registries) {
        super.onDataPacket(connection, packet, registries);
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }
}
