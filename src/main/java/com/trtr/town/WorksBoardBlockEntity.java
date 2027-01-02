package com.trtr.town;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.settler.Stockroom;
import com.trtr.settler.Store;
import com.trtr.settler.Supplies;
import com.trtr.yard.Notice;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 工程牌（docs/021 分期建设和灾后恢复）。一张测绘图是一期，一期一期地造：这一期没完工，下一期不动料，所以每一期自己都得有用。
 * 造完的不摘下来就一直养护：照图看，烧了的、塌了的、冲走的少了哪一块，都写在牌子上，轻重缓急照 {@link Stakes#ofBlock}。
 *
 * <p>新工地和灾后重建是同一件事：图上有，地上没有。营造匠（{@link BuilderJob}）照着补，玩家自己放上去的一样算数。
 */
public class WorksBoardBlockEntity extends BlockEntity implements Notice {
    /** 一期：哪张图，放在哪儿，转了几个直角，叫什么，造完了没有。 */
    public static final class Stage {
        final int drawing;
        final BlockPos at;
        final int turns;
        final Component name;
        boolean finished;

        Stage(int drawing, BlockPos at, int turns, Component name, boolean finished) {
            this.drawing = drawing;
            this.at = at;
            this.turns = turns;
            this.name = name;
            this.finished = finished;
        }

        Rotation rotation() {
            return Rotation.values()[Math.floorMod(turns, 4)];
        }
    }

    /** 图上有、地上没有的一格。blocked：那里有别的东西占着。 */
    record Gap(BlockPos at, BlockState want, boolean blocked, boolean natural) {
        Stakes.Weight weight() {
            return Stakes.ofBlock(want);
        }
    }

    private static final int LOOK_TICKS = 100;
    private static final int SHOWN = 4;
    /** 加载着的工程牌，各世界各一份。 */
    private static final Map<Level, Set<BlockPos>> BOARDS = new java.util.WeakHashMap<>();

    private final List<Stage> stages = new ArrayList<>();
    /** 眼下要动的那一期，缺的格子按先后排好。 */
    private List<Gap> gaps = List.of();
    private int current = -1, total;
    private boolean damage;
    private Map<Item, Integer> lacking = Map.of();
    private List<Component> lines = List.of();
    private int seen = -1;


    public WorksBoardBlockEntity(BlockPos pos, BlockState state) {
        super(TownModule.WORKS_BOARD_ENTITY.get(), pos, state);
    }

    @Override
    public void setLevel(Level level) {
        super.setLevel(level);
        if (!level.isClientSide()) BOARDS.computeIfAbsent(level, key -> new java.util.HashSet<>()).add(worldPosition.immutable());
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && BOARDS.containsKey(level)) BOARDS.get(level).remove(worldPosition);
    }

    /** 这处聚落的工程牌；owner 为 null 是没人管的地方的。 */
    static List<WorksBoardBlockEntity> of(ServerLevel level, @Nullable Settlement owner) {
        List<WorksBoardBlockEntity> found = new ArrayList<>();
        for (BlockPos pos : List.copyOf(BOARDS.getOrDefault(level, Set.of()))) {
            if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof WorksBoardBlockEntity board && board.owner(level) == owner) found.add(board);
        }
        return found;
    }

    /** 眼下缺的，先后排好；没有工程、都好好的是空的。 */
    List<Gap> gaps() {
        return gaps;
    }

    /** 缺的是塌了、烧了的，不是还没造的。 */
    boolean damaged() {
        return damage && !gaps.isEmpty();
    }

    /** 塌了的里头最要紧的是哪一档。 */
    Stakes.Weight worst() {
        return gaps.stream().map(Gap::weight).min(Comparator.naturalOrder()).orElse(Stakes.Weight.LATER);
    }

    // ---- 挂图、摘图

    /** 牌子是自家的，图落的地方也不在别人家的地界里。 */
    boolean allows(ServerLevel server, Player player, ItemStack sheet) {
        Settlement owner = owner(server);
        DrawingItem.Sheet paper = DrawingItem.sheet(sheet);
        Settlement there = paper.id() == 0 ? null : SettlementData.get(server).at(paper.at());
        return (owner == null || owner.canManage(player)) && (there == null || there.canManage(player));
    }

    public Component hang(ItemStack sheet) {
        DrawingItem.Sheet paper = DrawingItem.sheet(sheet);
        ServerLevel server = (ServerLevel) level;
        if (paper.id() == 0) { // a blank one: what stands now is right, draw it again so
            if (stages.isEmpty()) return Component.translatable("message.trtr.works.blank");
            redraw(server);
            return Component.translatable("message.trtr.works.redrawn");
        }
        if (Drawings.get(server.getServer()).of(paper.id()) == null) return Component.translatable("message.trtr.works.lost");
        stages.add(new Stage(paper.id(), paper.at(), paper.turns(), sheet.getHoverName(), false));
        setChanged();
        look();
        return Component.translatable("message.trtr.works.hung", stages.size(), sheet.getHoverName());
    }

    /** 已经造完的几期照此刻的样子重画：主人自己改的，不用再补回去。 */
    private void redraw(ServerLevel server) {
        for (int i = 0; i < stages.size(); i++) {
            Stage stage = stages.get(i);
            Drawing drawing = Drawings.get(server.getServer()).of(stage.drawing);
            if (!stage.finished || drawing == null) continue;
            BlockPos far = stage.at.offset(new BlockPos(drawing.size().offset(-1, -1, -1)).rotate(stage.rotation()));
            if (!server.hasChunksAt(stage.at, far)) continue;
            Drawing now = Drawings.get(server.getServer()).draw(server, stage.at, far);
            if (now != null) stages.set(i, new Stage(now.id(), BlockPos.min(stage.at, far), 0, stage.name, true));
        }
        setChanged();
        look();
    }

    /** 摘下最后一期。没有返回 null。 */
    @Nullable
    Component takeDown() {
        if (stages.isEmpty()) return null;
        Stage last = stages.removeLast();
        setChanged();
        look();
        return last.name;
    }

    // ---- 看

    static void tick(Level level, BlockPos pos, BlockState state, WorksBoardBlockEntity board) {
        if (!level.isClientSide() && (level.getGameTime() + pos.hashCode()) % LOOK_TICKS == 0) board.look();
    }

    private static boolean ready(ServerLevel server, Drawing drawing, Stage stage) {
        return server.hasChunksAt(stage.at, stage.at.offset(new BlockPos(drawing.size().offset(-1, -1, -1)).rotate(stage.rotation())));
    }

    private List<Gap> compare(ServerLevel server, Drawing drawing, Stage stage) {
        List<Gap> missing = new ArrayList<>();
        Rotation rotation = stage.rotation();
        for (Drawing.Cell cell : drawing.cells()) {
            BlockPos at = Drawing.place(cell, stage.at, rotation);
            BlockState want = cell.state().rotate(rotation), there = server.getBlockState(at);
            if (!Drawing.matches(there, want)) missing.add(new Gap(at, want, !there.canBeReplaced() && !there.is(want.getBlock()), Drawing.natural(there)));
        }
        // What lives hang on first; then from the ground up, and what leans on something after what it leans on.
        missing.sort(Comparator.comparing((Gap gap) -> stage.finished ? gap.weight() : Stakes.Weight.LIFE).thenComparingInt(gap -> gap.at().getY())
                .thenComparing(gap -> !gap.want().isCollisionShapeFullBlock(server, gap.at())).thenComparingDouble(gap -> gap.at().distSqr(worldPosition)));
        return missing;
    }

    /** 走一圈对一遍。先看造完了的有没有坏，再看正在造的这一期。 */
    public void look() {
        if (!(level instanceof ServerLevel server)) return;
        Drawings drawings = Drawings.get(server.getServer());
        List<Gap> found = List.of();
        int at = -1, cells = 0;
        boolean broken = false;
        for (int pass = 0; pass < 2 && at < 0; pass++) {
            for (int i = 0; i < stages.size(); i++) {
                Stage stage = stages.get(i);
                Drawing drawing = drawings.of(stage.drawing);
                if (drawing == null || stage.finished != (pass == 0) || !ready(server, drawing, stage)) {
                    if (pass == 1 && !stage.finished) break; // the stage is out of sight: the next one waits all the same
                    continue;
                }
                List<Gap> missing = compare(server, drawing, stage);
                if (missing.isEmpty()) {
                    if (!stage.finished) finish(server, stage);
                    continue;
                }
                found = missing;
                at = i;
                cells = drawing.cells().size();
                broken = stage.finished;
                break;
            }
        }
        if (broken && !(damage && !gaps.isEmpty())) tell(server, "message.trtr.works.damaged", stages.get(at).name, found.size());
        gaps = found;
        current = at;
        total = cells;
        damage = broken;
        ask(server);
        write();
    }

    private void finish(ServerLevel server, Stage stage) {
        stage.finished = true;
        setChanged();
        int left = (int) stages.stream().filter(each -> !each.finished).count();
        tell(server, left == 0 ? "message.trtr.works.all_done" : "message.trtr.works.stage_done", stage.name, left);
    }

    private void tell(ServerLevel server, String key, Object... args) {
        Settlement owner = owner(server);
        if (owner != null) TownModule.notify(server, owner, Component.translatable(key, args));
    }

    @Nullable
    Settlement owner(ServerLevel server) {
        Settlement here = SettlementData.get(server).at(worldPosition);
        return here != null ? here : SettlementData.get(server).byId(settlement);
    }

    /** 立在聚落外面的，算立它的人的哪处聚落。 */
    private int settlement;

    void standFor(ServerLevel server, Player player) {
        Settlement nearest = SettlementData.get(server).nearestManaged(worldPosition, player);
        settlement = nearest == null ? 0 : nearest.id();
        setChanged();
    }

    /** 这一期要的料，减去仓里有的，挂到仓库的簿子上：管家买、车夫捎、商队去各镇订，都看它。 */
    private void ask(ServerLevel server) {
        Map<Item, Integer> needed = new LinkedHashMap<>();
        for (Gap gap : gaps) {
            if (gap.blocked() && !gap.natural() || Drawing.follows(gap.want())) continue;
            ItemStack cost = Drawing.cost(gap.want());
            needed.merge(cost.getItem(), cost.getCount(), Integer::sum);
        }
        Settlement owner = owner(server);
        Map<Item, Integer> short_ = new LinkedHashMap<>();
        Store store = owner == null ? null : owner.storeNear(server, worldPosition);
        needed.forEach((item, count) -> {
            int left = count - (store == null ? 0 : store.count(stack -> stack.is(item)));
            if (left > 0) short_.put(item, left);
        });
        lacking = short_;
        if (owner == null) return;
        Component why = current < 0 ? Component.empty() : stages.get(current).name;
        owner.stockroom().want(worldPosition, store, needed.entrySet().stream().map(each -> new Stockroom.Want(new ItemStack(each.getKey()), each.getValue(), why)).toList());
    }

    /** 眼下还缺几件这样的料。 */
    int lacks(ItemStack stack) {
        return lacking.getOrDefault(stack.getItem(), 0);
    }

    Map<Item, Integer> lacking() {
        return lacking;
    }

    private static MutableComponent text(String key, Object... args) {
        return Component.translatable("works.trtr." + key, args);
    }

    private void write() {
        List<Component> now = new ArrayList<>();
        int done = (int) stages.stream().filter(stage -> stage.finished).count();
        if (stages.isEmpty()) {
            now.add(text("title_none"));
            now.add(text("none"));
        } else if (current < 0) {
            boolean waits = done < stages.size();
            now.add(text("title", done, stages.size()));
            now.add(waits ? text("out_of_sight", stages.get(done).name) : text("sound"));
        } else {
            Stage stage = stages.get(current);
            now.add(damage ? text("title_damage", stage.name) : text("title_stage", current + 1, stages.size(), stage.name));
            now.add(damage ? text("damage", gaps.size(), worst().title()) : text("progress", total <= 0 ? 0 : 100 * (total - gaps.size()) / total, gaps.size()));
            lacking.entrySet().stream().sorted(Comparator.comparingInt(each -> -each.getValue())).limit(SHOWN)
                    .forEach(each -> now.add(text("lacks", each.getKey().getDescription(), each.getValue())));
            if (lacking.size() > SHOWN) now.add(text("lacks_more", lacking.size() - SHOWN));
            long blocked = gaps.stream().filter(gap -> gap.blocked() && !gap.natural()).count();
            if (blocked > 0) now.add(text("blocked", blocked));
            if (!damage && current + 1 < stages.size()) now.add(text("next", stages.get(current + 1).name));
        }
        if (now.equals(lines)) return;
        lines = now;
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
    }

    void tell(Player player) {
        look();
        lines.forEach(line -> player.displayClientMessage(line, false));
        for (int i = 0; i < stages.size(); i++) {
            Stage stage = stages.get(i);
            player.displayClientMessage(text(stage.finished ? i == current ? "row_damaged" : "row_done" : i == current ? "row_now" : "row_later", i + 1, stage.name, stage.at.getX(), stage.at.getY(), stage.at.getZ()), false);
        }
        // Where what is lacking can be had: the towns that dig or make it, as far as anybody here knows.
        if (level instanceof ServerLevel server && owner(server) instanceof Settlement owner) {
            lacking.forEach((item, count) -> {
                List<com.trtr.settler.Town> sellers = com.trtr.settler.Towns.sellers(owner, new ItemStack(item));
                if (sellers.isEmpty()) return;
                MutableComponent names = Component.empty();
                for (com.trtr.settler.Town town : sellers) {
                    if (!names.getSiblings().isEmpty()) names.append(Component.translatable("message.trtr.list_comma"));
                    names.append(com.trtr.settler.Towns.name(town));
                    int ordered = com.trtr.settler.Towns.ordered(owner, town, new ItemStack(item));
                    if (ordered > 0) names.append(text("ordered", ordered));
                }
                player.displayClientMessage(text("sold_at", item.getDescription(), names), false);
            });
        }
        gaps.stream().filter(gap -> gap.blocked() && !gap.natural()).findFirst()
                .ifPresent(gap -> player.displayClientMessage(text("blocked_at", gap.at().getX(), gap.at().getY(), gap.at().getZ(), gap.want().getBlock().getName()), false));
    }

    int signal() {
        return current < 0 ? 0 : damage ? 15 : Math.max(1, 14 * (total - gaps.size()) / Math.max(1, total));
    }

    // ---- 牌面

    @Override
    public List<Component> lines() {
        return lines;
    }

    @Override
    public int colour() {
        return seen >= 0 ? seen : current < 0 ? Supplies.GOOD : damage || !lacking.isEmpty() ? damage ? Supplies.OUT : Supplies.SHORT : Supplies.GOOD;
    }

    // ---- 存档

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        for (Stage stage : stages) {
            CompoundTag each = new CompoundTag();
            each.putInt("drawing", stage.drawing);
            each.putLong("at", stage.at.asLong());
            each.putInt("turns", stage.turns);
            each.putString("name", Component.Serializer.toJson(stage.name, registries));
            each.putBoolean("finished", stage.finished);
            list.add(each);
        }
        tag.put("stages", list);
        tag.putInt("settlement", settlement);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        settlement = tag.getInt("settlement");
        stages.clear();
        for (Tag entry : tag.getList("stages", Tag.TAG_COMPOUND)) {
            CompoundTag each = (CompoundTag) entry;
            Component name = Component.Serializer.fromJson(each.getString("name"), registries);
            stages.add(new Stage(each.getInt("drawing"), BlockPos.of(each.getLong("at")), each.getInt("turns"), name == null ? Component.empty() : name, each.getBoolean("finished")));
        }
        if (!tag.contains("lines")) return;
        List<Component> shown = new ArrayList<>();
        for (Tag line : tag.getList("lines", Tag.TAG_STRING)) shown.add(Component.Serializer.fromJson(line.getAsString(), registries));
        lines = shown;
        seen = tag.getInt("colour");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        ListTag shown = new ListTag();
        lines.forEach(line -> shown.add(StringTag.valueOf(Component.Serializer.toJson(line, registries))));
        tag.put("lines", shown);
        tag.putInt("colour", colour());
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
