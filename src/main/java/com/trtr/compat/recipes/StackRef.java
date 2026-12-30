package com.trtr.compat.recipes;

import com.trtr.chem.Mixture;

/**
 * 一叠物品的引用。纯规则给出的条目只有物品 id（可带成分）；接了游戏代码的条目把真实的物品叠放在 live 里
 * （类型是 ItemStack，这里写成 Object 以便本类不依赖 Minecraft，JUnit 可以直接加载）。
 */
public record StackRef(String itemId, int count, Mixture composition, Object live, com.trtr.chem.Solution solution) {
    public static StackRef of(String itemId, int count) {
        return new StackRef(itemId, count, null, null, null);
    }

    public static StackRef of(String itemId, int count, Mixture composition) {
        return new StackRef(itemId, count, composition, null, null);
    }

    public static StackRef live(String itemId, int count, Object stack) {
        return new StackRef(itemId, count, null, stack, null);
    }

    /** 一罐溶液（酸、碱液、盐水）。 */
    public static StackRef liquid(com.trtr.chem.Solution solution) {
        return new StackRef("trtr:glazed_jar", 1, null, null, solution);
    }
}
