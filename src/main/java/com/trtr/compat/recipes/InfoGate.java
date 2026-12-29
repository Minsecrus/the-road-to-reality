package com.trtr.compat.recipes;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import com.trtr.process.Instrument;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/**
 * 查看器能向玩家透露多少（docs/022 一、六）。默认全部放行（单元测试、没有知识模块时）；
 * {@code compat.CompatViewersModule} 在启动时用 {@link #set} 换成按笔记本、按手边仪器判断的实现。
 * JEI、EMI、Jade 的显示都只问这个接口。
 *
 * player 在服务端是被询问的那位玩家，在客户端是本机玩家；查看器在没有玩家时（预加载）传 null。
 */
public interface InfoGate {
    /** 这条反应是否已记进这位玩家的笔记本。"反应"类别只列出返回 true 的。 */
    boolean reactionKnown(@Nullable Player player, String reactionId);

    /** 这条反应的方程式能否显示：与笔记本同一条规则，两边物质的化学式都已知才行。 */
    boolean equationKnown(@Nullable Player player, String reactionId);

    /** 这位玩家手边的仪器。温度按它呈现：没有测温手段只有火色词，火色卡给区间，温度计和高温计给数值。 */
    Set<Instrument> instruments(@Nullable Player player);

    InfoGate PERMISSIVE = new InfoGate() {
        private final Set<Instrument> all = Set.copyOf(EnumSet.allOf(Instrument.class));

        @Override
        public boolean reactionKnown(@Nullable Player player, String reactionId) {
            return true;
        }

        @Override
        public boolean equationKnown(@Nullable Player player, String reactionId) {
            return true;
        }

        @Override
        public Set<Instrument> instruments(@Nullable Player player) {
            return all;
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

    /** 玩家的知识变了（记下了新反应）：让已经打开的查看器补上新条目。在客户端线程调用。 */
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
