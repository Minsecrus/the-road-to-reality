package com.trtr.control;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.trtr.measure.Stamps;
import com.trtr.process.EventLog;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 事件记录仪：装在屏上，这面屏上每只表、每盏灯它都跟着记一道（{@link EventLog}）。停了机来看它：几道排在同一条时间轴上，
 * 谁先动的排在最上面，后面每一个晚了几秒都写着。录满就停住，按了复归才接着走。
 *
 * <p>它只知道屏上有的东西。没有引到屏上来的那只继电器先动了，这里就看不见：要查得出，先得装得上。
 */
public class EventRecorderBlockEntity extends WallPanelBlockEntity {
    private static final double WATTS = 10;

    private final EventLog<BlockPos> log = new EventLog<>();
    private final Map<BlockPos, Component> names = new HashMap<>();
    /** 首发那一刻世界的钟。 */
    private long clock = -1;
    private boolean powered;
    /** 客户端画在面上的那一行。 */
    private String headline = "";

    public EventRecorderBlockEntity(BlockPos pos, BlockState state) {
        super(ControlModule.EVENT_RECORDER_ENTITY.get(), pos, state);
    }

    @Override
    protected double watts() {
        return WATTS;
    }

    @Override
    public boolean wired() {
        return false;
    }

    public EventLog<BlockPos> log() {
        return log;
    }

    /** 首发那件的铭牌；没有是空的。 */
    public Component first() {
        return log.first() == null ? Component.empty() : names.getOrDefault(log.first(), Component.empty());
    }

    void alarm(BlockPos who, long time, boolean on) {
        if (!powered) return;
        if (log.alarm(who, time, on)) clock = level.getDayTime();
        if (level.getBlockEntity(who) instanceof Watched panel) names.put(who, panel.plate());
        sync();
    }

    boolean acknowledge() {
        boolean any = log.triggered();
        log.acknowledge();
        clock = -1;
        sync();
        return any;
    }

    @Override
    protected void second(boolean powered) {
        this.powered = powered;
        if (!powered) return;
        Map<BlockPos, Byte> now = new LinkedHashMap<>();
        for (BlockPos pos : Watched.wall(level, worldPosition)) {
            if (!(level.getBlockEntity(pos) instanceof Watched panel)) continue;
            now.put(pos, panel.shows());
            if (!log.held()) names.put(pos, panel.plate());
        }
        log.second(level.getGameTime(), now);
        if (!log.triggered()) names.keySet().retainAll(now.keySet());
        setChanged();
    }

    @Override
    protected void press(Player player, double u, double v) {
        useEmpty(player);
    }

    @Override
    public MenuType<ControlMenu> menu() {
        return ControlModule.EVENTS_MENU.get();
    }

    @Override
    protected void report(List<Component> lines) {
        if (log.first() == null) lines.add(Component.translatable("message.trtr.events.quiet"));
        else lines.add(Component.translatable("message.trtr.events.first", first(), Stamps.clock(clock)));
        if (log.held()) lines.add(Component.translatable("message.trtr.events.held"));
    }

    /** 翻开看了一眼：首发抄进笔记本。 */
    @Override
    protected void note(ServerPlayer player) {
        if (log.first() == null) return;
        com.trtr.knowledge.Notebook.reading(player, new com.trtr.process.NotebookData.Stamp(clock, level.dimension().location().toString(), log.first().getX(), log.first().getY(), log.first().getZ(), "", 0),
                "event_recorder", "message.trtr.events.noted", first().getString());
    }

    @Override
    public CompoundTag panel(HolderLookup.Provider registries) {
        CompoundTag tag = common(registries);
        tag.putLong("wrote_at", log.wroteAt());
        tag.putBoolean("triggered", log.triggered());
        tag.putBoolean("held", log.held());
        long first = log.firstAt();
        tag.putLong("first_at", first);
        ListTag lanes = new ListTag();
        for (Map.Entry<BlockPos, EventLog.Lane> entry : log.lanes()) {
            EventLog.Lane lane = entry.getValue();
            CompoundTag each = new CompoundTag();
            each.putString("plate", Component.Serializer.toJson(names.getOrDefault(entry.getKey(), Component.empty()), registries));
            each.putBoolean("contact", level.getBlockEntity(entry.getKey()) instanceof Watched panel && panel.contact());
            each.putInt("order", lane.order());
            each.putLong("since", lane.since());
            each.putByteArray("curve", log.curve(lane));
            write(each, lane.marks());
            lanes.add(each);
        }
        tag.put("lanes", lanes);
        return tag;
    }

    private static void write(CompoundTag tag, List<EventLog.Mark> marks) {
        tag.putLongArray("marks", marks.stream().mapToLong(mark -> mark.on() ? mark.tick() : -mark.tick()).toArray());
    }

    static List<EventLog.Mark> marks(CompoundTag tag) {
        List<EventLog.Mark> marks = new ArrayList<>();
        for (long each : tag.getLongArray("marks")) marks.add(new EventLog.Mark(Math.abs(each), each > 0));
        return marks;
    }

    @Override
    public void act(ServerPlayer player, Panel.Action action) {
        if (action.what() == Panel.SEEN) Alarm.acknowledge(level, worldPosition);
    }

    // ---- 客户端

    public String headline() {
        return headline;
    }

    @Override
    protected void look(CompoundTag tag) {
        tag.putString("headline", first().getString());
    }

    @Override
    protected void seen(CompoundTag tag) {
        headline = tag.getString("headline");
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong("wrote_at", log.wroteAt());
        tag.putInt("left", log.left());
        tag.putLong("clock", clock);
        tag.putBoolean("powered", powered);
        ListTag lanes = new ListTag();
        for (Map.Entry<BlockPos, EventLog.Lane> entry : log.lanes()) {
            CompoundTag each = new CompoundTag();
            each.putLong("pos", entry.getKey().asLong());
            each.putString("plate", Component.Serializer.toJson(names.getOrDefault(entry.getKey(), Component.empty()), registries));
            each.putInt("order", entry.getValue().order());
            each.putLong("since", entry.getValue().since());
            each.putByteArray("curve", log.curve(entry.getValue()));
            write(each, entry.getValue().marks());
            lanes.add(each);
        }
        tag.put("lanes", lanes);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.getBoolean("seen")) return;
        log.clear();
        log.restore(tag.contains("wrote_at") ? tag.getLong("wrote_at") : -1, tag.contains("left") ? tag.getInt("left") : -1);
        clock = tag.contains("clock") ? tag.getLong("clock") : -1;
        powered = tag.getBoolean("powered");
        names.clear();
        for (Tag entry : tag.getList("lanes", Tag.TAG_COMPOUND)) {
            CompoundTag each = (CompoundTag) entry;
            BlockPos pos = BlockPos.of(each.getLong("pos"));
            log.restore(pos, each.getByteArray("curve"), marks(each), each.getInt("order"), each.getLong("since"));
            Component plate = Component.Serializer.fromJson(each.getString("plate"), registries);
            if (plate != null) names.put(pos, plate);
        }
    }
}
