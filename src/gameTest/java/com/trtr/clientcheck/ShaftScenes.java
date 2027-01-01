package com.trtr.clientcheck;

import com.trtr.TRTRItems;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.dressing.DressingMachineBlockEntity;
import com.trtr.dressing.DressingModule;
import com.trtr.engine.EngineBlockEntity;
import com.trtr.engine.EngineModule;
import com.trtr.ironworks.IronworksModule;
import com.trtr.power.GearboxBlock;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.MechanicalNetwork;
import com.trtr.power.PowerModule;
import com.trtr.power.PulleyBlockEntity;
import com.trtr.power.TransmissionBlockEntity;
import com.trtr.power.TripHammerBlockEntity;
import com.trtr.power.WheelBlock;
import com.trtr.process.Cam;
import com.trtr.process.EngineRules;
import com.trtr.process.Shafting;
import com.trtr.water.Waters;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** {@link ClientCheck} 拍转动用的两套摆设，只在服务端搭。 */
final class ShaftScenes {
    private static final int RACE = 8;

    private static <T extends MechanicalBlockEntity> T set(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_ALL);
        @SuppressWarnings("unchecked") T part = (T) level.getBlockEntity(pos);
        part.ensureJoined();
        return part;
    }

    private static BlockState along(Block block, Direction.Axis axis) {
        return block.defaultBlockState().setValue(BlockStateProperties.AXIS, axis);
    }

    /**
     * 水轮在 at，轴往北：木轴、凸轮轴（西边一台锻锤）、齿轮箱；快的那边从齿轮箱东面出来，折回来，皮带轮在水轮东边两格，
     * 正对南面，皮带再往东四格，那头后面一台车床。水槽在水轮头上，往西。
     */
    static void turning(ServerLevel level, BlockPos at, int ratio) {
        Direction.Axis z = Direction.Axis.Z;
        for (int i = -1; i <= RACE; i++) {
            for (int side = -1; side <= 1; side++) {
                if (side != 0 || i < 0 || i == RACE) level.setBlock(at.offset(-i, 1, side), Blocks.GLASS.defaultBlockState(), Block.UPDATE_ALL);
            }
            if (i > 0) level.setBlock(at.west(i), Blocks.GLASS.defaultBlockState(), Block.UPDATE_ALL);
        }
        set(level, at, PowerModule.OVERSHOT_WHEEL.get().defaultBlockState().setValue(WheelBlock.AXIS, z));
        for (int i = 0; i < RACE; i++) level.setBlock(at.offset(-i, 1, 0), Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
        Waters.openSpring(level, spring(at), 400_000);
        set(level, at.north(), along(PowerModule.WOODEN_SHAFT.get(), z));
        TransmissionBlockEntity cams = set(level, at.north(2), along(PowerModule.CAMSHAFT.get(), z));
        cams.setCam(new Cam(3, 2, 0));
        BlockPos anvil = at.offset(-1, -1, -2);
        level.setBlock(anvil, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        TripHammerBlockEntity hammer = set(level, anvil.above(), PowerModule.TRIP_HAMMER.get().defaultBlockState());
        hammer.placeOre(new ItemStack(TRTRItems.MALACHITE_CHUNK.get(), 64));
        set(level, at.north(3), along(PowerModule.GEARBOX.get(), z).setValue(GearboxBlock.RATIO, ratio));
        set(level, at.offset(1, 0, -3), along(PowerModule.IRON_SHAFT.get(), Direction.Axis.X));
        set(level, at.offset(2, 0, -3), along(PowerModule.GEARBOX.get(), z));
        for (int back = 2; back >= 1; back--) set(level, at.offset(2, 0, -back), along(PowerModule.IRON_SHAFT.get(), z));
        PulleyBlockEntity near = set(level, at.east(2), along(PowerModule.PULLEY.get(), z)), far = set(level, at.east(6), along(PowerModule.PULLEY.get(), z));
        near.linkTo(far);
        set(level, at.offset(6, 0, -1), along(PowerModule.IRON_SHAFT.get(), z));
        set(level, at.offset(6, 0, -2), IronworksModule.SCREW_LATHE.get().defaultBlockState());
        Waters.recheck(level);
        MechanicalNetwork.settle(level, at, 30);
    }

    private static BlockPos spring(BlockPos wheel) {
        return wheel.offset(1 - RACE, 1, 0);
    }

    /** 封掉水槽头上的泉。 */
    static void dry(ServerLevel level, BlockPos wheel) {
        Waters.openSpring(level, spring(wheel), 0);
    }

    /**
     * 汽油机带着 near 的皮带轮，皮带往东四格，那头后面一台塞满料的破碎机。带不动，皮带在轮子上磨了五分钟。
     * 不是这个样子的话，返回哪里不对。
     */
    static String slipping(ServerLevel level, BlockPos near, Player player) {
        Direction.Axis z = Direction.Axis.Z;
        BlockPos far = near.east(4);
        for (BlockPos pos : new BlockPos[] {near.north(), far.north()}) level.setBlock(pos.below(), Blocks.STONE_BRICKS.defaultBlockState(), Block.UPDATE_ALL);
        EngineBlockEntity engine = set(level, near.north(), EngineModule.PETROL_ENGINE.get().defaultBlockState());
        EngineRules.Motor motor = engine.motor();
        motor.addFuel(Mixture.of(Heat.AMBIENT_K, Oils.OCTANE, 25));
        motor.addWater(motor.model.waterMb);
        motor.addOil(EngineRules.SUMP_MB);
        motor.setRadiator(true);
        engine.use(player, InteractionHand.MAIN_HAND, new ItemStack(IronworksModule.CENTRIFUGAL_GOVERNOR.get()));
        PulleyBlockEntity driving = set(level, near, along(PowerModule.PULLEY.get(), z)), driven = set(level, far, along(PowerModule.PULLEY.get(), z));
        driving.linkTo(driven);
        DressingMachineBlockEntity crusher = set(level, far.north(), DressingModule.JAW_CRUSHER.get().defaultBlockState());
        crusher.fitPlate(new ItemStack(IronworksModule.JAW_PLATE.get()));
        crusher.insert(Compositions.with(TRTRItems.MALACHITE_CHUNK.get(), Mixture.of(Heat.AMBIENT_K, TRTRSubstances.MALACHITE, 4)).copyWithCount(64));
        if (!engine.pull(2000)) return "the engine does not start: " + motor.stopped();
        MechanicalNetwork.settle(level, near, 300);
        return driving.speed() > 0 && driven.speed() == 0 && driving.beltKelvin() > Shafting.BELT_SMOKES_K ? null
                : "driving " + driving.speed() + ", driven " + driven.speed() + " rad/s, belt at " + driving.beltKelvin() + " K, engine " + motor.stopped();
    }

    private ShaftScenes() {}
}
