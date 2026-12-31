package com.trtr.arms;

import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.TRTRItems.CastShape;
import com.trtr.component.Compositions;
import com.trtr.chem.CopperAlloy;
import com.trtr.forge.ToolKind;
import com.trtr.forge.Workpieces;
import com.trtr.process.ArmsRules;
import com.trtr.process.ArmsRules.Weapon;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** 兵器的攻击力按这一件的硬度给；现代的甲在护甲值以外再挡一份（docs/047）。 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class ArmsEvents {
    /** 这件东西当什么兵器用；不按硬度算的（燧石、镐、锹）返回 null。 */
    private static Weapon weapon(ItemStack stack) {
        ToolKind kind = ToolKind.ofTool(stack);
        if (kind != null) {
            return switch (kind) {
                case SWORD -> Weapon.SWORD;
                case AXE -> Weapon.AXE;
                case SPEAR -> Weapon.SPEAR;
                case KNIFE -> Weapon.KNIFE;
                default -> null;
            };
        }
        if (stack.is(ArmsModule.CARBIDE_SWORD.get())) return Weapon.SWORD;
        CastShape shape = CastShape.ofTool(stack);
        return shape == CastShape.SWORD ? Weapon.SWORD : shape == CastShape.AXE ? Weapon.AXE : shape == CastShape.KNIFE ? Weapon.KNIFE : null;
    }

    /** 兵器刃口的硬度。 */
    private static double hardness(ItemStack stack) {
        if (stack.is(ArmsModule.CARBIDE_SWORD.get())) return ArmsRules.CARBIDE_HARDNESS;
        return TRTRItems.isCopperTool(stack) ? CopperAlloy.hardness(Compositions.of(stack), Compositions.workHardening(stack)) : Workpieces.hardness(stack);
    }

    @SubscribeEvent
    public static void onAttributes(ItemAttributeModifierEvent event) {
        Weapon weapon = weapon(event.getItemStack());
        if (weapon == null) return;
        // One of the points is the bare hand's.
        event.replaceModifier(Attributes.ATTACK_DAMAGE, new AttributeModifier(Item.BASE_ATTACK_DAMAGE_ID,
                Math.max(weapon.damage(hardness(event.getItemStack())), weapon.least(TRTRItems.isCopperTool(event.getItemStack()))) - 1, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND);
    }

    /** 箭、投来的东西、爆炸；否则是挡得住的硬碰硬。火、寒冷、魔法、摔落、饥渴不归甲管。 */
    private static Boolean blast(DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_ARMOR) || source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_FREEZING)
                || source.is(DamageTypeTags.IS_LIGHTNING) || source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypeTags.IS_DROWNING)) return null;
        return source.is(DamageTypeTags.IS_PROJECTILE) || source.is(DamageTypeTags.IS_EXPLOSION);
    }

    @SubscribeEvent
    public static void onDamage(LivingDamageEvent.Pre event) {
        Boolean blast = blast(event.getSource());
        if (blast == null) return;
        double absorbed = ArmsRules.absorbed(SuitItem.worn(event.getEntity()), blast);
        if (absorbed > 0) event.setNewDamage((float) (event.getNewDamage() * (1 - absorbed)));
    }

    private static String percent(double share) {
        return String.format(java.util.Locale.ROOT, "%.0f", 100 * share);
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (stack.getItem() instanceof SuitItem armour) {
            ArmsRules.Suit[] alone = new ArmsRules.Suit[4];
            alone[armour.piece()] = armour.suit();
            double physical = ArmsRules.absorbed(alone, false), blast = ArmsRules.absorbed(alone, true);
            if (blast > 0) {
                event.getToolTip().add((physical > 0 ? Component.translatable("tooltip.trtr.suit.absorbs", percent(physical), percent(blast))
                        : Component.translatable("tooltip.trtr.suit.absorbs_blast", percent(blast))).withStyle(ChatFormatting.DARK_GREEN));
            }
            if (SuitItem.isForged(stack) && stack.has(com.trtr.TRTRComponents.COMPOSITION.get())) com.trtr.forge.ForgeEvents.describe(event);
        }
        Float worn = stack.get(com.trtr.forge.ForgeComponents.WEAR.get());
        if (worn != null) {
            event.getToolTip().add(Component.translatable("tooltip.trtr.forge.worn", percent(worn)).withStyle(ChatFormatting.YELLOW));
        }
    }

    private ArmsEvents() {}
}
