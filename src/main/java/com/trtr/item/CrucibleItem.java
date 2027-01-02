package com.trtr.item;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.chem.Element;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Substance;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.Atmosphere;
import com.trtr.forge.ForgeComponents;
import com.trtr.forge.Workpieces;
import com.trtr.handwork.Sherds;
import com.trtr.life.Protection;
import com.trtr.process.Crucible;
import com.trtr.process.FurnaceModel;
import com.trtr.process.FurnaceParams;
import com.trtr.process.SensoryCues;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * 独立坩埚（docs/056 第三步）：可以带着料、余温、化过多少金属和冷热次数离炉、换炉、进陶窑或直接浇铸。
 * 全新、空着、凉透的坩埚照常叠成 16 只、照常进配方；一旦装了料、受过冷热或还烫着，就单占一格并记下 {@link CrucibleData}，
 * 余温沿用 {@link ForgeComponents#TEMPERATURE}，和铁件、铸件走同一套冷却与烫手规则。
 */
public class CrucibleItem extends Item {
    public record CrucibleData(Composition contents, double onceMolten, int heats, int life, boolean hot) {
        public static final Codec<CrucibleData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Composition.CODEC.optionalFieldOf("contents", Composition.of(Mixture.empty(Heat.AMBIENT_K))).forGetter(CrucibleData::contents),
                Codec.DOUBLE.optionalFieldOf("once_molten", 0.0).forGetter(CrucibleData::onceMolten),
                Codec.INT.optionalFieldOf("heats", 0).forGetter(CrucibleData::heats),
                Codec.INT.optionalFieldOf("life", Crucible.HEATS).forGetter(CrucibleData::life),
                Codec.BOOL.optionalFieldOf("hot", false).forGetter(CrucibleData::hot)
        ).apply(instance, CrucibleData::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, CrucibleData> STREAM_CODEC = StreamCodec.composite(
                Composition.STREAM_CODEC, CrucibleData::contents,
                ByteBufCodecs.DOUBLE, CrucibleData::onceMolten,
                ByteBufCodecs.VAR_INT, CrucibleData::heats,
                ByteBufCodecs.VAR_INT, CrucibleData::life,
                ByteBufCodecs.BOOL, CrucibleData::hot,
                CrucibleData::new);

        public boolean cracked() {
            return heats >= Math.max(1, life);
        }

        public int heatsLeft() {
            return Math.max(0, Math.max(1, life) - heats);
        }
    }

    public record KilnStep(ItemStack stack, boolean crackedNow, Mixture noxiousFumes) {}

    public CrucibleItem(Properties properties) {
        super(properties);
    }

    public static Crucible.State stateOf(ItemStack stack, long gameTime, double ambientK) {
        CrucibleData data = stack.get(TRTRComponents.CRUCIBLE_STATE.get());
        double tempK = stack.has(ForgeComponents.TEMPERATURE.get()) ? Workpieces.temperature(stack, gameTime) : ambientK;
        if (data == null) {
            return new Crucible.State(Mixture.empty(Heat.AMBIENT_K), tempK, 0, 0, CrucibleFurnaceBlockEntity.lifeOf(stack), false);
        }
        return new Crucible.State(data.contents().toMixture(), tempK, data.onceMolten(), data.heats(), Math.max(1, data.life()), data.hot());
    }

    /** 把 {@link Crucible.State} 写回物品。空、未磨损、未热着时摘掉组件恢复堆叠；其余单占一格并记温度。 */
    public static void writeState(ItemStack stack, Crucible.State state, @Nullable Level level, @Nullable BlockPos pos) {
        boolean pristine = state.contents().isEmpty() && state.onceMolten() <= 1e-9 && state.heats() <= 0 && !state.hot()
                && state.temperatureK() <= Heat.AMBIENT_K + 1;
        if (pristine) {
            stack.remove(TRTRComponents.CRUCIBLE_STATE.get());
            stack.remove(ForgeComponents.TEMPERATURE.get());
            stack.set(DataComponents.MAX_STACK_SIZE, stack.getItem().getDefaultMaxStackSize());
            return;
        }
        stack.set(TRTRComponents.CRUCIBLE_STATE.get(), new CrucibleData(
                Composition.of(state.contents().withoutGases()), state.onceMolten(), state.heats(), Math.max(1, state.life()), state.hot()));
        stack.set(DataComponents.MAX_STACK_SIZE, 1);
        if (level != null && pos != null) {
            Workpieces.hot(stack, state.temperatureK(), level, pos);
        } else {
            Workpieces.setTemperature(stack, state.temperatureK(), 0, Heat.AMBIENT_K);
        }
    }

    public static boolean isEmpty(ItemStack stack) {
        CrucibleData data = stack.get(TRTRComponents.CRUCIBLE_STATE.get());
        return data == null || data.contents().toMixture().isEmpty();
    }

    public static boolean isCracked(ItemStack stack) {
        CrucibleData data = stack.get(TRTRComponents.CRUCIBLE_STATE.get());
        return data != null && data.cracked();
    }

    /** 装了料、还没裂的坩埚：能放进陶窑一起烧。空坩埚不收，免得烧出来的成品又被漏斗塞回去。 */
    public static boolean isCharged(ItemStack stack) {
        return stack.is(TRTRItems.CRUCIBLE.get()) && !isEmpty(stack) && !isCracked(stack);
    }

    public static boolean isMolten(ItemStack stack, long gameTime, double ambientK) {
        if (!stack.is(TRTRItems.CRUCIBLE.get()) || isCracked(stack)) return false;
        Crucible.State state = stateOf(stack, gameTime, ambientK);
        Crucible pot = new Crucible();
        pot.restore(state);
        return pot.molten(state.temperatureK());
    }

    /** 往这只手里或地上的坩埚里装一份料；装不下或裂了返回 false。 */
    public static boolean charge(ItemStack potStack, ItemStack ingredient, @Nullable Level level, @Nullable BlockPos pos) {
        if (!potStack.is(TRTRItems.CRUCIBLE.get()) || isCracked(potStack) || !CrucibleFurnaceBlockEntity.chargeable(ingredient)) {
            return false;
        }
        long time = level == null ? 0 : level.getGameTime();
        double ambient = level != null && pos != null ? Atmosphere.ambientK(level, pos) : Heat.AMBIENT_K;
        Crucible.State state = stateOf(potStack, time, ambient);
        Crucible pot = new Crucible();
        pot.restore(state);
        if (!pot.add(CrucibleFurnaceBlockEntity.chargeOf(ingredient))) {
            return false;
        }
        writeState(potStack, pot.state(state.temperatureK()), level, pos);
        return true;
    }

    /**
     * 坩埚在陶窑里过一秒（docs/056 P16）：与坩埚炉走同一份 {@link Crucible} 和 {@link FurnaceModel} 反应与热震磨损。
     * 陶窑里坩埚合着口（隔绝直接吹风），窑温、时间和气氛一致时结果与坩埚炉一致。
     */
    public static KilnStep stepInKiln(ItemStack stack, double tierK, @Nullable Level level, @Nullable BlockPos pos) {
        long time = level == null ? 0 : level.getGameTime();
        double ambient = level != null && pos != null ? Atmosphere.ambientK(level, pos) : Heat.AMBIENT_K;
        Crucible.State before = stateOf(stack, time, ambient);
        if (before.heats() >= before.life()) {
            ItemStack copy = stack.copy();
            writeState(copy, new Crucible.State(before.contents(), tierK, before.onceMolten(), before.heats(), before.life(), before.hot()), level, pos);
            return new KilnStep(copy, false, Mixture.empty(Heat.AMBIENT_K));
        }
        FurnaceModel model = new FurnaceModel();
        Crucible pot = new Crucible(model);
        pot.restore(before);
        model.react(FurnaceParams.crucibleFurnace(), tierK, false);
        boolean crackedNow = pot.second(tierK);
        Mixture fumes = model.offGas().filter(CrucibleItem::noxious);
        ItemStack after = stack.copy();
        writeState(after, pot.state(tierK), level, pos);
        return new KilnStep(after, crackedNow, fumes);
    }

    private static boolean noxious(Substance gas) {
        var atoms = gas.formula().atoms().keySet();
        return atoms.contains(Element.S) || atoms.contains(Element.HG);
    }

    /** 端着热坩埚往另一只手里的陶范浇铸；返回是否接管了这次右键。钳子夹着热坩埚也能调这里。 */
    public static boolean tryPour(ItemStack potStack, ItemStack moldStack, Player player, InteractionHand moldHand, Level level) {
        TRTRItems.CastShape shape = TRTRItems.CastShape.ofMold(moldStack);
        if (shape == null || !potStack.is(TRTRItems.CRUCIBLE.get())) return false;
        if (isCracked(potStack)) {
            player.displayClientMessage(Component.translatable("message.trtr.crucible_cracked"), true);
            return true;
        }
        double ambient = Atmosphere.ambientK(level, player.blockPosition());
        Crucible.State state = stateOf(potStack, level.getGameTime(), ambient);
        Crucible pot = new Crucible();
        pot.restore(state);
        if (!pot.molten(state.temperatureK())) {
            player.displayClientMessage(Component.translatable("message.trtr.not_molten"), true);
            return true;
        }
        if (!pot.canPour(state.temperatureK(), shape.metalMol())) {
            player.displayClientMessage(Component.translatable("message.trtr.not_enough_metal"), true);
            return true;
        }
        Mixture poured = pot.pour(shape.metalMol());
        writeState(potStack, pot.state(state.temperatureK()), level, player.blockPosition());
        ItemStack cast = CrucibleFurnaceBlockEntity.castItem(shape, poured, state.temperatureK(), level, player.blockPosition());
        Sherds.wearMold(moldStack, player, moldHand);
        KnappingMenu.give(player, cast);
        level.playSound(null, player.blockPosition(), SoundEvents.BUCKET_EMPTY_LAVA, SoundSource.PLAYERS, 0.7F, 1.2F);
        Protection.hotWork(player);
        return true;
    }

    /** 炉外凉下来同样记一次冷热循环（同一本账）。 */
    public static boolean settleThermalCycle(ItemStack stack, long gameTime, double ambientK, @Nullable Level level, @Nullable BlockPos pos) {
        CrucibleData data = stack.get(TRTRComponents.CRUCIBLE_STATE.get());
        if (data == null || !data.hot()) return false;
        double temp = stack.has(ForgeComponents.TEMPERATURE.get()) ? Workpieces.temperature(stack, gameTime) : ambientK;
        if (temp >= Crucible.COLD_K) return false;
        int nextHeats = data.cracked() ? data.heats() : data.heats() + 1;
        boolean crackedNow = !data.cracked() && nextHeats >= Math.max(1, data.life());
        Crucible.State next = new Crucible.State(data.contents().toMixture(), temp, data.onceMolten(), nextHeats, data.life(), false);
        writeState(stack, next, level, pos);
        if (crackedNow && level != null && pos != null) {
            level.playSound(null, pos, SoundEvents.DECORATED_POT_SHATTER, SoundSource.BLOCKS, 0.8F, 0.8F);
        }
        return true;
    }

    @Override
    public void inventoryTick(ItemStack stack, Level level, Entity entity, int slotId, boolean isSelected) {
        if (!level.isClientSide() && entity.tickCount % 20 == 0 && stack.has(TRTRComponents.CRUCIBLE_STATE.get())) {
            settleThermalCycle(stack, level.getGameTime(), Atmosphere.ambientK(level, entity.blockPosition()), level, entity.blockPosition());
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        InteractionHand otherHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack other = player.getItemInHand(otherHand);
        if (other.isEmpty()) return InteractionResultHolder.pass(held);
        if (TRTRItems.CastShape.ofMold(other) != null && held.getCount() == 1 && !isEmpty(held)) {
            if (level.isClientSide()) return InteractionResultHolder.success(held);
            tryPour(held, other, player, otherHand, level);
            return InteractionResultHolder.consume(held);
        }
        if (CrucibleFurnaceBlockEntity.chargeable(other)) {
            if (level.isClientSide()) return InteractionResultHolder.success(held);
            if (isCracked(held)) {
                player.displayClientMessage(Component.translatable("message.trtr.crucible_cracked"), true);
                return InteractionResultHolder.consume(held);
            }
            ItemStack pot = held.getCount() > 1 ? held.split(1) : held;
            ItemStack one = other.copyWithCount(1);
            if (!charge(pot, one, level, player.blockPosition())) {
                if (pot != held) held.grow(1);
                player.displayClientMessage(Component.translatable("message.trtr.crucible_full"), true);
                return InteractionResultHolder.consume(held);
            }
            other.consume(1, player);
            if (TRTRItems.CastShape.ofTool(one) != null && !player.hasInfiniteMaterials()) {
                KnappingMenu.give(player, new ItemStack(net.minecraft.world.item.Items.STICK));
            }
            if (pot != held) KnappingMenu.give(player, pot);
            level.playSound(null, player.blockPosition(), SoundEvents.GRAVEL_PLACE, SoundSource.PLAYERS, 0.6F, 1.1F);
            return InteractionResultHolder.consume(player.getItemInHand(hand));
        }
        return InteractionResultHolder.pass(held);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        CrucibleData data = stack.get(TRTRComponents.CRUCIBLE_STATE.get());
        if (data == null && !stack.has(ForgeComponents.TEMPERATURE.get())) return;
        Level level = context.level();
        long time = level == null ? 0 : level.getGameTime();
        Crucible.State state = stateOf(stack, time, Heat.AMBIENT_K);
        Crucible pot = new Crucible();
        pot.restore(state);
        if (pot.cracked()) {
            lines.add(Component.translatable("message.trtr.crucible_cracked").withStyle(ChatFormatting.DARK_RED));
        } else if (pot.isEmpty()) {
            lines.add(Component.translatable("message.trtr.crucible_empty").withStyle(ChatFormatting.GRAY));
        } else if (pot.molten(state.temperatureK())) {
            lines.add(CrucibleFurnaceBlockEntity.moltenText(pot.metal(), pot.pourable() / Compositions.INGOT_MOL).copy().withStyle(ChatFormatting.GOLD));
        } else if (pot.frozen(state.temperatureK())) {
            lines.add(Component.translatable("tooltip.trtr.crucible.frozen").withStyle(ChatFormatting.YELLOW));
        } else {
            lines.add(Component.translatable("message.trtr.crucible_solid").withStyle(ChatFormatting.GRAY));
        }
        if (stack.has(ForgeComponents.TEMPERATURE.get()) && state.temperatureK() > Heat.AMBIENT_K + 20) {
            SensoryCues.Glow glow = SensoryCues.Glow.of(state.temperatureK());
            lines.add(Component.translatable("tooltip.trtr.crucible.temp",
                    Component.translatable("fire.trtr." + glow.key()), Math.round(state.temperatureK())).withStyle(ChatFormatting.RED));
        }
        if (!pot.cracked() && data != null && (data.heats() > 0 || data.life() != Crucible.HEATS)) {
            lines.add(Component.translatable("tooltip.trtr.crucible.life", pot.heatsLeft(), data.life())
                    .withStyle(pot.heatsLeft() <= 5 ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY));
        }
    }
}
