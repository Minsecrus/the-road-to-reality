package com.trtr.compat.jade;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.trtr.block.CharcoalHeapBlock;
import com.trtr.block.DryingRackBlock;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.block.entity.FirewoodStackBlockEntity;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.compat.recipes.EntryText;
import com.trtr.compat.recipes.InfoGate;
import com.trtr.forge.ForgeHearthBlockEntity;
import com.trtr.lime.AnnealingOvenBlockEntity;
import com.trtr.lime.GlassFurnaceBlockEntity;
import com.trtr.lime.SlakingPitBlockEntity;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.multiblock.MasonryScan;
import com.trtr.multiblock.MultiblockCoreBlockEntity;
import com.trtr.network.PowerSettlement;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.CharcoalHeap;
import com.trtr.process.Describing;
import com.trtr.process.Instrument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 看向设备时的悬浮信息（docs/022 六）。在服务端按提问的玩家生成：默认只有玩家空手右键也能看到的
 * 那一行状态和定性描述；温度、砌体参数这些数值只在提问的玩家手边有读数仪器（{@link InfoGate#instruments}）时才加上，
 * 所以读不到数值的玩家的客户端根本收不到它们。
 *
 * 本类不引用 Jade，游戏测试可以在没有 Jade 的服务器上直接调用。
 */
public final class DeviceStatus {
    /** 带方块实体的设备：服务端调用。不认识的方块实体返回空表。 */
    public static List<Component> lines(BlockEntity entity, @Nullable Player player) {
        Set<Instrument> reach = InfoGate.get().instruments(player);
        List<Component> lines = new ArrayList<>();
        if (entity instanceof KilnBlockEntity kiln) {
            lines.add(kiln.status());
            temperature(lines, kiln.temperature(), reach);
        } else if (entity instanceof CrucibleFurnaceBlockEntity furnace) {
            lines.add(furnace.status());
            if (furnace.blastSeconds() > 0) {
                lines.add(Component.translatable("jade.trtr.blast"));
            }
            temperature(lines, furnace.temperature(), reach);
        } else if (entity instanceof ForgeHearthBlockEntity hearth) {
            lines.add(hearth.status());
            if (hearth.blastSeconds() > 0) {
                lines.add(Component.translatable(hearth.blowingHard() ? "jade.trtr.blast_hard" : "jade.trtr.blast"));
            }
            temperature(lines, hearth.temperature(), reach);
        } else if (entity instanceof FirewoodStackBlockEntity stack) {
            firewoodStack(lines, stack);
        } else if (entity instanceof MultiblockCoreBlockEntity core) {
            masonry(lines, core, reach);
        } else if (entity instanceof AnnealingOvenBlockEntity oven) {
            lines.add(oven.status());
            temperature(lines, oven.temperature(), reach);
        } else if (entity instanceof com.trtr.vacuum.ExhaustBenchBlockEntity bench) {
            lines.add(bench.status());
        } else if (entity instanceof com.trtr.vacuum.ValveBenchBlockEntity bench) {
            lines.add(bench.status());
        } else if (entity instanceof SlakingPitBlockEntity pit && pit.getLevel() != null) {
            lines.add(pit.status(pit.getLevel().getGameTime()));
        } else if (entity instanceof MechanicalBlockEntity machine) {
            mechanical(lines, machine);
        }
        return lines;
    }

    /** 手边有读数仪器（火色卡、温度计、高温计）的玩家才收得到带数字的行。 */
    public static boolean readsNumbers(Set<Instrument> reach) {
        return reach.contains(Instrument.FIRE_COLOUR_CARD) || reach.contains(Instrument.MERCURY_THERMOMETER)
                || reach.contains(Instrument.PYROMETER);
    }

    /** 温度行：只有仪器在这个温度下读得出区间或数值时才加，读法与炉况文字相同（Descriptor.fire）。 */
    private static void temperature(List<Component> lines, double temperatureK, Set<Instrument> reach) {
        if (Describing.fire(temperatureK, reach).kind() != Describing.FireKind.COLOUR) {
            lines.add(Component.translatable("jade.trtr.temperature", EntryText.temperature(temperatureK, null, reach)));
        }
    }

    /** 闷烧到了哪一段：只说看烟能看出来的（022 烟的颜色），不报步数。 */
    public static String heapPhase(boolean lit, int steps) {
        if (!lit) return "unlit";
        if (steps * 3 < CharcoalHeap.STEPS) return "drying";
        if (steps * 3 < CharcoalHeap.STEPS * 2) return "tarring";
        return "charring";
    }

    private static void firewoodStack(List<Component> lines, FirewoodStackBlockEntity stack) {
        boolean lit = stack.getBlockState().getValue(FirewoodStackBlock.LIT);
        lines.add(Component.translatable("jade.trtr.heap." + heapPhase(lit, stack.steps())));
        if (lit && stack.getLevel() != null) {
            int open = FirewoodStackBlock.openFaces(stack.getLevel(), stack.getBlockPos());
            lines.add(Component.translatable(open == 0 ? "jade.trtr.heap.sealed" : "jade.trtr.heap.leaking"));
        }
    }

    private static void masonry(List<Component> lines, MultiblockCoreBlockEntity core, Set<Instrument> reach) {
        MasonryScan scan = core.scan();
        if (scan == null) {
            return;
        }
        if (!scan.valid()) {
            lines.add(Component.translatable("jade.trtr.structure_invalid", core.structureStatus()));
            return;
        }
        lines.add(Component.translatable("jade.trtr.structure_valid"));
        lines.add(Component.translatable("jade.trtr.fire_fuel", core.fireColorText(), core.fuelCount()));
        if (core instanceof GlassFurnaceBlockEntity glass) {
            lines.add(Component.translatable(glass.glass().isEmpty() ? "jade.trtr.pot_empty"
                    : glass.ready() ? "jade.trtr.pot_ready" : "jade.trtr.pot_melting"));
        }
        if (readsNumbers(reach)) {
            lines.add(core.structureStatus());
        }
        temperature(lines, core.temperature(), reach);
    }

    /** 机械网络成员：转还是不转，加上空手右键本来就显示的轴速。 */
    private static void mechanical(List<Component> lines, MechanicalBlockEntity machine) {
        if (!machine.networkRefused()) {
            lines.add(Component.translatable("jade.trtr.network." + networkState(machine.lastResult())));
        }
        lines.add(machine.status());
    }

    public static String networkState(PowerSettlement.Result result) {
        if (result.line().jammed()) return "jammed";
        if (result.speed() > 0) {
            // a machine with work in it that turns well below its rated speed; a plain shaft has no speed of its own
            return result.torque() > 0 && result.ratio() < 0.9 ? "strained" : "running";
        }
        return result.stalled() ? "stalled" : "idle";
    }

    /** 没有方块实体、状态都在方块状态里的方块：客户端直接读。不认识的方块返回 null。 */
    @Nullable
    public static Component stateLine(BlockState state) {
        if (state.getBlock() instanceof DryingRackBlock) {
            return Component.translatable("jade.trtr.drying_rack." + state.getValue(DryingRackBlock.STAGE));
        }
        if (state.getBlock() instanceof CharcoalHeapBlock) {
            return Component.translatable("jade.trtr.charcoal_heap." + state.getValue(CharcoalHeapBlock.COUNT));
        }
        return null;
    }

    private DeviceStatus() {}
}
