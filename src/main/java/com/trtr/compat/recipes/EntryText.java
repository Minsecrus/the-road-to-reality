package com.trtr.compat.recipes;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.jetbrains.annotations.Nullable;

import com.trtr.chem.Heat;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;

/**
 * 把条目的条件变成文字。温度在这里过 {@link InfoGate}：读不到数值的玩家看到火色词（docs/022 二），
 * 每次绘制时现问，所以玩家拿到仪器后不用重载查看器。
 */
public final class EntryText {
    public static Component title(ProcessCategory category) {
        return Component.translatable(category.titleKey());
    }

    public static List<Component> lines(ProcessEntry entry, @Nullable Player player) {
        boolean numbers = InfoGate.get().showsTemperature(player);
        List<Component> lines = new ArrayList<>();
        for (Cond cond : entry.conditions()) {
            lines.add(line(cond, numbers));
        }
        return lines;
    }

    public static Component line(Cond cond, boolean showTemperature) {
        Object[] args = new Object[cond.args().size()];
        for (int i = 0; i < args.length; i++) {
            args[i] = arg(cond.args().get(i), showTemperature);
        }
        return Component.translatable(cond.translationKey(), args);
    }

    public static Component temperature(double kelvin, @Nullable String fallbackKey, boolean showTemperature) {
        if (showTemperature) {
            return Component.translatable("compat.trtr.temp.kelvin", String.valueOf(Math.round(kelvin)));
        }
        return Component.translatable(fallbackKey != null ? fallbackKey : "fire.trtr." + Heat.FireColor.of(kelvin).key());
    }

    private static Component arg(Arg arg, boolean showTemperature) {
        if (arg instanceof Arg.Num num) {
            return Component.literal(String.format(Locale.ROOT, "%." + num.decimals() + "f", num.value()));
        }
        if (arg instanceof Arg.Tr tr) {
            Object[] args = new Object[tr.args().size()];
            for (int i = 0; i < args.length; i++) {
                args[i] = arg(tr.args().get(i), showTemperature);
            }
            return Component.translatable(tr.key(), args);
        }
        if (arg instanceof Arg.Lit lit) {
            return Component.literal(lit.text());
        }
        if (arg instanceof Arg.Temp temp) {
            return temperature(temp.kelvin(), temp.fallbackKey(), showTemperature);
        }
        Arg.Join join = (Arg.Join) arg;
        MutableComponent joined = Component.empty();
        for (int i = 0; i < join.parts().size(); i++) {
            if (i > 0) joined.append(Component.translatable(join.separatorKey()));
            joined.append(arg(join.parts().get(i), showTemperature));
        }
        return joined;
    }

    private EntryText() {}
}
