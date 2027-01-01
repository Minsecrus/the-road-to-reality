package com.trtr.fluid;

import com.trtr.TRTR;
import com.trtr.bronze.BronzeModule;
import com.trtr.chem.Solution;
import com.trtr.haulage.Carried;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * 流体模块的事件接线：潜行拿陶罐右键把它放成方块、空气每秒一步、带液体的容器的提示。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class FluidInteractions {
    /** 潜行 + 陶罐右键方块：把陶罐放下来（青铜模块的陶罐是普通物品，这里替它接上"可放置"）。
     * 铸铁锅（ironworks 的铸件）同样：放下成一口 1000 mB 的铸铁蒸发锅（docs/014 盐饼在铸铁锅里熬）。 */
    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        ItemStack held = event.getItemStack();
        Player player = event.getEntity();
        if (!player.isShiftKeyDown()) {
            return;
        }
        VesselKind kind = held.is(BronzeModule.JAR.get()) ? VesselKind.EARTHEN_JAR
                : held.is(com.trtr.ironworks.IronworksModule.CAST_IRON_POT.get()) ? VesselKind.CAST_IRON_POT : null;
        if (kind == null) {
            return;
        }
        if (placeJar(event.getLevel(), event.getPos().relative(event.getFace() == null ? net.minecraft.core.Direction.UP : event.getFace()),
                player, held, kind)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
        }
    }

    /** 把手里的陶罐（或铸铁锅）放到 pos；里面的水或溶液跟着进方块。 */
    public static boolean placeJar(Level level, BlockPos pos, Player player, ItemStack jar, VesselKind kind) {
        if (!level.getBlockState(pos).canBeReplaced() || !level.mayInteract(player, pos)) {
            return false;
        }
        if (level.isClientSide()) {
            return true;
        }
        Solution content = FluidItems.content(jar);
        level.setBlock(pos, FluidModule.block(kind).defaultBlockState(), 3);
        if (level.getBlockEntity(pos) instanceof VesselBlockEntity vessel) {
            vessel.setSolution(content);
        }
        level.playSound(null, pos, SoundEvents.DECORATED_POT_PLACE, SoundSource.BLOCKS, 0.8F, 1.0F);
        if (!player.hasInfiniteMaterials()) {
            jar.shrink(1);
        }
        return true;
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level && level.getGameTime() % 20 == 0) {
            Atmosphere.step(level);
        }
    }

    private static final int COOLING_TICKS = 100;

    /** 背着、拿着的热溶液会凉。 */
    @SubscribeEvent
    public static void onPlayerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        var player = event.getEntity();
        if (player.level().isClientSide() || player.tickCount % COOLING_TICKS != 0) return;
        double ambient = Atmosphere.ambientK(player.level(), player.blockPosition());
        var carried = Carried.of(player);
        for (int slot = 0; slot < carried.getContainerSize(); slot++) FluidItems.cool(carried.getItem(slot), COOLING_TICKS / 20, ambient);
        carried.setChanged();
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        if (event.getItemStack().getItem() instanceof net.minecraft.world.item.BlockItem item && item.getBlock() instanceof PipeBlock pipe) {
            pipeTooltip(event.getToolTip(), pipe);
        }
        FluidContent content = event.getItemStack().get(FluidModule.FLUID.get());
        if (content == null) {
            return;
        }
        Solution solution = content.toSolution();
        event.getToolTip().add(Component.translatable("tooltip.trtr.fluid", Math.round(solution.volumeMb()),
                FluidItems.capacity(event.getItemStack())).withStyle(ChatFormatting.GRAY));
        if (solution.temperatureK() > 303) {
            event.getToolTip().add(Component.translatable(solution.temperatureK() > 330 ? "tooltip.trtr.fluid_hot" : "tooltip.trtr.fluid_warm")
                    .withStyle(ChatFormatting.GOLD));
        }
        solution.solutes().asMap().entrySet().stream().sorted((a, b) -> Double.compare(b.getValue(), a.getValue())).limit(4)
                .forEach(entry -> event.getToolTip().add(Component.literal("  ")
                        .append(Component.translatable("substance.trtr." + entry.getKey().id()))
                        .append(String.format(java.util.Locale.ROOT, " %.2f mol/L", solution.concentration(entry.getKey())))
                        .withStyle(ChatFormatting.DARK_GRAY)));
    }

    /** 铺线之前就算得出的：坡多陡过多少水、送多少水一路损失多高、承得住多高。都由管径和管壁算出来。 */
    private static void pipeTooltip(java.util.List<Component> lines, PipeBlock pipe) {
        com.trtr.process.PipeFlow.Bore bore = pipe.bore();
        int at = Math.min(1, lines.size());
        if (!pipe.gravityOnly()) lines.add(at, Component.translatable("tooltip.trtr.pipe.holds", pipe.maxHead()).withStyle(ChatFormatting.DARK_GRAY));
        lines.add(at, Component.translatable("tooltip.trtr.pipe.bend", rounded(com.trtr.process.PipeFlow.BEND_DIAMETERS * bore.diameter())).withStyle(ChatFormatting.DARK_GRAY));
        if (!pipe.gravityOnly()) {
            lines.add(at, Component.translatable("tooltip.trtr.pipe.loss", Math.round(FluidTransport.PUMP_MB),
                    rounded(com.trtr.process.PipeFlow.loss(FluidTransport.PUMP_MB, bore.resistance(100)))).withStyle(ChatFormatting.DARK_GRAY));
        }
        lines.add(at, Component.translatable("tooltip.trtr.pipe.flow", Math.round(com.trtr.process.PipeFlow.flow(1, bore.resistance(10))),
                Math.round(com.trtr.process.PipeFlow.flow(1, bore.resistance(100)))).withStyle(ChatFormatting.DARK_GRAY));
    }

    private static String rounded(double value) {
        return String.format(java.util.Locale.ROOT, value < 10 ? "%.1f" : "%.0f", value);
    }

    private FluidInteractions() {}
}
