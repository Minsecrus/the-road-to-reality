package com.trtr.block;

import java.util.Locale;
import javax.annotation.Nullable;

import com.trtr.TRTR;
import com.trtr.crafting.KnappingMenu;
import com.trtr.forge.BlastTarget;
import com.trtr.process.FurnaceModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * 一只皮风箱，不管谁在压：手压和脚踏的是 {@link BellowsBlock}，架着摇梁由凸轮轴带的是
 * {@link com.trtr.power.PoweredBellowsBlock}。压一下都是同一个 {@link #stroke}，炉子只收到送进来的空气。
 * <p>
 * 看得见的两件事都在方块状态里：皮囊瘪到哪一步（{@link #BAG}），风嘴接没接进炉壁（{@link #JOINED}）。
 */
public interface Bellows extends Reconnecting {
    /** 风嘴朝哪边。 */
    DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    EnumProperty<Bag> BAG = EnumProperty.create("bag", Bag.class);
    BooleanProperty JOINED = BooleanProperty.create("joined");

    /** 皮囊、接缝只是外观：只通知客户端，不惊动邻居。 */
    int LOOK_ONLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** 皮囊的一个来回。 */
    enum Bag implements StringRepresentable {
        FULL, SINKING, FLAT, FILLING;

        Bag next() {
            return values()[(ordinal() + 1) % values().length];
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** 一下压出来的风够烧这么多刻。踏板和凸轮照这个节拍走，一只风箱就刚好不断风。 */
    int STROKE_TICKS = FurnaceModel.BLAST_PER_PUMP * 20;

    /** 皮囊在这一步停多少刻；{@link Bag#FULL} 是鼓满之后到下一下之前。 */
    int beat(BlockState state, Bag bag);

    // —— 接缝 ——

    /** 这一格有没有地方接风嘴。 */
    static boolean takes(LevelReader level, BlockPos at) {
        return level.hasChunkAt(at) && level.getBlockEntity(at) instanceof BlastTarget target && target.takesBlast();
    }

    @Override
    default boolean unconnected(BlockState state) {
        return !state.getValue(JOINED);
    }

    @Override
    default BlockState reconnected(BlockState state, LevelAccessor level, BlockPos pos) {
        return state.setValue(JOINED, takes(level, pos.relative(state.getValue(FACING))));
    }

    /** 拿着风箱点炉壁，风嘴就对着这面炉壁；放在地上时朝玩家面对的方向。 */
    default BlockState placed(BlockState state, BlockPlaceContext context) {
        Direction wall = context.getClickedFace().getOpposite();
        boolean aimed = wall.getAxis().isHorizontal() && !context.replacingClickedOnBlock()
                && takes(context.getLevel(), context.getClickedPos().relative(wall));
        return reconnected(state.setValue(FACING, aimed ? wall : context.getHorizontalDirection()), context.getLevel(), context.getClickedPos());
    }

    /** 原地转过来以后的样子：顺时针找下一个接得上的炉子，一个也没有就转四分之一圈。 */
    default BlockState turned(BlockState state, LevelAccessor level, BlockPos pos) {
        Direction was = state.getValue(FACING);
        Direction now = was.getClockWise();
        for (Direction side = now; side != was; side = side.getClockWise()) {
            if (takes(level, pos.relative(side))) {
                now = side;
                break;
            }
        }
        return reconnected(state.setValue(FACING, now), level, pos);
    }

    static void turn(Level level, BlockPos pos, BlockState state) {
        level.setBlock(pos, ((Bellows) state.getBlock()).turned(state, level, pos), Block.UPDATE_ALL);
        level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.8F, 0.8F);
    }

    /** 原地换一种压法：方块换成 next，风嘴照旧，拆下来的 taken 还给玩家。 */
    static void refit(Level level, BlockPos pos, BlockState state, BlockState next, Player player, ItemStack fitting, ItemStack taken) {
        level.setBlock(pos, next.setValue(FACING, state.getValue(FACING)).setValue(JOINED, state.getValue(JOINED)), Block.UPDATE_ALL);
        fitting.consume(1, player);
        if (!taken.isEmpty() && !player.hasInfiniteMaterials()) KnappingMenu.give(player, taken);
        level.playSound(null, pos, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.8F, 1.0F);
    }

    /** 放下或用命令摆上时接缝还没算：下一刻补上。 */
    static void settle(BlockState state, Level level, BlockPos pos, BlockState before) {
        if (!level.isClientSide() && !before.is(state.getBlock()) && !state.getValue(JOINED)) {
            level.scheduleTick(pos, state.getBlock(), 1);
        }
    }

    /** 贴着这台设备、风嘴对着它的风箱；没有返回 null。 */
    @Nullable
    static BlockPos against(LevelReader level, BlockPos device) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockState state = level.getBlockState(device.relative(side));
            if (state.getBlock() instanceof Bellows && state.getValue(FACING) == side.getOpposite()) return device.relative(side);
        }
        return null;
    }

    // —— 压一下 ——

    /**
     * 压一个冲程：皮囊瘪下去，风从风嘴出来。接着炉子，火就窜一下；没接着，风从缝里跑了，压的人也不费力气。
     *
     * @param by     压的人；轴带的、工人压的为 null
     * @param effort 风送进炉子时这个人消耗的疲劳值
     * @return 风有没有进炉子
     */
    static boolean stroke(ServerLevel level, BlockPos pos, @Nullable Player by, float effort) {
        return stroke(level, pos, by, effort, 1);
    }

    /** 同上，只压下一程的 part（0～1）：矮凸块顶不到底，送的风也少。 */
    static boolean stroke(ServerLevel level, BlockPos pos, @Nullable Player by, float effort, double part) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof Bellows bellows)) return false;
        BlockState pressed = bellows.reconnected(state, level, pos).setValue(BAG, Bag.SINKING);
        if (pressed != state) level.setBlock(pos, pressed, LOOK_ONLY);
        level.scheduleTick(pos, state.getBlock(), bellows.beat(pressed, Bag.SINKING));
        if (by != null) NeoForge.EVENT_BUS.post(new StrokeEvent(level, pos, pressed, by));

        Direction blows = pressed.getValue(FACING);
        BlockPos nozzle = pos.relative(blows);
        BlastTarget target = pressed.getValue(JOINED) && level.getBlockEntity(nozzle) instanceof BlastTarget found ? found : null;
        boolean blown = target != null && target.blow(com.trtr.process.FurnaceModel.STROKE_MOL * part, Double.NaN);
        level.playSound(null, pos, SoundEvents.PHANTOM_FLAP, SoundSource.BLOCKS, 0.6F, 0.6F);
        double x = pos.getX() + 0.5 + blows.getStepX() * 0.45, y = pos.getY() + 0.2, z = pos.getZ() + 0.5 + blows.getStepZ() * 0.45;
        if (!blown) {
            level.sendParticles(ParticleTypes.POOF, x, y, z, 4, 0.08, 0.05, 0.08, 0.02);
        } else if (target.isLit()) {
            flare(level, target.blownInto(nozzle));
            level.sendParticles(ParticleTypes.FLAME, x, y, z, 2, 0.05, 0.05, 0.05, 0.01);
        } else {
            BlockPos hearth = target.blownInto(nozzle);
            level.sendParticles(ParticleTypes.SMOKE, hearth.getX() + 0.5, hearth.getY() + 1.02, hearth.getZ() + 0.5, 3, 0.15, 0, 0.15, 0.01);
        }
        if (by != null) {
            if (blown) by.causeFoodExhaustion(effort);
            // The bag, the seam and the flames show the rest (docs/022): only what stops the blast from doing anything is said.
            Component warning = target == null ? Component.translatable("message.trtr.bellows_no_furnace") : !blown ? target.status()
                    : !target.isLit() ? Component.translatable("message.trtr.bellows_unlit") : null;
            if (warning != null) by.displayClientMessage(warning, true);
        }
        return blown;
    }

    /** 守炉的工人给炉子送一口风：炉边有风箱就压那一只，没有就直接送。 */
    static void tend(ServerLevel level, BlockPos station, BlastTarget furnace) {
        BlockPos bellows = against(level, station);
        if (bellows == null || !stroke(level, bellows, null, 0)) furnace.blast();
    }

    /** 炉焰随着这一口风窜起来。 */
    private static void flare(ServerLevel level, BlockPos hearth) {
        RandomSource random = level.random;
        for (int i = 0; i < 8; i++) {
            level.sendParticles(ParticleTypes.FLAME, hearth.getX() + 0.2 + 0.6 * random.nextDouble(), hearth.getY() + 1.02,
                    hearth.getZ() + 0.2 + 0.6 * random.nextDouble(), 0, 0, 0.04 + 0.05 * random.nextDouble(), 0, 1);
        }
        level.playSound(null, hearth, SoundEvents.FIRE_AMBIENT, SoundSource.BLOCKS, 1.0F, 1.3F);
    }

    /** 方块的计划刻：皮囊走到下一步，顺便把接缝对上。 */
    static void breathe(BlockState state, ServerLevel level, BlockPos pos) {
        Bellows bellows = (Bellows) state.getBlock();
        BlockState now = bellows.reconnected(state, level, pos);
        if (state.getValue(BAG) != Bag.FULL) {
            Bag next = state.getValue(BAG).next();
            now = now.setValue(BAG, next);
            int wait = bellows.beat(now, next);
            if (wait > 0) level.scheduleTick(pos, state.getBlock(), wait);
        }
        if (now != state) level.setBlock(pos, now, LOOK_ONLY);
    }

    /** 有人压了一下，风还没送出去。配料单靠它记下这一笔，手压脚踏都算。 */
    final class StrokeEvent extends Event {
        private final ServerLevel level;
        private final BlockPos pos;
        private final BlockState state;
        private final Player player;

        private StrokeEvent(ServerLevel level, BlockPos pos, BlockState state, Player player) {
            this.level = level;
            this.pos = pos;
            this.state = state;
            this.player = player;
        }

        public ServerLevel level() {
            return level;
        }

        public BlockPos pos() {
            return pos;
        }

        public Direction blows() {
            return state.getValue(FACING);
        }

        public Player player() {
            return player;
        }
    }

    /** 拿着风箱点炉子的侧面是要把它装上去，不是要掏灰、看炉况。 */
    @EventBusSubscriber(modid = TRTR.MODID)
    final class Aiming {
        @SubscribeEvent
        public static void onUse(PlayerInteractEvent.RightClickBlock event) {
            if (event.getItemStack().getItem() instanceof BlockItem item && item.getBlock() instanceof Bellows
                    && event.getFace() != null && event.getFace().getAxis().isHorizontal() && takes(event.getLevel(), event.getPos())) {
                event.setUseBlock(TriState.FALSE);
            }
        }

        private Aiming() {}
    }
}
