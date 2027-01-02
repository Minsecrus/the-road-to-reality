package com.trtr.heat;

import org.jetbrains.annotations.Nullable;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.fluid.Atmosphere;
import com.trtr.life.LifeFinal;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.Flame;
import com.trtr.process.FurnaceFuel;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 下面有没有火（docs/057 热）。架在火上的容器、锅、塔、反应器都从这里问：火有多热，给得出多少热。
 * 火按焦耳给，给出去的从那团火里扣：炉子凉一点，篝火的柴少一点。火给不出那么多，架在上面的就热得慢。
 *
 * <p>算火的只有真在烧的东西：炉窑、篝火、明火、点着的原版炉子、岩浆、点着的一抱木柴。蜡烛和红石灯亮着也不算。
 */
public final class Fires {
    /** 露天柴火的炭层和焰根六七百摄氏度；大半的热跟着烟跑了。 */
    public static final double CAMPFIRE_K = 900;
    /** 一堆篝火一秒烧的柴和一格见方的炉排差不多，120 kW；一半落在锅底上，另一半跟着烟走。 */
    public static final double CAMPFIRE_WATTS = 60_000;
    private static final double CAMPFIRE_SHARE = 0.5;
    /** 新搭的篝火里的柴：合成用的三根原木（十二份木柴）和一块木炭。 */
    public static final double CAMPFIRE_JOULES = 12 * FurnaceFuel.FIREWOOD.joules() + FurnaceFuel.CHARCOAL.joules();
    /** 点着的原版炉子：1100 K，八十秒烧一块煤，约 45 kW，三分之二烘得到炉顶。 */
    private static final double FURNACE_K = 1100, FURNACE_WATTS = 30_000;
    /** 一垛四份木柴两分钟烧完，一百七十千瓦；一半烤着四周。 */
    private static final double STACK_WATTS = 4 * FurnaceFuel.FIREWOOD.joules() / (com.trtr.process.CharcoalHeap.STEPS * com.trtr.process.CharcoalHeap.STEP_TICKS / 20.0) * CAMPFIRE_SHARE;
    /** 地上的一团明火。 */
    private static final double FLAME_WATTS = 10_000;
    /** 玄武岩浆 1100～1200 ℃；面上结着壳，传上来的热不多。一格约 2.7 t，凝透要放出 2 GJ。 */
    private static final double LAVA_K = 1400, LAVA_WATTS = 30_000, LAVA_JOULES = 2e9;

    private static final String FUEL = "trtrFireJoules";

    /** pos 正下方的火；没有火返回 null。 */
    @Nullable
    public static Flame under(Level level, BlockPos pos) {
        return level == null ? null : at(level, pos.below());
    }

    /** pos 正下方的火有多热；没有火返回 NaN。 */
    public static double underK(Level level, BlockPos pos) {
        Flame flame = under(level, pos);
        return flame == null ? Double.NaN : flame.kelvin();
    }

    /** pos 这一格的火；不是火返回 null。 */
    @Nullable
    public static Flame at(Level level, BlockPos pos) {
        if (!level.isLoaded(pos)) return null;
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity instanceof FurnaceBlockEntity furnace) return furnace.flame();
        BlockState state = level.getBlockState(pos);
        if (state.is(BlockTags.CAMPFIRES)) return CampfireBlock.isLitCampfire(state) ? new Campfire(level, pos, state, entity) : null;
        if (state.is(BlockTags.FIRE)) return new Open(level, pos, CAMPFIRE_K, FLAME_WATTS, FurnaceFuel.FIREWOOD.joules(), Blocks.AIR.defaultBlockState());
        if (state.getFluidState().is(FluidTags.LAVA)) return new Open(level, pos, LAVA_K, LAVA_WATTS, LAVA_JOULES, Blocks.BASALT.defaultBlockState());
        if (state.getBlock() instanceof LifeFinal.FirewoodPileBlock) {
            return state.getValue(LifeFinal.FirewoodPileBlock.LIT) ? new Steady(CAMPFIRE_K, CAMPFIRE_WATTS) : null; // it burns away on its own clock
        }
        if (state.getBlock() instanceof com.trtr.block.FirewoodStackBlock) {
            return state.getValue(com.trtr.block.FirewoodStackBlock.LIT) ? new Steady(CAMPFIRE_K, STACK_WATTS) : null;
        }
        if (state.getBlock() instanceof AbstractFurnaceBlock) {
            return state.getValue(AbstractFurnaceBlock.LIT) ? new Steady(FURNACE_K, FURNACE_WATTS) : null; // its own fuel runs down by itself
        }
        return null;
    }

    /** 烧自己的燃料、不管上面取不取都在烧的火。 */
    private record Steady(double kelvin, double watts) implements Flame {
        @Override
        public double give(double joules) {
            return Math.max(0, Math.min(joules, watts));
        }
    }

    /** 没有地方记账的火：每取走一份它的热，就有相应的机会烧完（凝住）。长远看取走多少就少多少。 */
    private record Open(Level level, BlockPos pos, double kelvin, double watts, double stock, BlockState spent) implements Flame {
        @Override
        public double give(double joules) {
            double given = Math.max(0, Math.min(joules, watts));
            if (!level.isClientSide() && level.random.nextDouble() < given / stock) level.setBlockAndUpdate(pos, spent);
            return given;
        }
    }

    /** 篝火：做饭、烤火照原版，不费柴；拿来烧锅炉、煮卤水就费。柴尽了就灭，添木柴再点。 */
    private record Campfire(Level level, BlockPos pos, BlockState state, @Nullable BlockEntity entity) implements Flame {
        @Override
        public double kelvin() {
            return CAMPFIRE_K;
        }

        @Override
        public double give(double joules) {
            if (level.isClientSide() || entity == null) return 0;
            double left = campfireJoules(entity);
            double given = Math.max(0, Math.min(Math.min(joules, CAMPFIRE_WATTS), left * CAMPFIRE_SHARE));
            left -= given / CAMPFIRE_SHARE;
            entity.getPersistentData().putDouble(FUEL, Math.max(0, left));
            entity.setChanged();
            if (left <= 1) {
                level.setBlockAndUpdate(pos, state.setValue(CampfireBlock.LIT, false));
                level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 1.2F);
            }
            return given;
        }
    }

    /** 这堆篝火里还有多少柴，J。 */
    public static double campfireJoules(BlockEntity campfire) {
        var data = campfire.getPersistentData();
        return data.contains(FUEL) ? data.getDouble(FUEL) : CAMPFIRE_JOULES;
    }

    /** 把这堆篝火的柴定成这么多：样机馆里要它一直烧着。 */
    public static void setCampfireJoules(BlockEntity campfire, double joules) {
        campfire.getPersistentData().putDouble(FUEL, joules);
        campfire.setChanged();
    }

    /** 往篝火里添一份燃料；柴还堆得满满的就不收。 */
    public static boolean feedCampfire(ServerLevel level, BlockPos pos, FurnaceFuel fuel) {
        if (!(level.getBlockEntity(pos) instanceof CampfireBlockEntity campfire)) return false;
        double left = campfireJoules(campfire);
        if (left + fuel.joules() / 2 > CAMPFIRE_JOULES) return false;
        campfire.getPersistentData().putDouble(FUEL, left + fuel.joules());
        campfire.setChanged();
        return true;
    }

    // ---- 架在火上的东西

    /** 设备自己的铁和砖，没有更准的数时当它约 2.5 kg，J/K。 */
    public static final double BODY_J_PER_K = 2500;
    /** 锅底接火的本事，W/K：约半平方米，明火对锅底每平方米一百多瓦。 */
    public static final double POT_W_PER_K = 120;
    /** 只有一面壁挨着热东西时，只接得过这么多。 */
    public static final double SIDE_W_PER_K = POT_W_PER_K / 3;
    /** 架在 pos、里面装着 load 的器皿过一秒以后几度：下面有火就从火里取热，没有就朝当地气温凉下去。 */
    public static double warm(Level level, BlockPos pos, double kelvin, Mixture load) {
        return warm(level, pos, kelvin, load, BODY_J_PER_K, Double.POSITIVE_INFINITY);
    }

    /** 同上，器皿热容 vessel J/K，最热到 ceilingK：夹套、阀门管着，到了就不再多取。 */
    public static double warm(Level level, BlockPos pos, double kelvin, Mixture load, double vessel, double ceilingK) {
        Flame flame = under(level, pos);
        double around = Atmosphere.ambientK(level, pos);
        double capacity = vessel + load.heatCapacity();
        if (flame == null || flame.kelvin() <= kelvin) {
            return cool(level, pos, kelvin, capacity, Flame.LOSS_W_PER_K, flame == null ? around : Math.max(around, flame.kelvin()));
        }
        double reached = kelvin + (flame.kelvin() - kelvin) * (1 - Math.exp(-POT_W_PER_K / capacity));
        return flame.warm(load, vessel, kelvin, Math.min(ceilingK, reached), around);
    }

    /**
     * 没有火烧着的一格设备过一秒以后几度：里外一共 capacity J/K，每比 aroundK 热 1 K 散 wattsPerK，贴着保温砖的几面散得少。
     * 装得越多凉得越慢；冷的东西回暖也是它。
     */
    public static double cool(Level level, BlockPos pos, double kelvin, double capacity, double wattsPerK, double aroundK) {
        return aroundK + (kelvin - aroundK) * kept(level, pos, kelvin, capacity, wattsPerK);
    }

    /** 过一秒，比周围热的那一截还剩几成；没人的时候（{@link Away.Cools}）也照它凉。 */
    public static double kept(Level level, BlockPos pos, double kelvin, double capacity, double wattsPerK) {
        double loss = wattsPerK * Lagging.bare(level, pos, kelvin);
        return capacity / (capacity + loss);
    }

    private Fires() {}
}
