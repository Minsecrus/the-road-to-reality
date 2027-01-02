package com.trtr.clientcheck;

import com.trtr.TRTRBlocks;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.chem.Solution;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.electric.ElectricModule;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselKind;
import com.trtr.heat.CoolingTower;
import com.trtr.heat.HeatModule;
import com.trtr.heat.SteamDeviceBlock;
import com.trtr.heat.SteamDevices;
import com.trtr.heat.SteamMains;
import com.trtr.heat.SteamPipeBlock;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.ironworks.IronworksModule;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceParams;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** {@link ClientCheck} 拍汽管、采暖和炉子用的摆设，只在服务端搭；SteamGameTests 也搭一遍，免得到了真客户端才知道搭错了。 */
public final class HeatScenes {
    @SuppressWarnings("unchecked")
    private static <T extends BlockEntity> T put(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_ALL);
        return (T) level.getBlockEntity(pos);
    }

    private static BlockState device(SteamDeviceBlock block, Direction facing) {
        return block.defaultBlockState().setValue(SteamDeviceBlock.FACING, facing);
    }

    private static BlockState pipe(SteamPipeBlock block, boolean lagged) {
        return block.defaultBlockState().setValue(SteamPipeBlock.LAGGED, lagged);
    }

    /** 管子一格一格放下去的时候，先放的不知道后面接着什么；摆完了从头再接一遍。 */
    private static void join(ServerLevel level, BlockPos from, BlockPos to) {
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            BlockState state = level.getBlockState(pos);
            if (state.getBlock() instanceof com.trtr.block.Reconnecting pipe) level.setBlock(pos, pipe.reconnected(state, level, pos), Block.UPDATE_ALL);
        }
    }

    private static BoilerBlockEntity boiler(ServerLevel level, BlockPos pos, Block block) {
        BoilerBlockEntity boiler = put(level, pos, block.defaultBlockState());
        boiler.boiler().setSafetyValve(true);
        boiler.boiler().addWater(12_000, true, 372);
        boiler.boiler().addFuel(3e8);
        boiler.boiler().ignite();
        boiler.boiler().heat(2e7);
        return boiler;
    }

    /**
     * 一根中间往下弯了一截的乏汽管，弯里积着水，两头的暖气片还在要汽：咣咣地响，接头处滋水。at 是锅炉，管子往东。
     * 返回弯底的那一格。
     */
    public static BlockPos hammering(ServerLevel level, BlockPos at) {
        boiler(level, at, IronworksModule.COPPER_BOILER.get());
        for (int x : new int[] {1, 2, 5, 6, 7}) put(level, at.offset(x, 0, 0), pipe(HeatModule.EXHAUST_PIPE.get(), false));
        for (int x = 2; x <= 5; x++) put(level, at.offset(x, -1, 0), pipe(HeatModule.EXHAUST_PIPE.get(), false));
        for (int x = 6; x <= 7; x++) put(level, at.offset(x, 1, 0), device(HeatModule.RADIATOR.get(), Direction.SOUTH));
        join(level, at.offset(1, -1, 0), at.offset(7, 0, 0));
        BlockPos dip = at.offset(3, -1, 0);
        SteamMains.flood(level, dip, 0.6);
        return dip;
    }

    /** 一排暖气片，上面晾着湿柴，管子包着毡，末端一只疏水器落进罐里。at 是锅炉，管子往东，暖气片朝南。 */
    public static SteamDevices.Radiator[] warmRoom(ServerLevel level, BlockPos at) {
        boiler(level, at, IronworksModule.COPPER_BOILER.get());
        for (int x = 1; x <= 6; x++) put(level, at.offset(x, 0, 0), x == 1 ? HeatModule.STEAM_VALVE.get().defaultBlockState() : pipe(HeatModule.EXHAUST_PIPE.get(), true));
        SteamDevices.Radiator[] made = new SteamDevices.Radiator[3];
        for (int i = 0; i < 3; i++) made[i] = put(level, at.offset(3 + i, 0, 1), device(HeatModule.RADIATOR.get(), Direction.SOUTH));
        level.setBlock(at.offset(4, 1, 1), TRTRBlocks.DRYING_RACK.get().defaultBlockState(), Block.UPDATE_ALL);
        put(level, at.offset(7, 0, 0), device(HeatModule.STEAM_TRAP.get(), Direction.SOUTH));
        put(level, at.offset(7, -1, 0), FluidModule.block(VesselKind.IRON_TANK).defaultBlockState());
        join(level, at.offset(1, 0, 0), at.offset(6, 0, 0));
        return made;
    }

    /** 生汽管上的蓄汽器，减压阀，和串在水管上的换热器。at 是锅炉。 */
    public static SteamDevices.Accumulator store(ServerLevel level, BlockPos at) {
        boiler(level, at, IronworksModule.STEEL_BOILER.get());
        for (int x = 1; x <= 4; x++) put(level, at.offset(x, 0, 0), pipe(HeatModule.STEAM_PIPE.get(), x > 2));
        SteamDevices.Accumulator store = put(level, at.offset(3, 0, 1), device(HeatModule.ACCUMULATOR.get(), Direction.SOUTH));
        store.fill(Solution.water(50_000).atTemperature(372));
        store.delivered(true, 1e7, 12);
        put(level, at.offset(5, 0, 0), device(HeatModule.REDUCING_VALVE.get(), Direction.EAST));
        for (int x = 6; x <= 7; x++) put(level, at.offset(x, 0, 0), pipe(HeatModule.EXHAUST_PIPE.get(), false));
        put(level, at.offset(7, 0, 1), device(HeatModule.CALORIFIER.get(), Direction.SOUTH));
        for (int x : new int[] {6, 8}) put(level, at.offset(x, 0, 1), FluidModule.CAST_IRON_PIPE.get().defaultBlockState());
        join(level, at.offset(1, 0, 0), at.offset(8, 0, 1));
        return store;
    }

    /** 三座陶窑：压着换热器、关小了风门的；烧过了头、窑身裂着的；三面贴着保温砖的。at 是第一座，往东隔三格一座。返回裂了的那座。 */
    public static KilnBlockEntity kilns(ServerLevel level, BlockPos at) {
        KilnBlockEntity cracked = null;
        for (int i = 0; i < 3; i++) {
            BlockPos pos = at.east(3 * i);
            KilnBlockEntity kiln = put(level, pos, TRTRBlocks.KILN.get().defaultBlockState().setValue(com.trtr.block.KilnBlock.FACING, Direction.SOUTH));
            for (int n = 0; n < 8; n++) kiln.addFuel(FurnaceFuel.FIREWOOD);
            kiln.ignite();
            kiln.furnace().heat(kiln.furnace().wantedJoules(kiln.params(), 1200)); // red all through, and short of what the clay will stand
            if (i == 0) {
                level.setBlock(pos.above(), HeatModule.RECUPERATOR.get().defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(pos.above(2), com.trtr.furnacegear.FurnaceGearModule.DAMPER.get().defaultBlockState(), Block.UPDATE_ALL);
            } else if (i == 1) {
                kiln.furnace().patch(-0.7 * FurnaceParams.LINING_CAPACITY);
                cracked = kiln;
            } else {
                for (Direction side : new Direction[] {Direction.WEST, Direction.NORTH, Direction.EAST}) level.setBlock(pos.relative(side), HeatModule.INSULATING_BRICKS.get().defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        return cracked;
    }

    /** 四台电阻炉：没有发热棒的，四根的，十六根、正热着的，贴着保温砖的。at 是第一台，往东隔两格一台。 */
    public static void rods(ServerLevel level, BlockPos at) {
        int[] rods = {0, 4, 16, 8};
        for (int i = 0; i < rods.length; i++) {
            BlockPos pos = at.east(2 * i);
            ElectricFurnaceBlockEntity furnace = put(level, pos, ElectricModule.RESISTANCE_FURNACE.get().defaultBlockState().setValue(com.trtr.electric.ElectricBlock.FACING, Direction.SOUTH));
            for (int n = 0; n < rods[i]; n++) furnace.insert(new ItemStack(ElectricModule.GRAPHITE_ELECTRODE.get()));
            if (i == 2) com.trtr.block.RunningState.show(furnace, true);
            if (i == 3) for (BlockPos side : new BlockPos[] {pos.east(), pos.above(), pos.north()}) level.setBlock(side, HeatModule.INSULATING_BRICKS.get().defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    /** 两格见方、三格高的冷却塔，踩在一池水上。at 是池子的西北角，塔在它上面。返回塔顶的一格。 */
    public static CoolingTower tower(ServerLevel level, BlockPos at) {
        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-1, 0, -1), at.offset(2, 0, 2))) {
            boolean rim = pos.getX() < at.getX() || pos.getX() > at.getX() + 1 || pos.getZ() < at.getZ() || pos.getZ() > at.getZ() + 1;
            level.setBlock(pos, (rim ? Blocks.STONE_BRICKS : Blocks.WATER).defaultBlockState(), Block.UPDATE_ALL);
        }
        CoolingTower top = null;
        for (BlockPos pos : BlockPos.betweenClosed(at.above(), at.offset(1, 3, 1))) top = put(level, pos.immutable(), HeatModule.COOLING_TOWER.get().defaultBlockState());
        return top;
    }

    /** 给塔送一秒的热：一台汽轮机的冷凝器那么多。 */
    public static double heat(CoolingTower tower) {
        return tower.takeHeat(500_000, 333);
    }

    private HeatScenes() {}
}
