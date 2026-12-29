package com.trtr.compat.jade;

import java.util.ArrayList;
import java.util.List;

import com.trtr.block.CharcoalHeapBlock;
import com.trtr.block.DryingRackBlock;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.block.entity.FirewoodStackBlockEntity;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.block.entity.ThermalBlockEntity;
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
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 看向设备时的悬浮信息（docs/022 六）。在服务端按提问的玩家生成：默认只有玩家空手右键也能看到的
 * 那一行状态和定性描述；温度、砌体参数这些数值只在 {@link InfoGate#showsTemperature} 放行时才加上，
 * 所以读不到数值的玩家的客户端根本收不到它们。
 *
 * 本类不引用 Jade，游戏测试可以在没有 Jade 的服务器上直接调用。
 */
public final class DeviceStatus {
    /** 带方块实体的设备：服务端调用。不认识的方块实体返回空表。 */
    public static List<Component> lines(BlockEntity entity, @Nullable Player player) {
        boolean numbers = InfoGate.get().showsTemperature(player);
        List<Component> lines = new ArrayList<>();
        if (entity instanceof KilnBlockEntity kiln) {
            lines.add(kiln.status());
            temperature(lines, kiln, numbers);
        } else if (entity instanceof CrucibleFurnaceBlockEntity furnace) {
            lines.add(furnace.status());
            if (furnace.blastSeconds() > 0) {
                lines.add(Component.translatable("jade.trtr.blast"));
            }
            temperature(lines, furnace, numbers);
        } else if (entity instanceof ForgeHearthBlockEntity hearth) {
            lines.add(hearth.status());
            if (hearth.blastSeconds() > 0) {
                lines.add(Component.translatable(hearth.blowingHard() ? "jade.trtr.blast_hard" : "jade.trtr.blast"));
            }
            temperature(lines, hearth, numbers);
        } else if (entity instanceof FirewoodStackBlockEntity stack) {
            firewoodStack(lines, stack);
        } else if (entity instanceof MultiblockCoreBlockEntity core) {
            masonry(lines, core, numbers);
        } else if (entity instanceof AnnealingOvenBlockEntity oven) {
            lines.add(oven.status());
            temperature(lines, oven, numbers);
        } else if (entity instanceof SlakingPitBlockEntity pit && pit.getLevel() != null) {
            lines.add(pit.status(pit.getLevel().getGameTime()));
        } else if (entity instanceof MechanicalBlockEntity machine) {
            mechanical(lines, machine);
        }
        return lines;
    }

    private static void temperature(List<Component> lines, ThermalBlockEntity entity, boolean numbers) {
        if (numbers) {
            lines.add(Component.translatable("jade.trtr.temperature", EntryText.temperature(entity.temperature(), null, true)));
        }
    }

    private static void temperature(List<Component> lines, FurnaceBlockEntity entity, boolean numbers) {
        if (numbers) {
            lines.add(Component.translatable("jade.trtr.temperature", EntryText.temperature(entity.temperature(), null, true)));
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

    private static void masonry(List<Component> lines, MultiblockCoreBlockEntity core, boolean numbers) {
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
        if (numbers) {
            lines.add(core.structureStatus());
            temperature(lines, core, true);
        }
    }

    /** 机械网络成员：转还是不转，加上空手右键本来就显示的网络读数。 */
    private static void mechanical(List<Component> lines, MechanicalBlockEntity machine) {
        if (!machine.networkRefused()) {
            lines.add(Component.translatable("jade.trtr.network." + networkState(machine.lastResult())));
        }
        lines.add(machine.status());
    }

    public static String networkState(PowerSettlement.Result result) {
        if (result.ratio() > 0) {
            return result.overloaded() ? "strained" : "running";
        }
        return result.supply() > 0 ? "stalled" : "idle";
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
