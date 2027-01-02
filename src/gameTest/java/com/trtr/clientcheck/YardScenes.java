package com.trtr.clientcheck;

import java.util.List;
import java.util.UUID;

import com.trtr.TRTRItems;
import com.trtr.haulage.Brakes;
import com.trtr.haulage.HaulageModule;
import com.trtr.haulage.OxCart;
import com.trtr.haulage.Sections;
import com.trtr.haulage.SteamLocomotive;
import com.trtr.haulage.TokenPostBlock;
import com.trtr.life.FacingBlock;
import com.trtr.network.PowerSettlement;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.PowerModule;
import com.trtr.process.Fits;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.settler.Settlements;
import com.trtr.settler.SettlerEntity;
import com.trtr.signal.SignalModule;
import com.trtr.upkeep.RepairBoardBlockEntity;
import com.trtr.upkeep.UpkeepModule;
import com.trtr.yard.CraneBlockEntity;
import com.trtr.yard.YardBoardBlock;
import com.trtr.yard.YardBoardBlockEntity;
import com.trtr.yard.YardModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.MinecartChest;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PoweredRailBlock;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.RailShape;

/** {@link ClientCheck} 拍货场、单线、撞车和检修牌用的摆设，只在服务端搭。镜头都从南边往北看，牌子、车都朝南。 */
final class YardScenes {
    private static final UUID NOBODY = new UUID(0x74727472L, 0x79617264L);

    private static void set(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_ALL);
    }

    private static MinecartChest wagon(ServerLevel level, double x, BlockPos rail) {
        MinecartChest cart = EntityType.CHEST_MINECART.create(level);
        cart.moveTo(x, rail.getY() + 0.0625, rail.getZ() + 0.5);
        level.addFreshEntity(cart);
        return cart;
    }

    private static void rails(ServerLevel level, BlockPos from, int length) {
        for (int i = 0; i < length; i++) set(level, from.east(i), Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE, RailShape.EAST_WEST));
    }

    private static SteamLocomotive engine(ServerLevel level, BlockPos rail, String name) {
        SteamLocomotive engine = SteamLocomotive.onRail(level, rail, -90);
        engine.setCustomName(Component.literal(name));
        engine.boiler().addWater(16_000, true);
        for (int slot = 0; slot < SteamLocomotive.BUNKER; slot++) engine.bunker().insertItem(slot, new ItemStack(Items.COAL, 64), false);
        engine.boiler().addFuel(3.3e6);
        engine.boiler().ignite();
        level.addFreshEntity(engine);
        return engine;
    }

    // ---- 货场

    static BlockPos unloading, loading, crane;

    /**
     * 铁轨在北，两块牌子中间两只桶，路在南，吊车在西头。矿车里装着 iron 叠生铁矿；stands 是不是塞满了石头。
     * 牛车只在 cart 为真时停在装车那块牌子跟前。
     */
    static void yard(ServerLevel level, BlockPos at, int iron, boolean stands, boolean cart) {
        rails(level, at.offset(-4, 0, -3), 14);
        unloading = at;
        loading = at.east(3);
        crane = at.west(3);
        BlockState board = YardModule.BOARD.get().defaultBlockState().setValue(FacingBlock.FACING, Direction.SOUTH);
        set(level, unloading, board.setValue(YardBoardBlock.LOADING, false));
        set(level, loading, board.setValue(YardBoardBlock.LOADING, true));
        for (int i = 1; i <= 2; i++) {
            set(level, at.east(i), Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP));
            Container barrel = (Container) level.getBlockEntity(at.east(i));
            for (int slot = 0; stands && slot < barrel.getContainerSize(); slot++) barrel.setItem(slot, new ItemStack(Items.COBBLESTONE, 64));
        }
        MinecartChest wagon = wagon(level, at.getX() - 0.5, at.offset(0, 0, -3));
        for (int slot = 0; slot < iron; slot++) wagon.setItem(slot, new ItemStack(Items.RAW_IRON, 64));
        if (cart) {
            OxCart ox = HaulageModule.OX_CART.get().create(level);
            ox.moveTo(at.getX() + 5.5, at.getY(), at.getZ() + 1.5, -90, 0);
            level.addFreshEntity(ox);
        }
        set(level, crane, YardModule.CRANE.get().defaultBlockState());
        for (BlockPos each : new BlockPos[] {unloading, loading}) ((YardBoardBlockEntity) level.getBlockEntity(each)).look();
    }

    /** 轴上给足力气，吊到臂往别处甩一次为止。吊不动返回原因。 */
    static String lift(ServerLevel level) {
        CraneBlockEntity derrick = (CraneBlockEntity) level.getBlockEntity(crane);
        BlockPos before = derrick.swung();
        for (int second = 0; second < 200 && derrick.swung().equals(before); second++) {
            derrick.resistance();
            derrick.settled(PowerSettlement.Result.turning(1));
        }
        for (BlockPos each : new BlockPos[] {unloading, loading}) ((YardBoardBlockEntity) level.getBlockEntity(each)).look();
        return derrick.swung().equals(before) ? "the derrick lifts nothing" : null;
    }

    private static int settlement;

    /** 一处小聚落，一个装卸工守着卸车的牌子。 */
    static void stevedore(ServerLevel level) {
        level.removeBlock(crane, false);
        BlockPos fire = unloading.offset(-6, 0, 2);
        set(level, fire, Blocks.CAMPFIRE.defaultBlockState());
        Settlement town = Settlements.found(level, fire, NOBODY);
        settlement = town.id();
        SettlerEntity hand = Settlements.spawnSettler(level, town, unloading.south());
        hand.setPersistenceRequired();
        hand.assign(Professions.get("stevedore"), unloading);
    }

    static void disband(ServerLevel level) {
        SettlementData data = SettlementData.get(level);
        Settlement town = data.byId(settlement);
        if (town != null) data.remove(town);
    }

    // ---- 检修牌

    /** 一台旷了的锯、一根干了的轴，都在牌子听得见的地方。 */
    static void repairs(ServerLevel level, BlockPos at) {
        set(level, at.north(), Blocks.SPRUCE_PLANKS.defaultBlockState());
        set(level, at.north().below(), Blocks.SPRUCE_PLANKS.defaultBlockState());
        set(level, at, UpkeepModule.BOARD.get().defaultBlockState().setValue(FacingBlock.FACING, Direction.SOUTH));
        set(level, at.offset(3, -1, 0), PowerModule.SAW.get().defaultBlockState());
        MechanicalBlockEntity saw = (MechanicalBlockEntity) level.getBlockEntity(at.offset(3, -1, 0));
        saw.refit(new Fits.Bearing(new Fits.Running(0.7 * saw.wornOut(), 0), saw.bearing().journal(), 1, 293));
        set(level, at.offset(-3, -1, 0), PowerModule.IRON_SHAFT.get().defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        MechanicalBlockEntity shaft = (MechanicalBlockEntity) level.getBlockEntity(at.offset(-3, -1, 0));
        shaft.spin(20, 0);
        for (int second = 0; second < 400_000 && shaft.journal().oiling().dryness() < 0.5; second++) shaft.settled(PowerSettlement.Result.turning(4));
        ((RepairBoardBlockEntity) level.getBlockEntity(at)).look();
    }

    // ---- 单线

    static UUID train, left;

    /** 两座路签架之间九格，西头一列车带着三辆有闸的矿车；区间里丢着一辆。 */
    static void singleLine(ServerLevel level, BlockPos at) {
        rails(level, at, 24);
        for (int i = 20; i < 26; i++) set(level, at.east(i), Blocks.POWERED_RAIL.defaultBlockState().setValue(PoweredRailBlock.SHAPE, RailShape.EAST_WEST));
        BlockPos west = at.offset(8, 0, 1), east = at.offset(18, 0, 1);
        BlockState post = HaulageModule.TOKEN_POST.get().defaultBlockState().setValue(TokenPostBlock.FACING, Direction.SOUTH);
        set(level, west, post);
        set(level, east, post);
        for (int i = 9; i < 18; i++) set(level, at.offset(i, 0, 1), SignalModule.SIGNAL_WIRE.get().defaultBlockState());
        Sections.get(level).link(level, west, east);
        left = wagon(level, at.getX() + 13.5, at).getUUID();
        for (int i = 0; i < 3; i++) Brakes.fit(wagon(level, at.getX() + 3.7 - 1.5 * i, at), new ItemStack(HaulageModule.BRAKE_GEAR.get()));
        SteamLocomotive engine = engine(level, at.east(5), "Rocket");
        engine.couple();
        engine.setRegulator(1);
        train = engine.getUUID();
    }

    /** 丢在区间里的那辆拿走。 */
    static void clearLine(ServerLevel level) {
        if (level.getEntity(left) != null) level.getEntity(left).discard();
    }

    /** 一列车开着，前面十六格外停着三辆矿车。 */
    static void collision(ServerLevel level, BlockPos at) {
        rails(level, at, 30);
        for (int i = 0; i < 3; i++) wagon(level, at.getX() + 22.5 + 1.2 * i, at).setItem(0, new ItemStack(TRTRItems.MALACHITE_CHUNK.get(), 16));
        for (int i = 0; i < 2; i++) wagon(level, at.getX() + 2.2 - 1.5 * i, at);
        SteamLocomotive engine = engine(level, at.east(3), "Runaway");
        engine.couple();
        engine.setRegulator(1);
        train = engine.getUUID();
    }

    /** 列车此刻在哪儿，离轨道西头几格；没有了是 −1。 */
    static double along(ServerLevel level, BlockPos at) {
        return level.getEntity(train) instanceof SteamLocomotive engine ? engine.getX() - at.getX() : -1;
    }

    static boolean stopped(ServerLevel level) {
        return level.getEntity(train) instanceof SteamLocomotive engine && engine.regulator() == 0 && engine.speed() == 0;
    }

    static List<Component> said(ServerLevel level, BlockPos post) {
        return Sections.get(level).tell(level, post);
    }

    private YardScenes() {}
}
