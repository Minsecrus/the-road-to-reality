package com.trtr.arms;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import java.util.function.Supplier;

import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.TRTRRecipes;
import com.trtr.chem.ArmsChemistry;
import com.trtr.chem.Heat;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.LateChemSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.fluid.WaterPails;
import com.trtr.forge.HotItem;
import com.trtr.forge.Workpieces;
import com.trtr.mining.RockHardness;
import com.trtr.module.Module;
import com.trtr.process.ArmsRules;
import com.trtr.process.ArmsRules.Suit;
import com.trtr.process.Forging;
import com.trtr.synthesis.TubeFurnaceBlockEntity;
import com.trtr.vacuum.SinteringBottleBlockEntity;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.SimpleTier;
import net.neoforged.neoforge.common.crafting.IngredientType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 兵器、盔甲和更好的工具（docs/047）。剑、矛、弩是锻造模块的锻件（{@link com.trtr.forge.ToolKind}），青铜剑和甲片是坩埚炉的铸件；
 * 这里是盔甲、盾、复合弩、硬质合金、油锯，和它们的规则。数在 {@link ArmsRules}。
 */
@Module
public final class ArmsModule {
    private static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, TRTR.MODID);
    private static final DeferredRegister.Items I = TRTRItems.ITEMS;

    /** 尼龙布、芳纶布由聚合物那边织，这里只认标签。 */
    public static final TagKey<Item> NYLON_CLOTH = TagKey.create(Registries.ITEM, id("materials/nylon_cloth"));
    public static final TagKey<Item> ARAMID_CLOTH = TagKey.create(Registries.ITEM, id("materials/aramid_cloth"));

    // ---- 甲片和甲丝：热的铁件，带成分、热处理
    public static final DeferredItem<Item> HELMET_BOWL = piece("iron_helmet_bowl", 1);
    public static final DeferredItem<Item> BREASTPLATE = piece("iron_breastplate", 1);
    public static final DeferredItem<Item> CUISSES = piece("iron_cuisses", 1);
    public static final DeferredItem<Item> SABATONS = piece("iron_sabatons", 1);
    public static final DeferredItem<Item> IRON_WIRE = piece("iron_wire", 64);

    // ---- 盔甲，头胸腿脚
    public static final List<DeferredItem<SuitItem>> QUILTED = suit(Suit.QUILTED, SoundEvents.ARMOR_EQUIP_LEATHER, "quilted_cap", "quilted_jacket", "quilted_leggings", "quilted_boots");
    public static final List<DeferredItem<SuitItem>> BRONZE = suit(Suit.BRONZE, SoundEvents.ARMOR_EQUIP_GOLD, "bronze_helmet", "bronze_cuirass", "bronze_greaves", "bronze_boots");
    public static final List<DeferredItem<SuitItem>> MAIL = suit(Suit.MAIL, SoundEvents.ARMOR_EQUIP_CHAIN, "mail_coif", "mail_hauberk", "mail_leggings", "mail_boots");
    public static final List<DeferredItem<SuitItem>> PLATE = suit(Suit.PLATE, SoundEvents.ARMOR_EQUIP_IRON, "plate_helmet", "plate_cuirass", "plate_leggings", "plate_boots");
    public static final List<DeferredItem<SuitItem>> COMPOSITE = suit(Suit.COMPOSITE, SoundEvents.ARMOR_EQUIP_NETHERITE, "combat_helmet", "plate_vest", "aramid_leggings", "aramid_boots");
    public static final List<DeferredItem<SuitItem>> NYLON = suit(Suit.NYLON, SoundEvents.ARMOR_EQUIP_LEATHER, null, "nylon_vest", null, null);
    /** 全部六种，展览和测试照着走。 */
    public static final List<List<DeferredItem<SuitItem>>> SUITS = List.of(QUILTED, BRONZE, MAIL, PLATE, COMPOSITE, NYLON);

    // ---- 盾和复合弩
    /** 木板箍一圈铁：挡法、耐久都同原版的盾。 */
    public static final DeferredItem<ShieldItem> SHIELD = I.register("boarded_shield", () -> new ShieldItem(new Item.Properties().durability(336)) {
        @Override public int getEnchantmentValue(ItemStack stack) { return Upkeep.enchantability(stack); }
    });
    public static final DeferredItem<SteelCrossbowItem.Compound> COMPOUND_CROSSBOW = I.register("compound_crossbow",
            () -> new SteelCrossbowItem.Compound(new Item.Properties()));

    // ---- 硬质合金、工业陶瓷（插板、泵/机械用陶瓷轴套）
    public static final DeferredItem<Item> CARBIDE_BLANK = I.registerItem("carbide_blank", Item::new);
    public static final DeferredItem<Item> CARBIDE_TIP = I.registerItem("carbide_tip", Item::new);
    public static final DeferredItem<Item> GREEN_CERAMIC_PLATE = I.registerItem("green_ceramic_plate", Item::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> CERAMIC_PLATE = I.registerItem("ceramic_plate", Item::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> RAW_CERAMIC_BUSHING = I.registerItem("raw_ceramic_bushing", Item::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> CERAMIC_BUSHING = I.registerItem("ceramic_bushing", Item::new, new Item.Properties().stacksTo(16));

    public static final Tier CARBIDE_TIER = new SimpleTier(BlockTags.INCORRECT_FOR_NETHERITE_TOOL, ArmsRules.CARBIDE_LIFE, (float) ArmsRules.CARBIDE_SPEED, 5, 20,
            () -> Ingredient.EMPTY);
    public static final DeferredItem<Item> CARBIDE_PICKAXE = I.register("carbide_pickaxe", () -> new PickaxeItem(CARBIDE_TIER,
            new Item.Properties().attributes(DiggerItem.createAttributes(CARBIDE_TIER, 1, -2.8F))) {
        @Override public int getEnchantmentValue(ItemStack stack) { return Upkeep.enchantability(stack); }
        @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return Upkeep.repairs(stack, material); }
    });
    public static final DeferredItem<Item> CARBIDE_SWORD = I.register("carbide_sword", () -> new SwordItem(CARBIDE_TIER,
            new Item.Properties().attributes(SwordItem.createAttributes(CARBIDE_TIER, 0, -2.4F))) {
        @Override public int getEnchantmentValue(ItemStack stack) { return Upkeep.enchantability(stack); }
        @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return Upkeep.repairs(stack, material); }
    });

    // ---- 油锯：链是高速钢的，锯木头的硬度绰绰有余
    public static final Tier SAW_TIER = new SimpleTier(BlockTags.INCORRECT_FOR_IRON_TOOL, ArmsRules.SAW_LIFE, ArmsRules.SAW_SPEED, 4, 20, () -> Ingredient.EMPTY);
    public static final DeferredItem<ChainsawItem> CHAINSAW = I.register("chainsaw", () -> new ChainsawItem(SAW_TIER,
            new Item.Properties().attributes(DiggerItem.createAttributes(SAW_TIER, 3, -3))));
    private static final double SAW_CHAIN_HARDNESS = 8.6;

    // ---- 合成
    public static final DeferredHolder<RecipeSerializer<?>, ArmsAssemblyRecipe.Serializer> ASSEMBLY = TRTRRecipes.SERIALIZERS.register("arms_assembly",
            ArmsAssemblyRecipe.Serializer::new);
    public static final DeferredHolder<IngredientType<?>, IngredientType<SteelStock>> STEEL_STOCK = WaterPails.TYPES.register("steel_stock",
            () -> new IngredientType<>(SteelStock.CODEC));

    // ---- 粉末冶金的数
    /** 一对刀头坯用 1 mol 碳化钨、0.2 mol 镍：镍占 6% 重。 */
    public static final double TIP_CARBIDE_MOL = 0.5, TIP_NICKEL_MOL = 0.1;
    /** 镍（钴也一样）和碳化钨 1450 ℃ 上下出共晶液，把粉粒拉紧。 */
    public static final double CARBIDE_SINTER_K = 1720;
    /** 一对小刀头，表面 20 cm²，1720 K 辐射掉半千瓦，夹头散掉的更多。 */
    public static final double CARBIDE_SINTER_WATTS = 2_000;
    /** 反应烧结的碳化硅：硅 1687 K 熔化，渗进坯里和炭黑再生成碳化硅，把原来的颗粒粘牢。 */
    public static final double CERAMIC_FIRING_K = 1750;
    public static final double PLATE_CARBIDE_MOL = 5, PLATE_CARBON_MOL = 1;

    public static void init(IEventBus modBus) {
        MATERIALS.register(modBus);
        Workpieces.registerProduct(Forging.Product.HELMET_BOWL, HELMET_BOWL);
        Workpieces.registerProduct(Forging.Product.BREASTPLATE, BREASTPLATE);
        Workpieces.registerProduct(Forging.Product.CUISSES, CUISSES);
        Workpieces.registerProduct(Forging.Product.SABATONS, SABATONS);
        Compositions.registerDefault(ArmsModule::defaultComposition);
        RockHardness.registerTool(stack -> stack.is(CARBIDE_PICKAXE.get()) || stack.is(CARBIDE_SWORD.get()) ? OptionalDouble.of(ArmsRules.CARBIDE_HARDNESS)
                : stack.is(CHAINSAW.get()) ? OptionalDouble.of(SAW_CHAIN_HARDNESS) : OptionalDouble.empty());
        TubeFurnaceBlockEntity.registerGasReaction(ArmsChemistry.TUNGSTEN_CARBURISATION);
        com.trtr.knowledge.Notebook.registerReactions(ArmsChemistry.all());
        SinteringBottleBlockEntity.registerBlank(new SinteringBottleBlockEntity.Blank(CARBIDE_BLANK, CARBIDE_TIP, CARBIDE_SINTER_K, CARBIDE_SINTER_WATTS));
        ElectricFurnaceBlockEntity.registerFiring(GREEN_CERAMIC_PLATE, CERAMIC_FIRING_K, CERAMIC_PLATE);
        ElectricFurnaceBlockEntity.registerFiring(RAW_CERAMIC_BUSHING, CERAMIC_FIRING_K, CERAMIC_BUSHING);
    }

    private static Mixture defaultComposition(ItemStack stack) {
        double t = Heat.AMBIENT_K;
        if (stack.is(CARBIDE_BLANK.get()) || stack.is(CARBIDE_TIP.get())) {
            return Mixture.of(t, ArmsChemistry.TUNGSTEN_CARBIDE, TIP_CARBIDE_MOL).plus(SynthesisSubstances.NICKEL, TIP_NICKEL_MOL);
        }
        if (stack.is(GREEN_CERAMIC_PLATE.get())) {
            return Mixture.of(t, LateChemSubstances.SILICON_CARBIDE, PLATE_CARBIDE_MOL).plus(TRTRSubstances.CARBON, PLATE_CARBON_MOL)
                    .plus(IronworksChemistry.SILICON, PLATE_CARBON_MOL);
        }
        if (stack.is(CERAMIC_PLATE.get())) return Mixture.of(t, LateChemSubstances.SILICON_CARBIDE, PLATE_CARBIDE_MOL + PLATE_CARBON_MOL);
        if (stack.is(RAW_CERAMIC_BUSHING.get()) || stack.is(CERAMIC_BUSHING.get())) {
            return Mixture.of(t, com.trtr.chem.ElectricSubstances.ALUMINA, 4);
        }
        // A coil of wire is a third of a bar; the suits weigh what their recipes put in.
        if (stack.is(IRON_WIRE.get())) return Workpieces.wroughtIron(Forging.BAR_MOL / 3);
        return null;
    }

    /** 附魔力取最高一档的：硬质合金、油锯、复合弩、现代的甲。 */
    static boolean isModern(ItemStack stack) {
        return stack.is(CARBIDE_PICKAXE.get()) || stack.is(CARBIDE_SWORD.get()) || stack.is(CHAINSAW.get()) || stack.is(COMPOUND_CROSSBOW.get())
                || stack.getItem() instanceof SuitItem armour && (armour.suit() == Suit.COMPOSITE || armour.suit() == Suit.NYLON);
    }

    private static DeferredItem<Item> piece(String name, int stackSize) {
        return I.register(name, () -> new HotItem(new Item.Properties().stacksTo(stackSize)));
    }

    private static List<DeferredItem<SuitItem>> suit(Suit suit, Holder<SoundEvent> sound, String... names) {
        Supplier<ArmorMaterial> material = () -> new ArmorMaterial(java.util.Map.of(), 0, sound, () -> Ingredient.EMPTY, List.of(new ArmorMaterial.Layer(id(suit.key()))), 0, 0);
        Holder<ArmorMaterial> holder = MATERIALS.register(suit.key(), material);
        List<DeferredItem<SuitItem>> pieces = new ArrayList<>();
        for (int piece = 0; piece < names.length; piece++) {
            int index = piece;
            if (names[piece] != null) pieces.add(I.register(names[piece], () -> new SuitItem(holder, suit, index, new Item.Properties())));
        }
        return List.copyOf(pieces);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(TRTR.MODID, path);
    }

    private ArmsModule() {}
}
