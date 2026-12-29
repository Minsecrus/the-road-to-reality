package com.trtr;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.trtr.block.DryingRackBlock;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.chem.Heat;
import com.trtr.compat.jade.DeviceStatus;
import com.trtr.compat.recipes.Arg;
import com.trtr.compat.recipes.Cond;
import com.trtr.compat.recipes.EntryText;
import com.trtr.compat.recipes.InfoGate;
import com.trtr.compat.recipes.ProcessCatalog;
import com.trtr.compat.recipes.ProcessCategory;
import com.trtr.compat.recipes.ProcessEntry;
import com.trtr.compat.recipes.PureProcesses;
import com.trtr.compat.recipes.Slot;
import com.trtr.compat.recipes.StackRef;
import com.trtr.compat.recipes.Stacks;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.lime.KilnHearthBlockEntity;
import com.trtr.lime.LimeModule;
import com.trtr.mining.RockHardness;
import com.trtr.network.PowerSettlement;
import com.trtr.process.CharcoalHeap;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * 可选集成的描述层（docs/028）在专用服务器上的接线测试。这台服务器没有客户端类，也不要求装了 JEI、EMI、Jade：
 * 描述层能在这里建出来，就说明它没有碰客户端或查看器的类。信息闸门是全局状态，用完即复位。
 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class CompatViewerGameTests {
    private static final BlockPos POS = new BlockPos(3, 2, 3);

    private static List<ProcessEntry> catalog(GameTestHelper helper) {
        return ProcessCatalog.build(helper.getLevel());
    }

    private static FakePlayer player(GameTestHelper helper) {
        return new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "compat-test"));
    }

    /** 一个什么都不放行的闸门：读不到温度，一条反应也不认识（除了给定的那条）。 */
    private static InfoGate closedExcept(String knownReaction) {
        return new InfoGate() {
            @Override
            public boolean reactionKnown(Player player, String reactionId) {
                return reactionId.equals(knownReaction);
            }

            @Override
            public boolean showsTemperature(Player player) {
                return false;
            }
        };
    }

    private static void keys(Component component, Set<String> into) {
        if (component.getContents() instanceof TranslatableContents contents) {
            into.add(contents.getKey());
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

    @GameTest(template = "empty")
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

    /** 陶窑条目说"某温度以上变成某物"：拿同一件物品去问 KilnRecipes，那个温度必须给出同样的结果，低 2 K 则不行。 */
    @GameTest(template = "empty")
    public static void kilnEntriesAgreeWithKilnRecipes(GameTestHelper helper) {
        List<ProcessEntry> kiln = ProcessCatalog.byCategory(catalog(helper)).get(ProcessCategory.KILN);
        Set<String> inputs = new HashSet<>();
        for (ProcessEntry entry : kiln) {
            ItemStack input = Stacks.resolve(entry.inputs().get(0).options().get(0));
            ItemStack output = Stacks.resolve(entry.outputs().get(0).options().get(0));
            inputs.add(Stacks.id(input));
            helper.assertTrue(KilnRecipes.accepts(input), entry.id() + ": the kiln must accept the input");
            ItemStack fired = KilnRecipes.result(input, entry.temperatureK());
            helper.assertTrue(fired != null && ItemStack.matches(fired, output),
                    entry.id() + ": at " + entry.temperatureK() + " K the kiln gives " + fired + ", the entry says " + output);
            ItemStack cooler = KilnRecipes.result(input, entry.temperatureK() - 2);
            helper.assertTrue(cooler == null || !ItemStack.matches(cooler, output),
                    entry.id() + ": 2 K cooler must not give the same result");
        }
        for (String expected : List.of("minecraft:clay_ball", "trtr:raw_crucible", "trtr:raw_ingot_mold", "trtr:crushed_ore",
                "trtr:ore_concentrate", "trtr:copper_pickaxe_head", "trtr:raw_jar", "trtr:fireclay_ball",
                "trtr:raw_refractory_brick", "trtr:raw_crock")) {
            helper.assertTrue(inputs.contains(expected), "No kiln entry for " + expected + "; have " + inputs);
        }
        // The crucible needs stoneware heat, clay only earthenware heat: the entries must keep that order.
        double brick = kiln.stream().filter(e -> Stacks.id(Stacks.resolve(e.inputs().get(0).options().get(0))).equals("minecraft:clay_ball"))
                .findFirst().orElseThrow().temperatureK();
        double crucible = kiln.stream().filter(e -> Stacks.id(Stacks.resolve(e.inputs().get(0).options().get(0))).equals("trtr:raw_crucible"))
                .findFirst().orElseThrow().temperatureK();
        helper.assertTrue(crucible > brick, "Crucible " + crucible + " K must need more heat than brick " + brick + " K");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void limeEntriesAgreeWithTheKilnHearth(GameTestHelper helper) {
        List<ProcessEntry> lime = ProcessCatalog.byCategory(catalog(helper)).get(ProcessCategory.LIME);
        ProcessEntry burn = lime.stream().filter(entry -> entry.id().equals("burn_limestone")).findFirst().orElseThrow();
        ItemStack limestone = new ItemStack(LimeModule.LIMESTONE_ITEM.get());
        ItemStack burnt = KilnHearthBlockEntity.result(limestone, burn.temperatureK());
        helper.assertTrue(burnt != null && burnt.is(LimeModule.QUICKLIME.get()), "Limestone burns to quicklime at the stated heat");
        helper.assertTrue(KilnHearthBlockEntity.result(limestone, burn.temperatureK() - 2) == null, "Not 2 K cooler");
        helper.assertTrue(Stacks.resolve(burn.outputs().get(0).options().get(0)).is(LimeModule.QUICKLIME.get()), "Entry output");
        helper.assertTrue(lime.stream().anyMatch(entry -> entry.id().equals("slake_aged")
                && Stacks.resolve(entry.outputs().get(0).options().get(0)).is(LimeModule.LIME_PUTTY.get())), "Aged putty entry");
        helper.assertTrue(lime.stream().anyMatch(entry -> entry.id().startsWith("mortar_")), "Mortar entries");
        helper.succeed();
    }

    /** 纯规则那一半里写死的两个参照值，必须与游戏里的常数相同。 */
    @GameTest(template = "empty")
    public static void referenceValuesMatchTheGame(GameTestHelper helper) {
        helper.assertTrue(PureProcesses.INGOT_MOL == Compositions.INGOT_MOL, "Ingot size");
        helper.assertTrue(PureProcesses.INGOT_MOL == TRTRItems.CastShape.INGOT.metalMol(), "Ingot mould size");
        double stone = RockHardness.of(Blocks.STONE.defaultBlockState(), helper.getLevel(), helper.absolutePos(POS));
        helper.assertTrue(Math.abs(stone - PureProcesses.REFERENCE_ROCK_HARDNESS) < 1e-9, "Stone hardness is " + stone);
        helper.assertTrue(Compositions.of(new ItemStack(Items.CHARCOAL)).totalMoles() == CharcoalHeap.CHARCOAL_PIECE_MOL,
                "A charcoal piece carries the carbon the crucible examples assume");
        helper.succeed();
    }

    /** 每个语言键都要有英文和中文译文（生成脚本写的）；专用服务器上直接读资源文件核对。 */
    @GameTest(template = "empty")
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
        }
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
                into.add(temp.fallbackKey() != null ? temp.fallbackKey() : "fire.trtr." + Heat.FireColor.of(temp.kelvin()).key());
            }
        }
    }

    @GameTest(template = "empty")
    public static void infoGateHidesReactionsAndTemperatures(GameTestHelper helper) {
        List<ProcessEntry> entries = catalog(helper);
        FakePlayer player = player(helper);
        ProcessEntry brick = ProcessCatalog.byCategory(entries).get(ProcessCategory.KILN).get(0);
        try {
            helper.assertTrue(ProcessCatalog.visible(entries, player).size() == entries.size(), "The default gate shows everything");
            helper.assertTrue(keys(EntryText.lines(brick, player)).contains("compat.trtr.temp.kelvin"), "Default gate shows kelvin");

            InfoGate.set(closedExcept("cupric_reduction"));
            List<ProcessEntry> shown = ProcessCatalog.visible(entries, player);
            List<ProcessEntry> reactions = ProcessCatalog.byCategory(shown).get(ProcessCategory.REACTION);
            helper.assertTrue(reactions.size() == 1 && reactions.get(0).reactionId().equals("cupric_reduction"),
                    "Only the recorded reaction is listed, got " + reactions.stream().map(ProcessEntry::id).toList());
            helper.assertTrue(shown.size() == entries.size() - ProcessCatalog.byCategory(entries).get(ProcessCategory.REACTION).size() + 1,
                    "Only reactions are filtered");
            for (ProcessEntry entry : shown) {
                Set<String> keys = keys(EntryText.lines(entry, player));
                helper.assertFalse(keys.contains("compat.trtr.temp.kelvin"), entry.id() + " leaks a temperature in kelvin");
            }
            Set<String> words = keys(EntryText.lines(brick, player));
            helper.assertTrue(words.stream().anyMatch(key -> key.startsWith("fire.trtr.")), "A fire colour stands in for the number: " + words);
        } finally {
            InfoGate.set(null);
        }
        helper.assertTrue(InfoGate.get() == InfoGate.PERMISSIVE, "Gate restored");
        helper.succeed();
    }

    /** Jade 的文字由 DeviceStatus 在服务端生成；这里不经过 Jade 直接调用它。 */
    @GameTest(template = "empty")
    public static void deviceStatusGatesNumbers(GameTestHelper helper) {
        helper.setBlock(POS, TRTRBlocks.KILN.get());
        KilnBlockEntity kiln = helper.getBlockEntity(POS);
        FakePlayer player = player(helper);
        try {
            Set<String> open = keys(DeviceStatus.lines(kiln, player));
            helper.assertTrue(open.contains("message.trtr.kiln_status"), "The action-bar status line is shown: " + open);
            helper.assertTrue(open.contains("jade.trtr.temperature") && open.contains("compat.trtr.temp.kelvin"),
                    "With an instrument the temperature is shown: " + open);
            InfoGate.set(closedExcept(""));
            Set<String> closed = keys(DeviceStatus.lines(kiln, player));
            helper.assertTrue(closed.contains("message.trtr.kiln_status"), "Status line stays");
            helper.assertFalse(closed.contains("jade.trtr.temperature") || closed.contains("compat.trtr.temp.kelvin"),
                    "Without an instrument no number is sent: " + closed);
        } finally {
            InfoGate.set(null);
        }
        helper.assertTrue(DeviceStatus.heapPhase(false, 0).equals("unlit"), "Unlit stack");
        helper.assertTrue(DeviceStatus.heapPhase(true, 0).equals("drying"), "Fresh fire");
        helper.assertTrue(DeviceStatus.heapPhase(true, CharcoalHeap.STEPS / 2).equals("tarring"), "Half way");
        helper.assertTrue(DeviceStatus.heapPhase(true, CharcoalHeap.STEPS - 1).equals("charring"), "Last step");
        helper.assertTrue(DeviceStatus.networkState(PowerSettlement.Result.IDLE).equals("idle"), "No power");
        helper.assertTrue(DeviceStatus.networkState(new PowerSettlement.Result(100, 400, 400, 0, 0)).equals("stalled"), "Stalled");
        helper.assertTrue(DeviceStatus.networkState(new PowerSettlement.Result(400, 100, 100, 0, 1)).equals("running"), "Running");
        helper.assertTrue(DeviceStatus.stateLine(Blocks.STONE.defaultBlockState()) == null, "Unknown blocks get no line");
        helper.succeed();
    }
}
