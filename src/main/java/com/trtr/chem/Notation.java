package com.trtr.chem;

import java.util.Map;

/**
 * 化学式和方程式的书写（docs/022）：下标、结晶水的点、反应箭头、气体与沉淀的箭头。只管给人看的文字，
 * 数据、存档和配平检查仍用 {@link Formula#toString()} 的 ASCII 写法。
 * 带条件的箭头在字体 trtr:chem 里另有字形（component.ChemText）；用别的字体显示时退回成普通的长箭头。
 */
public final class Notation {
    /** 常温就能进行。 */
    public static final char ARROW = '\u2192';
    /** 要加热（箭头上有 △）。 */
    public static final char ARROW_HEAT = '\u27F6';
    /** 要催化剂。 */
    public static final char ARROW_CATALYST = '\u27FF';
    /** 要催化剂并加热。 */
    public static final char ARROW_CATALYST_HEAT = '\u27F9';

    /** 高于水的沸点才算"加热"。 */
    private static final double HEATED_K = 373;
    private static final double ROOM_K = 298;
    private static final String WATER = "(H2O)";
    /** 催化剂由设备管、没写进反应条件的（接触法：铂或五氧化二钒都行）。 */
    private static final java.util.Set<String> DEVICE_CATALYST = java.util.Set.of("contact_oxidation");

    /** Na2B4O7(H2O)10 → Na₂B₄O₇·10H₂O。 */
    public static String formula(Formula formula) {
        String text = formula.toString();
        int water = text.lastIndexOf(WATER);
        String count = water > 0 ? text.substring(water + WATER.length()) : "";
        if (water > 0 && count.chars().allMatch(Character::isDigit)) {
            return subscripts(text.substring(0, water)) + "\u00B7" + count + "H\u2082O";
        }
        return subscripts(text);
    }

    private static String subscripts(String text) {
        StringBuilder out = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            out.append(c >= '0' && c <= '9' ? (char) ('\u2080' + (c - '0')) : c);
        }
        return out.toString();
    }

    public static String equation(Reaction reaction) {
        StringBuilder out = new StringBuilder();
        side(out, reaction.reactants(), null);
        out.append(' ').append(arrow(reaction)).append(' ');
        side(out, reaction.products(), reaction);
        return out.toString();
    }

    public static char arrow(Reaction reaction) {
        boolean heat = reaction.condition().minTempK() > HEATED_K;
        if (reaction.condition().catalyst() != null || DEVICE_CATALYST.contains(reaction.id())) {
            return heat ? ARROW_CATALYST_HEAT : ARROW_CATALYST;
        }
        return heat ? ARROW_HEAT : ARROW;
    }

    private static void side(StringBuilder out, Map<Substance, Integer> terms, Reaction producedBy) {
        boolean first = true;
        for (Map.Entry<Substance, Integer> term : terms.entrySet()) {
            if (!first) out.append(" + ");
            first = false;
            if (term.getValue() != 1) out.append(term.getValue());
            out.append(formula(term.getKey().formula()));
            if (producedBy != null) out.append(leaves(term.getKey(), producedBy));
        }
    }

    /** 反应物里没有气体时气体产物标 ↑；澄清的溶液里析出的固体标 ↓。 */
    private static String leaves(Substance product, Reaction reaction) {
        if (gas(product)) {
            return reaction.reactants().keySet().stream().noneMatch(Notation::gas) ? "\u2191" : "";
        }
        boolean fromSolution = reaction.condition().minTempK() <= HEATED_K
                && reaction.reactants().keySet().stream().anyMatch(Solubility::isSoluble)
                && reaction.reactants().keySet().stream().allMatch(s -> Solubility.isSoluble(s) || !solid(s));
        return fromSolution && solid(product) && !Solubility.isSoluble(product) && !salt(product) ? "\u2193" : "";
    }

    /** 硝酸盐、氯化物、次氯酸盐当作可溶（溶解度表没有列全），不标沉淀。 */
    private static boolean salt(Substance substance) {
        var atoms = substance.formula().atoms();
        return atoms.containsKey(Element.CL) || atoms.containsKey(Element.N);
    }

    private static boolean gas(Substance substance) {
        return substance.phaseAt(ROOM_K) == Substance.Phase.GAS;
    }

    private static boolean solid(Substance substance) {
        return substance.phaseAt(ROOM_K) == Substance.Phase.SOLID;
    }

    private Notation() {}
}
