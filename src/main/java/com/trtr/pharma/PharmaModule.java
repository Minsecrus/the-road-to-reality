package com.trtr.pharma;

import java.util.Set;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.PharmaReactions;
import com.trtr.chem.PharmaSubstances;
import com.trtr.component.Compositions;
import com.trtr.environment.Pollution;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.module.Module;
import com.trtr.synthesis.TubeFurnaceBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 药一章（docs/050，展馆 LIFE）：木醋液里的醋酸、乙酸酐、阿司匹林（1897）、
 * 染料厂那条链上的磺胺（1935）、发酵罐里的青霉素（1928 发现，1942 量产），
 * 以及医馆拿它们真的把人治好。化学在 chem.PharmaSubstances / PharmaReactions，数值在 process.MedicineRules。
 */
@Module
public final class PharmaModule {
    // ---- 物品
    /** 乙酰苯胺：护住氨基的中间体（1886 年当"退热冰"卖过，这里只当中间体）。 */
    public static final DeferredItem<Item> ACETANILIDE = item("acetanilide");
    /** 阿司匹林：退热镇痛，压不住病根。 */
    public static final DeferredItem<Item> ASPIRIN = drug("aspirin");
    /** 磺胺粉：撒在伤口上，不让它烂下去。 */
    public static final DeferredItem<Item> SULFANILAMIDE = drug("sulfanilamide");
    /** 青霉素：一小瓶钠盐，救命的那一支。 */
    public static final DeferredItem<Item> PENICILLIN = drug("penicillin");
    /** 霉种：一碟青霉，接种用。 */
    public static final DeferredItem<Item> MOULD_CULTURE = item("mould_culture");

    // ---- 方块
    /** 发酵罐：灭菌、放凉、接种、通气长菌，全程要冷。 */
    public static final DeferredBlock<FermenterBlock> FERMENTER = block("fermenter",
            () -> new FermenterBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL)
                    .strength(3.0F).sound(SoundType.METAL).noOcclusion()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FermenterBlockEntity>> FERMENTER_ENTITY =
            TRTRBlockEntities.TYPES.register("fermenter", () -> BlockEntityType.Builder
                    .of(FermenterBlockEntity::new, FERMENTER.get()).build(null));

    /** 发酵罐认的淀粉料：现在是面粉。别的模块往这个标签里加自己的料就能用。 */
    public static final TagKey<Item> FEED = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(TRTR.MODID, "fermenter_feed"));

    /** 一件物品折的物质的量（刮沉淀、分药包的份量）。 */
    public static final double ACETANILIDE_MOL = 0.1;
    public static final double ASPIRIN_MOL = 0.1;
    /** 一盒磺胺粉约 8.6 g：当年一天吃两到四克。 */
    public static final double SULFANILAMIDE_MOL = 0.05;
    /** 一支青霉素约 0.67 g，百万单位上下，正是当年一瓶的量。 */
    public static final double PENICILLIN_MOL = 0.002;

    private static final Set<String> HINTS = Set.of("acetanilide", "aspirin", "sulfanilamide", "penicillin",
            "mould_culture", "fermenter");

    private static DeferredItem<Item> item(String name) {
        return TRTRItems.ITEMS.registerItem(name, Item::new);
    }

    private static DeferredItem<Item> drug(String name) {
        return TRTRItems.ITEMS.registerItem(name, properties -> new DrugItem(properties, DrugItem.Kind.of(name)),
                new Item.Properties().stacksTo(16));
    }

    private static <B extends Block> DeferredBlock<B> block(String name, java.util.function.Supplier<B> supplier) {
        DeferredBlock<B> block = TRTRBlocks.BLOCKS.register(name, supplier);
        TRTRItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    private static void tooltip(ItemTooltipEvent event) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
        if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
            event.getToolTip().add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
        }
    }

    private static Mixture defaultComposition(ItemStack stack) {
        if (stack.is(ACETANILIDE.get())) return Mixture.of(Heat.AMBIENT_K, PharmaSubstances.ACETANILIDE, ACETANILIDE_MOL);
        if (stack.is(ASPIRIN.get())) return Mixture.of(Heat.AMBIENT_K, PharmaSubstances.ASPIRIN, ASPIRIN_MOL);
        if (stack.is(SULFANILAMIDE.get())) return Mixture.of(Heat.AMBIENT_K, PharmaSubstances.SULFANILAMIDE, SULFANILAMIDE_MOL);
        if (stack.is(PENICILLIN.get())) return Mixture.of(Heat.AMBIENT_K, PharmaSubstances.PENICILLIN, PENICILLIN_MOL);
        return null;
    }

    public static void init(IEventBus modBus) {
        PharmaSubstances.bootstrap();
        PharmaReactions.bootstrap();
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, PharmaModule::tooltip);

        PharmaReactions.aqueous().forEach(FluidReactions::append);
        PharmaReactions.tubeFurnace().forEach(TubeFurnaceBlockEntity::registerGasReaction);
        // 反应目录（笔记本、JEI/EMI）：发酵罐自己推进的两条不在上面两张表里，这里一并登记。
        com.trtr.knowledge.Notebook.registerReactions(PharmaReactions.all());

        // 结晶出来的药，刮出来就是有名字的一包。
        VesselBlockEntity.registerSolidForm(PharmaSubstances.ACETANILIDE, ACETANILIDE, ACETANILIDE_MOL);
        VesselBlockEntity.registerSolidForm(PharmaSubstances.ASPIRIN, ASPIRIN, ASPIRIN_MOL);
        VesselBlockEntity.registerSolidForm(PharmaSubstances.SULFANILAMIDE, SULFANILAMIDE, SULFANILAMIDE_MOL);
        VesselBlockEntity.registerSolidForm(PharmaSubstances.PENICILLIN, PENICILLIN, PENICILLIN_MOL);
        Compositions.registerDefault(PharmaModule::defaultComposition);

        // 药的保存期（docs/050、docs/020）：青霉素常温下容易水解失效（30 天，进冷库十倍），阿司匹林较稳（120 天），磺胺粉最耐放（200 天）。
        com.trtr.life.Perishables.register(PENICILLIN, com.trtr.process.Freshness.Kind.DRIED);
        com.trtr.life.Perishables.register(ASPIRIN, com.trtr.process.Freshness.Kind.SALTED);
        com.trtr.life.Perishables.register(SULFANILAMIDE, com.trtr.process.Freshness.Kind.POTTED);

        // 医馆：有药就真的治（process.MedicineRules）。
        com.trtr.settler.SettlerEntity.registerNightCare(Clinic::treat);

        // 后果：醋酸和发酵后的废液都让水发臭（酸、耗氧）。
        Pollution.registerWaterFouler(PharmaSubstances.ACETIC_ACID, 2);
        Pollution.registerWaterFouler(PharmaSubstances.STARCH, 2);
        Pollution.registerWaterFouler(PharmaSubstances.ACETANILIDE, 3);
        Pollution.registerWaterFouler(PharmaSubstances.ACETSULFANILYL_CHLORIDE, 3);
    }

    private PharmaModule() {}
}
