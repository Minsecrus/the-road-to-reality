package com.trtr.knowledge;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 炉况文字的扩展点：SmallFurnaceBlockEntity.fireColorText() 把火色词交给这里，登记的修饰器可以按
 * 看炉子的人手边的仪器把它换成温度区间或数值（docs/022 火色卡、高温计）。没有修饰器时原样返回。
 */
public final class StatusDecorators {
    public interface FireDecorator {
        /** 返回修饰后的文字；不管就原样返回 text。 */
        Component decorate(BlockEntity furnace, double temperatureK, Component text);
    }

    private static final List<FireDecorator> FIRE = new CopyOnWriteArrayList<>();

    public static void registerFire(FireDecorator decorator) {
        FIRE.add(decorator);
    }

    public static Component fireText(BlockEntity furnace, double temperatureK, Component colourWord) {
        Component text = colourWord;
        for (FireDecorator decorator : FIRE) {
            text = decorator.decorate(furnace, temperatureK, text);
        }
        return text;
    }

    private StatusDecorators() {}
}
