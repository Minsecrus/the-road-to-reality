package com.trtr.circuit;

import com.trtr.chem.FluidReactions;
import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.Solubility;
import com.trtr.chem.Solution;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.VesselBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * 印刷板的蚀刻：覆铜板上用沥青漆画好线，泡进三氯化铁，没盖住的铜化掉，留下的就是线。1936 年 Eisler 这样做出第一台印刷电路的收音机。
 *
 * <pre>Cu + 2 FeCl3 → CuCl2 + 2 FeCl2</pre>
 *
 * 三氯化铁由铁锈溶在盐酸里得来；用乏的蚀液通氯气又变回来，投铁屑能把铜收回来。
 */
public final class Etching {
    public static final Substance FERRIC_CHLORIDE = TRTRSubstances.defineIfAbsent("ferric_chloride", "FeCl3", 580, 589, 0x8a5a1e, 2.9);
    public static final Substance FERROUS_CHLORIDE = TRTRSubstances.defineIfAbsent("ferrous_chloride", "FeCl2", 950, 1296, 0x9cc49a, 3.16);

    private static final Reaction.Condition AQUEOUS = new Reaction.Condition(273, 373, null);
    public static final Reaction COPPER_ETCHING = Reaction.of("copper_etching").condition(AQUEOUS)
            .reactant(TRTRSubstances.COPPER, 1).reactant(FERRIC_CHLORIDE, 2)
            .product(FluidSubstances.CUPRIC_CHLORIDE, 1).product(FERROUS_CHLORIDE, 2).build();
    public static final Reaction RUST_IN_HYDROCHLORIC = Reaction.of("rust_in_hydrochloric").condition(AQUEOUS)
            .reactant(TRTRSubstances.HEMATITE, 1).reactant(FluidSubstances.HYDROCHLORIC_ACID, 6)
            .product(FERRIC_CHLORIDE, 2).product(TRTRSubstances.WATER, 3).build();
    public static final Reaction ETCHANT_REVIVED = Reaction.of("etchant_revived").condition(AQUEOUS)
            .reactant(FERROUS_CHLORIDE, 2).reactant(FluidSubstances.CHLORINE, 1).product(FERRIC_CHLORIDE, 2).build();
    public static final Reaction ETCHANT_STRIPPED = Reaction.of("etchant_stripped").condition(AQUEOUS)
            .reactant(TRTRSubstances.IRON, 1).reactant(FluidSubstances.CUPRIC_CHLORIDE, 1)
            .product(FERROUS_CHLORIDE, 1).product(TRTRSubstances.COPPER, 1).build();

    /** 一块板 150 cm²，铜箔 35 μm 厚，化掉八成。 */
    public static final double COPPER_MOL = 150 * 0.0035 * 8.96 / 63.55 * 0.8;
    /** 稀到这个浓度以下就啃不动了，mol/L。平常配成 2～3。 */
    public static final double WEAKEST = 0.5;

    static void register() {
        // g per 100 g of water at 293 K and 373 K (CRC Handbook).
        if (!Solubility.isSoluble(FERRIC_CHLORIDE)) Solubility.register(FERRIC_CHLORIDE, 92, 536, true);
        if (!Solubility.isSoluble(FERROUS_CHLORIDE)) Solubility.register(FERROUS_CHLORIDE, 62.5, 95);
        FluidReactions.append(COPPER_ETCHING);
        FluidReactions.append(RUST_IN_HYDROCHLORIC);
        FluidReactions.append(ETCHANT_REVIVED);
        FluidReactions.append(ETCHANT_STRIPPED);
    }

    /** 拿着描好线的覆铜板右键一口装着三氯化铁的容器：能蚀几块蚀几块。 */
    static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        ItemStack held = event.getItemStack();
        if (!held.is(CircuitModule.COPPER_CLAD_BOARD.get()) || !(event.getLevel().getBlockEntity(event.getPos()) instanceof VesselBlockEntity vessel)) return;
        if (!event.getLevel().isClientSide()) {
            Component said = etch(event.getLevel(), event.getPos(), vessel, held, event.getEntity());
            event.getEntity().displayClientMessage(said, true);
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide()));
    }

    public static Component etch(Level level, BlockPos pos, VesselBlockEntity vessel, ItemStack held, Player player) {
        Board board = Board.of(held);
        if (board.wires().isEmpty()) return Component.translatable("message.trtr.circuit.etch_blank");
        Solution bath = vessel.solution();
        if (bath.concentration(FERRIC_CHLORIDE) < WEAKEST) return Component.translatable("message.trtr.circuit.etch_weak");
        int count = Math.min(held.getCount(), (int) Math.floor(bath.solutes().amountOf(FERRIC_CHLORIDE) / (2 * COPPER_MOL)));
        if (count <= 0) return Component.translatable("message.trtr.circuit.etch_weak");
        double copper = count * COPPER_MOL;
        Mixture solutes = bath.solutes().plus(FERRIC_CHLORIDE, -2 * copper).plus(FERROUS_CHLORIDE, 2 * copper).plus(FluidSubstances.CUPRIC_CHLORIDE, copper);
        vessel.setSolution(bath.withSolutes(solutes));
        ItemStack made = new ItemStack(CircuitModule.PRINTED_BOARD.get(), count);
        made.set(CircuitModule.BOARD.get(), new Board(Board.Kind.PRINTED, board.volts(), java.util.List.of(), board.wires()));
        held.shrink(count);
        KnappingMenu.give(player, made);
        level.playSound(null, pos, SoundEvents.BREWING_STAND_BREW, SoundSource.BLOCKS, 0.5F, 1.2F);
        com.trtr.integration.ProgressLinks.near(level, pos, "radio/printed_circuit");
        return Component.translatable("message.trtr.circuit.etched", count);
    }

    private Etching() {}
}
