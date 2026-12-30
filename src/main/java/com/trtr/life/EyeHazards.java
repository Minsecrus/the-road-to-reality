package com.trtr.life;

import com.trtr.TRTR;
import com.trtr.block.entity.ThermalBlockEntity;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.ProtectionRules;
import com.trtr.process.ProtectionRules.Hazard;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 伤眼的危害（docs/020 衣与防护：护目镜"看炉火不致盲"）。戴护目镜（{@code trtr:protective/goggles}）就防住，每防一次掉一点耐久。
 * <ul>
 * <li>强光：盯着 {@link ProtectionRules#GLARE_K} 以上的炉子或通电的电弧炉看（准星落在上面，8 格内），每秒一次失明 3 秒。</li>
 * <li>溅眼：锤、钎打岩面迸出石屑（一锤一成），往碱液槽（pH ≥ 11.5）、灌了水的消化坑里加料溅起碱液（三成），给一次失明。</li>
 * </ul>
 * 别的模块的炉子、槽、坑不必改：炉子按 {@code ThermalBlockEntity}、{@code FurnaceBlockEntity} 的炉温算，溅眼在右键事件里先看一眼。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class EyeHazards {
    public static final int GLARE_CHECK_TICKS = 20;
    public static final double GLARE_RANGE = 8;
    public static final int GLARE_BLIND_TICKS = 60;
    /** 一锤迸出石屑进眼的概率。 */
    public static final float CHIP_CHANCE = 0.1F;
    public static final int CHIP_BLIND_TICKS = 40;
    /** 碱液溅眼：pH 在这以上才算。 */
    public static final double LYE_PH = 11.5;
    public static final int LYE_BLIND_TICKS = 100;
    /** 往碱液里加一次料溅起来的概率。 */
    public static final float SPLASH_CHANCE = 0.3F;

    /** 这个方块现在亮得伤眼吗：炉温到了橙黄火，或电弧炉正在起弧。 */
    public static boolean glaring(Level level, BlockPos pos) {
        BlockEntity entity = level.getBlockEntity(pos);
        if (entity instanceof com.trtr.electric.ElectricFurnaceBlockEntity arc
                && arc.kind() == com.trtr.electric.ElectricFurnaceBlockEntity.Kind.ARC && arc.isLit()) {
            return true;
        }
        if (entity instanceof ThermalBlockEntity thermal) return thermal.isLit() && thermal.temperature() >= ProtectionRules.GLARE_K;
        if (entity instanceof FurnaceBlockEntity furnace) return furnace.isLit() && furnace.temperature() >= ProtectionRules.GLARE_K;
        return false;
    }

    /** 危害落到眼上：戴着护目镜就挡住（并磨损），否则失明一阵。返回是否伤到了。 */
    public static boolean strike(Player player, Hazard hazard, int blindTicks, String message) {
        if (player.isCreative() || player.isSpectator()) return false;
        if (Protection.reduces(player, hazard) >= 1) {
            Protection.wear(player, hazard);
            return false;
        }
        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, blindTicks, 0));
        player.displayClientMessage(Component.translatable(message), true);
        return true;
    }

    /** 锤、钎打在岩面上：一成的机会石屑迸进眼里。 */
    public static void rockChip(ServerLevel level, BlockPos pos, Player player) {
        if (level.random.nextFloat() < CHIP_CHANCE) {
            strike(player, Hazard.EYE_SPLASH, CHIP_BLIND_TICKS, "message.trtr.eye_chip");
        }
    }

    /** 碱液溅进眼里。 */
    public static void lyeSplash(Player player) {
        strike(player, Hazard.EYE_SPLASH, LYE_BLIND_TICKS, "message.trtr.eye_lye");
    }

    /**
     * 先于破岩、流体、石灰模块看这次右键（它们会取消事件）：锤或钎落在天然岩石上、往碱液槽或石灰坑里加料，
     * 都有 {@link #SPLASH_CHANCE} 的机会溅眼。只在服务端、工具不在冷却时算，所以一下只算一次。
     */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Player player = event.getEntity();
        ItemStack held = event.getItemStack();
        BlockPos pos = event.getPos();
        if (held.isEmpty() || player.getCooldowns().isOnCooldown(held.getItem())) return;
        BlockState state = level.getBlockState(pos);
        if (com.trtr.rockbreak.RockBreak.isNaturalRock(state)
                && (held.getItem() instanceof com.trtr.item.HammerItem || com.trtr.rockbreak.RockBreakModule.isDrill(held)
                        || held.is(com.trtr.rockbreak.RockBreakModule.PNEUMATIC_DRILLS))) {
            rockChip(level, pos, player);
        } else if (level.getBlockEntity(pos) instanceof com.trtr.fluid.VesselBlockEntity vessel
                && vessel.solution().pH() >= LYE_PH && level.random.nextFloat() < SPLASH_CHANCE) {
            lyeSplash(player);
        } else if (held.is(com.trtr.lime.LimeModule.QUICKLIME.get())
                && level.getBlockEntity(pos) instanceof com.trtr.lime.SlakingPitBlockEntity pit && pit.water() > 0
                && level.random.nextFloat() < SPLASH_CHANCE) {
            lyeSplash(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (!(player.level() instanceof ServerLevel level) || player.tickCount % GLARE_CHECK_TICKS != 0
                || player.isCreative() || player.isSpectator()) {
            return;
        }
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getViewVector(1.0F).scale(GLARE_RANGE));
        BlockHitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (hit.getType() == HitResult.Type.BLOCK && glaring(level, hit.getBlockPos())) {
            strike(player, Hazard.GLARE, GLARE_BLIND_TICKS, "message.trtr.eye_glare");
        }
    }

    private EyeHazards() {}
}
