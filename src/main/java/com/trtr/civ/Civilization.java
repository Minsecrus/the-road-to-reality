package com.trtr.civ;

import com.trtr.process.CivLedger;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;

/**
 * 文明等级的对外接口（docs/021 一、六）。全部方法只能在服务端线程调用。
 *
 * <ul>
 * <li>世界内容（战利品、生物掉落、结构）用 {@link #level(ServerLevel)}：全服最高等级。</li>
 * <li>针对某个玩家的内容（移民、行商、职业上限）用 {@link #level(ServerPlayer)}：
 * 规则 {@code trtrCivTeamScope} 开启时是他所在队伍的等级，否则与全服相同。</li>
 * <li>工艺模块在条件达成时调用 {@link #reach}；重复调用没有副作用。</li>
 * </ul>
 */
public final class Civilization {
    /** 世界内容用的等级：全部范围里的最高值。 */
    public static int level(ServerLevel level) {
        return level(level.getServer());
    }

    public static int level(MinecraftServer server) {
        return CivSavedData.get(server).ledger().worldLevel();
    }

    /** 这个玩家所属范围的等级。 */
    public static int level(ServerPlayer player) {
        return level(player.server, scopeOf(player));
    }

    /** 某个范围（队伍名，或空串表示全服）的生效等级。 */
    public static int level(MinecraftServer server, String scope) {
        return CivSavedData.get(server).ledger().level(scope, CivModule.teamScoped(server));
    }

    /** 等级名称，如"青铜"。 */
    public static Component levelName(int level) {
        return Component.translatable("civ.trtr.level." + CivLedger.clamp(level));
    }

    /**
     * 全服范围达成一个里程碑。没有具体玩家可归属时用它（例如机器自己运转起来）。
     *
     * @return 等级是否因此升高
     */
    public static boolean reach(ServerLevel level, Milestone milestone) {
        return reach(level.getServer(), CivLedger.SERVER, milestone);
    }

    /** 某个玩家达成一个里程碑：记在他的队伍名下（不分队伍时就是全服）。 */
    public static boolean reach(ServerPlayer player, Milestone milestone) {
        return reach(player.server, scopeOf(player), milestone);
    }

    public static boolean reach(MinecraftServer server, String scope, Milestone milestone) {
        CivSavedData data = CivSavedData.get(server);
        CivLedger ledger = data.ledger();
        boolean teamScoped = CivModule.teamScoped(server);
        String target = teamScoped ? scope : CivLedger.SERVER;
        int before = ledger.level(target, teamScoped);
        int worldBefore = ledger.worldLevel();
        if (!ledger.raise(target, milestone.level(), teamScoped)) {
            return false;
        }
        data.setDirty();
        changed(server, target, before, ledger.level(target, teamScoped), worldBefore, ledger.worldLevel(), milestone);
        return true;
    }

    /**
     * 管理员设置等级（命令 {@code /trtr civ set}）。{@code scope} 为空串表示全服。
     *
     * @return 设置前的等级
     */
    public static int set(MinecraftServer server, String scope, int level) {
        CivSavedData data = CivSavedData.get(server);
        CivLedger ledger = data.ledger();
        boolean teamScoped = CivModule.teamScoped(server);
        String target = teamScoped ? scope : CivLedger.SERVER;
        int worldBefore = ledger.worldLevel();
        int before = ledger.set(target, level, teamScoped);
        int after = ledger.level(target, teamScoped);
        data.setDirty();
        if (after != before || ledger.worldLevel() != worldBefore) {
            NeoForge.EVENT_BUS.post(new CivilizationEvent.LevelChanged(server, target, before, after, worldBefore,
                    ledger.worldLevel(), null));
        }
        return before;
    }

    /** 玩家所属的范围：分队伍且他有队伍时是队伍名，否则是全服（空串）。 */
    public static String scopeOf(ServerPlayer player) {
        if (!CivModule.teamScoped(player.server)) {
            return CivLedger.SERVER;
        }
        PlayerTeam team = player.getTeam();
        return team == null ? CivLedger.SERVER : team.getName();
    }

    private static void changed(MinecraftServer server, String scope, int before, int after, int worldBefore,
            int worldAfter, @Nullable Milestone milestone) {
        Component message = Component.translatable("message.trtr.civ_level_up", levelName(after))
                .withStyle(ChatFormatting.GOLD);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (scope.equals(CivLedger.SERVER) && !CivModule.teamScoped(server) || scopeOf(player).equals(scope)) {
                player.sendSystemMessage(message);
            }
        }
        NeoForge.EVENT_BUS.post(new CivilizationEvent.LevelChanged(server, scope, before, after, worldBefore, worldAfter,
                milestone));
    }

    private Civilization() {}
}
