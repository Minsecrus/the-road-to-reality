package com.trtr.cold;

import java.util.Locale;

import com.trtr.process.Refrigeration;
import net.minecraft.util.StringRepresentable;

/**
 * 膨胀阀挡位的方块状态值。规则层（{@link Refrigeration.Setting}）不依赖 Minecraft，这里只是它在方块状态里的样子。
 */
public enum ValveSetting implements StringRepresentable {
    CHILL, BRINE, FREEZE;

    public Refrigeration.Setting rule() {
        return Refrigeration.Setting.valueOf(name());
    }

    public double evaporatingK() {
        return rule().evaporatingK();
    }

    public ValveSetting next() {
        return values()[(ordinal() + 1) % values().length];
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    @Override
    public String getSerializedName() {
        return key();
    }
}
