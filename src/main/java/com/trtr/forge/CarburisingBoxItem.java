package com.trtr.forge;

import java.util.List;

import com.trtr.crafting.KilnRecipes;
import com.trtr.crafting.KnappingMenu;
import com.trtr.forge.ForgeComponents.BoxState;
import com.trtr.process.Carburising;
import com.trtr.process.Carburising.Profile;
import com.trtr.process.KilnRules;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;

/**
 * 渗碳盒（docs/013 M3c 渗碳）：合成格里把一件熟铁、一块木炭（可再加骨粉）装进陶盒泥封；
 * 放进陶窑，窑温 ≥ 1200 K 时每保温满 30 秒记一次；拿在手里右键敲开，按累计保温时间得到含碳分布。
 */
public class CarburisingBoxItem extends Item {
    public CarburisingBoxItem(Properties properties) {
        super(properties);
    }

    public static boolean isPacked(ItemStack box) {
        return box.getItem() instanceof CarburisingBoxItem && !contents(box).isEmpty();
    }

    public static ItemStack contents(ItemStack box) {
        return box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyOne();
    }

    public static BoxState state(ItemStack box) {
        return box.getOrDefault(ForgeComponents.CARBURISING.get(), new BoxState(0, false));
    }

    /** 能装盒渗碳的东西：单条铁条、铁板、工具头。 */
    public static boolean carburisable(ItemStack stack) {
        if (Workpieces.isBar(stack)) {
            return Workpieces.stock(stack).bars() == 1 && Workpieces.state(stack).isZero();
        }
        return Workpieces.isPlate(stack) || ToolKind.ofHead(stack) != null;
    }

    public static ItemStack pack(ItemStack piece, boolean catalyst) {
        ItemStack inside = piece.copyWithCount(1);
        inside.remove(ForgeComponents.TEMPERATURE.get());
        ItemStack box = new ItemStack(ForgeModule.CARBURISING_BOX.get());
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(inside)));
        box.set(ForgeComponents.CARBURISING.get(), new BoxState(0, catalyst));
        return box;
    }

    /** 在炉里捂到这么多秒，芯子的晶粒就粗了。 */
    private static final int COARSENED = 300;

    /** 敲开后的工件：含碳分布按原含碳量与累计保温时间算；表面超过 1.7% 则开裂成碎铁。 */
    public static ItemStack unpacked(ItemStack box) {
        ItemStack piece = contents(box);
        BoxState state = state(box);
        if (piece.isEmpty() || state.seconds() <= 0) {
            return piece;
        }
        Profile before = Workpieces.carbon(piece);
        Profile after = Carburising.carburise(before.mean(), state.seconds(), state.catalyst());
        if (state.leaked() > 0) {
            // 盒子漏了气：炭烧光，表面脱碳，一部分铁烧成氧化皮（docs/013 渗碳）。
            after = Carburising.leaked(after, before.mean(), state.leaked());
            Workpieces.setComposition(piece, com.trtr.component.Compositions.of(piece).scaled(Carburising.metalLeft(state.leaked())));
        }
        if (after.cracked()) {
            Workpieces.setCarbon(piece, after);
            return Workpieces.scrap(piece);
        }
        Workpieces.setCarbon(piece, after);
        // Minutes on end at a yellow heat: the case is made, and the grain of the core has grown. Reheating it to quench it mends that.
        Workpieces.setTreatment(piece, state.seconds() >= COARSENED ? com.trtr.chem.IronProperties.Treatment.OVERHEATED : com.trtr.chem.IronProperties.Treatment.NONE);
        Workpieces.setWorkHardening(piece, 0);
        return piece;
    }

    /** 陶窑规则：装好的盒子在 1200 K 以上每保温一轮（30 秒），进度加 30 秒。 */
    public static final KilnRecipes.Rule KILN_RULE = new KilnRecipes.Rule() {
        @Override
        public boolean accepts(ItemStack stack) {
            return isPacked(stack);
        }

        @Override
        public ItemStack result(ItemStack stack, double temperatureK) {
            if (temperatureK < Carburising.SOAK_K) {
                return null;
            }
            BoxState state = state(stack);
            ItemStack soaked = stack.copy();
            boolean leaking = state.leaked() > 0 || !Carburising.sealHolds(temperatureK);
            soaked.set(ForgeComponents.CARBURISING.get(), leaking
                    ? new BoxState(state.seconds(), state.catalyst(), state.leaked() + KilnRules.SOAK_SECONDS)
                    : new BoxState(state.seconds() + KilnRules.SOAK_SECONDS, state.catalyst()));
            return soaked;
        }
    };

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack box = player.getItemInHand(hand);
        if (!isPacked(box)) {
            return InteractionResultHolder.pass(box);
        }
        if (level.isClientSide()) {
            return InteractionResultHolder.success(box);
        }
        ItemStack piece = unpacked(box);
        box.consume(1, player);
        KnappingMenu.give(player, piece);
        if (!player.hasInfiniteMaterials()) {
            KnappingMenu.give(player, new ItemStack(ForgeModule.CARBURISING_BOX.get()));
        }
        level.playSound(null, player.blockPosition(), SoundEvents.DECORATED_POT_SHATTER, SoundSource.PLAYERS, 0.6F, 1.2F);
        player.displayClientMessage(Component.translatable(piece.is(ForgeModule.IRON_SCRAP.get())
                ? "message.trtr.forge.carburised_cracked" : "message.trtr.forge.carburised"), true);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }
}
