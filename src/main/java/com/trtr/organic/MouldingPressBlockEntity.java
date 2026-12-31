package com.trtr.organic;

import com.trtr.chem.Heat;
import com.trtr.synthesis.SynthesisBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 热压模（docs/038 电木）：蒸汽夹层的铸铁压模。装酚醛树脂，下面生火把平台烧热，
 * 夹层把平台温度压在 {@value #JACKET_K} K 上（数是为玩法选的：真实压模 420～460 K，蒸汽恒温）。
 * 到了 {@value #MIN_K} K 树脂在模里交联固化：出来的电木板不再熔化——这是它和沥青、虫胶的根本区别。
 */
public class MouldingPressBlockEntity extends SynthesisBlockEntity {
    /** 固化开始的平台温度。 */
    public static final double MIN_K = 410;
    /** 蒸汽夹层压住的平台温度上限。 */
    public static final double JACKET_K = 460;
    /** 一压的时间，秒。 */
    public static final int SECONDS = 30;
    /** 一张电木板要几块树脂。 */
    public static final int RESIN_PER_SHEET = 2;
    public static final int CAPACITY_RESIN = 16;

    private int resin;
    private int sheets;
    private int seconds;
    private double temperature = Heat.AMBIENT_K;

    public MouldingPressBlockEntity(BlockPos pos, BlockState state) {
        super(OrganicModule.MOULDING_PRESS_ENTITY.get(), pos, state);
    }

    public int sheets() {
        return sheets;
    }

    public double temperatureK() {
        return temperature;
    }

    @Override
    protected boolean showsRunning() {
        return resin >= RESIN_PER_SHEET && temperature >= MIN_K;
    }

    @Override
    public void stepSecond() {
        double fire = fireBelowK();
        temperature = Math.min(JACKET_K, Heat.step(temperature, Double.isNaN(fire) ? Heat.AMBIENT_K : fire));
        if (resin < RESIN_PER_SHEET || temperature < MIN_K) {
            seconds = 0;
            return;
        }
        if (++seconds >= SECONDS) {
            seconds = 0;
            resin -= RESIN_PER_SHEET;
            sheets++;
            sound(SoundEvents.ANVIL_USE, 1.4F);
            if (level instanceof net.minecraft.server.level.ServerLevel server) {
                com.trtr.knowledge.Milestones.awardNear(server, worldPosition, 16, "organic/bakelite");
            }
        }
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(OrganicModule.BAKELITE_RESIN.get()) && resin < CAPACITY_RESIN;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        int taken = Math.min(CAPACITY_RESIN - resin, held.getCount());
        if (taken > 0) {
            resin += taken;
            held.consume(taken, player);
            sound(SoundEvents.SAND_PLACE, 1.0F);
        }
    }

    @Override
    public void useEmpty(Player player) {
        if (sheets > 0) {
            int taken = Math.min(64, sheets);
            sheets -= taken;
            com.trtr.crafting.KnappingMenu.give(player, new ItemStack(OrganicModule.BAKELITE.get(), taken));
        } else {
            player.displayClientMessage(status(), true);
        }
    }

    @Override
    public Component status() {
        String state = resin < RESIN_PER_SHEET ? "empty" : temperature < MIN_K ? "cold" : "pressing";
        return Component.translatable("message.trtr.moulding_press.status", Math.round(temperature), resin, sheets,
                Component.translatable("message.trtr.moulding_press." + state));
    }

    @Override
    public void dropContents() {
        for (int left = resin; left > 0; left -= 64) drop(new ItemStack(OrganicModule.BAKELITE_RESIN.get(), Math.min(64, left)));
        for (int left = sheets; left > 0; left -= 64) drop(new ItemStack(OrganicModule.BAKELITE.get(), Math.min(64, left)));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("resin", resin);
        tag.putInt("sheets", sheets);
        tag.putInt("seconds", seconds);
        tag.putDouble("temperature", temperature);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        resin = tag.getInt("resin");
        sheets = tag.getInt("sheets");
        seconds = tag.getInt("seconds");
        temperature = tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K;
    }
}
