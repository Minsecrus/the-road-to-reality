package com.trtr.chemworks;

import java.util.List;

import com.trtr.block.FirewoodStackBlock;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.CementRules;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceModel;
import com.trtr.process.MechanicalPower;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * 水泥回转窑（docs/014 M4b 水泥、018 炉窑谱系）：机械负载 600 W，要烧到 1700 K 以上才出熟料。
 * 窑筒由动力网络带着转；转得慢，废气预热生料就少，窑温上不去。火温用通用炉窑模型。
 * 三个格位：生料、熟料、燃料；右键投料、加燃料、火把点火，空手取货，也接漏斗。
 */
public class CementKilnBlockEntity extends MechanicalBlockEntity implements IItemHandler {
    public static final int MEAL = 0;
    public static final int OUTPUT = 1;
    public static final int FUEL = 2;

    private final FurnaceModel furnace = new FurnaceModel();
    private final com.trtr.heat.Flue flue = new com.trtr.heat.Flue();
    private ItemStack meal = ItemStack.EMPTY;
    private ItemStack output = ItemStack.EMPTY;
    private ItemStack fuel = ItemStack.EMPTY;
    private double progress;

    public CementKilnBlockEntity(BlockPos pos, BlockState state) {
        super(ChemWorksModule.CEMENT_KILN_ENTITY.get(), pos, state);
    }

    public double temperature() {
        return furnace.temperature();
    }

    public boolean isLit() {
        return furnace.isLit();
    }

    /** 点着以后窑筒要一直转。 */
    /** 窑筒一分钟才转一两圈，接慢轴。 */
    @Override
    public double ratedSpeed() {
        return com.trtr.process.Shafting.MILL;
    }

    @Override
    public double demandWatts() {
        return furnace.isLit() ? CementRules.KILN_WATTS : 0;
    }

    private static boolean isMeal(ItemStack stack) {
        return stack.is(ChemWorksModule.CEMENT_RAW_MEAL.get());
    }

    private void feedFire() {
        if (furnace.fuelCount() > 0 || fuel.isEmpty()) {
            return;
        }
        FurnaceFuel kind = FurnaceBlockEntity.fuelOf(fuel);
        if (kind != null && furnace.addFuel(kind, CementRules.kilnParams(1))) {
            fuel.shrink(1);
            if (fuel.isEmpty()) fuel = ItemStack.EMPTY;
        }
    }

    public boolean ignite() {
        feedFire();
        if (!furnace.ignite()) {
            return false;
        }
        setChanged();
        return true;
    }

    private boolean outputRoom() {
        return output.isEmpty() || output.getCount() < output.getMaxStackSize();
    }

    @Override
    protected void work(double ratio) {
        if (furnace.isLit()) {
            feedFire();
        }
        furnace.step(CementRules.kilnParams(ratio).withAmbient(com.trtr.fluid.Atmosphere.ambientK(level, worldPosition)), false);
        if (level instanceof ServerLevel out) flue.second(out, worldPosition, furnace.flueGas());
        boolean burning = ratio > 0 && !meal.isEmpty() && outputRoom()
                && CementRules.makesClinker(Compositions.of(meal), furnace.temperature());
        if (burning) {
            double[] step = MechanicalPower.advance(progress, ratio, CementRules.KILN_SECONDS);
            progress = step[0];
            for (int i = 0; i < (int) step[1] && !meal.isEmpty() && outputRoom(); i++) {
                discharge();
            }
        } else if (meal.isEmpty()) {
            progress = 0;
        }
        if (furnace.isLit() && level instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.LARGE_SMOKE, worldPosition.getX() + 0.5, worldPosition.getY() + 1.05,
                    worldPosition.getZ() + 0.5, 1, 0.1, 0.02, 0.1, 0.01);
        }
        setChanged();
    }

    private void discharge() {
        Mixture burnt = CementRules.burn(Compositions.of(meal), furnace.temperature());
        ItemStack clinker = Compositions.with(ChemWorksModule.CEMENT_CLINKER.get(), burnt);
        if (output.isEmpty()) {
            output = clinker;
        } else if (ItemStack.isSameItemSameComponents(output, clinker)) {
            output.grow(1);
        } else {
            return; // a different batch: wait until the first one is taken out
        }
        meal.shrink(1);
        if (meal.isEmpty()) meal = ItemStack.EMPTY;
    }

    @Override
    public boolean wants(ItemStack held) {
        return isMeal(held) || FirewoodStackBlock.isTorch(held) || FurnaceBlockEntity.fuelOf(held) != null;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (FirewoodStackBlock.isTorch(held)) {
            if (ignite()) {
                level.playSound(null, worldPosition, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.8F, 1.0F);
            }
        } else {
            int moved = held.getCount() - insertItem(isMeal(held) ? MEAL : FUEL, held, false).getCount();
            held.shrink(moved);
        }
        player.displayClientMessage(status(), true);
    }

    @Override
    public void useEmpty(Player player) {
        if (!output.isEmpty()) {
            KnappingMenu.give(player, output);
            output = ItemStack.EMPTY;
            setChanged();
        }
        player.displayClientMessage(status(), true);
    }

    @Override
    public Component status() {
        if (networkRefused()) {
            return super.status();
        }
        return Component.translatable("message.trtr.cement_kiln",
                Component.translatable("fire.trtr." + Heat.FireColor.of(furnace.temperature()).key()),
                Math.round(ratio() * 100), fuel.getCount() + furnace.fuelCount(), meal.getCount(), output.getCount());
    }

    @Override
    public void dropContents() {
        List.of(meal, output, fuel).forEach(this::drop);
        meal = ItemStack.EMPTY;
        output = ItemStack.EMPTY;
        fuel = ItemStack.EMPTY;
    }

    // —— IItemHandler ——

    @Override
    public int getSlots() {
        return 3;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return slot == MEAL ? meal : slot == OUTPUT ? output : fuel;
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (stack.isEmpty() || !isItemValid(slot, stack)) return stack;
        ItemStack present = getStackInSlot(slot);
        if (!present.isEmpty() && !ItemStack.isSameItemSameComponents(present, stack)) return stack;
        int moved = Math.min(stack.getCount(), stack.getMaxStackSize() - present.getCount());
        if (moved <= 0) return stack;
        if (!simulate) {
            ItemStack next = stack.copyWithCount(present.getCount() + moved);
            if (slot == MEAL) meal = next; else fuel = next;
            setChanged();
        }
        return stack.copyWithCount(stack.getCount() - moved);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (slot != OUTPUT || output.isEmpty() || amount <= 0) return ItemStack.EMPTY;
        int moved = Math.min(amount, output.getCount());
        ItemStack taken = output.copyWithCount(moved);
        if (!simulate) {
            output.shrink(moved);
            if (output.isEmpty()) output = ItemStack.EMPTY;
            setChanged();
        }
        return taken;
    }

    @Override
    public int getSlotLimit(int slot) {
        return 64;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return slot == MEAL ? isMeal(stack) : slot == FUEL && FurnaceBlockEntity.fuelOf(stack) != null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!meal.isEmpty()) tag.put("meal", meal.save(registries));
        if (!output.isEmpty()) tag.put("output", output.save(registries));
        if (!fuel.isEmpty()) tag.put("fuel", fuel.save(registries));
        tag.putDouble("progress", progress);
        tag.putDouble("temperature", furnace.temperature());
        tag.putBoolean("lit", furnace.isLit());
        tag.putDouble("left", furnace.left());
        if (furnace.burning() != null) tag.putString("burning", furnace.burning().id());
        furnace.fuelBed().keySet().stream().findFirst().ifPresent(kind -> tag.putString("next_fuel", kind.id()));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        meal = ItemStack.parseOptional(registries, tag.getCompound("meal"));
        output = ItemStack.parseOptional(registries, tag.getCompound("output"));
        fuel = ItemStack.parseOptional(registries, tag.getCompound("fuel"));
        progress = tag.getDouble("progress");
        FurnaceFuel burning = tag.contains("burning") ? FurnaceFuel.byId(tag.getString("burning")) : null;
        double temperature = tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K;
        if (tag.contains("left")) furnace.restore(temperature, burning, tag.getDouble("left"), tag.getBoolean("lit"), 0.0, 0);
        else furnace.restore(temperature, burning, tag.getInt("burn_left"), tag.getBoolean("lit"), 0, 0);
        FurnaceFuel next = tag.contains("next_fuel") ? FurnaceFuel.byId(tag.getString("next_fuel")) : null;
        if (next != null) furnace.setFuel(next, 1);
    }
}
