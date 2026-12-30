package com.trtr.life;

import java.util.EnumSet;
import java.util.Set;

import com.trtr.process.ProtectionRules;
import com.trtr.process.ProtectionRules.Gear;
import com.trtr.process.ProtectionRules.Hazard;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 工作防护的查询接口（docs/020 第四节）。产生危害的模块在结算伤害或负荷之前问一句：
 * {@code damage *= 1 - Protection.reduces(player, Hazard.SPARKS)}。
 */
public final class Protection {
    /** 这种危害被玩家身上的装备减掉多少，0～1。 */
    public static double reduces(Player player, Hazard hazard) {
        return ProtectionRules.reduction(hazard, worn(player));
    }

    /** 同上，对任何活物：居民按他穿着的防护算，别的活物没有防护。 */
    public static double reduces(net.minecraft.world.entity.LivingEntity victim, Hazard hazard) {
        if (victim instanceof Player player) return reduces(player, hazard);
        return victim instanceof com.trtr.settler.SettlerEntity settler ? ProtectionRules.reduction(hazard, settler.gear()) : 0;
    }

    /** 玩家能不能空手（或戴着手套）拿这个温度的工件。 */
    public static boolean canHandle(Player player, double temperatureK) {
        return ProtectionRules.canHandle(temperatureK, worn(player));
    }

    public static Set<Gear> worn(Player player) {
        // 穿着的全部物品由防护接缝给出：四个盔甲栏，装了饰品栏模组时再加上饰品栏（docs/029）。
        Set<Gear> worn = EnumSet.noneOf(Gear.class);
        for (ItemStack stack : com.trtr.compat.api.ProtectiveSlots.worn(player)) {
            if (stack.isEmpty()) continue;
            if (stack.getItem() instanceof LifeItems.GearItem gear && gear.gear() != null) worn.add(gear.gear());
            // 别的模组或数据包的护具按标签认。
            if (stack.is(com.trtr.compat.api.ProtectiveSlots.APRON)) worn.add(Gear.APRON);
            if (stack.is(com.trtr.compat.api.ProtectiveSlots.GLOVES)) worn.add(Gear.GLOVES);
            if (stack.is(com.trtr.compat.api.ProtectiveSlots.MASK)) worn.add(Gear.MASK);
            if (stack.is(com.trtr.compat.api.ProtectiveSlots.GOGGLES)) worn.add(Gear.GOGGLES);
            if (worn.contains(Gear.FILTER_MASK)) worn.add(Gear.MASK); // 滤罐面具也挡粉尘
        }
        return worn;
    }

    /** 危害真的发生了一次：给对应的装备掉一点耐久。 */
    public static void wear(Player player, Hazard hazard) {
        for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) {
            if (!slot.isArmor()) continue;
            ItemStack armor = player.getItemBySlot(slot);
            if (armor.getItem() instanceof LifeItems.GearItem gear && gear.gear() != null
                    && ProtectionRules.reduction(hazard, EnumSet.of(gear.gear())) > 0) {
                armor.hurtAndBreak(1, player, slot);
            }
        }
    }

    /** 每次热活溅到人的机会。 */
    public static final float SPARK_CHANCE = 0.2F;

    /** 浇铸、锻焊时金属溅出来：烫一下（1 点），皮围裙挡住八成（docs/020 皮围裙）。居民的同一条在 {@code SettlerEntity.hotWork}。 */
    public static void hotWork(Player player) {
        if (player.level().isClientSide() || player.hasInfiniteMaterials() || player.getRandom().nextFloat() >= SPARK_CHANCE) return;
        double stopped = ProtectionRules.reduction(Hazard.SPARKS, worn(player));
        if (stopped >= 0.5) {
            wear(player, Hazard.SPARKS);
            return;
        }
        player.hurt(player.damageSources().hotFloor(), (float) (1 - stopped));
        player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.trtr.sparks_burn"), true);
    }

    private Protection() {}
}
