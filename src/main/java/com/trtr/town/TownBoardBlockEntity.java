package com.trtr.town;

import java.util.ArrayList;
import java.util.List;

import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.settler.Supplies;
import com.trtr.yard.Notice;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 告示牌（docs/021 过日子）：镇上的水、粮、柴、灯、药还够几天，哪里停了电、哪里塌了，一样一行，绿的够，黄的该补，红的断了。
 * 五秒看一遍。
 */
public class TownBoardBlockEntity extends BlockEntity implements Notice {
    private static final int LOOK_TICKS = 100;

    private List<Supplies.Line> lines = List.of();

    public TownBoardBlockEntity(BlockPos pos, BlockState state) {
        super(TownModule.TOWN_BOARD_ENTITY.get(), pos, state);
    }

    static void tick(Level level, BlockPos pos, BlockState state, TownBoardBlockEntity board) {
        if (!level.isClientSide() && (level.getGameTime() + pos.hashCode()) % LOOK_TICKS == 0) board.look();
    }

    public void look() {
        if (!(level instanceof ServerLevel server)) return;
        Settlement settlement = SettlementData.get(server).at(worldPosition);
        List<Supplies.Line> now = new ArrayList<>();
        if (settlement == null) {
            now.add(new Supplies.Line(Component.translatable("town.trtr.nowhere"), 1));
        } else {
            now.addAll(Supplies.lines(server, settlement));
            for (WorksBoardBlockEntity board : WorksBoardBlockEntity.of(server, settlement)) {
                if (!board.damaged()) continue;
                Component lacks = board.lacking().isEmpty() ? Component.translatable("town.trtr.repair_ready")
                        : Component.translatable("town.trtr.repair_lacks", board.lacking().entrySet().iterator().next().getKey().getDescription(), board.lacking().entrySet().iterator().next().getValue());
                now.add(new Supplies.Line(Component.translatable("town.trtr.repair", board.gaps().size(), board.worst().title(), lacks), board.worst() == Stakes.Weight.LIFE ? 2 : 1));
            }
            int fires = FireWatch.burning(server, settlement).size();
            if (fires > 0) now.add(1, new Supplies.Line(Component.translatable("town.trtr.fire", fires), 2));
            com.trtr.water.Waters.Outlook water = com.trtr.water.Waters.outlook(server, settlement.center());
            FloodWatch.check(server, settlement, water);
            if (com.trtr.water.Waters.flooded(server, settlement.center()) || water != null && water.stage() >= 0) {
                double over = water == null ? 1 : Math.max(0.1, water.stage());
                now.add(1, new Supplies.Line(Component.translatable("town.trtr.flood_now", String.format(java.util.Locale.ROOT, "%.1f", over)), 2));
            } else if (water != null && Double.isFinite(water.seconds())) {
                now.add(1, new Supplies.Line(Component.translatable("town.trtr.flood_coming", Math.max(1, Math.round(water.seconds() / 60))), 1));
            }
        }
        if (now.equals(lines)) return;
        lines = now;
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
    }

    void tell(Player player) {
        look();
        for (Supplies.Line line : lines) player.displayClientMessage(line.text().copy().withColor(line.colour()), false);
        if (!(level instanceof ServerLevel server) || SettlementData.get(server).at(worldPosition) == null) return;
        for (Stakes.Dark dark : Stakes.dark(server, SettlementData.get(server).at(worldPosition))) {
            player.displayClientMessage(Component.translatable("town.trtr.dark_at", dark.name(), dark.at().getX(), dark.at().getY(), dark.at().getZ(), dark.stake().weight().title(), dark.stake().why()), false);
        }
    }

    int signal() {
        return 7 * lines.stream().mapToInt(Supplies.Line::urgency).max().orElse(0);
    }

    @Override
    public List<Component> lines() {
        return lines.stream().map(Supplies.Line::text).toList();
    }

    @Override
    public int colour() {
        return Supplies.PLAIN;
    }

    @Override
    public int colour(int line) {
        return line == 0 || line >= lines.size() ? CHALK : lines.get(line).colour();
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        ListTag shown = new ListTag();
        lines.forEach(line -> shown.add(StringTag.valueOf(Component.Serializer.toJson(line.text(), registries))));
        tag.put("lines", shown);
        tag.putIntArray("urgency", lines.stream().mapToInt(Supplies.Line::urgency).toArray());
        return tag;
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (!tag.contains("lines")) return;
        ListTag shown = tag.getList("lines", Tag.TAG_STRING);
        int[] urgency = tag.getIntArray("urgency");
        List<Supplies.Line> read = new ArrayList<>();
        for (int i = 0; i < shown.size() && i < urgency.length; i++) read.add(new Supplies.Line(Component.Serializer.fromJson(shown.getString(i), registries), urgency[i]));
        lines = read;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
