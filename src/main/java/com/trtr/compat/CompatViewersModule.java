package com.trtr.compat;

import com.trtr.compat.recipes.InfoGate;
import com.trtr.module.Module;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;

/**
 * 查看器联动（docs/028）：JEI、EMI、Jade。三个插件各由对应模组自己的注解发现机制加载，这里不引用它们，
 * 只做与查看器无关的两件事：把信息门槛接到知识模块；把玩家笔记本里的反应摘要同步给他自己的客户端。
 * 三个模组都不装时，这两件事照做，没有别的影响。
 */
@Module
public final class CompatViewersModule {
    public static final String JEI = "jei";
    public static final String EMI = "emi";
    public static final String JADE = "jade";

    public static void init(IEventBus modBus) {
        InfoGate.set(KnowledgeGate.INSTANCE);
        modBus.addListener(ViewerKnowledgeSync::register);
        NeoForge.EVENT_BUS.addListener(ViewerKnowledgeSync::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(ViewerKnowledgeSync::onLogin);
    }

    private CompatViewersModule() {}
}
