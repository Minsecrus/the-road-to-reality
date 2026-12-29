package com.trtr.compat.recipes;

import java.util.List;

/** 条件文字里的一个参数。温度单独成类：没有测温手段的玩家只看到火色（docs/022 一）。 */
public sealed interface Arg {
    /** 数量、时间这类玩家数得出来的数。 */
    record Num(double value, int decimals) implements Arg {}

    /** 一个语言键，可带参数。 */
    record Tr(String key, List<Arg> args) implements Arg {
        public Tr {
            args = List.copyOf(args);
        }
    }

    /** 原样文字（化学式、反应 id）。 */
    record Lit(String text) implements Arg {}

    /** 温度（K）。fallbackKey 为 null 时，看不到数值的玩家看到对应的火色词；否则看到这个语言键。 */
    record Temp(double kelvin, String fallbackKey) implements Arg {}

    /** 若干参数连起来，中间夹着语言键 separatorKey 的文字。 */
    record Join(List<Arg> parts, String separatorKey) implements Arg {
        public Join {
            parts = List.copyOf(parts);
        }
    }

    static Arg num(double value) {
        return new Num(value, 0);
    }

    static Arg num(double value, int decimals) {
        return new Num(value, decimals);
    }

    static Arg tr(String key, Arg... args) {
        return new Tr(key, List.of(args));
    }

    static Arg lit(String text) {
        return new Lit(text);
    }

    static Arg temp(double kelvin) {
        return new Temp(kelvin, null);
    }

    static Arg temp(double kelvin, String fallbackKey) {
        return new Temp(kelvin, fallbackKey);
    }
}
