package com.trtr.compat.journeymap;

import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.IClientPlugin;

/**
 * JourneyMap 按注解找到并实例化这个类；本模组自己从不加载它。
 * 两个注解都写：新版 JourneyMap 认 common 包里的，旧版认 client 包里的（已弃用）。
 */
@SuppressWarnings("removal")
@journeymap.api.v2.common.JourneyMapPlugin(apiVersion = "2.0.0")
@journeymap.api.v2.client.JourneyMapPlugin(apiVersion = "2.0.0")
public final class TrtrJourneyMapPlugin implements IClientPlugin {
    @Override
    public String getModId() {
        return "trtr";
    }

    @Override
    public void initialize(IClientAPI api) {
        JourneyMapWaypoints.api = api;
    }
}
