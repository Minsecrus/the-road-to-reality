package com.trtr;

import java.util.UUID;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/**
 * 测试用的模拟玩家（装着 Jade 跑时，原版 makeMockServerPlayerInLevel 的连接没有协商过
 * 任何自定义通道，Jade 在登录事件里发 jade:server_ping_v1 就抛"Payload ... may not be sent"）。
 * 这里在放进玩家列表之前用 NeoForge 的 {@link NetworkRegistry#configureMockConnection} 把连接配置成
 * "两端完全兼容"：登录事件里发什么包都收得下。
 */
public final class TestPlayers {
    public static ServerPlayer mock(GameTestHelper helper) {
        return mock(helper.getLevel(), "test-mock-player");
    }

    /** 名字不同的一个：一个世界里要放两个玩家时，报错的话里才分得清谁是谁。 */
    public static ServerPlayer mock(GameTestHelper helper, String name) {
        return mock(helper.getLevel(), name);
    }

    /** 不经游戏测试：负载测量（{@link com.trtr.check.LoadCheck}）自己开服务器，手里没有 helper。 */
    public static ServerPlayer mock(net.minecraft.server.level.ServerLevel level) {
        return mock(level, "test-mock-player");
    }

    public static ServerPlayer mock(net.minecraft.server.level.ServerLevel level, String name) {
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(
                new GameProfile(UUID.randomUUID(), name), false);
        ServerPlayer player = new ServerPlayer(level.getServer(), level,
                cookie.gameProfile(), cookie.clientInformation()) {
            @Override
            public boolean isSpectator() {
                return false;
            }

            @Override
            public boolean isCreative() {
                return true;
            }
        };
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        return player;
    }

    /** 刚出炉、烫手的东西搁在了地上（{@link com.trtr.forge.HotItems}）：当作戴着手套，把他身边的都捡起来，还是那么热。 */
    public static void pickUpHot(net.minecraft.world.entity.player.Player player) {
        for (var dropped : player.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, player.getBoundingBox().inflate(4),
                entity -> entity.isAlive() && entity.getItem().has(com.trtr.forge.ForgeComponents.TEMPERATURE.get()))) {
            if (player.getInventory().add(dropped.getItem().copy())) dropped.discard();
        }
    }

    private TestPlayers() {}
}
