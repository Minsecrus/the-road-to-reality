package com.trtr.organic;

import com.trtr.bronze.BronzeModule;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.OrganicSubstances;
import com.trtr.chem.Solution;
import com.trtr.chem.TRTRSubstances;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.synthesis.SynthesisBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 木干馏釜（docs/038 甲醇）：铸铁釜砌在砖里，装原木，下面生火隔绝空气加热。
 * 旁边架冷凝器、冷凝器下放容器，木醋液（醋酸、甲醇和水）凝进去；木炭和木焦油留在釜里，空手取出。
 * 没有冷凝器就都散掉。产率按硬木干馏的手册值取整：100 份木头出 25 份炭、1.6 份甲醇、6 份醋酸、10 份焦油
 * （醋酸是药一章的起点，docs/050）。
 */
public class WoodRetortBlockEntity extends SynthesisBlockEntity {
    public static final int CAPACITY_LOGS = 8;
    /** 一炉的保温时间，秒（为玩法选的数，与焦炉同一数量级）。 */
    public static final int SECONDS = 90;
    /** 干馏的温度窗口：木头 600 K 上下开始分解，火太猛只是浪费柴。 */
    public static final double MIN_K = 600;
    /** 每根原木的产出。 */
    public static final int CHARCOAL_PER_LOG = 1;
    public static final double METHANOL_MOL_PER_LOG = 0.4;
    /** 醋酸：按质量是甲醇的四倍上下（100 份木头 1.6 份甲醇、6 份醋酸），摩尔数约两倍。 */
    public static final double ACETIC_ACID_MOL_PER_LOG = 0.8;
    public static final double LIQUOR_WATER_MB_PER_LOG = 25;
    public static final int LOGS_PER_TAR = 4;
    /** 每根原木的不凝木煤气（CO、CH4、CO2 按发生炉的习惯并记）。 */
    public static final double WOOD_GAS_MOL_PER_LOG = 0.5;

    private int logs;
    private int charcoal;
    private int tar;
    private int seconds;

    public WoodRetortBlockEntity(BlockPos pos, BlockState state) {
        super(OrganicModule.WOOD_RETORT_ENTITY.get(), pos, state);
    }

    public int logs() {
        return logs;
    }

    public int charcoal() {
        return charcoal;
    }

    @Override
    protected boolean showsRunning() {
        return logs > 0 && fireBelowK() >= MIN_K;
    }

    @Override
    public void stepSecond() {
        double fire = fireBelowK();
        if (logs <= 0 || Double.isNaN(fire) || fire < MIN_K) {
            seconds = 0;
            return;
        }
        if (++seconds >= SECONDS) {
            finish();
        }
    }

    private BlockPos condenser() {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos next = worldPosition.relative(side);
            if (level.getBlockState(next).is(FluidModule.CONDENSER.get())) {
                return next;
            }
        }
        return null;
    }

    private void finish() {
        int batch = logs;
        charcoal += batch * CHARCOAL_PER_LOG;
        tar += batch / LOGS_PER_TAR;
        logs = 0;
        seconds = 0;
        if (!(level instanceof ServerLevel server)) {
            return;
        }
        Mixture woodGas = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.CARBON_MONOXIDE, batch * WOOD_GAS_MOL_PER_LOG * 0.5)
                .plus(com.trtr.chem.IronworksChemistry.METHANE, batch * WOOD_GAS_MOL_PER_LOG * 0.2)
                .plus(TRTRSubstances.CARBON_DIOXIDE, batch * WOOD_GAS_MOL_PER_LOG * 0.3);
        BlockPos condenser = condenser();
        if (condenser != null && level.getBlockEntity(condenser.below()) instanceof VesselBlockEntity vessel) {
            vessel.fill(Solution.of(batch * LIQUOR_WATER_MB_PER_LOG,
                    Mixture.of(Heat.AMBIENT_K, OrganicSubstances.METHANOL, batch * METHANOL_MOL_PER_LOG)
                            .plus(com.trtr.chem.PharmaSubstances.ACETIC_ACID, batch * ACETIC_ACID_MOL_PER_LOG),
                    Heat.AMBIENT_K));
            Atmosphere.release(server, condenser, woodGas);
        } else {
            Atmosphere.release(server, worldPosition.above(), woodGas
                    .plus(OrganicSubstances.METHANOL, batch * METHANOL_MOL_PER_LOG)
                    .plus(com.trtr.chem.PharmaSubstances.ACETIC_ACID, batch * ACETIC_ACID_MOL_PER_LOG));
        }
        sound(SoundEvents.FIRE_EXTINGUISH, 0.8F);
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(ItemTags.LOGS) && logs < CAPACITY_LOGS;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        int taken = Math.min(CAPACITY_LOGS - logs, held.getCount());
        if (taken > 0) {
            logs += taken;
            seconds = 0;
            held.consume(taken, player);
            sound(SoundEvents.WOOD_PLACE, 0.9F);
        }
    }

    @Override
    public void useEmpty(Player player) {
        if (charcoal > 0) {
            int taken = Math.min(64, charcoal);
            charcoal -= taken;
            com.trtr.crafting.KnappingMenu.give(player, new ItemStack(Items.CHARCOAL, taken));
        } else if (tar > 0) {
            int taken = Math.min(64, tar);
            tar -= taken;
            com.trtr.crafting.KnappingMenu.give(player, new ItemStack(BronzeModule.WOOD_TAR.get(), taken));
        } else {
            player.displayClientMessage(status(), true);
        }
    }

    @Override
    public Component status() {
        return Component.translatable("message.trtr.wood_retort.status", logs, CAPACITY_LOGS, charcoal, tar,
                logs > 0 && !Double.isNaN(fireBelowK()) && fireBelowK() >= MIN_K ? SECONDS - seconds : 0);
    }

    @Override
    public void dropContents() {
        for (int left = charcoal; left > 0; left -= 64) drop(new ItemStack(Items.CHARCOAL, Math.min(64, left)));
        for (int left = tar; left > 0; left -= 64) drop(new ItemStack(BronzeModule.WOOD_TAR.get(), Math.min(64, left)));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("logs", logs);
        tag.putInt("charcoal", charcoal);
        tag.putInt("tar", tar);
        tag.putInt("seconds", seconds);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        logs = tag.getInt("logs");
        charcoal = tag.getInt("charcoal");
        tar = tag.getInt("tar");
        seconds = tag.getInt("seconds");
    }
}
