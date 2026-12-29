package com.trtr.compat.recipes;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.jetbrains.annotations.Nullable;

import net.minecraft.world.entity.player.Player;

/**
 * 查看器能向玩家透露多少（docs/022 一、六）。默认全部放行；知识模块用 {@link #set} 换成按笔记本、
 * 按仪器判断的实现。JEI、EMI、Jade 的显示都只问这个接口，不直接依赖知识模块。
 *
 * player 在服务端是被询问的那位玩家，在客户端是本机玩家；查看器在没有玩家时（预加载）传 null。
 */
public interface InfoGate {
    /** 这条反应是否已记进这位玩家的笔记本。"反应"类别只列出返回 true 的。 */
    boolean reactionKnown(@Nullable Player player, String reactionId);

    /** 这位玩家此刻能否读到温度数值（有火色卡、测温锥之类）。否则只显示火色词。 */
    boolean showsTemperature(@Nullable Player player);

    InfoGate PERMISSIVE = new InfoGate() {
        @Override
        public boolean reactionKnown(@Nullable Player player, String reactionId) {
            return true;
        }

        @Override
        public boolean showsTemperature(@Nullable Player player) {
            return true;
        }
    };

    static InfoGate get() {
        return Holder.gate;
    }

    /** 换上新的判断；传 null 恢复全部放行。 */
    static void set(@Nullable InfoGate gate) {
        Holder.gate = gate == null ? PERMISSIVE : gate;
        changed();
    }

    /** 玩家的知识变了（记下了新反应、拿到了仪器）：让已经打开的查看器补上新条目。在客户端线程调用。 */
    static void changed() {
        for (Runnable listener : Holder.LISTENERS) {
            listener.run();
        }
    }

    /** 查看器插件登记自己的刷新动作。 */
    static void addListener(Runnable listener) {
        Holder.LISTENERS.add(listener);
    }

    final class Holder {
        private static volatile InfoGate gate = PERMISSIVE;
        private static final List<Runnable> LISTENERS = new CopyOnWriteArrayList<>();

        private Holder() {}
    }
}
