package com.trtr.compat.recipes;

import java.util.List;

/** 一行条件文字：语言键 compat.trtr.cond.&lt;key&gt; 加参数。 */
public record Cond(String key, List<Arg> args) {
    public Cond {
        args = List.copyOf(args);
    }

    public static Cond of(String key, Arg... args) {
        return new Cond(key, List.of(args));
    }

    public String translationKey() {
        return "compat.trtr.cond." + key;
    }
}
