package com.trtr.radiation;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.bronze.JarItem;
import com.trtr.chem.ElectricSubstances;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.Heat;
import com.trtr.chem.LeadSilverSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Solubility;
import com.trtr.chem.Substance;
import com.trtr.chem.SynthesisReactions;
import com.trtr.chem.Uranium;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.electric.DryCells;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.life.Protection;
import com.trtr.module.Module;
import com.trtr.process.ProtectionRules.Hazard;
import com.trtr.process.RadiationRules;
import com.trtr.process.SodaRules;
import com.trtr.vacuum.XRayRules;
import com.trtr.vacuum.XRays;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** 放射性（docs/045）：铀矿和它的湿法、镭、剂量与沾染、仪器、镭的用处。规则在 process.RadiationRules、chem.Uranium。 */
@Module
public final class RadiationModule {
    /** 放射性伤不伤人。关掉以后剂量不累积，仪器照样能用。 */
    public static final GameRules.Key<GameRules.BooleanValue> RULE_RADIATION =
            GameRules.register("trtrRadiation", GameRules.Category.PLAYER, GameRules.BooleanValue.create(true));

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, TRTR.MODID);
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Exposure.State>> EXPOSURE = ATTACHMENTS.register("radiation_exposure",
            () -> AttachmentType.builder(() -> Exposure.State.NONE).serialize(Exposure.State.CODEC).build());
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<Contamination.Data>> CONTAMINATION = ATTACHMENTS.register("radiation_contamination",
            () -> AttachmentType.builder(Contamination.Data::new).serialize(Contamination.SERIALIZER).build());

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<PhotographicPlateItem.Laid>> LAID =
            TRTRComponents.COMPONENTS.registerComponentType("plate_laid", builder -> builder.persistent(PhotographicPlateItem.Laid.CODEC)
                    .networkSynchronized(ByteBufCodecs.fromCodec(PhotographicPlateItem.Laid.CODEC)));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> FOG =
            TRTRComponents.COMPONENTS.registerComponentType("plate_fog", builder -> builder.persistent(Codec.INT).networkSynchronized(ByteBufCodecs.VAR_INT));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<FilmBadgeItem.Worn>> WORN =
            TRTRComponents.COMPONENTS.registerComponentType("film_badge", builder -> builder.persistent(FilmBadgeItem.Worn.CODEC)
                    .networkSynchronized(ByteBufCodecs.fromCodec(FilmBadgeItem.Worn.CODEC)));

    /** 一份黄饼，mol；成分另记，锰有多少看得见。 */
    public static final double YELLOWCAKE_MOL = 1;
    /** 一份含镭氯化钡，mol；一份镭盐，mg；一支镭管，mg。 */
    public static final double BARIUM_CHLORIDE_MOL = 0.1;
    public static final double RADIUM_SALT_MG = 0.3;
    public static final double RADIUM_TUBE_MG = 1;

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<PortioningRecipe>> PORTIONING = com.trtr.TRTRRecipes.SERIALIZERS.register(
            "portioning", () -> new SimpleCraftingRecipeSerializer<>(PortioningRecipe::new));

    public static final DeferredItem<Item> YELLOWCAKE = item("yellowcake");
    /** 一份硫化锌、硝酸银各多少 mol。 */
    public static final double PHOSPHOR_MOL = 0.2;
    public static final double SILVER_NITRATE_MOL = 0.1;
    public static final DeferredItem<Item> ZINC_SULFIDE = item("zinc_sulfide");
    public static final DeferredItem<Item> SILVER_NITRATE = item("silver_nitrate");
    public static final DeferredItem<Item> RADIUM_BARIUM_CHLORIDE = item("radium_barium_chloride");
    public static final DeferredItem<Item> RADIUM_CONCENTRATE = item("radium_concentrate");
    public static final DeferredItem<Item> RADIUM_SALT = item("radium_salt");
    public static final DeferredItem<Item> LUMINOUS_PAINT = item("luminous_paint");
    public static final DeferredItem<Item> GEIGER_TUBE = item("geiger_tube");
    public static final DeferredItem<PhotographicPlateItem> PHOTOGRAPHIC_PLATE = TRTRItems.ITEMS.registerItem("photographic_plate",
            PhotographicPlateItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredItem<PhotographicPlateItem.Developed> DEVELOPED_PLATE = TRTRItems.ITEMS.registerItem("developed_plate",
            PhotographicPlateItem.Developed::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<ScintillationScreenItem> SCINTILLATION_SCREEN = TRTRItems.ITEMS.registerItem("scintillation_screen",
            ScintillationScreenItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<GeigerCounterItem> GEIGER_COUNTER = TRTRItems.ITEMS.registerItem("geiger_counter", GeigerCounterItem::new,
            new Item.Properties().durability(DryCells.STEPS).component(DataComponents.DAMAGE, DryCells.STEPS).setNoRepair());
    public static final DeferredItem<FilmBadgeItem> FILM_BADGE = TRTRItems.ITEMS.registerItem("film_badge", FilmBadgeItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<SealedSourceItem> RADIUM_TUBE = TRTRItems.ITEMS.registerItem("radium_tube", SealedSourceItem::new,
            new Item.Properties().stacksTo(16));

    public static final DeferredBlock<ElectroscopeBlock> ELECTROSCOPE = block("electroscope", () -> new ElectroscopeBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.GOLD).strength(0.5F).sound(SoundType.GLASS).noOcclusion()));
    public static final DeferredBlock<MonitorBlock> MONITOR = block("radiation_monitor", () -> new MonitorBlock(metal()));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MonitorBlockEntity>> MONITOR_ENTITY = TRTRBlockEntities.TYPES.register(
            "radiation_monitor", () -> BlockEntityType.Builder.of(MonitorBlockEntity::new, MONITOR.get()).build(null));
    public static final DeferredBlock<GammaGaugeBlock> GAMMA_GAUGE = block("gamma_gauge", () -> new GammaGaugeBlock(metal()));
    /** 夜光牌：涂了镭漆的铁牌，自己亮，不烧空气、不怕瓦斯。亮度为玩而定：真的只够看清表盘。 */
    public static final DeferredBlock<LuminousPlateBlock> LUMINOUS_PLATE = block("luminous_plate", () -> new LuminousPlateBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_GREEN).strength(0.5F).sound(SoundType.METAL).noOcclusion()
                    .noCollission().lightLevel(state -> 5)));
    /** 铅砖：11.3 g/cm³，一格就把什么都挡住了。 */
    public static final DeferredBlock<Block> LEAD_BRICKS = block("lead_bricks", () -> new Block(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(3, 8).sound(SoundType.METAL)));

    private static BlockBehaviour.Properties metal() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(2.0F, 6.0F).sound(SoundType.METAL).noOcclusion();
    }

    private static DeferredItem<Item> item(String name) {
        return TRTRItems.ITEMS.registerItem(name, Item::new);
    }

    private static <B extends Block> DeferredBlock<B> block(String name, Supplier<B> supplier) {
        DeferredBlock<B> block = TRTRBlocks.BLOCKS.register(name, supplier);
        TRTRItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    public static void init(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        chemistry();
        // The X-ray tube reckons its own beam in grays a second at a metre and in the seconds of the player's clock, sped up by its own factor;
        // here it becomes a source that lasts until the next second. For X rays a gray is a sievert.
        XRays.registerBeamListener((level, beam) -> RadiationField.beam(level, beam.source(), beam.direction(),
                beam.grayPerSecond() * beam.seconds() * 1000 * XRayRules.WORLD_CLOCK / RadiationRules.HOURS_PER_SECOND));
        modBus.addListener(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent.class, event -> event.enqueueWork(RadiationModule::sources));
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, event -> {
            if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) return;
            GeigerCounterItem.tick(player);
            if (player.tickCount % 20 == 0) Exposure.second(player.serverLevel(), player);
        });
        NeoForge.EVENT_BUS.addListener(BlockEvent.BreakEvent.class, event -> {
            if (event.getLevel() instanceof net.minecraft.server.level.ServerLevel level) {
                if (event.getState().is(RadiationField.URANIUM_ORES)) Exposure.soil(event.getPlayer(), ORE_DUST);
                double fallen = Contamination.at(level, event.getPos());
                if (fallen > 0) {
                    Contamination.add(level, event.getPos(), -fallen);
                    Exposure.soil(event.getPlayer(), fallen * RadiationRules.PICK_UP);
                }
            }
        });
        NeoForge.EVENT_BUS.addListener(PlayerEvent.ItemCraftedEvent.class, event -> painting(event.getEntity(), event.getCrafting()));
        JarItem.registerPourListener((level, pos, milliBuckets) -> Contamination.pour(level, pos));
    }

    /** 挖一块铀矿，尘土里带着这么多，MBq（为玩而定：挖一百块不戴口罩，得洗个澡）。 */
    private static final double ORE_DUST = 0.001;
    /** 描夜光时把笔尖在唇间捻一下，咽下去的那一点，mSv：表盘女工就是这样得的骨病。 */
    private static final double LIP_POINTING = 30;

    private static void painting(net.minecraft.world.entity.player.Player player, ItemStack made) {
        if (!made.is(LUMINOUS_PAINT.get()) && !made.is(LUMINOUS_PLATE.asItem())) return;
        double guarded = Math.max(Protection.reduces(player, Hazard.DUST) * 2, 0);
        if (guarded >= 1) return;
        Exposure.dose(player, LIP_POINTING * (1 - guarded), false);
        if (player instanceof ServerPlayer server) server.displayClientMessage(Component.translatable("message.trtr.luminous.lips"), true);
    }

    private static void chemistry() {
        // Solubilities, g per 100 g of water at 20 and 100 °C: CRC Handbook (uranyl sulfate and ammonia salts as anhydrous).
        Solubility.register(Uranium.URANYL_SULFATE, 152, 230);
        Solubility.register(Uranium.MANGANESE_SULFATE, 63, 35);
        Solubility.register(Uranium.RADIUM_BARIUM_CHLORIDE, 36, 59);
        if (!Solubility.isSoluble(com.trtr.chem.TRTRSubstances.byId("potassium_sulfate"))) {
            Solubility.register(com.trtr.chem.TRTRSubstances.byId("potassium_sulfate"), 11, 24);
        }
        Uranium.AQUEOUS.forEach(FluidReactions::append);
        SodaRules.kilnRegistry().register(Uranium.DIURANATE_CALCINATION);
        SodaRules.kilnRegistry().register(Uranium.PEROXIDE_CALCINATION);
        SynthesisReactions.HYDROGEN_REDUCTION.register(Uranium.TRIOXIDE_REDUCTION);
        SynthesisReactions.THERMITE.register(Uranium.METAL_REDUCTION);
        Mixture cake = Mixture.of(Heat.AMBIENT_K, Uranium.AMMONIUM_DIURANATE, YELLOWCAKE_MOL);
        VesselBlockEntity.registerMixedForm(RadiationModule::isYellowcake, YELLOWCAKE, YELLOWCAKE_MOL, cake);
        VesselBlockEntity.registerSolidForm(Uranium.RADIUM_BARIUM_CHLORIDE, RADIUM_BARIUM_CHLORIDE, BARIUM_CHLORIDE_MOL);
        Compositions.registerDefault(stack -> stack.is(YELLOWCAKE.get()) ? cake : stack.is(RADIUM_BARIUM_CHLORIDE.get())
                ? Mixture.of(Heat.AMBIENT_K, Uranium.RADIUM_BARIUM_CHLORIDE, BARIUM_CHLORIDE_MOL) : null);
        portion(LeadSilverSubstances.SPHALERITE, PHOSPHOR_MOL, ZINC_SULFIDE);
        portion(ElectricSubstances.SILVER_NITRATE, SILVER_NITRATE_MOL, SILVER_NITRATE);
        KilnRecipes.register(new KilnRecipes.Rule() {
            @Override
            public boolean accepts(ItemStack stack) {
                return stack.is(YELLOWCAKE.get());
            }

            @Override
            public ItemStack result(ItemStack stack, double temperatureK) {
                if (temperatureK < Uranium.CALCINATION_K) return null;
                ItemStack oxide = FluidItems.crystals(SodaRules.kilnFire(Compositions.of(stack), temperatureK));
                oxide.setCount(stack.getCount());
                return oxide;
            }
        });
        Radiography.init();
        com.trtr.knowledge.Notebook.registerReactions(Uranium.all());
    }

    /** 九成以上是这种物质的一堆料，分成一份一份的；从此成分是定的，不再另记。 */
    private static void portion(Substance substance, double mol, DeferredItem<Item> item) {
        PortioningRecipe.register(heap -> heap.amountOf(substance) >= 0.9 * heap.totalMoles() ? heap.amountOf(substance) : 0, mol, one -> new ItemStack(item.get()));
        Compositions.registerDefault(stack -> stack.is(item.get()) ? Mixture.of(Heat.AMBIENT_K, substance, mol) : null);
    }

    private static boolean isYellowcake(Mixture solids) {
        double cake = solids.amountOf(Uranium.AMMONIUM_DIURANATE) + solids.amountOf(Uranium.URANIUM_PEROXIDE);
        return cake > 0.3 * solids.totalMoles()
                && solids.totalMoles() - cake - solids.amountOf(Uranium.MANGANESE_HYDROXIDE) < 0.02 * solids.totalMoles();
    }

    private static void sources() {
        double perMg = RadiationRules.RADIUM_PER_MG;
        Radioactivity.register(RADIUM_CONCENTRATE.get(), stack -> 4 * RADIUM_SALT_MG * perMg);
        Radioactivity.register(RADIUM_SALT.get(), stack -> RADIUM_SALT_MG * perMg);
        Radioactivity.register(RADIUM_TUBE.get(), stack -> RADIUM_TUBE_MG * perMg);
        Radioactivity.register(LUMINOUS_PAINT.get(), stack -> RADIUM_SALT_MG / 8 * perMg);
        Radioactivity.register(LUMINOUS_PLATE.asItem(), stack -> RADIUM_SALT_MG / 32 * perMg);
        Radioactivity.register(GAMMA_GAUGE.asItem(), stack -> RADIUM_TUBE_MG * 0.05 * perMg);
    }

    /** 剂量率写成人看的单位。 */
    public static Component rate(double milliSievertsPerHour) {
        if (Double.isInfinite(milliSievertsPerHour)) return Component.translatable("unit.trtr.off_scale");
        return milliSievertsPerHour < 0.1 ? Component.translatable("unit.trtr.microsievert_per_hour", figure(milliSievertsPerHour * 1000))
                : Component.translatable("unit.trtr.millisievert_per_hour", figure(milliSievertsPerHour));
    }

    public static Component dose(double milliSieverts) {
        return milliSieverts < 0.1 ? Component.translatable("unit.trtr.microsievert", figure(milliSieverts * 1000))
                : Component.translatable("unit.trtr.millisievert", figure(milliSieverts));
    }

    private static String figure(double value) {
        return String.format(Locale.ROOT, value < 10 ? "%.1f" : "%.0f", value);
    }

    /** 进展览、进图鉴时列得全。 */
    public static List<Supplier<? extends Item>> instruments() {
        return List.of(PHOTOGRAPHIC_PLATE, SCINTILLATION_SCREEN, GEIGER_COUNTER, FILM_BADGE);
    }

    private RadiationModule() {}
}
