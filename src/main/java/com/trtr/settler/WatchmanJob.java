package com.trtr.settler;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 值班工（docs/021 值班）。工位是值班钟或更鼓：当值的十二小时里他在钟附近走动，每小时去打一次钟，证明这里有人看着。
 * 谁当值、什么时候换班由 {@link Watches} 管。看门打钟不用学，所以没有"带徒弟"的门槛。
 */
final class WatchmanJob extends Profession {
    WatchmanJob() {
        super("watchman", 1);
    }

    @Override
    public boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state) {
        return state.getBlock() instanceof WatchBlock;
    }

    @Override
    public boolean mastered(ServerLevel level, Settlement settlement) {
        return true;
    }

    @Override
    public boolean roundTheClock() {
        return true;
    }

    /** 日夜各一个。 */
    @Override
    public int crew() {
        return 2;
    }

    @Override
    public Component objection(ServerLevel level, Settlement settlement, BlockPos station) {
        if (Watches.forbidden(level)) return Component.translatable("message.trtr.watch_rule");
        for (Settlement other : SettlementData.get(level).all()) {
            if (other != settlement && other.watch(station) != null) return Component.translatable("message.trtr.station_not_yours");
        }
        return null;
    }

    @Override
    public int pause() {
        return Watches.INTERVAL;
    }

    @Override
    public Task plan(SettlerEntity worker, ServerLevel level, BlockPos station) {
        Settlement settlement = worker.settlement();
        Watch watch = Watches.enrol(settlement, station, ((WatchBlock) level.getBlockState(station).getBlock()).kind(), worker);
        return Watches.due(watch, worker) ? new Task(station, 20, () -> Watches.strike(level, settlement, watch, worker)) : null;
    }

    @Override
    public void release(SettlerEntity worker) {
        Settlement settlement = worker.settlement();
        if (settlement != null && worker.workstation() != null) Watches.dismiss(settlement, worker.workstation(), worker);
    }
}
