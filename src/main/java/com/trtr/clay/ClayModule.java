package com.trtr.clay;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTRBlockEntities;
import com.trtr.TRTRBlocks;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.TRTRRecipes;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.crafting.KilnRecipes;
import com.trtr.handwork.Sherds;
import com.trtr.haulage.Carried;
import com.trtr.ironworks.FacingMachineBlock;
import com.trtr.module.Module;
import com.trtr.power.MachineBlock;
import com.trtr.process.ClayBody;
import com.trtr.process.KilnRules;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * 陶（docs/012 陶）：什么黏土、掺多少、怎么成形、晾没晾干，决定裂不裂、经不经得起冷热、渗不渗水（{@link ClayBody}）。
 * 试片、陶轮也在这里。窑里多热归热，坯要多热由泥料给。
 */
@Module
public final class ClayModule {
    private static <E extends Enum<E>> Codec<E> keyed(Class<E> type) {
        return Codec.STRING.xmap(key -> Enum.valueOf(type, key.toUpperCase(java.util.Locale.ROOT)), value -> value.name().toLowerCase(java.util.Locale.ROOT));
    }

    private static final Codec<ClayBody> BODY_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            keyed(ClayBody.Clay.class).fieldOf("clay").forGetter(ClayBody::clay), keyed(ClayBody.Temper.class).fieldOf("kind").forGetter(ClayBody::kind),
            Codec.INT.fieldOf("temper").forGetter(ClayBody::temper),
            keyed(ClayBody.Wall.class).optionalFieldOf("wall", ClayBody.Wall.COILED).forGetter(ClayBody::wall)).apply(instance, ClayBody::new));
    private static final StreamCodec<ByteBuf, ClayBody> BODY_STREAM = ByteBufCodecs.fromCodec(BODY_CODEC);

    /** 是什么泥。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ClayBody>> BODY = TRTRComponents.COMPONENTS.registerComponentType("clay_body",
            builder -> builder.persistent(BODY_CODEC).networkSynchronized(BODY_STREAM));
    /** 还湿着的坯、砂型：几时干透，世界的刻；{@link Clays#JUST_MADE} 是钟还没走。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Long>> DRYING = TRTRComponents.COMPONENTS.registerComponentType("drying",
            builder -> builder.persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG));

    /** 铁罐上的一层搪瓷（{@link Glazing.Enamel}）。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Glazing.Enamel>> ENAMEL = TRTRComponents.COMPONENTS.registerComponentType("enamel",
            builder -> builder.persistent(Glazing.Enamel.CODEC).networkSynchronized(ByteBufCodecs.fromCodec(Glazing.Enamel.CODEC)));

    /** 连排砖模里装满了几块泥坯（0 或未设表示空模）。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Integer>> MOLD_LOAD = TRTRComponents.COMPONENTS.registerComponentType("brick_mold_load",
            builder -> builder.persistent(Codec.intRange(0, 16)).networkSynchronized(ByteBufCodecs.VAR_INT));

    /** 成排压出的砖坯（docs/055 第 49 条）：带着泥料、晾干进窑烧成砖。 */
    public static final DeferredItem<Item> RAW_BRICK = TRTRItems.ITEMS.registerItem("raw_brick", Item::new);
    public static final DeferredItem<BrickMoldItem> BRICK_MOLD = TRTRItems.ITEMS.registerItem("brick_mold",
            properties -> new BrickMoldItem(properties, 4), new Item.Properties().durability(64));
    public static final DeferredItem<BrickMoldItem> LARGE_BRICK_MOLD = TRTRItems.ITEMS.registerItem("large_brick_mold",
            properties -> new BrickMoldItem(properties, 6), new Item.Properties().durability(128));

    /** 搪瓷釉浆：玻璃磨成粉，加一点黏土搅成稀浆才挂得住。带着那种玻璃的成分。 */
    public static final DeferredItem<Item> ENAMEL_SLIP = TRTRItems.ITEMS.registerItem("enamel_slip", Item::new);
    public static final DeferredItem<Item> UNFIRED_ENAMELLED_TANK = TRTRItems.ITEMS.registerItem("unfired_enamelled_tank", Item::new);

    public static final DeferredItem<Item> RAW_TEST_TILE = TRTRItems.ITEMS.registerItem("raw_test_tile", Item::new);
    public static final DeferredItem<TestTileItem> TEST_TILE = TRTRItems.ITEMS.registerItem("test_tile", TestTileItem::new);
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<ClayMixingRecipe>> CLAY_MIXING =
            TRTRRecipes.SERIALIZERS.register("clay_mixing", () -> new SimpleCraftingRecipeSerializer<>(ClayMixingRecipe::new));

    public static final DeferredBlock<MachineBlock> POTTERS_WHEEL = TRTRBlocks.BLOCKS.register("potters_wheel", () -> new FacingMachineBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(1.5F).sound(SoundType.WOOD).noOcclusion(),
            Shapes.or(Block.box(1, 0, 1, 15, 4, 15), Block.box(1, 4, 9, 15, 10, 15), Block.box(4, 10, 2, 12, 12, 10)), true, PottersWheelBlockEntity::new));
    public static final DeferredItem<BlockItem> POTTERS_WHEEL_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(POTTERS_WHEEL);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PottersWheelBlockEntity>> WHEEL_ENTITY =
            TRTRBlockEntities.TYPES.register("potters_wheel", () -> BlockEntityType.Builder.of(PottersWheelBlockEntity::new, POTTERS_WHEEL.get()).build(null));

    /** 砂型在这个温度烘得干；真实的烘模窑两三百摄氏度。 */
    private static final double BAKED_K = 500;

    public static void init(IEventBus modBus) {
        KilnRecipes.register(new KilnRecipes.Rule() {
            @Override
            public boolean accepts(ItemStack stack) {
                return stack.is(RAW_TEST_TILE.get());
            }

            @Override
            public ItemStack result(ItemStack stack, double temperatureK) {
                com.trtr.process.LimeRules.Glaze glaze = com.trtr.lime.LimeModule.glazeOf(stack);
                if (glaze == null ? KilnRules.ceramicStage(temperatureK) == KilnRules.CeramicStage.RAW : temperatureK < glaze.maturingK()) return null;
                ItemStack tile = new ItemStack(TEST_TILE.get(), stack.getCount());
                if (glaze != null) tile.set(com.trtr.lime.LimeModule.GLAZE.get(), glaze.key());
                return tile;
            }
        });
        KilnRecipes.register(new KilnRecipes.Rule() {
            @Override
            public boolean accepts(ItemStack stack) {
                return stack.is(UNFIRED_ENAMELLED_TANK.get());
            }

            @Override
            public ItemStack result(ItemStack stack, double temperatureK) {
                return Glazing.fired(stack, temperatureK);
            }
        });
        // A mould baked dry: fuel in place of an hour on the shelf. The water is gone well before the clay in the sand sinters.
        KilnRecipes.register(new KilnRecipes.Rule() {
            @Override
            public boolean accepts(ItemStack stack) {
                return stack.is(com.trtr.ironworks.IronworksModule.SAND_MOLD.get()) && stack.has(DRYING.get());
            }

            @Override
            public ItemStack result(ItemStack stack, double temperatureK) {
                if (temperatureK < BAKED_K) return null;
                ItemStack dry = stack.copy();
                dry.remove(DRYING.get());
                return dry;
            }
        });
        // 连排砖模压出的砖坯：和黏土球一样烧成砖，但带着泥料记录。
        KilnRecipes.register(new KilnRecipes.Rule() {
            @Override
            public boolean accepts(ItemStack stack) {
                return stack.is(RAW_BRICK.get());
            }

            @Override
            public ItemStack result(ItemStack stack, double temperatureK) {
                return KilnRules.ceramicStage(temperatureK) == KilnRules.CeramicStage.RAW ? null
                        : new ItemStack(net.minecraft.world.item.Items.BRICK, stack.getCount());
            }
        });
        KilnRecipes.registerFiredListener(ClayModule::losses);
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, ClayModule::dry);
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, ClayModule::tooltip);
    }

    // ---- 烧坏的

    /** 这一件坯烧坏的机会：泥料缩裂的，和没干透炸开的。试片裂了就是它要告诉人的，不算坏。 */
    public static double loss(ItemStack raw, long gameTime) {
        if (!raw.is(Clays.GREENWARE) || raw.is(RAW_TEST_TILE.get())) return 0;
        ClayBody body = Clays.body(raw);
        return 1 - (1 - body.cracks()) * (1 - body.bursts(Clays.wetness(raw, gameTime)));
    }

    /** 一格坯烧成的那一刻，挑出裂掉的：碎陶片留在窑里，掏窑的时候一起掏出来。垫了窑片时烧裂减半。 */
    private static void losses(Level level, BlockPos pos, ItemStack before, ItemStack after) {
        double loss = loss(before, level.getGameTime());
        if (level.getBlockEntity(pos) instanceof KilnBlockEntity kiln) loss *= kiln.setterFactor();
        int broken = 0;
        for (int i = 0; loss > 0 && i < after.getCount(); i++) if (level.getRandom().nextDouble() < loss) broken++;
        if (broken == 0) return;
        after.shrink(broken);
        level.playSound(null, pos, SoundEvents.DECORATED_POT_SHATTER, SoundSource.BLOCKS, 0.7F, 0.8F);
        if (level.getBlockEntity(pos) instanceof KilnBlockEntity kiln) kiln.addSherds(before, broken);
        else Block.popResource(level, pos.above(), Sherds.pottery(broken));
    }

    // ---- 晾干

    private static void dry(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide() || player.tickCount % 20 != 0) return;
        Container carried = Carried.of(player);
        boolean changed = false;
        for (int slot = 0; slot < carried.getContainerSize(); slot++) {
            ItemStack stack = carried.getItem(slot);
            if (!stack.has(DRYING.get())) continue;
            Clays.startDrying(stack, player.level(), player.blockPosition());
            if (!Clays.settle(stack, player.level().getGameTime())) continue;
            changed = true;
            Carried.regroup(player, slot);
        }
        if (changed) carried.setChanged();
    }

    // ---- 看得出来的

    private static void tooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        List<Component> lines = event.getToolTip();
        if (stack.has(DRYING.get())) {
            Level level = event.getEntity() == null ? null : event.getEntity().level();
            double wet = level == null ? 1 : Clays.wetness(stack, level.getGameTime());
            if (wet > 0) lines.add(Component.translatable("tooltip.trtr.drying." + (wet > 0.6 ? "wet" : wet > 0.2 ? "leather" : "nearly")).withStyle(ChatFormatting.BLUE));
        }
        ClayBody body = stack.get(BODY.get());
        boolean lump = stack.is(TRTRItems.TEMPERED_CLAY.get());
        if (body != null || lump || stack.is(Clays.GREENWARE)) {
            ClayBody what = body == null ? ClayBody.USUAL : body;
            lines.add(Component.translatable("tooltip.trtr.clay_body", Component.translatable("clay.trtr." + what.clay().key()),
                    Component.translatable("clay.trtr.temper." + what.kind().key()), what.temper()).withStyle(ChatFormatting.GRAY));
            if (what.wall() == ClayBody.Wall.THROWN) lines.add(Component.translatable("tooltip.trtr.clay_body.thrown").withStyle(ChatFormatting.GRAY));
        }
        if (!stack.is(Clays.GREENWARE) && Glazing.fit(stack) instanceof com.trtr.process.Fusing.Fit fit && fit != com.trtr.process.Fusing.Fit.SOUND) {
            lines.add(Component.translatable("tooltip.trtr.glaze." + fit.key()).withStyle(ChatFormatting.DARK_RED));
            if (stack.is(com.trtr.fluid.FluidModule.item(com.trtr.fluid.VesselKind.GLAZED_JAR))) {
                lines.add(Component.translatable("tooltip.trtr.glaze.dry_reuse").withStyle(ChatFormatting.GRAY));
            }
        }
        ItemStack dry = com.trtr.fluid.VesselBlockItem.dryContents(stack);
        if (!dry.isEmpty()) {
            lines.add(Component.translatable("tooltip.trtr.jar_dry", dry.getHoverName(), dry.getCount(),
                    com.trtr.fluid.VesselBlockItem.DRY_CAPACITY).withStyle(ChatFormatting.YELLOW));
        }
        Glazing.Enamel enamel = stack.get(ENAMEL.get());
        if (enamel != null && !stack.is(UNFIRED_ENAMELLED_TANK.get()) && !enamel.sound()) {
            lines.add(Component.translatable("tooltip.trtr.enamel." + (enamel.seamed() ? "seamed" : enamel.left() <= 0 ? "eaten" : enamel.fit().key())).withStyle(ChatFormatting.DARK_RED));
        }
        if (stack.is(com.trtr.fluid.FluidModule.item(com.trtr.fluid.VesselKind.RETORT)) && stack.has(com.trtr.TRTRComponents.COMPOSITION.get())) {
            com.trtr.chem.Mixture glass = com.trtr.component.Compositions.of(stack);
            double shock = com.trtr.chem.MaterialProperties.glassThermalShockK(glass);
            if (shock > 0) lines.add(Component.translatable("tooltip.trtr.retort_glass", Math.round(shock)).withStyle(ChatFormatting.DARK_AQUA));
        }
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        if (stack.is(RAW_TEST_TILE.get()) || stack.is(TEST_TILE.get()) || stack.is(POTTERS_WHEEL_ITEM.get()) || stack.is(ENAMEL_SLIP.get()) || stack.is(UNFIRED_ENAMELLED_TANK.get())) {
            lines.add(Component.translatable("tooltip.trtr." + path).withStyle(ChatFormatting.GRAY));
        }
    }

    private ClayModule() {}
}
