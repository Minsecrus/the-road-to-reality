package com.trtr.control;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

/** 有柜面可看、可拨的仪表：柜子、变送器、发讯器、执行机构、事件记录仪。界面是 {@link ControlMenu}，画法在 {@code scene} 里。 */
public interface Panel {
    /** 柜面上的动作。 */
    int SWITCH = 1, SETPOINT = 2, BAND = 3, RESET = 4, CYCLE = 5, ACTION = 6, MEASURE = 7, STEP_ADD = 8, STEP_REMOVE = 9, STEP_TEST = 10, STEP_VALUE = 11,
            STEP_OUTPUT = 12, STEP_NEXT = 13, REWIND = 14, RANGE = 15, TEAR = 16, FEED = 17, PACE = 18, EJECT = 19, LOW = 20, HIGH = 21, SEEN = 22, STEP_OP = 23, STEP_REGISTER = 24, MEMORY = 25, HOME = 26, TOUCH = 27, DRY_RUN = 28,
            SURVEY = 29, START = 30, HOLD = 31;
    /** index 是它：value 是转到、拖到的位置，刻度的千分之几；不是它：value 是拨了几下。 */
    int TO = 1;

    /** 柜面上做了一件事。 */
    record Action(int what, int index, int value) {
        /** 拖到了千分之几；只是拨了几下的返回 NaN。 */
        double turned() {
            return index == TO ? Math.clamp(value, 0, 1000) / 1000.0 : Double.NaN;
        }

        /** 横杆推到第几档；value 是负数就是往后换一档。 */
        int stop(int now, int stops) {
            return value < 0 ? (now + 1) % stops : Math.min(value, stops - 1);
        }
    }

    BlockPos getBlockPos();

    /** 哪一种柜面。 */
    MenuType<ControlMenu> menu();

    /** 画柜面要的全部东西。几刻问一次。 */
    CompoundTag panel(HolderLookup.Provider registries);

    void act(ServerPlayer player, Action action);

    /** 这件东西拿到柜面上有没有用：换的继电器、白纸、卡。 */
    boolean takes(ItemStack stack);

    /** 读不到就不写：标签里的 NaN 和自己也不相等，会让人以为每次都变了。 */
    static void put(CompoundTag tag, String key, double value) {
        if (!Double.isNaN(value)) tag.putDouble(key, value);
    }

    static double read(CompoundTag tag, String key) {
        return tag.contains(key) ? tag.getDouble(key) : Double.NaN;
    }

    static ListTag texts(List<Component> lines, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Component line : lines) list.add(StringTag.valueOf(Component.Serializer.toJson(line, registries)));
        return list;
    }

    /** 按住查看键才给人看的那几行。 */
    static List<Component> texts(CompoundTag tag, HolderLookup.Provider registries) {
        List<Component> lines = new ArrayList<>();
        for (var entry : tag.getList("lines", 8)) {
            Component line = Component.Serializer.fromJson(entry.getAsString(), registries);
            if (line != null) lines.add(line);
        }
        return lines;
    }
}
