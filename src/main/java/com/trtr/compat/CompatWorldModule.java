package com.trtr.compat;

import java.util.ArrayList;
import java.util.List;

import com.mojang.logging.LogUtils;
import com.trtr.compat.api.Climate;
import com.trtr.compat.api.MapMarkers;
import com.trtr.compat.kubejs.ScriptApi;
import com.trtr.compat.map.SiteMarkerNetwork;
import com.trtr.forge.ForgeEvents;
import com.trtr.module.Module;
import com.trtr.power.ChainPumpBlockEntity;
import com.trtr.power.SourceBlockEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;

/**
 * 可选模组接入（docs/029）：季节（Serene Seasons）、饰品栏（Curios）、地图（Xaero、JourneyMap）、脚本（KubeJS）。
 * 这里只做两件事：把已有玩法接到 com.trtr.compat.api 的接缝上；对装了的模组加载对应的实现类。
 * 第三方类型只出现在 com.trtr.compat.<模组> 包里，而且只有在该模组存在时才会被加载。
 */
@Module
public final class CompatWorldModule {
    public static final String SERENE_SEASONS = "sereneseasons";
    public static final String CURIOS = "curios";
    public static final String XAERO_MINIMAP = "xaerominimap";
    public static final String JOURNEYMAP = "journeymap";
    public static final String KUBEJS = "kubejs";

    private static final List<String> ACTIVE = new ArrayList<>();

    public static void init(IEventBus modBus) {
        // 水轮封冻、冷脆、风车阵风改为问接缝；默认实现与原先相同（群系冷到会下雪）。
        SourceBlockEntity.setFreezeTest(Climate::isFreezing);
        SourceBlockEntity.setWindFactor(Climate::windFactor);
        ForgeEvents.setColdTest(Climate::isFreezing);

        // 地图标记：服务端只管把地点发给客户端，客户端装了哪个地图模组就记到哪个里。
        modBus.addListener(SiteMarkerNetwork::register);
        MapMarkers.set(SiteMarkerNetwork.SERVICE);

        // 脚本接口本身不依赖 KubeJS；KubeJS 通过 kubejs.plugins.txt 自己找到插件类。
        ScriptApi.install();

        if (loaded(SERENE_SEASONS)) {
            com.trtr.compat.sereneseasons.SereneSeasonsCompat.install();
            // 链泵原先没有封冻；只有装了季节模组才会在冬季冻住露天的进水口。
            ChainPumpBlockEntity.setFreezeTest(com.trtr.compat.sereneseasons.SereneSeasonsCompat::surfaceWaterFrozen);
            ACTIVE.add(SERENE_SEASONS);
        }
        if (loaded(CURIOS)) {
            com.trtr.compat.curios.CuriosCompat.install();
            ACTIVE.add(CURIOS);
        }
        if (loaded(XAERO_MINIMAP)) ACTIVE.add(XAERO_MINIMAP);
        if (loaded(JOURNEYMAP)) ACTIVE.add(JOURNEYMAP);
        if (loaded(KUBEJS)) ACTIVE.add(KUBEJS);
        LogUtils.getLogger().info("TRTR: optional integrations active: {}", ACTIVE);
    }

    public static boolean loaded(String modId) {
        return ModList.get().isLoaded(modId);
    }

    /** 本次启动里生效的接入（模组 id）。 */
    public static List<String> active() {
        return List.copyOf(ACTIVE);
    }

    private CompatWorldModule() {}
}
