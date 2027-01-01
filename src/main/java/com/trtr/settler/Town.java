package com.trtr.settler;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.trtr.process.HouseholdRules.Need;
import com.trtr.process.TownLedger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

/**
 * 一座邻镇（docs/021 邻近聚落）：在哪儿，出产什么，账（{@link TownLedger}），钱袋里的铸币，欠着谁多少，学过哪些配料单。
 * 它是世界里的一处地方，不归哪个聚落：几家聚落挨着它，做的是同一家的买卖。没加载时也一天一天过日子，账就是它的全部；
 * 玩家走近了才盖起房子，仓里的货摆进桶里（{@link Towns#layOut}）。做什么都在 {@link Towns}。
 */
public final class Town {
    private final int id;
    private final BlockPos pos;
    /** 出产的物品 id，主业在前。 */
    private final List<String> goods = new ArrayList<>();
    /** 旧存档里只记了出产、还没有账的，第一次用到时立账。 */
    @Nullable
    TownLedger ledger;
    final Purse purse = new Purse();
    /** 欠着各人的零头：卖给他们的货没有当场结清的那一点。聚落的商队记在主人名下。 */
    final Map<UUID, Double> owed = new HashMap<>();
    private final Set<Integer> sheets = new LinkedHashSet<>();
    private boolean materialised;
    /** 摆着各样出产的桶，和上一次摆进去几件。 */
    final Map<String, BlockPos> shelves = new LinkedHashMap<>();
    final Map<String, Integer> laidOut = new HashMap<>();
    /** 账算到了哪一天。 */
    long day;

    Town(int id, BlockPos pos, List<String> goods) {
        this.id = id;
        this.pos = pos.immutable();
        this.goods.addAll(goods);
    }

    public int id() {
        return id;
    }

    public BlockPos pos() {
        return pos;
    }

    public String good() {
        return goods.getFirst();
    }

    public List<String> goods() {
        return java.util.Collections.unmodifiableList(goods);
    }

    public Purse purse() {
        return purse;
    }

    public double owed(UUID who) {
        return owed.getOrDefault(who, 0.0);
    }

    void owe(UUID who, double amount) {
        double left = owed(who) + amount;
        if (left <= 1e-9) owed.remove(who); else owed.put(who, left);
    }

    public boolean materialised() {
        return materialised;
    }

    void setMaterialised() {
        materialised = true;
    }

    /** 买过的配料单张数：每张让他们干活更熟练。 */
    public int technology() {
        return sheets.size();
    }

    public boolean knows(int sheetHash) {
        return sheets.contains(sheetHash);
    }

    boolean learn(int sheetHash) {
        boolean added = sheets.add(sheetHash);
        if (added && ledger != null) ledger.setSheets(sheets.size());
        return added;
    }

    CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("id", id);
        tag.put("pos", NbtUtils.writeBlockPos(pos));
        ListTag made = new ListTag();
        goods.forEach(good -> made.add(StringTag.valueOf(good)));
        tag.put("goods", made);
        tag.put("purse", purse.save(registries));
        CompoundTag debts = new CompoundTag();
        owed.forEach((who, amount) -> debts.putDouble(who.toString(), amount));
        tag.put("owed", debts);
        tag.putIntArray("sheets", sheets.stream().mapToInt(Integer::intValue).toArray());
        tag.putBoolean("materialised", materialised);
        CompoundTag barrels = new CompoundTag();
        shelves.forEach((good, at) -> barrels.putLong(good, at.asLong()));
        tag.put("shelves", barrels);
        CompoundTag shown = new CompoundTag();
        laidOut.forEach(shown::putInt);
        tag.put("laid_out", shown);
        tag.putLong("day", day);
        if (ledger != null) tag.put("ledger", save(ledger));
        return tag;
    }

    private static CompoundTag save(TownLedger ledger) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("people", ledger.people());
        tag.putInt("houses", ledger.houses());
        tag.putDouble("land", ledger.land());
        ListTag lines = new ListTag();
        for (TownLedger.Line line : ledger.lines()) {
            CompoundTag each = new CompoundTag();
            each.putString("good", line.good());
            if (Double.isFinite(line.reserve())) each.putDouble("reserve", line.reserve());
            each.putDouble("stock", line.stock());
            lines.add(each);
        }
        tag.put("lines", lines);
        CompoundTag larder = new CompoundTag();
        ListTag lacking = new ListTag();
        for (Need need : Need.values()) {
            larder.putDouble(need.key(), ledger.larder(need));
            if (ledger.lacking().contains(need)) lacking.add(StringTag.valueOf(need.key()));
        }
        tag.put("larder", larder);
        tag.put("lacking", lacking);
        tag.putInt("hungry_days", ledger.hungryDays());
        tag.putInt("good_days", ledger.goodDays());
        return tag;
    }

    static Town load(CompoundTag tag, HolderLookup.Provider registries) {
        List<String> goods = new ArrayList<>();
        for (Tag good : tag.getList("goods", Tag.TAG_STRING)) goods.add(good.getAsString());
        Town town = new Town(tag.getInt("id"), NbtUtils.readBlockPos(tag, "pos").orElse(BlockPos.ZERO), goods);
        town.purse.load(tag.getList("purse", Tag.TAG_COMPOUND), registries);
        CompoundTag debts = tag.getCompound("owed");
        for (String who : debts.getAllKeys()) town.owed.put(UUID.fromString(who), debts.getDouble(who));
        for (int hash : tag.getIntArray("sheets")) town.sheets.add(hash);
        town.materialised = tag.getBoolean("materialised");
        CompoundTag barrels = tag.getCompound("shelves");
        for (String good : barrels.getAllKeys()) town.shelves.put(good, BlockPos.of(barrels.getLong(good)));
        CompoundTag shown = tag.getCompound("laid_out");
        for (String good : shown.getAllKeys()) town.laidOut.put(good, shown.getInt(good));
        town.day = tag.getLong("day");
        if (tag.contains("ledger")) {
            town.ledger = loadLedger(tag.getCompound("ledger"));
            town.ledger.setSheets(town.sheets.size());
        }
        return town;
    }

    private static TownLedger loadLedger(CompoundTag tag) {
        List<TownLedger.Line> lines = new ArrayList<>();
        for (Tag each : tag.getList("lines", Tag.TAG_COMPOUND)) {
            CompoundTag line = (CompoundTag) each;
            lines.add(new TownLedger.Line(line.getString("good"), line.contains("reserve") ? line.getDouble("reserve") : Double.POSITIVE_INFINITY,
                    line.getDouble("stock")));
        }
        TownLedger ledger = new TownLedger(tag.getInt("people"), tag.getInt("houses"), tag.getDouble("land"), lines);
        EnumMap<Need, Double> larder = new EnumMap<>(Need.class);
        EnumSet<Need> lacking = EnumSet.noneOf(Need.class);
        Set<String> short_ = new java.util.HashSet<>();
        for (Tag key : tag.getList("lacking", Tag.TAG_STRING)) short_.add(key.getAsString());
        for (Need need : Need.values()) {
            larder.put(need, tag.getCompound("larder").getDouble(need.key()));
            if (short_.contains(need.key())) lacking.add(need);
        }
        ledger.restore(larder, lacking, tag.getInt("hungry_days"), tag.getInt("good_days"));
        return ledger;
    }

    /** 旧存档：邻近聚落记在它那个聚落名下，只有位置、出产和学过的单子。others 没有写过的，副业到第一次用时再查。 */
    static Town migrate(int id, CompoundTag old) {
        List<String> goods = new ArrayList<>(List.of(old.getString("good")));
        for (Tag good : old.getList("others", Tag.TAG_STRING)) goods.add(good.getAsString());
        Town town = new Town(id, NbtUtils.readBlockPos(old, "pos").orElse(BlockPos.ZERO), goods);
        for (int hash : old.getIntArray("sheets")) town.sheets.add(hash);
        town.materialised = old.getBoolean("materialised");
        return town;
    }

    /** 立账时补齐出产。 */
    void setGoods(List<String> all) {
        goods.clear();
        goods.addAll(all);
    }
}
