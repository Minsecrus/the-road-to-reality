package com.trtr.control;

import java.util.List;
import java.util.Locale;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.Level;

/**
 * 一盏报警灯、一只带限的表此刻报没报警（ISA-18.1 的首发顺序）：屏上安静的时候第一个亮的闪着，后来的常亮；
 * 毛病自己消了，没人看过的也不灭。人按了确认，还没好的常亮，好了的灭。
 */
final class Alarm {
    enum State { QUIET, FIRST, LATER, SEEN }

    /** 灯面：灭、亮、闪。 */
    enum Look implements StringRepresentable {
        DARK, LIT, FLASHING;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** 屏上会报警的东西。 */
    interface Holder {
        Alarm alarm();

        /** 灯面该换了。 */
        void alarmChanged();
    }

    private State state = State.QUIET;
    private boolean active;
    private long since = -1;

    boolean active() {
        return active;
    }

    State state() {
        return state;
    }

    boolean unseen() {
        return state == State.FIRST || state == State.LATER;
    }

    Look look() {
        return switch (state) {
            case QUIET -> Look.DARK;
            case FIRST -> Look.FLASHING;
            case LATER, SEEN -> Look.LIT;
        };
    }

    /** 越限了、触点动了，或者复原了。time 是哪一刻。 */
    void set(Level level, BlockPos pos, boolean now, long time) {
        if (now == active) return;
        active = now;
        List<BlockPos> wall = Watched.wall(level, pos);
        if (now && !unseen()) {
            state = State.FIRST;
            for (BlockPos other : wall) {
                if (!other.equals(pos) && level.getBlockEntity(other) instanceof Holder holder && holder.alarm().unseen() && holder.alarm().since != time) state = State.LATER;
            }
            since = time;
            level.playSound(null, pos, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 1.0F, state == State.FIRST ? 1.4F : 1.1F);
        } else if (!now && state == State.SEEN) {
            state = State.QUIET;
        }
        for (BlockPos other : wall) if (level.getBlockEntity(other) instanceof EventRecorderBlockEntity recorder) recorder.alarm(pos, time, now);
        if (level.getBlockEntity(pos) instanceof Holder holder) holder.alarmChanged();
    }

    /** 整面屏都看过了。返回有没有什么要看的。 */
    static boolean acknowledge(Level level, BlockPos pos) {
        boolean any = false;
        for (BlockPos other : Watched.wall(level, pos)) {
            if (level.getBlockEntity(other) instanceof Holder holder && holder.alarm().unseen()) {
                holder.alarm().state = holder.alarm().active ? State.SEEN : State.QUIET;
                holder.alarmChanged();
                any = true;
            }
            if (level.getBlockEntity(other) instanceof EventRecorderBlockEntity recorder) any |= recorder.acknowledge();
        }
        return any;
    }

    void save(CompoundTag tag) {
        tag.putString("alarm", state.name());
        tag.putBoolean("alarm_active", active);
        tag.putLong("alarm_since", since);
    }

    void load(CompoundTag tag) {
        for (State option : State.values()) if (option.name().equals(tag.getString("alarm"))) state = option;
        active = tag.getBoolean("alarm_active");
        since = tag.contains("alarm_since") ? tag.getLong("alarm_since") : -1;
    }
}
