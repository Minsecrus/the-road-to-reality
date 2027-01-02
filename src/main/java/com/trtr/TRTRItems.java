package com.trtr;

import java.util.function.Supplier;

import com.trtr.item.CrucibleItem;
import com.trtr.item.FireDrillItem;
import com.trtr.item.HammerItem;
import com.trtr.item.MoldBlankItem;
import com.trtr.item.SieveItem;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.common.SimpleTier;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 物品。M0：燧石器无镐（采掘走散石→粗石路线，003）。M2：炭、陶、铜（012）。
 * 工具照原版附魔、上铁砧（ADR-008）。
 */
public final class TRTRItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(TRTR.MODID);

    // —— 原料 ——
    public static final DeferredItem<Item> FLINT = register("flint_shard");
    public static final DeferredItem<Item> PLANT_FIBER = register("plant_fiber");
    public static final DeferredItem<Item> FLINT_BLADE = register("flint_blade");
    public static final DeferredItem<Item> ROPE = register("rope");
    public static final DeferredItem<Item> HIDE = register("hide");
    public static final DeferredItem<Item> SCRAPED_HIDE = register("scraped_hide");
    public static final DeferredItem<Item> GRASS_BUNDLE = register("grass_bundle");
    public static final DeferredItem<FireDrillItem> FIRE_DRILL = ITEMS.register("fire_drill",
            () -> new FireDrillItem(new Item.Properties().durability(32)));

    // —— 燧石器 ——
    public static final DeferredItem<Item> FLINT_AXE = ITEMS.register("flint_axe",
            () -> new AxeItem(Tiers.WOOD, new Item.Properties().durability(55)
                    .attributes(DiggerItem.createAttributes(Tiers.WOOD, 5.0F, -3.2F))) {
                @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
                @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
            });
    public static final DeferredItem<Item> FLINT_KNIFE = ITEMS.register("flint_knife",
            () -> new SwordItem(Tiers.WOOD, new Item.Properties().durability(45)
                    .attributes(SwordItem.createAttributes(Tiers.WOOD, 2, -1.8F))) {
                @Override public boolean canPerformAction(ItemStack stack, ItemAbility ability) {
                    return ability == ItemAbilities.AXE_STRIP || super.canPerformAction(stack, ability);
                }
                @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
                @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
            });
    public static final DeferredItem<Item> FLINT_SHOVEL = ITEMS.register("flint_shovel",
            () -> new ShovelItem(Tiers.WOOD, new Item.Properties().durability(55)
                    .attributes(DiggerItem.createAttributes(Tiers.WOOD, 1.5F, -3.0F))) {
                @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
                @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
            });
    public static final DeferredItem<Item> FLINT_HOE = ITEMS.register("flint_hoe",
            () -> new HoeItem(Tiers.WOOD, new Item.Properties().durability(45)
                    .attributes(DiggerItem.createAttributes(Tiers.WOOD, 0.0F, -2.0F))) {
                @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
                @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
            });

    // —— 粗石器 ——
    public static final DeferredItem<Item> CRUDE_STONE_PICKAXE = ITEMS.register("crude_stone_pickaxe",
            () -> new PickaxeItem(Tiers.STONE, new Item.Properties().durability(100)
                    .attributes(DiggerItem.createAttributes(Tiers.STONE, 1.0F, -2.8F))) {
                @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
                @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
            });

    // —— M2a 炭与陶 ——
    public static final DeferredItem<Item> FIREWOOD = register("firewood");
    public static final DeferredItem<Item> TEMPERED_CLAY = register("tempered_clay");
    public static final DeferredItem<Item> RAW_CRUCIBLE = ITEMS.registerItem("raw_crucible", Item::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<CrucibleItem> CRUCIBLE = ITEMS.registerItem("crucible", CrucibleItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<MoldBlankItem> MOLD_BLANK = ITEMS.registerItem("mold_blank", MoldBlankItem::new);

    // —— M2b 矿料与工具 ——
    public static final DeferredItem<Item> MALACHITE_CHUNK = register("malachite_chunk");
    public static final DeferredItem<Item> CRUSHED_ORE = register("crushed_ore");
    public static final DeferredItem<Item> ORE_CONCENTRATE = register("ore_concentrate");
    public static final DeferredItem<Item> SLAG = register("slag");
    public static final DeferredItem<Item> CRUDE_COPPER = register("crude_copper");
    public static final DeferredItem<HammerItem> STONE_HAMMER = ITEMS.register("stone_hammer",
            () -> new HammerItem(new Item.Properties().durability(120)));
    public static final DeferredItem<SieveItem> SIEVE = ITEMS.register("sieve",
            () -> new SieveItem(new Item.Properties().durability(64)));

    /** 铜的材料族数值（docs/017）。实际耐久与硬度按成分写入每件工具。 */
    public static final Tier COPPER_TIER = new SimpleTier(BlockTags.INCORRECT_FOR_STONE_TOOL, 180, 5.0F, 1.5F, 0,
            () -> Ingredient.EMPTY);

    public static final DeferredItem<Item> COPPER_PICKAXE = ITEMS.register("copper_pickaxe",
            () -> new PickaxeItem(COPPER_TIER, new Item.Properties()
                    .attributes(DiggerItem.createAttributes(COPPER_TIER, 1.0F, -2.8F))) {
                @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
                @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
            });
    public static final DeferredItem<Item> COPPER_AXE = ITEMS.register("copper_axe",
            () -> new AxeItem(COPPER_TIER, new Item.Properties()
                    .attributes(DiggerItem.createAttributes(COPPER_TIER, 6.0F, -3.1F))) {
                @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
                @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
            });
    public static final DeferredItem<Item> COPPER_SHOVEL = ITEMS.register("copper_shovel",
            () -> new ShovelItem(COPPER_TIER, new Item.Properties()
                    .attributes(DiggerItem.createAttributes(COPPER_TIER, 1.5F, -3.0F))) {
                @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
                @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
            });
    public static final DeferredItem<Item> COPPER_HOE = ITEMS.register("copper_hoe",
            () -> new HoeItem(COPPER_TIER, new Item.Properties()
                    .attributes(DiggerItem.createAttributes(COPPER_TIER, -1.0F, -1.5F))) {
                @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
                @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
            });
    public static final DeferredItem<Item> COPPER_KNIFE = ITEMS.register("copper_knife",
            () -> new SwordItem(COPPER_TIER, new Item.Properties()
                    .attributes(SwordItem.createAttributes(COPPER_TIER, 2, -1.8F))) {
                @Override public boolean canPerformAction(ItemStack stack, ItemAbility ability) {
                    return ability == ItemAbilities.AXE_STRIP || super.canPerformAction(stack, ability);
                }
                @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
                @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
            });

    /** 铜剑：浇青铜就是青铜剑（docs/047）。攻击力按硬度另写。 */
    public static final DeferredItem<Item> COPPER_SWORD = ITEMS.register("copper_sword",
            () -> new SwordItem(COPPER_TIER, new Item.Properties()
                    .attributes(SwordItem.createAttributes(COPPER_TIER, 0, -2.4F))) {
                @Override public int getEnchantmentValue(ItemStack stack) { return com.trtr.arms.Upkeep.enchantability(stack); }
                @Override public boolean isValidRepairItem(ItemStack stack, ItemStack material) { return com.trtr.arms.Upkeep.repairs(stack, material); }
            });

    /**
     * 陶范浇得出的形状（docs/012 压范表）各有哪些物品：生坯范、陶范、工具头、成品。形状本身（用料、厚薄、脱不脱得了模）
     * 在 {@link com.trtr.process.CastForm}，和砂型、木模是同一份。耐久系数见 docs/017：锄、刀 0.8，其余 1.0。
     */
    public enum CastShape {
        INGOT(1.0, null),
        PICKAXE(1.0, COPPER_PICKAXE),
        AXE(1.0, COPPER_AXE),
        SHOVEL(1.0, COPPER_SHOVEL),
        HOE(0.8, COPPER_HOE),
        KNIFE(0.8, COPPER_KNIFE),
        /** 失蜡法的钟范（docs/012 青铜、020 失蜡法）：蜡模裹泥烧成，只浇一次；压范压不出来。 */
        BELL(1.0, null, 1),
        SWORD(1.0, COPPER_SWORD),
        /** 甲片：浇成微拱的薄片，冷锻够了再拼成甲（docs/047）。没有成品工具，只有这一片。 */
        PLATE(1.0, null, 8, true);

        public static final int MOLD_USES = 8;

        private final double toolFactor;
        private final Supplier<? extends Item> tool;
        private final DeferredItem<Item> rawMold;
        private final DeferredItem<Item> mold;
        private final DeferredItem<Item> head;

        CastShape(double toolFactor, Supplier<? extends Item> tool) {
            this(toolFactor, tool, 8);
        }

        CastShape(double toolFactor, Supplier<? extends Item> tool, int uses) {
            this(toolFactor, tool, uses, tool != null);
        }

        CastShape(double toolFactor, Supplier<? extends Item> tool, int uses, boolean hasHead) {
            this.toolFactor = toolFactor;
            this.tool = tool;
            String name = name().toLowerCase(java.util.Locale.ROOT);
            this.rawMold = ITEMS.registerItem("raw_" + name + "_mold", Item::new, new Item.Properties().stacksTo(16));
            this.mold = ITEMS.registerItem(name + "_mold", Item::new, new Item.Properties().durability(uses));
            this.head = !hasHead ? null
                    : ITEMS.registerItem("copper_" + name + "_head", Item::new, new Item.Properties().stacksTo(1));
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public com.trtr.process.CastForm form() {
            return com.trtr.process.CastForm.valueOf(name());
        }

        public double metalMol() {
            return form().mol();
        }

        public double toolFactor() {
            return toolFactor;
        }

        public Item rawMold() {
            return rawMold.get();
        }

        public Item mold() {
            return mold.get();
        }

        /** 型腔敞着、能直接脱模：泥上刻得出，也压得出。钟是空心的，只能失蜡。 */
        public boolean open() {
            return form().open();
        }

        /** 工具头；锭范没有。 */
        public Item head() {
            return head == null ? null : head.get();
        }

        /** 成品工具；锭范没有。 */
        public Item tool() {
            return tool == null ? null : tool.get();
        }

        public static CastShape ofMold(ItemStack stack) {
            for (CastShape shape : values()) {
                if (stack.is(shape.mold())) return shape;
            }
            return null;
        }

        public static CastShape ofRawMold(ItemStack stack) {
            for (CastShape shape : values()) {
                if (stack.is(shape.rawMold())) return shape;
            }
            return null;
        }

        public static CastShape ofHead(ItemStack stack) {
            for (CastShape shape : values()) {
                if (shape.head != null && stack.is(shape.head())) return shape;
            }
            return null;
        }

        public static CastShape ofTool(ItemStack stack) {
            for (CastShape shape : values()) {
                if (shape.tool != null && stack.is(shape.tool())) return shape;
            }
            return null;
        }

        /** 工具头或成品工具。 */
        public static CastShape ofMetalItem(ItemStack stack) {
            CastShape shape = ofHead(stack);
            return shape != null ? shape : ofTool(stack);
        }

        /** 压范用的样板：木模、石器、铜器和铸出来还没装柄的工具头都行，砖和锭压出锭范，木剑压出剑范，碗底压出甲片范。 */
        public static CastShape ofPattern(ItemStack stack) {
            if (stack.is(com.trtr.ironworks.IronworksModule.WOODEN_PATTERN.get())) {
                com.trtr.process.CastForm form = com.trtr.ironworks.PatternItem.kind(stack);
                return form.open() ? valueOf(form.name()) : null;
            }
            if (stack.is(Items.BRICK) || stack.is(Tags.Items.INGOTS)) return INGOT;
            if (stack.is(CRUDE_STONE_PICKAXE.get())) return PICKAXE;
            if (stack.is(FLINT_AXE.get())) return AXE;
            if (stack.is(FLINT_SHOVEL.get())) return SHOVEL;
            if (stack.is(FLINT_HOE.get())) return HOE;
            if (stack.is(FLINT_KNIFE.get())) return KNIFE;
            if (stack.is(Items.WOODEN_SWORD)) return SWORD;
            if (stack.is(Items.BOWL)) return PLATE;
            return ofMetalItem(stack);
        }
    }

    // —— 方块物品 ——
    public static final DeferredItem<BlockItem> LOOSE_STONE =
            ITEMS.registerSimpleBlockItem(TRTRBlocks.LOOSE_STONE);
    public static final DeferredItem<BlockItem> SOFT_ROCK = ITEMS.registerSimpleBlockItem(TRTRBlocks.SOFT_ROCK);
    public static final DeferredItem<BlockItem> DRYING_RACK = ITEMS.registerSimpleBlockItem(TRTRBlocks.DRYING_RACK);
    public static final DeferredItem<BlockItem> FIREWOOD_STACK = ITEMS.registerSimpleBlockItem(TRTRBlocks.FIREWOOD_STACK);
    public static final DeferredItem<BlockItem> CHARCOAL_HEAP = ITEMS.registerSimpleBlockItem(TRTRBlocks.CHARCOAL_HEAP);
    public static final DeferredItem<BlockItem> KILN = ITEMS.registerSimpleBlockItem(TRTRBlocks.KILN);
    public static final DeferredItem<BlockItem> CRUCIBLE_FURNACE = ITEMS.registerSimpleBlockItem(TRTRBlocks.CRUCIBLE_FURNACE);
    public static final DeferredItem<BlockItem> BELLOWS = ITEMS.registerSimpleBlockItem(TRTRBlocks.BELLOWS);
    /** 风箱踏板：对着放好的皮风箱右键装上，人站上去踩。 */
    public static final DeferredItem<Item> BELLOWS_TREADLE = ITEMS.registerItem("bellows_treadle", Item::new);
    public static final DeferredItem<BlockItem> MALACHITE_ORE = ITEMS.registerSimpleBlockItem(TRTRBlocks.MALACHITE_ORE);
    public static final DeferredItem<BlockItem> MALACHITE_FLOAT = ITEMS.registerSimpleBlockItem(TRTRBlocks.MALACHITE_FLOAT);

    /** 刮刀类：燧石、铜，以及锻造模块的铁刀（淬成钢的也是同一件物品）。刮皮、给原木去皮得木棍。 */
    public static boolean isKnife(ItemStack stack) {
        return stack.is(FLINT_KNIFE.get()) || stack.is(COPPER_KNIFE.get())
                || com.trtr.forge.ToolKind.ofTool(stack) == com.trtr.forge.ToolKind.KNIFE;
    }

    public static boolean isCopperTool(ItemStack stack) {
        return stack.getItem() instanceof TieredItem tiered && tiered.getTier() == COPPER_TIER;
    }

    /** 强制加载 CastShape，使其物品在注册事件前登记。 */
    static void bootstrap() {
        CastShape.values();
    }

    private static DeferredItem<Item> register(String name) {
        return ITEMS.registerItem(name, Item::new);
    }

    private TRTRItems() {}
}
