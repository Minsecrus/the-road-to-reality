package com.trtr.settler;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.trtr.process.SettlerRules;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;

/**
 * 一个聚落（docs/021 三、五、六）：以营火广场的篝火为中心，有建立者和授权名单、居民名册、
 * 仓库旗的位置、与行商的账、近期消耗（算稀缺系数用）。存在 {@link SettlementData} 里。
 */
public final class Settlement {
    /** 聚落范围的默认半径：床位、仓库旗在这个范围内才算数。 */
    public static final int DEFAULT_RADIUS = 32;
    /** 近期消耗按日衰减：大约是最近五天的平均。 */
    private static final double CONSUMPTION_DECAY = 0.8;

    private final int id;
    private final BlockPos center;
    private final UUID owner;
    private final Set<UUID> authorised = new LinkedHashSet<>();
    private final Set<UUID> residents = new LinkedHashSet<>();
    private final Set<BlockPos> storageFlags = new LinkedHashSet<>();
    private final Map<String, Double> consumption = new HashMap<>();
    /** 路线：旗 → 另一头的旗，两个方向都记。 */
    private final Map<BlockPos, BlockPos> routes = new HashMap<>();
    private int radius = DEFAULT_RADIUS;
    private long lastDay;
    private long lastArrivalDay;
    private long lastTraderDay;
    private double credit;
    private int foodBuffer;
    private double saltDebt;
    private double wagePool;
    private int moralePenalty;
    private Runnable dirty = () -> { };

    Settlement(int id, BlockPos center, UUID owner, long day) {
        this.id = id;
        this.center = center.immutable();
        this.owner = owner;
        this.lastDay = day;
        // The first arrival check comes with the next dawn, later ones every five days.
        this.lastArrivalDay = day - (SettlerRules.ARRIVAL_INTERVAL_DAYS - 1);
        this.lastTraderDay = day;
    }

    void onDirty(Runnable dirty) {
        this.dirty = dirty;
    }

    public void setDirty() {
        dirty.run();
    }

    public int id() {
        return id;
    }

    public BlockPos center() {
        return center;
    }

    public UUID owner() {
        return owner;
    }

    public int radius() {
        return radius;
    }

    /** 聚落范围半径。默认 32；小场景（测试）里可以收窄。 */
    public void setRadius(int radius) {
        this.radius = Math.max(1, radius);
        setDirty();
    }

    public boolean contains(BlockPos pos) {
        return Math.abs(pos.getX() - center.getX()) <= radius && Math.abs(pos.getZ() - center.getZ()) <= radius
                && Math.abs(pos.getY() - center.getY()) <= Math.min(radius, 8);
    }

    /** 建立者和授权名单里的人可以指派工人。 */
    public boolean canManage(Player player) {
        return canManage(player.getUUID());
    }

    public boolean canManage(UUID player) {
        return owner.equals(player) || authorised.contains(player);
    }

    public Set<UUID> authorised() {
        return java.util.Collections.unmodifiableSet(authorised);
    }

    public boolean authorise(UUID player) {
        boolean added = authorised.add(player);
        if (added) setDirty();
        return added;
    }

    public boolean revoke(UUID player) {
        boolean removed = authorised.remove(player);
        if (removed) setDirty();
        return removed;
    }

    public Set<UUID> residents() {
        return java.util.Collections.unmodifiableSet(residents);
    }

    public int population() {
        return residents.size();
    }

    public void addResident(UUID settler) {
        if (residents.add(settler)) setDirty();
    }

    public void removeResident(UUID settler) {
        if (residents.remove(settler)) setDirty();
    }

    public Set<BlockPos> storageFlags() {
        return java.util.Collections.unmodifiableSet(storageFlags);
    }

    public void addStorage(BlockPos flag) {
        if (storageFlags.add(flag.immutable())) setDirty();
    }

    public void removeStorage(BlockPos flag) {
        if (storageFlags.remove(flag)) setDirty();
    }

    /** 把两面路线旗连成一条路线（各自原来的线先断开）。 */
    public void link(BlockPos a, BlockPos b) {
        unlink(a);
        unlink(b);
        routes.put(a.immutable(), b.immutable());
        routes.put(b.immutable(), a.immutable());
        setDirty();
    }

    public void unlink(BlockPos flag) {
        BlockPos other = routes.remove(flag);
        if (other != null) {
            routes.remove(other);
            setDirty();
        }
    }

    /** 这面路线旗的另一头；没连返回 null。 */
    @org.jetbrains.annotations.Nullable
    public BlockPos routeEnd(BlockPos flag) {
        return routes.get(flag);
    }

    /** 与行商的账：卖出去的东西折成的余额。 */
    public double credit() {
        return credit;
    }

    public void addCredit(double amount) {
        credit = Math.max(0, credit + amount);
        setDirty();
    }

    /** 某种物品近期的日均消耗。 */
    public double consumption(String item) {
        return consumption.getOrDefault(item, 0.0) * (1 - CONSUMPTION_DECAY);
    }

    public void recordConsumption(String item, int count) {
        if (count > 0) {
            consumption.merge(item, (double) count, Double::sum);
            setDirty();
        }
    }

    public int moralePenalty() {
        return moralePenalty;
    }

    /** 有居民重伤致死。 */
    public void mourn() {
        moralePenalty += SettlerRules.DEATH_PENALTY;
        setDirty();
    }

    long lastDay() {
        return lastDay;
    }

    long lastArrivalDay() {
        return lastArrivalDay;
    }

    long lastTraderDay() {
        return lastTraderDay;
    }

    void setLastDay(long day) {
        lastDay = day;
        setDirty();
    }

    void setLastArrivalDay(long day) {
        lastArrivalDay = day;
        setDirty();
    }

    void setLastTraderDay(long day) {
        lastTraderDay = day;
        setDirty();
    }

    /** 一天过去：消耗记录衰减，哀悼减轻。 */
    void endDay() {
        consumption.replaceAll((item, amount) -> amount * CONSUMPTION_DECAY);
        consumption.values().removeIf(amount -> amount < 0.01);
        moralePenalty = Math.max(0, moralePenalty - SettlerRules.PENALTY_RECOVERY_PER_DAY);
        setDirty();
    }

    int foodBuffer() {
        return foodBuffer;
    }

    void setFoodBuffer(int nutrition) {
        foodBuffer = nutrition;
        setDirty();
    }

    double saltDebt() {
        return saltDebt;
    }

    void setSaltDebt(double debt) {
        saltDebt = debt;
        setDirty();
    }

    double wagePool() {
        return wagePool;
    }

    void setWagePool(double value) {
        wagePool = value;
        setDirty();
    }

    CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("id", id);
        tag.put("center", NbtUtils.writeBlockPos(center));
        tag.putUUID("owner", owner);
        tag.put("authorised", uuids(authorised));
        tag.put("residents", uuids(residents));
        ListTag flags = new ListTag();
        storageFlags.forEach(pos -> flags.add(NbtUtils.writeBlockPos(pos)));
        tag.put("storage", flags);
        CompoundTag used = new CompoundTag();
        consumption.forEach(used::putDouble);
        tag.put("consumption", used);
        ListTag lines = new ListTag();
        routes.forEach((from, to) -> {
            CompoundTag line = new CompoundTag();
            line.put("from", NbtUtils.writeBlockPos(from));
            line.put("to", NbtUtils.writeBlockPos(to));
            lines.add(line);
        });
        tag.put("routes", lines);
        tag.putInt("radius", radius);
        tag.putLong("last_day", lastDay);
        tag.putLong("last_arrival", lastArrivalDay);
        tag.putLong("last_trader", lastTraderDay);
        tag.putDouble("credit", credit);
        tag.putInt("food_buffer", foodBuffer);
        tag.putDouble("salt_debt", saltDebt);
        tag.putDouble("wage_pool", wagePool);
        tag.putInt("morale_penalty", moralePenalty);
        return tag;
    }

    static Settlement load(CompoundTag tag) {
        BlockPos center = NbtUtils.readBlockPos(tag, "center").orElse(BlockPos.ZERO);
        Settlement settlement = new Settlement(tag.getInt("id"), center, tag.getUUID("owner"), tag.getLong("last_day"));
        readUuids(tag.getList("authorised", Tag.TAG_INT_ARRAY), settlement.authorised);
        readUuids(tag.getList("residents", Tag.TAG_INT_ARRAY), settlement.residents);
        ListTag flags = tag.getList("storage", Tag.TAG_INT_ARRAY);
        for (int i = 0; i < flags.size(); i++) {
            int[] xyz = flags.getIntArray(i);
            if (xyz.length == 3) settlement.storageFlags.add(new BlockPos(xyz[0], xyz[1], xyz[2]));
        }
        CompoundTag used = tag.getCompound("consumption");
        for (String item : used.getAllKeys()) {
            settlement.consumption.put(item, used.getDouble(item));
        }
        ListTag lines = tag.getList("routes", Tag.TAG_COMPOUND);
        for (int i = 0; i < lines.size(); i++) {
            BlockPos from = NbtUtils.readBlockPos(lines.getCompound(i), "from").orElse(null);
            BlockPos to = NbtUtils.readBlockPos(lines.getCompound(i), "to").orElse(null);
            if (from != null && to != null) settlement.routes.put(from, to);
        }
        settlement.radius = tag.contains("radius") ? tag.getInt("radius") : DEFAULT_RADIUS;
        settlement.lastArrivalDay = tag.getLong("last_arrival");
        settlement.lastTraderDay = tag.getLong("last_trader");
        settlement.credit = tag.getDouble("credit");
        settlement.foodBuffer = tag.getInt("food_buffer");
        settlement.saltDebt = tag.getDouble("salt_debt");
        settlement.wagePool = tag.getDouble("wage_pool");
        settlement.moralePenalty = tag.getInt("morale_penalty");
        return settlement;
    }

    private static ListTag uuids(Set<UUID> values) {
        ListTag list = new ListTag();
        values.forEach(value -> list.add(NbtUtils.createUUID(value)));
        return list;
    }

    private static void readUuids(ListTag list, Set<UUID> into) {
        for (Tag entry : list) {
            into.add(NbtUtils.loadUUID(entry));
        }
    }
}
