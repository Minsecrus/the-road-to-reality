package com.trtr.forge;

import java.util.List;

import com.trtr.TRTR;
import com.trtr.block.BellowsBlock;
import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.IronProperties.Treatment;
import com.trtr.component.Compositions;
import com.trtr.forge.ForgeComponents.BoxState;
import com.trtr.forge.ForgeComponents.Stock;
import com.trtr.process.Carburising;
import com.trtr.process.Carburising.Profile;
import com.trtr.process.Forging.State;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/** 锻造模块的事件：风箱吹锻炉、蹲下定形、物品提示、冷脆。 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class ForgeEvents {
    /** 蹲下拿锤右键砧：定形。原版在蹲下且手里有物品时不调用方块的交互，所以从事件接。 */
    @SubscribeEvent
    public static void onSneakStrike(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        Level level = event.getLevel();
        if (!player.isSecondaryUseActive() || !ForgeAnvilBlock.isHammer(event.getItemStack())
                || !(level.getBlockState(event.getPos()).getBlock() instanceof ForgeAnvilBlock)) {
            return;
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide()));
        if (!level.isClientSide()) {
            ForgeAnvilBlock.hammer(level, event.getPos(), player, event.getHand(), event.getHitVec());
        }
    }

    /** 冷脆（docs/017）：含磷高的铁在会下雪的地方用，每次有 (1 − τ) ÷ 10 的概率直接断裂。 */
    @SubscribeEvent
    public static void onColdBreak(BlockEvent.BreakEvent event) {
        Player player = event.getPlayer();
        if (player == null || player.isCreative() || !(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        ItemStack tool = player.getMainHandItem();
        if (!Workpieces.isIronTool(tool) || !coldTest.test(level, event.getPos())) {
            return;
        }
        // 只有磷那一项算冷脆（docs/017）：不含磷的钢回火得再脆，也不会因为天冷断掉。
        double chance = IronProperties.coldBreakChance(IronProperties.coldShortFactor(
                IronProperties.metalWeightPercent(Compositions.of(tool), com.trtr.chem.Element.P)));
        if (chance > 0 && level.getRandom().nextDouble() < chance) {
            tool.hurtAndBreak(tool.getMaxDamage(), player, EquipmentSlot.MAINHAND);
            player.displayClientMessage(Component.translatable("message.trtr.forge.cold_short"), true);
        }
    }

    private static String number(double value) {
        return String.format(java.util.Locale.ROOT, "%.2f", value);
    }

    @SubscribeEvent
    public static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        List<Component> lines = event.getToolTip();
        if (!id.getNamespace().equals(TRTR.MODID)) {
            if (event.getEntity() != null) heat(stack, lines, event.getEntity().level().getGameTime()); // 原版的铜锭、金锭也从坩埚里出来
            return;
        }
        String hint = hintOf(stack, id.getPath());
        if (hint != null) {
            lines.add(Component.translatable("tooltip.trtr.forge." + hint).withStyle(ChatFormatting.GRAY));
        }
        long now = event.getEntity() == null ? 0 : event.getEntity().level().getGameTime();
        if (TongsItem.isTongs(stack)) {
            ItemStack held = TongsItem.held(stack);
            if (!held.isEmpty()) {
                lines.add(Component.translatable("tooltip.trtr.forge.holding", held.getHoverName()).withStyle(ChatFormatting.YELLOW));
                describe(held, lines, now, event.getFlags().hasShiftDown());
            }
            return;
        }
        if (stack.getItem() instanceof CarburisingBoxItem && CarburisingBoxItem.isPacked(stack)) {
            BoxState box = CarburisingBoxItem.state(stack);
            lines.add(Component.translatable("tooltip.trtr.forge.holding", CarburisingBoxItem.contents(stack).getHoverName())
                    .withStyle(ChatFormatting.YELLOW));
            lines.add(Component.translatable("tooltip.trtr.forge.soak." + Carburising.depth(
                    Carburising.effectiveSeconds(box.seconds(), box.catalyst())).key()).withStyle(ChatFormatting.GOLD));
            if (box.leaked() > 0) {
                lines.add(Component.translatable("tooltip.trtr.forge.soak.leaked").withStyle(ChatFormatting.RED));
            }
            return;
        }
        boolean cast = stack.getItem() instanceof TreatedPart && IronProperties.carbonPercent(Compositions.of(stack)) >= 2; // a gear of cast iron
        if (!cast && Workpieces.isPiece(stack) || Workpieces.isIronTool(stack)) {
            describe(stack, lines, now, event.getFlags().hasShiftDown());
        } else if (stack.has(ForgeComponents.TEMPERATURE.get())) {
            heat(stack, lines, now);
        }
    }

    /** 铸件、渣、生铁还烫着：发红的报火色，不红了只说烫手。 */
    private static void heat(ItemStack stack, List<Component> lines, long now) {
        double temperature = Workpieces.temperature(stack, now);
        Heat.FireColor color = Heat.FireColor.of(temperature);
        if (Workpieces.tooHotToTouch(temperature)) {
            lines.add((color == Heat.FireColor.NONE ? Component.translatable("tooltip.trtr.forge.hot")
                    : Component.translatable("fire.trtr." + color.key())).withStyle(ChatFormatting.RED));
        }
    }

    private static String hintOf(ItemStack stack, String path) {
        if (ToolKind.ofHead(stack) != null) return "tool_head";
        if (TongsItem.isTongs(stack)) return "tongs";
        return switch (path) {
            case "iron_bloom", "wrought_iron_bar", "iron_plate", "iron_scrap", "forge_hearth", "stone_anvil", "iron_anvil",
                    "quench_oil", "forging_hammer", "punch", "carburising_box", "iron_saw", "iron_file" -> path;
            default -> null;
        };
    }

    /** 别的模块的铁件（板甲、锁子甲）也给同样的几行。 */
    public static void describe(ItemTooltipEvent event) {
        describe(event.getItemStack(), event.getToolTip(), event.getEntity() == null ? 0 : event.getEntity().level().getGameTime(), event.getFlags().hasShiftDown());
    }

    /** 一件铁件的提示：火色与温区、淬火回火、断口描述、锻打状态；按住 Shift 给数值。 */
    private static void describe(ItemStack stack, List<Component> lines, long now, boolean shift) {
        double temperature = Workpieces.temperature(stack, now);
        Heat.FireColor color = Heat.FireColor.of(temperature);
        if (color != Heat.FireColor.NONE) {
            lines.add(Component.translatable("tooltip.trtr.forge.glow", Component.translatable("fire.trtr." + color.key()),
                    Component.translatable("tooltip.trtr.forge.zone." + Workpieces.zone(stack, now).key()))
                    .withStyle(ChatFormatting.RED));
        } else if (Workpieces.tooHotToTouch(temperature)) {
            lines.add(Component.translatable("tooltip.trtr.forge.hot").withStyle(ChatFormatting.RED));
        }
        Treatment treatment = Workpieces.treatment(stack);
        if (treatment.hardened()) {
            var steel = Compositions.of(stack);
            String temper = com.trtr.chem.AlloySteel.isManganese(steel) ? com.trtr.chem.AlloySteel.waterToughened(steel, treatment) ? "toughened" : "embrittled"
                    : com.trtr.chem.AlloySteel.secondaryHardened(steel, treatment) ? "secondary" : com.trtr.chem.AlloySteel.effective(steel, treatment).temper().key();
            lines.add(Component.translatable("tooltip.trtr.forge.quenched",
                    Component.translatable("quench.trtr." + treatment.quench().key()),
                    Component.translatable("temper.trtr." + temper)).withStyle(ChatFormatting.AQUA));
        }
        lines.add(Component.translatable("tooltip.trtr.iron." + Workpieces.appearance(stack)).withStyle(ChatFormatting.GOLD));
        // Copper left behind under the scale shows once the piece has been worked red.
        if (!Workpieces.isBar(stack) && !Workpieces.isBloom(stack) && com.trtr.process.Residuals.copperExcess(Compositions.of(stack)) > 0) {
            lines.add(Component.translatable("tooltip.trtr.iron.coppery").withStyle(ChatFormatting.GOLD));
        }
        Profile profile = Workpieces.carbon(stack);
        if (profile.blister()) {
            lines.add(Component.translatable("tooltip.trtr.forge.blister").withStyle(ChatFormatting.GOLD));
        }
        Stock stock = Workpieces.stock(stack);
        if (stock.bars() > 1) {
            lines.add(Component.translatable(stock.loose() ? "tooltip.trtr.forge.pile" : "tooltip.trtr.forge.billet", stock.bars())
                    .withStyle(ChatFormatting.GRAY));
        }
        State state = Workpieces.state(stack);
        if (!state.isZero()) {
            lines.add(Component.translatable("tooltip.trtr.forge.state", state.length(), state.section(), state.bend(),
                    state.holes()).withStyle(ChatFormatting.GRAY));
        }
        int worked = Compositions.workHardening(stack);
        if (worked > 0) {
            lines.add(Component.translatable("tooltip.trtr.work_hardening", worked, IronProperties.COLD_WORK_LIMIT)
                    .withStyle(ChatFormatting.GRAY));
        }
        if (shift && !Workpieces.isBloom(stack) && !stack.is(ForgeModule.IRON_SCRAP.get())) {
            net.minecraft.network.chat.MutableComponent uses = Component.empty();
            double surface = Workpieces.hardness(stack), core = surface - IronProperties.hardness(profile.surface(), treatment, worked) + IronProperties.hardness(profile.core(), treatment, worked);
            for (com.trtr.process.SteelUse use : com.trtr.process.SteelUse.values()) {
                if (!use.suits(surface, core, Workpieces.toughness(stack, false), treatment.hardened(), profile.mean())) continue;
                if (!uses.getSiblings().isEmpty()) uses.append(Component.translatable("steel_use.trtr.and"));
                uses.append(Component.translatable("steel_use.trtr." + use.key()));
            }
            if (!uses.getSiblings().isEmpty()) lines.add(Component.translatable("tooltip.trtr.steel.good_for", uses).withStyle(ChatFormatting.DARK_AQUA));
        }
        if (shift) {
            // docs/022：含碳、夹渣的数值要显微镜在手边或化验过；否则凭火花和锉刀估个大概。
            if (!com.trtr.knowledge.Descriptor.assayed(stack) && !com.trtr.knowledge.Descriptor
                    .instruments(com.trtr.knowledge.Descriptor.viewer()).contains(com.trtr.process.Instrument.MICROSCOPE)) {
                lines.add(Component.translatable("tooltip.trtr.forge.estimate",
                        String.format(java.util.Locale.ROOT, "%.1f", Math.round(profile.surface() * 5) / 5.0),
                        String.valueOf(Math.round(Workpieces.hardness(stack)))).withStyle(ChatFormatting.DARK_AQUA));
                return;
            }
            lines.add(Component.translatable("tooltip.trtr.forge.numbers", number(profile.surface()), number(profile.core()),
                    String.format(java.util.Locale.ROOT, "%.1f", Workpieces.slag(stack)),
                    String.format(java.util.Locale.ROOT, "%.1f", Workpieces.hardness(stack)))
                    .withStyle(ChatFormatting.DARK_AQUA));
        }
    }

    private ForgeEvents() {}

    // —— 气候接缝（compat-world）：默认只看群系，季节模组接入时由 com.trtr.compat 换掉 ——

    private static volatile java.util.function.BiPredicate<Level, BlockPos> coldTest =
            (level, pos) -> level.getBiome(pos).value().coldEnoughToSnow(pos);

    /** 扩展点：冷脆生效的判据（默认：群系冷到会下雪）。 */
    public static void setColdTest(java.util.function.BiPredicate<Level, BlockPos> test) {
        coldTest = java.util.Objects.requireNonNull(test);
    }
}
