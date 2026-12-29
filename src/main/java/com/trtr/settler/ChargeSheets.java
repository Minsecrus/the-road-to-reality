package com.trtr.settler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.block.BellowsBlock;
import com.trtr.block.CrucibleFurnaceBlock;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.block.entity.ThermalBlockEntity;
import com.trtr.process.ChargeSheetRules;
import com.trtr.process.ChargeSheetRules.Kind;
import com.trtr.process.ChargeSheetRules.Op;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;

/**
 * 配料单的记录与计时（docs/021 职业）。
 *
 * <p><b>记录</b>：手持配料单右键一座熄着火、坩埚空着的坩埚炉，进入记录状态；之后这个玩家对这座炉子
 * （以及对着它的风箱）的每一次操作都被记下；做完再用配料单右键炉子，写进配料单。至少浇出一件东西才算数。
 * 操作是通过交互事件观察的，没有改坩埚炉的代码：右键事件发生在方块处理之前，所以先拍下炉况，
 * 等下一次事件、下一秒或结束时再和当时的炉况比对，看这一下到底做成了什么（加了燃料、装了料、点着了、开合了盖、
 * 浇了、扒了渣）。没做成的操作（合着盖装料之类）不留痕迹。
 *
 * <p><b>计时</b>：记录和重放都按"炉子走过的秒数"计时，不按游戏刻。平时每一刻看哪座炉子刚走了一步
 * （和 {@code ThermalBlockEntity.serverTick} 同一个错开公式），测试里在手动 {@code stepSecond()} 之后调
 * {@link #furnaceSecond}。这样同样的投料、同样的秒数得到同样的炉况。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class ChargeSheets {
    /** 记录最长这么多秒，超过就作废。 */
    public static final int MAX_SECONDS = 1800;

    private static final Map<GlobalPos, Recording> RECORDINGS = new HashMap<>();
    private static final Map<GlobalPos, UUID> REPLAYS = new HashMap<>();

    private record Snapshot(int second, ItemStack held, int fuel, double moles, boolean lit, boolean open) {}

    private static final class Recording {
        final UUID player;
        final List<Op> ops = new ArrayList<>();
        int second;
        @Nullable
        Snapshot pending;

        Recording(UUID player) {
            this.player = player;
        }
    }

    private static GlobalPos key(ServerLevel level, BlockPos pos) {
        return GlobalPos.of(level.dimension(), pos.immutable());
    }

    public static boolean recording(ServerLevel level, BlockPos furnace) {
        return RECORDINGS.containsKey(key(level, furnace));
    }

    /**
     * 开始记录。炉子要熄着火、坩埚空着；炉盖开着的话先合上，记录总是从合盖开始。
     *
     * @return 是否开始了
     */
    public static boolean arm(ServerLevel level, BlockPos pos, Player player) {
        if (!(level.getBlockEntity(pos) instanceof CrucibleFurnaceBlockEntity furnace) || furnace.isLit()
                || !furnace.crucible().isEmpty()) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (state.getValue(CrucibleFurnaceBlock.OPEN)) {
            level.setBlock(pos, state.setValue(CrucibleFurnaceBlock.OPEN, false), 3);
        }
        RECORDINGS.put(key(level, pos), new Recording(player.getUUID()));
        return true;
    }

    /** 结束记录，返回写好的配料单内容；没浇出东西返回 null。 */
    @Nullable
    public static ChargeSheet finish(ServerLevel level, BlockPos pos) {
        Recording recording = RECORDINGS.remove(key(level, pos));
        if (recording == null) return null;
        resolve(level, pos, recording);
        return ChargeSheetRules.valid(recording.ops) ? new ChargeSheet(recording.ops, recording.second) : null;
    }

    /** 冶工开炉时登记，之后这座炉子每走一秒通知他。 */
    static void registerReplay(ServerLevel level, BlockPos pos, SettlerEntity worker) {
        REPLAYS.put(key(level, pos), worker.getUUID());
    }

    /**
     * 这座炉子刚走完一步（一秒）。平时由每刻的检查调用；手动推进炉子的测试在每次 {@code stepSecond()} 之后调用。
     */
    public static void furnaceSecond(ServerLevel level, BlockPos pos) {
        GlobalPos key = key(level, pos);
        Recording recording = RECORDINGS.get(key);
        if (recording != null) {
            resolve(level, pos, recording);
            if (++recording.second > MAX_SECONDS) RECORDINGS.remove(key);
        }
        UUID worker = REPLAYS.get(key);
        if (worker != null) {
            if (level.getEntity(worker) instanceof SettlerEntity settler && settler.isAlive() && SmelterJob.running(settler)
                    && pos.equals(settler.workstation())) {
                SmelterJob.furnaceSecond(settler, level, pos);
            } else {
                REPLAYS.remove(key);
            }
        }
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || (RECORDINGS.isEmpty() && REPLAYS.isEmpty())) return;
        List<GlobalPos> keys = new ArrayList<>(RECORDINGS.keySet());
        for (GlobalPos key : REPLAYS.keySet()) {
            if (!keys.contains(key)) keys.add(key);
        }
        for (GlobalPos key : keys) {
            // The same stagger as ThermalBlockEntity.serverTick: this furnace stepped during this tick.
            if (key.dimension() == level.dimension() && level.isLoaded(key.pos())
                    && Math.floorMod(level.getGameTime() + key.pos().hashCode(), ThermalBlockEntity.STEP_TICKS) == 0) {
                furnaceSecond(level, key.pos());
            }
        }
    }

    /**
     * 把还没比对的操作都比对掉。每个世界刻开始时调用（玩家的操作在两刻之间处理，这时炉子还没走下一步）；
     * 手动推进炉子的测试在每次模拟点击之后调用。
     */
    public static void resolvePending(ServerLevel level) {
        for (Map.Entry<GlobalPos, Recording> entry : RECORDINGS.entrySet()) {
            if (entry.getKey().dimension() == level.dimension() && entry.getValue().pending != null) {
                resolve(level, entry.getKey().pos(), entry.getValue());
            }
        }
    }

    @SubscribeEvent
    public static void onLevelTickStart(LevelTickEvent.Pre event) {
        if (event.getLevel() instanceof ServerLevel level && !RECORDINGS.isEmpty()) {
            resolvePending(level);
        }
    }

    /** 不经过坩埚炉方块自己的交互做成的操作（铸币）直接记一笔。 */
    static void note(ServerLevel level, BlockPos pos, Player player, Kind kind, String item) {
        Recording recording = RECORDINGS.get(key(level, pos));
        if (recording != null && recording.player.equals(player.getUUID())) {
            resolve(level, pos, recording);
            recording.ops.add(new Op(recording.second, kind, item));
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        RECORDINGS.clear();
        REPLAYS.clear();
    }

    /** 配料单右键炉子：开始或结束记录。 */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUseSheet(PlayerInteractEvent.RightClickBlock event) {
        ItemStack held = event.getItemStack();
        if (!held.is(SettlerModule.CHARGE_SHEET.get())
                || !(event.getLevel().getBlockEntity(event.getPos()) instanceof CrucibleFurnaceBlockEntity)) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Player player = event.getEntity();
        Recording recording = RECORDINGS.get(key(level, event.getPos()));
        if (recording != null && recording.player.equals(player.getUUID())) {
            ChargeSheet sheet = finish(level, event.getPos());
            if (sheet == null) {
                say(player, Component.translatable("message.trtr.sheet_nothing_cast"));
            } else {
                held.set(SettlerModule.SHEET.get(), sheet);
                say(player, Component.translatable("message.trtr.sheet_written", sheet.ops().size(), sheet.seconds()));
            }
        } else if (recording == null && arm(level, event.getPos(), player)) {
            say(player, Component.translatable("message.trtr.sheet_recording"));
        } else {
            say(player, Component.translatable("message.trtr.sheet_needs_cold"));
        }
    }

    /** 记录中的玩家对炉子或风箱的操作。在方块处理之前触发，所以只拍下炉况，稍后比对。 */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onUseFurnace(PlayerInteractEvent.RightClickBlock event) {
        if (RECORDINGS.isEmpty() || !(event.getLevel() instanceof ServerLevel level)) return;
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof BellowsBlock) {
            BlockPos target = pos.relative(state.getValue(BellowsBlock.FACING));
            Recording recording = RECORDINGS.get(key(level, target));
            if (recording != null && recording.player.equals(event.getEntity().getUUID())
                    && level.getBlockEntity(target) instanceof CrucibleFurnaceBlockEntity) {
                resolve(level, target, recording);
                recording.ops.add(new Op(recording.second, Kind.PUMP, ""));
            }
            return;
        }
        Recording recording = RECORDINGS.get(key(level, pos));
        if (recording == null || !recording.player.equals(event.getEntity().getUUID())
                || !(level.getBlockEntity(pos) instanceof CrucibleFurnaceBlockEntity furnace)) {
            return;
        }
        resolve(level, pos, recording);
        recording.pending = new Snapshot(recording.second, event.getItemStack().copy(), furnace.fuelCount(),
                furnace.crucible().contents().totalMoles(), furnace.isLit(), furnace.lidOpen());
    }

    /** 把上一次拍下的炉况和现在比，记下那一下做成了什么。 */
    private static void resolve(ServerLevel level, BlockPos pos, Recording recording) {
        Snapshot before = recording.pending;
        recording.pending = null;
        if (before == null || !(level.getBlockEntity(pos) instanceof CrucibleFurnaceBlockEntity furnace)) return;
        ItemStack held = before.held();
        double moles = furnace.crucible().contents().totalMoles();
        Op op = null;
        if (!before.lit() && furnace.isLit()) {
            op = new Op(before.second(), Kind.LIGHT, "");
        } else if (before.open() != furnace.lidOpen()) {
            op = new Op(before.second(), Kind.LID, "");
        } else if (furnace.fuelCount() > before.fuel()) {
            op = new Op(before.second(), Kind.FUEL, Store.id(held));
        } else if (moles > before.moles() + 1e-9) {
            op = new Op(before.second(), Kind.CHARGE, Store.id(held));
        } else if (moles < before.moles() - 1e-9) {
            TRTRItems.CastShape shape = TRTRItems.CastShape.ofMold(held);
            if (shape != null) {
                op = new Op(before.second(), Kind.CAST, shape.key());
            } else if (held.is(SettlerModule.COIN_MOLD.get())) {
                op = new Op(before.second(), Kind.CAST, Coins.SHAPE);
            } else if (held.getItem() instanceof ShovelItem) {
                op = new Op(before.second(), Kind.SKIM, "");
            }
        }
        if (op != null) recording.ops.add(op);
    }

    private static void say(Player player, Component message) {
        player.displayClientMessage(message, true);
    }

    private ChargeSheets() {}
}
