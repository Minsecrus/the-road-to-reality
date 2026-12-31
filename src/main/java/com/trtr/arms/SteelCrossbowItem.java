package com.trtr.arms;

import java.util.List;

import com.trtr.forge.Workpieces;
import com.trtr.process.ArmsRules;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 弩（docs/047）。钢弩的力气看弓臂的硬度，张一次要 1.8 秒；复合弩由 {@link Compound} 改几个数。
 * 装箭、射击、附魔都是原版弩的那一套，只换张弦的时间、箭速和箭的底子。
 */
public class SteelCrossbowItem extends CrossbowItem {
    /** 原版写死的张弦时间，秒：它的公式都按这个算。 */
    private static final double VANILLA_SPAN = 1.25;

    public SteelCrossbowItem(Properties properties) {
        super(properties.stacksTo(1).durability(465));
    }

    protected double spanSeconds() {
        return ArmsRules.STEEL_SPAN_SECONDS;
    }

    /** 离弦时的伤害底子。 */
    protected double bolt(ItemStack weapon) {
        return ArmsRules.bolt(Workpieces.hardness(weapon));
    }

    protected float velocity(float vanilla) {
        return vanilla;
    }

    /** 张满要几刻；快速装填照比例缩短。 */
    public int spanTicks(ItemStack stack, LivingEntity user) {
        return (int) Math.ceil(CrossbowItem.getChargeDuration(stack, user) * spanSeconds() / VANILLA_SPAN - 1e-6);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return spanTicks(stack, user) + 3;
    }

    /** 把已经拉了多久折成原版弩的进度，剩下的交给原版。 */
    private int vanillaLeft(ItemStack stack, LivingEntity user, int left) {
        int total = getUseDuration(stack, user);
        return total - (int) Math.floor((total - left) * VANILLA_SPAN / spanSeconds() + 1e-6);
    }

    @Override
    public void releaseUsing(ItemStack stack, Level level, LivingEntity user, int left) {
        super.releaseUsing(stack, level, user, vanillaLeft(stack, user, left));
    }

    @Override
    public void onUseTick(Level level, LivingEntity user, ItemStack stack, int left) {
        super.onUseTick(level, user, stack, vanillaLeft(stack, user, left));
    }

    @Override
    public void performShooting(Level level, LivingEntity shooter, InteractionHand hand, ItemStack weapon, float velocity, float spread, @Nullable LivingEntity target) {
        super.performShooting(level, shooter, hand, weapon, velocity(velocity), spread, target);
    }

    @Override
    protected Projectile createProjectile(Level level, LivingEntity shooter, ItemStack weapon, ItemStack ammunition, boolean critical) {
        Projectile projectile = super.createProjectile(level, shooter, weapon, ammunition, critical);
        if (projectile instanceof AbstractArrow arrow) {
            // The arrow's own worth above a plain one is kept; the hit is speed times base, so the base is what the prod gives over the speed.
            arrow.setBaseDamage(bolt(weapon) / velocity(3.15F) + arrow.getBaseDamage() - 2);
        }
        return projectile;
    }

    /** 平均打多少：原版的弩箭总是暴击，随机再加零到一半。 */
    public double averageDamage(ItemStack stack) {
        double base = Math.ceil(bolt(stack) - 1e-6);
        return base + Math.floor(base / 2 + 1) / 2;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        lines.add(Component.translatable("tooltip.trtr.crossbow.power", String.valueOf(Math.round(averageDamage(stack))),
                String.valueOf(spanSeconds())).withStyle(ChatFormatting.DARK_GREEN));
    }

    @Override
    public Component getName(ItemStack stack) {
        return Workpieces.name(stack, getDescriptionId(stack));
    }

    @Override
    public int getEnchantmentValue(ItemStack stack) {
        return Upkeep.enchantability(stack);
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack material) {
        return Upkeep.repairs(stack, material);
    }

    /** 复合弩：弹簧钢短臂，弦绕过两只偏心滑轮，拉到底最省力。 */
    public static final class Compound extends SteelCrossbowItem {
        public static final int LIFE = 3200;

        public Compound(Properties properties) {
            super(properties);
        }

        @Override protected double spanSeconds() { return ArmsRules.COMPOUND_SPAN_SECONDS; }
        @Override protected double bolt(ItemStack weapon) { return ArmsRules.COMPOUND_BOLT; }
        @Override protected float velocity(float vanilla) { return vanilla > 3 ? ArmsRules.COMPOUND_VELOCITY : vanilla; }
        @Override public Component getName(ItemStack stack) { return Component.translatable(getDescriptionId(stack)); }
        @Override public int getMaxDamage(ItemStack stack) { return LIFE; }
    }
}
