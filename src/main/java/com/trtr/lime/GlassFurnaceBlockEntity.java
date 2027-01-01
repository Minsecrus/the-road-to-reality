package com.trtr.lime;

import com.trtr.chem.LimeChemistry;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.multiblock.MasonryScan;
import com.trtr.multiblock.MasonryScanner;
import com.trtr.multiblock.MultiblockCoreBlockEntity;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceParams;
import com.trtr.process.GlassRules;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 玻璃窑（docs/013 玻璃）：自由砌筑的窑室，核心是窑口。配合料按成分装入坩埚（160 mol），
 * 在窑温下反应成硅酸盐；到了该种玻璃的熔制温度并澄清 30 秒后，用吹管挑料。
 */
public class GlassFurnaceBlockEntity extends MultiblockCoreBlockEntity implements FurnaceStation {
    private int fined;
    private int ash;

    public GlassFurnaceBlockEntity(BlockPos pos, BlockState state) {
        super(LimeModule.GLASS_FURNACE_ENTITY.get(), pos, state);
    }

    @Override
    protected MasonryScanner.Options scanOptions() {
        return MasonryScanner.Options.shaft();
    }

    @Override
    protected FurnaceParams paramsFor(MasonryScan scan, FurnaceParams.Builder fromGeometry) {
        return fromGeometry.blast(true).air(FurnaceParams.EXCESS_AIR_MOL, FurnaceParams.EXCESS_AIR_MOL)
                .reactions(LimeChemistry.glassRegistry()).contentsCapacity(GlassRules.POT_CAPACITY_MOL).build();
    }

    @Override
    protected FurnaceParams idleParams() {
        return FurnaceParams.builder().contentsCapacity(GlassRules.POT_CAPACITY_MOL).build();
    }

    @Override
    protected void process() {
        fined = GlassRules.fining(furnace.contents(), furnace.temperature())
                ? Math.min(GlassRules.FINING_SECONDS, fined + 1) : 0;
        for (FurnaceFuel wood : new FurnaceFuel[] {FurnaceFuel.FIREWOOD, FurnaceFuel.GREEN_FIREWOOD}) {
            while (furnace.burntCount(wood) >= com.trtr.process.LimeRules.FIREWOOD_PER_ASH) {
                furnace.takeBurnt(wood, com.trtr.process.LimeRules.FIREWOOD_PER_ASH);
                ash++;
            }
        }
        furnace.takeBurnt(FurnaceFuel.CHARCOAL, Integer.MAX_VALUE);
    }

    public Mixture glass() {
        return furnace.contents();
    }

    /** 玻璃液已经澄清，可以挑料。 */
    public boolean ready() {
        return fined >= GlassRules.FINING_SECONDS && furnace.contents().totalMoles() + 1e-6 >= GlassRules.GATHER_MOL;
    }

    public boolean charge(ItemStack stack) {
        Mixture charge = Compositions.of(stack);
        if (!GlassRules.chargeable(charge) || !furnace.charge(charge, params())) {
            return false;
        }
        fined = 0;
        setChanged();
        return true;
    }

    /** 挑一份料；调用前先用 ready 判断。 */
    public Mixture gather() {
        setChanged();
        // The dregs left after the last full gather go with it, so the pot can be emptied.
        double left = furnace.contents().totalMoles() - GlassRules.GATHER_MOL;
        return furnace.take(left < GlassRules.GATHER_MOL / 4 ? Double.MAX_VALUE : GlassRules.GATHER_MOL);
    }

    @Override
    public boolean accepts(ItemStack stack) {
        return stack.is(LimeModule.BLOWPIPE.get()) || GlassRules.chargeable(Compositions.of(stack));
    }

    @Override
    public boolean useItem(ItemStack stack, Player player, InteractionHand hand) {
        if (stack.is(LimeModule.BLOWPIPE.get())) {
            if (BlowpipeItem.hasGather(stack) || !ready()) {
                return false;
            }
            BlowpipeItem.setGather(stack, gather());
            return true;
        }
        if (!charge(stack)) {
            return false;
        }
        stack.consume(1, player);
        return true;
    }

    @Override
    public void useEmpty(Player player) {
        if (ash > 0) {
            com.trtr.crafting.KnappingMenu.give(player, new ItemStack(LimeModule.WOOD_ASH.get(), ash));
            ash = 0;
            setChanged();
        }
    }

    @Override
    public Component status() {
        if (!structureValid()) {
            return structureStatus();
        }
        Mixture glass = furnace.contents();
        Component pot;
        if (glass.isEmpty()) {
            pot = Component.translatable("message.trtr.glass_pot_empty");
        } else if (ready()) {
            pot = Component.translatable("message.trtr.glass_pot_ready",
                    (int) Math.floor(glass.totalMoles() / GlassRules.GATHER_MOL + 1e-6),
                    Component.translatable("glass.trtr.type." + GlassRules.type(glass).key()),
                    Component.translatable("glass.trtr.color." + GlassRules.color(glass).key()));
        } else {
            pot = Component.translatable("message.trtr.glass_pot_melting",
                    Component.translatable("glass.trtr.type." + GlassRules.type(glass).key()));
        }
        return Component.translatable("message.trtr.glass_furnace_status", fireColorText(), fuelCount(), pot, structureStatus());
    }

    @Override
    protected void spill() {
        Mixture rest = furnace.dump();
        fined = 0;
        if (!rest.isEmpty()) {
            drop(Compositions.with(LimeModule.GLASS_BATCH.get(), rest));
        }
    }

    @Override
    public void dropContents() {
        spill();
        drop(new ItemStack(LimeModule.WOOD_ASH.get(), ash));
        ash = 0;
        dropFuel();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("fined", fined);
        tag.putInt("ash", ash);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        fined = tag.getInt("fined");
        ash = tag.getInt("ash");
    }
}
