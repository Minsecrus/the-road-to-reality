package com.trtr.civ;

import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.Event;
import org.jetbrains.annotations.Nullable;

/**
 * 文明等级变化，在 {@code NeoForge.EVENT_BUS} 上、服务端线程里发出。
 * 移民、行商、价格等系统监听它，不要自己轮询。
 */
public abstract class CivilizationEvent extends Event {
    private final MinecraftServer server;

    protected CivilizationEvent(MinecraftServer server) {
        this.server = server;
    }

    public MinecraftServer getServer() {
        return server;
    }

    /** 某个范围的生效等级变了（里程碑达成，或管理员用命令设置）。变化已经写入存档。 */
    public static final class LevelChanged extends CivilizationEvent {
        private final String scope;
        private final int oldLevel;
        private final int newLevel;
        private final int oldWorldLevel;
        private final int newWorldLevel;
        @Nullable
        private final Milestone milestone;

        public LevelChanged(MinecraftServer server, String scope, int oldLevel, int newLevel, int oldWorldLevel,
                int newWorldLevel, @Nullable Milestone milestone) {
            super(server);
            this.scope = scope;
            this.oldLevel = oldLevel;
            this.newLevel = newLevel;
            this.oldWorldLevel = oldWorldLevel;
            this.newWorldLevel = newWorldLevel;
            this.milestone = milestone;
        }

        /** 队伍名；全服范围（以及没有队伍的玩家）是空串。 */
        public String getScope() {
            return scope;
        }

        public boolean isServerScope() {
            return scope.isEmpty();
        }

        public int getOldLevel() {
            return oldLevel;
        }

        public int getNewLevel() {
            return newLevel;
        }

        /** 世界内容用的等级（全部范围的最高值），变化前。 */
        public int getOldWorldLevel() {
            return oldWorldLevel;
        }

        public int getNewWorldLevel() {
            return newWorldLevel;
        }

        /** 触发变化的里程碑；命令设置时为 null。 */
        @Nullable
        public Milestone getMilestone() {
            return milestone;
        }
    }
}
