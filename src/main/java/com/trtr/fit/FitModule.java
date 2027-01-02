package com.trtr.fit;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTR;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.TRTRRecipes;
import com.trtr.component.Weights;
import com.trtr.fit.Parts.Feature;
import com.trtr.forge.ForgeAnvilBlock;
import com.trtr.forge.ToolKind;
import com.trtr.forge.ToolUseRecipe;
import com.trtr.forge.Workpieces;
import com.trtr.ironworks.IronworksModule;
import com.trtr.knowledge.Descriptor;
import com.trtr.knowledge.KnowledgeModule;
import com.trtr.knowledge.Senses;
import com.trtr.module.Module;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.Fits;
import com.trtr.process.Instrument;
import com.trtr.process.MachineTools;
import com.trtr.process.Size;
import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import org.jetbrains.annotations.Nullable;

/**
 * 尺寸、公差和配合（docs/014 机床）。零件带着自己的尺寸（{@link Size}），机器记着自己是用哪些零件拼的（{@link Assembly}），
 * 轴和轴瓦、活塞和气缸配得怎样由它们算出来（{@link Fits}）；千分尺、量规也在这里。
 */
@Module
public final class FitModule {
    private static final StreamCodec<ByteBuf, Size> SIZE_STREAM = StreamCodec.composite(ByteBufCodecs.VAR_INT, Size::spare, ByteBufCodecs.VAR_INT, Size::form, Size::new);

    /** 这件零件做成了什么尺寸。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Size>> SIZE = TRTRComponents.COMPONENTS.registerComponentType("size",
            builder -> builder.persistent(RecordCodecBuilder.create(instance -> instance.group(Codec.INT.optionalFieldOf("spare", 0).forGetter(Size::spare),
                    Codec.INT.fieldOf("form").forGetter(Size::form)).apply(instance, Size::new))).networkSynchronized(SIZE_STREAM));
    /** 这台机器是用哪些零件拼的。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ItemContainerContents>> BUILT_OF = TRTRComponents.COMPONENTS.registerComponentType("built_of",
            builder -> builder.persistent(ItemContainerContents.CODEC).networkSynchronized(ItemContainerContents.STREAM_CODEC));

    /** 铸件里的空洞和裂纹；没有的不写。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.trtr.process.Flaw>> FLAW = TRTRComponents.COMPONENTS.registerComponentType("flaw",
            builder -> builder.persistent(RecordCodecBuilder.create(instance -> instance.group(
                    Codec.INT.optionalFieldOf("shrink", 0).forGetter(com.trtr.process.Flaw::shrink), Codec.INT.optionalFieldOf("gas", 0).forGetter(com.trtr.process.Flaw::gas),
                    Codec.INT.optionalFieldOf("crack", 0).forGetter(com.trtr.process.Flaw::crack)).apply(instance, com.trtr.process.Flaw::new)))
                    .networkSynchronized(StreamCodec.composite(ByteBufCodecs.VAR_INT, com.trtr.process.Flaw::shrink, ByteBufCodecs.VAR_INT, com.trtr.process.Flaw::gas,
                            ByteBufCodecs.VAR_INT, com.trtr.process.Flaw::crack, com.trtr.process.Flaw::new)));

    /** 用过、锉过以后轴和轴瓦的样子；刚拼好的没有。 */
    public record Worn(double gap, double form, double journal, boolean seized, double thinned) {
        static final Codec<Worn> CODEC = RecordCodecBuilder.create(instance -> instance.group(Codec.DOUBLE.fieldOf("gap").forGetter(Worn::gap),
                Codec.DOUBLE.fieldOf("form").forGetter(Worn::form),
                Codec.DOUBLE.optionalFieldOf("journal", 0.0).forGetter(Worn::journal), Codec.BOOL.optionalFieldOf("seized", false).forGetter(Worn::seized),
                Codec.DOUBLE.optionalFieldOf("thinned", 0.0).forGetter(Worn::thinned)).apply(instance, Worn::new));
    }

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Worn>> WORN = TRTRComponents.COMPONENTS.registerComponentType("bearing_wear",
            builder -> builder.persistent(Worn.CODEC).networkSynchronized(ByteBufCodecs.fromCodec(Worn.CODEC)));

    /** 极限量规：通端塞得进、止端塞不进就是合格。装在机床上，出来的零件件件一样；带在身上，看提示就知道零件过不过。 */
    public static final DeferredItem<Item> LIMIT_GAUGE = TRTRItems.ITEMS.register("limit_gauge", () -> new Item(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<GaugeFiling>> GAUGE_FILING =
            TRTRRecipes.SERIALIZERS.register("gauge_filing", () -> new SimpleCraftingRecipeSerializer<>(GaugeFiling::new));

    /** 夹具：为哪一种零件做的。歪多少记在它的尺寸上。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<String>> HOLDS = TRTRComponents.COMPONENTS.registerComponentType("fixture",
            builder -> builder.persistent(Codec.STRING).networkSynchronized(ByteBufCodecs.STRING_UTF8));
    public static final DeferredItem<Item> FIXTURE = TRTRItems.ITEMS.register("fixture", () -> new Item(new Item.Properties().stacksTo(1)));
    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<FixtureRecipe>> FIXTURE_MAKING =
            TRTRRecipes.SERIALIZERS.register("fixture", () -> new SimpleCraftingRecipeSerializer<>(FixtureRecipe::new));
    public static final net.neoforged.neoforge.registries.DeferredBlock<TrialBenchBlock> TRIAL_BENCH = com.trtr.TRTRBlocks.BLOCKS.register("trial_bench",
            () -> new TrialBenchBlock(net.minecraft.world.level.block.state.BlockBehaviour.Properties.of().mapColor(net.minecraft.world.level.material.MapColor.WOOD)
                    .strength(2).sound(net.minecraft.world.level.block.SoundType.WOOD).noOcclusion()));
    public static final DeferredItem<net.minecraft.world.item.BlockItem> TRIAL_BENCH_ITEM = TRTRItems.ITEMS.registerSimpleBlockItem(TRIAL_BENCH);

    /**
     * 锉量规：一块熔炼过的钢轧的板，一点点锉出来；锉留下。手边有一副别的量规或者一把千分尺，就照着它锉，只差几微米；什么都没有，
     * 照钢尺和卡钳锉，差一张纸上下，从此这家厂的尺寸就是它的尺寸。
     */
    public static final class GaugeFiling extends ToolUseRecipe {
        /** 锉钢比锉熟铁费锉。 */
        private static final int WEAR = 8;
        /** 照卡钳锉出来差多少、照着母规锉差多少，微米，标准差；分度取到 5。 */
        private static final double BY_CALLIPERS = 50, COPIED = 4;

        private static boolean isMaster(ItemStack stack) {
            return stack.is(LIMIT_GAUGE.get()) || stack.is(com.trtr.knowledge.KnowledgeModule.MICROMETER.get());
        }

        private static ItemStack master(CraftingInput input) {
            return input.items().stream().filter(GaugeFiling::isMaster).findFirst().orElse(ItemStack.EMPTY);
        }

        @Override
        protected ItemStack[] parts(CraftingInput input) {
            if (input.items().stream().filter(GaugeFiling::isMaster).count() > 1) return null;
            return super.parts(CraftingInput.of(input.width(), input.height(), input.items().stream().map(stack -> isMaster(stack) ? ItemStack.EMPTY : stack).toList()));
        }

        @Override
        public net.minecraft.core.NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
            net.minecraft.core.NonNullList<ItemStack> left = super.getRemainingItems(input);
            for (int slot = 0; slot < input.size(); slot++) if (isMaster(input.getItem(slot))) left.set(slot, input.getItem(slot).copyWithCount(1));
            return left;
        }

        public GaugeFiling(CraftingBookCategory category) {
            super(category);
        }

        @Override protected boolean isTool(ItemStack stack) { return isFile(stack); }
        @Override protected boolean isWork(ItemStack stack) { return Workpieces.isPlate(stack) && IronworksModule.cleanSteel(stack); }
        @Override protected int wear() { return WEAR; }

        @Override
        public ItemStack assemble(CraftingInput input, HolderLookup.Provider registries) {
            ItemStack[] parts = parts(input);
            if (parts == null) return ItemStack.EMPTY;
            ItemStack gauge = new ItemStack(LIMIT_GAUGE.get());
            gauge.set(TRTRComponents.COMPOSITION.get(), com.trtr.component.Composition.of(com.trtr.component.Compositions.of(parts[1])));
            // How it turns out is settled by this very plate and this very file, so the grid shows what comes off the bench.
            double luck = Math.clamp(new java.util.Random(31L * ItemStack.hashItemAndComponents(parts[1]) + parts[0].getDamageValue()).nextGaussian(), -2, 2);
            ItemStack master = master(input);
            double off = master.isEmpty() ? BY_CALLIPERS * luck : Parts.deviation(master) + COPIED * luck;
            return Parts.sized(gauge, new Size((int) (5 * Math.round(off / 5)), Parts.size(gauge).form()));
        }

        @Override public RecipeSerializer<?> getSerializer() { return GAUGE_FILING.get(); }
    }

    public static void init(IEventBus modBus) {
        com.trtr.knowledge.InstrumentReach.registerItem(Instrument.LIMIT_GAUGE, stack -> stack.is(LIMIT_GAUGE.get()));
        Weights.register(machine -> {
            List<ItemStack> parts = Assembly.parts(machine);
            return parts.isEmpty() ? null : parts.stream().mapToDouble(Weights::kg).sum();
        });
        NeoForge.EVENT_BUS.addListener(ItemTooltipEvent.class, FitModule::tooltip);
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.RightClickBlock.class, FitModule::dismantle);
    }

    // ---- 看得出来的

    /** 加工面的样子：形状误差多大，刀纹就多粗。 */
    public static Component finish(double form) {
        return Component.translatable("sense.trtr.finish." + (form >= 1000 ? "cast" : form >= 150 ? "coarse" : form >= 40 ? "turned" : form >= 12 ? "fine" : "mirror"));
    }

    /** 手转一转就知道的松紧。worn 是这台机器旷到多大就不能用了。 */
    public static String feel(Fits.Running fit, double worn) {
        return fit.tight() <= 0 ? "stuck" : fit.play() >= worn ? "worn_out" : fit.tight() < Fits.EASY - 1 ? "tight"
                : fit.play() <= 2 * Fits.CLEARANCE ? "right" : fit.play() <= worn / 2 ? "loose" : "knocking";
    }

    /** 手边有千分尺的人读得到的毫米数，前面带分隔；没有返回空。 */
    public static Component millimetres(@Nullable Player viewer, String key, double microns) {
        String read = Senses.microns(viewer, microns);
        return read == null ? Component.empty() : Component.literal(" · ").append(Component.translatable("sense.trtr.mm." + key, read));
    }

    private static void tooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        Player player = event.getEntity();
        if (stack.is(LIMIT_GAUGE.get())) {
            event.getToolTip().add(Component.translatable("tooltip.trtr.limit_gauge").withStyle(ChatFormatting.GRAY));
            int off = Parts.size(stack).spare();
            String read = off == 0 ? null : Senses.microns(player, Math.abs(off));
            if (read != null) event.getToolTip().add(Component.translatable("sense.trtr.mm." + (off > 0 ? "gauge_over" : "gauge_under"), read).withStyle(ChatFormatting.DARK_AQUA));
        }
        if (stack.is(TRIAL_BENCH_ITEM.get())) event.getToolTip().add(Component.translatable("tooltip.trtr.trial_bench").withStyle(ChatFormatting.GRAY));
        if (stack.is(FIXTURE.get())) {
            event.getToolTip().add(Component.translatable("tooltip.trtr.fixture", held(stack) == null ? "?" : held(stack).getDescription()).append(millimetres(player, "fixture", Parts.size(stack).form()))
                    .withStyle(ChatFormatting.GRAY));
        }
        Feature feature = Parts.feature(stack);
        if (feature != null) {
            Size size = Parts.size(stack);
            MutableComponent line = finish(size.form()).copy().append(millimetres(player, "form", size.form()));
            if (feature.mates() && size.spare() != 0) {
                line.append(millimetres(player, (feature == Feature.JOURNAL ? "thick" : "small") + (size.spare() < 0 ? "_not" : ""), Math.abs(size.spare())));
            }
            event.getToolTip().add(line.withStyle(ChatFormatting.GRAY));
            if (feature.mates() && player != null && Descriptor.instruments(player).contains(Instrument.LIMIT_GAUGE)) {
                event.getToolTip().add(Component.translatable("tooltip.trtr.gauge." + verdict(size, Parts.spareOf(feature, carriedGauge(player)))).withStyle(ChatFormatting.DARK_AQUA));
            }
        }
        List<ItemStack> parts = Assembly.parts(stack);
        if (parts.isEmpty()) return;
        Worn worn = stack.get(WORN.get());
        Fits.Bearing fresh = Assembly.fresh(parts, 0);
        Fits.Running fit = worn != null ? new Fits.Running(worn.gap(), worn.form()) : fresh == null ? null : fresh.fit();
        if (fit != null) {
            event.getToolTip().add(Component.translatable("tooltip.trtr.fit.bearing", Component.translatable("sense.trtr.fit." + (worn != null && worn.seized() ? "seized" : feel(fit, Fits.WORN_OUT))))
                    .append(millimetres(player, "play", Math.max(0, fit.play()))).withStyle(ChatFormatting.GRAY));
        }
        double thin = Assembly.thinShaft(parts, worn == null ? 0 : worn.thinned());
        if (thin > MachineTools.TOLERANCE / 2) event.getToolTip().add(Component.translatable("sense.trtr.fit.thin_shaft").append(millimetres(player, "small", thin)).withStyle(ChatFormatting.GRAY));
        double bore = Assembly.cylinder(parts);
        if (bore > 0) event.getToolTip().add(Component.translatable("tooltip.trtr.fit.cylinder", finish(bore)).append(millimetres(player, "form", bore)).withStyle(ChatFormatting.GRAY));
        if (event.getFlags().hasShiftDown()) {
            for (ItemStack part : parts) event.getToolTip().add(Component.literal("  ").append(part.getHoverName()).append(" × " + part.getCount()).withStyle(ChatFormatting.DARK_GRAY));
        } else {
            event.getToolTip().add(Component.translatable("tooltip.trtr.fit.parts").withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    /** 量规怎么说：过；还有料，再切；小了，没救；形状不行，换准的机床。 */
    public static String verdict(Size size) {
        return verdict(size, 0);
    }

    /** 同上，量规自己偏了：照它合格的件，余量该是 nominal。 */
    public static String verdict(Size size, double nominal) {
        if (!MachineTools.passes(size.form(), 0)) return "crooked";
        double off = size.spare() - nominal;
        return off > MachineTools.TOLERANCE / 2 ? "full" : off < -MachineTools.TOLERANCE / 2 ? "under" : "passes";
    }

    /** 他身上那副量规偏了多少；没带是 0。 */
    private static double carriedGauge(Player player) {
        net.minecraft.world.Container carried = com.trtr.haulage.Carried.of(player);
        for (int slot = 0; slot < carried.getContainerSize(); slot++) if (carried.getItem(slot).is(LIMIT_GAUGE.get())) return Parts.deviation(carried.getItem(slot));
        return 0;
    }

    /** 这副夹具是夹什么零件用的；空白的返回 null。 */
    @Nullable
    public static Item held(ItemStack fixture) {
        String part = fixture.get(HOLDS.get());
        return part == null ? null : net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.ResourceLocation.tryParse(part)).orElse(null);
    }

    // ---- 锉、换瓦、拆

    public static boolean isFile(ItemStack stack) {
        return stack.is(ToolKind.FILE.tool());
    }

    /** 换上这副瓦，machine 的轴是不是比现在好：抱死的、磨穿的换了能转，旷的换了旷得少。没记用料的机器，换上去的总是新瓦。 */
    public static boolean betters(MechanicalBlockEntity machine, ItemStack seat) {
        Fits.Bearing bearing = machine.bearing();
        if (bearing == null || Parts.feature(seat) != Feature.SEAT) return false;
        List<ItemStack> parts = Assembly.parts(machine);
        double now = bearing.fit().play(), then = parts.isEmpty() ? Parts.size(seat).form() / 2.0 + Fits.CLEARANCE - Parts.size(seat).spare() : Assembly.refitted(parts, bearing, seat).play();
        return then < machine.wornOut() && (bearing.stuck() || now >= machine.wornOut() || then <= 0.8 * now);
    }

    /**
     * 停着的机器上轴承的活：锉一把，或者换一副瓦。换瓦要先把轴承拆开，装上去的轴还没正、没上油（{@link com.trtr.power.Journal}）。
     * 返回要对玩家说的话；这件东西在这台机器上没有这样的用处返回 null。没记用料的机器换瓦由 Journal 管。
     */
    @Nullable
    public static Component mend(MechanicalBlockEntity machine, Player player, InteractionHand hand, ItemStack held) {
        boolean file = isFile(held), seat = Parts.feature(held) == Feature.SEAT;
        if (!file && !seat) return null;
        Fits.Bearing bearing = machine.bearing();
        if (bearing == null) return file ? Component.translatable("message.trtr.fit.nothing_to_file") : null;
        List<ItemStack> parts = Assembly.parts(machine);
        if (seat && parts.isEmpty()) return null;
        if (seat && !betters(machine, held)) {
            if (machine.wants(held)) return null; // on a grinder it may have come to be ground
            boolean wide = Parts.size(held).spare() < -(bearing.journal() - bearing.thinned()) - Fits.CLEARANCE;
            return Component.translatable("message.trtr.fit." + (wide ? "too_wide" : "no_better"));
        }
        if (machine.speed() > 0) return Component.translatable("message.trtr.fit.stop_first");
        int needed = Assembly.bushings(parts);
        if (seat && held.getCount() < needed && !player.hasInfiniteMaterials()) return Component.translatable("message.trtr.fit.needs_more", needed);
        if (seat && !machine.apart()) return Component.translatable("message.trtr.bearing.open_first");
        if (file) {
            if (!bearing.file()) return Component.translatable("message.trtr.fit." + (bearing.fit().play() > 3 * Fits.CLEARANCE ? "file_loose" : "file_easy"));
            held.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
            player.causeFoodExhaustion(com.trtr.process.Muscle.exhaustion(100, com.trtr.process.Muscle.Limb.ARMS)); // a dozen pushes of five or ten kilograms
            machine.level().playSound(null, machine.getBlockPos(), SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.4F, 1.6F);
        } else {
            Fits.Bearing fitted = new Fits.Bearing(Assembly.refitted(parts, bearing, held), bearing.journal() - bearing.thinned(), Parts.hardness(held), bearing.kelvin());
            List<ItemStack> filings = new java.util.ArrayList<>(), used = Assembly.used(parts, bearing, filings), rebuilt = new java.util.ArrayList<>(used);
            rebuilt.removeIf(part -> Parts.feature(part) == Feature.SEAT);
            rebuilt.add(held.copyWithCount(needed));
            boolean rolls = held.is(com.trtr.power.Journal.ROLLING);
            held.consume(needed, player);
            Assembly.rebuild(machine, rebuilt);
            machine.refit(fitted);
            for (ItemStack part : used) if (Parts.feature(part) == Feature.SEAT) com.trtr.crafting.KnappingMenu.give(player, part);
            filings.forEach(dust -> com.trtr.crafting.KnappingMenu.give(player, dust));
            machine.journal().closed(rolls);
            machine.level().playSound(null, machine.getBlockPos(), SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.6F, 1.0F);
        }
        machine.setChanged();
        if (!file) return machine.journal().fitted();
        return Component.translatable("sense.trtr.fit." + machine.bearingFeel()).append(millimetres(player, "play", Math.max(0, machine.bearing().fit().play())));
    }

    /** 拿着锤子潜行右键：把机器拆成零件，拼它的时候用了什么就拆出什么。 */
    private static void dismantle(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        ItemStack hammer = event.getItemStack();
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        if (!player.isSecondaryUseActive() || !ForgeAnvilBlock.isHammer(hammer) || !player.mayBuild()) return;
        BlockEntity machine = level.getBlockEntity(pos);
        boolean mechanical = machine instanceof MechanicalBlockEntity;
        if (machine == null || !mechanical && !machine.components().has(BUILT_OF.get())) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide()));
        if (level.isClientSide() || !level.mayInteract(player, pos)) return;
        Fits.Bearing bearing = mechanical ? ((MechanicalBlockEntity) machine).bearing() : null;
        List<ItemStack> parts = Assembly.takenApart(level, machine, bearing);
        if (parts.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.trtr.fit.not_apart"), true);
            return;
        }
        level.playSound(null, pos, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.4F, 1.4F);
        level.destroyBlock(pos, false, player); // what was fitted to it and what was inside drop on their own
        for (ItemStack part : parts) Block.popResource(level, pos, part);
        if (mechanical) ((MechanicalBlockEntity) machine).journal().remains().forEach(brass -> Block.popResource(level, pos, brass));
        hammer.hurtAndBreak(1, player, LivingEntity.getSlotForHand(event.getHand()));
    }

    private FitModule() {}
}
