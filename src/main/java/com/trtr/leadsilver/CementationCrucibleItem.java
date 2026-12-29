package com.trtr.leadsilver;

import java.util.ArrayList;
import java.util.List;

import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.chem.Heat;
import com.trtr.chem.LeadAlloys;
import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.crafting.KnappingMenu;
import com.trtr.process.Cementation;
import com.trtr.process.KilnRules;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 渗锌坩埚（docs/013 M3d 渗锌法）：合成格里把铜锭、炉甘石（或焙烧过的氧化锌）、木炭装进坩埚泥封；
 * 放进陶窑烧到 1220 K 以上保温一轮，锌蒸气溶进铜；拿在手里右键敲开，得黄铜锭、残渣和坩埚。
 * 封着的料就是物品的成分组件。
 */
public class CementationCrucibleItem extends Item {
    public CementationCrucibleItem(Properties properties) {
        super(properties);
    }

    public static ItemStack packed(Mixture charge) {
        return Compositions.with(LeadSilverModule.CEMENTATION_CRUCIBLE.get(), charge.atTemperature(Heat.AMBIENT_K));
    }

    /** 陶窑规则：烧到锌能还原的温度，成分变成烧成后的样子；烧过一轮再烧不再变。 */
    public static final KilnRecipes.Rule KILN_RULE = new KilnRecipes.Rule() {
        @Override
        public boolean accepts(ItemStack stack) {
            return stack.is(LeadSilverModule.CEMENTATION_CRUCIBLE.get()) && stack.has(TRTRComponents.COMPOSITION.get());
        }

        @Override
        public ItemStack result(ItemStack stack, double temperatureK) {
            Mixture before = Compositions.of(stack);
            Mixture after = Cementation.fire(before, temperatureK).contents();
            if (KilnRules.sameComposition(before, after)) {
                return null;
            }
            ItemStack fired = stack.copy();
            fired.set(TRTRComponents.COMPOSITION.get(), Composition.of(after));
            return fired;
        }
    };

    /** 敞开后的东西：整锭的黄铜锭（每锭 10 mol），零头和没渗上锌的铜成粗铜，其余成渣，外加坩埚。 */
    public static List<ItemStack> opened(ItemStack crucible) {
        Mixture contents = Compositions.of(crucible);
        Mixture metal = contents.filter(Cementation::isMetal);
        Mixture residue = contents.filter(substance -> !Cementation.isMetal(substance));
        List<ItemStack> out = new ArrayList<>();
        double total = metal.totalMoles();
        if (total > 1e-9) {
            boolean brass = LeadAlloys.classify(metal) == LeadAlloys.Cast.BRASS;
            int ingots = brass ? (int) Math.floor(total / Compositions.INGOT_MOL + 1e-6) : 0;
            for (int i = 0; i < ingots; i++) {
                out.add(Compositions.with(LeadSilverModule.BRASS_INGOT.get(), metal.scaled(Compositions.INGOT_MOL / total)));
            }
            double rest = total - ingots * Compositions.INGOT_MOL;
            if (rest > 1e-6) {
                out.add(Compositions.with(TRTRItems.CRUDE_COPPER.get(), metal.scaled(rest / total)));
            }
        }
        if (residue.totalMoles() > 1e-9) {
            out.add(Compositions.with(TRTRItems.SLAG.get(), residue));
        }
        out.add(new ItemStack(TRTRItems.CRUCIBLE.get()));
        return out;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack crucible = player.getItemInHand(hand);
        if (!crucible.has(TRTRComponents.COMPOSITION.get())) {
            return InteractionResultHolder.pass(crucible);
        }
        if (level.isClientSide()) {
            return InteractionResultHolder.success(crucible);
        }
        List<ItemStack> contents = opened(crucible);
        boolean brass = contents.stream().anyMatch(stack -> stack.is(LeadSilverModule.BRASS_INGOT.get()));
        crucible.consume(1, player);
        contents.forEach(stack -> KnappingMenu.give(player, stack));
        level.playSound(null, player.blockPosition(), SoundEvents.DECORATED_POT_SHATTER, SoundSource.PLAYERS, 0.6F, 1.2F);
        player.displayClientMessage(Component.translatable(brass ? "message.trtr.cementation.brass"
                : "message.trtr.cementation.no_brass"), true);
        return InteractionResultHolder.consume(player.getItemInHand(hand));
    }
}
