package com.trtr.check;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.arms.SteelCrossbowItem;
import com.trtr.arms.SteelStock;
import com.trtr.arms.SuitItem;
import com.trtr.chem.CopperAlloy;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Notation;
import com.trtr.chem.TRTRSubstances;
import com.trtr.compat.recipes.EntryText;
import com.trtr.compat.recipes.InfoGate;
import com.trtr.compat.recipes.ProcessCatalog;
import com.trtr.compat.recipes.ProcessCategory;
import com.trtr.compat.recipes.ProcessEntry;
import com.trtr.compat.recipes.PureProcesses;
import com.trtr.compat.recipes.Slot;
import com.trtr.compat.recipes.Stacks;
import com.trtr.component.Compositions;
import com.trtr.crafting.ToolAssemblyRecipe;
import com.trtr.forge.IronToolAssemblyRecipe;
import com.trtr.forge.ToolKind;
import com.trtr.knowledge.Notebook;
import com.trtr.mining.RockHardness;
import com.trtr.process.ArmsRules;
import com.trtr.process.Forging;
import com.trtr.process.ScribeRules;
import com.trtr.settler.ScribeBooks;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Blocks;

/**
 * 给玩家 wiki（docs/briefs/wiki.md）导出要在游戏里才能求值的东西：物品的名字和提示、全部工艺条目、反应的方程式、
 * 标签内容。文字写成语言键加参数，由 scripts/export_wiki.py 配上中文。查看器按玩家的知识隐藏的内容这里全部放开。
 */
public final class WikiDump {
    public static final String FILE_NAME = "trtr-wiki-dump.json";

    public static void write(MinecraftServer server, Path folder) throws IOException {
        InfoGate before = InfoGate.get();
        JsonObject root = new JsonObject();
        try {
            InfoGate.set(InfoGate.PERMISSIVE);
            root.add("items", items(server));
            root.add("processes", processes(server));
        } finally {
            InfoGate.set(before);
        }
        root.add("reactions", reactions());
        root.add("books", books(server));
        root.add("stats", stats(server));
        root.add("item_tags", tags());
        Files.writeString(folder.resolve(FILE_NAME), new GsonBuilder().disableHtmlEscaping().create().toJson(root), StandardCharsets.UTF_8);
    }

    private static JsonObject items(MinecraftServer server) {
        JsonObject items = new JsonObject();
        for (Item item : BuiltInRegistries.ITEM) {
            var id = BuiltInRegistries.ITEM.getKey(item);
            if (!id.getNamespace().equals(TRTR.MODID)) continue;
            ItemStack stack = new ItemStack(item);
            JsonObject entry = new JsonObject();
            entry.add("name", text(stack.getHoverName()));
            JsonArray lines = new JsonArray();
            List<Component> tooltip = stack.getTooltipLines(Item.TooltipContext.of(server.registryAccess()), null, TooltipFlag.NORMAL);
            for (Component line : tooltip.subList(Math.min(1, tooltip.size()), tooltip.size())) lines.add(text(line));
            entry.add("tooltip", lines);
            items.add(id.toString(), entry);
        }
        return items;
    }

    private static JsonArray processes(MinecraftServer server) {
        JsonArray list = new JsonArray();
        EntryText.View view = EntryText.View.of(null);
        for (ProcessEntry entry : ProcessCatalog.build(server.getRecipeManager(), server.registryAccess())) {
            JsonObject json = new JsonObject();
            json.addProperty("category", entry.category().key());
            json.addProperty("id", entry.id());
            if (entry.reactionId() != null) json.addProperty("reaction", entry.reactionId());
            json.add("in", slots(entry.inputs()));
            json.add("out", slots(entry.outputs()));
            JsonArray conditions = new JsonArray();
            entry.conditions().forEach(cond -> {
                JsonObject line = text(EntryText.line(cond, view));
                line.addProperty("cond", cond.key());
                conditions.add(line);
            });
            json.add("conditions", conditions);
            list.add(json);
        }
        for (ProcessCategory category : ProcessCategory.values()) {
            JsonObject json = new JsonObject();
            json.addProperty("station_of", category.key());
            JsonArray stations = new JsonArray();
            category.workstations().forEach(stations::add);
            json.add("stations", stations);
            list.add(json);
        }
        return list;
    }

    private static JsonArray slots(List<Slot> slots) {
        JsonArray list = new JsonArray();
        for (Slot slot : slots) {
            // A liquor is shown in a jar in the game; on a page it would read as if the jar were the thing made.
            if (slot.options().stream().anyMatch(ref -> ref.solution() != null)) continue;
            JsonArray options = new JsonArray();
            for (ItemStack stack : Stacks.resolve(slot)) {
                JsonObject option = new JsonObject();
                option.addProperty("id", Stacks.id(stack));
                option.addProperty("count", stack.getCount());
                option.add("name", text(stack.getHoverName()));
                options.add(option);
            }
            list.add(options);
        }
        return list;
    }

    private static JsonObject reactions() {
        JsonObject all = new JsonObject();
        java.util.Map<String, com.trtr.chem.Reaction> found = new java.util.TreeMap<>(Notebook.catalog());
        PureProcesses.allReactions().forEach(reaction -> found.putIfAbsent(reaction.id(), reaction));
        found.forEach((id, reaction) -> all.addProperty(id, Notation.equation(reaction)));
        return all;
    }

    /** 抄书人写得出的书（docs/048）：附魔的名字，要做成过的事，每一级要几架书，书架满了抄最高一级要几天，学堂里谁照着学。 */
    private static JsonArray books(MinecraftServer server) {
        JsonArray list = new JsonArray();
        for (ScribeBooks.Book book : ScribeBooks.books().values()) {
            var enchantment = ScribeBooks.enchantment(server.registryAccess(), book.enchantment());
            if (enchantment == null) continue;
            JsonObject json = new JsonObject();
            json.add("name", text(enchantment.value().description()));
            JsonArray deeds = new JsonArray();
            book.needs().forEach(need -> deeds.add(text(ScribeBooks.deeds().get(need).name())));
            json.add("deeds", deeds);
            JsonArray shelves = new JsonArray();
            int[] costs = ScribeBooks.costs(enchantment);
            for (int cost : costs) shelves.add(ScribeRules.shelves(cost));
            json.add("shelves", shelves);
            json.addProperty("days", ScribeRules.days(costs[costs.length - 1]) / ScribeRules.speed(ScribeRules.FULL_LIBRARY));
            JsonArray readers = new JsonArray();
            book.readBy().forEach(trade -> readers.add(text(Component.translatable("profession.trtr." + trade))));
            json.add("read_by", readers);
            list.add(json);
        }
        return list;
    }

    /**
     * 工具、兵器、盔甲的数（docs/047）：真做出一件来，读它身上的。铁家伙按常用的几种料各做一件，热处理都做对；
     * 铜的按锻满算。只有一种做法的就一行。
     */
    private static JsonObject stats(MinecraftServer server) {
        var user = net.neoforged.neoforge.common.util.FakePlayerFactory.getMinecraft(server.overworld());
        JsonObject all = new JsonObject();
        for (Item item : BuiltInRegistries.ITEM) {
            if (!BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(TRTR.MODID)) continue;
            boolean counts = item instanceof net.minecraft.world.item.TieredItem || item instanceof net.minecraft.world.item.ArmorItem
                    || item instanceof net.minecraft.world.item.ProjectileWeaponItem || item instanceof net.minecraft.world.item.ShieldItem
                    || ToolKind.ofTool(new ItemStack(item)) != null;
            if (!counts) continue;
            JsonArray rows = new JsonArray();
            for (ItemStack stack : finished(item)) rows.add(stats(stack, user));
            all.add(BuiltInRegistries.ITEM.getKey(item).toString(), rows);
        }
        return all;
    }

    private static List<ItemStack> finished(Item item) {
        ToolKind kind = ToolKind.ofTool(new ItemStack(item));
        if (kind != null) {
            List<String> grades = switch (kind) {
                case SWORD, KNIFE -> List.of("wrought", "steel", "spring", "high_speed");
                case SPEAR, CROSSBOW -> List.of("wrought", "steel", "spring");
                case PICKAXE, AXE -> List.of("wrought", "steel", "alloy", "high_speed");
                case SHOVEL -> List.of("wrought", "steel", "alloy", "manganese");
                case HOE -> List.of("wrought", "steel", "alloy");
                default -> List.of("wrought", "steel");
            };
            return grades.stream().map(grade -> IronToolAssemblyRecipe.finish(new ItemStack(item), SteelStock.treated(kind.head(), grade, 2 * Forging.BAR_MOL))).toList();
        }
        if (TRTRItems.isCopperTool(new ItemStack(item))) {
            Mixture copper = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 20);
            Mixture bronze = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 18.9).plus(TRTRSubstances.TIN, 1.1);
            return java.util.stream.Stream.of(copper, bronze).map(metal -> ToolAssemblyRecipe.finish(new ItemStack(item), metal, 5)).toList();
        }
        ItemStack one = new ItemStack(item);
        if (item instanceof com.trtr.arms.ChainsawItem) { // without petrol it cuts nothing
            com.trtr.arms.ChainsawItem.setFuel(one, Mixture.of(Heat.AMBIENT_K, com.trtr.chem.Oils.OCTANE, 100 * com.trtr.chem.Oils.OCTANE.density() / com.trtr.chem.Oils.OCTANE.molarMass()));
        }
        return List.of(one);
    }

    private static JsonObject stats(ItemStack stack, net.minecraft.world.entity.LivingEntity user) {
        JsonObject row = new JsonObject();
        row.add("name", text(stack.getHoverName()));
        java.util.Map<Object, Double> held = new java.util.HashMap<>();
        var slot = stack.getItem() instanceof net.minecraft.world.item.ArmorItem armour ? armour.getEquipmentSlot() : net.minecraft.world.entity.EquipmentSlot.MAINHAND;
        stack.forEachModifier(slot, (attribute, modifier) -> held.merge(attribute.value(), modifier.amount(), Double::sum));
        if (stack.getItem() instanceof SteelCrossbowItem bow) {
            row.addProperty("bolt", (double) Math.round(bow.averageDamage(stack)));
            row.addProperty("span", bow.spanTicks(stack, user) / 20.0);
        } else if (held.containsKey(Attributes.ATTACK_DAMAGE.value())) {
            row.addProperty("damage", 1 + held.get(Attributes.ATTACK_DAMAGE.value()));
            row.addProperty("rate", 4 + held.getOrDefault(Attributes.ATTACK_SPEED.value(), 0.0));
        }
        if (held.containsKey(Attributes.ENTITY_INTERACTION_RANGE.value())) row.addProperty("reach", held.get(Attributes.ENTITY_INTERACTION_RANGE.value()));
        var works = stack.getItem() instanceof net.minecraft.world.item.PickaxeItem ? Blocks.STONE : stack.getItem() instanceof net.minecraft.world.item.AxeItem ? Blocks.OAK_LOG
                : stack.getItem() instanceof net.minecraft.world.item.ShovelItem ? Blocks.DIRT : null;
        if (works != null) {
            if (works == Blocks.STONE) row.addProperty("hardness", RockHardness.ofTool(stack));
            double speed = stack.getDestroySpeed(works.defaultBlockState()) * RockHardness.speedFactor(stack);
            if (TRTRItems.isCopperTool(stack)) speed *= CopperAlloy.speed(Compositions.of(stack), Compositions.workHardening(stack)) / CopperAlloy.COPPER_BASE_SPEED;
            row.addProperty("dig", speed);
        }
        if (held.containsKey(Attributes.ARMOR.value())) {
            row.addProperty("armour", held.get(Attributes.ARMOR.value()));
            row.addProperty("toughness", held.getOrDefault(Attributes.ARMOR_TOUGHNESS.value(), 0.0));
            row.addProperty("slowing", -100 * held.getOrDefault(Attributes.MOVEMENT_SPEED.value(), 0.0));
        }
        if (stack.getItem() instanceof SuitItem suit) {
            ArmsRules.Suit[] alone = new ArmsRules.Suit[4];
            alone[suit.piece()] = suit.suit();
            row.addProperty("absorbs", 100 * ArmsRules.absorbed(alone, false));
            row.addProperty("absorbs_blast", 100 * ArmsRules.absorbed(alone, true));
        }
        row.addProperty("life", stack.getMaxDamage());
        return row;
    }

    private static JsonObject tags() {
        JsonObject tags = new JsonObject();
        BuiltInRegistries.ITEM.getTags().forEach(pair -> {
            JsonArray members = new JsonArray();
            pair.getSecond().forEach(holder -> members.add(BuiltInRegistries.ITEM.getKey(holder.value()).toString()));
            tags.add(pair.getFirst().location().toString(), members);
        });
        return tags;
    }

    /** {"k": 语言键, "a": [参数], "f": 没有译文时的文字} 或 {"s": 原文}，附带的后续文字在 "x"。 */
    private static JsonObject text(Component component) {
        JsonObject json = new JsonObject();
        if (component.getContents() instanceof TranslatableContents translatable) {
            json.addProperty("k", translatable.getKey());
            if (translatable.getFallback() != null) json.addProperty("f", translatable.getFallback());
            JsonArray args = new JsonArray();
            for (Object arg : translatable.getArgs()) args.add(arg instanceof Component inner ? text(inner) : plain(arg));
            if (!args.isEmpty()) json.add("a", args);
        } else {
            json.addProperty("s", component.getContents() instanceof PlainTextContents words ? words.text() : component.plainCopy().getString());
        }
        if (!component.getSiblings().isEmpty()) {
            JsonArray more = new JsonArray();
            component.getSiblings().forEach(sibling -> more.add(text(sibling)));
            json.add("x", more);
        }
        return json;
    }

    private static JsonElement plain(Object arg) {
        JsonObject json = new JsonObject();
        json.add("s", new JsonPrimitive(String.valueOf(arg)));
        return json;
    }

    private WikiDump() {}
}
