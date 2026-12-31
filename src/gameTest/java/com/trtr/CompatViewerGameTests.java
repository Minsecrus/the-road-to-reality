package com.trtr;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.google.gson.JsonObject;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import com.google.gson.JsonParser;
import com.trtr.block.DryingRackBlock;
import com.trtr.compat.KnowledgeGate;
import com.trtr.compat.ViewerKnowledgePayload;
import com.trtr.compat.jade.DeviceStatus;
import com.trtr.compat.recipes.Arg;
import com.trtr.compat.recipes.Cond;
import com.trtr.compat.recipes.EntryText;
import com.trtr.compat.recipes.InfoGate;
import com.trtr.compat.recipes.ProcessCatalog;
import com.trtr.compat.recipes.ProcessCategory;
import com.trtr.compat.recipes.ProcessEntry;
import com.trtr.compat.recipes.Slot;
import com.trtr.compat.recipes.StackRef;
import com.trtr.compat.recipes.Stacks;
import com.trtr.compat.recipes.ViewerKnowledge;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 可选集成的描述层（docs/028）在专用服务器上的接线测试。这台服务器没有客户端类，也不要求装了 JEI、EMI、Jade：
 * 描述层能在这里建出来，就说明它没有碰客户端或查看器的类。信息闸门是全局状态，用完即复位。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class CompatViewerGameTests {
    /** 单独一批：这些测试会临时换掉全局的信息门槛，也不该改变别的模块的测试在默认批里的分组。 */
    private static final String BATCH = "compat_viewers";

    private static List<ProcessEntry> catalog(GameTestHelper helper) {
        return ProcessCatalog.build(helper.getLevel());
    }

    private static void keys(Component component, Set<String> into) {
        if (component.getContents() instanceof TranslatableContents contents) {
            // 带后备文字的键（反应名）允许没有译文，与笔记本的显示相同。
            if (contents.getFallback() == null) into.add(contents.getKey());
            for (Object arg : contents.getArgs()) {
                if (arg instanceof Component nested) keys(nested, into);
            }
        }
        component.getSiblings().forEach(sibling -> keys(sibling, into));
    }

    private static Set<String> keys(List<Component> lines) {
        Set<String> found = new HashSet<>();
        lines.forEach(line -> keys(line, found));
        return found;
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void everyCategoryBuildsOnTheServer(GameTestHelper helper) {
        List<ProcessEntry> entries = catalog(helper);
        Map<ProcessCategory, List<ProcessEntry>> grouped = ProcessCatalog.byCategory(entries);
        Set<String> ids = new HashSet<>();
        for (ProcessCategory category : ProcessCategory.values()) {
            helper.assertFalse(grouped.get(category).isEmpty(), "Category " + category + " has no entries");
            helper.assertFalse(Stacks.icon(category).isEmpty(), "Category " + category + " has no icon item");
            helper.assertTrue(Stacks.workstations(category).size() == category.workstations().size(),
                    "Category " + category + " names a workstation that is not a registered item: " + category.workstations());
        }
        StringBuilder counts = new StringBuilder();
        grouped.forEach((category, list) -> counts.append(category.key()).append('=').append(list.size()).append(' '));
        com.mojang.logging.LogUtils.getLogger().info("TRTR compat viewers: {} entries: {}", entries.size(), counts.toString().trim());
        for (ProcessEntry entry : entries) {
            String name = entry.category() + "/" + entry.id();
            helper.assertTrue(ids.add(name), "Duplicate entry " + name);
            helper.assertTrue(entry.id().matches("[a-z0-9_./-]+"), "Entry id is not usable in a resource location: " + name);
            helper.assertFalse(entry.conditions().isEmpty(), "Entry " + name + " has no conditions line");
            helper.assertTrue(entry.reactionId() != null || !entry.inputs().isEmpty(), "Entry " + name + " has no inputs");
            List<Slot> slots = new ArrayList<>(entry.inputs());
            slots.addAll(entry.outputs());
            for (Slot slot : slots) {
                helper.assertFalse(slot.options().isEmpty(), "Entry " + name + " has an empty slot");
                for (StackRef ref : slot.options()) {
                    ItemStack stack = Stacks.resolve(ref);
                    helper.assertFalse(stack.isEmpty(), "Entry " + name + " names an unknown item " + ref.itemId());
                    helper.assertTrue(Stacks.id(stack).equals(ref.itemId()), "Entry " + name + ": " + ref.itemId());
                }
            }
        }
        helper.succeed();
    }

    /** 每个语言键都要有英文和中文译文（生成脚本写的）；专用服务器上直接读资源文件核对。 */
    @GameTest(template = "empty", batch = BATCH)
    public static void everyLineHasATranslation(GameTestHelper helper) throws Exception {
        Set<String> used = new HashSet<>();
        for (ProcessCategory category : ProcessCategory.values()) {
            used.add(category.titleKey());
        }
        for (ProcessEntry entry : catalog(helper)) {
            for (Cond cond : entry.conditions()) {
                used.add(cond.translationKey());
                collect(cond.args(), used);
            }
            used.addAll(keys(EntryText.lines(entry, null)));
            try {
                InfoGate.set(null);
                used.addAll(keys(EntryText.lines(entry, null)));
            } finally {
                InfoGate.set(KnowledgeGate.INSTANCE);
            }
        }
        used.add(EntryText.EQUATION_UNKNOWN);
        for (String phase : List.of("unlit", "drying", "tarring", "charring", "sealed", "leaking")) {
            used.add("jade.trtr.heap." + phase);
        }
        for (String state : List.of("running", "strained", "stalled", "idle")) {
            used.add("jade.trtr.network." + state);
        }
        used.addAll(List.of("jade.trtr.temperature", "jade.trtr.blast", "jade.trtr.blast_hard", "jade.trtr.fire_fuel",
                "jade.trtr.structure_valid", "jade.trtr.structure_invalid", "jade.trtr.pot_empty", "jade.trtr.pot_melting",
                "jade.trtr.pot_ready"));
        for (int stage = 0; stage <= 3; stage++) {
            used.addAll(keys(List.of(DeviceStatus.stateLine(TRTRBlocks.DRYING_RACK.get().defaultBlockState()
                    .setValue(DryingRackBlock.STAGE, stage)))));
        }
        for (String locale : List.of("en_us", "zh_cn")) {
            JsonObject lang;
            try (var stream = TRTR.class.getResourceAsStream("/assets/trtr/lang/" + locale + ".json")) {
                helper.assertTrue(stream != null, "Language file " + locale + " is missing");
                lang = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            }
            for (String key : used) {
                boolean vanilla = key.startsWith("item.minecraft.") || key.startsWith("block.minecraft.");
                helper.assertTrue(vanilla || lang.has(key), "No " + locale + " translation for " + key);
            }
        }
        helper.succeed();
    }

    private static void collect(List<Arg> args, Set<String> into) {
        for (Arg arg : args) {
            if (arg instanceof Arg.Tr tr) {
                into.add(tr.key());
                collect(tr.args(), into);
            } else if (arg instanceof Arg.Join join) {
                into.add(join.separatorKey());
                collect(join.parts(), into);
            } else if (arg instanceof Arg.Temp temp) {
                into.add(temp.fallbackKey() != null ? temp.fallbackKey() : EntryText.fireKey(temp.kelvin()));
            }
        }
    }

    private static List<ProcessEntry> reactions(List<ProcessEntry> entries, Player player) {
        return ProcessCatalog.byCategory(ProcessCatalog.visible(entries, player)).get(ProcessCategory.REACTION);
    }

    /** 客户端一侧的摘要：包能编码解码，收到后本机的查询按它回答。 */
    @GameTest(template = "empty", batch = BATCH)
    public static void viewerKnowledgeTravelsAsAPayload(GameTestHelper helper) {
        Map<String, Boolean> known = Map.of("cupric_reduction", true, "lime_slaking", false);
        ByteBuf buffer = Unpooled.buffer();
        ViewerKnowledgePayload.STREAM_CODEC.encode(buffer, new ViewerKnowledgePayload(known));
        ViewerKnowledgePayload decoded = ViewerKnowledgePayload.STREAM_CODEC.decode(buffer);
        helper.assertTrue(decoded.reactions().equals(known), "Round trip: " + decoded.reactions());
        int[] refreshed = {0};
        InfoGate.addListener(() -> refreshed[0]++);
        try {
            ViewerKnowledge.receive(decoded.reactions());
            helper.assertTrue(refreshed[0] == 1, "Viewers are told to refresh");
            helper.assertTrue(ViewerKnowledge.knows("cupric_reduction") && ViewerKnowledge.equationVisible("cupric_reduction"), "Known");
            helper.assertTrue(ViewerKnowledge.knows("lime_slaking") && !ViewerKnowledge.equationVisible("lime_slaking"), "No equation");
            helper.assertFalse(ViewerKnowledge.knows("tin_reduction"), "Unknown reaction");
        } finally {
            ViewerKnowledge.receive(Map.of());
        }
        helper.succeed();
    }
}
