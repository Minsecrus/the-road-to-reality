package com.trtr.town;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.trtr.electric.CellBlockEntity;
import com.trtr.electric.ElectricBlockEntity;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.electric.LampBlock;
import com.trtr.electric.MotorBlockEntity;
import com.trtr.mineworks.MineBlockEntities;
import com.trtr.mineworks.MineGearEntities;
import com.trtr.power.ChainPumpBlockEntity;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.settler.Amenities;
import com.trtr.settler.Professions;
import com.trtr.settler.Settlement;
import com.trtr.settler.SettlementData;
import com.trtr.settler.SettlerEntity;
import com.trtr.settler.SettlerModule;
import com.trtr.settler.Settlements;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * 一样东西停了、坏了，后果有多重，落在几个人头上（docs/021 过日子）。电不够时该先保哪一路，灾后该先修哪一样，都问这里，
 * 所以只有一份轻重。它说的是后果，不是次序：次序由玩家自己排，这里只告诉他断了谁会怎样。
 *
 * <p>别的模块的设备自己登记（{@link #register}）；没登记的算晚一点也不要紧。
 */
public final class Stakes {
    public enum Weight {
        /** 人会病、会死、没水喝。 */
        LIFE,
        /** 停久了东西就坏，活就断。 */
        WORK,
        /** 日子难过一点。 */
        COMFORT,
        /** 晚一天也没什么。 */
        LATER;

        public Component title() {
            return Component.translatable("stake.trtr." + name().toLowerCase(java.util.Locale.ROOT));
        }
    }

    /** @param people 落在几个人头上 */
    public record Stake(Weight weight, int people, Component why) implements Comparable<Stake> {
        @Override
        public int compareTo(Stake other) {
            int by = weight.compareTo(other.weight);
            return by != 0 ? by : Integer.compare(other.people, people);
        }
    }

    @FunctionalInterface
    public interface Judge {
        /** 不认得返回 null。 */
        @Nullable
        Stake judge(ServerLevel level, BlockPos pos, BlockEntity device);
    }

    private static final List<Judge> JUDGES = new CopyOnWriteArrayList<>();

    public static void register(Judge judge) {
        JUDGES.add(judge);
    }

    private static Stake stake(Weight weight, int people, String why, Object... args) {
        return new Stake(weight, people, Component.translatable("stake.trtr.why." + why, args));
    }

    private static final Stake NOTHING = stake(Weight.LATER, 0, "later");

    /** pos 那台设备停了会怎样。 */
    public static Stake of(ServerLevel level, BlockPos pos) {
        BlockEntity device = level.isLoaded(pos) ? level.getBlockEntity(pos) : null;
        if (device == null) return NOTHING;
        Stake worst = NOTHING;
        for (Judge judge : JUDGES) {
            Stake stake = judge.judge(level, pos, device);
            if (stake != null && stake.compareTo(worst) < 0) worst = stake;
        }
        return worst;
    }

    /** 这几台一起停了，最要紧的是哪一样：拉开一路之前问它。都不要紧的是 {@link Weight#LATER}。 */
    public static Stake worst(ServerLevel level, java.util.Collection<BlockPos> devices) {
        return devices.stream().map(pos -> of(level, pos)).min(java.util.Comparator.naturalOrder()).orElse(NOTHING);
    }

    // ---- 灯和马达

    /** 病床边、牌子底下这么近的灯，照的就是那里。 */
    private static final int BESIDE = 6;

    @Nullable
    private static Stake lamp(ServerLevel level, BlockPos pos, BlockEntity device) {
        if (!(device.getBlockState().getBlock() instanceof LampBlock)) return null;
        Settlement settlement = SettlementData.get(level).at(pos);
        if (settlement == null) return null;
        Amenities places = Amenities.of(level, settlement);
        if (places.infirmaries().stream().anyMatch(sign -> sign.closerThan(pos, BESIDE))) {
            int ill = (int) Settlements.residents(level, settlement).stream().filter(one -> one.offWorkDays() > 0).count();
            return stake(ill > 0 ? Weight.LIFE : Weight.WORK, ill, "infirmary_light", ill);
        }
        int beds = (int) places.beds().stream().filter(bed -> bed.closerThan(pos, BESIDE)).count();
        return beds > 0 ? stake(Weight.COMFORT, beds, "home_light", beds) : null;
    }

    /** 电动机停了，就是它那根轴上最要紧的那台停了。 */
    @Nullable
    private static Stake motor(ServerLevel level, BlockPos pos, BlockEntity device) {
        if (!(device instanceof MotorBlockEntity motor) || motor.networkComponent() == null) return null;
        Stake worst = null;
        for (BlockPos part : motor.networkComponent().nodes()) {
            BlockEntity machine = !part.equals(pos) && level.isLoaded(part) ? level.getBlockEntity(part) : null;
            Stake stake = machine == null ? null : driven(level, part, machine);
            if (stake != null && (worst == null || stake.compareTo(worst) < 0)) worst = stake;
        }
        return worst;
    }

    /** 井下这么近有矿工，水泵、风机停了就是人命。 */
    private static final int WORKINGS = 48;

    @Nullable
    private static Stake driven(ServerLevel level, BlockPos pos, BlockEntity machine) {
        boolean fan = machine instanceof MineBlockEntities.FanBlockEntity || machine instanceof MineGearEntities.AirCompressorBlockEntity;
        boolean pump = machine instanceof ChainPumpBlockEntity || machine instanceof MineGearEntities.LiftPumpBlockEntity
                || machine instanceof com.trtr.fluid.PumpBlockEntity;
        if (machine instanceof com.trtr.cold.IcePlantBlockEntity) return stake(Weight.WORK, 0, "cold");
        if (!fan && !pump) return null;
        int miners = level.getEntitiesOfClass(SettlerEntity.class, new AABB(pos).inflate(WORKINGS), one -> one.profession() == Professions.MINER).size();
        if (miners > 0) return stake(Weight.LIFE, miners, fan ? "mine_air" : "mine_water", miners);
        Settlement settlement = pump ? SettlementData.get(level).at(pos) : null;
        if (settlement != null && Amenities.of(level, settlement).water().stream().anyMatch(point -> point.water() == null)) {
            return stake(Weight.LIFE, settlement.population(), "drinking_water", settlement.population());
        }
        return stake(Weight.WORK, 0, fan ? "air" : "pumping");
    }

    /** 停久了一炉、一槽就冻死在里头，冷库里的就坏。 */
    @Nullable
    private static Stake melt(ServerLevel level, BlockPos pos, BlockEntity device) {
        if (device instanceof CellBlockEntity cell && cell.lastResult() != null) return stake(Weight.WORK, 0, "cell");
        if (device instanceof com.trtr.cold.RefrigeratorBlockEntity) return stake(Weight.WORK, 0, "cold");
        return device instanceof ElectricFurnaceBlockEntity furnace && furnace.temperature() > 600 ? stake(Weight.WORK, 0, "furnace") : null;
    }

    static void bootstrap() {
        register(Stakes::lamp);
        register(Stakes::motor);
        register(Stakes::driven);
        register(Stakes::melt);
        register((level, pos, device) -> device instanceof StandpipeBlockEntity && SettlementData.get(level).at(pos) instanceof Settlement settlement
                ? stake(Weight.LIFE, settlement.population(), "drinking_water", settlement.population()) : null);
    }

    // ---- 断了电的

    /** 一处该有电、眼下没有的用电设备。 */
    public record Dark(BlockPos at, Component name, Stake stake) {}

    /** 聚落地界里要紧的、却没有电的，重的在前。晚一点不要紧的不说。 */
    public static List<Dark> dark(ServerLevel level, Settlement settlement) {
        List<Dark> found = new ArrayList<>();
        BlockPos center = settlement.center();
        int radius = settlement.radius();
        for (int x = (center.getX() - radius) >> 4; x <= (center.getX() + radius) >> 4; x++) {
            for (int z = (center.getZ() - radius) >> 4; z <= (center.getZ() + radius) >> 4; z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (BlockEntity each : List.copyOf(chunk.getBlockEntities().values())) {
                    if (!(each instanceof ElectricBlockEntity device) || device.demandWatts() <= 0 || device.ratio() >= 0.5 || !settlement.contains(each.getBlockPos())) continue;
                    Stake stake = of(level, each.getBlockPos());
                    if (stake.weight() != Weight.LATER) found.add(new Dark(each.getBlockPos(), each.getBlockState().getBlock().getName(), stake));
                }
            }
        }
        found.sort(java.util.Comparator.comparing(Dark::stake));
        return found;
    }

    // ---- 塌了、烧了的

    /** 这样一块东西没了，有多要紧：先有水喝、有床睡、有屋顶，再是干活的家什，最后才是好看的。 */
    public static Weight ofBlock(BlockState state) {
        if (state.is(SettlerModule.WELL.get()) || state.is(TownModule.STANDPIPE.get()) || state.is(SettlerModule.INFIRMARY_SIGN.get()) || state.getBlock() instanceof BedBlock
                || state.is(BlockTags.CAMPFIRES) || state.is(com.trtr.water.WaterModule.WEIR.get())) return Weight.LIFE;
        if (state.getBlock() instanceof LampBlock || state.is(BlockTags.BANNERS) || state.is(BlockTags.FLOWER_POTS) || state.is(BlockTags.WOOL_CARPETS) || state.is(BlockTags.SIGNS)) return Weight.COMFORT;
        return Weight.WORK;
    }

    private Stakes() {}
}
