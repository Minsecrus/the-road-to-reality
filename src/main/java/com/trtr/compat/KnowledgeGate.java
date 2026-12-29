package com.trtr.compat;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.trtr.chem.Reaction;
import com.trtr.compat.recipes.InfoGate;
import com.trtr.compat.recipes.PureProcesses;
import com.trtr.compat.recipes.ViewerKnowledge;
import com.trtr.knowledge.Descriptor;
import com.trtr.knowledge.Notebook;
import com.trtr.process.Instrument;
import com.trtr.process.NotebookData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;

/**
 * 查看器的信息门槛接到知识模块（docs/022 一、六）：
 * 反应看笔记本（服务端直接读玩家的笔记本，客户端读 {@link ViewerKnowledge} 里同步来的摘要）；
 * 仪器用 {@link Descriptor#instruments}（背包里或 4 格内，两端各算各的）。没有玩家时什么都不透露。
 */
public final class KnowledgeGate implements InfoGate {
    public static final KnowledgeGate INSTANCE = new KnowledgeGate();

    @Override
    public boolean reactionKnown(@Nullable Player player, String reactionId) {
        if (player instanceof ServerPlayer server) {
            return Notebook.of(server).knowsReaction(reactionId);
        }
        return player != null && ViewerKnowledge.knows(reactionId);
    }

    @Override
    public boolean equationKnown(@Nullable Player player, String reactionId) {
        if (player instanceof ServerPlayer server) {
            NotebookData data = Notebook.of(server);
            return data.knowsReaction(reactionId) && equationVisible(data, reactionId);
        }
        return player != null && ViewerKnowledge.equationVisible(reactionId);
    }

    @Override
    public Set<Instrument> instruments(@Nullable Player player) {
        return Descriptor.instruments(player);
    }

    /** 与笔记本界面同一条规则：反应两边每种物质的化学式都已知，方程式才显示。 */
    public static boolean equationVisible(NotebookData data, String reactionId) {
        Reaction reaction = reaction(reactionId);
        if (reaction == null) {
            return false;
        }
        List<String> substances = new ArrayList<>();
        reaction.reactants().keySet().forEach(substance -> substances.add(substance.id()));
        reaction.products().keySet().forEach(substance -> substances.add(substance.id()));
        return data.equationVisible(substances);
    }

    @Nullable
    private static Reaction reaction(String id) {
        Reaction known = Notebook.reaction(id);
        if (known != null) {
            return known;
        }
        for (Reaction reaction : PureProcesses.allReactions()) {
            if (reaction.id().equals(id)) return reaction;
        }
        return null;
    }

    private KnowledgeGate() {}
}
