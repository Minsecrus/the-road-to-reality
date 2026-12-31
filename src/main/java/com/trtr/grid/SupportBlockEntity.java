package com.trtr.grid;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.trtr.crafting.KnappingMenu;
import com.trtr.electric.ElectricBlock;
import com.trtr.electric.ElectricEndpoint;
import com.trtr.electric.ElectricModule;
import com.trtr.network.ElectricNode;
import com.trtr.process.PowerLines;
import com.trtr.process.Ropeway;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.ropeway.RopewayModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 支架的方块实体只管手上的活和让客户端看见；状态在 {@link LineSupport} 里。
 *
 * <p>拿线卷先后右键两座支架放一档线；钢丝绳再走一遍，就架上避雷线。瓷瓶右键加一层，木棍敲冰，
 * 断了的线拿一卷同样的线接上。蹲下空手：收回一档线，没有线就拆瓷瓶。
 */
public class SupportBlockEntity extends BlockEntity implements ElectricEndpoint, ElectricBlock.Handler {
    /** 客户端：接在这座支架上的线。 */
    private List<LineSpan.View> views = List.of();
    /** 渲染器存算好的点，线变了就清掉。 */
    public Object drawn;

    public SupportBlockEntity(BlockPos pos, BlockState state) {
        super(GridModule.SUPPORT_ENTITY.get(), pos, state);
    }

    /** 服务端：这里的支架。 */
    public LineSupport support() {
        return level instanceof ServerLevel server && getBlockState().getBlock() instanceof SupportBlock block
                ? block.support(server, worldPosition, getBlockState()) : null;
    }

    public List<LineSpan.View> views() {
        return views;
    }

    // ---- the electric endpoint

    @Override
    public ElectricNode electricNode() {
        return support();
    }

    @Override
    public boolean ensureElectricJoined() {
        LineSupport support = support();
        return support != null && LineData.get((ServerLevel) level).ensureJoined(support);
    }

    @Override
    public void refreshElectricLinks() {
        LineSupport support = isRemoved() ? null : support();
        if (support != null) LineData.get((ServerLevel) level).refresh(support);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        LineSupport support = support();
        if (support == null) return;
        LineData data = LineData.get((ServerLevel) level);
        data.refresh(support);
        data.show(support); // the line may have changed while this chunk was away
    }

    // ---- hands

    private static boolean isCoil(ItemStack held) {
        return held.is(GridModule.CONDUCTOR_COIL.get()) || held.is(GridModule.STEEL_CORED_COIL.get());
    }

    @Override
    public boolean wants(ItemStack held) {
        return isCoil(held) || held.is(RopewayModule.WIRE_ROPE.get()) || held.is(ElectricModule.PORCELAIN_INSULATOR.get()) || held.is(Items.STICK);
    }

    private static Component say(String key, Object... args) {
        return Component.translatable("message.trtr.line." + key, args);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        LineSupport support = support();
        if (support == null) return;
        Component answer;
        if (held.is(Items.STICK)) answer = knock(support);
        else if (support.volts() > 0) answer = say("live", number(support.volts()));
        else if (held.is(ElectricModule.PORCELAIN_INSULATOR.get())) answer = insulate(support, player, held);
        else answer = isCoil(held) && repair(support, player, held) ? say("spliced") : run(support, player, held);
        player.displayClientMessage(answer, true);
    }

    private Component insulate(LineSupport support, Player player, ItemStack held) {
        if (support.layers() >= support.kind.maxLayers) return say("insulators_full", support.kind.maxLayers, number(PowerLines.holds(support.layers(), true)));
        if (held.getCount() < support.kind.perLayer && !player.hasInfiniteMaterials()) return say("insulators_few", support.kind.perLayer);
        held.consume(support.kind.perLayer, player);
        LineData.get((ServerLevel) level).setLayers(support, support.layers() + 1);
        sound(SoundEvents.DECORATED_POT_PLACE, 1.2F);
        return say("insulators", support.layers(), number(PowerLines.holds(support.layers(), true)));
    }

    private Component knock(LineSupport support) {
        double most = 0;
        for (LineSpan span : support.spans()) {
            most = Math.max(most, span.iceMm);
            span.iceMm = 0;
            span.warned = false;
            LineHazards.settleLooks(LineData.get((ServerLevel) level), span);
        }
        if (most < 1) return status();
        sound(SoundEvents.GLASS_BREAK, 1.4F);
        ((ServerLevel) level).sendParticles(ParticleTypes.SNOWFLAKE, worldPosition.getX() + 0.5, worldPosition.getY() + 0.6, worldPosition.getZ() + 0.5, 30, 0.8, 0.3, 0.8, 0);
        return say("ice_off", number(most));
    }

    /** 断在地上的一档：用一卷同样的线接上，烧坏的那一截还给人。 */
    private boolean repair(LineSupport support, Player player, ItemStack held) {
        for (LineSpan span : support.spans()) {
            if (span.isUp() || !sameLine(span.coil(1), held)) continue;
            LineData.get((ServerLevel) level).raise(span);
            held.consume(1, player);
            KnappingMenu.give(player, ElectricModule.metal(span.metal.toMixture()));
            sound(SoundEvents.CHAIN_PLACE, 1.0F);
            return true;
        }
        return false;
    }

    private static boolean sameLine(ItemStack coil, ItemStack held) {
        ItemStack loose = held.copyWithCount(1);
        loose.remove(RopewayModule.ROPE_END.get());
        return ItemStack.isSameItemSameComponents(coil, loose);
    }

    /** 放线：第一下系住线头，第二下拉紧。 */
    private Component run(LineSupport support, Player player, ItemStack held) {
        BlockPos start = held.get(RopewayModule.ROPE_END.get());
        if (start == null) {
            Component problem = isCoil(held) ? notReady(support) : support.kind.tall() ? null : say("no_peak");
            if (problem != null) return problem;
            held.set(RopewayModule.ROPE_END.get(), worldPosition.immutable());
            return say("tied");
        }
        held.remove(RopewayModule.ROPE_END.get());
        if (start.equals(worldPosition)) return say("untied");
        LineSupport from = LineData.get((ServerLevel) level).support(start);
        if (from == null) return say("end_gone");
        boolean coil = isCoil(held);
        int needed = coil ? PowerLines.coils(length(from, support)) : Ropeway.coils(length(from, support));
        if (held.getCount() < needed && !player.hasInfiniteMaterials()) {
            held.set(RopewayModule.ROPE_END.get(), start);
            return say("coils", needed);
        }
        Component problem = coil ? string(from, support, held) : shield(from, support, needed);
        if (problem != null) return problem;
        held.consume(needed, player);
        sound(SoundEvents.CHAIN_PLACE, 0.8F);
        LineSpan span = between(from, support);
        return coil ? say("strung", number(span.length), number(span.resistanceOhm())) : say("shielded");
    }

    private static double length(LineSupport a, LineSupport b) {
        return a.end().centre().distanceTo(b.end().centre());
    }

    private static LineSpan between(LineSupport a, LineSupport b) {
        for (LineSpan span : a.spans()) if (span.other(a) == b) return span;
        return null;
    }

    private static Component notReady(LineSupport support) {
        if (support.layers() == 0) return say("no_insulators");
        return support.spans().size() >= support.kind.maxSpans ? say("taken", support.kind.maxSpans) : null;
    }

    /** 从 from 到 to 架一档；架成返回 null，否则返回原因。 */
    public static Component string(LineSupport from, LineSupport to, ItemStack coil) {
        Component problem = notReady(from);
        if (problem == null) problem = notReady(to);
        if (problem != null) return problem;
        if (between(from, to) != null) return say("already");
        double length = length(from, to);
        int longest = Math.min(from.kind.maxSpan, to.kind.maxSpan);
        if (length < PowerLines.MIN_SPAN || length > longest) return say("span", number(length), PowerLines.MIN_SPAN, longest);
        ServerLevel level = from.data().level();
        BlockPos obstacle = LineHazards.obstacle(level, from.end(), to.end(), 0, 0);
        if (obstacle != null) return say("blocked", obstacle.getX(), obstacle.getY(), obstacle.getZ());
        LineData.get(level).string(from, to, Composition.of(Compositions.of(coil)));
        return null;
    }

    private static Component shield(LineSupport from, LineSupport to, int ropes) {
        if (!from.kind.tall() || !to.kind.tall()) return say("no_peak");
        LineSpan span = between(from, to);
        if (span == null) return say("no_line");
        if (span.earthed()) return say("already_shielded");
        shield(span, ropes);
        return null;
    }

    static void shield(LineSpan span, int ropes) {
        span.ropes = ropes;
        span.a.data().sync(span);
    }

    /** 收下一档线得回来的东西。 */
    static List<ItemStack> salvage(LineSpan span) {
        List<ItemStack> stacks = new ArrayList<>();
        stacks.add(span.coil(span.coils()));
        if (span.earthed()) stacks.add(new ItemStack(RopewayModule.WIRE_ROPE.get(), span.ropes));
        return stacks;
    }

    static ItemStack insulators(LineSupport support) {
        return new ItemStack(ElectricModule.PORCELAIN_INSULATOR.get(), support.layers() * support.kind.perLayer);
    }

    @Override
    public void useEmpty(Player player) {
        LineSupport support = support();
        if (support == null) return;
        ensureElectricJoined();
        if (player.isShiftKeyDown()) {
            LineData data = LineData.get((ServerLevel) level);
            if (support.volts() > 0) {
                player.displayClientMessage(say("live", number(support.volts())), true);
                return;
            }
            if (!support.spans().isEmpty()) {
                LineSpan span = support.spans().getLast();
                salvage(span).forEach(stack -> KnappingMenu.give(player, stack));
                data.takeDown(span);
                sound(SoundEvents.CHAIN_BREAK, 0.8F);
            } else if (support.layers() > 0) {
                KnappingMenu.give(player, insulators(support));
                data.setLayers(support, 0);
            }
        }
        player.displayClientMessage(status(), true);
    }

    /** 状态行：绝缘、线上的电、每一档，最后是该留神的事。 */
    public Component status() {
        LineSupport support = support();
        if (support == null) return Component.empty();
        MutableComponent text = Component.empty().append(support.layers() == 0 ? say("no_insulators") : say("holds", support.layers(), number(PowerLines.holds(support.layers(), true))));
        double volts = support.volts();
        text.append(" · ").append(volts > 0 ? say("carries", number(volts), number(support.amperes())) : say("dead"));
        for (LineSpan span : support.spans()) {
            text.append(" · ").append(say("one_span", number(span.length), Component.translatable("conductor.trtr." + span.conductor.name().toLowerCase(Locale.ROOT)),
                    number(span.resistanceOhm())));
            if (!span.isUp()) text.append(say("down." + span.down().name().toLowerCase(Locale.ROOT)));
            else if (span.shownHeat > 1) text.append(say("hot", number(span.amperes())));
            else if (span.iceMm >= 1) text.append(say("ice", number(span.iceMm), limit(span)));
        }
        if (volts > 0 && volts > PowerLines.CORONA * PowerLines.holds(support.layers(), true)) text.append(" · ").append(say("corona"));
        if (support.kind.tall() && !support.spans().isEmpty() && !support.earthed()) text.append(" · ").append(say("unshielded"));
        return text;
    }

    private static Component limit(LineSpan span) {
        double limit = PowerLines.iceLimit(span.conductor, span.length);
        return Double.isInfinite(limit) ? say("ice_safe") : say("ice_limit", number(limit));
    }

    private void sound(net.minecraft.sounds.SoundEvent sound, float pitch) {
        level.playSound(null, worldPosition, sound, SoundSource.BLOCKS, 1.0F, pitch);
    }

    static String number(double value) {
        return String.format(Locale.ROOT, value < 10 && value != Math.rint(value) ? "%.2f" : "%.0f", value);
    }

    // ---- what the client draws

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        LineSupport support = support();
        ListTag spans = new ListTag();
        if (support != null) support.spans().forEach(span -> spans.add(span.view().write()));
        tag.put("spans", spans);
        return tag;
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        List<LineSpan.View> read = new ArrayList<>();
        for (Tag each : tag.getList("spans", Tag.TAG_COMPOUND)) read.add(LineSpan.View.read((CompoundTag) each));
        views = List.copyOf(read);
        drawn = null;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
