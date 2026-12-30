package com.trtr.knowledge;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.trtr.chem.Element;
import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.Substance;
import com.trtr.process.Describing;
import com.trtr.process.NotebookData;
import net.minecraft.network.chat.Component;

/**
 * 笔记本的性质栏（docs/022 四："性质栏随观察逐条填上"）：从玩家引发过的反应和做过的焰色检验推出。
 * 一条性质存成"语言键 TAB 参数……"；参数写法同仪器读数（# 开头是语言键）。
 */
public final class SubstanceNotes {
    private static final String SEPARATOR = "\t";
    private static final Set<String> ACIDS = Set.of("sulfuric_acid", "hydrochloric_acid", "nitric_acid");
    private static final Set<String> REDUCERS = Set.of("carbon", "carbon_monoxide", "hydrogen");
    /** 自己不记性质的：到处都是的空气和水、还原剂和酸本身。 */
    private static final Set<String> AGENTS = Set.of("oxygen", "water", "carbon_dioxide", "nitrogen");
    /** 低于这个温度就算常温。 */
    private static final double WARM_K = 350;

    /** 按笔记本里已有的反应补齐性质；重复的不会再记。打开笔记本时调用，旧存档也补得上。 */
    static void fromReactions(NotebookData data) {
        var catalog = Notebook.catalog();
        for (String id : data.reactions()) {
            Reaction reaction = catalog.get(id);
            if (reaction != null) fromReaction(data, reaction);
        }
    }

    private static void fromReaction(NotebookData data, Reaction reaction) {
        Set<String> reactants = reaction.reactants().keySet().stream().map(Substance::id).collect(Collectors.toSet());
        double minimum = reaction.condition().minTempK();
        String kelvin = String.valueOf(Math.round(minimum / 10) * 10);
        for (String id : reactants) {
            if (AGENTS.contains(id) || ACIDS.contains(id) || REDUCERS.contains(id) && reactants.size() > 1 && !reactants.contains("oxygen")) continue;
            String acid = reactants.stream().filter(ACIDS::contains).findFirst().orElse(null);
            String reducer = reactants.stream().filter(REDUCERS::contains).findFirst().orElse(null);
            if (reactants.size() == 1) {
                if (minimum > WARM_K) note(data, id, "decomposes", kelvin);
            } else if (acid != null) {
                note(data, id, "dissolves", "#substance.trtr." + acid);
            } else if (reactants.contains("oxygen")) {
                if (minimum > WARM_K) note(data, id, "burns", kelvin); else note(data, id, "tarnishes");
            } else if (reducer != null && !REDUCERS.contains(id)) {
                String metal = products(reaction).stream().filter(product -> product.formula().atoms().size() == 1
                        && Describing.isMetal(product.formula().atoms().keySet().iterator().next().name())).map(Substance::id).findFirst().orElse(null);
                if (metal != null) note(data, id, "reduced", "#substance.trtr." + reducer, kelvin, "#substance.trtr." + metal);
            } else if (reactants.contains("water") && minimum <= 373) {
                String product = products(reaction).stream().map(Substance::id).filter(other -> !AGENTS.contains(other)).findFirst().orElse(null);
                if (product != null) note(data, id, "with_water", "#substance.trtr." + product);
            }
        }
    }

    private static List<Substance> products(Reaction reaction) {
        return List.copyOf(reaction.products().keySet());
    }

    /** 焰色检验之后：样品里只有一种元素显色时，含它的物质都记下焰色（几种混着分不清是谁的）。 */
    static void fromFlame(NotebookData data, Mixture sample) {
        List<Element> coloured = new ArrayList<>();
        for (var entry : InstrumentItem.elements(sample)) {
            if (Describing.flameColour(entry.getKey().name()) != null) coloured.add(entry.getKey());
        }
        if (coloured.size() != 1) return;
        for (Substance substance : sample.components()) {
            if (substance.formula().atoms().containsKey(coloured.getFirst())) {
                note(data, substance.id(), "flame", "#flame.trtr." + Describing.flameColour(coloured.getFirst().name()));
            }
        }
    }

    private static void note(NotebookData data, String id, String property, String... args) {
        data.noteProperty(id, "property.trtr." + property + (args.length == 0 ? "" : SEPARATOR + String.join(SEPARATOR, args)));
    }

    /** 一条性质的文字。 */
    public static Component text(String property) {
        String[] parts = property.split(SEPARATOR);
        return Notebook.render(parts[0], List.of(parts).subList(1, parts.length));
    }

    private SubstanceNotes() {}
}
