package com.trtr.latechem;

import java.util.ArrayList;
import java.util.List;

import com.trtr.TRTR;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.LateChemSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.life.Protection;
import com.trtr.mineworks.MineAtmosphere;
import com.trtr.process.LateHazards;
import com.trtr.process.LateHazards.Lungs;
import com.trtr.process.ProtectionRules;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * 危险物的后果接进世界（docs/016 危险物；规则在 process.LateHazards）：
 * 氢气在密闭空间里积到 4%～75% 遇明火爆炸；钠掉进水里、淋了雨、投进盛水的容器就炸；
 * 二氧化氮吸进去记剂量，六个游戏小时后发作。都受游戏规则 trtrGasHazards 控制。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class HazardEvents {
    private static final String NO2_LATENT = "trtr_no2_latent";
    private static final String NO2_DUE = "trtr_no2_due";
    private static final String NO2_ACTIVE = "trtr_no2_active";
    private static final String SODIUM_WET = "trtr_sodium_wet";

    private static boolean enabled(ServerLevel level) {
        return level.getGameRules().getBoolean(FluidModule.RULE_GAS_HAZARDS);
    }

    @SubscribeEvent
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 20 != 0 || !enabled(level)) {
            return;
        }
        if (Atmosphere.hasGas(level)) {
            igniteHydrogen(level);
        }
        for (ServerPlayer player : level.players()) {
            if (!player.isCreative() && !player.isSpectator()) {
                breathe(level, player, level.getGameTime());
            }
        }
    }

    // ---- hydrogen and air

    /** 一个密闭空间里的明火：格子里的（火把）和贴着格子的（营火、点着的炉子）。没有返回 null。 */
    private static BlockPos flameIn(ServerLevel level, LongSet cells) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (long cell : cells) {
            cursor.set(cell);
            if (MineAtmosphere.flame(level.getBlockState(cursor)) > 0) return cursor.immutable();
            for (Direction side : Direction.values()) {
                cursor.set(cell).move(side);
                soakPack(level, player);
                if (!cells.contains(cursor.asLong()) && level.isLoaded(cursor) && MineAtmosphere.flame(level.getBlockState(cursor)) > 0) {
                    return BlockPos.of(cell);
                }
            }
        }
        return null;
    }

    /** 看一遍存着氢的密闭空间：在爆炸限里又有明火的就炸。返回炸了几处。 */
    public static int igniteHydrogen(ServerLevel level) {
        record Blast(BlockPos seed, BlockPos at, LongSet cells, double hydrogen) {}
        List<Blast> blasts = new ArrayList<>();
        Atmosphere.forEachPocket(level, (seed, cells, gas) -> {
            double hydrogen = gas.amountOf(TRTRSubstances.HYDROGEN);
            if (hydrogen <= 0 || !LateHazards.hydrogenExplosive(LateHazards.hydrogenFraction(hydrogen, cells.size()))) return;
            BlockPos flame = flameIn(level, cells);
            if (flame != null) blasts.add(new Blast(seed, flame, cells, hydrogen));
        });
        for (Blast blast : blasts) {
            int cells = blast.cells().size();
            double fraction = LateHazards.hydrogenFraction(blast.hydrogen(), cells);
            double burnt = LateHazards.hydrogenBurnt(blast.hydrogen(), cells);
            Atmosphere.take(level, blast.seed(), TRTRSubstances.HYDROGEN, burnt);
            // Everyone in the room is caught by the flash; the blast itself is centred on the flame.
            float burn = LateHazards.hydrogenBurnDamage(fraction);
            AABB box = bounds(blast.cells());
            for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, box)) {
                if (blast.cells().contains(victim.blockPosition().asLong()) || blast.cells().contains(BlockPos.containing(victim.getEyePosition()).asLong())) {
                    victim.hurt(level.damageSources().explosion(null, null), burn);
                    if (victim instanceof ServerPlayer player) {
                        player.displayClientMessage(Component.translatable("message.trtr.hydrogen_explosion"), true);
                    }
                }
            }
            BlockPos at = blast.at();
            level.explode(null, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, LateHazards.hydrogenBlastPower(burnt),
                    Level.ExplosionInteraction.BLOCK);
            Atmosphere.rescan(level);
        }
        return blasts.size();
    }

    private static AABB bounds(LongSet cells) {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (long cell : cells) {
            int x = BlockPos.getX(cell), y = BlockPos.getY(cell), z = BlockPos.getZ(cell);
            minX = Math.min(minX, x); minY = Math.min(minY, y); minZ = Math.min(minZ, z);
            maxX = Math.max(maxX, x); maxY = Math.max(maxY, y); maxZ = Math.max(maxZ, z);
        }
        return new AABB(minX, minY - 1, minZ, maxX + 1, maxY + 1, maxZ + 1);
    }

    // ---- sodium and water

    /** 这件物品里的钠，mol（整叠）。 */
    public static double sodiumIn(ItemStack stack) {
        if (stack.isEmpty() || FluidItems.capacity(stack) > 0) return 0;
        return Compositions.of(stack).amountOf(ElectricSubstances.SODIUM) * stack.getCount();
    }

    /** 钠在 pos 遇了水：炸，放出的氢散在那里。返回爆炸威力（太少不炸返回 0）。 */
    public static float sodiumMeetsWater(ServerLevel level, BlockPos pos, double sodiumMol) {
        float power = LateHazards.sodiumBlastPower(sodiumMol);
        if (power <= 0) return 0;
        level.playSound(null, pos, SoundEvents.GENERIC_EXTINGUISH_FIRE, SoundSource.BLOCKS, 1.0F, 1.6F);
        level.explode(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, power, Level.ExplosionInteraction.BLOCK);
        Atmosphere.release(level, pos.above(), TRTRSubstances.HYDROGEN, LateHazards.sodiumHydrogen(sodiumMol));
        return power;
    }

    /** 丢在地上的钠：掉进水里、淋着雨就炸。 */
    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof ItemEntity item) || item.tickCount % 5 != 0 || !(item.level() instanceof ServerLevel level)
                || !item.isInWaterOrRain() || !enabled(level)) {
            return;
        }
        double sodium = sodiumIn(item.getItem());
        if (sodium >= LateHazards.SODIUM_MIN_MOL) {
            BlockPos pos = item.blockPosition();
            item.discard();
            sodiumMeetsWater(level, pos, sodium);
        }
    }

    /** 把钠投进盛着水的容器：一样炸；烧碱留在容器里。排在容器自己的交互之前。 */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onUseOnVessel(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !enabled(level)
                || !(level.getBlockEntity(event.getPos()) instanceof VesselBlockEntity vessel) || vessel.solution().waterMb() < 1) {
            return;
        }
        ItemStack held = event.getItemStack();
        double sodium = sodiumIn(held.copyWithCount(1));
        if (sodium < LateHazards.SODIUM_MIN_MOL) {
            return;
        }
        held.consume(1, event.getEntity());
        Solution liquor = vessel.solution();
        double reacted = Math.min(sodium, liquor.waterMb() / Solution.WATER_MOLAR_MASS);
        vessel.setSolution(liquor.withWater(liquor.waterMb() - reacted * Solution.WATER_MOLAR_MASS)
                .plusSolute(FluidSubstances.SODIUM_HYDROXIDE, reacted));
        sodiumMeetsWater(level, event.getPos().above(), sodium);
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
    }

    // ---- nitrogen dioxide

    public static Lungs lungs(Player player) {
        CompoundTag data = player.getPersistentData();
        return new Lungs(data.getDouble(NO2_LATENT), data.getLong(NO2_DUE), data.getDouble(NO2_ACTIVE));
    }

    private static void store(Player player, Lungs lungs) {
        CompoundTag data = player.getPersistentData();
        if (lungs.clear()) {
            data.remove(NO2_LATENT);
            data.remove(NO2_DUE);
            data.remove(NO2_ACTIVE);
        } else {
            data.putDouble(NO2_LATENT, lungs.latent());
            data.putLong(NO2_DUE, lungs.dueTick());
            data.putDouble(NO2_ACTIVE, lungs.active());
        }
    }

    /**
     * 每秒一次：头部的二氧化氮够浓就记剂量（当时只是呛一下）；潜伏期满了开始发作，每两秒结算一次伤害。
     * now 是当前游戏刻（测试用它跳过等待）。返回这一次结算的伤害。
     */
    public static float breathe(ServerLevel level, Player player, long now) {
        Lungs lungs = lungs(player);
        double concentration = Atmosphere.hasGas(level)
                ? Atmosphere.concentration(level, BlockPos.containing(player.getEyePosition()), LateChemSubstances.NITROGEN_DIOXIDE) : 0;
        double dose = LateHazards.nitrousDose(concentration, Protection.reduces(player, ProtectionRules.Hazard.DUST));
        if (dose > 0) {
            if (lungs.clear()) player.displayClientMessage(Component.translatable("message.trtr.gas_nitrogen_dioxide"), true);
            lungs = LateHazards.inhale(lungs, dose, now);
        } else if (lungs.clear()) {
            return 0;
        }
        lungs = LateHazards.mature(lungs, now);
        float hit = 0;
        if (lungs.active() > 0 && now / 20 % 2 == 0) {
            hit = LateHazards.nitrousHit(lungs);
            lungs = LateHazards.afterHit(lungs);
            player.hurt(level.damageSources().magic(), hit);
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 100, 1, true, false));
    /**
     * 每秒一次：身上湿着又带着散放的钠，先嘶嘶冒泡，泡够了就一件一件地着。装在油罐里的不算。
     * 不湿的人只看一眼湿不湿，不翻背包。返回这一次着的那件里有多少钠。
     */
    public static double soakPack(ServerLevel level, Player player) {
        CompoundTag data = player.getPersistentData();
        if (!player.isInWaterOrRain()) {
            data.remove(SODIUM_WET);
            return 0;
        }
        ItemStack piece = ItemStack.EMPTY;
        for (int slot = 0; slot < player.getInventory().getContainerSize() && piece.isEmpty(); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (sodiumIn(stack.copyWithCount(1)) >= LateHazards.SODIUM_MIN_MOL) piece = stack;
        }
        if (piece.isEmpty()) {
            data.remove(SODIUM_WET);
            return 0;
        }
        int wet = data.getInt(SODIUM_WET) + LateHazards.packWetness(player.isInWater());
        if (wet < LateHazards.PACK_WETNESS_FLARE) {
            data.putInt(SODIUM_WET, wet);
            player.displayClientMessage(Component.translatable("message.trtr.sodium_fizzing"), true);
            level.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.4F, 1.8F);
            return 0;
        }
        data.putInt(SODIUM_WET, wet - LateHazards.PACK_WETNESS_STEP);
        double sodium = sodiumIn(piece.split(1));
        level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXTINGUISH_FIRE, SoundSource.PLAYERS, 1.0F, 1.6F);
        level.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY(0.5), player.getZ(), 20, 0.3, 0.3, 0.3, 0.05);
        Atmosphere.release(level, player.blockPosition().above(), TRTRSubstances.HYDROGEN, LateHazards.sodiumHydrogen(sodium));
        player.igniteForSeconds(4);
        player.hurt(level.damageSources().onFire(), LateHazards.packBurn(sodium));
        player.displayClientMessage(Component.translatable("message.trtr.sodium_flares"), true);
        return sodium;
    }

            player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 100, 1, true, false));
            player.displayClientMessage(Component.translatable("message.trtr.lung_oedema"), true);
        }
        store(player, lungs);
        return hit;
    }

    private HazardEvents() {}
}
