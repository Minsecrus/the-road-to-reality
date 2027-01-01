package com.trtr.upkeep;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.settler.SettlerEntity;
import com.trtr.upkeep.Fault.Spare;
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

/** 检修牌（{@link Upkeep}）：听得见的范围里哪台机器有毛病、是什么样、缺什么备件，写在牌面上；维修工照着它修。每三秒看一遍。 */
public class RepairBoardBlockEntity extends BlockEntity implements com.trtr.yard.Notice {
    private static final int LOOK_TICKS = 60;
    private static final int SHOWN = 4;
    /** 说好去修，这么久没修好就让给别人。 */
    private static final int TAKEN_TICKS = 2400;
    /** 停不下来的，隔这么久再试一回。 */
    private static final int AGAIN_TICKS = 1200;

    private List<Fault> faults = List.of();
    /** 哪处毛病缺哪样：按地方记，毛病每看一遍都是新的。 */
    private Map<BlockPos, Spare> lacking = Map.of();
    private List<Component> lines = List.of();
    private boolean manned;
    /** 客户端收到的颜色；服务端是 -1，自己算。 */
    private int seen = -1;
    private record Taken(UUID who, long until) {}
    private final Map<BlockPos, Taken> taken = new HashMap<>();
    private final Map<BlockPos, Long> unstoppable = new HashMap<>();

    public RepairBoardBlockEntity(BlockPos pos, BlockState state) {
        super(UpkeepModule.BOARD_ENTITY.get(), pos, state);
    }

    public List<Fault> faults() {
        return faults;
    }

    @Override
    public List<Component> lines() {
        return lines;
    }

    @Override
    public int colour() {
        return seen >= 0 ? seen : faults.isEmpty() ? 0x7BC96F : !lacking.isEmpty() ? 0xE04030 : 0xF0C04A;
    }

    /** 这处毛病归 worker 修：没人认，或者本来就是他认的。 */
    boolean take(Fault fault, SettlerEntity worker) {
        long now = level.getGameTime();
        if (unstoppable.getOrDefault(fault.at(), 0L) > now) return false;
        Taken by = taken.get(fault.at());
        if (by != null && !by.who.equals(worker.getUUID()) && by.until > now) return false;
        taken.put(fault.at(), new Taken(worker.getUUID(), now + TAKEN_TICKS));
        return true;
    }

    /** 这台停不下来：没有离合器，动力也关不了。 */
    void cannotStop(Fault fault) {
        unstoppable.put(fault.at(), level.getGameTime() + AGAIN_TICKS);
        taken.remove(fault.at());
    }

    /** 仓里没有备件的那几处：挂出来要。 */
    void lacking(Map<Fault, Spare> missing) {
        lacking = new HashMap<>();
        missing.forEach((fault, spare) -> lacking.putIfAbsent(fault.at(), spare));
        manned = true;
    }

    static void tick(Level level, BlockPos pos, BlockState state, RepairBoardBlockEntity board) {
        if (!level.isClientSide() && (level.getGameTime() + pos.hashCode()) % LOOK_TICKS == 0) board.look();
    }

    /** 走一圈看看。 */
    public List<Fault> look() {
        if (!(level instanceof ServerLevel server)) return faults;
        // What stands on another settlement's land is theirs to stop and mend, however loud it is.
        Settlement ours = SettlementData.get(server).at(worldPosition);
        faults = Upkeep.around(server, worldPosition).stream().filter(fault -> {
            Settlement owner = SettlementData.get(server).at(fault.at());
            return owner == null || owner == ours;
        }).toList();
        lacking = new HashMap<>(lacking);
        lacking.keySet().removeIf(at -> faults.stream().noneMatch(fault -> fault.at().equals(at)));
        taken.keySet().removeIf(at -> faults.stream().noneMatch(fault -> fault.at().equals(at)));
        unstoppable.keySet().removeIf(at -> faults.stream().noneMatch(fault -> fault.at().equals(at)));
        List<Component> now = new ArrayList<>();
        now.add(Component.translatable("upkeep.trtr.title", faults.size()));
        if (faults.isEmpty()) now.add(Component.translatable("upkeep.trtr.sound"));
        for (Fault fault : faults.stream().limit(SHOWN).toList()) {
            Spare missing = lacking.get(fault.at());
            now.add(missing != null ? Component.translatable("upkeep.trtr.fault_lacking", fault.machine(), fault.sign(), missing.sample().getHoverName(), missing.count())
                    : Component.translatable(unstoppable.containsKey(fault.at()) ? "upkeep.trtr.fault_turning" : fault.waits() ? "upkeep.trtr.fault_waits" : "upkeep.trtr.fault", fault.machine(), fault.sign()));
        }
        if (faults.size() > SHOWN) now.add(Component.translatable("upkeep.trtr.more", faults.size() - SHOWN));
        if (!now.equals(lines)) {
            lines = now;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
        return faults;
    }

    void tell(Player player) {
        look();
        player.displayClientMessage(lines.getFirst(), false);
        for (Fault fault : faults) {
            Spare missing = lacking.get(fault.at());
            player.displayClientMessage(Component.translatable(missing != null ? "upkeep.trtr.at_lacking" : "upkeep.trtr.at", fault.machine(), fault.at().getX(), fault.at().getY(), fault.at().getZ(),
                    fault.sign(), fault.task(), missing == null ? "" : missing.sample().getHoverName(), missing == null ? "" : missing.count()), false);
        }
        if (!manned && !faults.isEmpty()) player.displayClientMessage(Component.translatable("upkeep.trtr.nobody"), false);
    }

    int signal() {
        return faults.isEmpty() ? 0 : 5 * (1 + faults.stream().mapToInt(fault -> fault.urgency().ordinal()).max().orElse(0));
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = saveCustomOnly(registries);
        ListTag shown = new ListTag();
        lines.forEach(line -> shown.add(StringTag.valueOf(Component.Serializer.toJson(line, registries))));
        tag.put("lines", shown);
        tag.putInt("colour", colour());
        return tag;
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (!tag.contains("lines")) return;
        List<Component> shown = new ArrayList<>();
        for (Tag line : tag.getList("lines", Tag.TAG_STRING)) shown.add(Component.Serializer.fromJson(line.getAsString(), registries));
        lines = shown;
        seen = tag.getInt("colour");
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
