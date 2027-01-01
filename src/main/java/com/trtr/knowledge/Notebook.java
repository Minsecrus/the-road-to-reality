package com.trtr.knowledge;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.Substance;
import com.trtr.process.NotebookData;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.IAttachmentHolder;
import net.neoforged.neoforge.attachment.IAttachmentSerializer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 笔记本（docs/022 四）：记在玩家身上的附加数据，死亡重生时复制。玩家只读不写，下面这些方法是唯一的写入口，
 * 各模块在"玩家确实观察到了"的地方调用：
 *
 * <pre>
 * Notebook.sawSubstance(player, "malachite");
 * Notebook.causedReaction(player, TRTRReactions.CUPRIC_REDUCTION);
 * Notebook.logCharge(player, new NotebookData.Charge("crucible_furnace", charge, "orange_yellow", 240, "bright", 99.1));
 * Notebook.markSite(player, "malachite_float", pos);
 * </pre>
 */
public final class Notebook {
    private static final List<Supplier<? extends Collection<Reaction>>> REACTIONS = new CopyOnWriteArrayList<>();

    public static final IAttachmentSerializer<CompoundTag, NotebookData> SERIALIZER = new IAttachmentSerializer<>() {
        @Override
        public NotebookData read(IAttachmentHolder holder, CompoundTag tag, HolderLookup.Provider provider) {
            return Notebook.read(tag);
        }

        @Override
        public CompoundTag write(NotebookData attachment, HolderLookup.Provider provider) {
            return attachment.isEmpty() ? null : Notebook.write(attachment);
        }
    };

    public static NotebookData of(Player player) {
        return player.getData(KnowledgeModule.NOTEBOOK_DATA.get());
    }

    // ---- 记录

    public static boolean sawSubstance(ServerPlayer player, String substanceId) {
        return of(player).sawSubstance(substanceId);
    }

    public static boolean sawSubstance(ServerPlayer player, Substance substance) {
        return sawSubstance(player, substance.id());
    }

    /** 混合物里的每种物质都算见过。 */
    public static void sawSubstances(ServerPlayer player, Mixture mixture) {
        NotebookData data = of(player);
        for (Substance substance : mixture.components()) {
            data.sawSubstance(substance.id());
        }
    }

    /** 做过相关化验：这种物质的化学式从此可见。 */
    public static boolean learnFormula(ServerPlayer player, String substanceId) {
        return of(player).learnFormula(substanceId);
    }

    /** 性质栏添一条，propertyKey 是语言键。 */
    public static boolean noteProperty(ServerPlayer player, String substanceId, String propertyKey) {
        return of(player).noteProperty(substanceId, propertyKey);
    }

    public static boolean causedReaction(ServerPlayer player, String reactionId) {
        NotebookData data = of(player);
        boolean added = data.causedReaction(reactionId);
        if (added) {
            Reaction reaction = reaction(reactionId);
            if (reaction != null) {
                reaction.reactants().keySet().forEach(substance -> data.sawSubstance(substance.id()));
                reaction.products().keySet().forEach(substance -> data.sawSubstance(substance.id()));
            }
            if (!catalog().isEmpty()) {
                java.util.Set<String> wanted = new java.util.HashSet<>(catalog().keySet());
                wanted.removeAll(UNPERFORMABLE);
                if (data.reactions().containsAll(wanted)) {
                    Milestones.award(player, Milestones.FULL_TABLE);
                }
            }
        }
        return added;
    }

    public static boolean causedReaction(ServerPlayer player, Reaction reaction) {
        return causedReaction(player, reaction.id());
    }

    public static void logCharge(ServerPlayer player, NotebookData.Charge charge) {
        of(player).logCharge(charge);
    }

    /** 记下一个地点；新记下的同时交给地图标记接缝（compat.api.Sites），装了地图模组的玩家在地图上看得到。 */
    public static boolean markSite(ServerPlayer player, String type, BlockPos pos) {
        boolean added = of(player).markSite(new NotebookData.Site(type, player.level().dimension().location().toString(),
                pos.getX(), pos.getY(), pos.getZ()));
        if (added) {
            String kind = com.trtr.process.SiteKinds.ALL.contains(type) ? type : com.trtr.compat.api.Sites.ORE_SITE;
            com.trtr.compat.api.Sites.mark(player, pos, kind);
        }
        return added;
    }

    /** 记一条仪器读数。args 里以 # 开头的是语言键，用 | 分开的是并列的几项。 */
    public static void reading(ServerPlayer player, String instrument, String key, String... args) {
        reading(player, com.trtr.measure.Stamps.here(player.level(), player.blockPosition(), ""), instrument, key, args);
    }

    /** 同上，写明量的是哪一处。 */
    public static void reading(ServerPlayer player, NotebookData.Stamp stamp, String instrument, String key, String... args) {
        of(player).addReading(new NotebookData.Reading(instrument, key, List.of(args), stamp));
    }

    /** 记下一门做成过的手艺（docs/048）：写在本子上的，抄书人才抄得出。 */
    public static void wroteDown(ServerPlayer player, String deed, String text, List<String> books) {
        of(player).wroteDown(new NotebookData.Craft(deed, text, books));
    }

    // ---- 反应目录（显示方程式、"全表"进度用）

    /**
     * 不计入"全表"（electric/full_table）的反应：目录里有方程式可查，但玩家无法单独引发（docs/035 第 4 节补）。
     * 核对后只剩一条：爆后气是瓦斯爆炸缺氧那三成的副反应——它随主反应一起记（两条一起报），单列只是以防
     * 将来有人把两条拆开。设备补上后从这里拿掉。
     */
    public static final java.util.Set<String> UNPERFORMABLE = java.util.Set.of("firedamp_afterdamp");

    public static void registerReactions(Collection<Reaction> reactions) {
        List<Reaction> copy = List.copyOf(reactions);
        REACTIONS.add(() -> copy);
    }

    /** 目录在查询时才取，供登记得晚的模块（坩埚的反应表会被替换）使用。 */
    public static void registerReactions(Supplier<? extends Collection<Reaction>> reactions) {
        REACTIONS.add(reactions);
    }

    public static Map<String, Reaction> catalog() {
        Map<String, Reaction> all = new LinkedHashMap<>();
        for (Supplier<? extends Collection<Reaction>> source : REACTIONS) {
            for (Reaction reaction : source.get()) {
                all.putIfAbsent(reaction.id(), reaction);
            }
        }
        return all;
    }

    public static Reaction reaction(String id) {
        return catalog().get(id);
    }

    // ---- 文字

    private static Object renderArg(String arg) {
        if (arg.contains("|")) {
            MutableComponent joined = Component.empty();
            String[] parts = arg.split("\\|");
            for (int index = 0; index < parts.length; index++) {
                if (index > 0) joined.append(Component.translatable("describe.trtr.separator"));
                Object part = renderArg(parts[index]);
                joined.append(part instanceof Component component ? component : Component.literal(String.valueOf(part)));
            }
            return joined;
        }
        return arg.startsWith("#") ? Component.translatable(arg.substring(1)) : arg;
    }

    /** 把"键 + 参数"变成文字：# 开头的参数是语言键，| 分开的是并列的几项。 */
    public static MutableComponent render(String key, List<String> args) {
        return Component.translatable(key, args.stream().map(Notebook::renderArg).toArray());
    }

    // ---- 打开

    /** 把笔记本内容发给客户端并打开界面。 */
    public static void open(ServerPlayer player) {
        SubstanceNotes.fromReactions(of(player));
        PacketDistributor.sendToPlayer(player, new NotebookPayloads.Contents(write(of(player))));
    }

    // ---- 存取档

    private static ListTag strings(Collection<String> values) {
        ListTag list = new ListTag();
        values.forEach(value -> list.add(StringTag.valueOf(value)));
        return list;
    }

    private static List<String> strings(CompoundTag tag, String key) {
        List<String> values = new ArrayList<>();
        ListTag list = tag.getList(key, Tag.TAG_STRING);
        for (int index = 0; index < list.size(); index++) {
            values.add(list.getString(index));
        }
        return values;
    }

    public static CompoundTag write(NotebookData data) {
        CompoundTag tag = new CompoundTag();
        ListTag substances = new ListTag();
        for (String id : data.substances()) {
            CompoundTag entry = new CompoundTag();
            entry.putString("id", id);
            if (data.knowsFormula(id)) entry.putBoolean("formula", true);
            if (!data.propertiesOf(id).isEmpty()) entry.put("properties", strings(data.propertiesOf(id)));
            substances.add(entry);
        }
        tag.put("substances", substances);
        tag.put("reactions", strings(data.reactions()));
        ListTag charges = new ListTag();
        for (NotebookData.Charge charge : data.charges()) {
            CompoundTag entry = new CompoundTag();
            entry.putString("device", charge.device());
            CompoundTag amounts = new CompoundTag();
            charge.charge().forEach(amounts::putDouble);
            entry.put("charge", amounts);
            entry.putString("peak", charge.peakColour());
            entry.putInt("seconds", charge.seconds());
            entry.putString("product", charge.product());
            entry.putDouble("purity", charge.purityPercent());
            charges.add(entry);
        }
        tag.put("charges", charges);
        ListTag sheets = new ListTag();
        for (NotebookData.Sheet sheet : data.sheets()) {
            CompoundTag entry = new CompoundTag();
            entry.putString("device", sheet.device());
            entry.putInt("seconds", sheet.seconds());
            ListTag steps = new ListTag();
            for (NotebookData.Reading step : sheet.steps()) {
                CompoundTag one = new CompoundTag();
                one.putString("key", step.key());
                one.put("args", strings(step.args()));
                steps.add(one);
            }
            entry.put("steps", steps);
            sheets.add(entry);
        }
        tag.put("sheets", sheets);
        ListTag sites = new ListTag();
        for (NotebookData.Site site : data.sites()) {
            CompoundTag entry = new CompoundTag();
            entry.putString("type", site.type());
            entry.putString("dimension", site.dimension());
            entry.putIntArray("pos", new int[] {site.x(), site.y(), site.z()});
            sites.add(entry);
        }
        tag.put("sites", sites);
        ListTag readings = new ListTag();
        for (NotebookData.Reading reading : data.readings()) {
            CompoundTag entry = new CompoundTag();
            entry.putString("instrument", reading.instrument());
            entry.putString("key", reading.key());
            entry.put("args", strings(reading.args()));
            if (reading.stamp().known()) {
                entry.put("stamp", com.trtr.measure.Stamps.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, reading.stamp()).getOrThrow());
            }
            readings.add(entry);
        }
        tag.put("readings", readings);
        ListTag crafts = new ListTag();
        for (NotebookData.Craft craft : data.crafts()) {
            CompoundTag entry = new CompoundTag();
            entry.putString("id", craft.id());
            entry.putString("text", craft.text());
            entry.put("books", strings(craft.books()));
            crafts.add(entry);
        }
        tag.put("crafts", crafts);
        return tag;
    }

    public static NotebookData read(CompoundTag tag) {
        NotebookData data = new NotebookData();
        ListTag substances = tag.getList("substances", Tag.TAG_COMPOUND);
        for (int index = 0; index < substances.size(); index++) {
            CompoundTag entry = substances.getCompound(index);
            String id = entry.getString("id");
            data.sawSubstance(id);
            if (entry.getBoolean("formula")) data.learnFormula(id);
            strings(entry, "properties").forEach(property -> data.noteProperty(id, property));
        }
        strings(tag, "reactions").forEach(data::causedReaction);
        ListTag charges = tag.getList("charges", Tag.TAG_COMPOUND);
        for (int index = 0; index < charges.size(); index++) {
            CompoundTag entry = charges.getCompound(index);
            Map<String, Double> amounts = new LinkedHashMap<>();
            CompoundTag stored = entry.getCompound("charge");
            stored.getAllKeys().forEach(key -> amounts.put(key, stored.getDouble(key)));
            data.restoreCharge(new NotebookData.Charge(entry.getString("device"), amounts, entry.getString("peak"),
                    entry.getInt("seconds"), entry.getString("product"), entry.getDouble("purity")));
        }
        ListTag sheets = tag.getList("sheets", Tag.TAG_COMPOUND);
        for (int index = 0; index < sheets.size(); index++) {
            CompoundTag entry = sheets.getCompound(index);
            List<NotebookData.Reading> steps = new ArrayList<>();
            ListTag stored = entry.getList("steps", Tag.TAG_COMPOUND);
            for (int step = 0; step < stored.size(); step++) {
                steps.add(new NotebookData.Reading("", stored.getCompound(step).getString("key"), strings(stored.getCompound(step), "args")));
            }
            data.restoreSheet(new NotebookData.Sheet(entry.getString("device"), entry.getInt("seconds"), steps));
        }
        ListTag sites = tag.getList("sites", Tag.TAG_COMPOUND);
        for (int index = 0; index < sites.size(); index++) {
            CompoundTag entry = sites.getCompound(index);
            int[] pos = entry.getIntArray("pos");
            if (pos.length == 3) {
                data.restoreSite(new NotebookData.Site(entry.getString("type"), entry.getString("dimension"),
                        pos[0], pos[1], pos[2]));
            }
        }
        ListTag readings = tag.getList("readings", Tag.TAG_COMPOUND);
        for (int index = 0; index < readings.size(); index++) {
            CompoundTag entry = readings.getCompound(index);
            data.restoreReading(new NotebookData.Reading(entry.getString("instrument"), entry.getString("key"),
                    strings(entry, "args"), com.trtr.measure.Stamps.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, entry.getCompound("stamp"))
                            .result().orElse(NotebookData.Stamp.NONE)));
        }
        ListTag crafts = tag.getList("crafts", Tag.TAG_COMPOUND);
        for (int index = 0; index < crafts.size(); index++) {
            CompoundTag entry = crafts.getCompound(index);
            data.wroteDown(new NotebookData.Craft(entry.getString("id"), entry.getString("text"), strings(entry, "books")));
        }
        return data;
    }

    private Notebook() {}
}
