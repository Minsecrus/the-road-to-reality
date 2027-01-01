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
        return mock(helper, "test-mock-player");
    }

    /** 名字不同的一个：一个世界里要放两个玩家时，报错的话里才分得清谁是谁。 */
    public static ServerPlayer mock(GameTestHelper helper, String name) {
        return leaves(helper, mock(helper.getLevel(), name));
    }

    /** 测试完了，成也好败也好，人都要走：留下来的玩家撑着一大片区块不卸载，把后面的测试也带坏。 */
    private static ServerPlayer leaves(GameTestHelper helper, ServerPlayer player) {
        helper.testInfo.addListener(new net.minecraft.gametest.framework.GameTestListener() {
            private void leave() {
                if (player.getServer().getPlayerList().getPlayer(player.getUUID()) == player) player.getServer().getPlayerList().remove(player);
            }

            @Override
            public void testStructureLoaded(net.minecraft.gametest.framework.GameTestInfo test) {}

            @Override
            public void testPassed(net.minecraft.gametest.framework.GameTestInfo test, net.minecraft.gametest.framework.GameTestRunner runner) {
                leave();
            }

            @Override
            public void testFailed(net.minecraft.gametest.framework.GameTestInfo test, net.minecraft.gametest.framework.GameTestRunner runner) {
                leave();
            }

            @Override
            public void testAddedForRerun(net.minecraft.gametest.framework.GameTestInfo old, net.minecraft.gametest.framework.GameTestInfo again, net.minecraft.gametest.framework.GameTestRunner runner) {}
        });
        return player;
    }

    /** 不经游戏测试：负载测量（{@link com.trtr.check.LoadCheck}）自己开服务器，手里没有 helper。 */
    public static ServerPlayer mock(net.minecraft.server.level.ServerLevel level) {
        return mock(level, "test-mock-player");
    }

    public static ServerPlayer mock(net.minecraft.server.level.ServerLevel level, String name) {
        return mock(level, name, true);
    }

    /** 生存模式的真玩家：会淋湿、会用掉材料、会掉东西。 */
    public static ServerPlayer survivor(GameTestHelper helper, String name) {
        ServerPlayer player = leaves(helper, mock(helper.getLevel(), name, false));
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        return player;
    }

    private static ServerPlayer mock(net.minecraft.server.level.ServerLevel level, String name, boolean creative) {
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
                return creative;
            }
        };
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        NetworkRegistry.configureMockConnection(connection);
        level.getServer().getPlayerList().placeNewPlayer(connection, player, cookie);
        return player;
    }

    private TestPlayers() {}
}
