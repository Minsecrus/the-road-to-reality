package com.trtr.compat.recipes;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import com.trtr.chem.Heat;
import com.trtr.knowledge.Descriptor;
import com.trtr.process.Instrument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/**
 * 把条目的条件变成文字。温度和方程式在这里过 {@link InfoGate}：温度交给知识模块的
 * {@link Descriptor#fire}（没有测温手段只有火色词，火色卡给区间，温度计和高温计给数值），
 * 每次绘制时现问，所以玩家拿到仪器后不用重载查看器。
 */
public final class EntryText {
    /** 方程式还不能显示时的语言键。 */
    public static final String EQUATION_UNKNOWN = "compat.trtr.word.equation_unknown";

    /** 这位玩家此刻看一个条目时的信息层次。 */
    public record View(@Nullable Player player, Set<Instrument> instruments) {
        public static View of(@Nullable Player player) {
            return new View(player, InfoGate.get().instruments(player));
        }
    }

    public static Component title(ProcessCategory category) {
        return Component.translatable(category.titleKey());
    }

    public static List<Component> lines(ProcessEntry entry, @Nullable Player player) {
        View view = View.of(player);
        List<Component> lines = new ArrayList<>();
        for (Cond cond : entry.conditions()) {
            lines.add(line(cond, view));
        }
        return lines;
    }

    public static Component line(Cond cond, View view) {
        Object[] args = new Object[cond.args().size()];
        for (int i = 0; i < args.length; i++) {
            args[i] = arg(cond.args().get(i), view);
        }
        return Component.translatable(cond.translationKey(), args);
    }

    /** 温度在这些仪器下的呈现。 */
    public static Component temperature(double kelvin, @Nullable String fallbackKey, Set<Instrument> instruments) {
        Component word = Component.translatable(fallbackKey != null ? fallbackKey : fireKey(kelvin));
        return Descriptor.fire(instruments, kelvin, word);
    }

    public static String fireKey(double kelvin) {
        return "fire.trtr." + Heat.FireColor.of(kelvin).key();
    }

    private static Component arg(Arg arg, View view) {
        if (arg instanceof Arg.Num num) {
            return Component.literal(String.format(Locale.ROOT, "%." + num.decimals() + "f", num.value()));
        }
        if (arg instanceof Arg.Tr tr) {
            Object[] args = new Object[tr.args().size()];
            for (int i = 0; i < args.length; i++) {
                args[i] = arg(tr.args().get(i), view);
            }
            return Component.translatable(tr.key(), args);
        }
        if (arg instanceof Arg.Lit lit) {
            return Component.literal(lit.text());
        }
        if (arg instanceof Arg.Named named) {
            return Component.translatableWithFallback(named.key(), named.fallback());
        }
        if (arg instanceof Arg.Temp temp) {
            return temperature(temp.kelvin(), temp.fallbackKey(), view.instruments());
        }
        if (arg instanceof Arg.Equation equation) {
            return InfoGate.get().equationKnown(view.player(), equation.reactionId())
                    ? com.trtr.component.ChemText.equation(equation.text()) : Component.translatable(EQUATION_UNKNOWN);
        }
        Arg.Join join = (Arg.Join) arg;
        MutableComponent joined = Component.empty();
        for (int i = 0; i < join.parts().size(); i++) {
            if (i > 0) joined.append(Component.translatable(join.separatorKey()));
            joined.append(arg(join.parts().get(i), view));
        }
        return joined;
    }

    private EntryText() {}
}
