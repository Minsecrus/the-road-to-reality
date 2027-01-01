package com.trtr.polymer;

import java.util.function.Supplier;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.chem.FluidReactions;
import com.trtr.chem.Heat;
import com.trtr.chem.IronworksChemistry;
import com.trtr.chem.Mixture;
import com.trtr.chem.PolymerReactions;
import com.trtr.chem.PolymerSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.electric.ConductorBlock;
import com.trtr.electric.ConductorBlockEntity;
import com.trtr.electric.ElectricBlock;
import com.trtr.engine.Tyres;
import com.trtr.fluid.ItemPort;
import com.trtr.fluid.PipeBlock;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.life.LifeBlocks;
import com.trtr.life.LifeEvents;
import com.trtr.life.LifeItems;
import com.trtr.module.Module;
import com.trtr.petroleum.PetroleumBlocks.DeviceBlock;
import com.trtr.power.MachineBlock;
import com.trtr.power.PowerRecipes;
import com.trtr.process.MaterialCompatibility.Material;
import com.trtr.process.PolymerRules;
import com.trtr.process.ProtectionRules.Gear;
import com.trtr.synthesis.TubeFurnaceBlockEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemNameBlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 橡胶与塑料（docs/046，PETROLEUM 展厅）：丛林割胶和橡胶蒲公英，酸凝、压延、硫化（1839），
 * 炭黑补强；丁钠橡胶、高压聚乙烯（1933）、电石法 PVC、聚四氟乙烯（1938）；
 * 挤出机、压延机做出绝缘电缆、轮胎、管罐衬里、胶带胶管、薄膜和雨具。数值在 process.PolymerRules。
 */
@Module
public final class PolymerModule {
    // —— 组件：电缆皮是哪种聚合物 ——
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> INSULATION =
            TRTRComponents.COMPONENTS.registerComponentType("insulation", builder -> builder
                    .persistent(com.mojang.serialization.Codec.STRING)
                    .networkSynchronized(net.minecraft.network.codec.ByteBufCodecs.STRING_UTF8));

    // —— 方块 ——
    public static final DeferredBlock<PolymerBlocks.TappedJungleLogBlock> TAPPED_JUNGLE_LOG = blockOnly("tapped_jungle_log",
            () -> new PolymerBlocks.TappedJungleLogBlock(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD)
                    .strength(2.0F).sound(SoundType.WOOD)));
    public static final DeferredBlock<PolymerBlocks.KokSaghyzCropBlock> KOK_SAGHYZ_CROP = blockOnly("kok_saghyz",
            () -> new PolymerBlocks.KokSaghyzCropBlock(BlockBehaviour.Properties.of().mapColor(MapColor.PLANT)
                    .noCollission().randomTicks().instabreak().sound(SoundType.CROP).pushReaction(PushReaction.DESTROY),
                    () -> PolymerModule.KOK_SAGHYZ_SEEDS.get()));

    public static final DeferredBlock<DeviceBlock> VULCANISING_PAN = block("vulcanising_pan",
            () -> new DeviceBlock(iron(), PolymerBlocks.or(Block.box(1, 0, 1, 15, 10, 15), Block.box(3, 10, 3, 13, 12, 13)),
                    PolymerEntities.VulcanisingPanBlockEntity::new));
    public static final DeferredBlock<DeviceBlock> AUTOCLAVE = block("autoclave",
            () -> new DeviceBlock(iron(), PolymerBlocks.or(Block.box(3, 0, 3, 13, 13, 13), Block.box(5, 13, 5, 11, 16, 11)),
                    PolymerEntities.AutoclaveBlockEntity::new));
    public static final DeferredBlock<DeviceBlock> SOOT_CHANNEL = block("soot_channel",
            () -> new DeviceBlock(iron(), PolymerBlocks.or(Block.box(0, 4, 2, 16, 10, 14), Block.box(2, 0, 4, 14, 4, 12)),
                    PolymerEntities.SootChannelBlockEntity::new));

    public static final DeferredBlock<MachineBlock> EXTRUDER = block("extruder",
            () -> new MachineBlock(iron(), PolymerBlocks.or(Block.box(1, 0, 2, 15, 10, 14), Block.box(5, 10, 5, 11, 14, 11)),
                    ExtruderBlockEntity::new));
    public static final DeferredBlock<MachineBlock> CALENDER = block("calender",
            () -> new MachineBlock(iron(), Block.box(1, 0, 3, 15, 14, 13), CalenderBlockEntity::new));

    /** 绝缘电缆：电气模块的导线类，皮是挤出来的。 */
    public static final DeferredBlock<ElectricBlock> INSULATED_CABLE = block("insulated_cable",
            () -> new ConductorBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(0.4F)
                    .sound(SoundType.WOOL).noOcclusion(), ConductorBlockEntity.Kind.WIRE,
                    Block.box(5, 5, 5, 11, 11, 11), InsulatedCableBlockEntity::new));

    /** 大棚膜：透光、不透雨，比玻璃便宜得多。 */
    public static final DeferredBlock<Block> FILM_SHEET = block("film_sheet",
            () -> new net.minecraft.world.level.block.HalfTransparentBlock(BlockBehaviour.Properties.of()
                    .mapColor(MapColor.NONE).strength(0.2F).sound(SoundType.HONEY_BLOCK).noOcclusion().isSuffocating(
                            (state, level, pos) -> false).isViewBlocking((state, level, pos) -> false)));

    /** PVC 管：酸、碱、盐水的管线（docs/017 耐蚀表的聚合物行）。 */
    public static final DeferredBlock<PipeBlock> PVC_PIPE = block("pvc_pipe",
            () -> new PipeBlock(BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).strength(0.8F)
                    .sound(SoundType.BAMBOO_WOOD).noOcclusion(), 100, Material.PVC, false));
    /** 低压聚乙烯压力管：承十个大气压（PN10），PVC 管承不住的水头走它。 */
    public static final DeferredBlock<PipeBlock> HDPE_PIPE = block("hdpe_pipe",
            () -> new PipeBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(1.0F)
                    .sound(SoundType.BAMBOO_WOOD).noOcclusion(), 100, Material.HDPE, false));

    // —— 物品：天然橡胶一路 ——
    public static final DeferredItem<Item> KOK_SAGHYZ_SEEDS = I("kok_saghyz_seeds",
            () -> new ItemNameBlockItem(KOK_SAGHYZ_CROP.get(), new Item.Properties()));
    public static final DeferredItem<Item> RUBBER_ROOT = item("rubber_root");
    public static final DeferredItem<Item> CRUSHED_RUBBER_ROOT = item("crushed_rubber_root");
    public static final DeferredItem<Item> RUBBER_COAGULUM = item("rubber_coagulum");
    public static final DeferredItem<Item> RUBBER_SHEET = item("rubber_sheet");
    public static final DeferredItem<Item> VULCANISED_RUBBER = item("vulcanised_rubber");
    public static final DeferredItem<Item> REINFORCED_RUBBER = item("reinforced_rubber");
    public static final DeferredItem<Item> EBONITE = item("ebonite");
    public static final DeferredItem<Item> CARBON_BLACK = item("carbon_black");
    public static final DeferredItem<Item> RUBBERISED_FABRIC = item("rubberised_fabric");

    // —— 物品：橡胶制品 ——
    public static final DeferredItem<Item> RUBBER_HOSE = item("rubber_hose");
    public static final DeferredItem<Item> GASKET = item("gasket");
    public static final DeferredItem<Item> RUBBER_BELT = item("rubber_belt");
    public static final DeferredItem<Item> SOLID_TYRE = item("solid_tyre");
    /** 生胎：帘布缠好、胎面贴好还没硫化的胎坯，进热压模定型硫化。 */
    public static final DeferredItem<Item> GREEN_TYRE = item("green_tyre");
    public static final DeferredItem<Item> PNEUMATIC_TYRE = item("pneumatic_tyre");
    public static final DeferredItem<LifeItems.GearItem> RUBBER_GLOVES = I("rubber_gloves",
            () -> new LifeItems.GearItem(new Item.Properties().durability(80), EquipmentSlot.CHEST, Gear.RUBBER_GLOVES));
    public static final DeferredItem<LifeItems.GearItem> RUBBER_BOOTS = I("rubber_boots",
            () -> new LifeItems.GearItem(new Item.Properties().durability(120), EquipmentSlot.FEET, Gear.BOOTS));
    public static final DeferredItem<LifeItems.GearItem> RUBBER_APRON = I("rubber_apron",
            () -> new LifeItems.GearItem(new Item.Properties().durability(120), EquipmentSlot.LEGS, Gear.WAXED_APRON));

    // —— 物品：合成橡胶与三种胎 ——
    /** 丁苯胶（GR-S）：带水的釜里丁二烯和苯乙烯共聚出的碎胶。 */
    public static final DeferredItem<Item> SBR_RUBBER = item("sbr_rubber");
    /** 丁苯胎面料：配足炭黑才像样——不配炭黑的丁苯胶比天然的还不如。 */
    public static final DeferredItem<Item> SBR_TREAD = item("sbr_tread");
    /** 丁钠胎面料：凑合着用的战备胶。 */
    public static final DeferredItem<Item> BUNA_TREAD = item("buna_tread");
    public static final DeferredItem<Item> SBR_GREEN_TYRE = item("sbr_green_tyre");
    public static final DeferredItem<Item> SBR_TYRE = item("sbr_tyre");
    public static final DeferredItem<Item> BUNA_TYRE = item("buna_tyre");

    // —— 物品：塑料 ——
    // —— 物品：两种纤维（docs/046 纤维一节）——
    /** 己二酸：硝酸氧化环己醇，凉了从缸底刮出。 */
    public static final DeferredItem<Item> ADIPIC_ACID = item("adipic_acid");
    /** 尼龙 66 切片：干釜里熔融缩聚出的料，一件 0.5 mol 链节。 */
    public static final DeferredItem<Item> NYLON_CHIPS = item("nylon_chips");
    /** 没拉伸的尼龙丝：熔纺刚出孔板的样子，软而无力——冷拉过才结实。 */
    public static final DeferredItem<Item> NYLON_FILAMENT = item("nylon_filament");
    /** 冷拉过的尼龙纱：分子链顺着丝排齐，这一步才是尼龙结实的来历。 */
    public static final DeferredItem<Item> NYLON_YARN = item("nylon_yarn");
    public static final DeferredItem<Item> NYLON_CLOTH = item("nylon_cloth");
    public static final DeferredItem<Item> NYLON_ROPE = item("nylon_rope");
    public static final DeferredItem<Item> NYLON_BELT = item("nylon_belt");
    public static final DeferredItem<net.minecraft.world.item.FishingRodItem> NYLON_FISHING_ROD = I("nylon_fishing_rod",
            () -> new net.minecraft.world.item.FishingRodItem(new Item.Properties().durability(256)));
    /** 尼龙帘布的充气胎（1947 起的载重胎）：帘线不霉不沤，满载跑不热。 */
    public static final DeferredItem<Item> NYLON_GREEN_TYRE = item("nylon_green_tyre");
    public static final DeferredItem<Item> NYLON_TYRE = item("nylon_tyre");
    public static final DeferredItem<Item> TEREPHTHALIC_ACID = item("terephthalic_acid");
    public static final DeferredItem<Item> PHENYLENEDIAMINE = item("phenylenediamine");
    /** PPTA 树脂：冷缸里缩聚沉出的黄粉。不熔，只认浓硫酸。 */
    public static final DeferredItem<Item> PPTA_RESIN = item("ppta_resin");
    public static final DeferredItem<Item> ARAMID_YARN = item("aramid_yarn");
    public static final DeferredItem<Item> ARAMID_CLOTH = item("aramid_cloth");

    public static final DeferredItem<Item> POLYETHYLENE = item("polyethylene");
    /** 低压（高密度）聚乙烯：Phillips 1951——同一种链节，链直料硬。 */
    public static final DeferredItem<Item> HDPE = item("hdpe");
    public static final DeferredItem<Item> PVC_RESIN = item("pvc_resin");
    public static final DeferredItem<Item> PTFE_RESIN = item("ptfe_resin");
    public static final DeferredItem<Item> BUNA_RUBBER = item("buna_rubber");
    public static final DeferredItem<Item> FILM = item("film");
    public static final DeferredItem<Item> COIL_FORMER = item("coil_former");
    public static final DeferredItem<Item> PTFE_SHEET = item("ptfe_sheet");

    // —— 方块实体 ——
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PolymerEntities.VulcanisingPanBlockEntity>> VULCANISING_PAN_ENTITY =
            entity("vulcanising_pan", PolymerEntities.VulcanisingPanBlockEntity::new, VULCANISING_PAN);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PolymerEntities.AutoclaveBlockEntity>> AUTOCLAVE_ENTITY =
            entity("autoclave", PolymerEntities.AutoclaveBlockEntity::new, AUTOCLAVE);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PolymerEntities.SootChannelBlockEntity>> SOOT_CHANNEL_ENTITY =
            entity("soot_channel", PolymerEntities.SootChannelBlockEntity::new, SOOT_CHANNEL);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ExtruderBlockEntity>> EXTRUDER_ENTITY =
            entity("extruder", ExtruderBlockEntity::new, EXTRUDER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<CalenderBlockEntity>> CALENDER_ENTITY =
            entity("calender", CalenderBlockEntity::new, CALENDER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<InsulatedCableBlockEntity>> INSULATED_CABLE_ENTITY =
            entity("insulated_cable", InsulatedCableBlockEntity::new, INSULATED_CABLE);

    /** 硫化胶的标准配比（成分组件缺省值）：一件 2 mol 链节，硫按 3% 质量，胎面料另加 20% 炭黑。 */
    public static final double CURED_SULFUR_MOL = 0.13;
    public static final double TREAD_BLACK_MOL = 2.3;
    /** 埃博纳（硬橡胶）：硫到 30% 质量。 */
    public static final double EBONITE_SULFUR_MOL = 1.3;
    /** 丁苯件的缺省配比：半个 C32H44 链段（214 g），硫 3%、炭黑 20% 质量折 mol。 */
    public static final double SBR_ITEM_MOL = 0.5;
    public static final double SBR_SULFUR_MOL = 0.20;
    public static final double SBR_BLACK_MOL = 3.6;
    /** 丁钠件的缺省配比：2 mol 链节（108 g），同样的质量分数。 */
    public static final double BUNA_SULFUR_MOL = 0.10;
    public static final double BUNA_BLACK_MOL = 1.8;

    private static final java.util.Set<String> HINTS = java.util.Set.of("kok_saghyz_seeds", "rubber_root",
            "rubber_coagulum", "rubber_sheet", "vulcanised_rubber", "reinforced_rubber", "ebonite", "carbon_black",
            "rubberised_fabric", "rubber_hose", "gasket", "rubber_belt", "solid_tyre", "pneumatic_tyre",
            "rubber_gloves", "rubber_boots", "rubber_apron", "green_tyre", "polyethylene", "pvc_resin", "ptfe_resin", "buna_rubber",
            "film", "coil_former", "ptfe_sheet", "vulcanising_pan", "autoclave", "soot_channel",
            "extruder", "calender", "insulated_cable", "film_sheet", "pvc_pipe", "plastic_pail", "plastic_tank",
            "ptfe_lined_tank", "sbr_rubber", "sbr_tread", "buna_tread", "sbr_green_tyre", "sbr_tyre", "buna_tyre",
            "hdpe", "hdpe_pipe", "plastic_drum", "hdpe_tank",
            "adipic_acid", "nylon_chips", "nylon_filament", "nylon_yarn", "nylon_cloth", "nylon_rope", "nylon_belt",
            "nylon_fishing_rod", "nylon_green_tyre", "nylon_tyre",
            "terephthalic_acid", "phenylenediamine", "ppta_resin", "aramid_yarn", "aramid_cloth");

    public static void init(IEventBus modBus) {
        // 平带按宽度和层数算拉力：四层帆布的橡胶带每厘米约 150 N，尼龙片基的约 300 N，带宽都是 18 cm
        com.trtr.power.PulleyBlockEntity.registerBelt("trtr:rubber_belt", 2700);
        com.trtr.power.PulleyBlockEntity.registerBelt("trtr:nylon_belt", 5400);
        PolymerSubstances.bootstrap();
        PolymerReactions.bootstrap();
        com.trtr.knowledge.Notebook.registerReactions(PolymerReactions.all());

        // 胶乳见酸即凝（任何有硫酸的容器）；电石入水出乙炔，矿灯里那条反应放大到缸里
        FluidReactions.append(PolymerReactions.LATEX_COAGULATION);
        FluidReactions.append(com.trtr.mineworks.MineGearChemistry.ACETYLENE_GENERATION);

        // 管式炉：料舟装汞/升汞/铬绿，通气做氯乙烯和聚四氟乙烯的原料气
        TubeFurnaceBlockEntity.registerGasReaction(PolymerReactions.MERCURIC_CHLORIDE_SYNTHESIS);
        TubeFurnaceBlockEntity.registerGasReaction(PolymerReactions.VINYL_CHLORIDE_SYNTHESIS);
        TubeFurnaceBlockEntity.registerGasReaction(PolymerReactions.METHANE_CHLORINATION);
        TubeFurnaceBlockEntity.registerGasReaction(PolymerReactions.CHLOROFORM_FLUORINATION);
        TubeFurnaceBlockEntity.registerGasReaction(PolymerReactions.R22_PYROLYSIS);
        // 尼龙与芳纶的管式炉步（docs/046 纤维一节）：苯酚过镍加氢，己二酸舟通氨和氢，二甲苯配对苯二甲酸通氯
        TubeFurnaceBlockEntity.registerGasReaction(PolymerReactions.PHENOL_HYDROGENATION);
        TubeFurnaceBlockEntity.registerGasReaction(PolymerReactions.HMDA_SYNTHESIS);
        TubeFurnaceBlockEntity.registerGasReaction(PolymerReactions.TPC_CHLORINATION);
        // 缸里的步：硝酸氧化（己二酸、对苯二甲酸）、再硝化与铁屑还原（苯二胺）、冷缩聚（PPTA）
        FluidReactions.append(PolymerReactions.ADIPIC_OXIDATION);
        FluidReactions.append(PolymerReactions.TPA_OXIDATION);
        FluidReactions.append(PolymerReactions.DINITRATION);
        FluidReactions.append(PolymerReactions.PPD_REDUCTION);
        FluidReactions.append(PolymerReactions.ARAMID_POLYCONDENSATION);
        // 丁苯的三步前两步也在管式炉：铝上通氯得氯化铝，氯化铝舟上苯加乙烯成乙苯，铬绿舟上乙苯脱氢出苯乙烯
        TubeFurnaceBlockEntity.registerGasReaction(PolymerReactions.ALUMINUM_CHLORIDE_SYNTHESIS);
        TubeFurnaceBlockEntity.registerGasReaction(PolymerReactions.ETHYLBENZENE_SYNTHESIS);
        TubeFurnaceBlockEntity.registerGasReaction(PolymerReactions.STYRENE_DEHYDROGENATION);
        // 脱氢的尾气一半是氢，带出的苯乙烯当锅炉气烧掉也是去处（真实的火炬）
        com.trtr.process.IronworksFuels.registerGasFuel(PolymerSubstances.STYRENE, 4.219e6);

        // 凝出来的生胶从沉淀里刮成块
        VesselBlockEntity.registerSolidForm(PolymerSubstances.NATURAL_RUBBER, RUBBER_COAGULUM, PolymerRules.COAGULUM_MOL);
        // 纤维一章从缸底刮出的四样：己二酸、对苯二甲酸、苯二胺、PPTA
        VesselBlockEntity.registerSolidForm(PolymerSubstances.ADIPIC_ACID, ADIPIC_ACID, 1);
        VesselBlockEntity.registerSolidForm(PolymerSubstances.TEREPHTHALIC_ACID, TEREPHTHALIC_ACID, 1);
        VesselBlockEntity.registerSolidForm(PolymerSubstances.PHENYLENEDIAMINE, PHENYLENEDIAMINE, 1);
        VesselBlockEntity.registerSolidForm(PolymerSubstances.PPTA, PPTA_RESIN, 1);

        // 冷拉：纺出的尼龙丝在锭子上拉到四五倍长，分子链排齐才结实（卡罗瑟斯实验室里就是用手拉的）
        LifeItems.SpindleItem.registerSpun(NYLON_FILAMENT, () -> new ItemStack(NYLON_YARN.get()));
        // 织机也织两种新纱：四绞一匹
        com.trtr.life.LifeBlocks.BatchBlock.registerWeave(NYLON_YARN, () -> new ItemStack(NYLON_CLOTH.get()));
        com.trtr.life.LifeBlocks.BatchBlock.registerWeave(ARAMID_YARN, () -> new ItemStack(ARAMID_CLOTH.get()));

        // 有机模块的热压模也压聚合物的活：生胎在模里定型硫化（真实轮胎就在硫化模里出来），PVC 压成线圈骨架
        com.trtr.organic.MouldingPressBlockEntity.registerMoulding(new com.trtr.organic.MouldingPressBlockEntity.Moulding(
                GREEN_TYRE, PNEUMATIC_TYRE, 1, null));
        com.trtr.organic.MouldingPressBlockEntity.registerMoulding(new com.trtr.organic.MouldingPressBlockEntity.Moulding(
                SBR_GREEN_TYRE, SBR_TYRE, 1, null));
        com.trtr.organic.MouldingPressBlockEntity.registerMoulding(new com.trtr.organic.MouldingPressBlockEntity.Moulding(
                NYLON_GREEN_TYRE, NYLON_TYRE, 1, null));
        com.trtr.organic.MouldingPressBlockEntity.registerMoulding(new com.trtr.organic.MouldingPressBlockEntity.Moulding(
                PVC_RESIN, COIL_FORMER, 1, null));

        // 根在捣矿机/磨里碾开，洗出胶乳
        PowerRecipes.registerMilling(stack -> stack.is(RUBBER_ROOT.get()) ? new ItemStack(CRUSHED_RUBBER_ROOT.get()) : null);

        // 倒进河里的芳烃毒鱼，和有机模块的苯、甲苯一个记法
        com.trtr.environment.Pollution.registerWaterFouler(PolymerSubstances.XYLENE, 2);
        com.trtr.environment.Pollution.registerWaterFouler(PolymerSubstances.DINITROBENZENE, 4);

        // 蒲公英科的直根作物：吃钾，耐碱土（中亚草原的原产地土壤偏碱）
        com.trtr.process.CropNeeds.register("trtr:kok_saghyz", com.trtr.process.SoilRules.needs(
                com.trtr.process.SoilRules.Level.MEDIUM, com.trtr.process.SoilRules.Level.LOW,
                com.trtr.process.SoilRules.Level.HIGH, 6.0, 8.5));

        // 聚四氟乙烯不熔流：树脂在电阻炉里 650 K 烧结成板（1940 年代的实法）
        com.trtr.electric.ElectricFurnaceBlockEntity.registerSoak(new com.trtr.electric.ElectricFurnaceBlockEntity.Soak(
                charge -> charge.amountOf(PolymerSubstances.PTFE) >= 0.99 * charge.totalMoles()
                        && charge.amountOf(PolymerSubstances.PTFE) >= 2,
                650, charge -> new ItemStack(PTFE_SHEET.get(), (int) (charge.amountOf(PolymerSubstances.PTFE) / 2))));

        // 轮胎：实心胶胎慢而结实，炭黑帘布的充气胎才跑得快。寿命全是游戏米，为玩法选的数；
        // 三种胶的高下按真实分：实心胎 1920 年代限 25 km/h（取 8 m/s），寿命长。
        Tyres.register(SOLID_TYRE, new Tyres.Tyre(8, 1.0, 60_000));
        // 天然胶帘布胎 1930 年代 90 km/h（25 m/s）、滚阻约为实心的三分之二；生热少，满载也照原样磨
        // ——载货汽车和拖拉机的胎至今多是天然胶，正为这个。
        Tyres.register(PNEUMATIC_TYRE, new Tyres.Tyre(25, 0.65, 40_000, 1.0));
        // 丁苯配炭黑是耐磨最好的胎面（1950 年代起轿车胎的大头）：空车铺装路上寿命翻一倍多；
        // 但它生热，满载磨损按 2.5 倍计——拉重货反而不如天然胶。
        Tyres.register(SBR_TYRE, new Tyres.Tyre(25, 0.65, 90_000, 2.5));
        // 丁钠胶（苏联 SK、德国数字 Buna）发黏、掉块：树和草都没有时的权宜，几千公里就磨穿。
        Tyres.register(BUNA_TYRE, new Tyres.Tyre(14, 0.8, 6_000, 2.0));
        // 尼龙帘布（1947 年起先上卡车和飞机）：帘线不沤不疲劳、跑不热——同样的丁苯胎面，
        // 满载的折磨从 2.5 倍落到 1.2 倍，这正是"尼龙胎拉得动重货"的来历。寿命数为玩法选的。
        Tyres.register(NYLON_TYRE, new Tyres.Tyre(25, 0.65, 90_000, 1.2));

        // 缺省成分：机器和定价按它记账
        Compositions.registerDefault(stack -> {
            if (stack.is(RUBBER_ROOT.get()) || stack.is(CRUSHED_RUBBER_ROOT.get())) {
                return Mixture.empty(Heat.AMBIENT_K)
                        .plus(PolymerSubstances.LATEX_RUBBER, PolymerRules.ROOT_RUBBER_MOL)
                        .plus(TRTRSubstances.CELLULOSE, PolymerRules.ROOT_CELLULOSE_MOL);
            }
            if (stack.is(RUBBER_COAGULUM.get()) || stack.is(RUBBER_SHEET.get())) {
                return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.NATURAL_RUBBER, PolymerRules.COAGULUM_MOL);
            }
            if (stack.is(VULCANISED_RUBBER.get())) {
                return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.NATURAL_RUBBER, PolymerRules.COAGULUM_MOL)
                        .plus(IronworksChemistry.SULFUR, CURED_SULFUR_MOL);
            }
            if (stack.is(REINFORCED_RUBBER.get())) {
                return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.NATURAL_RUBBER, PolymerRules.COAGULUM_MOL)
                        .plus(IronworksChemistry.SULFUR, CURED_SULFUR_MOL).plus(TRTRSubstances.CARBON, TREAD_BLACK_MOL);
            }
            if (stack.is(GREEN_TYRE.get()) || stack.is(PNEUMATIC_TYRE.get())) {
                return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.NATURAL_RUBBER, 2 * PolymerRules.COAGULUM_MOL)
                        .plus(IronworksChemistry.SULFUR, 2 * CURED_SULFUR_MOL).plus(TRTRSubstances.CARBON, 2 * TREAD_BLACK_MOL)
                        .plus(TRTRSubstances.CELLULOSE, 1);
            }
            if (stack.is(EBONITE.get())) {
                return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.NATURAL_RUBBER, PolymerRules.COAGULUM_MOL)
                        .plus(IronworksChemistry.SULFUR, EBONITE_SULFUR_MOL);
            }
            if (stack.is(SBR_RUBBER.get())) return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.SBR, SBR_ITEM_MOL);
            if (stack.is(SBR_TREAD.get())) {
                return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.SBR, SBR_ITEM_MOL)
                        .plus(IronworksChemistry.SULFUR, SBR_SULFUR_MOL).plus(TRTRSubstances.CARBON, SBR_BLACK_MOL);
            }
            if (stack.is(BUNA_TREAD.get())) {
                return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.POLYBUTADIENE, PolymerRules.COAGULUM_MOL)
                        .plus(IronworksChemistry.SULFUR, BUNA_SULFUR_MOL).plus(TRTRSubstances.CARBON, BUNA_BLACK_MOL);
            }
            if (stack.is(SBR_GREEN_TYRE.get()) || stack.is(SBR_TYRE.get())) {
                return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.SBR, 2 * SBR_ITEM_MOL)
                        .plus(IronworksChemistry.SULFUR, 2 * SBR_SULFUR_MOL).plus(TRTRSubstances.CARBON, 2 * SBR_BLACK_MOL)
                        .plus(TRTRSubstances.CELLULOSE, 1);
            }
            if (stack.is(BUNA_TYRE.get())) {
                return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.POLYBUTADIENE, 2 * PolymerRules.COAGULUM_MOL)
                        .plus(IronworksChemistry.SULFUR, 2 * BUNA_SULFUR_MOL).plus(TRTRSubstances.CARBON, 2 * BUNA_BLACK_MOL)
                        .plus(TRTRSubstances.CELLULOSE, 0.5);
            }
            // 纤维一章（docs/046）：中间体一件 1 mol，纱一绞 0.25 mol，布一匹四绞
            if (stack.is(ADIPIC_ACID.get())) return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.ADIPIC_ACID, 1);
            if (stack.is(TEREPHTHALIC_ACID.get())) return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.TEREPHTHALIC_ACID, 1);
            if (stack.is(PHENYLENEDIAMINE.get())) return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.PHENYLENEDIAMINE, 1);
            if (stack.is(PPTA_RESIN.get())) return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.PPTA, 1);
            if (stack.is(NYLON_CHIPS.get())) return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.NYLON66, 0.5);
            if (stack.is(NYLON_FILAMENT.get()) || stack.is(NYLON_YARN.get())) {
                return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.NYLON66, PolymerRules.YARN_MOL);
            }
            if (stack.is(NYLON_CLOTH.get())) return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.NYLON66, 1);
            if (stack.is(ARAMID_YARN.get())) return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.PPTA, PolymerRules.YARN_MOL);
            if (stack.is(ARAMID_CLOTH.get())) return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.PPTA, 1);
            if (stack.is(NYLON_ROPE.get())) return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.NYLON66, 0.75);
            if (stack.is(NYLON_BELT.get())) {
                return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.NYLON66, 2)
                        .plus(PolymerSubstances.NATURAL_RUBBER, PolymerRules.COAGULUM_MOL);
            }
            if (stack.is(NYLON_GREEN_TYRE.get()) || stack.is(NYLON_TYRE.get())) {
                return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.SBR, 2 * SBR_ITEM_MOL)
                        .plus(IronworksChemistry.SULFUR, 2 * SBR_SULFUR_MOL).plus(TRTRSubstances.CARBON, 2 * SBR_BLACK_MOL)
                        .plus(PolymerSubstances.NYLON66, 2);
            }
            if (stack.is(CARBON_BLACK.get())) return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CARBON, PolymerRules.BLACK_MOL_PER_ITEM);
            if (stack.is(POLYETHYLENE.get())) return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.POLYETHYLENE, 2);
            if (stack.is(HDPE.get())) return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.HDPE, 2);
            if (stack.is(HDPE_PIPE.asItem())) return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.HDPE, PolymerRules.PIPE_POLYMER_MOL);
            if (stack.is(PVC_RESIN.get())) return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.PVC, 1);
            if (stack.is(PTFE_RESIN.get())) return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.PTFE, 1);
            if (stack.is(BUNA_RUBBER.get())) return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.POLYBUTADIENE, 2);
            if (stack.is(FILM.get())) return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.POLYETHYLENE, PolymerRules.FILM_POLYMER_MOL);
            if (stack.is(FILM_SHEET.asItem())) return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.POLYETHYLENE, PolymerRules.FILM_POLYMER_MOL);
            if (stack.is(RUBBER_HOSE.get())) return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.NATURAL_RUBBER, PolymerRules.HOSE_RUBBER_MOL);
            if (stack.is(GASKET.get())) return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.NATURAL_RUBBER, 0.5)
                    .plus(IronworksChemistry.SULFUR, CURED_SULFUR_MOL / 4);
            if (stack.is(PVC_PIPE.asItem())) return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.PVC, PolymerRules.PIPE_POLYMER_MOL);
            if (stack.is(PTFE_SHEET.get())) return Mixture.of(Heat.AMBIENT_K, PolymerSubstances.PTFE, 2);
            return null;
        });

        // 割胶：潜行拿刀对着竖着的丛林原木来一刀
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickBlock.class, PolymerModule::tap);

        modBus.addListener(RegisterCapabilitiesEvent.class, PolymerModule::capabilities);

        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, event -> {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
            if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
                event.getToolTip().add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
            }
        });
    }

    private static void tap(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        Level level = event.getLevel();
        var pos = event.getPos();
        var state = level.getBlockState(pos);
        ItemStack held = event.getItemStack();
        if (!player.isShiftKeyDown() || !LifeEvents.isCutter(held) || !state.is(net.minecraft.world.level.block.Blocks.JUNGLE_LOG)
                || state.getValue(RotatedPillarBlock.AXIS) != net.minecraft.core.Direction.Axis.Y) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide()));
        if (level instanceof net.minecraft.server.level.ServerLevel) {
            net.minecraft.core.Direction cut = event.getFace() != null && event.getFace().getAxis().isHorizontal()
                    ? event.getFace() : player.getDirection().getOpposite();
            level.setBlock(pos, TAPPED_JUNGLE_LOG.get().defaultBlockState()
                    .setValue(PolymerBlocks.TappedJungleLogBlock.FACING, cut), 3);
            held.hurtAndBreak(1, player, net.minecraft.world.entity.LivingEntity.getSlotForHand(event.getHand()));
            level.playSound(null, pos, net.minecraft.sounds.SoundEvents.AXE_STRIP,
                    net.minecraft.sounds.SoundSource.BLOCKS, 1.0F, 0.9F);
        }
    }

    private static void capabilities(RegisterCapabilitiesEvent event) {
        port(event, VULCANISING_PAN_ENTITY.get());
        port(event, AUTOCLAVE_ENTITY.get());
        port(event, SOOT_CHANNEL_ENTITY.get());
        port(event, EXTRUDER_ENTITY.get());
        port(event, CALENDER_ENTITY.get());
    }

    private static <T extends BlockEntity & ItemPort.Device> void port(RegisterCapabilitiesEvent event, BlockEntityType<T> type) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, type, (entity, side) -> new ItemPort(entity));
    }

    private static BlockBehaviour.Properties iron() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F).sound(SoundType.METAL)
                .noOcclusion().forceSolidOn();
    }

    private static DeferredItem<Item> item(String name) {
        return TRTRItems.ITEMS.registerItem(name, Item::new);
    }

    private static <I extends Item> DeferredItem<I> I(String name, Supplier<I> supplier) {
        return TRTRItems.ITEMS.register(name, supplier);
    }

    private static <B extends Block> DeferredBlock<B> block(String name, Supplier<B> supplier) {
        DeferredBlock<B> block = TRTRBlocks.BLOCKS.register(name, supplier);
        TRTRItems.ITEMS.registerSimpleBlockItem(block);
        return block;
    }

    /** 没有方块物品的方块（割胶口、作物），和自己管物品的电缆。 */
    private static <B extends Block> DeferredBlock<B> blockOnly(String name, Supplier<B> supplier) {
        return TRTRBlocks.BLOCKS.register(name, supplier);
    }

    @SafeVarargs
    private static <E extends BlockEntity> DeferredHolder<BlockEntityType<?>, BlockEntityType<E>> entity(String name,
            BlockEntityType.BlockEntitySupplier<E> factory, Supplier<? extends Block>... blocks) {
        return TRTRBlockEntities.TYPES.register(name, () -> {
            Block[] valid = new Block[blocks.length];
            for (int i = 0; i < blocks.length; i++) valid[i] = blocks[i].get();
            return BlockEntityType.Builder.of(factory, valid).build(null);
        });
    }

    private PolymerModule() {}
}
