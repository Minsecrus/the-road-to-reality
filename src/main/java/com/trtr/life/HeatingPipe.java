package com.trtr.life;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

import com.trtr.fluid.Atmosphere;
import com.trtr.heat.WasteHeat;
import com.trtr.process.Glasshouse;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 散热管：带翅片的铸铁管，一头挨着蒸汽机、锅炉、冷凝器（{@link WasteHeat} 的出热方），一节接一节穿墙进屋。
 * 挨着的那一节收下热，散不掉的往后传，走到哪里暖到哪里。十九世纪的温室和厂房就是用乏汽这样取暖的。
 */
public final class HeatingPipe extends RotatedPillarBlock implements EntityBlock {
    /** 正烫手。 */
    public static final BooleanProperty HOT = BooleanProperty.create("hot");
    private static final VoxelShape X = Block.box(0, 3, 3, 16, 13, 13), Y = Block.box(3, 0, 3, 13, 16, 13), Z = Block.box(3, 3, 0, 13, 13, 16);

    public HeatingPipe(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(HOT, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(HOT);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return switch (state.getValue(AXIS)) {
            case X -> X;
            case Y -> Y;
            case Z -> Z;
        };
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
        if (!state.getValue(HOT)) return;
        if (level.getBlockEntity(pos) instanceof Entity pipe && pipe.watts() > 1) level.scheduleTick(pos, this, 100);
        else level.setBlock(pos, state.setValue(HOT, false), 3);
    }

    /** 一节管子。 */
    public static final class Entity extends BlockEntity implements WasteHeat.Taker, com.trtr.heat.RoomHeater {
        /** 送来的热一阵一阵的，按这么多秒匀开。 */
        private static final double SMOOTH_SECONDS = 20;
        private double watts, given;
        private long at = Long.MIN_VALUE / 2;

        public Entity(BlockPos pos, BlockState state) {
            super(LifeModule.HEATING_PIPE_ENTITY.get(), pos, state);
        }

        /** 这一节正往屋里散多少，W；断了热一会儿就凉。 */
        @Override
        public double watts() {
            double silent = (level.getGameTime() - at) / 20.0;
            return silent <= 1 ? watts : watts * Math.exp(-(silent - 1) / SMOOTH_SECONDS);
        }

        private double take(double joules, double kelvin) {
            long now = level.getGameTime();
            double spent = now == at ? joulesThisSecond : 0;
            double room = Math.max(0, Glasshouse.PIPE_W_PER_K * (kelvin - Atmosphere.ambientK(level, worldPosition)) - spent);
            double taken = Math.min(joules, room);
            if (now != at) {
                watts = watts() * (1 - 1 / SMOOTH_SECONDS);
                joulesThisSecond = 0;
            }
            watts += taken / SMOOTH_SECONDS;
            joulesThisSecond += taken;
            given += taken;
            at = now;
            if (taken > 1 && !getBlockState().getValue(HOT)) {
                level.setBlock(worldPosition, getBlockState().setValue(HOT, true), 3);
                level.scheduleTick(worldPosition, getBlockState().getBlock(), 100);
            }
            return taken;
        }

        private double joulesThisSecond;

        @Override
        public double collect() {
            double all = given;
            given = 0;
            return all;
        }

        @Override
        public double takeHeat(double joules, double kelvin) {
            if (level == null || level.isClientSide()) return 0;
            double left = joules;
            Set<BlockPos> seen = new HashSet<>();
            ArrayDeque<Entity> line = new ArrayDeque<>();
            seen.add(worldPosition);
            line.add(this);
            while (!line.isEmpty() && left > 1e-6) {
                Entity pipe = line.poll();
                left -= pipe.take(left, kelvin);
                for (Direction side : Direction.values()) {
                    BlockPos next = pipe.worldPosition.relative(side);
                    if (seen.add(next) && level.isLoaded(next) && level.getBlockEntity(next) instanceof Entity other) line.add(other);
                }
            }
            return joules - left;
        }

        @Override
        public void setLevel(Level level) {
            super.setLevel(level);
            if (level instanceof ServerLevel server) com.trtr.heat.RoomHeater.join(server, this);
        }

        @Override
        public void setRemoved() {
            if (level instanceof ServerLevel server) com.trtr.heat.RoomHeater.leave(server, this);
            super.setRemoved();
        }
    }
}
