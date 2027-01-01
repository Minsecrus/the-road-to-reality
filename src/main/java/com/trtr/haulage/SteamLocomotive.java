package com.trtr.haulage;

import java.util.Locale;

import com.trtr.block.FirewoodStackBlock;
import com.trtr.fluid.WaterPails;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.SteamRules;
import com.trtr.process.SteamRules.Boiler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * 蒸汽机车：锅炉和蒸汽机用 {@link SteamRules} 的同一套规则（熟铁锅炉、高压机）。
 * 煤加进煤斗（右键或漏斗），水桶加水，火把点火；别的见 {@link Locomotive}。
 */
public final class SteamLocomotive extends Locomotive {
    public static final int BUNKER = 4;

    private Boiler boiler = new Boiler(SteamRules.BoilerTier.WROUGHT_IRON);
    private final com.trtr.heat.Flue flue = new com.trtr.heat.Flue();
    private final ItemStackHandler bunker = new ItemStackHandler(BUNKER) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return FurnaceBlockEntity.fuelOf(stack) != null;
        }
    };
    /** 漏斗只往煤斗里加，不从里面掏。 */
    private final IItemHandler hopperSide = new IItemHandler() {
        @Override public int getSlots() { return BUNKER; }
        @Override public ItemStack getStackInSlot(int slot) { return bunker.getStackInSlot(slot); }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return bunker.insertItem(slot, stack, simulate); }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }
        @Override public int getSlotLimit(int slot) { return bunker.getSlotLimit(slot); }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return bunker.isItemValid(slot, stack); }
    };
    private boolean steam;

    public SteamLocomotive(EntityType<? extends SteamLocomotive> type, Level level) {
        super(type, level);
    }

    /** 摆在 pos 这格轨道上的一辆新机车，车头朝 yaw 那一头；还没加进世界。 */
    public static SteamLocomotive onRail(ServerLevel level, BlockPos pos, float yaw) {
        SteamLocomotive engine = new SteamLocomotive(HaulageModule.STEAM_LOCOMOTIVE.get(), level);
        engine.placeOn(level, pos, yaw);
        engine.boiler.setSafetyValve(true);
        return engine;
    }

    public Boiler boiler() { return boiler; }
    public ItemStackHandler bunker() { return bunker; }
    public IItemHandler hopperSide() { return hopperSide; }

    @Override
    protected boolean live() {
        return boiler.lit();
    }

    @Override
    protected boolean pulling() {
        return steam;
    }

    @Override
    protected double watts() {
        return SteamRules.Engine.HIGH_PRESSURE.watts();
    }

    @Override
    protected boolean serve(Player player, InteractionHand hand, ItemStack held) {
        if (FirewoodStackBlock.isTorch(held)) {
            stoke();
            if (boiler.ignite()) playSound(SoundEvents.FLINTANDSTEEL_USE, 0.8F, 1.0F);
        } else if (WaterPails.full(held)) {
            if (boiler.addWater(WaterPails.BUCKET_MB, true) > 0 && !player.hasInfiniteMaterials()) {
                player.setItemInHand(hand, WaterPails.emptied(held));
            }
        } else if (FurnaceBlockEntity.fuelOf(held) != null) {
            ItemStack left = held.copy();
            for (int slot = 0; slot < BUNKER; slot++) left = bunker.insertItem(slot, left, false);
            if (!player.hasInfiniteMaterials()) player.setItemInHand(hand, left);
        } else {
            return false;
        }
        return true;
    }

    @Override
    public Component status() {
        int fuel = 0;
        for (int slot = 0; slot < BUNKER; slot++) fuel += bunker.getStackInSlot(slot).getCount();
        String gear = regulator() > 0 ? "forward" : regulator() < 0 ? "reverse" : "shut";
        return Component.translatable("message.trtr.locomotive.status",
                Component.translatable(boiler.lit() ? "message.trtr.boiler.fired" : "message.trtr.boiler.cold"),
                com.trtr.knowledge.Senses.atmText(level(), boiler.gaugeAtm(), boiler.tier().ratedGaugeAtm()), String.format(Locale.ROOT, "%.0f", boiler.waterFraction() * 100), fuel,
                Component.translatable("message.trtr.locomotive." + gear));
    }

    @Override
    protected void smoke() {
        Vec3 stack = position().add(front().scale(0.75));
        level().addParticle(ParticleTypes.LARGE_SMOKE, stack.x, stack.y + 1.6, stack.z, 0, 0.05, 0);
    }

    @Override
    protected void puff() {
        playSound(SoundEvents.FIRE_EXTINGUISH, 0.15F, 0.6F);
    }

    /** 锅炉的一秒：司炉从煤斗里添煤；快烧干时易熔塞先化，火自己灭掉，不会炸。 */
    @Override
    protected void second() {
        if (boiler.lit()) stoke();
        boiler.step(com.trtr.fluid.Atmosphere.ambientK(level(), blockPosition()));
        if (level() instanceof net.minecraft.server.level.ServerLevel server) flue.second(server, blockPosition().above(2), boiler.flueGas());
        steam = boiler.canDrive(SteamRules.Engine.HIGH_PRESSURE);
        if (steam && regulator() != 0) {
            boiler.draw(SteamRules.Engine.HIGH_PRESSURE, Math.max(0.05, workJoules / SteamRules.Engine.HIGH_PRESSURE.watts()));
        }
        workJoules = 0;
        if (boiler.lit() && boiler.waterMb() <= 1e-6) {
            boiler.extinguish();
            playSound(SoundEvents.GENERIC_EXTINGUISH_FIRE, 1.0F, 0.7F);
            if (getFirstPassenger() instanceof Player driver) {
                driver.displayClientMessage(Component.translatable("message.trtr.locomotive.dry"), true);
            }
        }
    }

    /** 炉膛空了就从煤斗里添一份。 */
    private void stoke() {
        if (boiler.fuelJoules() > 1e6) return;
        for (int slot = 0; slot < BUNKER; slot++) {
            FurnaceFuel fuel = FurnaceBlockEntity.fuelOf(bunker.getStackInSlot(slot));
            if (fuel == null) continue;
            bunker.extractItem(slot, 1, false);
            boiler.addFuel(fuel);
            return;
        }
    }

    @Override
    protected Item getDropItem() {
        return HaulageModule.STEAM_LOCOMOTIVE_ITEM.get();
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!level().isClientSide() && reason.shouldDestroy()) {
            for (int slot = 0; slot < BUNKER; slot++) {
                net.minecraft.world.Containers.dropItemStack(level(), getX(), getY(), getZ(), bunker.extractItem(slot, 64, false));
            }
        }
        super.remove(reason);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putDouble("Water", boiler.waterMb());
        tag.putDouble("Steam", boiler.steamJoules());
        tag.putDouble("GasFuel", boiler.gasJoules());
        tag.put("Grate", com.trtr.component.MixtureNbt.write(boiler.grate()));
        tag.putDouble("WaterK", boiler.storedWaterK());
        tag.putDouble("Fire", boiler.fireWatts());
        tag.putBoolean("Lit", boiler.lit());
        tag.put("Bunker", bunker.serializeNBT(registryAccess()));
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        boiler = new Boiler(SteamRules.BoilerTier.WROUGHT_IRON);
        boiler.restore(tag.getDouble("Water"), tag.getDouble("Steam"), tag.getDouble("GasFuel"), tag.getDouble("Fire"), 0, false, true,
                tag.getBoolean("Lit"), 0);
        if (tag.contains("Grate")) {
            boiler.recall(com.trtr.component.MixtureNbt.read(tag.getCompound("Grate")), tag.getDouble("WaterK"));
        } else { // saved when the boiler only knew joules
            boiler.recall(FurnaceFuel.COAL.made().scaled(tag.getDouble("Fuel") / FurnaceFuel.COAL.joules()),
                    tag.getDouble("Steam") > 0 ? com.trtr.process.Solutions.BOILING_K : com.trtr.chem.Heat.AMBIENT_K);
        }
        bunker.deserializeNBT(registryAccess(), tag.getCompound("Bunker"));
        super.readAdditionalSaveData(tag);
    }
}
