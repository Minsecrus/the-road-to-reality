package com.trtr.upkeep;

import java.util.Arrays;
import java.util.stream.LongStream;

import com.trtr.engine.EngineBlockEntity;
import com.trtr.ironworks.SteamEngineBlockEntity;
import com.trtr.power.ClutchBlock;
import com.trtr.power.MechanicalBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 停机：修之前让轴停下来，修完照原样开回去。先扳离合器（旁边两格内有拉杆的），别的机器照转；离合器脱开了还被带着转，就去关动力：
 * 蒸汽机关汽门，内燃机关车。停过的记在维修工身上，连同存档，人走开、重开世界都不会忘了开回去。水轮、风车、电动机关不了，轴上得有离合器。
 */
final class Halts {
    private static final String DONE = "halted", USELESS = "useless", PULLS = "pulls", SINCE = "halted_at";
    /** 轴上的账一秒一结：刚扳开的时候，机器看上去还有动力带着，要等它结过一次才说得准。 */
    private static final int SETTLES = 40;
    /** 内燃机盘这么多把还不着，就是别的毛病：没油、没水。 */
    private static final int MOST_PULLS = 12;

    static boolean any(CompoundTag data) {
        return !data.getList(DONE, Tag.TAG_COMPOUND).isEmpty();
    }

    /** 刚停了一处，还看不出管不管用：先别下结论，也别接着去停别的。 */
    static boolean settling(ServerLevel level, CompoundTag data) {
        return any(data) && level.getGameTime() - data.getLong(SINCE) < SETTLES;
    }

    /** 还有没有动力带着它：没有，就只等它自己转停。 */
    static boolean driven(MechanicalBlockEntity machine) {
        return machine.lastResult().line().potentialWatts() > 0;
    }

    private static boolean canShut(BlockEntity entity) {
        return entity instanceof SteamEngineBlockEntity engine && engine.opening() > 0 && engine.stopped().equals("running") || entity instanceof EngineBlockEntity motor && motor.motor().running();
    }

    /** 要停 machine，下一步去哪儿动手：一根拉杆，或者一台动力机。没有办法了是 null。 */
    @Nullable
    static BlockPos next(ServerLevel level, MechanicalBlockEntity machine, CompoundTag data) {
        if (canShut(machine)) return machine.getBlockPos();
        var line = machine.networkComponent();
        if (line == null) return null;
        long[] useless = data.getLongArray(USELESS);
        for (BlockPos pos : line.nodes()) {
            if (!level.isLoaded(pos) || !(level.getBlockState(pos).getBlock() instanceof ClutchBlock) || level.getBlockState(pos).getValue(ClutchBlock.POWERED)) continue;
            for (BlockPos near : BlockPos.betweenClosed(pos.offset(-2, -2, -2), pos.offset(2, 2, 2))) {
                long at = near.asLong();
                if (level.getBlockState(near).getBlock() instanceof LeverBlock && Arrays.stream(useless).noneMatch(each -> each == at)) return near.immutable();
            }
        }
        for (BlockPos pos : line.nodes()) if (level.isLoaded(pos) && canShut(level.getBlockEntity(pos))) return pos.immutable();
        return null;
    }

    /** 在 at 动手：扳、关。扳了不管用的拉杆扳回去，不再碰。 */
    static void stop(ServerLevel level, BlockPos at, CompoundTag data) {
        CompoundTag done = new CompoundTag();
        done.putLong("at", at.asLong());
        if (level.getBlockEntity(at) instanceof SteamEngineBlockEntity engine) {
            done.putDouble("open", engine.opening());
            engine.setOpening(0);
        } else if (level.getBlockEntity(at) instanceof EngineBlockEntity motor) {
            motor.switchOff();
        } else {
            pull(level, at);
            if (!released(level, at)) {
                pull(level, at);
                data.putLongArray(USELESS, LongStream.concat(Arrays.stream(data.getLongArray(USELESS)), LongStream.of(at.asLong())).toArray());
                return;
            }
        }
        ListTag all = data.getList(DONE, Tag.TAG_COMPOUND);
        all.add(done);
        data.put(DONE, all);
        data.putLong(SINCE, level.getGameTime());
    }

    /** 该去哪儿开回来：后停的先开。没有停着的是 null。 */
    @Nullable
    static BlockPos last(CompoundTag data) {
        ListTag all = data.getList(DONE, Tag.TAG_COMPOUND);
        return all.isEmpty() ? null : BlockPos.of(all.getCompound(all.size() - 1).getLong("at"));
    }

    /** 开回来。内燃机一把盘不着就再来一次；盘了许多把还不着的返回 false，不再管它。 */
    static boolean start(ServerLevel level, CompoundTag data) {
        ListTag all = data.getList(DONE, Tag.TAG_COMPOUND);
        CompoundTag done = all.getCompound(all.size() - 1);
        BlockPos at = BlockPos.of(done.getLong("at"));
        boolean started = true;
        if (level.getBlockEntity(at) instanceof SteamEngineBlockEntity engine) {
            engine.setOpening(done.getDouble("open"));
        } else if (level.getBlockEntity(at) instanceof EngineBlockEntity motor && !motor.motor().running()) {
            if (!motor.crank()) {
                data.putInt(PULLS, data.getInt(PULLS) + 1);
                if (data.getInt(PULLS) < MOST_PULLS) return true;
                started = false;
            }
        } else if (released(level, at)) {
            pull(level, at);
        }
        all.removeLast();
        data.put(DONE, all);
        data.remove(PULLS);
        if (all.isEmpty()) {
            data.remove(USELESS);
            data.remove(SINCE);
        }
        return started;
    }

    /** 这根拉杆旁边有没有脱开的离合器。 */
    private static boolean released(ServerLevel level, BlockPos lever) {
        for (BlockPos near : BlockPos.betweenClosed(lever.offset(-2, -2, -2), lever.offset(2, 2, 2))) {
            BlockState state = level.getBlockState(near);
            if (state.getBlock() instanceof ClutchBlock && state.getValue(ClutchBlock.POWERED)) return true;
        }
        return false;
    }

    private static void pull(ServerLevel level, BlockPos lever) {
        if (level.getBlockState(lever).getBlock() instanceof LeverBlock block) block.pull(level.getBlockState(lever), level, lever, null);
    }

    private Halts() {}
}
