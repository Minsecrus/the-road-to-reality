package com.trtr.settler;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Predicate;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.logging.LogUtils;
import com.trtr.TRTR;
import com.trtr.knowledge.Milestones;
import com.trtr.knowledge.Notebook;
import com.trtr.process.Economy;
import com.trtr.process.ScribeRules;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.GrindstoneEvent;
import net.neoforged.neoforge.event.entity.player.AnvilRepairEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 哪本附魔书凭哪门手艺写得出来（docs/048）。全部是数据，{@code data/<命名空间>/trtr/scribe/*.json}：
 *
 * <pre>
 * { "deeds": { "temper": { "text": "deed.trtr.temper", "any": [ { "milestone": "iron/temper_colour" } ] } },
 *   "books": { "minecraft:sharpness": { "needs": ["temper"], "read_by": ["smith"] } } }
 * </pre>
 *
 * <ul>
 * <li>{@code deeds}：一件做成过的事，名字随便起，重名的盖过前面的。text 是语言键，没有译文就照原样显示。any 里满足一条就算：
 * {@code milestone} 进度树的节点（{@link Milestones}）、{@code advancement} 任何进度的 id、{@code item} 手里有过的东西（可以是 #标签）、
 * {@code trade} 亲手做过的行当（{@link Mastery}）、{@code reaction} 和 {@code substance} 笔记本里的条目。</li>
 * <li>{@code books}：附魔 → 要做成过的事（全部），以及学堂里哪几行的人照着它学得快。</li>
 * <li>{@code remove}：不让写的附魔。后读的文件盖过先读的。</li>
 * </ul>
 * 做成的那一刻记进玩家的笔记本，也记在存档里（{@link Mastery}），所以主人不在线，抄书人照样有得抄。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class ScribeBooks {
    public static final String DIRECTORY = "trtr/scribe";
    /** 修好过东西：没有物品作证，由下面几个事件记。 */
    public static final String REPAIR = "repair";
    private static final String RECORD = "deed:";

    public enum Kind { MILESTONE, ADVANCEMENT, ITEM, TRADE, REACTION, SUBSTANCE }

    public record Proof(Kind kind, String id, Predicate<ItemStack> item) {}

    public record Deed(String id, String text, List<Proof> any) {
        public Component name() {
            return Component.translatableWithFallback(text, text);
        }
    }

    public record Book(ResourceLocation enchantment, List<String> needs, Set<String> readBy) {}

    private static volatile Map<String, Deed> deeds = Map.of();
    private static volatile Map<ResourceLocation, Book> books = Map.of();

    public static Map<String, Deed> deeds() {
        return deeds;
    }

    public static Map<ResourceLocation, Book> books() {
        return books;
    }

    // ---- 附魔本身

    @org.jetbrains.annotations.Nullable
    public static Holder<Enchantment> enchantment(RegistryAccess registries, ResourceLocation id) {
        return registries.registryOrThrow(Registries.ENCHANTMENT).getHolder(ResourceKey.create(Registries.ENCHANTMENT, id)).orElse(null);
    }

    /** 每一级的 minCost，从第一级起。 */
    public static int[] costs(Holder<Enchantment> enchantment) {
        int[] costs = new int[enchantment.value().getMaxLevel()];
        for (int level = 1; level <= costs.length; level++) costs[level - 1] = enchantment.value().getMinCost(level);
        return costs;
    }

    public static ItemStack copy(Holder<Enchantment> enchantment, int level) {
        return EnchantedBookItem.createForEnchantment(new EnchantmentInstance(enchantment, level));
    }

    // ---- 做成过什么

    /** 这个聚落的主人和授权的人里，有谁做成过这件事。 */
    public static boolean done(ServerLevel level, Settlement settlement, String deed) {
        if (Mastery.has(level, settlement.owner(), RECORD + deed)) return true;
        for (UUID friend : settlement.authorised()) if (Mastery.has(level, friend, RECORD + deed)) return true;
        return false;
    }

    /** 写这本书还差哪几件事。 */
    public static List<String> missing(ServerLevel level, Settlement settlement, Book book) {
        return book.needs().stream().filter(deed -> !done(level, settlement, deed)).toList();
    }

    /** 不看证据，直接算他做成过全部这些事（展厅用）。 */
    public static void grantAll(ServerLevel level, UUID player) {
        deeds.keySet().forEach(deed -> Mastery.grant(level, player, RECORD + deed));
    }

    /** 看一遍这个玩家新做成了什么，记下来。平时每两秒一次；测试直接调用。返回新记下几件。 */
    public static int scan(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        List<Deed> fresh = new ArrayList<>();
        for (Deed deed : deeds.values()) {
            if (!Mastery.has(level, player.getUUID(), RECORD + deed.id()) && deed.any().stream().anyMatch(proof -> holds(player, proof))) fresh.add(deed);
        }
        if (fresh.isEmpty()) return 0;
        MutableComponent unlocked = Component.empty();
        for (Deed deed : fresh) {
            Mastery.grant(level, player.getUUID(), RECORD + deed.id());
            List<String> about = new ArrayList<>();
            for (Book book : books.values()) {
                Holder<Enchantment> enchantment = book.needs().contains(deed.id()) ? enchantment(level.registryAccess(), book.enchantment()) : null;
                if (enchantment == null) continue;
                Component name = enchantment.value().description();
                about.add(name.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents words ? "#" + words.getKey() : name.getString());
            }
            Notebook.wroteDown(player, deed.id(), deed.text(), about);
        }
        for (Book book : books.values()) {
            if (book.needs().stream().noneMatch(need -> fresh.stream().anyMatch(deed -> deed.id().equals(need)))
                    || !book.needs().stream().allMatch(need -> Mastery.has(level, player.getUUID(), RECORD + need))) continue;
            Holder<Enchantment> enchantment = enchantment(level.registryAccess(), book.enchantment());
            if (enchantment == null) continue;
            if (!unlocked.getSiblings().isEmpty()) unlocked.append(Component.translatable("message.trtr.list_comma"));
            unlocked.append(enchantment.value().description());
        }
        if (!unlocked.getSiblings().isEmpty() && SettlementData.get(level).all().stream().anyMatch(place -> place.canManage(player))) {
            player.sendSystemMessage(Component.translatable("message.trtr.scribe_learnt", unlocked));
        }
        return fresh.size();
    }

    private static boolean holds(ServerPlayer player, Proof proof) {
        return switch (proof.kind()) {
            case MILESTONE -> Milestones.has(player, proof.id());
            case ADVANCEMENT -> {
                ResourceLocation id = ResourceLocation.tryParse(proof.id());
                AdvancementHolder holder = id == null ? null : player.server.getAdvancements().get(id);
                yield holder != null && player.getAdvancements().getOrStartProgress(holder).isDone();
            }
            case ITEM -> {
                Inventory inventory = player.getInventory();
                boolean found = false;
                for (int slot = 0; slot < inventory.getContainerSize() && !found; slot++) {
                    ItemStack stack = inventory.getItem(slot);
                    found = !stack.isEmpty() && proof.item().test(stack);
                }
                yield found;
            }
            case TRADE -> Mastery.has(player.serverLevel(), player.getUUID(), proof.id());
            case REACTION -> Notebook.of(player).knowsReaction(proof.id());
            case SUBSTANCE -> Notebook.of(player).knowsSubstance(proof.id());
        };
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer) && !player.isSpectator()
                && player.tickCount % 40 == 20) {
            scan(player);
        }
    }

    // ---- 修好了一件用坏的东西：合成格、砂轮、铁砧

    @SubscribeEvent
    public static void onCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !event.getCrafting().isDamageableItem()) return;
        int same = 0;
        for (int slot = 0; slot < event.getInventory().getContainerSize(); slot++) {
            ItemStack part = event.getInventory().getItem(slot);
            if (part.isEmpty()) continue;
            if (!part.is(event.getCrafting().getItem())) return;
            same++;
        }
        if (same == 2) mended(player);
    }

    @SubscribeEvent
    public static void onGrindstone(GrindstoneEvent.OnTakeItem event) {
        if (!event.getTopItem().isEmpty() && !event.getBottomItem().isEmpty() && event.getPlayer() instanceof ServerPlayer player) mended(player);
    }

    @SubscribeEvent
    public static void onAnvil(AnvilRepairEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getLeft().isDamaged()
                && event.getOutput().getDamageValue() < event.getLeft().getDamageValue()) {
            mended(player);
        }
    }

    private static void mended(ServerPlayer player) {
        Mastery.grant(player.serverLevel(), player.getUUID(), REPAIR);
    }

    // ---- 书的用处：学堂里照着学，拿去卖

    /** 仓库里的附魔书讲的是哪几行的手艺：学堂里，这几行的徒弟照着书学得快一倍。 */
    public static Set<String> taught(ServerLevel level, Settlement settlement) {
        Set<String> trades = new HashSet<>();
        for (var handler : Store.handlers(level, settlement)) {
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                ItemStack stack = handler.getStackInSlot(slot);
                if (!stack.is(Items.ENCHANTED_BOOK)) continue;
                for (Holder<Enchantment> holder : stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY).keySet()) {
                    Book book = holder.unwrapKey().map(key -> books.get(key.location())).orElse(null);
                    if (book != null) trades.addAll(book.readBy());
                }
            }
        }
        return trades;
    }

    /**
     * 一本附魔书值多少：抄它的工（{@link ScribeRules#days}，不算书架省下的）按工价，加上纸、墨、皮。几个附魔合在一本里，工和纸墨相加。
     * 诅咒不值钱。所以书架多的聚落抄得快，卖同样的价，赚的就是书架。
     */
    public static double value(ItemStack stack, int civLevel) {
        Economy economy = Economy.global();
        double days = 0;
        int levels = 0;
        for (var entry : stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY).entrySet()) {
            if (entry.getKey().is(EnchantmentTags.CURSE)) continue;
            days += ScribeRules.days(entry.getKey().value().getMinCost(entry.getIntValue()));
            levels += entry.getIntValue();
        }
        if (levels == 0) return economy.baseValue("minecraft:book", civLevel);
        return days * ScribeRules.HOURS_PER_DAY * Economy.WAGE_PER_HOUR
                + levels * (ScribeRules.SHEETS_PER_LEVEL * economy.baseValue("minecraft:paper", civLevel)
                        + ScribeRules.INK_PER_LEVEL * economy.baseValue(Store.id(new ItemStack(SettlerModule.INK_STICK.get())), civLevel))
                + ScribeRules.BINDING * economy.baseValue("minecraft:leather", civLevel);
    }

    // ---- 读数据

    @SubscribeEvent
    public static void addReloadListener(AddReloadListenerEvent event) {
        event.addListener(new SimpleJsonResourceReloadListener(new Gson(), DIRECTORY) {
            @Override
            protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager resources, ProfilerFiller profiler) {
                Map<String, Deed> readDeeds = new LinkedHashMap<>();
                Map<ResourceLocation, Book> readBooks = new LinkedHashMap<>();
                for (Map.Entry<ResourceLocation, JsonElement> file : new TreeMap<>(files).entrySet()) {
                    try {
                        read(GsonHelper.convertToJsonObject(file.getValue(), "scribe"), readDeeds, readBooks);
                    } catch (RuntimeException error) {
                        LogUtils.getLogger().error("TRTR: bad scribe file {}", file.getKey(), error);
                    }
                }
                for (Book book : readBooks.values()) {
                    for (String need : book.needs()) {
                        if (!readDeeds.containsKey(need)) LogUtils.getLogger().error("TRTR: the book {} needs {}, which no scribe file describes", book.enchantment(), need);
                    }
                }
                deeds = java.util.Collections.unmodifiableMap(readDeeds);
                books = java.util.Collections.unmodifiableMap(readBooks);
                LogUtils.getLogger().info("TRTR: {} enchantments can be written down, by {} deeds", books.size(), deeds.size());
            }
        });
    }

    private static void read(JsonObject root, Map<String, Deed> deeds, Map<ResourceLocation, Book> books) {
        for (Map.Entry<String, JsonElement> entry : GsonHelper.getAsJsonObject(root, "deeds", new JsonObject()).entrySet()) {
            JsonObject json = GsonHelper.convertToJsonObject(entry.getValue(), entry.getKey());
            List<Proof> any = new ArrayList<>();
            for (JsonElement each : GsonHelper.getAsJsonArray(json, "any")) {
                for (Map.Entry<String, JsonElement> proof : GsonHelper.convertToJsonObject(each, "proof").entrySet()) {
                    any.add(proof(proof.getKey(), GsonHelper.convertToString(proof.getValue(), proof.getKey())));
                }
            }
            deeds.put(entry.getKey(), new Deed(entry.getKey(), GsonHelper.getAsString(json, "text"), List.copyOf(any)));
        }
        for (Map.Entry<String, JsonElement> entry : GsonHelper.getAsJsonObject(root, "books", new JsonObject()).entrySet()) {
            JsonObject json = GsonHelper.convertToJsonObject(entry.getValue(), entry.getKey());
            ResourceLocation id = ResourceLocation.parse(entry.getKey());
            books.put(id, new Book(id, strings(json, "needs"), new LinkedHashSet<>(strings(json, "read_by"))));
        }
        for (String gone : strings(root, "remove")) books.remove(ResourceLocation.parse(gone));
    }

    private static Proof proof(String kind, String id) {
        Kind of = Kind.valueOf(kind.toUpperCase(java.util.Locale.ROOT));
        if (of != Kind.ITEM) return new Proof(of, id, stack -> false);
        ResourceLocation name = ResourceLocation.parse(id.startsWith("#") ? id.substring(1) : id);
        if (id.startsWith("#")) {
            TagKey<net.minecraft.world.item.Item> tag = TagKey.create(Registries.ITEM, name);
            return new Proof(of, id, stack -> stack.is(tag));
        }
        if (!BuiltInRegistries.ITEM.containsKey(name)) LogUtils.getLogger().warn("TRTR: a scribe file names {}, which is no item here", name);
        return new Proof(of, id, stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(name));
    }

    private static List<String> strings(JsonObject json, String key) {
        List<String> values = new ArrayList<>();
        for (JsonElement each : GsonHelper.getAsJsonArray(json, key, new JsonArray())) values.add(GsonHelper.convertToString(each, key));
        return List.copyOf(values);
    }

    private ScribeBooks() {}
}
