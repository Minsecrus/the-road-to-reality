package com.trtr.mineworks;

import java.util.function.Supplier;

import com.trtr.TRTR;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.module.Module;
import com.trtr.power.MachineBlock;
import com.trtr.rockbreak.RockBreak;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 井巷的后期装备（docs/019 一、二、四里 M3c～M4 的部分，docs/034）：变暗的火把、电石灯、压缩空气与风钻、
 * 螺旋泵与活塞泵组、斜井绞车、钻探与"不下井的采矿"（岩盐溶采、弗拉施法）。
 * 数值在 process.MineWater、process.RockDamage；马拉矿车在 {@link MineGearEvents}。
 */
@Module
public final class MineGearModule {
    // —— 照明 ——
    /** 氧气不到 17% 的火把：亮度 7。空气回来了自己亮回去；挖掉得到一支火把。 */
    public static final DeferredBlock<TorchBlock> DIM_TORCH = TRTRBlocks.BLOCKS.register("dim_torch",
            () -> new TorchBlock(ParticleTypes.SMOKE, BlockBehaviour.Properties.ofFullCopy(Blocks.TORCH).lightLevel(state -> 7)
                    .lootFrom(() -> Blocks.TORCH)));
    public static final DeferredBlock<WallTorchBlock> DIM_WALL_TORCH = TRTRBlocks.BLOCKS.register("dim_wall_torch",
            () -> new WallTorchBlock(ParticleTypes.SMOKE, BlockBehaviour.Properties.ofFullCopy(Blocks.WALL_TORCH).lightLevel(state -> 7)
                    .lootFrom(() -> Blocks.TORCH)) {
                // a wall torch takes its name from its item, and this one has none
                @Override
                public String getDescriptionId() {
                    return "block.trtr.dim_torch";
                }
            });
    /** 电石灯：添电石、加水，乙炔火焰亮度 14。明火。 */
    public static final DeferredBlock<MineGearBlocks.CarbideLampBlock> CARBIDE_LAMP = block("carbide_lamp",
            () -> new MineGearBlocks.CarbideLampBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(0.3F)
                    .sound(SoundType.LANTERN).noOcclusion().noCollission().pushReaction(PushReaction.DESTROY)
                    .lightLevel(state -> state.getValue(BlockStateProperties.LIT) ? 14 : 0)));

    /** 银镜：把日光一段一段引进巷道，不是明火。 */
    public static final DeferredBlock<SunMirrorBlock> SUN_MIRROR = block("silvered_mirror",
            () -> new SunMirrorBlock(BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(0.5F).sound(SoundType.GLASS).noOcclusion()
                    .lightLevel(state -> com.trtr.process.SunBeam.light(state.getValue(SunMirrorBlock.BEAM)))));
    public static final DeferredHolder<net.minecraft.world.item.crafting.RecipeSerializer<?>,
            net.minecraft.world.item.crafting.RecipeSerializer<SilveringRecipe>> SILVERING =
            com.trtr.TRTRRecipes.SERIALIZERS.register("silvering",
                    () -> new net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer<>(SilveringRecipe::new));

    // —— 压缩空气 ——
    public static final DeferredBlock<MachineBlock> AIR_COMPRESSOR = block("air_compressor",
            () -> new MachineBlock(iron(), Shapes.or(Block.box(0, 0, 0, 16, 2, 16), Block.box(1, 2, 1.5, 15, 11, 7.5), Block.box(6.8, 2, 5.8, 9.2, 12.75, 16), Block.box(0, 2, 9.1, 16, 9.4, 12.9), Block.box(3, 10.5, 0, 13, 14, 4.2)), MineGearEntities.AirCompressorBlockEntity::new));
    public static final DeferredBlock<MineGearBlocks.AirReceiverBlock> AIR_RECEIVER = block("air_receiver",
            () -> new MineGearBlocks.AirReceiverBlock(iron()));
    /** 风钻：20/秒，离储气罐 16 格以内。 */
    public static final DeferredItem<Item> PNEUMATIC_DRILL = TRTRItems.ITEMS.registerItem("pneumatic_drill", Item::new,
            new Item.Properties().durability(4000));

    // —— 排水 ——
    public static final DeferredBlock<MachineBlock> SCREW_PUMP = block("screw_pump",
            () -> new MachineBlock(wood(), Block.box(2, 0, 0, 14, 13, 16), MineGearEntities.LiftPumpBlockEntity::new));
    public static final DeferredBlock<MachineBlock> PISTON_PUMP = block("piston_pump",
            () -> new MachineBlock(iron(), Shapes.or(Block.box(1, 0, 1, 15, 1.25, 15), Block.box(4.4, 1.25, 4.4, 11.6, 10, 15), Block.box(5.4, 3.4, 0, 10.6, 8.6, 4.4), Block.box(1, 1.25, 5.5, 15, 15.5, 10.5)), MineGearEntities.LiftPumpBlockEntity::new));

    // —— 提升与运输 ——
    public static final DeferredBlock<MineGearBlocks.InclineWinderBlock> INCLINE_WINDER = block("incline_winder",
            () -> new MineGearBlocks.InclineWinderBlock(wood()));

    // —— 钻探、溶采、弗拉施法 ——
    public static final DeferredBlock<MachineBlock> PERCUSSION_DRILL = block("percussion_drill",
            () -> new MachineBlock(wood(), Shapes.or(Block.box(1, 0, 1, 15, 7, 15), Block.box(4, 7, 1, 12, 16, 15)), MineGearEntities.WellBlockEntity::new));
    public static final DeferredBlock<MachineBlock> BRINE_WELL = block("brine_well",
            () -> new MachineBlock(iron(), Shapes.or(Block.box(1, 0, 1, 15, 1, 15), Block.box(4.4, 1, 4.4, 11.6, 11.5, 11.6), Block.box(5.5, 6.3, 0, 10.5, 11.3, 4.4), Block.box(0, 1.6, 6, 4.4, 5.6, 10), Block.box(6.5, 11.5, 6.8, 16, 15.2, 9.2), Block.box(12, 1, 7, 13.5, 11.5, 9)), MineGearEntities.WellBlockEntity::new));
    public static final DeferredBlock<MachineBlock> FRASCH_WELL = block("frasch_well",
            () -> new MachineBlock(iron(), Shapes.or(Block.box(1, 0, 1, 15, 1, 15), Block.box(3.8, 1, 3.8, 12.2, 5.4, 12.2), Block.box(4.6, 5.4, 4.6, 11.4, 15.4, 11.4), Block.box(0, 0.6, 5.6, 3.8, 5.4, 10.4), Block.box(11.4, 9.8, 6.3, 16, 13.2, 9.7), Block.box(4, 1, 0.2, 12, 9.3, 4.6), Block.box(4, 1, 10.2, 13, 6.8, 15.8)), MineGearEntities.WellBlockEntity::new));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MineGearEntities.AirCompressorBlockEntity>> AIR_COMPRESSOR_ENTITY =
            entity("air_compressor", MineGearEntities.AirCompressorBlockEntity::new, AIR_COMPRESSOR);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MineGearEntities.AirReceiverBlockEntity>> AIR_RECEIVER_ENTITY =
            entity("air_receiver", MineGearEntities.AirReceiverBlockEntity::new, AIR_RECEIVER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MineGearEntities.LiftPumpBlockEntity>> LIFT_PUMP_ENTITY =
            entity("lift_pump", MineGearEntities.LiftPumpBlockEntity::new, SCREW_PUMP, PISTON_PUMP);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MineGearEntities.InclineWinderBlockEntity>> INCLINE_WINDER_ENTITY =
            entity("incline_winder", MineGearEntities.InclineWinderBlockEntity::new, INCLINE_WINDER);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<MineGearEntities.WellBlockEntity>> WELL_ENTITY =
            entity("mine_well", MineGearEntities.WellBlockEntity::new, PERCUSSION_DRILL, BRINE_WELL, FRASCH_WELL);

    private static final java.util.Set<String> HINTS = java.util.Set.of("carbide_lamp", "air_compressor", "air_receiver",
            "pneumatic_drill", "screw_pump", "piston_pump", "incline_winder", "percussion_drill", "brine_well",
            "frasch_well");

    public static void init(IEventBus modBus) {
        MineGearChemistry.init();
        RockBreak.setAirSupply(MineGearEntities.AirReceiverBlockEntity::drawNear);
        // 警告（docs/022 六）：4 格内有点着的安全灯、笼中鸟，坏空气才报到动作栏
        com.trtr.knowledge.InstrumentReach.registerBlock(state -> state.is(MineWorksModule.SAFETY_LAMP.get())
                && state.getValue(BlockStateProperties.LIT), com.trtr.process.Instrument.SAFETY_LAMP);
        com.trtr.knowledge.InstrumentReach.registerBlock(state -> state.is(MineWorksModule.CAGED_BIRD.get()),
                com.trtr.process.Instrument.CAGED_BIRD);
        com.trtr.knowledge.Warnings.register(MineGearModule::airWarning);
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, event -> {
            ResourceLocation id = BuiltInRegistries.ITEM.getKey(event.getItemStack().getItem());
            if (id.getNamespace().equals(TRTR.MODID) && HINTS.contains(id.getPath())) {
                event.getToolTip().add(Component.translatable("tooltip.trtr." + id.getPath()).withStyle(ChatFormatting.GRAY));
            }
        });
    }

    /** 井下空气的警告：安全灯看瓦斯和缺氧，笼中鸟看一氧化碳。 */
    public static java.util.Optional<Component> airWarning(net.minecraft.server.level.ServerLevel level,
            net.minecraft.server.level.ServerPlayer player, java.util.Set<com.trtr.process.Instrument> reach) {
        boolean lamp = reach.contains(com.trtr.process.Instrument.SAFETY_LAMP);
        boolean bird = reach.contains(com.trtr.process.Instrument.CAGED_BIRD);
        if (!lamp && !bird) return java.util.Optional.empty();
        net.minecraft.core.BlockPos head = net.minecraft.core.BlockPos.containing(player.getEyePosition());
        if (lamp) {
            double methane = MineAtmosphere.methaneAt(level, head);
            if (methane >= 0.01) {
                return java.util.Optional.of(Component.translatable(com.trtr.process.MineAir.explosive(methane)
                        ? "warning.trtr.firedamp_explosive" : "warning.trtr.firedamp", String.format(java.util.Locale.ROOT, "%.1f", methane * 100)));
            }
            double oxygen = MineAtmosphere.oxygenAt(level, head);
            if (oxygen < com.trtr.process.MineAir.DIM_OXYGEN) {
                return java.util.Optional.of(Component.translatable("warning.trtr.low_oxygen", String.format(java.util.Locale.ROOT, "%.0f", oxygen * 100)));
            }
        }
        if (bird && com.trtr.fluid.Atmosphere.concentration(level, head, com.trtr.chem.TRTRSubstances.CARBON_MONOXIDE)
                >= com.trtr.process.GasRules.Hazard.CARBON_MONOXIDE.notice() * com.trtr.process.MineAir.BIRD_CO_FACTOR) {
            return java.util.Optional.of(Component.translatable("warning.trtr.carbon_monoxide"));
        }
        return java.util.Optional.empty();
    }

    private static BlockBehaviour.Properties wood() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5F).sound(SoundType.WOOD).noOcclusion().forceSolidOn();
    }

    private static BlockBehaviour.Properties iron() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.METAL).strength(3.0F).sound(SoundType.METAL).noOcclusion().forceSolidOn();
    }

    private static <B extends Block> DeferredBlock<B> block(String name, Supplier<B> supplier) {
        DeferredBlock<B> block = TRTRBlocks.BLOCKS.register(name, supplier);
        TRTRItems.ITEMS.registerSimpleBlockItem(block);
        return block;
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

    private MineGearModule() {}
}
