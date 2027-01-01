package com.trtr.knowledge;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.trtr.TRTRComponents;
import com.trtr.component.Composition;
import com.trtr.haulage.Carried;
import com.trtr.process.Describing;
import com.trtr.process.Describing.Phrase;
import com.trtr.process.InfoLevel;
import com.trtr.process.Instrument;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * 描述器（docs/022 一）：所有带成分的物品都存着完整数据，玩家看到哪一层由这里统一决定。
 *
 * <pre>
 * InfoLevel level = Descriptor.level(player);          // 只看手边仪器
 * InfoLevel level = Descriptor.level(player, stack);   // 再算上这叠物品是否化验过
 * </pre>
 */
public final class Descriptor {
    /** 炉况里找"看炉子的人"的距离。 */
    public static final double VIEWER_RANGE = 6;

    private static final ThreadLocal<Player> VIEWER = new ThreadLocal<>();

    /** 玩家手边的仪器（背包里或 4 格内）。player 为 null 时没有仪器。 */
    public static Set<Instrument> instruments(Player player) {
        return player == null ? Set.of() : InstrumentReach.of(player);
    }

    /** 玩家凭手边仪器能达到的层次：描述、比较或测量。 */
    public static InfoLevel level(Player player) {
        return Describing.level(instruments(player), false);
    }

    /** 玩家对这叠物品能达到的层次；化验过的直接是分析。 */
    public static InfoLevel level(Player player, ItemStack stack) {
        return Describing.level(instruments(player), assayed(stack));
    }

    /** 这个玩家背包里那架天平的质量（docs/022 三：精度随制造质量）；没有带着（靠化验台的那架）按标准。 */
    public static Describing.Quality balanceQuality(Player player) {
        if (player == null) return Describing.Quality.STANDARD;
        Container carried = Carried.of(player);
        for (int slot = 0; slot < carried.getContainerSize(); slot++) {
            ItemStack stack = carried.getItem(slot);
            if (stack.getItem() instanceof InstrumentItem item && item.instrument() == Instrument.BALANCE) {
                return InstrumentItem.quality(stack);
            }
        }
        return Describing.Quality.STANDARD;
    }

    public static boolean assayed(ItemStack stack) {
        return Boolean.TRUE.equals(stack.get(KnowledgeModule.ASSAY.get()));
    }

    /** 正在看提示的玩家（由本模块的提示事件在最早的优先级记下）；不在提示事件里时为 null。 */
    public static Player viewer() {
        return VIEWER.get();
    }

    static void setViewer(Player player) {
        if (player == null) {
            VIEWER.remove();
        } else {
            VIEWER.set(player);
        }
    }

    /** 成分在该层次下的文字行。 */
    public static List<Component> composition(Composition composition, InfoLevel level) {
        List<Component> lines = new ArrayList<>();
        for (Phrase phrase : Describing.composition(composition.amounts(), level, balanceQuality(viewer()))) {
            lines.add(render(phrase).withStyle(ChatFormatting.DARK_AQUA));
        }
        return lines;
    }

    /** 物品成分在玩家当前层次下的文字行；没有成分组件时为空。 */
    public static List<Component> describe(ItemStack stack, Player player) {
        Composition composition = stack.get(TRTRComponents.COMPOSITION.get());
        if (composition == null || composition.isEmpty()) {
            return List.of();
        }
        return composition(composition, level(player, stack));
    }

    /** MaterialTooltips 按住 Shift 时调用：把成分行加到提示末尾，层次取正在看提示的玩家的。 */
    public static void appendComposition(ItemStack stack, List<Component> lines) {
        lines.addAll(describe(stack, viewer()));
    }

    /** 炉温的呈现：没有仪器是火色词，火色卡给区间，温度计和高温计给数值。 */
    public static Component fire(Set<Instrument> reach, double temperatureK, Component colourWord) {
        Describing.FireReading reading = Describing.fire(temperatureK, reach);
        return switch (reading.kind()) {
            case COLOUR -> colourWord;
            case RANGE -> Component.translatable("fire.trtr.range", colourWord, reading.lowK(), reading.highK());
            case EXACT -> Component.translatable("fire.trtr.exact", colourWord, reading.lowK());
        };
    }

    /** 登记给 StatusDecorators 的修饰器：按离炉子最近的玩家手边的仪器改写火色。 */
    static Component decorateFire(BlockEntity furnace, double temperatureK, Component text) {
        if (furnace.getLevel() == null) {
            return text;
        }
        Player viewer = furnace.getLevel().getNearestPlayer(furnace.getBlockPos().getX() + 0.5,
                furnace.getBlockPos().getY() + 0.5, furnace.getBlockPos().getZ() + 0.5, VIEWER_RANGE, false);
        return viewer == null ? text : fire(instruments(viewer), temperatureK, text);
    }

    /** 把规则层给出的"语言键 + 参数"变成界面文字。 */
    public static MutableComponent render(Phrase phrase) {
        List<Object> args = new ArrayList<>();
        for (Object arg : phrase.args()) {
            args.add(arg instanceof Phrase nested ? render(nested) : arg);
        }
        if (phrase.key().equals(Describing.JOIN)) {
            MutableComponent joined = Component.empty();
            for (int index = 0; index < args.size(); index++) {
                if (index > 0) {
                    joined.append(Component.translatable("describe.trtr.separator"));
                }
                Object part = args.get(index);
                joined.append(part instanceof Component component ? component : Component.literal(String.valueOf(part)));
            }
            return joined;
        }
        return Component.translatable(phrase.key(), args.toArray());
    }

    private Descriptor() {}
}
