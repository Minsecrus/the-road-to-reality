package com.trtr.arms;

import com.trtr.TRTRComponents;
import com.trtr.chem.CopperAlloy;
import com.trtr.component.Compositions;
import com.trtr.forge.Workpieces;
import com.trtr.process.ArmsRules;
import com.trtr.process.ArmsRules.Suit;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;

/**
 * 一件盔甲（docs/047）。护甲、韧性、减速按 {@link ArmsRules.Suit}；金属的再看这一件的成分和热处理，跟着物品走。
 * 没有成分组件的（创造模式取出的）按正好的材料算。
 */
public final class SuitItem extends ArmorItem {
    private static final ArmorItem.Type[] PIECES = {Type.HELMET, Type.CHESTPLATE, Type.LEGGINGS, Type.BOOTS};

    private final Suit suit;
    private final int piece;

    public SuitItem(Holder<ArmorMaterial> material, Suit suit, int piece, Properties properties) {
        super(material, PIECES[piece], properties.durability(suit.life(piece)));
        this.suit = suit;
        this.piece = piece;
    }

    public Suit suit() {
        return suit;
    }

    /** 头 0、胸 1、腿 2、脚 3。 */
    public int piece() {
        return piece;
    }

    /** 锻出来、拉丝编出来的铁甲：材料问 {@link Workpieces}。 */
    public static boolean isForged(ItemStack stack) {
        return stack.getItem() instanceof SuitItem item && (item.suit == Suit.PLATE || item.suit == Suit.MAIL);
    }

    public static boolean isBronze(ItemStack stack) {
        return stack.getItem() instanceof SuitItem item && item.suit == Suit.BRONZE;
    }

    /** 这一件材料的硬度。 */
    public static double hardness(ItemStack stack) {
        if (!stack.has(TRTRComponents.COMPOSITION.get())) return Double.MAX_VALUE;
        return isBronze(stack) ? CopperAlloy.hardness(Compositions.of(stack), Compositions.workHardening(stack)) : Workpieces.hardness(stack);
    }

    /** 拼好以后按材料定下耐久。 */
    void settle(ItemStack stack) {
        double factor = !suit.metal() ? 1
                : isBronze(stack) ? ArmsRules.metalLife(CopperAlloy.durability(Compositions.of(stack), 1), CopperAlloy.BRONZE_BASE_DURABILITY)
                : ArmsRules.metalLife(Workpieces.durability(stack, 1), ArmsRules.STEEL_LIFE);
        stack.set(DataComponents.MAX_DAMAGE, Math.max(1, (int) Math.round(suit.life(piece) * factor)));
    }

    @Override
    public ItemAttributeModifiers getDefaultAttributeModifiers(ItemStack stack) {
        double hardness = suit.metal() ? hardness(stack) : 0;
        EquipmentSlotGroup slot = EquipmentSlotGroup.bySlot(getEquipmentSlot());
        ResourceLocation id = ResourceLocation.withDefaultNamespace("armor." + getType().getName());
        ItemAttributeModifiers.Builder builder = ItemAttributeModifiers.builder()
                .add(Attributes.ARMOR, new AttributeModifier(id, suit.armour(piece, hardness), AttributeModifier.Operation.ADD_VALUE), slot);
        double toughness = suit.toughness(piece, hardness);
        if (toughness > 0) builder.add(Attributes.ARMOR_TOUGHNESS, new AttributeModifier(id, toughness, AttributeModifier.Operation.ADD_VALUE), slot);
        // The four pieces of a suit add up to its slowing exactly, because this operation sums before it multiplies.
        if (suit.slowing(piece) > 0) {
            builder.add(Attributes.MOVEMENT_SPEED, new AttributeModifier(ArmsModule.id("armour_weight." + getType().getName()), -suit.slowing(piece),
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE), slot);
        }
        return builder.build();
    }

    @Override
    public Component getName(ItemStack stack) {
        String id = getDescriptionId(stack);
        if (isForged(stack) && stack.has(TRTRComponents.COMPOSITION.get())) return Workpieces.name(stack, id);
        boolean copper = isBronze(stack) && stack.has(TRTRComponents.COMPOSITION.get()) && !CopperAlloy.isBronze(Compositions.of(stack));
        return Component.translatable(isForged(stack) ? id + ".steel" : copper ? id + ".copper" : id);
    }

    @Override
    public int getEnchantmentValue(ItemStack stack) {
        return Upkeep.enchantability(stack);
    }

    @Override
    public boolean isValidRepairItem(ItemStack stack, ItemStack material) {
        return switch (suit) {
            case QUILTED -> material.is(com.trtr.life.LifeModule.CLOTH.get());
            case COMPOSITE -> material.is(ArmsModule.ARAMID_CLOTH) || piece == 0 && Workpieces.isStock(material)
                    && com.trtr.chem.AlloySteel.isManganese(Compositions.of(material)) || piece == 1 && material.is(ArmsModule.CERAMIC_PLATE.get());
            case NYLON -> material.is(ArmsModule.NYLON_CLOTH);
            default -> Upkeep.repairs(stack, material);
        };
    }

    /** 板甲敲散了是几片什么甲片；别的甲拆不得，返回空。 */
    public static ItemStack parts(ItemStack worn) {
        if (!(worn.getItem() instanceof SuitItem item) || item.suit != Suit.PLATE) return ItemStack.EMPTY;
        return switch (item.piece) {
            case 0 -> new ItemStack(ArmsModule.HELMET_BOWL.get());
            case 1 -> new ItemStack(ArmsModule.BREASTPLATE.get(), 2);
            case 2 -> new ItemStack(ArmsModule.CUISSES.get());
            default -> new ItemStack(ArmsModule.SABATONS.get());
        };
    }

    /** 身上的四件，头胸腿脚；不是这里的甲就是 null。 */
    public static Suit[] worn(net.minecraft.world.entity.LivingEntity entity) {
        Suit[] worn = new Suit[4];
        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (int i = 0; i < 4; i++) if (entity.getItemBySlot(slots[i]).getItem() instanceof SuitItem item) worn[i] = item.suit;
        return worn;
    }
}
