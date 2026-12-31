package com.trtr.grid;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.trtr.TRTR;
import com.trtr.compat.api.Climate;
import com.trtr.electric.ElectricLink;
import com.trtr.electric.ElectricNetwork;
import com.trtr.integration.MachineHazards;
import com.trtr.integration.ProgressLinks;
import com.trtr.network.ElectricNode;
import com.trtr.network.NetworkGraph;
import com.trtr.process.Conductors;
import com.trtr.process.PowerLines;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * 架空线会出的事（docs/041）：瓷瓶扛不住电压就闪络，雷打下来没有避雷线也闪；带高压的线碰着东西、靠近活物都打火；
 * 冰压断线。瓷瓶和过载是线路自己的规矩，一直算；打雷、结冰、碰线、伤人归游戏规则 trtrMachineHazards 管。
 *
 * <p>开销：只看加载着的线，每秒一遍；沿线查方块五秒一遍，而且只查带高压的。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class LineHazards {
    /** 雷落在支架多少格以内就打在支架上。真的引雷半径是 14 × 塔高^0.6，十米高的杆有五十多米；原版落雷太密，按比例收小。 */
    private static final int STRIKE_RADIUS = 16;
    /** 一座支架闪络以后歇多久再闪，刻。 */
    private static final int QUIET_TICKS = 100;
    /** 出了事，多少格以内的玩家看到提示。 */
    private static final double HEARD = 48;
    /** 离两头这么远以内不查障碍：线总要接到房子和机器上去。 */
    private static final double CLEAR_OF_ENDS = 2;
    private static final double CLEARANCE = 0.65;
    /** 这么多米的线路算得上“远”。 */
    private static final double FAR = 100;

    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level) LineData.get(level).joinAll();
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        long time = level.getGameTime();
        if (time % 10 != 0) return;
        LineData data = LineData.get(level);
        if (data.supports().isEmpty()) return;
        boolean hazards = MachineHazards.enabled(level);
        List<LineSpan> live = new ArrayList<>();
        for (LineSpan span : data.spans()) {
            if (span.isUp() && loaded(level, span)) live.add(span);
        }
        if (hazards) live.stream().filter(span -> span.a.volts() > 0).forEach(span -> shock(level, span));
        if (time % 40 == 0) data.keepLoaded();
        if (time % 20 != 0) return;
        for (LineSpan span : live) weather(data, span, hazards);
        insulation(data);
        if (time % 100 == 0) {
            data.prune();
            farLight(level, data);
        }
        if (time % 100 == 0 && hazards) {
            for (LineSpan span : live) if (span.a.volts() > PowerLines.HIGH_VOLTS) touching(level, span);
        }
    }

    /** 有人在旁边、正在用电的终端，隔着百米以上的线连着另一个终端：点亮进度树的节点。 */
    private static void farLight(ServerLevel level, LineData data) {
        for (LineSupport support : data.supports()) {
            if (!support.terminal || support.amperes() <= 0 || !level.isLoaded(support.pos)) continue;
            Map<LineSupport, Double> metres = new HashMap<>(Map.of(support, 0.0));
            ArrayDeque<LineSupport> queue = new ArrayDeque<>(List.of(support));
            while (!queue.isEmpty()) {
                LineSupport at = queue.poll();
                if (at.terminal && metres.get(at) >= FAR) {
                    ProgressLinks.near(level, support.pos, "electric/long_line");
                    break;
                }
                for (LineSpan span : at.spans()) {
                    if (span.isUp() && metres.putIfAbsent(span.other(at), metres.get(at) + span.length) == null) queue.add(span.other(at));
                }
            }
        }
    }

    private static boolean loaded(ServerLevel level, LineSpan span) {
        return level.isLoaded(span.a.pos) || level.isLoaded(span.b.pos);
    }

    // ---- ice and heat

    private static void weather(LineData data, LineSpan span, boolean hazards) {
        ServerLevel level = data.level();
        BlockPos at = level.isLoaded(span.a.pos) ? span.a.pos : span.b.pos;
        boolean snowing = hazards && level.isRaining() && Climate.isFreezing(level, at) && level.canSeeSky(at.above());
        boolean warm = span.amperes() > PowerLines.ICE_FREE_LOAD * Conductors.WIRE_AMPACITY;
        ice(data, span, snowing && !warm ? PowerLines.ICE_MM_PER_SECOND : -2 * PowerLines.ICE_MM_PER_SECOND);
    }

    /** 结上（正）或化掉（负）一层冰；太厚就压断。 */
    static void ice(LineData data, LineSpan span, double mm) {
        span.iceMm = Math.clamp(span.iceMm + mm, 0, PowerLines.MAX_ICE_MM);
        double limit = PowerLines.iceLimit(span.conductor, span.length);
        if (span.iceMm > limit) {
            data.fall(span, LineSpan.Down.ICE);
            return;
        }
        boolean strained = span.iceMm > 0.7 * limit || PowerLines.heatStep(span.heat, span.amperes()) == 3;
        if (strained && !span.warned) {
            tell(data.level(), span.a.pos, span.b.pos, Component.translatable("message.trtr.line." + (span.iceMm > 0.7 * limit ? "ice_warning" : "heat_warning")));
        }
        span.warned = strained;
        settleLooks(data, span);
    }

    /** 冰和热各分几级，级数变了客户端才重画。 */
    static void settleLooks(LineData data, LineSpan span) {
        int ice = PowerLines.iceStep(span.iceMm), heat = PowerLines.heatStep(span.heat, span.amperes());
        if (ice == span.shownIce && heat == span.shownHeat) return;
        span.shownIce = ice;
        span.shownHeat = heat;
        data.sync(span);
    }

    static void fallen(ServerLevel level, LineSpan span) {
        for (LineSupport end : List.of(span.a, span.b)) {
            level.playSound(null, end.pos, SoundEvents.CHAIN_BREAK, SoundSource.BLOCKS, 2.0F, 0.5F);
        }
        tell(level, span.a.pos, span.b.pos, Component.translatable("message.trtr.line.fell." + span.down().name().toLowerCase(java.util.Locale.ROOT)));
    }

    // ---- insulators

    /** 每张网里耐压差得最多的那座先闪；它一闪，全网的电压就垮了，别的不闪。 */
    private static void insulation(LineData data) {
        ServerLevel level = data.level();
        NetworkGraph<BlockPos, ElectricNode, ElectricLink> graph = ElectricNetwork.TYPE.graph(level);
        Map<Object, LineSupport> worst = new HashMap<>();
        Map<Object, Double> margin = new HashMap<>();
        for (LineSupport support : data.supports()) {
            if (support.spans().isEmpty() || support.volts() <= 0) continue;
            double strain = support.volts() / PowerLines.holds(support.layers(), wet(level, support.pos));
            if (strain > PowerLines.CORONA && level.isLoaded(support.pos)) corona(level, support);
            Object network = graph.component(support.pos);
            if (strain > 1 && network != null && strain > margin.getOrDefault(network, 1.0)) {
                margin.put(network, strain);
                worst.put(network, support);
            }
        }
        for (LineSupport support : worst.values()) {
            if (level.getGameTime() < support.quietUntil) continue;
            flashOver(level, support, Component.translatable("message.trtr.line.flash_voltage", SupportBlockEntity.number(support.volts()),
                    SupportBlockEntity.number(PowerLines.holds(support.layers(), wet(level, support.pos)))));
        }
    }

    private static boolean wet(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.isRainingAt(pos.above(2));
    }

    private static void corona(ServerLevel level, LineSupport support) {
        Vec3 at = Vec3.atCenterOf(support.pos);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y + 0.3, at.z, 3, 0.8, 0.3, 0.8, 0);
    }

    /**
     * 闪络：电弧顺着瓷瓶接了地，等于短路。有断路器或熔断器就跳开，瓷瓶没事；没有保护，电弧把一层瓷瓶烧裂，
     * 一层都不剩时线掉下来。
     */
    static void flashOver(ServerLevel level, LineSupport support, Component why) {
        support.quietUntil = level.getGameTime() + QUIET_TICKS;
        boolean cleared = shortCircuit(level, support);
        LineData data = LineData.get(level);
        if (!cleared && support.layers() > 0) {
            if (support.layers() == 1) {
                for (LineSpan span : List.copyOf(support.spans())) data.fall(span, LineSpan.Down.FLASHOVER);
            }
            data.setLayers(support, support.layers() - 1);
        }
        if (level.isLoaded(support.pos)) {
            Vec3 at = Vec3.atCenterOf(support.pos);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y + 0.3, at.z, 60, 0.9, 0.5, 0.9, 0.2);
            level.sendParticles(ParticleTypes.FLASH, at.x, at.y + 0.3, at.z, 1, 0, 0, 0, 0);
            level.playSound(null, support.pos, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.BLOCKS, 1.5F, 1.5F);
        }
        tell(level, support.pos, support.pos, why.copy().append(Component.translatable(cleared ? "message.trtr.line.cleared" : "message.trtr.line.cracked")));
    }

    /**
     * 从短路的地方往外找，每条路上碰到的第一只熔断器、断路器跳开，再远的不动：故障只切掉这一段。
     * 返回有没有保护动作。
     */
    static boolean shortCircuit(ServerLevel level, LineSupport at) {
        NetworkGraph<BlockPos, ElectricNode, ElectricLink> graph = ElectricNetwork.TYPE.graph(level);
        if (graph.node(at.pos) != at) return false;
        List<ElectricNetwork.Protective> open = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>(List.of(at.pos));
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(seen);
        while (!queue.isEmpty()) {
            BlockPos pos = queue.poll();
            if (graph.node(pos) instanceof ElectricNetwork.Protective protective && protective.isFuse()) {
                open.add(protective);
                continue;
            }
            for (BlockPos next : graph.links(pos).keySet()) if (seen.add(next)) queue.add(next);
        }
        open.forEach(ElectricNetwork.Protective::trip);
        return !open.isEmpty();
    }

    // ---- things too near

    /** 线（连同高压要让开的那一圈）碰到的第一格方块或水；没有返回 null。没加载的地方看不见，不算。 */
    static BlockPos obstacle(ServerLevel level, LineEnd a, LineEnd b, int heat, int ice) {
        for (LineEnd.Strand strand : LineEnd.strands(a, b)) {
            double span = strand.span();
            Vec3 aside = new Vec3(strand.to().z - strand.from().z, 0, strand.from().x - strand.to().x).normalize().scale(CLEARANCE);
            BlockPos last = null;
            for (double at = CLEAR_OF_ENDS; at <= span - CLEAR_OF_ENDS; at += 0.5) {
                Vec3 point = strand.at(at / span, heat, ice);
                BlockPos centre = BlockPos.containing(point);
                if (centre.equals(last)) continue;
                last = centre;
                for (Vec3 near : new Vec3[] {point, point.add(aside), point.subtract(aside), point.subtract(0, CLEARANCE, 0)}) {
                    BlockPos cell = BlockPos.containing(near);
                    if (level.isLoaded(cell) && inTheWay(level, cell)) return cell;
                }
            }
        }
        return null;
    }

    private static boolean inTheWay(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return !state.isAir() && !(state.getBlock() instanceof SupportBlock)
                && (!state.getFluidState().isEmpty() || !state.getCollisionShape(level, pos).isEmpty());
    }

    /** 树长高了、房子盖到线边上：高压隔着空气打过去，能烧的着火。 */
    private static void touching(ServerLevel level, LineSpan span) {
        LineSupport near = level.isLoaded(span.a.pos) ? span.a : span.b;
        if (level.getGameTime() < near.quietUntil) return;
        BlockPos cell = obstacle(level, span.a.end(), span.b.end(), span.shownHeat, span.shownIce);
        if (cell == null) return;
        flashOver(level, near, Component.translatable("message.trtr.line.flash_contact", cell.getX(), cell.getY(), cell.getZ()));
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, cell.getX() + 0.5, cell.getY() + 1, cell.getZ() + 0.5, 30, 0.4, 0.3, 0.4, 0.1);
        BlockPos above = cell.above();
        if (level.getBlockState(cell).isFlammable(level, cell, Direction.UP) && level.getBlockState(above).isAir()) {
            level.setBlockAndUpdate(above, BaseFireBlock.getState(level, above));
        }
    }

    /** 活物碰到带电的线；高压不用碰到。鸟停在一根线上没事，它没接着地。 */
    private static void shock(ServerLevel level, LineSpan span) {
        LineEnd.Strand[] strands = LineEnd.strands(span.a.end(), span.b.end());
        AABB box = new AABB(strands[0].from(), strands[0].to());
        for (LineEnd.Strand strand : strands) box = box.minmax(new AABB(strand.from(), strand.to()));
        double reach = PowerLines.reach(span.a.volts());
        box = box.expandTowards(0, -PowerLines.sag(span.length, 0.5, span.shownHeat, span.shownIce), 0).inflate(reach);
        for (LivingEntity body : level.getEntitiesOfClass(LivingEntity.class, box, body -> body.isAlive() && !(body instanceof FlyingAnimal))) {
            for (LineEnd.Strand strand : strands) {
                if (distance(strand, body.getBoundingBox(), span) > reach) continue;
                body.hurt(level.damageSources().lightningBolt(), Conductors.shock(span.a.volts(), span.amperes()));
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, body.getX(), body.getY(0.8), body.getZ(), 12, 0.3, 0.4, 0.3, 0.1);
                break;
            }
        }
    }

    private static double distance(LineEnd.Strand strand, AABB body, LineSpan span) {
        Vec3 along = strand.to().subtract(strand.from());
        double part = Math.clamp(body.getCenter().subtract(strand.from()).dot(along) / along.lengthSqr(), 0, 1);
        return Math.sqrt(body.distanceToSqr(strand.at(part, span.shownHeat, span.shownIce)));
    }

    // ---- lightning

    /** 落在线路附近的雷打到最近的杆顶。架了避雷线的，雷顺着它入地；没有的，瓷瓶闪络。 */
    @SubscribeEvent
    public static void onEntityJoin(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof LightningBolt bolt) || !(event.getLevel() instanceof ServerLevel level) || !MachineHazards.enabled(level)) return;
        if (level.getBlockState(BlockPos.containing(bolt.position().add(0, -1.0E-6, 0))).getBlock() instanceof LightningRodBlock) return;
        LineSupport struck = null;
        double nearest = STRIKE_RADIUS;
        for (LineSupport support : LineData.get(level).supports()) {
            if (!support.kind.tall() || support.spans().isEmpty() || !level.isLoaded(support.pos)) continue;
            double away = support.end().centre().subtract(bolt.position()).horizontalDistance();
            if (away < nearest) {
                nearest = away;
                struck = support;
            }
        }
        if (struck != null) strike(level, struck, bolt);
    }

    private static void strike(ServerLevel level, LineSupport support, LightningBolt bolt) {
        bolt.moveTo(support.pos.getX() + 0.5, support.pos.getY() + 1.8, support.pos.getZ() + 0.5);
        bolt.setVisualOnly(true); // it goes down the pole, not into the ground around it
        if (support.earthed()) tell(level, support.pos, support.pos, Component.translatable("message.trtr.line.strike_earthed"));
        else flashOver(level, support, Component.translatable("message.trtr.line.strike"));
    }

    private static void tell(ServerLevel level, BlockPos a, BlockPos b, Component message) {
        for (ServerPlayer player : level.players()) {
            if (player.blockPosition().closerThan(a, HEARD) || player.blockPosition().closerThan(b, HEARD)) player.displayClientMessage(message, true);
        }
    }

    private LineHazards() {}
}
