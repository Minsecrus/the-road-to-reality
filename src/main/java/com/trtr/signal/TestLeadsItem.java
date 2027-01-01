package com.trtr.signal;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.trtr.knowledge.Notebook;
import com.trtr.measure.Gauge;
import com.trtr.measure.Gauges;
import com.trtr.measure.Measures;
import com.trtr.measure.Quantity;
import com.trtr.measure.Stamps;
import com.trtr.measure.Wired;
import com.trtr.process.CurrentLoop;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 万用表和两支表笔（docs/052）。搭在仪表线或端子上读伏数和毫安数；蹲下把蜂鸣器夹在一处，再拿表笔去碰别处，同一路线就响。
 * 它只报量到的两个数，不说哪里坏了：有电压没电流是前头断了，两样都没有是这里和电源已经不通，电流顶过满刻度是线短了。
 */
public class TestLeadsItem extends Item {
    /** 拿表笔就能把零点调准的仪表。返回一句话说调了多少。 */
    public interface Trimmed {
        Component trim(Player player);
    }

    public TestLeadsItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    /** 设备自己也接右键，表笔先来。 */
    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        BlockState state = level.getBlockState(context.getClickedPos());
        boolean ours = state.getBlock() instanceof SignalWireBlock || state.getBlock() instanceof SignalPort || level.getBlockEntity(context.getClickedPos()) instanceof Wired;
        return ours && context.getPlayer() != null ? useOn(context) : InteractionResult.PASS;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        boolean wire = state.getBlock() instanceof SignalWireBlock, port = state.getBlock() instanceof SignalPort;
        if (context.getPlayer() == null || !wire && !port && !(level.getBlockEntity(pos) instanceof Wired)) return InteractionResult.PASS;
        if (!(context.getPlayer() instanceof ServerPlayer player) || !(level instanceof ServerLevel server)) return InteractionResult.sidedSuccess(level.isClientSide());
        ItemStack held = context.getItemInHand();
        if (player.isShiftKeyDown() && level.getBlockEntity(pos) instanceof Trimmed instrument) {
            level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.PLAYERS, 0.3F, 1.8F);
            player.displayClientMessage(instrument.trim(player), true);
        } else if (wire && player.isShiftKeyDown()) {
            clip(held, server, pos, player);
        } else {
            read(held, server, pos, context.getClickedFace(), state, player);
        }
        return InteractionResult.CONSUME;
    }

    private static void clip(ItemStack held, ServerLevel level, BlockPos pos, Player player) {
        GlobalPos here = GlobalPos.of(level.dimension(), pos.immutable());
        boolean off = here.equals(held.get(SignalModule.CLIPPED.get()));
        if (off) held.remove(SignalModule.CLIPPED.get());
        else held.set(SignalModule.CLIPPED.get(), here);
        level.playSound(null, pos, SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.PLAYERS, 0.3F, 1.9F);
        player.displayClientMessage(Component.translatable(off ? "message.trtr.test_leads.unclipped" : "message.trtr.test_leads.clipped"), true);
    }

    private static void read(ItemStack held, ServerLevel level, BlockPos pos, Direction face, BlockState state, ServerPlayer player) {
        SignalLines lines = SignalLines.get(level);
        MutableComponent text = Component.empty();
        if (state.getBlock() instanceof SignalWireBlock) {
            text.append(said(lines.probe(pos)));
            GlobalPos clip = held.get(SignalModule.CLIPPED.get());
            if (clip != null && clip.dimension().equals(level.dimension())) {
                int apart = lines.continuity(clip.pos(), pos);
                text.append(" · ").append(apart < 0 ? Component.translatable("message.trtr.test_leads.silent")
                        : Component.translatable("message.trtr.test_leads.rings", String.format(Locale.ROOT, "%.1f", (apart - 1) * CurrentLoop.WIRE_OHMS)));
                if (apart >= 0) level.playSound(null, pos, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.PLAYERS, 0.5F, 1.5F);
            }
        } else if (state.getBlock() instanceof SignalPort device) {
            List<Direction> sides = new ArrayList<>();
            if (device.port(state, face)) sides.add(face);
            else for (Direction side : Direction.values()) if (device.port(state, side) && lines.role(new SignalLines.Face(pos, side)) != null) sides.add(side);
            for (Direction side : sides) {
                if (!text.getSiblings().isEmpty()) text.append(" · ");
                text.append(Component.translatable("side.trtr." + side.getName())).append(" ").append(said(lines.probe(pos, side)));
            }
        }
        if (text.getSiblings().isEmpty()) {
            Gauge.Reading volts = Measures.read(level, pos, Quantity.VOLTAGE, face, Gauges.VOLTMETER, 0);
            Gauge.Reading amperes = Measures.read(level, pos, Quantity.CURRENT, face, Gauges.AMMETER, 0);
            text.append(Gauge.write(volts.value(), volts.step()) + " V · " + Gauge.write(amperes.value(), amperes.step()) + " A");
        }
        player.displayClientMessage(text, true);
        Notebook.reading(player, Stamps.at(level, pos), "test_leads", "message.trtr.sensor.reads", text.getString());
    }

    private static Component said(SignalLines.Probe probe) {
        return Component.literal(String.format(Locale.ROOT, "%.1f V, %.1f mA", probe.volts(), probe.milliamps()));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.trtr.test_leads").withStyle(ChatFormatting.GRAY));
        GlobalPos clip = stack.get(SignalModule.CLIPPED.get());
        if (clip != null) {
            lines.add(Component.translatable("tooltip.trtr.test_leads.clipped", clip.pos().getX(), clip.pos().getY(), clip.pos().getZ()).withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
