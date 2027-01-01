package com.trtr.scene.client;

import java.util.List;

import com.trtr.chem.Heat;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceTrial;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * 把试算（{@link FurnaceTrial}）说成话，只在按住查看键时出现（docs/022）。哪种炉子的界面都用这一份，各炉不同的只有能改什么。
 * 没接仪器，所以只说火色，不说温度。
 */
public final class TrialWords {
    /**
     * @param plan    试算的结果，IDLE 由炉子自己说
     * @param fragile 热着取出来会裂的东西，没有给 null
     * @param hotter  够不着火候时还能试的，cooler 是过了头时能试的：只列这座炉子此刻还没用上的
     */
    public static Component of(FurnaceTrial.Plan plan, Component fragile, List<Component> hotter, List<Component> cooler) {
        FurnaceTrial.Outcome outcome = plan.outcome();
        return switch (plan.state()) {
            case IDLE -> Component.empty();
            case READY -> fragile != null && outcome.coolAfter() > 0 ? say("ready_cool", time(outcome.firedAfter()), time(outcome.coolAfter()), fragile)
                    : say("ready", time(outcome.firedAfter()));
            case SHORT -> say("short", plan.missing(), fuel(plan.fuel()), time(outcome.firedAfter()));
            case TOO_COOL -> hotter.isEmpty() ? say("too_cool_at_best", glow(outcome.peakK())) : say("too_cool", glow(outcome.peakK()), fuel(plan.fuel()), either(hotter));
            case LONG -> say("long", glow(outcome.peakK()), fuel(plan.fuel()));
            case TOO_HOT -> say("too_hot", glow(outcome.peakK()), glow(plan.needs()[0]), either(cooler));
            case NO_AIR -> say("no_air");
            case BEYOND -> say("too_cool_at_best", glow(outcome.peakK()));
        };
    }

    public static Component glow(double kelvin) {
        return Component.translatable("fire.trtr." + Heat.FireColor.of(kelvin).key());
    }

    public static Component fuel(FurnaceFuel fuel) {
        return FurnaceBlockEntity.itemOf(fuel).getDescription();
    }

    /** 炉子一秒走一步，所以这是玩家等的秒数。 */
    public static Component time(int seconds) {
        int minutes = seconds / 60, rest = seconds % 60;
        return minutes == 0 ? say("seconds", Math.max(1, rest)) : rest == 0 ? say("minutes", minutes) : say("minutes_seconds", minutes, rest);
    }

    /** 甲、乙或丙。 */
    public static Component either(List<Component> choices) {
        MutableComponent line = Component.empty();
        for (int i = 0; i < choices.size(); i++) {
            if (i > 0) line.append(say(i == choices.size() - 1 ? "or" : "comma"));
            line.append(choices.get(i));
        }
        return line;
    }

    private static Component say(String key, Object... args) {
        return Component.translatable("trial.trtr." + key, args);
    }

    private TrialWords() {}
}
