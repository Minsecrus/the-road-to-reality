package com.trtr.knowledge;

import java.util.List;
import java.util.Map;

import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.chem.Mixture;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidModule;
import com.trtr.ironworks.ConverterBlockEntity;
import com.trtr.leadsilver.Fumes;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.ChronicLoad;
import com.trtr.process.FurnaceModel;
import com.trtr.process.SensoryCues.Smoke;
import com.trtr.process.SensoryCues.Sound;
import com.trtr.process.Steelmaking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * 设备的烟和声音（docs/022 二）：不看数字也能判断炉子此刻怎样。
 *
 * <pre>
 * 炉窑    湿柴：白汽，哧哧响；火还嫩、柴煤没烧透：灰烟；闷着（还原气氛）：黑烟；木炭、焦炭烧旺了没有烟；到了 1300 K：呼呼
 * 铅、汞  没接烟囱的铅炉、装着铅水的坩埚：贴地的白烟
 * 转炉    硅期噼啪，碳期翻滚轰鸣，声音一停就该出钢
 * 锅炉    水快没了：哧哧地冒汽，锅里空响；烧干了：铁板咯咯响，冒黑烟
 * 气体    放到露天的二氧化硫黄、二氧化氮棕红、氯黄绿贴地、砒霜白而贴地；气管敞口嘶嘶响（看不见的煤气也听得到）
 * </pre>
 */
final class DeviceCues {
    private static final double ROAR_FROM_K = 1300;
    /** 一次放出的气体不到这么多，看不出颜色。 */
    private static final double VISIBLE_MOL = 0.02;
    private static final Map<String, Smoke> GAS_SMOKE = Map.of("sulfur_dioxide", Smoke.YELLOW, "sulfur_trioxide", Smoke.WHITE_HEAVY,
            "nitrogen_dioxide", Smoke.BROWN_RED, "chlorine", Smoke.YELLOW_GREEN, "arsenic_trioxide", Smoke.WHITE_HEAVY);

    static void bootstrap() {
        Watchers.register(DeviceCues::observe);
        Atmosphere.registerOpenAirListener(DeviceCues::vented);
    }

    private static void observe(ServerLevel level, BlockEntity entity, List<ServerPlayer> near) {
        BlockPos pos = entity.getBlockPos();
        if (entity instanceof ConverterBlockEntity converter) {
            if (!converter.blowing() || !converter.hasCharge()) return;
            Steelmaking.Phase phase = converter.phase();
            if (phase == Steelmaking.Phase.CARBON) {
                Cues.sound(level, pos, Sound.BOIL);
                Cues.sound(level, pos, Sound.ROAR);
            } else if (phase == Steelmaking.Phase.SILICON) {
                Cues.sound(level, pos, Sound.CRACKLE);
            }
            return;
        }
        if (entity instanceof com.trtr.ironworks.BoilerBlockEntity vessel) {
            boiler(level, pos, vessel.boiler());
            return;
        }
        if (fuming(level, entity)) Cues.smoke(level, pos, Smoke.WHITE_HEAVY);
        if (!entity.getBlockState().hasProperty(BlockStateProperties.LIT) || !entity.getBlockState().getValue(BlockStateProperties.LIT)) return;
        double temperature;
        boolean smothered = false;
        if (entity instanceof com.trtr.block.entity.SmallFurnaceBlockEntity small) {
            temperature = small.temperature();
            smothered = small.smothered();
        } else if (entity instanceof FurnaceBlockEntity furnace) {
            temperature = furnace.temperature();
            smothered = furnace.furnace().isLit() && furnace.furnace().atmosphere() == FurnaceModel.Atmosphere.REDUCING;
        } else {
            return;
        }
        FurnaceModel model = ((FurnaceBlockEntity) entity).furnace();
        com.trtr.process.FurnaceFuel burning = model.burning();
        Smoke smoke = com.trtr.process.SensoryCues.fireSmoke(temperature, smothered, burning);
        if (smoke != null) Cues.smoke(level, pos, smoke);
        // Wet wood spits and hisses; any wood crackles while the fire is young; a fire that draws well roars.
        if (burning != null && burning.wet()) {
            Cues.sound(level, pos, level.getRandom().nextBoolean() ? Sound.HISS : Sound.CRACKLE);
        } else if (burning != null && burning.wood() && level.getRandom().nextInt(3) == 0) {
            Cues.sound(level, pos, Sound.CRACKLE);
        }
        if (temperature >= ROAR_FROM_K && level.getRandom().nextInt(3) == 0) Cues.sound(level, pos, Sound.ROAR);
    }

    /** 水面低到这一成，火管露出来，试水的小龙头放出来的是汽不是水。 */
    private static final double BOILER_LOW = 0.1;

    /** 没装水位表也知道要添水了：先是空响和漏汽声，烧干以后板子烧得胀起来，咯咯地响，漆和垢烧着冒黑烟。再过半分钟就炸。 */
    private static void boiler(ServerLevel level, BlockPos pos, com.trtr.process.SteamRules.Boiler boiler) {
        if (!boiler.lit() || boiler.waterFraction() > BOILER_LOW) return;
        if (boiler.drySeconds() > 0) {
            Cues.sound(level, pos, Sound.CREAK);
            Cues.smoke(level, pos, Smoke.BLACK_DENSE);
        } else {
            Cues.sound(level, pos, Sound.HISS);
            Cues.sound(level, pos, Sound.BOIL);
            Cues.smoke(level, pos, Smoke.WHITE_LIGHT);
        }
    }

    private static boolean fuming(ServerLevel level, BlockEntity entity) {
        if (Fumes.vented(level, entity.getBlockPos())) return false;
        if (entity instanceof Fumes.Source source) {
            return source.fume(ChronicLoad.Kind.LEAD) > 0 || source.fume(ChronicLoad.Kind.MERCURY) > 0;
        }
        return entity instanceof CrucibleFurnaceBlockEntity furnace && furnace.temperature() >= com.trtr.chem.LeadAlloys.LEAD_MELT_K
                && furnace.crucible().contents().amountOf(com.trtr.chem.LeadSilverSubstances.LEAD) > 1;
    }

    /** 气体到了露天：有颜色的看得见，气管敞着口的听得见。 */
    private static void vented(ServerLevel level, BlockPos pos, Mixture gas) {
        gas.asMap().entrySet().stream().filter(entry -> entry.getValue() >= VISIBLE_MOL && GAS_SMOKE.containsKey(entry.getKey().id()))
                .max(Map.Entry.comparingByValue())
                .ifPresent(entry -> Cues.smoke(level, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, GAS_SMOKE.get(entry.getKey().id())));
        if (level.getRandom().nextInt(3) != 0) return;
        for (Direction direction : Direction.values()) {
            if (level.getBlockState(pos.relative(direction)).is(FluidModule.GAS_PIPE.get())) {
                Cues.sound(level, pos, Sound.LEAK);
                return;
            }
        }
    }

    private DeviceCues() {}
}
