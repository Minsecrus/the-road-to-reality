package com.trtr.clientcheck;

import java.util.UUID;

import com.trtr.TRTRItems;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.PetroleumSubstances;
import com.trtr.forge.ForgeModule;
import com.trtr.ironworks.IronworksModule;
import com.trtr.life.FacingBlock;
import com.trtr.life.LifeModule;
import com.trtr.network.PowerSettlement;
import com.trtr.polymer.PolymerModule;
import com.trtr.power.DripOilerBlock;
import com.trtr.power.DripOilerBlockEntity;
import com.trtr.power.FlangedShaftBlock;
import com.trtr.power.FlangedShaftBlock.Flange;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.power.PowerModule;
import com.trtr.power.TransmissionBlockEntity;
import com.trtr.process.Fits;
import com.trtr.process.Shafting;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import com.trtr.settler.Settlements;
import com.trtr.upkeep.RepairBoardBlockEntity;
import com.trtr.upkeep.UpkeepModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** {@link ClientCheck} 拍检修用的摆设（docs/018 磨损与检修），只在服务端搭；镜头从南边往北看。黄牌在 YardScenes 里。 */
final class CareScenes {
    private static final UUID NOBODY = new UUID(0x74727472L, 0x63617265L);

    private static void set(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_ALL);
    }

    private static BlockState along(Block block) {
        return block.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X);
    }

    // ---- 检修牌和维修工

    private static BlockPos board, lathe;
    private static int town;
    private static UUID fitter;

    /** 墙上一块检修牌，左手一台车床，右手仓库的旗和空箱子，维修工站在中间。什么毛病也没有：绿牌。 */
    static void workshop(ServerLevel level, BlockPos at) {
        level.setDayTime(1000); // nobody mends by night
        for (int y = 0; y <= 1; y++) for (int x = -1; x <= 1; x++) set(level, at.offset(x, y, -1), Blocks.SPRUCE_PLANKS.defaultBlockState());
        board = at.above();
        set(level, board, UpkeepModule.BOARD.get().defaultBlockState().setValue(FacingBlock.FACING, Direction.SOUTH));
        lathe = at.offset(-2, 0, 0);
        set(level, lathe, IronworksModule.SCREW_LATHE.get().defaultBlockState());
        BlockPos fire = at.offset(6, 0, 3);
        set(level, fire, Blocks.CAMPFIRE.defaultBlockState());
        Settlement settlement = Settlements.found(level, fire, NOBODY);
        town = settlement.id();
        set(level, at.offset(3, 0, -1), Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
        set(level, at.offset(2, 0, -1), SettlerModule.STORAGE_FLAG.get().defaultBlockState());
        SettlerEntity hand = Settlements.spawnSettler(level, settlement, at.offset(0, 0, 1));
        hand.setPersistenceRequired();
        fitter = hand.getUUID();
        hand.assign(Professions.get("fitter"), board);
        look(level);
    }

    private static RepairBoardBlockEntity look(ServerLevel level) {
        RepairBoardBlockEntity notice = (RepairBoardBlockEntity) level.getBlockEntity(board);
        notice.look();
        return notice;
    }

    /** 车床的瓦旷得咯噔响，仓库里什么也没有，维修工看过一眼：红牌。不是这个样子就返回哪里不对。 */
    static String knocks(ServerLevel level) {
        MechanicalBlockEntity machine = (MechanicalBlockEntity) level.getBlockEntity(lathe);
        machine.refit(new Fits.Bearing(new Fits.Running(0.7 * machine.wornOut(), 0), machine.bearing().journal(), 1, 293));
        look(level);
        boolean busy = level.getEntity(fitter) instanceof SettlerEntity hand && hand.workStep();
        String said = look(level).lines().toString();
        return busy || !said.contains("lacking") ? "nothing is wanted: " + said : null;
    }

    /** 轴瓦、锤子、牛油交到他手里，他走过去动手，半分钟才弄得完。 */
    static void spares(ServerLevel level) {
        if (!(level.getEntity(fitter) instanceof SettlerEntity hand)) return;
        ItemStack hammer = new ItemStack(TRTRItems.STONE_HAMMER.get());
        hand.carry(new ItemStack(IronworksModule.TURNED_BUSHING.get()));
        hand.carry(hammer.copy());
        hand.carry(new ItemStack(LifeModule.TALLOW.get()));
        hand.setItemInHand(InteractionHand.MAIN_HAND, hammer);
    }

    static String mended(ServerLevel level) {
        MechanicalBlockEntity machine = (MechanicalBlockEntity) level.getBlockEntity(lathe);
        return machine.bearingFeel().equals("knocking") ? "the fitter has not mended it: " + look(level).lines() : null;
    }

    static void disband(ServerLevel level) {
        SettlementData data = SettlementData.get(level);
        Settlement settlement = data.byId(town);
        if (settlement == null) return;
        Settlements.residents(level, settlement).forEach(SettlerEntity::discard);
        data.remove(settlement);
    }

    // ---- 滴油杯

    /** 一根铁轴架在石墩上，上面四只滴油杯，空的、剩个底、剩一半、快满的。 */
    static String oilers(ServerLevel level, BlockPos at) {
        StringBuilder wrong = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            BlockPos cup = at.offset(2 * i, 1, 0);
            for (int x = 0; x < 2; x++) set(level, at.offset(2 * i + x, 0, 0), along(PowerModule.IRON_SHAFT.get()));
            set(level, cup, PowerModule.DRIP_OILER.get().defaultBlockState());
            double mb = DripOilerBlockEntity.BOTTLE_MB * (i - 0.5) / 3;
            if (i > 0) ((DripOilerBlockEntity) level.getBlockEntity(cup)).fill(Oils.of(Mixture.of(Heat.AMBIENT_K, PetroleumSubstances.ICOSANE, 1)).scaled(mb / Oils.volumeMb(Mixture.of(Heat.AMBIENT_K, PetroleumSubstances.ICOSANE, 1))));
            if (level.getBlockState(cup).getValue(DripOilerBlock.OIL) != i) wrong.append(" cup ").append(i).append(" shows ").append(level.getBlockState(cup).getValue(DripOilerBlock.OIL));
        }
        return wrong.isEmpty() ? null : wrong.toString();
    }

    // ---- 法兰

    /** 五对铁轴：上死的、穿着三根钉子的、钉子断了的，上面一排垫着皮圈和橡胶圈的。都是真的拿东西右键装上去，真的拧断的。 */
    static String flanges(ServerLevel level, BlockPos at, Player player) {
        ItemStack[] fitted = {ItemStack.EMPTY, new ItemStack(ForgeModule.IRON_NAILS.get(), 3), new ItemStack(ForgeModule.IRON_NAILS.get(), 3), new ItemStack(Items.LEATHER), new ItemStack(PolymerModule.VULCANISED_RUBBER.get())};
        StringBuilder wrong = new StringBuilder();
        for (Flange flange : Flange.values()) {
            int i = flange.ordinal();
            BlockPos pos = at.offset(3 * (i % 3), i / 3 * 2, 0);
            for (int x = 0; x < 2; x++) {
                set(level, pos.east(x), along(PowerModule.IRON_SHAFT.get()));
                ((MechanicalBlockEntity) level.getBlockEntity(pos.east(x))).ensureJoined();
            }
            TransmissionBlockEntity shaft = (TransmissionBlockEntity) level.getBlockEntity(pos);
            for (ItemStack held = fitted[i].copy(); !held.isEmpty(); ) shaft.use(player, InteractionHand.MAIN_HAND, held);
            if (flange == Flange.SHEARED) shaft.settled(new PowerSettlement.Result(PowerSettlement.Line.REST, 1, Shafting.LINE, 1, 0, 1.1 * shaft.pinTorque()));
            Flange shown = level.getBlockState(pos).getValue(FlangedShaftBlock.FLANGE);
            if (shown != flange) wrong.append(' ').append(flange).append(" shows ").append(shown);
        }
        return wrong.isEmpty() ? null : wrong.toString();
    }

    private CareScenes() {}
}
