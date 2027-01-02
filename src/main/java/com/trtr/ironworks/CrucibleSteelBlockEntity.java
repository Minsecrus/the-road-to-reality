package com.trtr.ironworks;

import java.util.Locale;

import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.component.MixtureNbt;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.Atmosphere;
import com.trtr.lime.FurnaceStation;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceParams;
import com.trtr.process.Steelmaking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 坩埚钢炉（docs/014）：焦炭炉里坐一只耐火坩埚，要 1850 K：焦炭 + 鼓风 + 炉顶五节以上的烟囱。
 * 装泡钢或熟铁，配生铁调碳，至多 3 锭当量；熔透一分钟后成分均匀、渣浮起撇掉，空手取出钢锭。
 */
public class CrucibleSteelBlockEntity extends FurnaceBlockEntity implements FurnaceStation, com.trtr.steel.SteelBath {
    public static final double CAPACITY_FE_MOL = Steelmaking.CRUCIBLE_INGOTS * Steelmaking.INGOT_FE_MOL;

    private Mixture charge = Mixture.empty(Heat.AMBIENT_K);
    private int soak;

    public CrucibleSteelBlockEntity(BlockPos pos, BlockState state) {
        super(IronworksModule.CRUCIBLE_STEEL_ENTITY.get(), pos, state);
    }

    private int chimney() {
        int count = 0;
        if (level == null) return 0;
        BlockPos.MutableBlockPos cursor = worldPosition.mutable().move(0, 1, 0);
        while (level.getBlockState(cursor).is(Atmosphere.CHIMNEY)) {
            count++;
            cursor.move(0, 1, 0);
        }
        return count;
    }

    @Override
    public FurnaceParams params() {
        return FurnaceParams.builder().stack(chimney()).blast(true).build();
    }

    @Override
    protected boolean isOpen() {
        return false;
    }

    public Mixture charge() {
        return charge;
    }

    public boolean melted() {
        return soak >= Steelmaking.CRUCIBLE_SECONDS;
    }

    @Override
    public Mixture bath() {
        return charge;
    }

    @Override
    public double bathK() {
        return furnace.temperature();
    }

    @Override
    public boolean fluid() {
        return melted();
    }

    public boolean add(Mixture piece) {
        if (melted() || !com.trtr.steel.Scrap.fits(charge, piece, CAPACITY_FE_MOL)) {
            return false;
        }
        charge = charge.plusAll(piece);
        soak = 0;
        setChanged();
        return true;
    }

    @Override
    protected com.trtr.chem.Mixture ware() {
        return charge;
    }

    @Override
    protected void process() {
        furnace.takeBurnt(FurnaceFuel.COKE, Integer.MAX_VALUE);
        furnace.takeBurnt(FurnaceFuel.COAL, Integer.MAX_VALUE);
        if (!charge.isEmpty() && !melted() && furnace.temperature() >= Steelmaking.CRUCIBLE_MIN_K) {
            soak++;
            charge = com.trtr.steel.Scrap.fume(level, worldPosition, charge);
        }
    }

    @Override
    public Component refusal(ItemStack stack) {
        return com.trtr.steel.Scrap.refusal(stack);
    }

    @Override
    public boolean accepts(ItemStack stack) {
        return com.trtr.steel.Scrap.charge(stack) != null || stack.is(IronworksModule.SAMPLING_SPOON.get());
    }

    @Override
    public boolean useItem(ItemStack stack, Player player, InteractionHand hand) {
        if (stack.is(IronworksModule.SAMPLING_SPOON.get())) {
            charge = Samples.scoop(player, this, charge, Steelmaking.crucibleMelt(charge), melted());
            setChanged();
            return true;
        }
        Mixture piece = com.trtr.steel.Scrap.charge(stack);
        if (piece != null && add(piece)) {
            stack.consume(1, player);
            return true;
        }
        return false;
    }

    /** 取出：熔透了是钢锭；没熔透原样倒不出来，只能等。 */
    public java.util.List<ItemStack> takeSteel() {
        if (!melted() || level == null) return java.util.List.of();
        java.util.List<ItemStack> bars = new java.util.ArrayList<>(IronworksModule.steelBars(Steelmaking.crucibleMelt(charge), 1400, level.getGameTime(), ambientK()));
        bars.addAll(IronworksModule.slagPieces(charge.filter(IronProperties::isSlag), furnace.temperature(), level, worldPosition)); // 浮在面上撇出来的
        charge = Mixture.empty(Heat.AMBIENT_K);
        soak = 0;
        setChanged();
        return bars;
    }

    @Override
    public void useEmpty(Player player) {
        takeSteel().forEach(bar -> KnappingMenu.give(player, bar));
    }

    @Override
    public Component status() {
        return Component.translatable("message.trtr.crucible_steel.status", fireColorText(),
                fuelCount(), String.format(Locale.ROOT, "%.1f", IronProperties.ironMol(charge) / Steelmaking.INGOT_FE_MOL),
                Component.translatable("sense.trtr.crucible." + (charge.isEmpty() ? "empty" : melted() ? "quiet" : soak > 0 ? "melting" : "solid")),
                Math.max(0, Steelmaking.CRUCIBLE_SECONDS - soak));
    }

    @Override
    public void dropContents() {
        // an unmelted charge comes back as scrap of the same make-up
        if (level != null) IronworksModule.skulls(charge).forEach(this::drop);
        charge = Mixture.empty(Heat.AMBIENT_K);
        dropFuel();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("charge", MixtureNbt.write(charge));
        tag.putInt("soak", soak);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        charge = MixtureNbt.read(tag.getCompound("charge"));
        soak = tag.getInt("soak");
    }
}
