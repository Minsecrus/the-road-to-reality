package com.trtr.control;

import java.util.Locale;
import java.util.function.BiFunction;

import com.trtr.electric.ElectricBlock;
import com.trtr.signal.SignalLines;
import com.trtr.signal.SignalPort;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * 控制屏上的一块：表头、信号灯、按钮、手操器、事件记录仪、画着线路的屏面。一块占一格，玩家自己排成一面墙。
 *
 * <p>正面对着人，屏后接一条仪表线，这块管的就是线那头的东西。挨在一起的几块共用一条电源小母线，接到哪一块都行。
 * 手点在面上哪里就是哪里，不另开界面；只有表头和记录仪点开了看得细一些。
 */
public class WallBlock extends ElectricBlock implements SignalPort {
    public enum Kind { METER, LAMP, BUTTON, SETTER, EVENTS, MIMIC }

    /** 灯和按钮帽的颜色，和它们管什么是一回事（IEC 60073）：红是危险，黄是不正常，这两样要报警；绿、蓝、白只说通没通。 */
    public enum Tint implements StringRepresentable {
        RED, YELLOW, GREEN, BLUE, WHITE;

        boolean alarms() {
            return this == RED || this == YELLOW;
        }

        @Nullable
        static Tint of(DyeColor dye) {
            return switch (dye) {
                case RED -> RED;
                case YELLOW, ORANGE -> YELLOW;
                case GREEN, LIME -> GREEN;
                case BLUE, LIGHT_BLUE, CYAN -> BLUE;
                case WHITE, LIGHT_GRAY -> WHITE;
                default -> null;
            };
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final EnumProperty<Tint> TINT = EnumProperty.create("tint", Tint.class);
    static final EnumProperty<Alarm.Look> LOOK = EnumProperty.create("look", Alarm.Look.class);
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;

    public WallBlock(Properties properties, Kind kind, BiFunction<BlockPos, BlockState, ? extends BlockEntity> factory) {
        super(properties, kind, Block.box(0, 0, 0, 16, 16, 16), factory);
    }

    /** 背后一只端子；表头顶上还有一对越限的触点。 */
    @Override
    public boolean port(BlockState state, Direction side) {
        return side == state.getValue(FACING).getOpposite() && kind() != Kind.MIMIC && kind() != Kind.EVENTS || side == Direction.UP && kind() == Kind.METER;
    }

    @Override
    protected boolean contacts() {
        return true;
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return false;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        boolean front = hit.getDirection() == state.getValue(FACING);
        if (!front && !player.getMainHandItem().isEmpty()) return InteractionResult.PASS; // the next panel is being set against this one
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (level.getBlockEntity(pos) instanceof WallPanelBlockEntity panel) {
            panel.ensureElectricJoined();
            Vec3 at = hit.getLocation().subtract(Vec3.atCenterOf(pos));
            Direction right = state.getValue(FACING).getCounterClockWise();
            panel.press(player, front ? at.x * right.getStepX() + at.z * right.getStepZ() + 0.5 : 0.5, front ? at.y + 0.5 : 0.5);
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof WallPanelBlockEntity panel) {
            if (stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) panel.label(stack.getHoverName().getString());
            panel.placed();
        }
    }

    // ---- 各样的状态

    /** 信号灯。 */
    public static final class Lamp extends WallBlock {
        public Lamp(Properties properties) {
            super(properties.lightLevel(state -> state.getValue(LOOK) == Alarm.Look.DARK ? 0 : 5), Kind.LAMP, WallLampBlockEntity::new);
            registerDefaultState(defaultBlockState().setValue(TINT, Tint.RED).setValue(LOOK, Alarm.Look.DARK));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(TINT, LOOK);
        }
    }

    /** 表头：左下角一盏小灯管越限。 */
    public static final class Meter extends WallBlock {
        public Meter(Properties properties) {
            super(properties, Kind.METER, WallMeterBlockEntity::new);
            registerDefaultState(defaultBlockState().setValue(LOOK, Alarm.Look.DARK));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(LOOK);
        }
    }

    /** 按钮。 */
    public static final class Button extends WallBlock {
        public Button(Properties properties) {
            super(properties, Kind.BUTTON, WallButtonBlockEntity::new);
            registerDefaultState(defaultBlockState().setValue(TINT, Tint.GREEN).setValue(POWERED, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(TINT, POWERED);
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (level.getBlockEntity(pos) instanceof WallButtonBlockEntity button) button.springBack();
        }
    }

    /** 画着线路的屏面：点哪边，哪边就画上一段线；线画到哪一块屏，哪几块就连成一张图。 */
    public static final class Mimic extends WallBlock {
        public static final BooleanProperty UP = BlockStateProperties.UP, DOWN = BlockStateProperties.DOWN, LEFT = BooleanProperty.create("left"), RIGHT = BooleanProperty.create("right");

        public Mimic(Properties properties) {
            super(properties, Kind.MIMIC, WallMimicBlockEntity::new);
            registerDefaultState(defaultBlockState().setValue(UP, false).setValue(DOWN, false).setValue(LEFT, true).setValue(RIGHT, true));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(UP, DOWN, LEFT, RIGHT);
        }

        static BooleanProperty at(double u, double v) {
            double x = u - 0.5, y = v - 0.5;
            return Math.abs(x) > Math.abs(y) ? x > 0 ? RIGHT : LEFT : y > 0 ? UP : DOWN;
        }
    }

    /** 拆掉时把端子从账上勾掉。 */
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moved) {
        if (level instanceof ServerLevel server && !now.is(this)) SignalLines.get(server).detach(pos);
        super.onRemove(state, level, pos, now, moved);
    }
}
